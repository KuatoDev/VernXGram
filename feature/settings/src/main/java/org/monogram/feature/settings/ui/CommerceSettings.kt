package org.monogram.feature.settings.ui

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.monogram.core.common.Outcome
import org.monogram.core.models.UploadItem
import org.monogram.core.ui.components.ItemPosition
import org.monogram.core.ui.components.SectionHeader
import org.monogram.core.ui.components.SettingsTile
import org.monogram.feature.settings.CommerceStore
import org.monogram.feature.settings.R
import org.monogram.network.bridge.MtprotoClient

private class CommerceForm {
    var peerId by mutableStateOf("0")
    var msgId by mutableStateOf("")
    var slug by mutableStateOf("")
    var giftId by mutableStateOf("")
    var savedId by mutableStateOf("")
    var collectionId by mutableStateOf("")
    var shortcutId by mutableStateOf("")
    var text by mutableStateOf("")
    var amount by mutableStateOf("")
    var targetPeerId by mutableStateOf("")
    var parentPeerId by mutableStateOf("")
    var shortcutOrder by mutableStateOf("")
    var scheduleDate by mutableStateOf("")
    var timezoneId by mutableStateOf(java.util.TimeZone.getDefault().id)
    var noActivityDays by mutableStateOf("14")
    var awaySchedule by mutableStateOf("always")
    var offlineOnly by mutableStateOf(false)
    var name by mutableStateOf("")
    var streetLine2 by mutableStateOf("")
    var phone by mutableStateOf("")
    var email by mutableStateOf("")
    var street by mutableStateOf("")
    var city by mutableStateOf("")
    var region by mutableStateOf("")
    var country by mutableStateOf("")
    var postCode by mutableStateOf("")
    var saveInfo by mutableStateOf(false)
    var awayCustomStart by mutableStateOf("")
    var awayCustomEnd by mutableStateOf("")
    var introTitle by mutableStateOf("")
    var introDescription by mutableStateOf("")
    var collectionOrder by mutableStateOf("")
    var ton by mutableStateOf(false)
    var anonymous by mutableStateOf(false)
    var hideName by mutableStateOf(false)
    var includeUpgrade by mutableStateOf(false)
    var keepOriginalDetails by mutableStateOf(false)
    var unsave by mutableStateOf(false)
    var refundCharged by mutableStateOf(false)
}

/**
 * Strict numeric input: an invalid value is a named failure, never a silent
 * 0/self/coerced substitute. The first failure wins; callers run only when
 * [ok] is true.
 */
private class NumValidator {
    var error: String? = null
        private set
    val ok: Boolean get() = error == null

    private fun fail(action: String, message: String) {
        if (error == null) error = "FAILED $action: $message"
    }

    fun failWith(action: String, message: String) = fail(action, message)

    fun peer(raw: String, action: String, allowSelf: Boolean = true): Long {
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "peer id '$raw' is not a valid number")
            return 0L
        }
        if (!allowSelf && value == 0L) {
            fail(action, "peer id must not be 0 (your own account) for this action")
        }
        return value
    }

    fun targetPeer(raw: String, action: String): Long {
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "target peer id '$raw' is not a valid number")
            return 0L
        }
        if (value == 0L) {
            fail(action, "target peer id must not be 0 (your own account)")
        }
        return value
    }

    fun optionalParentPeer(raw: String, action: String): Long? {
        if (raw.isBlank()) return null
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "parent peer id '$raw' is not a valid number")
            return null
        }
        if (value == 0L) {
            fail(action, "parent peer id must not be 0 (your own account)")
            return null
        }
        return value
    }

    fun msg(raw: String, action: String, required: Boolean = true): Int {
        if (raw.isBlank()) {
            if (required) fail(action, "message id is empty")
            return 0
        }
        val value = raw.trim().toIntOrNull()
        if (value == null) {
            fail(action, "message id '$raw' is not a valid number")
            return 0
        }
        if (value <= 0) fail(action, "message id $value must be positive")
        return value
    }

    fun positiveLong(raw: String, action: String, label: String): Long {
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "$label '$raw' is not a valid number")
            return 0L
        }
        if (value <= 0L) fail(action, "$label $value must be positive")
        return value
    }

    fun positiveInt(raw: String, action: String, label: String): Int {
        val value = raw.trim().toIntOrNull()
        if (value == null) {
            fail(action, "$label '$raw' is not a valid number")
            return 0
        }
        if (value <= 0) fail(action, "$label $value must be positive")
        return value
    }

    fun optionalPositiveInt(raw: String, action: String, label: String): Int? {
        if (raw.isBlank()) return null
        val value = positiveInt(raw, action, label)
        return if (ok) value else null
    }

    fun nonNegativeInt(raw: String, action: String, label: String): Int {
        val value = raw.trim().toIntOrNull()
        if (value == null) {
            fail(action, "$label '$raw' is not a valid number")
            return 0
        }
        if (value < 0) fail(action, "$label $value must not be negative")
        return value
    }

    /** Paid reaction count: invalid, 0, negative or overflowing all fail. */
    fun paidReactionAmount(raw: String, action: String): Int {
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "amount '$raw' is not a valid number of Stars")
            return 0
        }
        if (value <= 0L) {
            fail(action, "amount $value must be a positive number of Stars")
            return 0
        }
        if (value > Int.MAX_VALUE) {
            fail(action, "amount $value overflows the Stars reaction count")
            return 0
        }
        return value.toInt()
    }

    fun starsAmount(raw: String, action: String, allowZero: Boolean = false): Long {
        val value = raw.trim().toLongOrNull()
        if (value == null) {
            fail(action, "amount '$raw' is not a valid number of Stars")
            return 0L
        }
        if (value < 0L || (!allowZero && value == 0L)) {
            fail(action, "amount $value must be a positive number of Stars")
        }
        return value
    }

    /** Comma-separated id order: any invalid entry fails, nothing is dropped. */
    fun order(raw: String, action: String, label: String): List<Int> {
        if (raw.isBlank()) {
            fail(action, "$label order is empty")
            return emptyList()
        }
        val result = mutableListOf<Int>()
        for (entry in raw.split(",")) {
            val value = entry.trim().toIntOrNull()
            if (value == null || value <= 0) {
                fail(action, "$label order entry '${entry.trim()}' is not a positive id")
                return emptyList()
            }
            if (value in result) {
                fail(action, "$label order contains duplicate id $value")
                return emptyList()
            }
            result += value
        }
        return result
    }

    /**
     * Saved-gift identity: exactly one of msg/saved/slug. Peer is part of
     * the identity only for a saved gift id; with a message id or slug a
     * non-self peer would be shown in confirmations but ignored on the
     * wire, so that combination fails instead.
     */
    fun giftIdentity(
        peer: Long,
        msgRaw: String,
        savedRaw: String,
        slug: String,
        action: String,
        peerIsIdentity: Boolean = true,
    ): Triple<Int, Long, String> {
        val msg = msg(msgRaw, action, required = false)
        val saved = if (savedRaw.isBlank()) {
            0L
        } else {
            val value = savedRaw.trim().toLongOrNull()
            if (value == null) {
                fail(action, "saved gift id '$savedRaw' is not a valid number")
                0L
            } else {
                if (value <= 0L) fail(action, "saved gift id $value must be positive")
                value
            }
        }
        val identities = listOf(msg != 0, saved != 0L, slug.isNotBlank()).count { it }
        if (ok && identities == 0) {
            fail(action, "saved gift needs a message id, saved gift id or slug")
        }
        if (ok && identities > 1) {
            fail(
                action,
                "message id, saved gift id and slug are mutually exclusive, " +
                    "got msg=$msg saved=$saved slug='$slug'",
            )
        }
        if (ok && peerIsIdentity && peer != 0L && saved == 0L && identities == 1) {
            fail(
                action,
                "peer $peer is only part of a saved gift id identity, " +
                    "not a message id or slug identity",
            )
        }
        return Triple(msg, saved, slug)
    }

    /** Invoice identity: slug alone, or peer plus message id, never mixed. */
    fun invoice(peer: Long, msgRaw: String, slug: String, action: String): Int {
        if (slug.isNotBlank() && (msgRaw.isNotBlank() || peer != 0L)) {
            fail(
                action,
                "slug is mutually exclusive with peer and message id, " +
                    "got peer=$peer msg='$msgRaw' slug='$slug'",
            )
            return 0
        }
        return msg(msgRaw, action, required = slug.isBlank())
    }

    fun optionalPrivacyPeer(raw: String, action: String): Long? {
        if (raw.isBlank()) return null
        return targetPeer(raw, action)
    }

    fun requireText(raw: String, action: String, label: String): String {
        if (raw.isBlank()) fail(action, "$label is empty")
        return raw
    }
}

private data class PendingPay(
    val kind: String,
    val fetchLabel: String,
    val peer: Long,
    val msg: Int,
    val gift: Long,
    val slug: String,
    val text: String,
    val hideName: Boolean,
    val includeUpgrade: Boolean,
    val formId: Long? = null,
    val total: Long? = null,
    val formKind: String? = null,
    val title: String? = null,
    val currency: String? = null,
)

private data class PendingConfirm(
    val titleRes: Int,
    val body: String,
    val action: () -> Unit,
)

private data class PendingPaidMedia(
    val peer: Long,
    val starsAmount: Long,
    val caption: String,
)

private data class PendingPaidMediaUpload(
    val peer: Long,
    val starsAmount: Long,
    val upload: UploadItem,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommerceSettings(
    state: CommerceStore.State,
    innerPadding: PaddingValues,
    onIntent: (CommerceStore.Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = remember { CommerceForm() }
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun run(label: String, action: suspend (MtprotoClient) -> Outcome<*>) =
        onIntent(CommerceStore.Intent.Run(label, action))
    fun fail(message: String) = onIntent(CommerceStore.Intent.Failed(message))
    fun checked(validator: NumValidator, block: () -> Unit) {
        val error = validator.error
        if (error != null) fail(error) else block()
    }

    val payIdentityTemplate = stringResource(R.string.settings_commerce_confirm_pay_identity)
    val transferTemplate = stringResource(R.string.settings_commerce_confirm_transfer_body)
    val giftActionTemplate = stringResource(R.string.settings_commerce_confirm_gift_action_body)
    val peerActionTemplate = stringResource(R.string.settings_commerce_confirm_peer_action_body)
    val paidReactionTemplate = stringResource(R.string.settings_commerce_confirm_paid_reaction_body)
    val rightsEmptyTemplate = stringResource(R.string.settings_commerce_confirm_rights_empty_body)
    val clearSavedTemplate = stringResource(R.string.settings_commerce_confirm_clear_saved_body)
    val recipientsTemplate = stringResource(R.string.settings_commerce_confirm_recipients_body)
    val businessIntroTemplate =
        stringResource(R.string.settings_commerce_confirm_business_intro_body)
    val openUrlFailedTemplate = stringResource(R.string.settings_commerce_open_url_failed)
    val paidMediaTemplate = stringResource(R.string.settings_commerce_confirm_paid_media_body)

    // Pending payment confirmation. The invoice identity (peer, message,
    // gift, slug, text, options) is frozen when the form is fetched; the
    // confirm dialog shows that snapshot and pays exactly that snapshot,
    // never whatever the form fields contain later.
    var pendingPay by remember { mutableStateOf<PendingPay?>(null) }
    var pendingConfirm by remember { mutableStateOf<PendingConfirm?>(null) }
    var pendingPaidMedia by remember { mutableStateOf<PendingPaidMedia?>(null) }
    var pendingPaidMediaUpload by remember { mutableStateOf<PendingPaidMediaUpload?>(null) }
    var webViewWarning by remember { mutableStateOf(false) }
    val pendingForm = state.paymentForm

    fun startPay(pending: PendingPay, fetch: suspend (MtprotoClient) -> Outcome<*>) {
        if (state.loading) {
            fail(
                "FAILED ${pending.fetchLabel}: another commerce operation is still running",
            )
            return
        }
        pendingPay = pending
        run(pending.fetchLabel, fetch)
    }

    LaunchedEffect(state.error, state.loading, state.resultLabel, pendingForm) {
        val pending = pendingPay ?: return@LaunchedEffect
        when {
            state.error != null && !state.loading -> pendingPay = null
            state.resultLabel != pending.fetchLabel -> pendingPay = null
            !state.loading && pendingForm == null -> pendingPay = null
            pendingForm != null && pending.formId == null -> {
                val expectedKind = if (pending.kind == "gift") "star_gift" else "stars"
                when {
                    pendingForm.kind == "provider" -> {
                        pendingPay = null
                        fail(
                            "FAILED provider-checkout: payment provider card entry is not " +
                                "integrated in this build",
                        )
                    }

                    pendingForm.kind != expectedKind -> {
                        pendingPay = null
                        fail(
                            "FAILED payment-form-kind: expected $expectedKind form for " +
                                "${pending.kind}, got ${pendingForm.kind}",
                        )
                    }

                    else -> pendingPay = pending.copy(
                        formId = pendingForm.formId,
                        total = pendingForm.total,
                        formKind = pendingForm.kind,
                        title = pendingForm.title,
                        currency = pendingForm.currency,
                    )
                }
            }

            pendingForm != null &&
                (pending.formId != pendingForm.formId ||
                    pending.total != pendingForm.total ||
                    pending.formKind != pendingForm.kind ||
                    pending.title != pendingForm.title ||
                    pending.currency != pendingForm.currency) -> pendingPay = null
        }
    }
    val boundPending = pendingPay?.takeIf { pending ->
        pendingForm != null && !state.loading && state.error == null &&
            state.resultLabel == pending.fetchLabel &&
            pending.formId == pendingForm.formId && pending.total == pendingForm.total &&
            pending.formKind == pendingForm.kind && pending.title == pendingForm.title &&
            pending.currency == pendingForm.currency
    }
    if (boundPending != null && pendingForm != null) {
        AlertDialog(
            onDismissRequest = { pendingPay = null },
            title = { Text(stringResource(R.string.settings_commerce_confirm_pay)) },
            text = {
                Text(
                    payIdentityTemplate.format(
                        boundPending.peer.toString(),
                        boundPending.msg.toString(),
                        boundPending.gift.toString(),
                        boundPending.slug,
                        boundPending.text,
                        boundPending.title.orEmpty(),
                        boundPending.total.toString(),
                        boundPending.currency.orEmpty(),
                        boundPending.hideName.toString(),
                        boundPending.includeUpgrade.toString(),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val snapshot = boundPending
                        val formId = pendingForm.formId
                        pendingPay = null
                        when (snapshot.kind) {
                            "gift" -> run("send-gift") {
                                it.sendStarGiftForm(
                                    formId, snapshot.peer, snapshot.gift,
                                    snapshot.text, snapshot.hideName, snapshot.includeUpgrade,
                                )
                            }

                            "unlock" -> run("unlock-paid-media-pay") {
                                it.sendStarsPaymentForm(formId, snapshot.peer, snapshot.msg, "")
                            }

                            else -> run("pay-stars") {
                                it.sendStarsPaymentForm(
                                    formId, snapshot.peer, snapshot.msg, snapshot.slug,
                                )
                            }
                        }
                    },
                    enabled = !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_pay_stars)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPay = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }
    pendingConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(stringResource(confirm.titleRes)) },
            text = { Text(confirm.body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        confirm.action()
                    },
                    enabled = !state.loading,
                ) { Text(stringResource(confirm.titleRes)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    pendingPaidMediaUpload?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingPaidMediaUpload = null },
            title = { Text(stringResource(R.string.settings_commerce_send_paid_media)) },
            text = {
                Text(
                    paidMediaTemplate.format(
                        pending.peer.toString(),
                        pending.starsAmount.toString(),
                        pending.upload.fileName,
                        pending.upload.caption,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPaidMediaUpload = null
                        run("send-paid-media") {
                            it.sendPaidMediaUpload(
                                pending.peer, pending.starsAmount, pending.upload, "",
                            )
                        }
                    },
                    enabled = !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_send_paid_media)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPaidMediaUpload = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    val paidMediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val snapshot = pendingPaidMedia
        pendingPaidMedia = null
        if (uri == null) return@rememberLauncherForActivityResult
        if (snapshot == null) {
            fail("FAILED send-paid-media: no paid media request is pending")
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val item = withContext(Dispatchers.IO) {
                runCatching { copyPaidMediaToCache(context, uri, snapshot.caption) }
            }
            item.fold(
                onSuccess = { upload ->
                    pendingPaidMediaUpload = PendingPaidMediaUpload(
                        snapshot.peer, snapshot.starsAmount, upload,
                    )
                },
                onFailure = { error ->
                    fail("FAILED send-paid-media: ${error.message ?: error.javaClass.simpleName}")
                },
            )
        }
    }

    SettingsPageList(innerPadding, modifier) {
        item(key = "commerce-form") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.settings_commerce_peer_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CommerceField(form.peerId, { form.peerId = it }, R.string.settings_commerce_peer_id)
                CommerceField(form.msgId, { form.msgId = it }, R.string.settings_commerce_msg_id)
                CommerceField(form.slug, { form.slug = it }, R.string.settings_commerce_slug)
                CommerceField(form.giftId, { form.giftId = it }, R.string.settings_commerce_gift_id)
                CommerceField(form.savedId, { form.savedId = it }, R.string.settings_commerce_saved_id)
                CommerceField(
                    form.collectionId, { form.collectionId = it },
                    R.string.settings_commerce_collection_id,
                )
                CommerceField(
                    form.shortcutId, { form.shortcutId = it },
                    R.string.settings_commerce_shortcut_id,
                )
                CommerceField(form.amount, { form.amount = it }, R.string.settings_commerce_amount)
                OutlinedTextField(
                    value = form.text,
                    onValueChange = { form.text = it },
                    label = { Text(stringResource(R.string.settings_commerce_text)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                CommerceField(
                    form.targetPeerId, { form.targetPeerId = it },
                    R.string.settings_commerce_target_peer,
                )
                CommerceField(
                    form.parentPeerId, { form.parentPeerId = it },
                    R.string.settings_commerce_parent_peer,
                )
                CommerceField(
                    form.shortcutOrder, { form.shortcutOrder = it },
                    R.string.settings_commerce_shortcut_order,
                )
                CommerceField(
                    form.scheduleDate, { form.scheduleDate = it },
                    R.string.settings_commerce_schedule_date,
                )
                CommerceField(
                    form.timezoneId, { form.timezoneId = it },
                    R.string.settings_commerce_timezone,
                )
                CommerceField(
                    form.noActivityDays, { form.noActivityDays = it },
                    R.string.settings_commerce_no_activity_days,
                )
                CommerceField(form.name, { form.name = it }, R.string.settings_commerce_name)
                CommerceField(
                    form.streetLine2, { form.streetLine2 = it },
                    R.string.settings_commerce_street_line2,
                )
                CommerceField(form.phone, { form.phone = it }, R.string.settings_commerce_phone)
                CommerceField(form.email, { form.email = it }, R.string.settings_commerce_email)
                CommerceField(form.street, { form.street = it }, R.string.settings_commerce_street)
                CommerceField(form.city, { form.city = it }, R.string.settings_commerce_city)
                CommerceField(form.region, { form.region = it }, R.string.settings_commerce_region)
                CommerceField(
                    form.country, { form.country = it }, R.string.settings_commerce_country,
                )
                CommerceField(
                    form.postCode, { form.postCode = it }, R.string.settings_commerce_post_code,
                )
                CommerceField(
                    form.awayCustomStart, { form.awayCustomStart = it },
                    R.string.settings_commerce_away_custom_start,
                )
                CommerceField(
                    form.awayCustomEnd, { form.awayCustomEnd = it },
                    R.string.settings_commerce_away_custom_end,
                )
                CommerceField(
                    form.introTitle, { form.introTitle = it },
                    R.string.settings_commerce_business_intro_title,
                )
                CommerceField(
                    form.introDescription, { form.introDescription = it },
                    R.string.settings_commerce_business_intro_description,
                )
                CommerceField(
                    form.collectionOrder, { form.collectionOrder = it },
                    R.string.settings_commerce_collection_order,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = form.saveInfo,
                        onClick = { form.saveInfo = !form.saveInfo },
                        label = { Text(stringResource(R.string.settings_commerce_save_info)) },
                    )
                    FilterChip(
                        selected = form.offlineOnly,
                        onClick = { form.offlineOnly = !form.offlineOnly },
                        label = { Text(stringResource(R.string.settings_commerce_offline_only)) },
                    )
                    listOf(
                        "always" to R.string.settings_commerce_away_always,
                        "outside_work_hours" to R.string.settings_commerce_away_outside_work_hours,
                        "custom" to R.string.settings_commerce_away_custom,
                    ).forEach { (schedule, labelRes) ->
                        FilterChip(
                            selected = form.awaySchedule == schedule,
                            onClick = { form.awaySchedule = schedule },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                    FilterChip(
                        selected = form.ton,
                        onClick = { form.ton = !form.ton },
                        label = { Text(stringResource(R.string.settings_commerce_ton)) },
                    )
                    FilterChip(
                        selected = form.anonymous,
                        onClick = { form.anonymous = !form.anonymous },
                        label = { Text(stringResource(R.string.settings_commerce_anonymous)) },
                    )
                    FilterChip(
                        selected = form.hideName,
                        onClick = { form.hideName = !form.hideName },
                        label = { Text(stringResource(R.string.settings_commerce_hide_name)) },
                    )
                    FilterChip(
                        selected = form.includeUpgrade,
                        onClick = { form.includeUpgrade = !form.includeUpgrade },
                        label = {
                            Text(stringResource(R.string.settings_commerce_include_upgrade))
                        },
                    )
                    FilterChip(
                        selected = form.keepOriginalDetails,
                        onClick = { form.keepOriginalDetails = !form.keepOriginalDetails },
                        label = {
                            Text(stringResource(R.string.settings_commerce_keep_original_details))
                        },
                    )
                    FilterChip(
                        selected = form.unsave,
                        onClick = { form.unsave = !form.unsave },
                        label = { Text(stringResource(R.string.settings_commerce_unsave_gift)) },
                    )
                    FilterChip(
                        selected = form.refundCharged,
                        onClick = { form.refundCharged = !form.refundCharged },
                        label = {
                            Text(stringResource(R.string.settings_commerce_refund_charged))
                        },
                    )
                }
                if (webViewWarning) {
                    Text(
                        stringResource(R.string.settings_commerce_webview_no_bridge),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state.loading) CircularProgressIndicator()
                state.rejectedError?.let { error ->
                    Text(
                        stringResource(R.string.settings_commerce_failed, error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.error?.let { error ->
                    Text(
                        stringResource(R.string.settings_commerce_failed, error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                state.resultLabel?.let { label ->
                    Text(label, style = MaterialTheme.typography.titleSmall)
                }
                state.resultText?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                state.openUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    Button(
                        onClick = {
                            runCatching { uriHandler.openUri(url) }.onFailure { error ->
                                fail(
                                    openUrlFailedTemplate.format(
                                        error.message ?: error.javaClass.simpleName,
                                    ),
                                )
                            }
                        },
                        enabled = !state.loading,
                    ) {
                        Text(stringResource(R.string.settings_commerce_open_url))
                    }
                }
            }
        }
        state.rows.forEachIndexed { index, row ->
            item(key = "commerce-row-$index-${row.id}") {
                SettingsTile(
                    icon = Icons.Outlined.CardGiftcard,
                    title = row.title.ifEmpty { row.id },
                    subtitle = listOf(row.subtitle, row.extra, "amount=${row.amount}")
                        .filter { it.isNotEmpty() }
                        .joinToString(" · "),
                    iconColor = MaterialTheme.colorScheme.primary,
                    position = ItemPosition.STANDALONE,
                    onClick = null,
                )
            }
        }

        item(key = "commerce-stars-header") {
            SectionHeader(stringResource(R.string.settings_commerce_stars))
        }
        item(key = "commerce-stars-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_balance to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-status")
                        val ton = form.ton
                        checked(v) { run("stars-status") { it.getStarsStatus(peer, ton) } }
                    },
                    R.string.settings_commerce_transactions to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-transactions")
                        val ton = form.ton
                        checked(v) {
                            run("stars-transactions") {
                                it.getStarsTransactions(peer, ton, false, false, "", 50)
                            }
                        }
                    },
                    R.string.settings_commerce_subscriptions to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-subscriptions")
                        checked(v) {
                            run("stars-subscriptions") { it.getStarsSubscriptions(peer, "") }
                        }
                    },
                    R.string.settings_commerce_cancel_subscription to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-subscription-cancel")
                        val slug = v.requireText(
                            form.slug, "stars-subscription-cancel", "subscription id",
                        )
                        checked(v) {
                            run("stars-subscription-cancel") {
                                it.changeStarsSubscription(peer, slug, true)
                            }
                        }
                    },
                    R.string.settings_commerce_resume_subscription to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-subscription-resume")
                        val slug = v.requireText(
                            form.slug, "stars-subscription-resume", "subscription id",
                        )
                        checked(v) {
                            run("stars-subscription-resume") {
                                it.changeStarsSubscription(peer, slug, false)
                            }
                        }
                    },
                    R.string.settings_commerce_topup_options to {
                        run("stars-topup-options") { it.getStarsTopupOptions() }
                    },
                    R.string.settings_commerce_buy_stars_store to {
                        fail(
                            "FAILED buy-stars: Google Play billing is not integrated in this build",
                        )
                    },
                    R.string.settings_commerce_ton_wallet to {
                        fail(
                            "FAILED ton-wallet: external TON wallet is not integrated in this build",
                        )
                    },
                ),
            )
        }

        item(key = "commerce-gifts-header") {
            SectionHeader(stringResource(R.string.settings_commerce_gifts))
        }
        item(key = "commerce-gifts-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_gift_catalog to {
                        run("gift-catalog") { it.getStarGifts(0) }
                    },
                    R.string.settings_commerce_saved_gifts to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "saved-gifts")
                        val collection = v.optionalPositiveInt(
                            form.collectionId, "saved-gifts", "collection id",
                        )
                        checked(v) {
                            run("saved-gifts") {
                                it.getSavedStarGifts(peer, "", 50, collection)
                            }
                        }
                    },
                    R.string.settings_commerce_check_can_send_gift to {
                        val v = NumValidator()
                        val gift = v.positiveLong(form.giftId, "check-can-send-gift", "gift id")
                        checked(v) {
                            run("check-can-send-gift") { it.checkCanSendGift(gift) }
                        }
                    },
                    R.string.settings_commerce_send_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "send-gift", allowSelf = false)
                        val gift = v.positiveLong(form.giftId, "send-gift", "gift id")
                        val text = form.text
                        val hideName = form.hideName
                        val includeUpgrade = form.includeUpgrade
                        checked(v) {
                            startPay(
                                PendingPay(
                                    kind = "gift",
                                    fetchLabel = "gift-payment-form",
                                    peer = peer,
                                    msg = 0,
                                    gift = gift,
                                    slug = "",
                                    text = text,
                                    hideName = hideName,
                                    includeUpgrade = includeUpgrade,
                                ),
                            ) {
                                it.getStarGiftPaymentForm(
                                    peer, gift, text, hideName, includeUpgrade,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_upgrade_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "upgrade-gift")
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "upgrade-gift",
                        )
                        val keepOriginal = form.keepOriginalDetails
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_upgrade_gift,
                                giftActionTemplate.format(
                                    peer.toString(), msg.toString(), saved.toString(), slug,
                                ),
                            ) {
                                run("upgrade-gift") {
                                    it.upgradeStarGift(peer, msg, saved, slug, keepOriginal)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_save_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "save-gift")
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "save-gift",
                        )
                        val unsave = form.unsave
                        checked(v) {
                            run("save-gift") {
                                it.saveStarGift(peer, msg, saved, slug, unsave)
                            }
                        }
                    },
                    R.string.settings_commerce_convert_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "convert-gift")
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "convert-gift",
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_convert_gift,
                                giftActionTemplate.format(
                                    peer.toString(), msg.toString(), saved.toString(), slug,
                                ),
                            ) {
                                run("convert-gift") {
                                    it.convertStarGift(peer, msg, saved, slug)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_transfer_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "transfer-gift")
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "transfer-gift",
                        )
                        val target = v.targetPeer(form.targetPeerId, "transfer-gift")
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_transfer_gift,
                                transferTemplate.format(
                                    peer.toString(), msg.toString(), saved.toString(), slug,
                                    target.toString(),
                                ),
                            ) {
                                run("transfer-gift") {
                                    it.transferStarGift(peer, msg, saved, slug, target)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_delete_gift to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "delete-gift")
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "delete-gift",
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_delete_gift,
                                giftActionTemplate.format(
                                    peer.toString(), msg.toString(), saved.toString(), slug,
                                ),
                            ) {
                                run("delete-gift") {
                                    it.deleteStarGift(peer, msg, saved, slug)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_collections to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "gift-collections")
                        checked(v) {
                            run("gift-collections") { it.getStarGiftCollections(peer) }
                        }
                    },
                    R.string.settings_commerce_create_collection to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "create-collection")
                        val title = v.requireText(form.text, "create-collection", "title")
                        checked(v) {
                            run("create-collection") {
                                it.createStarGiftCollection(peer, title)
                            }
                        }
                    },
                    R.string.settings_commerce_rename_collection to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "rename-collection")
                        val collection = v.positiveInt(
                            form.collectionId, "rename-collection", "collection id",
                        )
                        val title = v.requireText(form.text, "rename-collection", "title")
                        checked(v) {
                            run("rename-collection") {
                                it.renameStarGiftCollection(peer, collection, title)
                            }
                        }
                    },
                    R.string.settings_commerce_delete_collection to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "delete-collection")
                        val collection = v.positiveInt(
                            form.collectionId, "delete-collection", "collection id",
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_delete_collection,
                                peerActionTemplate.format(
                                    peer.toString(), collection.toString(),
                                ),
                            ) {
                                run("delete-collection") {
                                    it.deleteStarGiftCollection(peer, collection)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_add_to_collection to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "add-to-collection")
                        val collection = v.positiveInt(
                            form.collectionId, "add-to-collection", "collection id",
                        )
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "add-to-collection", peerIsIdentity = false,
                        )
                        checked(v) {
                            run("add-to-collection") {
                                it.updateStarGiftCollectionGifts(
                                    peer, collection, true, msg, saved, slug,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_remove_from_collection to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "remove-from-collection")
                        val collection = v.positiveInt(
                            form.collectionId, "remove-from-collection", "collection id",
                        )
                        val (msg, saved, slug) = v.giftIdentity(
                            peer, form.msgId, form.savedId, form.slug, "remove-from-collection", peerIsIdentity = false,
                        )
                        checked(v) {
                            run("remove-from-collection") {
                                it.updateStarGiftCollectionGifts(
                                    peer, collection, false, msg, saved, slug,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_reorder_collections to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "reorder-collections")
                        val order = v.order(
                            form.collectionOrder, "reorder-collections", "collection",
                        )
                        checked(v) {
                            run("reorder-collections") {
                                it.reorderStarGiftCollections(peer, order)
                            }
                        }
                    },
                ),
            )
        }

        item(key = "commerce-invoice-header") {
            SectionHeader(stringResource(R.string.settings_commerce_invoice))
        }
        item(key = "commerce-invoice-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_payment_form to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "payment-form")
                        val slug = form.slug
                        val msg = v.invoice(peer, form.msgId, slug, "payment-form")
                        checked(v) {
                            run("payment-form") { it.getPaymentForm(peer, msg, slug) }
                        }
                    },
                    R.string.settings_commerce_validate_info to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "validate-info")
                        val slug = form.slug
                        val msg = v.invoice(peer, form.msgId, slug, "validate-info")
                        val saveInfo = form.saveInfo
                        val name = form.name
                        val phone = form.phone
                        val email = form.email
                        val street = form.street
                        val streetLine2 = form.streetLine2
                        val city = form.city
                        val region = form.region
                        val country = form.country
                        val postCode = form.postCode
                        checked(v) {
                            run("validate-info") {
                                it.validateRequestedInfo(
                                    peer, msg, slug, saveInfo,
                                    name, phone, email, street, streetLine2,
                                    city, region, country, postCode,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_pay_stars to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "pay-stars")
                        val slug = form.slug
                        val msg = v.invoice(peer, form.msgId, slug, "pay-stars")
                        checked(v) {
                            startPay(
                                PendingPay(
                                    kind = "pay",
                                    fetchLabel = "payment-form",
                                    peer = peer,
                                    msg = msg,
                                    gift = 0L,
                                    slug = slug,
                                    text = "",
                                    hideName = false,
                                    includeUpgrade = false,
                                ),
                            ) {
                                it.getPaymentForm(peer, msg, slug)
                            }
                        }
                    },
                    R.string.settings_commerce_pay_provider to {
                        fail(
                            "FAILED provider-checkout: payment provider card entry and " +
                                "saved-credential SRP password are not integrated in this build",
                        )
                    },
                    R.string.settings_commerce_receipt to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "payment-receipt")
                        val msg = v.msg(form.msgId, "payment-receipt")
                        checked(v) {
                            run("payment-receipt") { it.getPaymentReceipt(peer, msg) }
                        }
                    },
                    R.string.settings_commerce_saved_info to {
                        run("saved-info") { it.getSavedPaymentInfo() }
                    },
                    R.string.settings_commerce_clear_saved_info to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_saved_info,
                            clearSavedTemplate,
                        ) {
                            run("clear-saved-info") { it.clearSavedPaymentInfo(true, true) }
                        }
                    },
                ),
            )
        }

        item(key = "commerce-business-header") {
            SectionHeader(stringResource(R.string.settings_commerce_business))
        }
        item(key = "commerce-business-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_quick_replies to {
                        run("quick-replies") { it.getQuickReplies() }
                    },
                    R.string.settings_commerce_create_quick_reply to {
                        val v = NumValidator()
                        val slug = v.requireText(form.slug, "create-quick-reply", "shortcut")
                        val text = v.requireText(form.text, "create-quick-reply", "message")
                        checked(v) {
                            run("create-quick-reply") { it.createQuickReply(slug, text) }
                        }
                    },
                    R.string.settings_commerce_edit_quick_reply to {
                        val v = NumValidator()
                        val shortcut = v.positiveInt(
                            form.shortcutId, "edit-quick-reply", "shortcut id",
                        )
                        val text = v.requireText(form.text, "edit-quick-reply", "shortcut")
                        checked(v) {
                            run("edit-quick-reply") {
                                it.editQuickReplyShortcut(shortcut, text)
                            }
                        }
                    },
                    R.string.settings_commerce_delete_quick_reply to {
                        val v = NumValidator()
                        val shortcut = v.positiveInt(
                            form.shortcutId, "delete-quick-reply", "shortcut id",
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_delete_quick_reply,
                                peerActionTemplate.format(shortcut.toString(), ""),
                            ) {
                                run("delete-quick-reply") {
                                    it.deleteQuickReplyShortcut(shortcut)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_send_quick_reply to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "send-quick-reply")
                        val shortcut = v.positiveInt(
                            form.shortcutId, "send-quick-reply", "shortcut id",
                        )
                        val msg = v.msg(form.msgId, "send-quick-reply")
                        checked(v) {
                            run("send-quick-reply") {
                                it.sendQuickReplyMessages(
                                    peer, shortcut,
                                    listOf(msg), listOf(System.nanoTime()),
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_reorder_quick_replies to {
                        val v = NumValidator()
                        val order = v.order(
                            form.shortcutOrder, "reorder-quick-replies", "shortcut",
                        )
                        checked(v) {
                            run("reorder-quick-replies") { it.reorderQuickReplies(order) }
                        }
                    },
                    R.string.settings_commerce_delete_quick_reply_messages to {
                        val v = NumValidator()
                        val shortcut = v.positiveInt(
                            form.shortcutId, "delete-quick-reply-messages", "shortcut id",
                        )
                        val msg = v.msg(form.msgId, "delete-quick-reply-messages")
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_delete_quick_reply_messages,
                                peerActionTemplate.format(
                                    shortcut.toString(), msg.toString(),
                                ),
                            ) {
                                run("delete-quick-reply-messages") {
                                    it.deleteQuickReplyMessages(shortcut, listOf(msg))
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_greeting to {
                        val v = NumValidator()
                        val shortcut = v.positiveInt(
                            form.shortcutId, "business-greeting", "shortcut id",
                        )
                        val days = v.nonNegativeInt(
                            form.noActivityDays, "business-greeting", "no activity days",
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_greeting,
                                recipientsTemplate.format("shortcut=$shortcut days=$days"),
                            ) {
                                run("business-greeting") {
                                    it.updateBusinessGreeting(shortcut, days, false, true)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_clear_greeting to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_greeting,
                            peerActionTemplate.format("business-greeting", "clear"),
                        ) {
                            run("clear-business-greeting") {
                                it.updateBusinessGreeting(0, 0, true, false)
                            }
                        }
                    },
                    R.string.settings_commerce_away to {
                        val v = NumValidator()
                        val shortcut = v.positiveInt(
                            form.shortcutId, "business-away", "shortcut id",
                        )
                        val schedule = if (form.awaySchedule == "custom") {
                            val start = v.positiveInt(
                                form.awayCustomStart, "business-away",
                                "custom start (unix seconds)",
                            )
                            val end = v.positiveInt(
                                form.awayCustomEnd, "business-away",
                                "custom end (unix seconds)",
                            )
                            if (v.ok && start >= end) {
                                v.failWith(
                                    "business-away",
                                    "custom schedule start $start must be before end $end",
                                )
                            }
                            "custom:$start:$end"
                        } else {
                            form.awaySchedule
                        }
                        val offlineOnly = form.offlineOnly
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_away,
                                recipientsTemplate.format(
                                    "shortcut=$shortcut schedule=$schedule offline_only=$offlineOnly",
                                ),
                            ) {
                                run("business-away") {
                                    it.updateBusinessAway(
                                        shortcut, schedule, offlineOnly, false, true,
                                    )
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_clear_away to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_away,
                            peerActionTemplate.format("business-away", "clear"),
                        ) {
                            run("clear-business-away") {
                                it.updateBusinessAway(0, "always", false, true, false)
                            }
                        }
                    },
                    R.string.settings_commerce_work_hours to {
                        val timezone = form.timezoneId
                        val text = form.text
                        run("business-work-hours") {
                            it.updateBusinessWorkHours(timezone, text, false)
                        }
                    },
                    R.string.settings_commerce_location to {
                        // Address may contain commas: only the first two
                        // fields are coordinates, the rest is the address.
                        val parts = form.text.split(",", limit = 3)
                        val latitude = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
                        val longitude = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
                        if (latitude == null || longitude == null) {
                            fail(
                                "FAILED business-location: text must be " +
                                    "'latitude,longitude,address'",
                            )
                        } else {
                            val address = parts.getOrNull(2)?.trim().orEmpty()
                            run("business-location") {
                                it.updateBusinessLocation(latitude, longitude, address, false)
                            }
                        }
                    },
                    R.string.settings_commerce_clear_work_hours to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_work_hours,
                            peerActionTemplate.format("business-work-hours", "clear"),
                        ) {
                            run("clear-business-work-hours") {
                                it.updateBusinessWorkHours("", "", true)
                            }
                        }
                    },
                    R.string.settings_commerce_clear_location to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_location,
                            peerActionTemplate.format("business-location", "clear"),
                        ) {
                            run("clear-business-location") {
                                it.updateBusinessLocation(0.0, 0.0, "", true)
                            }
                        }
                    },
                    R.string.settings_commerce_business_intro to {
                        val title = form.introTitle
                        val description = form.introDescription
                        if (title.isBlank() && description.isBlank()) {
                            fail(
                                "FAILED business-intro: title and description are both empty",
                            )
                        } else {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_business_intro,
                                businessIntroTemplate.format(title, description),
                            ) {
                                run("business-intro") {
                                    it.updateBusinessIntro(title, description, false)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_clear_business_intro to {
                        pendingConfirm = PendingConfirm(
                            R.string.settings_commerce_clear_business_intro,
                            peerActionTemplate.format("business-intro", "clear"),
                        ) {
                            run("clear-business-intro") {
                                it.updateBusinessIntro("", "", true)
                            }
                        }
                    },
                    R.string.settings_commerce_connected_bots to {
                        run("connected-bots") { it.getConnectedBots() }
                    },
                    R.string.settings_commerce_update_connected_bot to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "update-connected-bot", allowSelf = false,
                        )
                        val rights = form.text
                        val rightsEmpty = rights.split(",").all { it.isBlank() }
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_update_connected_bot,
                                if (rightsEmpty) {
                                    rightsEmptyTemplate.format(peer.toString()) + "\n" +
                                        recipientsTemplate.format("bot peer=$peer rights=")
                                } else {
                                    recipientsTemplate.format("bot peer=$peer rights=$rights")
                                },
                            ) {
                                run("update-connected-bot") {
                                    it.updateConnectedBot(peer, rights, false, true)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_disconnect_chatbot to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "disconnect-chatbot", allowSelf = false,
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_disconnect_chatbot,
                                peerActionTemplate.format(peer.toString(), "disconnect"),
                            ) {
                                run("disconnect-chatbot") {
                                    it.updateConnectedBot(peer, "", true, false)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_pause_connected_bot to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "pause-connected-bot", allowSelf = false,
                        )
                        checked(v) {
                            run("pause-connected-bot") {
                                it.toggleConnectedBotPaused(peer, true)
                            }
                        }
                    },
                    R.string.settings_commerce_resume_connected_bot to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "resume-connected-bot", allowSelf = false,
                        )
                        checked(v) {
                            run("resume-connected-bot") {
                                it.toggleConnectedBotPaused(peer, false)
                            }
                        }
                    },
                    R.string.settings_commerce_disable_peer_connected_bot to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "disable-peer-connected-bot", allowSelf = false,
                        )
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_disable_peer_connected_bot,
                                peerActionTemplate.format(peer.toString(), ""),
                            ) {
                                run("disable-peer-connected-bot") {
                                    it.disablePeerConnectedBot(peer)
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_paid_messages_price to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "paid-messages-price", allowSelf = false,
                        )
                        val stars = v.starsAmount(
                            form.amount, "paid-messages-price", allowZero = true,
                        )
                        checked(v) {
                            run("paid-messages-price") {
                                it.updatePaidMessagesPrice(peer, stars, false)
                            }
                        }
                    },
                    R.string.settings_commerce_paid_messages_revenue to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "paid-messages-revenue", allowSelf = false,
                        )
                        val parent = v.optionalParentPeer(
                            form.parentPeerId, "paid-messages-revenue",
                        )
                        checked(v) {
                            run("paid-messages-revenue") {
                                it.getPaidMessagesRevenue(peer, parent)
                            }
                        }
                    },
                    R.string.settings_commerce_paid_messages_exception to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "paid-messages-exception-off", allowSelf = false,
                        )
                        val refund = form.refundCharged
                        val parent = v.optionalParentPeer(
                            form.parentPeerId, "paid-messages-exception-off",
                        )
                        checked(v) {
                            run("paid-messages-exception-off") {
                                it.toggleNoPaidMessagesException(peer, false, refund, parent)
                            }
                        }
                    },
                    R.string.settings_commerce_paid_messages_require to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "paid-messages-exception-on", allowSelf = false,
                        )
                        val refund = form.refundCharged
                        val parent = v.optionalParentPeer(
                            form.parentPeerId, "paid-messages-exception-on",
                        )
                        checked(v) {
                            run("paid-messages-exception-on") {
                                it.toggleNoPaidMessagesException(peer, true, refund, parent)
                            }
                        }
                    },
                    R.string.settings_commerce_suggested_post_approve to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "suggested-post-approve")
                        val msg = v.msg(form.msgId, "suggested-post-approve")
                        checked(v) {
                            run("suggested-post-approve") {
                                it.toggleSuggestedPostApproval(peer, msg, false, null, null)
                            }
                        }
                    },
                    R.string.settings_commerce_suggested_post_approve_scheduled to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "suggested-post-approve-scheduled")
                        val msg = v.msg(form.msgId, "suggested-post-approve-scheduled")
                        val scheduleDate = v.positiveInt(
                            form.scheduleDate,
                            "suggested-post-approve-scheduled",
                            "schedule date (unix seconds)",
                        )
                        checked(v) {
                            run("suggested-post-approve-scheduled") {
                                it.toggleSuggestedPostApproval(
                                    peer, msg, false, scheduleDate, null,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_suggested_post_reject to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "suggested-post-reject")
                        val msg = v.msg(form.msgId, "suggested-post-reject")
                        val text = form.text
                        checked(v) {
                            run("suggested-post-reject") {
                                it.toggleSuggestedPostApproval(
                                    peer, msg, true, null, text.ifEmpty { null },
                                )
                            }
                        }
                    },
                ),
            )
        }

        item(key = "commerce-paid-header") {
            SectionHeader(stringResource(R.string.settings_commerce_paid))
        }
        item(key = "commerce-paid-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_paid_reaction to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "paid-reaction")
                        val msg = v.msg(form.msgId, "paid-reaction")
                        val count = v.paidReactionAmount(form.amount, "paid-reaction")
                        val anonymous = form.anonymous
                        val privacyPeer = v.optionalPrivacyPeer(
                            form.targetPeerId, "paid-reaction",
                        )
                        if (anonymous && privacyPeer != null) {
                            v.failWith(
                                "paid-reaction",
                                "anonymous and privacy peer are mutually exclusive",
                            )
                        }
                        checked(v) {
                            pendingConfirm = PendingConfirm(
                                R.string.settings_commerce_paid_reaction,
                                paidReactionTemplate.format(
                                    peer.toString(), msg.toString(), count.toString(),
                                    anonymous.toString(), privacyPeer?.toString().orEmpty(),
                                ),
                            ) {
                                run("paid-reaction") {
                                    it.sendPaidReaction(
                                        peer, msg, count, anonymous, privacyPeer,
                                    )
                                }
                            }
                        }
                    },
                    R.string.settings_commerce_paid_reaction_privacy to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "paid-reaction-privacy")
                        val msg = v.msg(form.msgId, "paid-reaction-privacy")
                        val anonymous = form.anonymous
                        val privacyPeer = v.optionalPrivacyPeer(
                            form.targetPeerId, "paid-reaction-privacy",
                        )
                        if (anonymous && privacyPeer != null) {
                            v.failWith(
                                "paid-reaction-privacy",
                                "anonymous and privacy peer are mutually exclusive",
                            )
                        }
                        checked(v) {
                            run("paid-reaction-privacy") {
                                it.togglePaidReactionPrivacy(
                                    peer, msg, anonymous, privacyPeer,
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_unlock_paid_media to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "unlock-paid-media")
                        val msg = v.msg(form.msgId, "unlock-paid-media")
                        checked(v) {
                            startPay(
                                PendingPay(
                                    kind = "unlock",
                                    fetchLabel = "unlock-paid-media-form",
                                    peer = peer,
                                    msg = msg,
                                    gift = 0L,
                                    slug = "",
                                    text = "",
                                    hideName = false,
                                    includeUpgrade = false,
                                ),
                            ) {
                                it.getPaymentForm(peer, msg, "")
                            }
                        }
                    },
                    R.string.settings_commerce_send_paid_media to {
                        val v = NumValidator()
                        val peer = v.peer(
                            form.peerId, "send-paid-media", allowSelf = false,
                        )
                        val stars = v.starsAmount(form.amount, "send-paid-media")
                        val caption = form.text
                        checked(v) {
                            pendingPaidMedia = PendingPaidMedia(peer, stars, caption)
                            paidMediaPicker.launch(arrayOf("image/*", "video/*"))
                        }
                    },
                ),
            )
        }

        item(key = "commerce-premium-header") {
            SectionHeader(stringResource(R.string.settings_commerce_premium))
        }
        item(key = "commerce-premium-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_premium_promo to {
                        run("premium-promo") { it.getPremiumPromo() }
                    },
                    R.string.settings_commerce_premium_gift_options to {
                        run("premium-gift-options") { it.getPremiumGiftCodeOptions() }
                    },
                    R.string.settings_commerce_stars_gift_options to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "stars-gift-options")
                        checked(v) {
                            run("stars-gift-options") { it.getStarsGiftOptions(peer) }
                        }
                    },
                    R.string.settings_commerce_check_gift_code to {
                        val v = NumValidator()
                        val slug = v.requireText(form.slug, "check-gift-code", "gift code")
                        checked(v) {
                            run("check-gift-code") { it.checkGiftCode(slug) }
                        }
                    },
                    R.string.settings_commerce_apply_gift_code to {
                        val v = NumValidator()
                        val slug = v.requireText(form.slug, "apply-gift-code", "gift code")
                        checked(v) {
                            run("apply-gift-code") { it.applyGiftCode(slug) }
                        }
                    },
                    R.string.settings_commerce_manage_premium to {
                        fail(
                            "FAILED manage-premium: subscription is managed by " +
                                "Google Play billing, not integrated in this build",
                        )
                    },
                    R.string.settings_commerce_buy_premium_store to {
                        fail(
                            "FAILED buy-premium: Google Play billing is not integrated in this build",
                        )
                    },
                ),
            )
        }

        item(key = "commerce-bot-header") {
            SectionHeader(stringResource(R.string.settings_commerce_bot))
        }
        item(key = "commerce-bot-actions") {
            CommerceActions(!state.loading, listOf(
                    R.string.settings_commerce_bot_menu_button to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "bot-menu-button", allowSelf = false)
                        checked(v) {
                            run("bot-menu-button") { it.getBotMenuButton(peer) }
                        }
                    },
                    R.string.settings_commerce_bot_app to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "bot-app", allowSelf = false)
                        val slug = v.requireText(form.slug, "bot-app", "app short name")
                        checked(v) {
                            run("bot-app") { it.getBotApp(peer, slug) }
                        }
                    },
                    R.string.settings_commerce_open_webapp to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "open-webapp", allowSelf = false)
                        val text = form.text
                        checked(v) {
                            webViewWarning = true
                            run("open-webapp") {
                                it.requestBotWebView(
                                    peer, peer, "webview", text, "", "", "android",
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_open_simple_webapp to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "open-simple-webapp", allowSelf = false)
                        val text = form.text
                        checked(v) {
                            webViewWarning = true
                            run("open-simple-webapp") {
                                it.requestBotWebView(
                                    peer, peer, "simple", text, "", "", "android",
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_open_main_webapp to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "open-main-webapp", allowSelf = false)
                        val text = form.text
                        checked(v) {
                            webViewWarning = true
                            run("open-main-webapp") {
                                it.requestBotWebView(
                                    peer, peer, "main", "", text, "", "android",
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_open_mini_app to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "open-mini-app", allowSelf = false)
                        val slug = v.requireText(form.slug, "open-mini-app", "app short name")
                        checked(v) {
                            webViewWarning = true
                            run("open-mini-app") {
                                it.requestBotWebView(
                                    peer, peer, "app", "", "", slug, "android",
                                )
                            }
                        }
                    },
                    R.string.settings_commerce_send_webview_data to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "send-webview-data", allowSelf = false)
                        val slug = v.requireText(form.slug, "send-webview-data", "button text")
                        val text = form.text
                        checked(v) {
                            run("send-webview-data") {
                                it.sendWebViewData(peer, slug, text)
                            }
                        }
                    },
                    R.string.settings_commerce_game_scores to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "game-scores")
                        val msg = v.msg(form.msgId, "game-scores")
                        checked(v) {
                            run("game-scores") { it.getGameHighScores(peer, msg, 0) }
                        }
                    },
                    R.string.settings_commerce_url_auth to {
                        val v = NumValidator()
                        val peer = v.peer(form.peerId, "url-auth")
                        val msg = v.msg(form.msgId, "url-auth", required = false)
                        val text = form.text
                        checked(v) {
                            run("url-auth") {
                                it.requestUrlAuth(peer, msg, -1, text)
                            }
                        }
                    },
                ),
            )
        }
    }
}

@Composable
private fun CommerceField(value: String, onValueChange: (String) -> Unit, labelRes: Int) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommerceActions(enabled: Boolean, actions: List<Pair<Int, () -> Unit>>) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        actions.forEach { (labelRes, onClick) ->
            Button(onClick = onClick, enabled = enabled) { Text(stringResource(labelRes)) }
        }
    }
}

/** Copies the picked photo/video into cache for the native upload pipeline. */
private fun copyPaidMediaToCache(
    context: android.content.Context,
    uri: Uri,
    caption: String,
): UploadItem {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri).orEmpty()
    val kind = when {
        mimeType.startsWith("image/") -> "photo"
        mimeType.startsWith("video/") -> "video"
        else -> error("paid-media-kind: picked file type '$mimeType' is not a photo or video")
    }
    var displayName = ""
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            displayName = cursor.getString(0).orEmpty()
        }
    }
    if (displayName.isBlank()) {
        displayName = uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }
    // The display name is attacker-controlled: strip any path, parent
    // references and control characters before it touches the filesystem.
    displayName = displayName
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
        .trim()
        .trimStart('.')
    if (displayName.isBlank() || displayName == "." || displayName == "..") {
        displayName = if (kind == "photo") "paid-media.jpg" else "paid-media.mp4"
    }
    val dir = File(context.cacheDir, "paid-media").apply { mkdirs() }
    val file = File(dir, displayName)
    if (file.canonicalFile.parentFile != dir.canonicalFile) {
        error("paid-media-file-name: display name escapes the paid media cache")
    }
    val input = resolver.openInputStream(uri)
        ?: error("paid-media-upload: cannot open picked file")
    input.use { stream ->
        file.outputStream().use { output -> stream.copyTo(output) }
    }
    var width = 0
    var height = 0
    var duration = 0
    if (kind == "photo") {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        width = bounds.outWidth
        height = bounds.outHeight
    } else {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
            )?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
            )?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION,
            )?.toLongOrNull() ?: 0L
            duration = ((durationMs + 999L) / 1000L).toInt()
            if (durationMs <= 0L) duration = 0
        } finally {
            retriever.release()
        }
    }
    if (width <= 0 || height <= 0) {
        error("paid-media-dimensions: width $width and height $height must be positive")
    }
    if (kind == "video" && duration <= 0) {
        error("paid-media-duration: duration $duration must be positive")
    }
    return UploadItem(
        path = file.absolutePath,
        kind = kind,
        mimeType = mimeType,
        fileName = displayName,
        caption = caption,
        duration = duration,
        width = width,
        height = height,
        randomId = System.nanoTime(),
    )
}
