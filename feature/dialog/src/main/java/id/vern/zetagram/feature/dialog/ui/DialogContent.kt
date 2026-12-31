package id.vern.zetagram.feature.dialog.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.ui.components.AppModalSheet
import id.vern.zetagram.core.ui.components.LocalNavChatMorphEnabled
import id.vern.zetagram.core.ui.components.LocalNavMorphWindow
import id.vern.zetagram.core.ui.components.NAV_MORPH_WINDOW_MILLIS
import id.vern.zetagram.feature.dialog.DialogComponent
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogContent(
    component: DialogComponent,
    modifier: Modifier = Modifier,
    // False in expanded list-detail: no morph pair there, so the opening
    // window must not hold the stagger/pinned/subtitle static either.
    morphEnabled: Boolean = true,
) {
    val state by component.state.collectAsStateWithLifecycle()
    var mediaViewerSeenBy by remember { mutableStateOf<Message?>(null) }
    val receiptHolder = remember { ReadReceiptHolder() }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    // Opening morph window: the avatar/title shared-element transform is
    // the one animation of the open transition, so the message stagger,
    // pinned bar and status subtitle inside stay static until it lands.
    // First composition is the open; a retained chat room returning from
    // under the profile keeps this false and animates normally.
    var morphWindow by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(NAV_MORPH_WINDOW_MILLIS.toLong())
        morphWindow = false
    }
    CompositionLocalProvider(
        LocalMarkupParser provides component.markup,
        LocalReadReceiptHolder provides receiptHolder,
        LocalNavChatMorphEnabled provides morphEnabled,
        LocalNavMorphWindow provides (morphWindow && morphEnabled),
    ) {
        val canReply = state.canSendPlain || state.canSendPhotos
        val onDelete = remember(component) {
            { messages: List<Message>, revoke: Boolean ->
                messages.forEach { component.onDelete(it.id.id, revoke) }
            }
        }
        val deleteOfferFn = remember(component) {
            { messages: List<Message> ->
                deleteOffer(component.state.value, messages, System.currentTimeMillis() / 1000)
            }
        }
        val onShowInChat = remember(component) {
            { message: Message -> component.onJumpToMessage(message.id.id) }
        }
        val onReply = remember(component, canReply) {
            if (canReply) {
                { message: Message ->
                    if (messageMenuActions(component.state.value, message).canReply) {
                        component.onReply(message, focusComposer = true)
                    }
                }
            } else {
                null
            }
        }
        val onEnsureReceipts = remember(component) {
            { message: Message -> component.onLoadReadReceipts(message.id.id) }
        }
        val knownChatMessages = remember(component) {
            { component.state.value.messages }
        }
        MessageMediaViewerScope(
            repository = component.mediaRepository,
            onCaptionUrl = { url -> absoluteLink(url)?.let { runCatching { uriHandler.openUri(it) } } },
            onCaptionMention = { target -> runCatching { uriHandler.openUri(target) } },
            chatCanForward = state.canForward,
            onForward = component::onForwardMessages,
            onDelete = onDelete,
            deleteOffer = deleteOfferFn,
            onShowInChat = onShowInChat,
            onReply = onReply,
            onEnsureReceipts = onEnsureReceipts,
            onOpenSeenBy = { message -> mediaViewerSeenBy = message },
            knownChatMessages = knownChatMessages,
        ) {
            DialogScreen(component, modifier)
        }
        val sheetMessage = mediaViewerSeenBy
        if (sheetMessage != null) {
            AppModalSheet(onDismissRequest = { mediaViewerSeenBy = null }) {
                MessageSeenByRow(
                    viewers = receiptHolder.viewers?.invoke(sheetMessage),
                    viewerAvatar = { viewer -> receiptHolder.avatar?.invoke(viewer) },
                    mediaRepository = component.mediaRepository,
                    onOpenProfile = { id ->
                        mediaViewerSeenBy = null
                        component.onOpenPeer(PeerId(id))
                    },
                    startExpanded = true,
                )
            }
        }
    }
}
