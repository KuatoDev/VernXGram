package id.vern.zetagram.feature.dialog.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.webkit.MimeTypeMap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import id.vern.zetagram.core.ui.components.AppAlertDialog
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SponsoredMessage
import id.vern.zetagram.core.models.SponsoredMessages
import id.vern.zetagram.core.models.SponsoredReportResult
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.feature.dialog.R
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.core.ui.components.AppDialog

/**
 * Sponsored messages for a public channel (`messages.getSponsoredMessages`).
 * The server decides eligibility, so an empty page renders nothing.
 *
 * Placement follows the server cadence: with `posts_between` set, one
 * sponsored message is inserted after every that many posts (counted from
 * the newest post); without it, only one sponsored message is shown, below
 * all posts. A message is reported viewed after its
 * `min_display_duration`; with `max_display_duration` set it is replaced by
 * the next sponsored message after that long (after `between_delay`), and
 * without it it stays until replaced by a report/hide. Photo/media are
 * indexed natively and downloaded in full through the existing
 * message-media path.
 */

/** Collision-free key for an opaque sponsored `random_id`. */
private fun ByteArray.sponsoredKey(): String =
    joinToString("") { byte -> "%02x".format(byte) }

/** One in-flight sponsored report: bound target, options, busy flag. */
internal data class SponsoredReportFlow(
    val randomId: ByteArray,
    val choice: SponsoredReportResult? = null,
    val busy: Boolean = false,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is SponsoredReportFlow &&
            randomId.contentEquals(other.randomId) && choice == other.choice && busy == other.busy)

    override fun hashCode(): Int =
        31 * (31 * randomId.contentHashCode() + (choice?.hashCode() ?: 0)) + busy.hashCode()
}

/**
 * `ads_hidden` hides every sponsored message for the account, in all
 * chats, for the rest of the session. Keyed by the stable account
 * session key from the bridge, never by client instance identity:
 * the same account keeps the hide across client instances and chats,
 * another account is unaffected.
 */
private object SponsoredAdsHidden {
    var accountKeys by mutableStateOf<Set<String>>(emptySet())
}

internal class SponsoredState(
    val client: MtprotoClient,
    val chatId: PeerId,
    val isChannel: Boolean,
) {
    var retryKey by mutableIntStateOf(0)
    var page by mutableStateOf<SponsoredMessages?>(null)
    var loadError by mutableStateOf<String?>(null)
    var reportError by mutableStateOf<String?>(null)
    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
    var startDelayElapsed by mutableStateOf(false)
    val accountSessionKey: String
        get() = client.accountSessionKey
    val adsHidden: Boolean
        get() = accountSessionKey.isNotEmpty() &&
            accountSessionKey in SponsoredAdsHidden.accountKeys
    var reportFlow by mutableStateOf<SponsoredReportFlow?>(null)
    var reportNotice by mutableStateOf<String?>(null)
    var viewedIds by mutableStateOf<Set<String>>(emptySet())

    fun visibleMessages(): List<SponsoredMessage> {
        if (adsHidden) return emptyList()
        return page?.messages.orEmpty()
            .distinctBy { it.randomId.sponsoredKey() }
            .filter { it.randomId.sponsoredKey() !in hiddenIds }
    }

    fun startReport(
        scope: CoroutineScope,
        message: SponsoredMessage,
        adsHiddenNotice: String,
        reportedNotice: String,
        reportUnexpectedNotice: String,
    ) {
        if (reportFlow != null) return
        val bound = message.randomId
        reportFlow = SponsoredReportFlow(randomId = bound, busy = true)
        scope.launch {
            when (val result = client.reportSponsoredMessage(bound, ByteArray(0))) {
                is Outcome.Ok -> applyReportResult(
                    result.value,
                    bound,
                    adsHiddenNotice,
                    reportedNotice,
                    reportUnexpectedNotice,
                )

                is Outcome.Err -> failReport(bound, result.message)
            }
        }
    }

    fun chooseReportOption(
        scope: CoroutineScope,
        option: ByteArray,
        adsHiddenNotice: String,
        reportedNotice: String,
        reportUnexpectedNotice: String,
    ) {
        val flow = reportFlow ?: return
        if (flow.busy) return
        val bound = flow.randomId
        reportFlow = flow.copy(busy = true)
        scope.launch {
            when (val result = client.reportSponsoredMessage(bound, option)) {
                is Outcome.Ok -> applyReportResult(
                    result.value,
                    bound,
                    adsHiddenNotice,
                    reportedNotice,
                    reportUnexpectedNotice,
                )

                is Outcome.Err -> failReport(bound, result.message)
            }
        }
    }

    private fun applyReportResult(
        result: SponsoredReportResult,
        boundRandomId: ByteArray,
        adsHiddenNotice: String,
        reportedNotice: String,
        reportUnexpectedNotice: String,
    ) {
        val flow = reportFlow ?: return
        if (!flow.randomId.contentEquals(boundRandomId)) return
        when (result.kind) {
            "choose_option" -> reportFlow = flow.copy(choice = result, busy = false)
            // Ads hidden means every sponsored message, in all chats.
            "ads_hidden" -> {
                if (accountSessionKey.isNotEmpty()) {
                    SponsoredAdsHidden.accountKeys =
                        SponsoredAdsHidden.accountKeys + accountSessionKey
                }
                reportNotice = adsHiddenNotice
                reportFlow = null
            }

            "reported" -> {
                hiddenIds = hiddenIds + boundRandomId.sponsoredKey()
                reportNotice = reportedNotice
                reportFlow = null
            }

            else -> {
                reportError = reportUnexpectedNotice.replace("%1\$s", result.kind)
                reportFlow = null
            }
        }
    }

    private fun failReport(boundRandomId: ByteArray, message: String) {
        // Only the flow this failure belongs to may be cleared or shown.
        if (reportFlow?.randomId?.contentEquals(boundRandomId) != true) return
        reportFlow = null
        reportError = message
    }
}

@Composable
internal fun rememberSponsoredState(
    client: MtprotoClient,
    chatId: PeerId,
    isChannel: Boolean,
): SponsoredState {
    val state = remember(client, client.accountSessionKey, chatId, isChannel) {
        SponsoredState(client, chatId, isChannel)
    }
    LaunchedEffect(state, state.retryKey) {
        if (!isChannel) return@LaunchedEffect
        state.loadError = null
        state.startDelayElapsed = false
        when (val result = client.getSponsoredMessages(chatId)) {
            is Outcome.Ok -> {
                state.page = result.value
                // `start_delay`: no sponsored message is displayed
                // before this many seconds have passed.
                val startDelay = (result.value.startDelay ?: 0).coerceAtLeast(0)
                if (startDelay > 0) delay(startDelay * 1000L)
                state.startDelayElapsed = true
            }

            is Outcome.Err -> state.loadError = result.message
        }
    }
    return state
}

/** Load failure, report notice/error and the report-options dialog. */
@Composable
internal fun SponsoredNotice(state: SponsoredState) {
    if (!state.isChannel) return
    val scope = rememberCoroutineScope()
    val adsHiddenNotice = stringResource(R.string.dialog_sponsored_ads_hidden)
    val reportedNotice = stringResource(R.string.dialog_sponsored_reported)
    val reportUnexpectedNotice =
        stringResource(R.string.dialog_sponsored_report_unexpected)
    state.loadError?.let { error ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.dialog_sponsored_failed, error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { state.retryKey++ }) {
                Text(text = stringResource(R.string.dialog_retry_load))
            }
        }
    }
    state.reportNotice?.let { notice ->
        Text(
            text = notice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    state.reportError?.let { failure ->
        Text(
            text = stringResource(R.string.dialog_sponsored_failed, failure),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    val flow = state.reportFlow
    val choice = flow?.choice
    if (flow != null && choice != null) {
        AppAlertDialog(
            onDismissRequest = {
                if (!flow.busy) state.reportFlow = null
            },
            title = {
                Text(text = choice.title ?: stringResource(R.string.dialog_sponsored_report))
            },
            text = {
                Column {
                    choice.options.forEach { option ->
                        Text(
                            text = option.text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !flow.busy) {
                                    state.chooseReportOption(
                                        scope,
                                        option.option,
                                        adsHiddenNotice,
                                        reportedNotice,
                                        reportUnexpectedNotice,
                                    )
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { if (!flow.busy) state.reportFlow = null },
                    enabled = !flow.busy,
                ) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
            },
        )
    }
}

/**
 * One sponsored slot in the post list. [slotIndex] is the slot's order from
 * the newest post; [totalSlots] is how many slots the loaded posts hold.
 */
@Composable
internal fun SponsoredSlot(
    state: SponsoredState,
    slotIndex: Int,
    totalSlots: Int,
) {
    if (!state.isChannel || !state.startDelayElapsed) return
    var offset by remember(
        state.accountSessionKey, state.chatId, slotIndex, state.retryKey,
    ) { mutableIntStateOf(0) }
    var inGap by remember(
        state.accountSessionKey, state.chatId, slotIndex, state.retryKey,
    ) { mutableStateOf(false) }
    val viewFailedNotice = stringResource(R.string.dialog_sponsored_view_failed_false)
    val visible = state.visibleMessages()
    val message = visible.getOrNull(slotIndex + offset) ?: return
    val messageKey = message.randomId.sponsoredKey()

    LaunchedEffect(messageKey, offset) {
        val minSeconds = (message.minDisplayDurationSeconds ?: 0).coerceAtLeast(0)
        if (minSeconds > 0) delay(minSeconds * 1000L)
        if (messageKey !in state.viewedIds) {
            state.viewedIds = state.viewedIds + messageKey
            when (val viewed = state.client.viewSponsoredMessage(message.randomId)) {
                is Outcome.Ok -> if (!viewed.value) {
                    state.viewedIds = state.viewedIds - messageKey
                    state.reportError = viewFailedNotice
                }

                is Outcome.Err -> {
                    state.viewedIds = state.viewedIds - messageKey
                    state.reportError = viewed.message
                }
            }
        }
        // No max duration: this message stays in its slot until a report
        // or ads-hidden replaces it; other slots are unaffected.
        val maxSeconds = message.maxDisplayDurationSeconds ?: return@LaunchedEffect
        val remaining = (maxSeconds - minSeconds).coerceAtLeast(0)
        if (remaining > 0) delay(remaining * 1000L)
        val step = totalSlots.coerceAtLeast(1)
        val hasNext = state.visibleMessages().size > slotIndex + offset + step
        if (hasNext) {
            val between = (state.page?.betweenDelay ?: 0).coerceAtLeast(0)
            if (between > 0) {
                inGap = true
                delay(between * 1000L)
                inGap = false
            }
        }
        offset += step
    }

    if (!inGap) {
        SponsoredCardBody(state = state, message = message)
    }
}

@Composable
private fun SponsoredCardBody(
    state: SponsoredState,
    message: SponsoredMessage,
) {
    val client = state.client
    val chatId = state.chatId
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val messageKey = message.randomId.sponsoredKey()
    var clickBusy by remember(state.accountSessionKey, messageKey) { mutableStateOf(false) }
    var mediaBusy by remember(state.accountSessionKey, messageKey) { mutableStateOf(false) }
    var mediaError by remember(state.accountSessionKey, messageKey) {
        mutableStateOf<String?>(null)
    }
    var mediaNotice by remember(state.accountSessionKey, messageKey) {
        mutableStateOf<String?>(null)
    }
    // One spoiler state for media and text: revealing either reveals both.
    var spoilerRevealed by remember(state.accountSessionKey, messageKey) {
        mutableStateOf(false)
    }
    val mediaRevealed = !message.mediaSpoiler || spoilerRevealed
    var videoPath by remember(state.accountSessionKey, messageKey) { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboard.current
    val copiedNotice = stringResource(R.string.dialog_code_copied)
    val unnamedMediaName = stringResource(R.string.dialog_sponsored_unnamed_media)
    var selectedDate by remember(state.accountSessionKey, messageKey) {
        mutableStateOf<Pair<Long, String>?>(null)
    }
    val adsHiddenNotice = stringResource(R.string.dialog_sponsored_ads_hidden)
    val reportedNotice = stringResource(R.string.dialog_sponsored_reported)
    val reportUnexpectedNotice =
        stringResource(R.string.dialog_sponsored_report_unexpected)
    val openUrlFailedNotice = stringResource(R.string.dialog_sponsored_open_url_failed)
    val clickFailedNotice = stringResource(R.string.dialog_sponsored_click_failed_false)
    val mimeMismatchNotice = stringResource(R.string.dialog_sponsored_mime_mismatch)
    val mimeUnverifiedNotice =
        stringResource(R.string.dialog_sponsored_mime_unverified)
    val mimeUnknownNotice = stringResource(R.string.dialog_sponsored_mime_unknown)
    val openMediaFailedNotice =
        stringResource(R.string.dialog_sponsored_open_media_failed)
    val webpageDurationText = message.webpageDuration?.let {
        stringResource(R.string.dialog_sponsored_duration_seconds, it)
    }
    val dark = isSystemInDarkTheme()
    val accentRgb = if (dark) {
        message.accentDarkColor ?: message.accentColor
    } else {
        message.accentColor
    }
    val accent = accentRgb?.let { Color(0xFF000000.toInt() or it) }
        ?: MaterialTheme.colorScheme.primary
    // A gradient peer color renders as a gradient, never truncated to
    // its first entry.
    val gradientColors = (if (dark) {
        message.accentDarkColors.ifEmpty { message.accentColors }
    } else {
        message.accentColors
    }).map { Color(0xFF000000.toInt() or it) }
    val accentBrush = if (gradientColors.size > 1) {
        Brush.linearGradient(gradientColors)
    } else {
        null
    }
    val photoKey = message.photoKey
    val webpagePhotoKey = message.webpagePhotoKey
    val mediaKey = message.mediaKey
    val webpageUrl = message.webpageUrl
    val webpageEmbedUrl = message.webpageEmbedUrl

    fun openUrl(url: String) {
        runCatching { uriHandler.openUri(url) }
            .onFailure {
                state.reportError =
                    openUrlFailedNotice.replace("%1\$s", it.message.orEmpty())
            }
    }

    // One click report at a time, and never while media is downloading:
    // a double tap cannot double-report or double-open.
    fun reportClick(media: Boolean, fullscreen: Boolean, action: () -> Unit) {
        if (clickBusy || mediaBusy) return
        clickBusy = true
        scope.launch {
            when (
                val clicked = client.clickSponsoredMessage(message.randomId, media, fullscreen)
            ) {
                is Outcome.Ok -> if (clicked.value) {
                    action()
                } else {
                    state.reportError = clickFailedNotice
                }

                is Outcome.Err -> state.reportError = clicked.message
            }
            clickBusy = false
        }
    }

    fun sponsoredFile(key: Int, extension: String?): File {
        val dir = File(context.cacheDir, "media/sponsored")
        dir.mkdirs()
        val suffix = extension?.let { ".$it" }.orEmpty()
        return File(dir, "${chatId.value}_$key$suffix")
    }

    // Downloads the media file in full, then plays it (video) or opens it
    // externally with its real name and MIME type.
    fun openFullMedia() {
        val key = mediaKey ?: return
        if (mediaBusy) return
        mediaBusy = true
        mediaError = null
        mediaNotice = null
        scope.launch {
            val dest = sponsoredFile(key, sponsoredMediaExtension(message))
            when (val result = client.downloadMessageMedia(chatId, key, dest.absolutePath)) {
                is Outcome.Ok -> {
                    val file = File(result.value)
                    // The server MIME type is verified against the
                    // downloaded bytes; a mismatch is named, and the
                    // sniffed type wins for opening.
                    val serverMime = message.mediaMimeType
                        ?.substringBefore(';')?.trim()?.lowercase()
                        ?.takeIf { it.contains('/') }
                    val sniffedMime = withContext(Dispatchers.IO) { sniffMimeType(file) }
                    if (serverMime != null && sniffedMime != null &&
                        !sponsoredMimeMatches(serverMime, sniffedMime)
                    ) {
                        mediaNotice = mimeMismatchNotice
                            .replace("%1\$s", serverMime)
                            .replace("%2\$s", sniffedMime)
                    } else if (serverMime != null && sniffedMime == null) {
                        mediaNotice =
                            mimeUnverifiedNotice.replace("%1\$s", serverMime)
                    }
                    val mime = sniffedMime ?: serverMime
                    val isVideoKind = message.mediaKind == "video" ||
                        message.mediaKind == "video_note"
                    if (isVideoKind && (sniffedMime == null ||
                            sniffedMime.startsWith("video/"))
                    ) {
                        videoPath = result.value
                    } else if (mime == null) {
                        mediaError = mimeUnknownNotice
                            .replace("%1\$s", message.mediaKind.orEmpty())
                    } else {
                        val opened = runCatching {
                            val share = withContext(Dispatchers.IO) {
                                fileForExternalView(
                                    file,
                                    sponsoredDisplayName(message, unnamedMediaName),
                                )
                            }
                            startViewFile(context, share, mime)
                            true
                        }.getOrDefault(false)
                        if (!opened) mediaError = openMediaFailedNotice
                    }
                }

                is Outcome.Err -> mediaError = result.message
            }
            mediaBusy = false
        }
    }

    val isVideo = message.mediaKind == "video" || message.mediaKind == "video_note"
    val downloadable = message.mediaKind in setOf(
        "document", "audio", "voice", "gif", "sticker", "sticker_animated",
        "sticker_video", "photo",
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(enabled = !clickBusy && !mediaBusy) {
                reportClick(media = false, fullscreen = false) { openUrl(message.url) }
            },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        if (message.recommended) {
                            R.string.dialog_sponsored_recommended
                        } else {
                            R.string.dialog_sponsored
                        },
                    ),
                    style = if (accentBrush != null) {
                        MaterialTheme.typography.labelMedium.copy(brush = accentBrush)
                    } else {
                        MaterialTheme.typography.labelMedium
                    },
                    color = accent,
                    modifier = Modifier.weight(1f),
                )
                // The card's only busy spinner.
                if (clickBusy || mediaBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                }
            }

            if (message.photoPresent) {
                if (photoKey == null) {
                    SponsoredFailure("photo")
                } else {
                    SponsoredPhoto(
                        client = client,
                        chatId = chatId,
                        mediaKey = photoKey,
                        thumb = message.photoThumb,
                        spoiler = false,
                        revealed = spoilerRevealed,
                        onReveal = { spoilerRevealed = true },
                        onTap = {
                            reportClick(media = true, fullscreen = false) {
                                openUrl(message.url)
                            }
                        },
                    )
                }
            }

            if (message.webpagePhotoPresent) {
                if (webpagePhotoKey == null) {
                    SponsoredFailure("webpage_photo")
                } else if (!isVideo) {
                    SponsoredPhoto(
                        client = client,
                        chatId = chatId,
                        mediaKey = webpagePhotoKey,
                        thumb = message.webpagePhotoThumb,
                        spoiler = message.mediaSpoiler,
                        revealed = spoilerRevealed,
                        onReveal = { spoilerRevealed = true },
                        onTap = {
                            reportClick(media = true, fullscreen = false) {
                                openUrl(webpageUrl ?: message.url)
                            }
                        },
                    )
                }
            }

            if (message.mediaPresent) {
                when {
                    message.mediaKind == "photo" -> {
                        if (mediaKey == null) {
                            SponsoredFailure("photo")
                        } else {
                            SponsoredPhoto(
                                client = client,
                                chatId = chatId,
                                mediaKey = mediaKey,
                                thumb = message.mediaThumb,
                                spoiler = message.mediaSpoiler,
                                revealed = spoilerRevealed,
                                onReveal = { spoilerRevealed = true },
                                onTap = {
                                    reportClick(media = true, fullscreen = false) {
                                        openUrl(message.url)
                                    }
                                },
                            )
                            SponsoredOpenMediaRow(
                                message = message,
                                busy = mediaBusy || clickBusy,
                                revealed = mediaRevealed,
                                onReveal = { spoilerRevealed = true },
                                onOpen = {
                                    reportClick(media = true, fullscreen = false) {
                                        openFullMedia()
                                    }
                                },
                            )
                        }
                    }

                    isVideo -> {
                        if (mediaKey == null) {
                            SponsoredFailure(message.mediaKind ?: "video")
                        } else {
                            SponsoredVideoCover(
                                client = client,
                                chatId = chatId,
                                coverKey = webpagePhotoKey,
                                coverThumb = message.webpagePhotoThumb ?: message.mediaThumb,
                                spoiler = message.mediaSpoiler,
                                revealed = spoilerRevealed,
                                onReveal = { spoilerRevealed = true },
                                onTap = {
                                    if (message.mediaSpoiler && !mediaRevealed) {
                                        spoilerRevealed = true
                                    } else if (message.mediaVideoNosound) {
                                        reportClick(media = true, fullscreen = false) {
                                            openUrl(message.url)
                                        }
                                    } else {
                                        reportClick(media = true, fullscreen = false) {
                                            openFullMedia()
                                        }
                                    }
                                },
                                onExpand = {
                                    if (message.mediaSpoiler && !mediaRevealed) {
                                        spoilerRevealed = true
                                    } else {
                                        reportClick(media = true, fullscreen = false) {
                                            openFullMedia()
                                        }
                                    }
                                },
                            )
                        }
                    }

                    downloadable -> {
                        if (mediaKey == null) {
                            SponsoredFailure(message.mediaKind ?: "document")
                        } else {
                            SponsoredOpenMediaRow(
                                message = message,
                                busy = mediaBusy || clickBusy,
                                revealed = mediaRevealed,
                                onReveal = { spoilerRevealed = true },
                                onOpen = {
                                    reportClick(media = true, fullscreen = false) {
                                        openFullMedia()
                                    }
                                },
                            )
                        }
                    }

                    // Webpage text/link only: mediaKind stays null and the
                    // webpage block below carries it. Every other kind is
                    // named as unavailable, never silently dropped.
                    webpageUrl == null && message.unsupported.isEmpty() ->
                        SponsoredFailure(message.mediaKind ?: "unknown")
                }
            }

            if (webpageUrl != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clickable(enabled = !clickBusy && !mediaBusy) {
                            reportClick(media = true, fullscreen = false) {
                                openUrl(webpageUrl)
                            }
                        },
                ) {
                    listOfNotNull(
                        message.webpageSiteName,
                        message.webpageTitle,
                        message.webpageDescription,
                        message.webpageAuthor,
                        message.webpageType,
                        webpageDurationText,
                    ).filter { it.isNotBlank() }.forEachIndexed { index, line ->
                        Text(
                            text = line,
                            style = when {
                                index == 0 && accentBrush != null ->
                                    MaterialTheme.typography.labelMedium
                                        .copy(brush = accentBrush)

                                index == 0 -> MaterialTheme.typography.labelMedium
                                else -> MaterialTheme.typography.bodySmall
                            },
                            color = if (index == 0) {
                                accent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    message.webpageDisplayUrl?.takeIf { it.isNotBlank() }?.let { displayUrl ->
                        Text(
                            text = displayUrl,
                            style = if (accentBrush != null) {
                                MaterialTheme.typography.bodySmall
                                    .copy(brush = accentBrush)
                            } else {
                                MaterialTheme.typography.bodySmall
                            },
                            color = accent,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                if (webpageEmbedUrl != null) {
                    SponsoredWebpageEmbed(
                        accountSessionKey = state.accountSessionKey,
                        message = message,
                        embedUrl = webpageEmbedUrl,
                        busy = clickBusy || mediaBusy,
                        onOpenExternal = { target ->
                            reportClick(media = true, fullscreen = false) {
                                openUrl(target)
                            }
                        },
                    )
                }
            }

            message.unsupported.forEach { part -> SponsoredFailure(part) }
            message.colorError?.let { failure ->
                val colorFailure = when {
                    failure.startsWith("peer_color_not_found:") -> stringResource(
                        R.string.dialog_sponsored_color_not_found,
                        failure.removePrefix("peer_color_not_found:"),
                    )

                    failure == "input_peer_color_collectible" -> stringResource(
                        R.string.dialog_sponsored_color_unsupported,
                    )

                    else -> failure
                }
                Text(
                    text = stringResource(
                        R.string.dialog_sponsored_color_failed,
                        colorFailure,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                message.backgroundEmojiId?.let { emojiId ->
                    CustomEmojiGlyph(documentId = emojiId, fallback = "")
                }
                Text(
                    text = message.title,
                    style = if (accentBrush != null) {
                        MaterialTheme.typography.titleMedium.copy(brush = accentBrush)
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (message.message.isNotBlank()) {
                val entities = remember(state.accountSessionKey, messageKey, message.entitiesJson) {
                    TextEntities.parse(message.entitiesJson)
                }
                val rendered = sponsoredAnnotatedText(
                    context = context,
                    message = message,
                    entities = entities,
                    linkColor = accent,
                    linkBrush = accentBrush,
                    errorColor = MaterialTheme.colorScheme.error,
                    spoilerRevealed = spoilerRevealed,
                    onSpoilerClick = { spoilerRevealed = true },
                    onLink = { href ->
                        reportClick(media = false, fullscreen = false) { openUrl(href) }
                    },
                    onDate = { epoch, flags ->
                        // A date tap is a sponsored click and is
                        // reported like every other tap on the card.
                        reportClick(media = false, fullscreen = false) {
                            selectedDate = epoch to flags
                        }
                    },
                    onEntityTap = { kind, slice ->
                        reportClick(media = false, fullscreen = false) {
                            when (kind) {
                                "hashtag", "cashtag" -> openUrl(
                                    "tg://search?query=" +
                                        URLEncoder.encode(slice, "UTF-8"),
                                )

                                else -> {
                                    scope.launch {
                                        clipboard.setClipEntry(
                                            ClipEntry(
                                                android.content.ClipData
                                                    .newPlainText(kind, slice),
                                            ),
                                        )
                                    }
                                    mediaNotice = copiedNotice
                                }
                            }
                        }
                    },
                    onTonAddress = { address ->
                        reportClick(media = false, fullscreen = false) {
                            openUrl("ton://transfer/$address")
                        }
                    },
                )
                Text(
                    text = rendered.first,
                    style = MaterialTheme.typography.bodyMedium,
                    inlineContent = customEmojiInlineMap(message.message, entities),
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (clickBusy) {
                    Text(
                        text = stringResource(R.string.dialog_sponsored_opening),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                rendered.third.forEach { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                rendered.second.forEach { failure ->
                    Text(
                        text = stringResource(R.string.dialog_sponsored_failed, failure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            listOfNotNull(message.sponsorInfo, message.additionalInfo)
                .filter { it.isNotBlank() }
                .forEach { info ->
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                if (message.buttonText.isNotBlank()) {
                    Text(
                        text = message.buttonText,
                        style = if (accentBrush != null) {
                            MaterialTheme.typography.labelLarge.copy(brush = accentBrush)
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        color = accent,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = !clickBusy && !mediaBusy) {
                                reportClick(media = false, fullscreen = false) {
                                    openUrl(message.url)
                                }
                            }
                            .padding(vertical = 8.dp),
                    )
                } else {
                    Row(modifier = Modifier.weight(1f)) {}
                }
                if (message.canReport) {
                    TextButton(
                        onClick = {
                            state.startReport(
                                scope,
                                message,
                                adsHiddenNotice,
                                reportedNotice,
                                reportUnexpectedNotice,
                            )
                        },
                        enabled = state.reportFlow == null && !clickBusy && !mediaBusy,
                    ) {
                        Text(text = stringResource(R.string.dialog_sponsored_report))
                    }
                }
            }
            mediaNotice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            mediaError?.let { failure ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.dialog_sponsored_failed, failure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = 4.dp),
                    )
                    TextButton(
                        onClick = {
                            reportClick(media = true, fullscreen = false) {
                                openFullMedia()
                            }
                        },
                        enabled = !mediaBusy && !clickBusy,
                    ) {
                        Text(text = stringResource(R.string.dialog_retry_load))
                    }
                }
            }
        }
    }

    selectedDate?.let { (epoch, flags) ->
        AppAlertDialog(
            onDismissRequest = { selectedDate = null },
            title = { Text(text = formatSponsoredDate(epoch, flags)) },
            text = {
                Text(
                    text = SimpleDateFormat.getDateTimeInstance(
                        SimpleDateFormat.FULL,
                        SimpleDateFormat.MEDIUM,
                        Locale.getDefault(),
                    ).format(Date(epoch * 1000L)),
                )
            },
            confirmButton = {
                TextButton(onClick = { selectedDate = null }) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
            },
        )
    }

    videoPath?.let { path ->
        SponsoredFullscreenVideo(
            path = path,
            buttonText = message.buttonText,
            onError = { failure ->
                mediaError = failure
                videoPath = null
            },
            onDismiss = { videoPath = null },
            onMediaClick = {
                reportClick(media = true, fullscreen = true) { openUrl(message.url) }
            },
            onButtonClick = {
                reportClick(media = false, fullscreen = true) { openUrl(message.url) }
            },
        )
    }
}

/**
 * Webpage embed rendered inline at the server's embed size. When the
 * embed cannot load here, the failure is named and the external open
 * stays available; nothing is dropped silently.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SponsoredWebpageEmbed(
    accountSessionKey: String,
    message: SponsoredMessage,
    embedUrl: String,
    busy: Boolean,
    onOpenExternal: (String) -> Unit,
) {
    var embedError by remember(
        accountSessionKey, message.randomId.sponsoredKey(), embedUrl,
    ) {
        mutableStateOf<String?>(null)
    }
    val embedSizeMissing = stringResource(R.string.dialog_sponsored_embed_size_missing)
    val embedUrlInvalid = stringResource(R.string.dialog_sponsored_embed_url_invalid)
    val embedFailed = stringResource(R.string.dialog_sponsored_embed_failed)
    val embedHttpFailed = stringResource(R.string.dialog_sponsored_embed_http_failed)
    val width = message.webpageEmbedWidth
    val height = message.webpageEmbedHeight
    val hasSize = (width ?: 0) > 0 && (height ?: 0) > 0
    val isWebUrl = embedUrl.startsWith("https://") || embedUrl.startsWith("http://")
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = listOfNotNull(
                message.webpageEmbedType,
                if (hasSize) "${width}x$height" else null,
                embedUrl,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!hasSize) {
            Text(
                text = stringResource(
                    R.string.dialog_sponsored_failed,
                    embedSizeMissing,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (!isWebUrl) {
            Text(
                text = stringResource(
                    R.string.dialog_sponsored_failed,
                    embedUrlInvalid.replace("%1\$s", embedUrl),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp),
            )
        } else if (embedError == null) {
            // Keyed by account and embed URL: a changed account or URL
            // creates a fresh WebView instead of reusing one still
            // showing the previous embed.
            key(accountSessionKey, message.randomId.sponsoredKey(), embedUrl) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.mediaPlaybackRequiresUserGesture = true
                            settings.setSupportZoom(false)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val next = request?.url?.toString().orEmpty()
                                    if (next.isBlank() || next == embedUrl) return false
                                    onOpenExternal(next)
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        embedError = embedFailed.replace(
                                            "%1\$s",
                                            error?.description?.toString().orEmpty(),
                                        )
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        embedError = embedHttpFailed
                                            .replace(
                                                "%1\$d",
                                                (errorResponse?.statusCode ?: 0).toString(),
                                            )
                                            .replace(
                                                "%2\$s",
                                                errorResponse?.reasonPhrase.orEmpty(),
                                            )
                                    }
                                }
                            }
                            loadUrl(embedUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .aspectRatio(
                            if (hasSize) {
                                (width!!.toFloat() / height!!).coerceIn(0.5f, 2.5f)
                            } else {
                                16f / 9f
                            },
                        ),
                    onRelease = { view ->
                        runCatching {
                            view.stopLoading()
                            view.loadUrl("about:blank")
                            view.destroy()
                        }
                    },
                )
            }
        }
        embedError?.let { failure ->
            Text(
                text = stringResource(R.string.dialog_sponsored_failed, failure),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = stringResource(R.string.dialog_sponsored_embed_external),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        TextButton(onClick = { onOpenExternal(embedUrl) }, enabled = !busy) {
            Text(text = stringResource(R.string.dialog_sponsored_open_media))
        }
    }
}

@Composable
private fun SponsoredFailure(kind: String) {
    Text(
        text = stringResource(R.string.dialog_sponsored_media_unavailable, kind),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun SponsoredOpenMediaRow(
    message: SponsoredMessage,
    busy: Boolean,
    revealed: Boolean,
    onReveal: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Text(
            text = listOfNotNull(
                stringResource(
                    R.string.dialog_sponsored_media,
                    message.mediaKind.orEmpty(),
                ),
                message.mediaFileName,
                message.mediaMimeType,
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (message.mediaSpoiler && !revealed) {
            TextButton(onClick = onReveal) {
                Text(text = stringResource(R.string.dialog_format_spoiler))
            }
        } else {
            TextButton(onClick = onOpen, enabled = !busy) {
                Text(text = stringResource(R.string.dialog_sponsored_open_media))
            }
        }
    }
}

/**
 * Full sponsored photo through the message-media download path, decoded
 * sampled so a large photo cannot OOM the card. The inline thumb shows
 * until the full photo lands; failures name themselves and can retry.
 * A spoiler photo stays covered until tapped.
 */
@Composable
private fun SponsoredPhoto(
    client: MtprotoClient,
    chatId: PeerId,
    mediaKey: Int,
    thumb: ByteArray?,
    spoiler: Boolean,
    revealed: Boolean,
    onReveal: () -> Unit,
    onTap: () -> Unit,
) {
    val context = LocalContext.current
    val photoDecodeFailed =
        stringResource(R.string.dialog_sponsored_photo_decode_failed)
    var fullBitmap by remember(mediaKey) { mutableStateOf<Bitmap?>(null) }
    var error by remember(mediaKey) { mutableStateOf<String?>(null) }
    var retryKey by remember(mediaKey) { mutableIntStateOf(0) }
    val shownRevealed = !spoiler || revealed

    LaunchedEffect(mediaKey, retryKey) {
        error = null
        val dir = File(context.cacheDir, "media/sponsored")
        dir.mkdirs()
        val dest = File(dir, "${chatId.value}_$mediaKey")
        when (val result = client.downloadMessageMedia(chatId, mediaKey, dest.absolutePath)) {
            is Outcome.Ok -> {
                fullBitmap = withContext(Dispatchers.IO) {
                    decodeSampledFile(File(result.value), maxDimension = 1600)
                }
                if (fullBitmap == null) {
                    error = photoDecodeFailed
                }
            }

            is Outcome.Err -> error = result.message
        }
    }

    val thumbBitmap = remember(thumb) {
        thumb?.let { decodeSampledBytes(it, maxDimension = 800) }
    }
    val shown = fullBitmap ?: thumbBitmap
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable {
                if (spoiler && !shownRevealed) {
                    onReveal()
                } else {
                    onTap()
                }
            },
    ) {
        if (shown != null) {
            Image(
                bitmap = shown.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
            )
        } else if (error == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
        }
        if (spoiler && !shownRevealed) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.dialog_format_spoiler),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.surface,
                )
            }
        }
    }
    error?.let { failure ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.dialog_sponsored_failed, failure),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { retryKey++ }) {
                Text(text = stringResource(R.string.dialog_retry_load))
            }
        }
    }
}

@Composable
private fun SponsoredVideoCover(
    client: MtprotoClient,
    chatId: PeerId,
    coverKey: Int?,
    coverThumb: ByteArray?,
    spoiler: Boolean,
    revealed: Boolean,
    onReveal: () -> Unit,
    onTap: () -> Unit,
    onExpand: () -> Unit,
) {
    val shownRevealed = !spoiler || revealed
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        if (coverKey != null) {
            SponsoredPhoto(
                client = client,
                chatId = chatId,
                mediaKey = coverKey,
                thumb = coverThumb,
                spoiler = spoiler,
                revealed = revealed,
                onReveal = onReveal,
                onTap = onTap,
            )
        } else {
            val thumbBitmap = remember(coverThumb) {
                coverThumb?.let { decodeSampledBytes(it, maxDimension = 800) }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable {
                        if (spoiler && !shownRevealed) {
                            onReveal()
                        } else {
                            onTap()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (spoiler && !shownRevealed) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_format_spoiler),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.surface,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(56.dp)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    CircleShape,
                )
                .clickable { onExpand() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.dialog_media_fullscreen),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun SponsoredFullscreenVideo(
    path: String,
    buttonText: String,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
    onMediaClick: () -> Unit,
    onButtonClick: () -> Unit,
) {
    val videoFailed = stringResource(R.string.dialog_sponsored_video_failed)
    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setMediaController(
                            MediaController(ctx).also { it.setAnchorView(this) },
                        )
                        setVideoPath(path)
                        setOnPreparedListener { it.start() }
                        setOnErrorListener { _, what, extra ->
                            onError(
                                videoFailed
                                    .replace("%1\$d", what.toString())
                                    .replace("%2\$d", extra.toString()),
                            )
                            true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onMediaClick() },
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (buttonText.isNotBlank()) {
                    TextButton(onClick = onButtonClick) {
                        Text(text = buttonText, color = Color.White)
                    }
                }
                Row(modifier = Modifier.weight(1f)) {}
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.dialog_media_exit_fullscreen),
                        color = Color.White,
                    )
                }
            }
        }
    }
}

/**
 * Sponsored `message` text with every entity kind the native mapper
 * produces. Links, dates and TON addresses are tappable; custom emoji
 * render inline; anything that cannot be rendered is named in the
 * returned failures instead of being dropped silently.
 */
private fun sponsoredAnnotatedText(
    context: android.content.Context,
    message: SponsoredMessage,
    entities: List<id.vern.zetagram.core.models.TextEntity>,
    linkColor: Color,
    linkBrush: Brush?,
    errorColor: Color,
    spoilerRevealed: Boolean,
    onSpoilerClick: () -> Unit,
    onLink: (String) -> Unit,
    onDate: (Long, String) -> Unit,
    onTonAddress: (String) -> Unit,
    onEntityTap: (String, String) -> Unit,
): Triple<AnnotatedString, List<String>, List<String>> {
    val text = message.message
    val failures = mutableListOf<String>()
    val notes = mutableListOf<String>()
    val valid = entities.filter { entity ->
        val ok = entity.offset >= 0 && entity.length > 0 &&
            entity.offset + entity.length <= text.length
        if (!ok) {
            failures += context.getString(
                R.string.dialog_sponsored_entity_out_of_range,
                entity.kind,
            )
        }
        ok
    }
    val linkStyle = TextLinkStyles(
        style = if (linkBrush != null) {
            SpanStyle(brush = linkBrush, textDecoration = TextDecoration.Underline)
        } else {
            SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
        },
    )
    val annotated = buildAnnotatedString {
        appendWithCustomEmoji(text, valid)
        applyMessageEntities(
            text = text,
            entities = valid.filter {
                it.kind !in setOf(
                    "custom_emoji", "date", "ton_address", "unknown",
                    "diff_insert", "diff_replace", "diff_delete",
                    "hashtag", "bot_command", "cashtag", "bank_card",
                    "blockquote", "pre",
                )
            },
            linkColor = linkColor,
            linkBrush = linkBrush,
            revealSpoilers = spoilerRevealed,
            onLink = onLink,
            onSpoilerClick = onSpoilerClick,
        )
        valid.forEach { entity ->
            val start = entity.offset
            val end = entity.offset + entity.length
            when (entity.kind) {
                "date" -> {
                    val epoch = entity.url?.toLongOrNull()
                    if (epoch == null) {
                        failures += context.getString(
                            R.string.dialog_sponsored_entity_date_no_timestamp,
                        )
                        addStyle(SpanStyle(color = errorColor), start, end)
                    } else {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = "sponsored-date:$epoch",
                                styles = linkStyle,
                                linkInteractionListener = {
                                    onDate(epoch, entity.oldText.orEmpty())
                                },
                            ),
                            start,
                            end,
                        )
                    }
                }

                "ton_address" -> {
                    val address = text.substring(start, end).trim()
                    if (address.isEmpty()) {
                        failures += context.getString(R.string.dialog_sponsored_entity_ton_empty)
                    } else {
                        addLink(
                            LinkAnnotation.Clickable(
                                tag = "sponsored-ton:$address",
                                styles = linkStyle,
                                linkInteractionListener = { onTonAddress(address) },
                            ),
                            start,
                            end,
                        )
                    }
                }

                "unknown" -> {
                    failures += context.getString(R.string.dialog_sponsored_entity_unknown)
                    addStyle(
                        SpanStyle(
                            color = errorColor,
                            textDecoration = TextDecoration.Underline,
                        ),
                        start,
                        end,
                    )
                }

                "custom_emoji" -> {
                    if (entity.url?.toLongOrNull() == null) {
                        failures += context.getString(
                            R.string.dialog_sponsored_entity_custom_emoji_no_id,
                        )
                    }
                }

                "text_url" -> {
                    if (entity.url.isNullOrBlank()) {
                        failures += context.getString(
                            R.string.dialog_sponsored_entity_text_url_no_url,
                        )
                    }
                }

                "diff_insert" -> addStyle(
                    SpanStyle(background = Color(0xFF2E7D32).copy(alpha = 0.30f)),
                    start,
                    end,
                )

                "diff_delete" -> addStyle(
                    SpanStyle(
                        background = Color(0xFFC62828).copy(alpha = 0.30f),
                        textDecoration = TextDecoration.LineThrough,
                    ),
                    start,
                    end,
                )

                "diff_replace" -> {
                    addStyle(
                        SpanStyle(background = Color(0xFFF9A825).copy(alpha = 0.35f)),
                        start,
                        end,
                    )
                    val oldText = entity.oldText.orEmpty()
                    if (oldText.isBlank()) {
                        failures += context.getString(
                            R.string.dialog_sponsored_entity_diff_replace_no_old,
                        )
                    } else {
                        notes += context.getString(
                            R.string.dialog_sponsored_entity_diff_replace_old, oldText,
                        )
                    }
                }

                "hashtag", "bot_command", "cashtag" -> addLink(
                    LinkAnnotation.Clickable(
                        tag = "sponsored-entity:${entity.kind}:$start",
                        styles = linkStyle,
                        linkInteractionListener = {
                            onEntityTap(entity.kind, text.substring(start, end))
                        },
                    ),
                    start,
                    end,
                )

                "bank_card" -> {
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = Color.Black.copy(alpha = 0.08f),
                            textDecoration = TextDecoration.Underline,
                        ),
                        start,
                        end,
                    )
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = "sponsored-entity:bank_card:$start",
                            styles = TextLinkStyles(),
                            linkInteractionListener = {
                                onEntityTap(entity.kind, text.substring(start, end))
                            },
                        ),
                        start,
                        end,
                    )
                }

                "blockquote" -> {
                    addStyle(
                        if (linkBrush != null) {
                            SpanStyle(
                                fontStyle = FontStyle.Italic,
                                brush = linkBrush,
                                alpha = 0.92f,
                            )
                        } else {
                            SpanStyle(
                                fontStyle = FontStyle.Italic,
                                color = linkColor.copy(alpha = 0.92f),
                            )
                        },
                        start,
                        end,
                    )
                    if (entity.url == "collapsed") {
                        notes += context.getString(
                            R.string.dialog_sponsored_entity_blockquote_collapsed,
                        )
                    }
                }

                "pre" -> {
                    addStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = Color.Black.copy(alpha = 0.08f),
                        ),
                        start,
                        end,
                    )
                    entity.url?.takeIf { it.isNotBlank() }?.let { language ->
                        notes += context.getString(
                            R.string.dialog_sponsored_entity_pre_language, language,
                        )
                    }
                }

                "mention_name" -> {
                    if (entity.url.isNullOrBlank()) {
                        failures += context.getString(
                            R.string.dialog_sponsored_entity_mention_name_no_id,
                        )
                    }
                }
            }
        }
    }
    return Triple(annotated, failures.distinct(), notes.distinct())
}

private fun formatSponsoredDate(epochSeconds: Long, flags: String): String {
    val date = Date(epochSeconds * 1000L)
    val parts = flags.split(",").filter { it.isNotBlank() }.toSet()
    if ("relative" in parts) {
        return DateUtils.getRelativeTimeSpanString(
            epochSeconds * 1000L,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }
    val pattern = buildString {
        if ("day_of_week" in parts) append("EEEE ")
        when {
            "long_date" in parts -> append("MMMM d, yyyy ")
            "short_date" in parts -> append("MMM d ")
        }
        when {
            "long_time" in parts -> append("h:mm:ss a")
            "short_time" in parts -> append("h:mm a")
        }
    }.trim()
    if (pattern.isEmpty()) {
        return SimpleDateFormat.getDateTimeInstance(
            SimpleDateFormat.MEDIUM,
            SimpleDateFormat.SHORT,
            Locale.getDefault(),
        ).format(date)
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(date)
}

/** Sampled decode: bounds first, then the largest power-of-two sample. */
private fun decodeSampledFile(file: File, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    }
    return runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
}

private fun decodeSampledBytes(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
    }
    return runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.getOrNull()
}

private fun sampleSize(width: Int, height: Int, maxDimension: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= maxDimension || height / (sample * 2) >= maxDimension) {
        sample *= 2
    }
    return sample
}

/**
 * Real extension from the server file name or MIME type. Nothing is
 * invented: with neither, the file keeps no extension.
 */
private fun sponsoredMediaExtension(message: SponsoredMessage): String? {
    val fromName = message.mediaFileName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.substringAfterLast('.', "")
        ?.lowercase()
        ?.takeIf { ext ->
            ext.length in 1..10 && ext.all { it.isLetterOrDigit() }
        }
    if (fromName != null) return fromName
    val mime = message.mediaMimeType
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase()
        ?.takeIf { it.contains('/') }
        ?: return null
    return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        ?.lowercase()
        ?.takeIf { ext -> ext.all { it.isLetterOrDigit() } }
}

/**
 * Display name for opening downloaded media, path-stripped, real
 * extension. Without a server file name the honest [unnamedLabel] is
 * used; no file name is invented.
 */
private fun sponsoredDisplayName(message: SponsoredMessage, unnamedLabel: String): String {
    val raw = message.mediaFileName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.filter { !it.isISOControl() }
        ?.trim()
        ?.trim('.')
        .orEmpty()
    val extension = sponsoredMediaExtension(message)
    if (raw.isBlank()) {
        return if (extension != null) "$unnamedLabel.$extension" else unnamedLabel
    }
    val hasExtension = raw.substringAfterLast('.', "")
        .let { it.length in 1..10 && it.all { ch -> ch.isLetterOrDigit() } }
    return if (hasExtension || extension == null) raw else "$raw.$extension"
}

/**
 * Whether a sniffed MIME type agrees with the server's, allowing the
 * container families a header sniff cannot tell apart (zip-based
 * documents, mp4/ogg/webm audio vs video).
 */
private fun sponsoredMimeMatches(serverMime: String, sniffedMime: String): Boolean {
    if (serverMime == sniffedMime) return true
    return when (sniffedMime) {
        "application/zip" -> serverMime in setOf(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/epub+zip",
            "application/vnd.android.package-archive",
            "application/java-archive",
        )

        "video/mp4" -> serverMime in setOf("audio/mp4", "video/quicktime", "video/3gpp")
        "audio/ogg" -> serverMime in setOf("video/ogg", "application/ogg")
        "video/webm" -> serverMime == "audio/webm"
        "image/jpeg" -> serverMime == "image/jpg"
        else -> false
    }
}

/** MIME type from the downloaded bytes themselves. */
private fun sniffMimeType(file: File): String? {
    val header = ByteArray(16)
    val read = runCatching {
        file.inputStream().use { it.read(header) }
    }.getOrDefault(0)
    if (read < 4) return null
    fun startsWith(vararg bytes: Int): Boolean =
        bytes.indices.all { header[it] == bytes[it].toByte() }
    return when {
        startsWith(0xFF, 0xD8, 0xFF) -> "image/jpeg"
        startsWith(0x89, 0x50, 0x4E, 0x47) -> "image/png"
        startsWith(0x47, 0x49, 0x46, 0x38) -> "image/gif"
        read >= 12 && header.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
            header.copyOfRange(8, 12).contentEquals("WEBP".toByteArray()) -> "image/webp"

        read >= 8 && header.copyOfRange(4, 8).contentEquals("ftyp".toByteArray()) ->
            "video/mp4"

        startsWith(0x1A, 0x45, 0xDF, 0xA3) -> "video/webm"
        startsWith(0x25, 0x50, 0x44, 0x46) -> "application/pdf"
        startsWith(0x50, 0x4B, 0x03, 0x04) -> "application/zip"
        startsWith(0x49, 0x44, 0x33) || startsWith(0xFF, 0xFB) -> "audio/mpeg"
        startsWith(0x4F, 0x67, 0x67, 0x53) -> "audio/ogg"
        else -> null
    }
}
