package id.vern.zetagram.feature.settings

import android.content.Context
import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.models.ContactImportSpec
import id.vern.zetagram.network.bridge.message.MessageOps

/** One phone row from the device address book, before normalization. */
data class DeviceContact(val displayName: String, val phone: String)

/**
 * Import specs for [contacts]: numbers normalized through [normalize] (null
 * drops the row), duplicates by normalized number collapsed to the first name
 * seen, display name split into first and last name. The client id is the
 * number itself, so it stays stable across syncs.
 */
fun contactImportSpecs(
    contacts: List<DeviceContact>,
    normalize: (String) -> String?,
): List<ContactImportSpec> {
    val byPhone = LinkedHashMap<String, ContactImportSpec>()
    for (contact in contacts) {
        val phone = normalize(contact.phone) ?: continue
        if (phone in byPhone) continue
        val name = contact.displayName.trim().replace(Regex("\\s+"), " ")
        val first = name.substringBefore(' ').ifBlank { phone }.take(256)
        val last = name.substringAfter(' ', "").take(256)
        byPhone[phone] = ContactImportSpec(
            clientId = phone.filter { it.isDigit() }.toLongOrNull() ?: continue,
            phone = phone,
            firstName = first,
            lastName = last,
        )
    }
    return byPhone.values.toList()
}

/**
 * Per-account contact-sync switch and last completed sync. Off by default for
 * every account: nothing is read from the address book or sent to Telegram
 * until the user turns the switch on for that account and grants the contacts
 * permission. Opting in on one account never enables another, and the old
 * account-less keys are ignored rather than attributed to whichever account
 * happens to be active.
 */
object ContactSyncPreferences {
    private const val PREFERENCES = "contact_sync"

    data class LastSync(val atMillis: Long, val sent: Int, val matched: Int, val retry: Int)

    internal fun key(accountId: Long, field: String): String = "${field}_$accountId"

    fun isEnabled(context: Context, accountId: Long): Boolean =
        accountId > 0L && context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(key(accountId, "enabled"), false)

    fun setEnabled(context: Context, accountId: Long, enabled: Boolean) {
        if (accountId <= 0L) return
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(key(accountId, "enabled"), enabled).apply()
    }

    fun lastSync(context: Context, accountId: Long): LastSync? {
        if (accountId <= 0L) return null
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val at = prefs.getLong(key(accountId, "last_at"), 0L)
        if (at <= 0L) return null
        return LastSync(
            atMillis = at,
            sent = prefs.getInt(key(accountId, "last_sent"), 0),
            matched = prefs.getInt(key(accountId, "last_matched"), 0),
            retry = prefs.getInt(key(accountId, "last_retry"), 0),
        )
    }

    fun saveLastSync(context: Context, accountId: Long, last: LastSync) {
        if (accountId <= 0L) return
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putLong(key(accountId, "last_at"), last.atMillis)
            .putInt(key(accountId, "last_sent"), last.sent)
            .putInt(key(accountId, "last_matched"), last.matched)
            .putInt(key(accountId, "last_retry"), last.retry)
            .apply()
    }
}

interface ContactSyncStore : Store<ContactSyncStore.Intent, ContactSyncStore.State, Nothing> {
    sealed interface Intent {
        /** Import already-read, already-normalized device contacts for [accountId]. */
        data class Sync(val contacts: List<ContactImportSpec>, val accountId: Long) : Intent

        /** The user turned sync off: stop before the next batch is sent. */
        data object Stop : Intent

        /** Remove previously imported contacts from [accountId]'s Telegram account. */
        data class DeleteSynced(val accountId: Long) : Intent
    }

    data class State(
        val syncing: Boolean = false,
        /** Account the current or last sync belongs to; 0 before any sync. */
        val accountId: Long = 0L,
        val sent: Int = 0,
        val matched: Int = 0,
        val retry: Int = 0,
        val error: TelegramError? = null,
        /** Set only when every batch succeeded; a failed sync keeps the old value. */
        val completedAtMillis: Long = 0L,
        val deleting: Boolean = false,
        /** Account the current or last deletion belongs to; 0 before any deletion. */
        val deleteAccountId: Long = 0L,
        val deleteError: TelegramError? = null,
        /** Set only when the deletion succeeded; a failed deletion keeps the old value. */
        val deletedAtMillis: Long = 0L,
    )
}

internal class ContactSyncStoreFactory(
    private val factory: StoreFactory,
    private val client: MessageOps,
) {
    fun create(): ContactSyncStore = object : ContactSyncStore,
        Store<ContactSyncStore.Intent, ContactSyncStore.State, Nothing> by factory.create(
            name = "ContactSyncStore",
            initialState = ContactSyncStore.State(),
            executorFactory = { Executor() },
            reducer = Reducer<ContactSyncStore.State, ContactSyncStore.State> { it },
        ) {}

    private inner class Executor :
        CoroutineExecutor<ContactSyncStore.Intent, Nothing, ContactSyncStore.State, ContactSyncStore.State, Nothing>() {
        // Bumped on every Sync and Stop. A batch loop whose generation no
        // longer matches sends nothing further and dispatches nothing, even
        // if the in-flight import ignores cancellation and returns later.
        private var generation = 0
        private var job: Job? = null

        override fun executeIntent(intent: ContactSyncStore.Intent) {
            when (intent) {
                is ContactSyncStore.Intent.Stop -> {
                    generation++
                    job?.cancel()
                    job = null
                    if (state().syncing || state().error != null) {
                        dispatch(state().copy(syncing = false, error = null))
                    }
                }

                is ContactSyncStore.Intent.Sync -> sync(intent)

                is ContactSyncStore.Intent.DeleteSynced -> deleteSynced(intent)
            }
        }

        private fun deleteSynced(intent: ContactSyncStore.Intent.DeleteSynced) {
            if (state().deleting || state().syncing || intent.accountId <= 0L) return
            dispatch(
                state().copy(
                    deleting = true,
                    deleteAccountId = intent.accountId,
                    deleteError = null,
                ),
            )
            scope.launch {
                when (val result = client.deleteSyncedContacts()) {
                    is Outcome.Ok -> dispatch(
                        state().copy(
                            deleting = false,
                            deletedAtMillis = System.currentTimeMillis(),
                        ),
                    )

                    is Outcome.Err -> dispatch(
                        state().copy(
                            deleting = false,
                            deleteError = result.telegramError,
                        ),
                    )
                }
            }
        }

        private fun sync(intent: ContactSyncStore.Intent.Sync) {
            if (state().syncing || state().deleting || intent.accountId <= 0L) return
            val gen = ++generation
            dispatch(
                state().copy(
                    syncing = true,
                    accountId = intent.accountId,
                    sent = 0,
                    matched = 0,
                    retry = 0,
                    error = null,
                ),
            )
            job = scope.launch {
                var sent = 0
                var matched = 0
                var retry = 0
                for (batch in intent.contacts.chunked(BATCH_SIZE)) {
                    if (gen != generation) return@launch
                    when (val result = client.importContacts(batch)) {
                        is Outcome.Ok -> {
                            if (gen != generation) return@launch
                            sent += batch.size
                            matched += result.value.imported.size
                            retry += result.value.retryClientIds.size
                            dispatch(
                                state().copy(sent = sent, matched = matched, retry = retry),
                            )
                        }

                        is Outcome.Err -> {
                            if (gen != generation) return@launch
                            dispatch(
                                state().copy(
                                    syncing = false,
                                    sent = sent,
                                    matched = matched,
                                    retry = retry,
                                    error = result.telegramError,
                                ),
                            )
                            return@launch
                        }
                    }
                }
                if (gen != generation) return@launch
                dispatch(
                    state().copy(
                        syncing = false,
                        sent = sent,
                        matched = matched,
                        retry = retry,
                        completedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    private companion object {
        const val BATCH_SIZE = 100
    }
}
