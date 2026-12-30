package id.vern.zetagram.feature.settings.ui

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.ControlMotion
import id.vern.zetagram.core.ui.components.EmojiStatusMark
import id.vern.zetagram.core.ui.components.PeerAvatar
import id.vern.zetagram.core.ui.components.RollingNumberText
import id.vern.zetagram.core.ui.components.animationsEnabled
import id.vern.zetagram.core.ui.components.listItemMotion
import id.vern.zetagram.core.ui.components.listStaggerDelayMillis
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.components.verticalScrollWithFadingEdges
import java.io.File
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.CommerceRow
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.announcementCard
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SectionHeader
import id.vern.zetagram.core.ui.components.SettingsTile
import id.vern.zetagram.feature.settings.CommerceStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.core.ui.components.AppDatePickerDialog

// ---------------------------------------------------------------------------
// Human UI for Stars, gifts, invoices, Premium and Telegram Business.
// Everything the user acts on is picked from a real server list (chats,
// contacts, gift catalog, saved gifts, collections, quick replies, invoice
// messages in a chat). No raw peer/message/gift/collection/shortcut ids are
// ever typed or shown. Store billing (Play) and external TON wallets are
// not shown at all.
// ---------------------------------------------------------------------------

private data class PeerChoice(
    val id: Long,
    val title: String,
    val subtitle: String,
    val isBot: Boolean,
    val isChannel: Boolean,
    val isGroup: Boolean,
)

private enum class PeerFilter { ALL, PEOPLE, USERS, BOTS, CHANNELS, GROUPS_AND_CHANNELS }

private fun peerChoices(
    state: CommerceStore.State,
    filter: PeerFilter,
    selfTitle: String?,
    botLabel: String,
    channelLabel: String,
    groupLabel: String,
): List<PeerChoice> {
    val byId = LinkedHashMap<Long, PeerChoice>()
    if (selfTitle != null) {
        byId[0L] = PeerChoice(0L, selfTitle, "", isBot = false, isChannel = false, isGroup = false)
    }
    for (chat in state.chats) {
        val subtitle = when {
            chat.isBot -> botLabel
            chat.isChannel -> channelLabel
            chat.isGroup -> groupLabel
            else -> chat.lastMessagePreview.orEmpty()
        }
        byId[chat.id.value] = PeerChoice(
            chat.id.value, chat.title, subtitle, chat.isBot, chat.isChannel, chat.isGroup,
        )
    }
    for (contact in state.contacts) {
        if (contact.id.value in byId) continue
        val subtitle = contact.username?.let { "@$it" } ?: when {
            contact.isBot -> botLabel
            contact.isChannel -> channelLabel
            contact.isGroup -> groupLabel
            else -> ""
        }
        byId[contact.id.value] = PeerChoice(
            contact.id.value, contact.title, subtitle,
            contact.isBot, contact.isChannel, contact.isGroup,
        )
    }
    return byId.values.filter { peer ->
        when (filter) {
            PeerFilter.ALL -> true
            PeerFilter.PEOPLE -> !peer.isChannel && !peer.isGroup
            PeerFilter.USERS -> !peer.isChannel && !peer.isGroup && !peer.isBot
            PeerFilter.BOTS -> peer.isBot
            PeerFilter.CHANNELS -> peer.isChannel
            PeerFilter.GROUPS_AND_CHANNELS -> peer.isChannel || peer.isGroup
        }
    }
}

private fun peerTitle(state: CommerceStore.State, peerId: Long, selfTitle: String): String {
    if (peerId == 0L) return selfTitle
    return state.chats.firstOrNull { it.id.value == peerId }?.title
        ?: state.contacts.firstOrNull { it.id.value == peerId }?.title
        ?: selfTitle
}

/** Parses the `key=value key=value` encoding used in [CommerceRow.extra]. */
private fun extraMap(extra: String): Map<String, String> =
    extra.split(' ').mapNotNull { token ->
        val eq = token.indexOf('=')
        if (eq <= 0) null else token.substring(0, eq) to token.substring(eq + 1)
    }.toMap()

private fun Map<String, String>.bool(key: String): Boolean = this[key] == "true"
private fun Map<String, String>.long(key: String): Long = this[key]?.toLongOrNull() ?: 0L
private fun Map<String, String>.int(key: String): Int = this[key]?.toIntOrNull() ?: 0

private fun dateText(unixSeconds: Long): String =
    if (unixSeconds <= 0) "" else DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM, DateFormat.SHORT,
    ).format(Date(unixSeconds * 1000))

private fun dateOnlyText(unixSeconds: Long): String =
    if (unixSeconds <= 0) "" else DateFormat.getDateInstance(DateFormat.MEDIUM)
        .format(Date(unixSeconds * 1000))

/** Fiat amounts arrive in minor units; Stars/TON are whole units. */
private fun moneyText(amountMinor: Long, currency: String): String {
    if (currency == "XTR") return "$amountMinor Stars"
    if (currency == "TON") return "$amountMinor TON"
    val format = NumberFormat.getCurrencyInstance()
    return try {
        format.currency = Currency.getInstance(currency)
        format.format(amountMinor / 100.0)
    } catch (_: IllegalArgumentException) {
        "${amountMinor / 100}.${(amountMinor % 100).toString().padStart(2, '0')} $currency"
    }
}

private fun starsBalanceText(balance: Long, nanos: Int): String =
    if (nanos == 0) balance.toString()
    else "$balance.${nanos.toString().padStart(9, '0').trimEnd('0')}"

private data class SavedGift(
    val row: CommerceRow,
    val title: String,
    val slug: String,
    val unique: Boolean,
    val msgId: Int,
    val savedId: Long,
    val canUpgrade: Boolean,
    val unsaved: Boolean,
    val convertStars: Long,
    val upgradeStars: Long,
    val transferStars: Long,
    val date: Long,
    val collectionIds: List<Int>,
) {
    /** Exactly one identity, preferring the saved id of the owning peer. */
    fun identity(): Triple<Int, Long, String> = when {
        savedId != 0L -> Triple(0, savedId, "")
        slug.isNotEmpty() -> Triple(0, 0L, slug)
        else -> Triple(msgId, 0L, "")
    }
}

private fun parseSavedGift(row: CommerceRow, fallbackTitle: String): SavedGift {
    val extra = extraMap(row.extra)
    val unique = row.extra.startsWith("unique")
    return SavedGift(
        row = row,
        title = row.title.ifBlank { fallbackTitle },
        slug = if (unique) row.subtitle else "",
        unique = unique,
        msgId = extra.int("msg_id"),
        savedId = extra.long("saved_id"),
        canUpgrade = extra.bool("can_upgrade"),
        unsaved = extra.bool("unsaved"),
        convertStars = extra.long("convert_stars"),
        upgradeStars = extra.long("upgrade_stars"),
        transferStars = extra.long("transfer_stars"),
        date = extra.long("date"),
        collectionIds = extra["collections"].orEmpty()
            .split(',').mapNotNull { it.toIntOrNull() },
    )
}

private suspend fun <T> Outcome<T>.andThen(block: suspend () -> Outcome<*>): Outcome<*> =
    when (this) {
        is Outcome.Err -> this
        is Outcome.Ok -> block()
    }

@Composable
private fun CommerceTile(
    title: String,
    subtitle: String? = null,
    subtitleContent: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    position: ItemPosition = ItemPosition.STANDALONE,
    onClick: (() -> Unit)? = null,
) {
    SettingsTile(
        icon = Icons.Outlined.CardGiftcard,
        title = title,
        subtitle = subtitle?.takeIf { it.isNotBlank() },
        subtitleContent = subtitleContent,
        iconColor = MaterialTheme.colorScheme.primary,
        position = position,
        onClick = onClick,
        enabled = enabled,
    )
}

/**
 * A balance subtitle whose digits roll when the value changes, in the
 * exact style the plain subtitle text used, so the tile layout is
 * unchanged.
 */
@Composable
private fun RollingBalanceSubtitle(value: Long, format: (Long) -> String) {
    RollingNumberText(
        value = value,
        format = format,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Grouped-card position so stacked rows form one card instead of overlapping corners. */
private fun commercePosition(index: Int, size: Int): ItemPosition = when {
    size <= 1 -> ItemPosition.STANDALONE
    index == 0 -> ItemPosition.TOP
    index == size - 1 -> ItemPosition.BOTTOM
    else -> ItemPosition.MIDDLE
}

/**
 * Real gift artwork: the sticker document the server sent with the gift,
 * downloaded through the same document path as sticker-pack previews and
 * rendered by [EmojiStatusMark] (animated TGS/WebM keep animating). A missing
 * document or a failed download is a named FAILED, never a generic icon
 * presented as the gift image.
 */
@Composable
private fun GiftArtwork(
    row: CommerceRow,
    state: CommerceStore.State,
    size: Dp,
) {
    val documentId = row.stickerDocumentId
    val path = state.giftImages[documentId]
    Box(
        Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        when {
            documentId == 0L -> Text(
                stringResource(
                    R.string.settings_commerce_failed,
                    "gift-catalog-image: server sent no sticker document",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            path != null -> EmojiStatusMark(file = File(path), size = size)

            state.errors["gift-image-$documentId"] != null -> Text(
                stringResource(
                    R.string.settings_commerce_failed,
                    "gift-catalog-image: ${state.errors["gift-image-$documentId"]}",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            else -> CircularProgressIndicator(Modifier.size(24.dp))
        }
    }
}

/** Telegram-style gift grid: three cards per row, artwork, name, Stars price. */
@Composable
private fun GiftGrid(
    rows: List<CommerceRow>,
    state: CommerceStore.State,
    detail: @Composable (CommerceRow) -> String,
    enabled: (CommerceRow) -> Boolean,
    onClick: (CommerceRow) -> Unit,
) {
    val fallback = stringResource(R.string.settings_commerce_star_gift)
    val animations = animationsEnabled()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.chunked(3).forEachIndexed { rowIndex, chunk ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chunk.forEachIndexed { columnIndex, row ->
                    val index = rowIndex * 3 + columnIndex
                    var shown by remember(row.id, row.stickerDocumentId) {
                        mutableStateOf(false)
                    }
                    LaunchedEffect(row.id, row.stickerDocumentId, animations) {
                        if (animations) {
                            delay(listStaggerDelayMillis(index).toLong())
                        }
                        shown = true
                    }
                    // Animations off: the cell is simply there, at rest
                    // from the first frame, with no delay or morph.
                    val cellShown = shown || !animations
                    // Stagger morphs scale and rise only, never alpha:
                    // fading cells in from transparent over the page
                    // background flashed on page open. The cell keeps its
                    // full layout size from the first frame, so rows below
                    // never shift while the delay runs.
                    val cellProgress by animateFloatAsState(
                        targetValue = if (cellShown) 1f else 0f,
                        animationSpec = if (animations) ControlMotion.morph() else snap(),
                        label = "giftCellProgress",
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val clickable = enabled(row)
                        Surface(
                            onClick = { onClick(row) },
                            enabled = clickable && cellShown,
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().fillMaxHeight()
                                .graphicsLayer {
                                    val scale = 0.9f + 0.1f * cellProgress
                                    scaleX = scale
                                    scaleY = scale
                                    translationY = (1f - cellProgress) * 16.dp.toPx()
                                }
                                .alpha(if (clickable) 1f else 0.5f),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GiftArtwork(row, state, size = 72.dp)
                                Text(
                                    row.title.ifBlank { fallback },
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    detail(row),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SectionError(state: CommerceStore.State, vararg keys: String) {
    for (key in keys) {
        state.errors[key]?.let { error ->
            Text(
                stringResource(R.string.settings_commerce_failed, error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SectionLoading(state: CommerceStore.State, vararg keys: String) {
    if (keys.any { state.isBusy(it) }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.settings_commerce_loading))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionButtons(
    enabled: Boolean,
    actions: List<Pair<String, () -> Unit>>,
) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        actions.forEach { (label, onClick) ->
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                // One button fills the width; two share it with a gap.
                // Longer action rows keep their natural width and wrap.
                modifier = if (actions.size <= 2) Modifier.weight(1f) else Modifier,
            ) { Text(label) }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun HumanField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (password) {
            PasswordVisualTransformation()
        } else {
            androidx.compose.ui.text.input.VisualTransformation.None
        },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private data class PickerItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val showAvatar: Boolean = false,
)

@Composable
private fun PickerDialog(
    title: String,
    items: List<PickerItem>,
    emptyText: String,
    onDismiss: () -> Unit,
    onPick: (PickerItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = items.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.subtitle.contains(query, ignoreCase = true)
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                HumanField(
                    query, { query = it },
                    stringResource(R.string.settings_commerce_search),
                )
                if (shown.isEmpty()) {
                    EmptyText(emptyText)
                } else {
                    val listState = rememberLazyListState()
                    LazyColumn(Modifier.heightIn(max = 420.dp).verticalFadingEdges(listState), state = listState) {
                        items(shown, key = { it.key }) { item ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onPick(item) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (item.showAvatar) {
                                    PeerAvatar(title = item.title, size = 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.subtitle.isNotBlank()) {
                                        Text(
                                            item.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_commerce_cancel))
            }
        },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_commerce_cancel))
            }
        },
    )
}

@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    confirmLabel: String,
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            HumanField(value, { value = it }, label, singleLine = singleLine)
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(value.trim()) },
                enabled = value.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_commerce_cancel))
            }
        },
    )
}

/** Business chatbot rights, in the order Telegram shows them. */
private val botRights = listOf(
    "reply" to R.string.settings_commerce_right_reply,
    "read_messages" to R.string.settings_commerce_right_read_messages,
    "delete_sent_messages" to R.string.settings_commerce_right_delete_sent,
    "delete_received_messages" to R.string.settings_commerce_right_delete_received,
    "edit_name" to R.string.settings_commerce_right_edit_name,
    "edit_bio" to R.string.settings_commerce_right_edit_bio,
    "edit_profile_photo" to R.string.settings_commerce_right_edit_photo,
    "edit_username" to R.string.settings_commerce_right_edit_username,
    "view_gifts" to R.string.settings_commerce_right_view_gifts,
    "sell_gifts" to R.string.settings_commerce_right_sell_gifts,
    "change_gift_settings" to R.string.settings_commerce_right_gift_settings,
    "transfer_and_upgrade_gifts" to R.string.settings_commerce_right_transfer_gifts,
    "transfer_stars" to R.string.settings_commerce_right_transfer_stars,
    "manage_stories" to R.string.settings_commerce_right_manage_stories,
)

private class PeerPickerRequest(
    val title: String,
    val filter: PeerFilter,
    val includeSelf: Boolean,
    val onPick: (PeerChoice) -> Unit,
)

private class MessagePickerRequest(
    val title: String,
    val kinds: Set<String>?,
    val chatFilter: PeerFilter,
    val onPick: (PeerChoice, Message) -> Unit,
)

private class ConfirmRequest(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val action: () -> Unit,
)

private class TextRequest(
    val title: String,
    val label: String,
    val initial: String,
    val confirmLabel: String,
    val singleLine: Boolean = true,
    val onSubmit: (String) -> Unit,
)

/** Frozen checkout identity: exactly what was picked, never re-read later. */
private class CollectionPickRequest(
    val title: String,
    val onPick: (CommerceRow) -> Unit,
)

private data class Checkout(
    val peerId: Long,
    val peerTitle: String,
    val msgId: Int,
    val slug: String,
    val giftId: Long = 0L,
    val giftTitle: String = "",
    val message: String = "",
    val hideName: Boolean = false,
    val includeUpgrade: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CommerceSettings(
    state: CommerceStore.State,
    innerPadding: PaddingValues,
    onIntent: (CommerceStore.Intent) -> Unit,
    modifier: Modifier = Modifier,
    // Server-reported Premium status; null = unknown, hides nothing.
    isPremium: Boolean? = null,
) {
    // Telegram Business (quick replies, greeting, away, hours, location,
    // intro) is Premium; connected bots and buying Premium stay for free.
    val businessVisible = isPremium != false
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val selfTitle = stringResource(R.string.settings_commerce_my_account)
    val doneText = stringResource(R.string.settings_commerce_done)
    val paidText = stringResource(R.string.settings_commerce_paid_notice)
    val openUrlFailed = stringResource(R.string.settings_commerce_open_url_failed)

    fun run(
        key: String,
        notice: String? = null,
        action: suspend (MtprotoClient) -> Outcome<*>,
        apply: (CommerceStore.State, Any?) -> CommerceStore.State = { s, _ -> s },
    ) = onIntent(CommerceStore.Intent.Run(key, notice, action, apply))

    fun fail(key: String, message: String) =
        onIntent(CommerceStore.Intent.Failed(key, message))

    fun openUrl(url: String) {
        runCatching { uriHandler.openUri(url) }.onFailure { error ->
            fail("open-url", openUrlFailed.format(error.message ?: error.javaClass.simpleName))
        }
    }

    // -- Loaders (each section loads independently; errors stay per section)
    fun loadChats() = run("chats", action = { it.getChats() },
        apply = { s, v -> s.copy(chats = v as List<Chat>) })
    fun loadContacts() = run("contacts", action = { it.getContacts() },
        apply = { s, v -> s.copy(contacts = v as List<id.vern.zetagram.core.models.SearchPeer>) })
    fun loadStars(peerId: Long, title: String) {
        run("stars", action = { it.getStarsStatus(peerId, false) },
            apply = { s, v ->
                s.copy(
                    starsPeerId = peerId, starsPeerTitle = title,
                    stars = v as id.vern.zetagram.core.models.StarsStatus,
                )
            })
        run("ton", action = { it.getStarsStatus(peerId, true) },
            apply = { s, v -> s.copy(ton = v as id.vern.zetagram.core.models.StarsStatus) })
        run("transactions", action = { it.getStarsTransactions(peerId, false, false, false, "", 50) },
            apply = { s, v -> s.copy(transactions = v as id.vern.zetagram.core.models.StarsStatus) })
        run("subscriptions", action = { it.getStarsSubscriptions(peerId, "") },
            apply = { s, v -> s.copy(subscriptions = v as id.vern.zetagram.core.models.StarsStatus) })
        run("saved-gifts", action = { it.getSavedStarGifts(peerId, "", 50, null) },
            apply = { s, v -> s.copy(savedGifts = v as List<CommerceRow>) })
        run("collections", action = { it.getStarGiftCollections(peerId) },
            apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
    }
    fun loadCatalog() = run("catalog", action = { it.getStarGifts(0) },
        apply = { s, v -> s.copy(giftCatalog = v as List<CommerceRow>) })
    fun loadQuickReplies() = run("quick-replies", action = { it.getQuickReplies() },
        apply = { s, v -> s.copy(quickReplies = v as List<CommerceRow>) })
    fun loadBusiness() = run("business", action = { it.getBusinessSettings() },
        apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
    fun loadBots() = run("bots", action = { it.getConnectedBots() },
        apply = { s, v -> s.copy(connectedBots = v as List<CommerceRow>) })
    fun loadPremium() = run("premium", action = { it.getPremiumPromo() },
        apply = { s, v -> s.copy(premiumPromo = v as List<CommerceRow>) })
    fun loadSavedInfo() = run("saved-info", action = { it.getSavedPaymentInfo() },
        apply = { s, v -> s.copy(savedPaymentInfo = v as CommerceRow) })

    fun loadGiftImage(documentId: Long) {
        if (documentId == 0L || documentId in state.giftImages ||
            state.isBusy("gift-image-$documentId") ||
            state.errors.containsKey("gift-image-$documentId")
        ) {
            return
        }
        val dest = File(context.cacheDir, "gift-sticker-$documentId")
        run("gift-image-$documentId", action = { client ->
            if (dest.isFile && dest.length() > 0) {
                Outcome.Ok(dest.absolutePath)
            } else {
                val temp = File(context.cacheDir, "gift-sticker-$documentId.part")
                when (val result = client.downloadCustomEmoji(documentId, temp.absolutePath)) {
                    is Outcome.Err -> result
                    is Outcome.Ok -> {
                        val downloaded = File(result.value)
                        if (!downloaded.isFile || downloaded.length() == 0L) {
                            Outcome.Err(
                                "FAILED gift-catalog-image: download produced no file",
                            )
                        } else if (downloaded.renameTo(dest) ||
                            runCatching {
                                downloaded.copyTo(dest, overwrite = true)
                                downloaded.delete()
                                true
                            }.getOrDefault(false)
                        ) {
                            Outcome.Ok(dest.absolutePath)
                        } else {
                            Outcome.Err(
                                "FAILED gift-catalog-image: could not store downloaded sticker",
                            )
                        }
                    }
                }
            }
        }, apply = { s, v ->
            s.copy(giftImages = s.giftImages + (documentId to v as String))
        })
    }

    LaunchedEffect(state.giftCatalog, state.savedGifts) {
        (state.giftCatalog + state.savedGifts)
            .map { it.stickerDocumentId }
            .distinct()
            .forEach { loadGiftImage(it) }
    }

    LaunchedEffect(Unit) {
        loadChats()
        loadContacts()
        loadStars(0L, selfTitle)
        loadCatalog()
        loadBots()
        loadPremium()
        loadSavedInfo()
    }

    LaunchedEffect(businessVisible) {
        if (businessVisible) {
            loadQuickReplies()
            loadBusiness()
        }
    }

    // -- Dialog state
    var peerPicker by remember { mutableStateOf<PeerPickerRequest?>(null) }
    var messagePicker by remember { mutableStateOf<MessagePickerRequest?>(null) }
    var messagePickerChat by remember { mutableStateOf<PeerChoice?>(null) }
    var confirm by remember { mutableStateOf<ConfirmRequest?>(null) }
    var textRequest by remember { mutableStateOf<TextRequest?>(null) }
    var checkout by remember { mutableStateOf<Checkout?>(null) }
    var dateTimePick by remember { mutableStateOf<((Long) -> Unit)?>(null) }

    fun pickPeer(
        title: String,
        filter: PeerFilter,
        includeSelf: Boolean = false,
        onPick: (PeerChoice) -> Unit,
    ) {
        peerPicker = PeerPickerRequest(title, filter, includeSelf, onPick)
    }

    fun pickMessage(
        title: String,
        kinds: Set<String>?,
        chatFilter: PeerFilter = PeerFilter.ALL,
        onPick: (PeerChoice, Message) -> Unit,
    ) {
        messagePickerChat = null
        messagePicker = MessagePickerRequest(title, kinds, chatFilter, onPick)
    }

    fun startCheckout(request: Checkout) {
        checkout = request
        onIntent(CommerceStore.Intent.ClearCheckout)
        if (request.giftId != 0L) {
            run("checkout", action = { client ->
                client.checkCanSendGift(request.giftId).andThen {
                    client.getStarGiftPaymentForm(
                        request.peerId, request.giftId, request.message,
                        request.hideName, request.includeUpgrade,
                    )
                }
            }, apply = { s, v ->
                s.copy(paymentForm = v as id.vern.zetagram.core.models.PaymentForm)
            })
        } else {
            run("checkout", action = {
                it.getPaymentForm(request.peerId, request.msgId, request.slug)
            }, apply = { s, v ->
                s.copy(paymentForm = v as id.vern.zetagram.core.models.PaymentForm)
            })
        }
    }

    // -- Pickers and generic dialogs
    peerPicker?.let { request ->
        val choices = peerChoices(
            state, request.filter,
            selfTitle = if (request.includeSelf) selfTitle else null,
            botLabel = stringResource(R.string.settings_commerce_bot_label),
            channelLabel = stringResource(R.string.settings_commerce_channel_label),
            groupLabel = stringResource(R.string.settings_commerce_group_label),
        )
        PickerDialog(
            title = request.title,
            items = choices.map {
                PickerItem(it.id.toString(), it.title, it.subtitle, showAvatar = true)
            },
            emptyText = stringResource(R.string.settings_commerce_no_chats),
            onDismiss = { peerPicker = null },
            onPick = { item ->
                peerPicker = null
                choices.firstOrNull { it.id.toString() == item.key }?.let(request.onPick)
            },
        )
    }

    messagePicker?.let { request ->
        val chat = messagePickerChat
        if (chat == null) {
            val choices = peerChoices(
                state, request.chatFilter, selfTitle = null,
                botLabel = stringResource(R.string.settings_commerce_bot_label),
                channelLabel = stringResource(R.string.settings_commerce_channel_label),
                groupLabel = stringResource(R.string.settings_commerce_group_label),
            )
            PickerDialog(
                title = request.title,
                items = choices.map {
                    PickerItem(it.id.toString(), it.title, it.subtitle, showAvatar = true)
                },
                emptyText = stringResource(R.string.settings_commerce_no_chats),
                onDismiss = { messagePicker = null },
                onPick = { item ->
                    val picked = choices.firstOrNull { it.id.toString() == item.key }
                    if (picked != null) {
                        messagePickerChat = picked
                        run("picker-messages", action = {
                            it.getHistory(PeerId(picked.id), 50)
                        }, apply = { s, v ->
                            s.copy(
                                pickerChatId = picked.id,
                                pickerMessages = v as List<Message>,
                            )
                        })
                    }
                },
            )
        } else {
            val messages = if (state.pickerChatId == chat.id) {
                state.pickerMessages.filter {
                    request.kinds == null || it.mediaKind in request.kinds
                }
            } else {
                emptyList()
            }
            val invoiceLabel = stringResource(R.string.settings_commerce_invoice_label)
            val paidMediaLabel = stringResource(R.string.settings_commerce_paid_media_label)
            val gameLabel = stringResource(R.string.settings_commerce_game_label)
            val messageLabel = stringResource(R.string.settings_commerce_message_label)
            PickerDialog(
                title = chat.title,
                items = messages.map { message ->
                    val card = message.announcementCard
                    val title = message.text?.takeIf { it.isNotBlank() }
                        ?: card?.title?.takeIf { it.isNotBlank() }
                        ?: when (message.mediaKind) {
                            "invoice" -> invoiceLabel
                            "paid_media" -> paidMediaLabel
                            "game" -> gameLabel
                            else -> messageLabel
                        }
                    val detail = listOf(
                        card?.description.orEmpty(),
                        if (card != null && card.stars > 0) "${card.stars} Stars" else "",
                        dateText(message.date),
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    PickerItem(message.id.id.toString(), title, detail)
                },
                emptyText = if (state.isBusy("picker-messages")) {
                    stringResource(R.string.settings_commerce_loading)
                } else {
                    stringResource(R.string.settings_commerce_no_messages)
                },
                onDismiss = { messagePicker = null; messagePickerChat = null },
                onPick = { item ->
                    val message = messages.firstOrNull { it.id.id.toString() == item.key }
                    messagePicker = null
                    messagePickerChat = null
                    if (message != null) request.onPick(chat, message)
                },
            )
        }
    }

    confirm?.let { request ->
        ConfirmDialog(
            title = request.title,
            body = request.body,
            confirmLabel = request.confirmLabel,
            onDismiss = { confirm = null },
            onConfirm = { confirm = null; request.action() },
        )
    }

    textRequest?.let { request ->
        TextInputDialog(
            title = request.title,
            label = request.label,
            initial = request.initial,
            confirmLabel = request.confirmLabel,
            singleLine = request.singleLine,
            onDismiss = { textRequest = null },
            onSubmit = { value -> textRequest = null; request.onSubmit(value) },
        )
    }

    dateTimePick?.let { onPick ->
        DateTimePickerDialog(
            onDismiss = { dateTimePick = null },
            onPick = { seconds -> dateTimePick = null; onPick(seconds) },
        )
    }

    checkout?.let { request ->
        CheckoutDialog(
            state = state,
            request = request,
            onDismiss = {
                checkout = null
                onIntent(CommerceStore.Intent.ClearCheckout)
            },
            onValidate = { info ->
                run("validate-info", action = {
                    it.validateRequestedInfo(
                        request.peerId, request.msgId, request.slug, info.save,
                        info.name, info.phone, info.email, info.street, info.streetLine2,
                        info.city, info.region, info.country, info.postCode,
                    )
                }, apply = { s, v ->
                    s.copy(validatedInfo = v as id.vern.zetagram.core.models.ValidatedPaymentInfo)
                })
            },
            onPayStars = {
                val form = state.paymentForm ?: return@CheckoutDialog
                checkout = null
                val peerId = state.starsPeerId
                run("pay", notice = paidText, action = { client ->
                    val paid = if (request.giftId != 0L) {
                        client.sendStarGiftForm(
                            form.formId, request.peerId, request.giftId, request.message,
                            request.hideName, request.includeUpgrade,
                        )
                    } else {
                        client.sendStarsPaymentForm(
                            form.formId, request.peerId, request.msgId, request.slug,
                        )
                    }
                    when (paid) {
                        is Outcome.Err -> paid
                        is Outcome.Ok -> when (
                            val status = client.getStarsStatus(peerId, false)
                        ) {
                            is Outcome.Err -> Outcome.Ok(listOf(paid.value, null))
                            is Outcome.Ok -> Outcome.Ok(listOf(paid.value, status.value))
                        }
                    }
                }, apply = { s, v ->
                    val parts = v as List<*>
                    val result = parts[0] as id.vern.zetagram.core.models.PaymentResult
                    val status = parts[1] as id.vern.zetagram.core.models.StarsStatus?
                    s.copy(
                        paymentForm = null, validatedInfo = null,
                        openUrl = result.url, stars = status ?: s.stars,
                    )
                })
            },
            onPayCard = { cardId, password, shippingOptionId ->
                val form = state.paymentForm ?: return@CheckoutDialog
                checkout = null
                run("pay", notice = paidText, action = { client ->
                    client.sendPaymentForm(
                        form.formId, request.peerId, request.msgId, request.slug,
                        state.validatedInfo?.id, shippingOptionId, cardId, password, 0L,
                    )
                }, apply = { s, v ->
                    val result = v as id.vern.zetagram.core.models.PaymentResult
                    s.copy(paymentForm = null, validatedInfo = null, openUrl = result.url)
                })
            },
            onOpenProvider = { url -> openUrl(url) },
        )
    }

    // -- Section dialog state
    var sendGiftRow by remember { mutableStateOf<CommerceRow?>(null) }
    var savedGiftRow by remember { mutableStateOf<CommerceRow?>(null) }
    var collectionRow by remember { mutableStateOf<CommerceRow?>(null) }
    var quickReplyRow by remember { mutableStateOf<CommerceRow?>(null) }
    var greetingOpen by remember { mutableStateOf(false) }
    var awayOpen by remember { mutableStateOf(false) }
    var workHoursOpen by remember { mutableStateOf(false) }
    var locationOpen by remember { mutableStateOf(false) }
    var introOpen by remember { mutableStateOf(false) }
    var rightsBot by remember { mutableStateOf<Pair<PeerChoice, Set<String>>?>(null) }
    var giftCodeOpen by remember { mutableStateOf(false) }
    var collectionPick by remember { mutableStateOf<CollectionPickRequest?>(null) }
    var urlAuthLink by remember { mutableStateOf("") }
    var exceptionUser by remember { mutableStateOf<PeerChoice?>(null) }
    var priceChannel by remember { mutableStateOf<PeerChoice?>(null) }
    var reactionTarget by remember { mutableStateOf<Pair<PeerChoice, Message>?>(null) }
    var paidMediaPending by remember { mutableStateOf<Triple<PeerChoice, Long, String>?>(null) }

    val paidMediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val pending = paidMediaPending
        paidMediaPending = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            val item = withContext(Dispatchers.IO) {
                runCatching { copyPaidMediaToCache(context, uri, pending.third) }
            }
            item.fold(
                onSuccess = { upload ->
                    confirm = ConfirmRequest(
                        title = context.getString(R.string.settings_commerce_send_paid_media),
                        body = context.getString(
                            R.string.settings_commerce_paid_media_confirm,
                            pending.first.title, pending.second.toString(), upload.fileName,
                        ),
                        confirmLabel = context.getString(R.string.settings_commerce_send),
                    ) {
                        run("paid-media", notice = doneText, action = {
                            it.sendPaidMediaUpload(pending.first.id, pending.second, upload, "")
                        })
                    }
                },
                onFailure = { error ->
                    fail(
                        "paid-media",
                        "FAILED send-paid-media: ${error.message ?: error.javaClass.simpleName}",
                    )
                },
            )
        }
    }

    SettingsPageList(innerPadding, modifier) {
        item(key = "commerce-notice") {
            Column {
                SectionError(state, "chats", "contacts", "open-url")
                state.notice?.let { notice ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            notice,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(onClick = {
                            onIntent(CommerceStore.Intent.ClearNotice)
                        }) { Text(stringResource(R.string.settings_commerce_dismiss)) }
                    }
                }
                state.openUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    ActionButtons(true, listOf(
                        stringResource(R.string.settings_commerce_open_url) to { openUrl(url) },
                    ))
                }
            }
        }

        // ---------------- Stars ----------------
        item(key = "stars-header") {
            Box(listItemMotion(animateAppearance = false, index = 0)) {
                SectionHeader(stringResource(R.string.settings_commerce_stars))
            }
        }
        item(key = "stars-balance") {
            Column(listItemMotion(animateAppearance = false, index = 1)) {
                SectionLoading(state, "stars", "ton")
                SectionError(state, "stars", "ton")
                val owner = state.starsPeerTitle.ifBlank { selfTitle }
                CommerceTile(
                    title = stringResource(
                        R.string.settings_commerce_stars_balance_of, owner,
                    ),
                    subtitle = if (state.stars == null) {
                        stringResource(R.string.settings_commerce_loading)
                    } else {
                        null
                    },
                    subtitleContent = state.stars?.let { stars ->
                        {
                            RollingBalanceSubtitle(stars.balance) { balance ->
                                "${starsBalanceText(balance, stars.nanos)} Stars"
                            }
                        }
                    },
                    position = if (state.ton != null) {
                        ItemPosition.TOP
                    } else {
                        ItemPosition.STANDALONE
                    },
                )
                state.ton?.let { ton ->
                    CommerceTile(
                        title = stringResource(R.string.settings_commerce_ton_balance),
                        subtitleContent = {
                            RollingBalanceSubtitle(ton.balance) { balance ->
                                "$balance TON"
                            }
                        },
                        position = ItemPosition.BOTTOM,
                    )
                }
                val viewBalanceLabel = stringResource(R.string.settings_commerce_view_balance_for)
                ActionButtons(!state.loading, listOf(
                    viewBalanceLabel to {
                        pickPeer(viewBalanceLabel, PeerFilter.ALL, includeSelf = true) { peer ->
                            loadStars(peer.id, peer.title)
                        }
                    },
                    stringResource(R.string.settings_commerce_refresh) to {
                        loadStars(state.starsPeerId, state.starsPeerTitle)
                    },
                ))
            }
        }
        item(key = "stars-subscriptions-header") {
            SectionHeader(stringResource(R.string.settings_commerce_subscriptions))
        }
        item(key = "stars-subscriptions") {
            Column {
                SectionLoading(state, "subscriptions")
                SectionError(state, "subscriptions")
                val rows = state.subscriptions?.rows.orEmpty()
                if (rows.isEmpty() && !state.isBusy("subscriptions")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_subscriptions))
                }
                rows.forEach { row ->
                    val extra = extraMap(row.extra)
                    val canceled = extra.bool("canceled")
                    val until = row.subtitle.removePrefix("until=").toLongOrNull() ?: 0L
                    val periodDays = extra.long("period") / 86400
                    val detail = listOf(
                        stringResource(
                            R.string.settings_commerce_subscription_price,
                            row.amount.toString(), periodDays.toString(),
                        ),
                        if (until > 0) stringResource(
                            R.string.settings_commerce_subscription_until, dateOnlyText(until),
                        ) else "",
                        if (canceled) stringResource(
                            R.string.settings_commerce_subscription_canceled,
                        ) else "",
                        if (extra.bool("missing_balance")) stringResource(
                            R.string.settings_commerce_subscription_missing_balance,
                        ) else "",
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    CommerceTile(
                        title = row.title.ifBlank {
                            stringResource(R.string.settings_commerce_subscription)
                        },
                        subtitle = detail,
                    )
                    val peerId = state.starsPeerId
                    val peerTitle = state.starsPeerTitle
                    ActionButtons(!state.loading, listOf(
                        stringResource(
                            if (canceled) {
                                R.string.settings_commerce_resume_subscription
                            } else {
                                R.string.settings_commerce_cancel_subscription
                            },
                        ) to {
                            run("subscriptions", notice = doneText, action = { client ->
                                client.changeStarsSubscription(peerId, row.id, !canceled)
                                    .andThen { client.getStarsSubscriptions(peerId, "") }
                            }, apply = { s, v ->
                                s.copy(
                                    subscriptions =
                                        v as id.vern.zetagram.core.models.StarsStatus,
                                )
                            })
                            loadStars(peerId, peerTitle)
                        },
                    ))
                }
            }
        }
        item(key = "stars-transactions-header") {
            SectionHeader(stringResource(R.string.settings_commerce_transactions))
        }
        item(key = "stars-transactions") {
            Column {
                SectionLoading(state, "transactions")
                SectionError(state, "transactions")
                val rows = state.transactions?.rows.orEmpty()
                if (rows.isEmpty() && !state.isBusy("transactions")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_transactions))
                }
                rows.forEachIndexed { index, row ->
                    val extra = extraMap(row.extra)
                    val flags = row.extra.substringAfterLast(' ')
                    val title = row.title.ifBlank {
                        when {
                            "gift" in flags -> stringResource(R.string.settings_commerce_tx_gift)
                            "reaction" in flags ->
                                stringResource(R.string.settings_commerce_tx_reaction)
                            "premium" in flags ->
                                stringResource(R.string.settings_commerce_tx_premium)
                            "refund" in flags ->
                                stringResource(R.string.settings_commerce_tx_refund)
                            else -> stringResource(R.string.settings_commerce_tx_stars)
                        }
                    }
                    val signed = if (row.amount >= 0) "+${row.amount}" else row.amount.toString()
                    val detail = listOf(
                        "$signed Stars",
                        row.subtitle,
                        dateText(extra.long("date")),
                        if ("pending" in flags) {
                            stringResource(R.string.settings_commerce_tx_pending)
                        } else "",
                        if ("failed" in flags) {
                            stringResource(R.string.settings_commerce_tx_failed)
                        } else "",
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    CommerceTile(
                        title = title,
                        subtitle = detail,
                        position = commercePosition(index, rows.size),
                    )
                }
            }
        }

        // ---------------- Gifts ----------------
        item(key = "gifts-header") {
            SectionHeader(stringResource(R.string.settings_commerce_gifts))
        }
        item(key = "gifts-catalog-header") {
            SectionHeader(stringResource(R.string.settings_commerce_gift_catalog))
        }
        item(key = "gifts-catalog") {
            Column(listItemMotion(animateAppearance = false, index = 2)) {
                SectionLoading(state, "catalog")
                SectionError(state, "catalog")
                if (state.giftCatalog.isEmpty() && !state.isBusy("catalog")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_gifts))
                }
                GiftGrid(
                    rows = state.giftCatalog,
                    state = state,
                    detail = { row ->
                        val flags = extraMap(row.subtitle)
                        val extra = extraMap(row.extra)
                        listOf(
                            "${row.amount} Stars",
                            if (flags.bool("limited")) {
                                stringResource(R.string.settings_commerce_gift_limited)
                            } else "",
                            if (flags.bool("sold_out")) {
                                stringResource(R.string.settings_commerce_gift_sold_out)
                            } else "",
                            if (flags.bool("require_premium")) {
                                stringResource(R.string.settings_commerce_gift_require_premium)
                            } else "",
                            extra.long("remains").takeIf { it >= 0 }?.let {
                                stringResource(
                                    R.string.settings_commerce_gift_remains, it.toString(),
                                )
                            }.orEmpty(),
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    },
                    enabled = { row -> !extraMap(row.subtitle).bool("sold_out") },
                    onClick = { row -> sendGiftRow = row },
                )
            }
        }
        item(key = "gifts-saved-header") {
            SectionHeader(
                stringResource(
                    R.string.settings_commerce_saved_gifts_of,
                    state.starsPeerTitle.ifBlank { selfTitle },
                ),
            )
        }
        item(key = "gifts-saved") {
            Column {
                SectionLoading(state, "saved-gifts")
                SectionError(state, "saved-gifts")
                if (state.savedGifts.isEmpty() && !state.isBusy("saved-gifts")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_saved_gifts))
                }
                val fallback = stringResource(R.string.settings_commerce_star_gift)
                GiftGrid(
                    rows = state.savedGifts,
                    state = state,
                    detail = { row ->
                        val gift = parseSavedGift(row, fallback)
                        listOf(
                            if (gift.unique) {
                                stringResource(R.string.settings_commerce_gift_collectible)
                            } else {
                                "${row.amount} Stars"
                            },
                            if (gift.unsaved) {
                                stringResource(R.string.settings_commerce_gift_not_on_profile)
                            } else "",
                            dateOnlyText(gift.date),
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    },
                    enabled = { true },
                    onClick = { row -> savedGiftRow = row },
                )
            }
        }
        item(key = "gifts-collections-header") {
            SectionHeader(stringResource(R.string.settings_commerce_collections))
        }
        item(key = "gifts-collections") {
            Column {
                SectionLoading(state, "collections")
                SectionError(state, "collections")
                if (state.collections.isEmpty() && !state.isBusy("collections")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_collections))
                }
                state.collections.forEachIndexed { index, row ->
                    CommerceTile(
                        title = row.title,
                        subtitle = stringResource(
                            R.string.settings_commerce_collection_gifts,
                            row.amount.toString(),
                        ),
                        position = commercePosition(index, state.collections.size),
                        onClick = { collectionRow = row },
                    )
                }
                val createLabel = stringResource(R.string.settings_commerce_create_collection)
                val nameLabel = stringResource(R.string.settings_commerce_collection_name)
                val peerId = state.starsPeerId
                ActionButtons(!state.loading, listOf(
                    createLabel to {
                        textRequest = TextRequest(createLabel, nameLabel, "", createLabel) { title ->
                            run("collections", notice = doneText, action = { client ->
                                client.createStarGiftCollection(peerId, title)
                                    .andThen { client.getStarGiftCollections(peerId) }
                            }, apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
                        }
                    },
                ))
            }
        }

        // ---------------- Invoices and payments ----------------
        item(key = "invoice-header") {
            SectionHeader(stringResource(R.string.settings_commerce_invoice))
        }
        item(key = "invoice-actions") {
            Column {
                SectionError(state, "pay", "validate-info", "receipt", "saved-info")
                SectionLoading(state, "pay")
                val payInvoiceLabel = stringResource(R.string.settings_commerce_pay_invoice)
                val receiptLabel = stringResource(R.string.settings_commerce_receipt)
                val invoiceLinkLabel = stringResource(R.string.settings_commerce_invoice_link)
                ActionButtons(!state.loading, listOf(
                    payInvoiceLabel to {
                        pickMessage(payInvoiceLabel, setOf("invoice")) { chat, message ->
                            startCheckout(
                                Checkout(chat.id, chat.title, message.id.id, ""),
                            )
                        }
                    },
                    receiptLabel to {
                        pickMessage(receiptLabel, setOf("invoice")) { chat, message ->
                            run("receipt", action = {
                                it.getPaymentReceipt(chat.id, message.id.id)
                            }, apply = { s, v -> s.copy(receipt = v as CommerceRow) })
                        }
                    },
                    invoiceLinkLabel to {
                        textRequest = TextRequest(
                            invoiceLinkLabel, invoiceLinkLabel, "",
                            context.getString(R.string.settings_commerce_open),
                        ) { link ->
                            val slug = link.substringAfterLast('/').substringBefore('?')
                                .removePrefix("invoice").trim()
                            if (slug.isBlank()) {
                                fail("checkout", "FAILED invoice-link: empty invoice link")
                            } else {
                                startCheckout(Checkout(0L, "", 0, slug))
                            }
                        }
                    },
                ))
                state.receipt?.let { receipt ->
                    val extra = extraMap(receipt.extra)
                    CommerceTile(
                        title = receipt.title.ifBlank { receiptLabel },
                        subtitle = listOf(
                            receipt.subtitle,
                            moneyText(receipt.amount, extra["currency"].orEmpty()),
                            extra["credentials"].orEmpty(),
                            dateText(extra.long("date")),
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                    )
                }
                SectionHeader(stringResource(R.string.settings_commerce_saved_info))
                SectionLoading(state, "saved-info")
                val info = state.savedPaymentInfo
                if (info != null) {
                    val extra = info.extra
                    val phone = extra.substringAfter("phone=", "")
                        .substringBefore(" has_saved_credentials=")
                    val address = extra.substringAfter("shipping_address=", "")
                    val hasCard = extra.contains("has_saved_credentials=true")
                    val detail = listOf(
                        info.subtitle, phone, address,
                        if (hasCard) {
                            stringResource(R.string.settings_commerce_saved_card_present)
                        } else "",
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    if (info.title.isBlank() && detail.isBlank()) {
                        EmptyText(stringResource(R.string.settings_commerce_no_saved_info))
                    } else {
                        CommerceTile(
                            title = info.title.ifBlank {
                                stringResource(R.string.settings_commerce_saved_info)
                            },
                            subtitle = detail,
                        )
                    }
                }
                val clearLabel = stringResource(R.string.settings_commerce_clear_saved_info)
                val clearBody = stringResource(R.string.settings_commerce_clear_saved_body)
                ActionButtons(!state.loading, listOf(
                    clearLabel to {
                        confirm = ConfirmRequest(clearLabel, clearBody, clearLabel) {
                            run("saved-info", notice = doneText, action = { client ->
                                client.clearSavedPaymentInfo(true, true)
                                    .andThen { client.getSavedPaymentInfo() }
                            }, apply = { s, v -> s.copy(savedPaymentInfo = v as CommerceRow) })
                        }
                    },
                ))
            }
        }

        // ---------------- Premium ----------------
        item(key = "premium-header") {
            SectionHeader(stringResource(R.string.settings_commerce_premium))
        }
        item(key = "premium-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLoading(state, "premium", "gift-code")
                SectionError(state, "premium", "gift-code")
                state.premiumPromo.forEach { row ->
                    if (row.extra == "status") {
                        if (row.title.isNotBlank()) {
                            CommerceTile(
                                title = stringResource(R.string.settings_commerce_premium),
                                subtitle = row.title,
                            )
                        }
                    } else {
                        val extra = extraMap(row.extra)
                        val months = row.title.substringBefore(' ').toIntOrNull()
                        val title = if (months != null) {
                            stringResource(
                                R.string.settings_commerce_premium_months, months.toString(),
                            )
                        } else {
                            row.title
                        }
                        val detail = listOf(
                            moneyText(row.amount, row.subtitle),
                            if (extra.bool("current")) {
                                stringResource(R.string.settings_commerce_premium_current)
                            } else "",
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                        CommerceTile(title = title, subtitle = detail)
                        val botUrl = extra["bot_url"].orEmpty()
                        if (botUrl.isNotBlank()) {
                            ActionButtons(true, listOf(
                                stringResource(R.string.settings_commerce_premium_via_bot) to {
                                    openUrl(botUrl)
                                },
                            ))
                        }
                    }
                }
                val redeemLabel = stringResource(R.string.settings_commerce_redeem_gift_code)
                ActionButtons(!state.loading, listOf(
                    redeemLabel to { giftCodeOpen = true },
                    stringResource(R.string.settings_commerce_refresh) to { loadPremium() },
                ))
            }
        }

        // ---------------- Telegram Business ----------------
        if (businessVisible) {
        item(key = "business-header") {
            SectionHeader(stringResource(R.string.settings_commerce_business))
        }
        item(key = "business-quick-replies-header") {
            SectionHeader(stringResource(R.string.settings_commerce_quick_replies))
        }
        item(key = "business-quick-replies") {
            Column {
                SectionLoading(state, "quick-replies")
                SectionError(state, "quick-replies")
                if (state.quickReplies.isEmpty() && !state.isBusy("quick-replies")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_quick_replies))
                }
                state.quickReplies.forEachIndexed { index, row ->
                    CommerceTile(
                        title = "/${row.title}",
                        subtitle = stringResource(
                            R.string.settings_commerce_quick_reply_messages,
                            row.amount.toString(),
                        ),
                        position = commercePosition(index, state.quickReplies.size),
                        onClick = { quickReplyRow = row },
                    )
                }
                val createLabel = stringResource(R.string.settings_commerce_create_quick_reply)
                ActionButtons(!state.loading, listOf(
                    createLabel to {
                        textRequest = TextRequest(
                            createLabel,
                            context.getString(R.string.settings_commerce_shortcut_name),
                            "", context.getString(R.string.settings_commerce_next),
                        ) { shortcut ->
                            textRequest = TextRequest(
                                createLabel,
                                context.getString(R.string.settings_commerce_message_text),
                                "", createLabel, singleLine = false,
                            ) { message ->
                                run("quick-replies", notice = doneText, action = { client ->
                                    client.createQuickReply(shortcut, message)
                                        .andThen { client.getQuickReplies() }
                                }, apply = { s, v ->
                                    s.copy(quickReplies = v as List<CommerceRow>)
                                })
                            }
                        }
                    },
                ))
            }
        }
        item(key = "business-settings") {
            Column {
                SectionLoading(state, "business")
                SectionError(state, "business")
                val rows = state.business.associateBy { it.id }
                fun shortcutName(id: Long): String =
                    state.quickReplies.firstOrNull { it.id.toLongOrNull() == id }
                        ?.let { "/${it.title}" } ?: ""
                val greeting = rows["greeting"]
                CommerceTile(
                    title = stringResource(R.string.settings_commerce_greeting),
                    subtitle = if (greeting == null || greeting.amount < 0) {
                        stringResource(R.string.settings_commerce_not_set)
                    } else {
                        listOf(
                            shortcutName(greeting.amount),
                            stringResource(
                                R.string.settings_commerce_greeting_days,
                                extraMap(greeting.extra).int("days").toString(),
                            ),
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    },
                    onClick = { greetingOpen = true },
                    position = ItemPosition.TOP,
                )
                val away = rows["away"]
                val awayExtra = away?.let { extraMap(it.extra) }.orEmpty()
                CommerceTile(
                    title = stringResource(R.string.settings_commerce_away),
                    subtitle = if (away == null || away.amount < 0) {
                        stringResource(R.string.settings_commerce_not_set)
                    } else {
                        val schedule = awayExtra["schedule"].orEmpty()
                        listOf(
                            shortcutName(away.amount),
                            when {
                                schedule == "always" ->
                                    stringResource(R.string.settings_commerce_away_always)
                                schedule == "outside_work_hours" -> stringResource(
                                    R.string.settings_commerce_away_outside_work_hours,
                                )
                                schedule.startsWith("custom:") -> {
                                    val parts = schedule.split(':')
                                    val start = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                                    val end = parts.getOrNull(2)?.toLongOrNull() ?: 0L
                                    "${dateText(start)} – ${dateText(end)}"
                                }
                                else -> ""
                            },
                            if (awayExtra.bool("offline_only")) {
                                stringResource(R.string.settings_commerce_offline_only)
                            } else "",
                        ).filter { it.isNotBlank() }.joinToString(" · ")
                    },
                    onClick = { awayOpen = true },
                    position = ItemPosition.MIDDLE,
                )
                val hours = rows["work_hours"]
                CommerceTile(
                    title = stringResource(R.string.settings_commerce_work_hours),
                    subtitle = if (hours == null || hours.amount < 0) {
                        stringResource(R.string.settings_commerce_not_set)
                    } else {
                        listOf(
                            hours.title,
                            if (extraMap(hours.extra).bool("open_now")) {
                                stringResource(R.string.settings_commerce_open_now)
                            } else {
                                stringResource(R.string.settings_commerce_closed_now)
                            },
                        ).joinToString(" · ")
                    },
                    onClick = { workHoursOpen = true },
                    position = ItemPosition.MIDDLE,
                )
                val location = rows["location"]
                CommerceTile(
                    title = stringResource(R.string.settings_commerce_location),
                    subtitle = if (location == null || location.amount < 0) {
                        stringResource(R.string.settings_commerce_not_set)
                    } else {
                        location.title.ifBlank {
                            stringResource(R.string.settings_commerce_location_set)
                        }
                    },
                    onClick = { locationOpen = true },
                    position = ItemPosition.MIDDLE,
                )
                val intro = rows["intro"]
                CommerceTile(
                    title = stringResource(R.string.settings_commerce_business_intro),
                    subtitle = if (intro == null || intro.amount < 0) {
                        stringResource(R.string.settings_commerce_not_set)
                    } else {
                        listOf(intro.title, intro.subtitle)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                    },
                    onClick = { introOpen = true },
                    position = ItemPosition.BOTTOM,
                )
            }
        }
        }
        item(key = "business-bots-header") {
            SectionHeader(stringResource(R.string.settings_commerce_connected_bots))
        }
        item(key = "business-bots") {
            Column {
                SectionLoading(state, "bots")
                SectionError(state, "bots")
                if (state.connectedBots.isEmpty() && !state.isBusy("bots")) {
                    EmptyText(stringResource(R.string.settings_commerce_no_chatbots))
                }
                state.connectedBots.forEach { row ->
                    val botId = row.id.toLongOrNull() ?: 0L
                    val extra = row.extra
                    val rights = extra.substringAfter("rights=", "")
                        .substringBefore(" recipients=")
                        .split(',').filter { it.isNotBlank() }.toSet()
                    val rightsText = botRights.filter { it.first in rights }
                        .map { stringResource(it.second) }
                        .joinToString(", ")
                    CommerceTile(
                        title = peerTitle(state, botId, row.title.ifBlank {
                            stringResource(R.string.settings_commerce_chatbot)
                        }),
                        subtitle = listOf(row.title, row.subtitle, rightsText)
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        onClick = {
                            rightsBot = PeerChoice(
                                botId,
                                peerTitle(state, botId, row.title),
                                "", isBot = true, isChannel = false, isGroup = false,
                            ) to rights
                        },
                    )
                    val disconnectLabel =
                        stringResource(R.string.settings_commerce_disconnect_chatbot)
                    val disconnectBody =
                        stringResource(R.string.settings_commerce_disconnect_body)
                    ActionButtons(!state.loading, listOf(
                        disconnectLabel to {
                            confirm = ConfirmRequest(
                                disconnectLabel, disconnectBody, disconnectLabel,
                            ) {
                                run("bots", notice = doneText, action = { client ->
                                    client.updateConnectedBot(botId, "", true, false)
                                        .andThen { client.getConnectedBots() }
                                }, apply = { s, v ->
                                    s.copy(connectedBots = v as List<CommerceRow>)
                                })
                            }
                        },
                    ))
                }
                val connectLabel = stringResource(R.string.settings_commerce_connect_chatbot)
                val pauseLabel = stringResource(R.string.settings_commerce_pause_connected_bot)
                val resumeLabel = stringResource(R.string.settings_commerce_resume_connected_bot)
                val disableLabel =
                    stringResource(R.string.settings_commerce_disable_peer_connected_bot)
                ActionButtons(!state.loading, listOf(
                    connectLabel to {
                        pickPeer(connectLabel, PeerFilter.BOTS) { bot ->
                            rightsBot = bot to emptySet()
                        }
                    },
                    pauseLabel to {
                        pickPeer(pauseLabel, PeerFilter.PEOPLE) { peer ->
                            run("bots", notice = doneText, action = {
                                it.toggleConnectedBotPaused(peer.id, true)
                            })
                        }
                    },
                    resumeLabel to {
                        pickPeer(resumeLabel, PeerFilter.PEOPLE) { peer ->
                            run("bots", notice = doneText, action = {
                                it.toggleConnectedBotPaused(peer.id, false)
                            })
                        }
                    },
                    disableLabel to {
                        pickPeer(disableLabel, PeerFilter.PEOPLE) { peer ->
                            run("bots", notice = doneText, action = {
                                it.disablePeerConnectedBot(peer.id)
                            })
                        }
                    },
                ))
            }
        }
        item(key = "business-paid-messages-header") {
            SectionHeader(stringResource(R.string.settings_commerce_paid_messages))
        }
        item(key = "business-paid-messages") {
            Column {
                SectionError(state, "paid-messages")
                val priceLabel = stringResource(R.string.settings_commerce_paid_messages_price)
                val revenueLabel = stringResource(R.string.settings_commerce_paid_messages_revenue)
                val exceptionLabel =
                    stringResource(R.string.settings_commerce_paid_messages_exception)
                val requireLabel = stringResource(R.string.settings_commerce_paid_messages_require)
                state.revenue?.let { revenue ->
                    CommerceTile(
                        title = revenueLabel,
                        subtitleContent = {
                            RollingBalanceSubtitle(revenue) { value ->
                                "$value Stars"
                            }
                        },
                    )
                }
                ActionButtons(!state.loading, buildList {
                    add(priceLabel to {
                        pickPeer(priceLabel, PeerFilter.CHANNELS) { channel ->
                            priceChannel = channel
                        }
                    })
                    add(revenueLabel to {
                        pickPeer(revenueLabel, PeerFilter.USERS) { user ->
                            run("paid-messages", action = {
                                it.getPaidMessagesRevenue(user.id, null)
                            }, apply = { s, v -> s.copy(revenue = v as Long) })
                        }
                    })
                    // Requiring paid messages from new users is Premium.
                    if (businessVisible) {
                    add(exceptionLabel to {
                        pickPeer(exceptionLabel, PeerFilter.USERS) { user ->
                            exceptionUser = user
                        }
                    })
                    add(requireLabel to {
                        pickPeer(requireLabel, PeerFilter.USERS) { user ->
                            run("paid-messages", notice = doneText, action = {
                                it.toggleNoPaidMessagesException(user.id, true, false, null)
                            })
                        }
                    })
                    }
                })
                val approveLabel = stringResource(R.string.settings_commerce_suggested_post_approve)
                val rejectLabel = stringResource(R.string.settings_commerce_suggested_post_reject)
                ActionButtons(!state.loading, listOf(
                    approveLabel to {
                        pickMessage(
                            approveLabel, null, PeerFilter.GROUPS_AND_CHANNELS,
                        ) { chat, message ->
                            confirm = ConfirmRequest(
                                approveLabel,
                                context.getString(
                                    R.string.settings_commerce_suggested_approve_body,
                                    chat.title,
                                ),
                                approveLabel,
                            ) {
                                run("paid-messages", notice = doneText, action = {
                                    it.toggleSuggestedPostApproval(
                                        chat.id, message.id.id, false, null, null,
                                    )
                                })
                            }
                        }
                    },
                    stringResource(R.string.settings_commerce_suggested_post_schedule) to {
                        pickMessage(
                            approveLabel, null, PeerFilter.GROUPS_AND_CHANNELS,
                        ) { chat, message ->
                            dateTimePick = { seconds ->
                                run("paid-messages", notice = doneText, action = {
                                    it.toggleSuggestedPostApproval(
                                        chat.id, message.id.id, false,
                                        seconds.toInt(), null,
                                    )
                                })
                            }
                        }
                    },
                    rejectLabel to {
                        pickMessage(
                            rejectLabel, null, PeerFilter.GROUPS_AND_CHANNELS,
                        ) { chat, message ->
                            textRequest = TextRequest(
                                rejectLabel,
                                context.getString(R.string.settings_commerce_reject_comment),
                                "", rejectLabel, singleLine = false,
                            ) { comment ->
                                run("paid-messages", notice = doneText, action = {
                                    it.toggleSuggestedPostApproval(
                                        chat.id, message.id.id, true, null,
                                        comment.ifBlank { null },
                                    )
                                })
                            }
                        }
                    },
                ))
            }
        }

        // ---------------- Paid media and reactions ----------------
        item(key = "paid-header") {
            SectionHeader(stringResource(R.string.settings_commerce_paid))
        }
        item(key = "paid-actions") {
            Column {
                SectionError(state, "paid", "paid-media")
                val sendLabel = stringResource(R.string.settings_commerce_send_paid_media)
                val unlockLabel = stringResource(R.string.settings_commerce_unlock_paid_media)
                val reactionLabel = stringResource(R.string.settings_commerce_paid_reaction)
                val privacyLabel = stringResource(R.string.settings_commerce_paid_reaction_privacy)
                ActionButtons(!state.loading, listOf(
                    sendLabel to {
                        pickPeer(sendLabel, PeerFilter.ALL) { peer ->
                            textRequest = TextRequest(
                                sendLabel,
                                context.getString(R.string.settings_commerce_price_stars),
                                "", context.getString(R.string.settings_commerce_next),
                            ) { value ->
                                val stars = value.toLongOrNull()
                                if (stars == null || stars <= 0) {
                                    fail(
                                        "paid-media",
                                        "FAILED send-paid-media: '$value' is not a " +
                                            "positive number of Stars",
                                    )
                                } else {
                                    textRequest = TextRequest(
                                        sendLabel,
                                        context.getString(R.string.settings_commerce_caption),
                                        "", context.getString(
                                            R.string.settings_commerce_choose_file,
                                        ),
                                        singleLine = false,
                                    ) { caption ->
                                        paidMediaPending = Triple(peer, stars, caption)
                                        paidMediaPicker.launch(arrayOf("image/*", "video/*"))
                                    }
                                }
                            }
                        }
                    },
                    unlockLabel to {
                        pickMessage(unlockLabel, setOf("paid_media")) { chat, message ->
                            startCheckout(Checkout(chat.id, chat.title, message.id.id, ""))
                        }
                    },
                    reactionLabel to {
                        pickMessage(reactionLabel, null) { chat, message ->
                            reactionTarget = chat to message
                        }
                    },
                    privacyLabel to {
                        pickMessage(privacyLabel, null) { chat, message ->
                            val anonymousLabel =
                                context.getString(R.string.settings_commerce_anonymous)
                            confirm = ConfirmRequest(
                                privacyLabel,
                                context.getString(
                                    R.string.settings_commerce_reaction_privacy_body,
                                    chat.title,
                                ),
                                anonymousLabel,
                            ) {
                                run("paid", notice = doneText, action = {
                                    it.togglePaidReactionPrivacy(
                                        chat.id, message.id.id, true, null,
                                    )
                                })
                            }
                        }
                    },
                ))
                val showNameLabel = stringResource(R.string.settings_commerce_show_my_name)
                ActionButtons(!state.loading, listOf(
                    showNameLabel to {
                        pickMessage(showNameLabel, null) { chat, message ->
                            run("paid", notice = doneText, action = {
                                it.togglePaidReactionPrivacy(
                                    chat.id, message.id.id, false, null,
                                )
                            })
                        }
                    },
                ))
            }
        }

        // ---------------- Bots and mini apps ----------------
        item(key = "bot-header") {
            SectionHeader(stringResource(R.string.settings_commerce_bot))
        }
        item(key = "bot-actions") {
            Column {
                SectionError(state, "bot")
                SectionLoading(state, "bot")
                Text(
                    stringResource(R.string.settings_commerce_webview_no_bridge),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
                state.botInfo?.let { info ->
                    CommerceTile(
                        title = info.title.ifBlank {
                            stringResource(R.string.settings_commerce_bot)
                        },
                        subtitle = info.subtitle,
                    )
                    if (info.subtitle.startsWith("http")) {
                        ActionButtons(true, listOf(
                            stringResource(R.string.settings_commerce_open_url) to {
                                openUrl(info.subtitle)
                            },
                        ))
                    }
                }
                if (state.gameScores.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.settings_commerce_game_scores))
                    state.gameScores.forEachIndexed { index, row ->
                        val userId = row.id.toLongOrNull() ?: 0L
                        CommerceTile(
                            title = peerTitle(
                                state, userId,
                                stringResource(R.string.settings_commerce_player),
                            ),
                            subtitle = stringResource(
                                R.string.settings_commerce_game_score,
                                extraMap(row.extra).int("pos").toString(),
                                row.amount.toString(),
                            ),
                            position = commercePosition(index, state.gameScores.size),
                        )
                    }
                }
                val menuLabel = stringResource(R.string.settings_commerce_bot_menu_button)
                val appLabel = stringResource(R.string.settings_commerce_bot_app)
                val webAppLabel = stringResource(R.string.settings_commerce_open_webapp)
                val simpleLabel = stringResource(R.string.settings_commerce_open_simple_webapp)
                val mainLabel = stringResource(R.string.settings_commerce_open_main_webapp)
                val miniLabel = stringResource(R.string.settings_commerce_open_mini_app)
                val dataLabel = stringResource(R.string.settings_commerce_send_webview_data)
                val scoresLabel = stringResource(R.string.settings_commerce_game_scores)
                val loginLabel = stringResource(R.string.settings_commerce_url_auth)
                fun openWebView(bot: PeerChoice, mode: String, url: String, start: String, app: String) {
                    run("bot", action = {
                        it.requestBotWebView(bot.id, bot.id, mode, url, start, app, "android")
                    }, apply = { s, v ->
                        val view = v as id.vern.zetagram.core.models.BotWebView
                        s.copy(openUrl = view.url)
                    })
                }
                ActionButtons(!state.loading, listOf(
                    menuLabel to {
                        pickPeer(menuLabel, PeerFilter.BOTS) { bot ->
                            run("bot", action = { it.getBotMenuButton(bot.id) },
                                apply = { s, v -> s.copy(botInfo = v as CommerceRow) })
                        }
                    },
                    appLabel to {
                        pickPeer(appLabel, PeerFilter.BOTS) { bot ->
                            textRequest = TextRequest(
                                appLabel,
                                context.getString(R.string.settings_commerce_mini_app_name),
                                "", appLabel,
                            ) { name ->
                                run("bot", action = { it.getBotApp(bot.id, name) },
                                    apply = { s, v -> s.copy(botInfo = v as CommerceRow) })
                            }
                        }
                    },
                    webAppLabel to {
                        pickPeer(webAppLabel, PeerFilter.BOTS) { bot ->
                            textRequest = TextRequest(
                                webAppLabel,
                                context.getString(R.string.settings_commerce_webapp_url),
                                "", webAppLabel,
                            ) { url -> openWebView(bot, "webview", url, "", "") }
                        }
                    },
                    simpleLabel to {
                        pickPeer(simpleLabel, PeerFilter.BOTS) { bot ->
                            openWebView(bot, "simple", "", "", "")
                        }
                    },
                    mainLabel to {
                        pickPeer(mainLabel, PeerFilter.BOTS) { bot ->
                            openWebView(bot, "main", "", "", "")
                        }
                    },
                    miniLabel to {
                        pickPeer(miniLabel, PeerFilter.BOTS) { bot ->
                            textRequest = TextRequest(
                                miniLabel,
                                context.getString(R.string.settings_commerce_mini_app_name),
                                "", miniLabel,
                            ) { name -> openWebView(bot, "app", "", "", name) }
                        }
                    },
                    dataLabel to {
                        pickPeer(dataLabel, PeerFilter.BOTS) { bot ->
                            textRequest = TextRequest(
                                dataLabel,
                                context.getString(R.string.settings_commerce_button_text),
                                "", context.getString(R.string.settings_commerce_next),
                            ) { button ->
                                textRequest = TextRequest(
                                    dataLabel,
                                    context.getString(R.string.settings_commerce_data_to_send),
                                    "", dataLabel, singleLine = false,
                                ) { data ->
                                    run("bot", notice = doneText, action = {
                                        it.sendWebViewData(bot.id, button, data)
                                    })
                                }
                            }
                        }
                    },
                    scoresLabel to {
                        pickMessage(scoresLabel, setOf("game")) { chat, message ->
                            run("bot", action = {
                                it.getGameHighScores(chat.id, message.id.id, 0L)
                            }, apply = { s, v ->
                                s.copy(gameScores = v as List<CommerceRow>)
                            })
                        }
                    },
                    loginLabel to {
                        textRequest = TextRequest(
                            loginLabel,
                            context.getString(R.string.settings_commerce_login_link),
                            "", loginLabel,
                        ) { link ->
                            urlAuthLink = link
                            run("bot", action = {
                                it.requestUrlAuth(0L, 0, -1, link)
                            }, apply = { s, v -> s.copy(urlAuth = v as CommerceRow) })
                        }
                    },
                ))
                state.urlAuth?.let { auth ->
                    if (auth.id == "request") {
                        val extra = extraMap(auth.extra)
                        CommerceTile(
                            title = stringResource(
                                R.string.settings_commerce_login_domain, auth.title,
                            ),
                            subtitle = listOf(
                                if (extra.bool("write_access")) {
                                    stringResource(R.string.settings_commerce_login_write)
                                } else "",
                                if (extra.bool("phone")) {
                                    stringResource(R.string.settings_commerce_login_phone)
                                } else "",
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                        )
                        val acceptLabel = stringResource(R.string.settings_commerce_login_accept)
                        val declineLabel = stringResource(R.string.settings_commerce_login_decline)
                        ActionButtons(!state.loading, listOf(
                            acceptLabel to {
                                run("bot", notice = doneText, action = {
                                    it.acceptUrlAuth(
                                        0L, 0, -1, urlAuthLink,
                                        writeAllowed = extra.bool("write_access"),
                                        sharePhoneNumber = extra.bool("phone"),
                                    )
                                }, apply = { s, v ->
                                    val row = v as CommerceRow
                                    s.copy(
                                        urlAuth = row,
                                        openUrl = row.subtitle.takeIf {
                                            it.startsWith("http")
                                        },
                                    )
                                })
                            },
                            declineLabel to {
                                run("bot", notice = doneText, action = {
                                    it.declineUrlAuth(urlAuthLink)
                                }, apply = { s, _ -> s.copy(urlAuth = null) })
                            },
                        ))
                    }
                }
            }
        }
    }

    // ---------------- Gift dialogs ----------------
    sendGiftRow?.let { row ->
        var recipient by remember(row.id) { mutableStateOf<PeerChoice?>(null) }
        var message by remember(row.id) { mutableStateOf("") }
        var hideName by remember(row.id) { mutableStateOf(false) }
        var includeUpgrade by remember(row.id) { mutableStateOf(false) }
        val giftTitle = row.title.ifBlank { stringResource(R.string.settings_commerce_star_gift) }
        val upgradeStars = extraMap(row.extra).long("upgrade")
        AppAlertDialog(
            onDismissRequest = { sendGiftRow = null },
            title = { Text(stringResource(R.string.settings_commerce_send_gift)) },
            text = {
                Column(
                    Modifier.verticalScrollWithFadingEdges(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GiftArtwork(row, state, size = 96.dp)
                    Text(
                        "$giftTitle · ${row.amount} Stars",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(
                        onClick = {
                            pickPeer(
                                context.getString(
                                    R.string.settings_commerce_choose_recipient,
                                ),
                                PeerFilter.PEOPLE,
                            ) { recipient = it }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        recipient?.let { target ->
                            PeerAvatar(title = target.title, size = 28.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            recipient?.title
                                ?: stringResource(R.string.settings_commerce_choose_recipient),
                        )
                    }
                    HumanField(
                        message, { message = it },
                        stringResource(R.string.settings_commerce_gift_message),
                        singleLine = false,
                    )
                    SwitchRow(
                        stringResource(R.string.settings_commerce_hide_name), hideName,
                    ) { hideName = it }
                    if (upgradeStars > 0) {
                        SwitchRow(
                            stringResource(
                                R.string.settings_commerce_include_upgrade_price,
                                upgradeStars.toString(),
                            ),
                            includeUpgrade,
                        ) { includeUpgrade = it }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = recipient ?: return@TextButton
                        sendGiftRow = null
                        startCheckout(
                            Checkout(
                                peerId = target.id,
                                peerTitle = target.title,
                                msgId = 0,
                                slug = "",
                                giftId = row.id.toLongOrNull() ?: 0L,
                                giftTitle = giftTitle,
                                message = message,
                                hideName = hideName,
                                includeUpgrade = includeUpgrade,
                            ),
                        )
                    },
                    enabled = recipient != null && !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_send_gift)) }
            },
            dismissButton = {
                TextButton(onClick = { sendGiftRow = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    savedGiftRow?.let { row ->
        val fallback = stringResource(R.string.settings_commerce_star_gift)
        val gift = parseSavedGift(row, fallback)
        val ownerId = state.starsPeerId
        val (msgId, savedId, slug) = gift.identity()
        val identityPeer = if (savedId != 0L) ownerId else 0L
        var keepOriginal by remember(row.id, row.extra) { mutableStateOf(false) }
        fun reloadSaved(action: suspend (MtprotoClient) -> Outcome<*>) {
            run("saved-gifts", notice = doneText, action = { client ->
                action(client).andThen { client.getSavedStarGifts(ownerId, "", 50, null) }
            }, apply = { s, v -> s.copy(savedGifts = v as List<CommerceRow>) })
        }
        AppAlertDialog(
            onDismissRequest = { savedGiftRow = null },
            title = { Text(gift.title) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    Text(
                        listOf(
                            if (gift.unique) {
                                stringResource(R.string.settings_commerce_gift_collectible)
                            } else {
                                "${row.amount} Stars"
                            },
                            dateOnlyText(gift.date),
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (gift.canUpgrade) {
                        SwitchRow(
                            stringResource(R.string.settings_commerce_keep_original_details),
                            keepOriginal,
                        ) { keepOriginal = it }
                    }
                    val actions = mutableListOf<Pair<String, () -> Unit>>()
                    if (gift.canUpgrade) {
                        actions += stringResource(
                            R.string.settings_commerce_upgrade_gift,
                        ) to {
                            savedGiftRow = null
                            reloadSaved {
                                it.upgradeStarGift(
                                    identityPeer, msgId, savedId, slug, keepOriginal,
                                )
                            }
                        }
                    }
                    actions += stringResource(
                        if (gift.unsaved) {
                            R.string.settings_commerce_save_gift
                        } else {
                            R.string.settings_commerce_unsave_gift
                        },
                    ) to {
                        savedGiftRow = null
                        reloadSaved {
                            it.saveStarGift(identityPeer, msgId, savedId, slug, !gift.unsaved)
                        }
                    }
                    if (!gift.unique && gift.convertStars > 0) {
                        val convertLabel = stringResource(
                            R.string.settings_commerce_convert_gift,
                        )
                        actions += convertLabel to {
                            savedGiftRow = null
                            confirm = ConfirmRequest(
                                convertLabel,
                                context.getString(
                                    R.string.settings_commerce_convert_body,
                                    gift.title, gift.convertStars.toString(),
                                ),
                                convertLabel,
                            ) {
                                reloadSaved {
                                    it.convertStarGift(identityPeer, msgId, savedId, slug)
                                }
                            }
                        }
                    }
                    if (gift.unique) {
                        val transferLabel = stringResource(
                            R.string.settings_commerce_transfer_gift,
                        )
                        actions += transferLabel to {
                            savedGiftRow = null
                            pickPeer(transferLabel, PeerFilter.PEOPLE) { target ->
                                confirm = ConfirmRequest(
                                    transferLabel,
                                    context.getString(
                                        R.string.settings_commerce_transfer_body,
                                        gift.title, target.title,
                                    ),
                                    transferLabel,
                                ) {
                                    reloadSaved {
                                        it.transferStarGift(
                                            identityPeer, msgId, savedId, slug, target.id,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (state.collections.isNotEmpty()) {
                        val addLabel = stringResource(
                            R.string.settings_commerce_add_to_collection,
                        )
                        actions += addLabel to {
                            savedGiftRow = null
                            textRequest = null
                            peerPicker = null
                            collectionPick = CollectionPickRequest(addLabel) { collection ->
                                run("collections", notice = doneText, action = { client ->
                                    client.updateStarGiftCollectionGifts(
                                        ownerId, collection.id.toIntOrNull() ?: 0, true,
                                        msgId, savedId, slug,
                                    ).andThen { client.getStarGiftCollections(ownerId) }
                                }, apply = { s, v ->
                                    s.copy(collections = v as List<CommerceRow>)
                                })
                            }
                        }
                    }
                    if (gift.collectionIds.isNotEmpty()) {
                        val removeLabel = stringResource(
                            R.string.settings_commerce_remove_from_collection,
                        )
                        actions += removeLabel to {
                            savedGiftRow = null
                            collectionPick = CollectionPickRequest(removeLabel) { collection ->
                                run("collections", notice = doneText, action = { client ->
                                    client.updateStarGiftCollectionGifts(
                                        ownerId, collection.id.toIntOrNull() ?: 0, false,
                                        msgId, savedId, slug,
                                    ).andThen { client.getStarGiftCollections(ownerId) }
                                }, apply = { s, v ->
                                    s.copy(collections = v as List<CommerceRow>)
                                })
                            }
                        }
                    }
                    val deleteLabel = stringResource(R.string.settings_commerce_delete_gift)
                    actions += deleteLabel to {
                        savedGiftRow = null
                        confirm = ConfirmRequest(
                            deleteLabel,
                            context.getString(
                                R.string.settings_commerce_delete_gift_body, gift.title,
                            ),
                            deleteLabel,
                        ) {
                            reloadSaved {
                                it.deleteStarGift(identityPeer, msgId, savedId, slug)
                            }
                        }
                    }
                    actions.forEach { (label, action) ->
                        TextButton(onClick = action, enabled = !state.loading) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { savedGiftRow = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    collectionRow?.let { row ->
        val ownerId = state.starsPeerId
        val collectionId = row.id.toIntOrNull() ?: 0
        val index = state.collections.indexOf(row)
        AppAlertDialog(
            onDismissRequest = { collectionRow = null },
            title = { Text(row.title) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.settings_commerce_collection_gifts,
                            row.amount.toString(),
                        ),
                    )
                    val viewLabel = stringResource(R.string.settings_commerce_view_collection)
                    TextButton(onClick = {
                        collectionRow = null
                        run("saved-gifts", action = {
                            it.getSavedStarGifts(ownerId, "", 50, collectionId)
                        }, apply = { s, v -> s.copy(savedGifts = v as List<CommerceRow>) })
                    }) { Text(viewLabel) }
                    val renameLabel = stringResource(R.string.settings_commerce_rename_collection)
                    TextButton(onClick = {
                        collectionRow = null
                        textRequest = TextRequest(
                            renameLabel,
                            context.getString(R.string.settings_commerce_collection_name),
                            row.title, renameLabel,
                        ) { title ->
                            run("collections", notice = doneText, action = { client ->
                                client.renameStarGiftCollection(ownerId, collectionId, title)
                                    .andThen { client.getStarGiftCollections(ownerId) }
                            }, apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
                        }
                    }) { Text(renameLabel) }
                    if (index > 0) {
                        TextButton(onClick = {
                            collectionRow = null
                            val order = state.collections.mapNotNull { it.id.toIntOrNull() }
                                .toMutableList()
                            val moved = order.removeAt(index)
                            order.add(index - 1, moved)
                            run("collections", notice = doneText, action = { client ->
                                client.reorderStarGiftCollections(ownerId, order)
                                    .andThen { client.getStarGiftCollections(ownerId) }
                            }, apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_move_up)) }
                    }
                    if (index in 0 until state.collections.lastIndex) {
                        TextButton(onClick = {
                            collectionRow = null
                            val order = state.collections.mapNotNull { it.id.toIntOrNull() }
                                .toMutableList()
                            val moved = order.removeAt(index)
                            order.add(index + 1, moved)
                            run("collections", notice = doneText, action = { client ->
                                client.reorderStarGiftCollections(ownerId, order)
                                    .andThen { client.getStarGiftCollections(ownerId) }
                            }, apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_move_down)) }
                    }
                    val deleteLabel = stringResource(R.string.settings_commerce_delete_collection)
                    TextButton(onClick = {
                        collectionRow = null
                        confirm = ConfirmRequest(
                            deleteLabel,
                            context.getString(
                                R.string.settings_commerce_delete_collection_body, row.title,
                            ),
                            deleteLabel,
                        ) {
                            run("collections", notice = doneText, action = { client ->
                                client.deleteStarGiftCollection(ownerId, collectionId)
                                    .andThen { client.getStarGiftCollections(ownerId) }
                            }, apply = { s, v -> s.copy(collections = v as List<CommerceRow>) })
                        }
                    }) { Text(deleteLabel) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { collectionRow = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    collectionPick?.let { request ->
        PickerDialog(
            title = request.title,
            items = state.collections.map {
                PickerItem(
                    it.id, it.title,
                    stringResource(
                        R.string.settings_commerce_collection_gifts, it.amount.toString(),
                    ),
                )
            },
            emptyText = stringResource(R.string.settings_commerce_no_collections),
            onDismiss = { collectionPick = null },
            onPick = { item ->
                collectionPick = null
                state.collections.firstOrNull { it.id == item.key }?.let(request.onPick)
            },
        )
    }

    quickReplyRow?.let { row ->
        val shortcutId = row.id.toIntOrNull() ?: 0
        val index = state.quickReplies.indexOf(row)
        LaunchedEffect(shortcutId) {
            if (shortcutId !in state.quickReplyMessages) {
                run("quick-reply-messages", action = { it.getQuickReplyMessages(shortcutId) },
                    apply = { s, v ->
                        s.copy(
                            quickReplyMessages = s.quickReplyMessages +
                                (shortcutId to (v as List<CommerceRow>)),
                        )
                    })
            }
        }
        AppAlertDialog(
            onDismissRequest = { quickReplyRow = null },
            title = { Text("/${row.title}") },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    SectionLoading(state, "quick-reply-messages")
                    SectionError(state, "quick-reply-messages")
                    val messages = state.quickReplyMessages[shortcutId].orEmpty()
                    if (messages.isEmpty() && !state.isBusy("quick-reply-messages")) {
                        EmptyText(stringResource(R.string.settings_commerce_no_messages))
                    }
                    messages.forEach { message ->
                        val messageId = message.id.toIntOrNull() ?: 0
                        Text(
                            message.title.ifBlank {
                                stringResource(R.string.settings_commerce_message_label)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Row {
                            val sendLabel =
                                stringResource(R.string.settings_commerce_send_quick_reply)
                            TextButton(onClick = {
                                quickReplyRow = null
                                pickPeer(sendLabel, PeerFilter.ALL) { peer ->
                                    run("quick-replies", notice = doneText, action = {
                                        it.sendQuickReplyMessages(
                                            peer.id, shortcutId, listOf(messageId),
                                            listOf(System.nanoTime()),
                                        )
                                    })
                                }
                            }) { Text(sendLabel) }
                            val deleteMessageLabel = stringResource(
                                R.string.settings_commerce_delete_quick_reply_messages,
                            )
                            TextButton(onClick = {
                                quickReplyRow = null
                                confirm = ConfirmRequest(
                                    deleteMessageLabel,
                                    context.getString(
                                        R.string.settings_commerce_delete_message_body,
                                    ),
                                    deleteMessageLabel,
                                ) {
                                    run("quick-reply-messages", notice = doneText,
                                        action = { client ->
                                            client.deleteQuickReplyMessages(
                                                shortcutId, listOf(messageId),
                                            ).andThen {
                                                client.getQuickReplyMessages(shortcutId)
                                            }
                                        }, apply = { s, v ->
                                            s.copy(
                                                quickReplyMessages =
                                                    s.quickReplyMessages +
                                                        (shortcutId to (v as List<CommerceRow>)),
                                            )
                                        })
                                }
                            }) { Text(deleteMessageLabel) }
                        }
                    }
                    val renameLabel = stringResource(R.string.settings_commerce_edit_quick_reply)
                    TextButton(onClick = {
                        quickReplyRow = null
                        textRequest = TextRequest(
                            renameLabel,
                            context.getString(R.string.settings_commerce_shortcut_name),
                            row.title, renameLabel,
                        ) { shortcut ->
                            run("quick-replies", notice = doneText, action = { client ->
                                client.editQuickReplyShortcut(shortcutId, shortcut)
                                    .andThen { client.getQuickReplies() }
                            }, apply = { s, v -> s.copy(quickReplies = v as List<CommerceRow>) })
                        }
                    }) { Text(renameLabel) }
                    if (index > 0) {
                        TextButton(onClick = {
                            quickReplyRow = null
                            val order = state.quickReplies.mapNotNull { it.id.toIntOrNull() }
                                .toMutableList()
                            val moved = order.removeAt(index)
                            order.add(index - 1, moved)
                            run("quick-replies", notice = doneText, action = { client ->
                                client.reorderQuickReplies(order)
                                    .andThen { client.getQuickReplies() }
                            }, apply = { s, v -> s.copy(quickReplies = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_move_up)) }
                    }
                    if (index in 0 until state.quickReplies.lastIndex) {
                        TextButton(onClick = {
                            quickReplyRow = null
                            val order = state.quickReplies.mapNotNull { it.id.toIntOrNull() }
                                .toMutableList()
                            val moved = order.removeAt(index)
                            order.add(index + 1, moved)
                            run("quick-replies", notice = doneText, action = { client ->
                                client.reorderQuickReplies(order)
                                    .andThen { client.getQuickReplies() }
                            }, apply = { s, v -> s.copy(quickReplies = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_move_down)) }
                    }
                    val deleteLabel = stringResource(R.string.settings_commerce_delete_quick_reply)
                    TextButton(onClick = {
                        quickReplyRow = null
                        confirm = ConfirmRequest(
                            deleteLabel,
                            context.getString(
                                R.string.settings_commerce_delete_quick_reply_body, row.title,
                            ),
                            deleteLabel,
                        ) {
                            run("quick-replies", notice = doneText, action = { client ->
                                client.deleteQuickReplyShortcut(shortcutId)
                                    .andThen { client.getQuickReplies() }
                            }, apply = { s, v -> s.copy(quickReplies = v as List<CommerceRow>) })
                        }
                    }) { Text(deleteLabel) }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { quickReplyRow = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    // ---------------- Business editors ----------------
    if (greetingOpen) {
        val current = state.business.firstOrNull { it.id == "greeting" }
        var shortcutId by remember(current?.amount) {
            mutableStateOf(current?.amount?.takeIf { it >= 0 }?.toInt())
        }
        var days by remember(current?.extra) {
            mutableStateOf(
                current?.let { extraMap(it.extra).int("days") }?.takeIf { it > 0 }
                    ?.toString() ?: "14",
            )
        }
        AppAlertDialog(
            onDismissRequest = { greetingOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_greeting)) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    if (state.quickReplies.isEmpty()) {
                        Text(stringResource(R.string.settings_commerce_choose_quick_reply))
                        EmptyText(stringResource(R.string.settings_commerce_no_quick_replies))
                    } else {
                        SettingsDropdownPlainRow(
                            title = stringResource(
                                R.string.settings_commerce_choose_quick_reply,
                            ),
                            options = state.quickReplies.map { "/${it.title}" },
                            selectedIndex = state.quickReplies.indexOfFirst {
                                it.id.toIntOrNull() == shortcutId
                            },
                            onSelect = { index ->
                                shortcutId = state.quickReplies[index].id.toIntOrNull()
                            },
                        )
                    }
                    HumanField(
                        days, { days = it },
                        stringResource(R.string.settings_commerce_no_activity_days),
                        keyboardType = KeyboardType.Number,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val shortcut = shortcutId ?: return@TextButton
                        val inactiveDays = days.toIntOrNull()
                        if (inactiveDays == null || inactiveDays < 0) {
                            fail(
                                "business",
                                "FAILED business-greeting: '$days' is not a valid number of days",
                            )
                            return@TextButton
                        }
                        greetingOpen = false
                        confirm = ConfirmRequest(
                            context.getString(R.string.settings_commerce_greeting),
                            context.getString(R.string.settings_commerce_recipients_body),
                            context.getString(R.string.settings_commerce_save),
                        ) {
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessGreeting(
                                    shortcut, inactiveDays, false, true,
                                ).andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }
                    },
                    enabled = shortcutId != null && !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_save)) }
            },
            dismissButton = {
                Row {
                    if (current != null && current.amount >= 0) {
                        TextButton(onClick = {
                            greetingOpen = false
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessGreeting(0, 0, true, false)
                                    .andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_clear_greeting)) }
                    }
                    TextButton(onClick = { greetingOpen = false }) {
                        Text(stringResource(R.string.settings_commerce_cancel))
                    }
                }
            },
        )
    }

    if (awayOpen) {
        val current = state.business.firstOrNull { it.id == "away" }
        val currentExtra = current?.let { extraMap(it.extra) }.orEmpty()
        var shortcutId by remember(current?.amount) {
            mutableStateOf(current?.amount?.takeIf { it >= 0 }?.toInt())
        }
        var schedule by remember(current?.extra) {
            mutableStateOf(
                currentExtra["schedule"]?.substringBefore(':') ?: "always",
            )
        }
        var customStart by remember(current?.extra) {
            mutableStateOf(
                currentExtra["schedule"]?.split(':')?.getOrNull(1)?.toLongOrNull() ?: 0L,
            )
        }
        var customEnd by remember(current?.extra) {
            mutableStateOf(
                currentExtra["schedule"]?.split(':')?.getOrNull(2)?.toLongOrNull() ?: 0L,
            )
        }
        var offlineOnly by remember(current?.extra) {
            mutableStateOf(currentExtra.bool("offline_only"))
        }
        AppAlertDialog(
            onDismissRequest = { awayOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_away)) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    if (state.quickReplies.isEmpty()) {
                        Text(stringResource(R.string.settings_commerce_choose_quick_reply))
                        EmptyText(stringResource(R.string.settings_commerce_no_quick_replies))
                    } else {
                        SettingsDropdownPlainRow(
                            title = stringResource(
                                R.string.settings_commerce_choose_quick_reply,
                            ),
                            options = state.quickReplies.map { "/${it.title}" },
                            selectedIndex = state.quickReplies.indexOfFirst {
                                it.id.toIntOrNull() == shortcutId
                            },
                            onSelect = { index ->
                                shortcutId = state.quickReplies[index].id.toIntOrNull()
                            },
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "always" to R.string.settings_commerce_away_always,
                            "outside_work_hours" to
                                R.string.settings_commerce_away_outside_work_hours,
                            "custom" to R.string.settings_commerce_away_custom,
                        ).forEach { (value, labelRes) ->
                            FilterChip(
                                selected = schedule == value,
                                onClick = { schedule = value },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                    if (schedule == "custom") {
                        OutlinedButton(onClick = {
                            dateTimePick = { customStart = it }
                        }) {
                            Text(
                                stringResource(R.string.settings_commerce_away_start) +
                                    if (customStart > 0) ": ${dateText(customStart)}" else "",
                            )
                        }
                        OutlinedButton(onClick = {
                            dateTimePick = { customEnd = it }
                        }) {
                            Text(
                                stringResource(R.string.settings_commerce_away_end) +
                                    if (customEnd > 0) ": ${dateText(customEnd)}" else "",
                            )
                        }
                    }
                    SwitchRow(
                        stringResource(R.string.settings_commerce_offline_only), offlineOnly,
                    ) { offlineOnly = it }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val shortcut = shortcutId ?: return@TextButton
                        val value = if (schedule == "custom") {
                            if (customStart <= 0 || customEnd <= customStart) {
                                fail(
                                    "business",
                                    "FAILED business-away: custom schedule start must " +
                                        "be before end",
                                )
                                return@TextButton
                            }
                            "custom:$customStart:$customEnd"
                        } else {
                            schedule
                        }
                        awayOpen = false
                        confirm = ConfirmRequest(
                            context.getString(R.string.settings_commerce_away),
                            context.getString(R.string.settings_commerce_recipients_body),
                            context.getString(R.string.settings_commerce_save),
                        ) {
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessAway(
                                    shortcut, value, offlineOnly, false, true,
                                ).andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }
                    },
                    enabled = shortcutId != null && !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_save)) }
            },
            dismissButton = {
                Row {
                    if (current != null && current.amount >= 0) {
                        TextButton(onClick = {
                            awayOpen = false
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessAway(0, "always", false, true, false)
                                    .andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_clear_away)) }
                    }
                    TextButton(onClick = { awayOpen = false }) {
                        Text(stringResource(R.string.settings_commerce_cancel))
                    }
                }
            },
        )
    }

    if (workHoursOpen) {
        val current = state.business.firstOrNull { it.id == "work_hours" }
        val openRanges = current?.let { extraMap(it.extra)["open"] }.orEmpty()
            .split(',').mapNotNull { range ->
                val parts = range.split('-')
                val start = parts.getOrNull(0)?.toIntOrNull()
                val end = parts.getOrNull(1)?.toIntOrNull()
                if (start != null && end != null) start to end else null
            }
        var timezone by remember(current?.title) {
            mutableStateOf(current?.title?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id)
        }
        var timezonePick by remember { mutableStateOf(false) }
        val dayLabels = listOf(
            R.string.settings_commerce_day_mon, R.string.settings_commerce_day_tue,
            R.string.settings_commerce_day_wed, R.string.settings_commerce_day_thu,
            R.string.settings_commerce_day_fri, R.string.settings_commerce_day_sat,
            R.string.settings_commerce_day_sun,
        )
        var days by remember(current?.extra) {
            mutableStateOf(
                (0..6).map { day ->
                    val range = openRanges.firstOrNull {
                        it.first / 1440 == day
                    }
                    Triple(
                        range != null,
                        range?.let { "%02d:%02d".format((it.first % 1440) / 60, it.first % 60) }
                            ?: "09:00",
                        range?.let {
                            val end = if (it.second % 1440 == 0 && it.second > it.first) {
                                1440
                            } else {
                                it.second % 1440
                            }
                            "%02d:%02d".format(end / 60, end % 60)
                        } ?: "18:00",
                    )
                },
            )
        }
        if (timezonePick) {
            PickerDialog(
                title = stringResource(R.string.settings_commerce_timezone),
                items = TimeZone.getAvailableIDs().sorted()
                    .map { PickerItem(it, it, "") },
                emptyText = stringResource(R.string.settings_commerce_no_chats),
                onDismiss = { timezonePick = false },
                onPick = { timezone = it.key; timezonePick = false },
            )
        }
        AppAlertDialog(
            onDismissRequest = { workHoursOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_work_hours)) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    OutlinedButton(onClick = { timezonePick = true }) {
                        Text("${stringResource(R.string.settings_commerce_timezone)}: $timezone")
                    }
                    dayLabels.forEachIndexed { day, labelRes ->
                        val (enabled, start, end) = days[day]
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(labelRes),
                                Modifier.width(52.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Switch(checked = enabled, onCheckedChange = { checked ->
                                days = days.mapIndexed { i, value ->
                                    if (i == day) value.copy(first = checked) else value
                                }
                            })
                            if (enabled) {
                                HumanField(
                                    start,
                                    { value ->
                                        days = days.mapIndexed { i, old ->
                                            if (i == day) old.copy(second = value) else old
                                        }
                                    },
                                    stringResource(R.string.settings_commerce_open_time),
                                    modifier = Modifier.weight(1f),
                                    keyboardType = KeyboardType.Number,
                                )
                                Spacer(Modifier.width(8.dp))
                                HumanField(
                                    end,
                                    { value ->
                                        days = days.mapIndexed { i, old ->
                                            if (i == day) old.copy(third = value) else old
                                        }
                                    },
                                    stringResource(R.string.settings_commerce_close_time),
                                    modifier = Modifier.weight(1f),
                                    keyboardType = KeyboardType.Number,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    fun parseTime(value: String): Int? {
                        val parts = value.trim().split(':')
                        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
                        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
                        if (hour !in 0..24 || minute !in 0..59) return null
                        if (hour == 24 && minute != 0) return null
                        return hour * 60 + minute
                    }
                    val ranges = mutableListOf<String>()
                    var invalid = false
                    days.forEachIndexed { day, (enabled, start, end) ->
                        if (!enabled) return@forEachIndexed
                        val startMinute = parseTime(start)
                        val endMinute = parseTime(end)
                        if (startMinute == null || endMinute == null ||
                            endMinute <= startMinute
                        ) {
                            invalid = true
                        } else {
                            ranges += "${day * 1440 + startMinute}-${day * 1440 + endMinute}"
                        }
                    }
                    if (invalid || ranges.isEmpty()) {
                        fail(
                            "business",
                            "FAILED business-work-hours: opening hours must be " +
                                "HH:MM with close after open, at least one day open",
                        )
                        return@TextButton
                    }
                    workHoursOpen = false
                    run("business", notice = doneText, action = { client ->
                        client.updateBusinessWorkHours(timezone, ranges.joinToString(","), false)
                            .andThen { client.getBusinessSettings() }
                    }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_save))
                }
            },
            dismissButton = {
                Row {
                    if (current != null && current.amount >= 0) {
                        TextButton(onClick = {
                            workHoursOpen = false
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessWorkHours("", "", true)
                                    .andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_clear_work_hours)) }
                    }
                    TextButton(onClick = { workHoursOpen = false }) {
                        Text(stringResource(R.string.settings_commerce_cancel))
                    }
                }
            },
        )
    }

    if (locationOpen) {
        val current = state.business.firstOrNull { it.id == "location" }
        val extra = current?.let { extraMap(it.extra) }.orEmpty()
        var address by remember(current?.title) { mutableStateOf(current?.title.orEmpty()) }
        var latitude by remember(current?.extra) {
            mutableStateOf(extra["lat"]?.takeIf { it != "0" && it != "0.0" }.orEmpty())
        }
        var longitude by remember(current?.extra) {
            mutableStateOf(extra["long"]?.takeIf { it != "0" && it != "0.0" }.orEmpty())
        }
        AppAlertDialog(
            onDismissRequest = { locationOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_location)) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    HumanField(
                        address, { address = it },
                        stringResource(R.string.settings_commerce_address),
                        singleLine = false,
                    )
                    HumanField(
                        latitude, { latitude = it },
                        stringResource(R.string.settings_commerce_latitude),
                        keyboardType = KeyboardType.Number,
                    )
                    HumanField(
                        longitude, { longitude = it },
                        stringResource(R.string.settings_commerce_longitude),
                        keyboardType = KeyboardType.Number,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val lat = latitude.toDoubleOrNull()
                    val long = longitude.toDoubleOrNull()
                    if (lat == null || long == null || lat !in -90.0..90.0 ||
                        long !in -180.0..180.0 || (lat == 0.0 && long == 0.0)
                    ) {
                        fail(
                            "business",
                            "FAILED business-location: latitude and longitude must " +
                                "be valid coordinates",
                        )
                        return@TextButton
                    }
                    locationOpen = false
                    run("business", notice = doneText, action = { client ->
                        client.updateBusinessLocation(lat, long, address.trim(), false)
                            .andThen { client.getBusinessSettings() }
                    }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_save))
                }
            },
            dismissButton = {
                Row {
                    if (current != null && current.amount >= 0) {
                        TextButton(onClick = {
                            locationOpen = false
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessLocation(0.0, 0.0, "", true)
                                    .andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }) { Text(stringResource(R.string.settings_commerce_clear_location)) }
                    }
                    TextButton(onClick = { locationOpen = false }) {
                        Text(stringResource(R.string.settings_commerce_cancel))
                    }
                }
            },
        )
    }

    if (introOpen) {
        val current = state.business.firstOrNull { it.id == "intro" }
        var title by remember(current?.title) { mutableStateOf(current?.title.orEmpty()) }
        var description by remember(current?.subtitle) {
            mutableStateOf(current?.subtitle.orEmpty())
        }
        AppAlertDialog(
            onDismissRequest = { introOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_business_intro)) },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    HumanField(
                        title, { title = it },
                        stringResource(R.string.settings_commerce_business_intro_title),
                    )
                    HumanField(
                        description, { description = it },
                        stringResource(R.string.settings_commerce_business_intro_description),
                        singleLine = false,
                    )
                    Text(
                        stringResource(R.string.settings_commerce_intro_sticker_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        introOpen = false
                        run("business", notice = doneText, action = { client ->
                            client.updateBusinessIntro(title.trim(), description.trim(), false)
                                .andThen { client.getBusinessSettings() }
                        }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                    },
                    enabled = (title.isNotBlank() || description.isNotBlank()) &&
                        !state.loading,
                ) { Text(stringResource(R.string.settings_commerce_save)) }
            },
            dismissButton = {
                Row {
                    if (current != null && current.amount >= 0) {
                        TextButton(onClick = {
                            introOpen = false
                            run("business", notice = doneText, action = { client ->
                                client.updateBusinessIntro("", "", true)
                                    .andThen { client.getBusinessSettings() }
                            }, apply = { s, v -> s.copy(business = v as List<CommerceRow>) })
                        }) {
                            Text(stringResource(R.string.settings_commerce_clear_business_intro))
                        }
                    }
                    TextButton(onClick = { introOpen = false }) {
                        Text(stringResource(R.string.settings_commerce_cancel))
                    }
                }
            },
        )
    }

    rightsBot?.let { (bot, initialRights) ->
        var rights by remember(bot.id) { mutableStateOf(initialRights) }
        AppAlertDialog(
            onDismissRequest = { rightsBot = null },
            title = {
                Text(
                    stringResource(
                        R.string.settings_commerce_chatbot_rights, bot.title,
                    ),
                )
            },
            text = {
                Column(Modifier.verticalScrollWithFadingEdges()) {
                    Text(
                        stringResource(R.string.settings_commerce_recipients_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    botRights.forEach { (name, labelRes) ->
                        SwitchRow(stringResource(labelRes), name in rights) { checked ->
                            rights = if (checked) rights + name else rights - name
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    rightsBot = null
                    run("bots", notice = doneText, action = { client ->
                        client.updateConnectedBot(
                            bot.id, rights.joinToString(","), false, true,
                        ).andThen { client.getConnectedBots() }
                    }, apply = { s, v -> s.copy(connectedBots = v as List<CommerceRow>) })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { rightsBot = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    exceptionUser?.let { user ->
        var refund by remember(user.id) { mutableStateOf(false) }
        AppAlertDialog(
            onDismissRequest = { exceptionUser = null },
            title = { Text(stringResource(R.string.settings_commerce_paid_messages_exception)) },
            text = {
                Column {
                    Text(
                        stringResource(
                            R.string.settings_commerce_exception_body, user.title,
                        ),
                    )
                    SwitchRow(
                        stringResource(R.string.settings_commerce_refund_charged), refund,
                    ) { refund = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exceptionUser = null
                    run("paid-messages", notice = doneText, action = {
                        it.toggleNoPaidMessagesException(user.id, false, refund, null)
                    })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { exceptionUser = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    priceChannel?.let { channel ->
        var price by remember(channel.id) { mutableStateOf("0") }
        var broadcastAllowed by remember(channel.id) { mutableStateOf(false) }
        AppAlertDialog(
            onDismissRequest = { priceChannel = null },
            title = { Text(stringResource(R.string.settings_commerce_paid_messages_price)) },
            text = {
                Column {
                    Text(channel.title, style = MaterialTheme.typography.titleMedium)
                    HumanField(
                        price, { price = it },
                        stringResource(R.string.settings_commerce_price_stars),
                        keyboardType = KeyboardType.Number,
                    )
                    SwitchRow(
                        stringResource(R.string.settings_commerce_broadcast_allowed),
                        broadcastAllowed,
                    ) { broadcastAllowed = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val stars = price.toLongOrNull()
                    if (stars == null || stars < 0) {
                        fail(
                            "paid-messages",
                            "FAILED paid-messages-price: '$price' is not a valid " +
                                "number of Stars",
                        )
                        return@TextButton
                    }
                    priceChannel = null
                    run("paid-messages", notice = doneText, action = {
                        it.updatePaidMessagesPrice(channel.id, stars, broadcastAllowed)
                    })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { priceChannel = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    reactionTarget?.let { (chat, message) ->
        var count by remember(chat.id, message.id.id) { mutableStateOf("1") }
        var anonymous by remember(chat.id, message.id.id) { mutableStateOf(false) }
        var privacyPeer by remember(chat.id, message.id.id) {
            mutableStateOf<PeerChoice?>(null)
        }
        AppAlertDialog(
            onDismissRequest = { reactionTarget = null },
            title = { Text(stringResource(R.string.settings_commerce_paid_reaction)) },
            text = {
                Column {
                    Text(chat.title, style = MaterialTheme.typography.titleMedium)
                    HumanField(
                        count, { count = it },
                        stringResource(R.string.settings_commerce_reaction_stars),
                        keyboardType = KeyboardType.Number,
                    )
                    SwitchRow(
                        stringResource(R.string.settings_commerce_anonymous), anonymous,
                    ) { anonymous = it }
                    if (!anonymous) {
                        OutlinedButton(onClick = {
                            pickPeer(
                                context.getString(
                                    R.string.settings_commerce_reaction_show_as,
                                ),
                                PeerFilter.GROUPS_AND_CHANNELS,
                            ) { privacyPeer = it }
                        }) {
                            Text(
                                privacyPeer?.title ?: stringResource(
                                    R.string.settings_commerce_reaction_show_as,
                                ),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val stars = count.toIntOrNull()
                    if (stars == null || stars <= 0) {
                        fail(
                            "paid",
                            "FAILED paid-reaction: '$count' is not a positive " +
                                "number of Stars",
                        )
                        return@TextButton
                    }
                    reactionTarget = null
                    run("paid", notice = doneText, action = {
                        it.sendPaidReaction(
                            chat.id, message.id.id, stars, anonymous,
                            if (anonymous) null else privacyPeer?.id,
                        )
                    })
                }, enabled = !state.loading) {
                    Text(stringResource(R.string.settings_commerce_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { reactionTarget = null }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }

    if (giftCodeOpen) {
        var code by remember { mutableStateOf("") }
        val checked = state.giftCode
        AppAlertDialog(
            onDismissRequest = { giftCodeOpen = false },
            title = { Text(stringResource(R.string.settings_commerce_redeem_gift_code)) },
            text = {
                Column {
                    HumanField(
                        code, { code = it },
                        stringResource(R.string.settings_commerce_gift_code),
                    )
                    SectionLoading(state, "gift-code")
                    SectionError(state, "gift-code")
                    checked?.let { row ->
                        val extra = extraMap(row.extra)
                        Text(
                            stringResource(
                                R.string.settings_commerce_gift_code_days,
                                row.amount.toString(),
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        if (extra.long("used_date") > 0) {
                            Text(
                                stringResource(
                                    R.string.settings_commerce_gift_code_used,
                                    dateOnlyText(extra.long("used_date")),
                                ),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            val slug = code.substringAfterLast('/').substringBefore('?').trim()
                            run("gift-code", action = { it.checkGiftCode(slug) },
                                apply = { s, v -> s.copy(giftCode = v as CommerceRow) })
                        },
                        enabled = code.isNotBlank() && !state.loading,
                    ) { Text(stringResource(R.string.settings_commerce_check_gift_code)) }
                    TextButton(
                        onClick = {
                            val slug = code.substringAfterLast('/').substringBefore('?').trim()
                            giftCodeOpen = false
                            run("gift-code", notice = doneText, action = { client ->
                                client.applyGiftCode(slug)
                                    .andThen { client.getPremiumPromo() }
                            }, apply = { s, v ->
                                s.copy(
                                    giftCode = null,
                                    premiumPromo = v as List<CommerceRow>,
                                )
                            })
                        },
                        enabled = code.isNotBlank() && checked != null && !state.loading,
                    ) { Text(stringResource(R.string.settings_commerce_apply_gift_code)) }
                }
            },
            dismissButton = {
                TextButton(onClick = { giftCodeOpen = false }) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
    }
}

private data class RequestedInfoInput(
    val save: Boolean,
    val name: String,
    val phone: String,
    val email: String,
    val street: String,
    val streetLine2: String,
    val city: String,
    val region: String,
    val country: String,
    val postCode: String,
)

/**
 * Invoice checkout. Stars invoices pay with Stars; provider invoices pay
 * with a saved card through `payments.sendPaymentForm` (Two-Step
 * Verification password when the form says one is missing), or on the
 * payment provider's own page when no card is saved.
 */
@Composable
private fun CheckoutDialog(
    state: CommerceStore.State,
    request: Checkout,
    onDismiss: () -> Unit,
    onValidate: (RequestedInfoInput) -> Unit,
    onPayStars: () -> Unit,
    onPayCard: (cardId: String, password: String, shippingOptionId: String?) -> Unit,
    onOpenProvider: (String) -> Unit,
) {
    val form = state.paymentForm
    var name by remember(form?.formId) { mutableStateOf(state.savedPaymentInfo?.title.orEmpty()) }
    var email by remember(form?.formId) {
        mutableStateOf(state.savedPaymentInfo?.subtitle.orEmpty())
    }
    var phone by remember(form?.formId) { mutableStateOf("") }
    var street by remember(form?.formId) { mutableStateOf("") }
    var streetLine2 by remember(form?.formId) { mutableStateOf("") }
    var city by remember(form?.formId) { mutableStateOf("") }
    var region by remember(form?.formId) { mutableStateOf("") }
    var country by remember(form?.formId) { mutableStateOf("") }
    var postCode by remember(form?.formId) { mutableStateOf("") }
    var saveInfo by remember(form?.formId) { mutableStateOf(false) }
    var selectedCard by remember(form?.formId) {
        mutableStateOf(form?.savedCredentials?.firstOrNull()?.id)
    }
    var password by remember(form?.formId) { mutableStateOf("") }
    var shippingOption by remember(form?.formId) { mutableStateOf<String?>(null) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                form?.title?.takeIf { it.isNotBlank() }
                    ?: request.giftTitle.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.settings_commerce_confirm_pay),
            )
        },
        text = {
            Column(Modifier.verticalScrollWithFadingEdges()) {
                SectionLoading(state, "checkout", "validate-info")
                SectionError(state, "checkout", "validate-info")
                if (form == null) {
                    if (!state.isBusy("checkout") && state.errors["checkout"] == null) {
                        Text(stringResource(R.string.settings_commerce_loading))
                    }
                } else {
                    if (form.description.isNotBlank()) {
                        Text(form.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (request.peerTitle.isNotBlank()) {
                        Text(
                            stringResource(
                                R.string.settings_commerce_pay_to, request.peerTitle,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    form.prices.forEach { price ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(price.title, Modifier.weight(1f))
                            Text(moneyText(price.amount, form.currency))
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(
                            stringResource(R.string.settings_commerce_total),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            moneyText(form.total, form.currency),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }

                    val needsInfo = form.needsName || form.needsPhone || form.needsEmail ||
                        form.needsShipping || form.flexible
                    if (needsInfo) {
                        if (form.needsName) {
                            HumanField(name, { name = it },
                                stringResource(R.string.settings_commerce_name))
                        }
                        if (form.needsPhone) {
                            HumanField(
                                phone, { phone = it },
                                stringResource(R.string.settings_commerce_phone),
                                keyboardType = KeyboardType.Phone,
                            )
                        }
                        if (form.needsEmail) {
                            HumanField(
                                email, { email = it },
                                stringResource(R.string.settings_commerce_email),
                                keyboardType = KeyboardType.Email,
                            )
                        }
                        if (form.needsShipping) {
                            HumanField(street, { street = it },
                                stringResource(R.string.settings_commerce_street))
                            HumanField(
                                streetLine2, { streetLine2 = it },
                                stringResource(R.string.settings_commerce_street_line2),
                            )
                            HumanField(city, { city = it },
                                stringResource(R.string.settings_commerce_city))
                            HumanField(region, { region = it },
                                stringResource(R.string.settings_commerce_region))
                            HumanField(country, { country = it },
                                stringResource(R.string.settings_commerce_country))
                            HumanField(
                                postCode, { postCode = it },
                                stringResource(R.string.settings_commerce_post_code),
                            )
                        }
                        SwitchRow(
                            stringResource(R.string.settings_commerce_save_info), saveInfo,
                        ) { saveInfo = it }
                        OutlinedButton(
                            onClick = {
                                onValidate(
                                    RequestedInfoInput(
                                        saveInfo, name.trim(), phone.trim(), email.trim(),
                                        street.trim(), streetLine2.trim(), city.trim(),
                                        region.trim(), country.trim().uppercase(),
                                        postCode.trim(),
                                    ),
                                )
                            },
                            enabled = !state.loading,
                        ) {
                            Text(stringResource(R.string.settings_commerce_validate_info_label))
                        }
                    }
                    state.validatedInfo?.shippingOptions?.takeIf { it.isNotEmpty() }
                        ?.let { options ->
                            SettingsDropdownPlainRow(
                                title = stringResource(R.string.settings_commerce_shipping),
                                options = options.map { option ->
                                    "${option.title} · ${moneyText(option.amount, form.currency)}"
                                },
                                selectedIndex = options.indexOfFirst {
                                    it.id == shippingOption
                                },
                                onSelect = { index ->
                                    shippingOption = options[index].id
                                },
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }

                    if (form.kind == "provider") {
                        if (form.savedCredentials.isEmpty()) {
                            Text(
                                stringResource(R.string.settings_commerce_pay_with_card),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                            Text(
                                stringResource(R.string.settings_commerce_no_saved_card),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (form.url.isNotBlank()) {
                                Button(onClick = { onOpenProvider(form.url) }) {
                                    Text(
                                        stringResource(
                                            R.string.settings_commerce_pay_on_provider,
                                        ),
                                    )
                                }
                            }
                        } else {
                            SettingsDropdownPlainRow(
                                title = stringResource(
                                    R.string.settings_commerce_pay_with_card,
                                ),
                                options = form.savedCredentials.map { it.title },
                                selectedIndex = form.savedCredentials.indexOfFirst {
                                    it.id == selectedCard
                                },
                                onSelect = { index ->
                                    selectedCard = form.savedCredentials[index].id
                                },
                                modifier = Modifier.padding(top = 12.dp),
                            )
                            if (form.passwordMissing) {
                                HumanField(
                                    password, { password = it },
                                    stringResource(R.string.settings_commerce_2fa_password),
                                    password = true,
                                )
                                Text(
                                    stringResource(R.string.settings_commerce_2fa_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val current = form
            if (current != null) {
                val needsInfo = current.needsName || current.needsPhone ||
                    current.needsEmail || current.needsShipping || current.flexible
                val infoReady = !needsInfo || state.validatedInfo != null
                val shippingReady = state.validatedInfo?.shippingOptions.isNullOrEmpty() ||
                    shippingOption != null
                if (current.kind == "provider") {
                    if (current.savedCredentials.isNotEmpty()) {
                        Button(
                            onClick = {
                                val card = selectedCard ?: return@Button
                                onPayCard(card, password, shippingOption)
                            },
                            enabled = selectedCard != null && infoReady && shippingReady &&
                                (!current.passwordMissing || password.isNotEmpty()) &&
                                !state.loading,
                        ) {
                            Text(
                                stringResource(
                                    R.string.settings_commerce_pay_amount,
                                    moneyText(current.total, current.currency),
                                ),
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onPayStars,
                        enabled = infoReady && shippingReady && !state.loading,
                    ) {
                        Text(
                            stringResource(
                                R.string.settings_commerce_pay_stars_amount,
                                current.total.toString(),
                            ),
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_commerce_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateTimePickerDialog(
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
) {
    var pickedDate by remember { mutableStateOf<Long?>(null) }
    val dateState = rememberDatePickerState()
    val timeState = rememberTimePickerState()
    if (pickedDate == null) {
        AppDatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = {
                    pickedDate = dateState.selectedDateMillis ?: System.currentTimeMillis()
                }) { Text(stringResource(R.string.settings_commerce_next)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        ) {
            DatePicker(state = dateState)
        }
    } else {
        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.settings_commerce_choose_time)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                    calendar.timeInMillis = pickedDate ?: 0L
                    val local = Calendar.getInstance()
                    local.set(
                        calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.DAY_OF_MONTH),
                        timeState.hour, timeState.minute, 0,
                    )
                    local.set(Calendar.MILLISECOND, 0)
                    onPick(local.timeInMillis / 1000)
                }) { Text(stringResource(R.string.settings_commerce_done)) }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.settings_commerce_cancel))
                }
            },
        )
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
