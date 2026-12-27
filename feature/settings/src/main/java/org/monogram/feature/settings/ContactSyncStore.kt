package org.monogram.feature.settings

import android.content.Context
import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import kotlinx.coroutines.launch
import org.monogram.core.common.Outcome
import org.monogram.core.common.telegram.TelegramError
import org.monogram.core.models.ContactImportSpec
import org.monogram.network.bridge.message.MessageOps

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
 * Local contact-sync switch and last completed sync. Off by default: nothing
 * is read from the address book or sent to Telegram until the user turns the
 * switch on and grants the contacts permission.
 */
object ContactSyncPreferences {
    private const val PREFERENCES = "contact_sync"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_AT = "last_at"
    private const val KEY_LAST_SENT = "last_sent"
    private const val KEY_LAST_MATCHED = "last_matched"
    private const val KEY_LAST_RETRY = "last_retry"

    data class LastSync(val atMillis: Long, val sent: Int, val matched: Int, val retry: Int)

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun lastSync(context: Context): LastSync? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val at = prefs.getLong(KEY_LAST_AT, 0L)
        if (at <= 0L) return null
        return LastSync(
            atMillis = at,
            sent = prefs.getInt(KEY_LAST_SENT, 0),
            matched = prefs.getInt(KEY_LAST_MATCHED, 0),
            retry = prefs.getInt(KEY_LAST_RETRY, 0),
        )
    }

    fun saveLastSync(context: Context, last: LastSync) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_AT, last.atMillis)
            .putInt(KEY_LAST_SENT, last.sent)
            .putInt(KEY_LAST_MATCHED, last.matched)
            .putInt(KEY_LAST_RETRY, last.retry)
            .apply()
    }
}

interface ContactSyncStore : Store<ContactSyncStore.Intent, ContactSyncStore.State, Nothing> {
    sealed interface Intent {
        /** Import already-read, already-normalized device contacts. */
        data class Sync(val contacts: List<ContactImportSpec>) : Intent
    }

    data class State(
        val syncing: Boolean = false,
        val sent: Int = 0,
        val matched: Int = 0,
        val retry: Int = 0,
        val error: TelegramError? = null,
        /** Set only when every batch succeeded; a failed sync keeps the old value. */
        val completedAtMillis: Long = 0L,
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
        override fun executeIntent(intent: ContactSyncStore.Intent) {
            if (state().syncing) return
            dispatch(
                state().copy(syncing = true, sent = 0, matched = 0, retry = 0, error = null),
            )
            scope.launch {
                var sent = 0
                var matched = 0
                var retry = 0
                for (batch in intent.contacts.chunked(BATCH_SIZE)) {
                    when (val result = client.importContacts(batch)) {
                        is Outcome.Ok -> {
                            sent += batch.size
                            matched += result.value.imported.size
                            retry += result.value.retryClientIds.size
                            dispatch(
                                state().copy(sent = sent, matched = matched, retry = retry),
                            )
                        }

                        is Outcome.Err -> {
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
