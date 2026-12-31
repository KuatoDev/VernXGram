package id.vern.zetagram.feature.dialog.store

import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.database.CloudDraftSyncStatus
import id.vern.zetagram.core.database.OutgoingSendSyncState
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.entity.OutgoingTextSendEntity
import id.vern.zetagram.core.models.BotCommand
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ChatAccess
import id.vern.zetagram.core.models.ChatActionKind
import id.vern.zetagram.core.models.CloudDraft
import id.vern.zetagram.core.models.ContactImportAttempt
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.InlineBotResults
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageViewer
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.MessageViewers
import id.vern.zetagram.core.models.OutboxReadState
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.RichMessagePolicy
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.StyledText
import id.vern.zetagram.core.models.TextEntity
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.WebpagePreview
import id.vern.zetagram.feature.dialog.DialogTextToolsState
import id.vern.zetagram.feature.dialog.DraftMention
import id.vern.zetagram.feature.dialog.InlineBotQuery
import id.vern.zetagram.feature.dialog.MediaCreationState
import id.vern.zetagram.feature.dialog.MentionCandidate
import id.vern.zetagram.feature.dialog.ViewerPageState

internal sealed interface Msg {
    data class TextTools(val value: DialogTextToolsState) : Msg
    data class MediaCreation(val value: MediaCreationState) : Msg
    data class Loading(val value: Boolean) : Msg
    data class LoadingOlder(val value: Boolean, val prefetch: Boolean = false) : Msg
    data class LoadingNewer(val value: Boolean) : Msg
    data class ServerHistoryBoundary(val value: Int?) : Msg
    data class ChecklistMutating(val messageId: Int, val value: Boolean) : Msg
    data class PollVoting(val messageId: Int, val value: Boolean) : Msg
    data class ContactImportState(
        val attempt: ContactImportAttempt?,
        val busy: Boolean = false,
        val error: TelegramError? = null
    ) : Msg

    data class ContactAdmitted(val randomId: Long) : Msg
    data class ContactRequest(val spec: id.vern.zetagram.core.models.ContactSendSpec?) : Msg
    data class ChecklistAdmitted(val randomId: Long) : Msg
    data class PollAdmitted(val randomId: Long) : Msg
    data class Sending(val value: Boolean) : Msg
    data class Title(val value: String) : Msg
    data class IsSelf(val value: Boolean) : Msg
    data class IsGroup(val value: Boolean) : Msg
    data class IsChannel(val value: Boolean) : Msg
    data class IsBot(val value: Boolean) : Msg
    data class BotCommands(val value: List<BotCommand>) : Msg
    data class CachedChatMeta(
        val title: String?,
        val isSelf: Boolean,
        val isGroup: Boolean,
        val isChannel: Boolean,
        val isBot: Boolean?,
        val isForum: Boolean,
        val rights: ChatAccess?,
        val muted: Boolean?,
        val unreadCount: Int?,
        val readInboxMaxId: Int?,
        val readOutboxMaxId: Int?,
        val peerStatus: String?,
        val peerStatusAt: Long?,
        val emojiStatusDocumentId: Long?,
        val photoCacheKey: String?,
        val anchorMessageId: Int?,
    ) : Msg
    data class Senders(val value: Map<PeerId, Profile>) : Msg
    data class SenderTags(val value: Map<PeerId, String>) : Msg
    data class CloudDraftRestored(
        val value: CloudDraft, val markdown: Boolean = false
    ) : Msg

    data class OutgoingMediaSends(val value: List<OutgoingMediaSend>) : Msg

    data class OutgoingTextSends(val value: List<OutgoingTextSendEntity>) : Msg

    data class OutgoingSendSync(val value: OutgoingSendSyncState) : Msg
    data class DraftSync(val value: CloudDraftSyncStatus) : Msg
    data class Draft(val value: String) : Msg
    data class DraftFormatting(val value: Boolean) : Msg
    data class DraftEntities(val value: List<TextEntity>) : Msg
    data class DraftPreview(val value: StyledText?, val hasMarkdown: Boolean) : Msg
    data class PendingAttach(val items: List<UploadItem>) : Msg
    data class ReplyTo(val value: Message?, val focusComposer: Boolean = false) : Msg
    data class Editing(val value: Message?, val itemId: Int? = null) : Msg
    data class ForwardMessage(val value: Message?) : Msg
    data class ForwardTargets(val value: List<Chat>) : Msg
    data class ForwardQuery(val value: String) : Msg
    data class Forwarding(val value: Boolean) : Msg
    data class ForwardHint(val value: String?) : Msg
    data class Rights(val access: ChatAccess) : Msg

    data class SearchQuery(val value: String) : Msg
    data class Searching(val value: Boolean) : Msg
    data class Messages(
        val value: List<Message>,
        val fromCache: Boolean,
        val replace: Boolean = false,
        val liveEdge: Boolean = false,
        val searchHit: Boolean = false,
    ) : Msg

    data class Prepend(val value: List<Message>) : Msg
    data class AppendOlder(val value: List<Message>) : Msg
    data class ReplacePending(val pendingId: Int, val sent: Message) : Msg
    data class BindPending(val randomId: Long, val messageId: Int) : Msg
    data class MessageEdited(val value: Message) : Msg
    data class MessagesDeleted(val ids: Set<Int>) : Msg
    data class ClearingHistory(val value: Boolean) : Msg
    data class AutoDeletePeriod(val value: Int) : Msg
    data class AutoDeleteBusy(val value: Boolean) : Msg
    data class AutoDeleteError(val value: String?) : Msg
    data class AutoDeleteQueued(val value: Int?) : Msg
    data class AutoDeleteFailedPeriod(val value: Int?) : Msg
    data class HistoryCleared(val maxId: Int) : Msg
    data class Append(val value: Message) : Msg
    data class HasOlder(val value: Boolean) : Msg
    data class HasNewer(val value: Boolean) : Msg
    data class PinnedListOpen(val value: Boolean) : Msg
    data class UnreadCount(val value: Int) : Msg
    data class UnreadMentionsCount(val value: Int) : Msg
    data class UnreadReactionsCount(val value: Int) : Msg
    data class ReadInbox(val value: Int) : Msg
    data class Pinned(val value: List<Message>) : Msg
    data class PinnedIndex(val value: Int) : Msg
    data class CanPinMessages(val value: Boolean) : Msg
    data class Error(val value: TelegramError?) : Msg
    data class HistoryError(val value: TelegramError?) : Msg
    data class HistoryRetrying(val value: Boolean) : Msg
    data class Typing(
        val userId: PeerId,
        val name: String?,
        val active: Boolean,
        val action: String = ChatActionKind.Typing.wire,
    ) : Msg

    data class PeerStatus(val status: String?, val at: Long?) : Msg
    data class EmojiStatus(val documentId: Long?) : Msg
    data class ChatProfile(
        val members: Int?,
        val online: Int?,
        val authoritative: Boolean = false,
    ) : Msg

    data class ReadOutbox(val value: Int) : Msg
    data class ReadReceiptConfig(val value: id.vern.zetagram.core.models.ReadReceiptConfig) : Msg
    data class Viewers(val messageId: Int, val value: MessageViewers) : Msg
    data class ViewerPage(
        val messageId: Int, val poll: Boolean, val value: ViewerPageState
    ) : Msg

    data class ReactionUsers(
        val messageId: Int,
        val value: List<MessageViewer>,
    ) : Msg

    data class PollVoters(
        val messageId: Int,
        val value: List<MessageViewer>,
    ) : Msg

    data class FilteredReactionUsers(
        val key: String,
        val value: List<MessageViewer>,
    ) : Msg

    data class FilteredReactionPage(
        val key: String,
        val value: ViewerPageState,
    ) : Msg

    data class GifSearch(
        val query: String,
        val results: InlineBotResults?,
        val loading: Boolean = false,
        val error: Boolean = false,
    ) : Msg

    data class RichComposer(
        val enabled: Boolean,
        val policy: RichMessagePolicy? = null,
        val error: String? = null,
    ) : Msg

    data class OutboxRead(val messageId: Int, val value: OutboxReadState) : Msg
    data class MarkFailed(val pendingId: Int) : Msg
    data class Drop(val messageId: Int) : Msg
    data class PhotoCacheKey(val value: String?) : Msg
    data class Anchor(
        val value: Int?,
        val atTop: Boolean = false,
        val requestId: String = java.util.UUID.randomUUID().toString(),
    ) : Msg

    data class SavedGifs(val value: List<SavedGif>, val error: Boolean = false) : Msg
    data class SavedGifsLoaded(val value: Boolean) : Msg
    data class GifPicker(val open: Boolean) : Msg
    data class ComposerPanel(val value: String?) : Msg
    data class EmojiTab(val value: String) : Msg
    data class StickerSets(val value: List<StickerPack>, val error: Boolean = false) : Msg
    data class EmojiSets(val value: List<StickerPack>, val error: Boolean = false) : Msg
    data class StickerPackLoading(val setId: Long) : Msg
    data class StickerPackLoaded(val value: StickerPack) : Msg
    data class StickerPackFailed(val setId: Long) : Msg
    data class StickerSuggestions(
        val emoticon: String?,
        val documentIds: List<Long> = emptyList(),
        val premiumDocumentIds: List<Long> = emptyList(),
        val loading: Boolean = false,
        val error: Boolean = false,
    ) : Msg
    data class Reactions(val messageId: Int, val json: String) : Msg
    data class PendingChat(val chatId: PeerId?, val messageId: Int?) : Msg
    data class DiscussionUnread(val value: Int) : Msg
    data class RecentReactions(val value: List<ReactionChoice>) : Msg
    data class IsForum(val value: Boolean) : Msg
    data class Topics(
        val value: List<ForumTopic>,
        val count: Int,
        val append: Boolean = false,
    ) : Msg

    data class LoadingTopics(val value: Boolean) : Msg
    data class HasMoreTopics(val value: Boolean) : Msg
    data class TopicActionInFlight(val topicId: Int, val value: Boolean) : Msg
    data class TopicActionError(val value: TelegramError?) : Msg
    data class TopicNotifySettings(val topicId: Int, val value: NotifySettings) : Msg
    data class TopicNotifyLoading(val topicId: Int, val value: Boolean) : Msg
    data class TopicClosed(val value: Boolean) : Msg
    data class TopicHeader(
        val title: String,
        val iconColor: Int,
        val iconEmojiId: Long?,
    ) : Msg

    data class BotNotice(val text: String?, val alert: Boolean = false) : Msg
    data class BotButtonBusy(val messageId: Int?, val buttonIndex: Int = -1) : Msg
    data class BotUrl(val value: String?) : Msg
    data class BotPayment(val value: id.vern.zetagram.feature.dialog.BotPaymentConfirmation?) : Msg
    data class BotLogin(val value: id.vern.zetagram.feature.dialog.BotLoginConfirmation?) : Msg
    data class BotKeyboardRequest(val value: String?) : Msg
    data class SendAsPeers(
        val value: List<id.vern.zetagram.core.models.PeerRef>?,
        val loading: Boolean = false,
    ) : Msg

    data class BotRequestPeer(val value: id.vern.zetagram.feature.dialog.BotRequestPeerState?) : Msg
    data class BotWebApp(val value: id.vern.zetagram.feature.dialog.BotWebAppSession?) : Msg
    data class BotWebAppEvent(val type: String, val dataJson: String) : Msg
    data class ClearBotWebAppEvent(val seq: Long) : Msg
    data class BotShare(val value: id.vern.zetagram.feature.dialog.BotShareState?) : Msg
    data class BotMenuButton(val text: String?) : Msg
    data class CopyText(val value: String?) : Msg
    data class KeyboardDismissedKey(val value: String?) : Msg
    data class InlineQuery(val value: InlineBotQuery?) : Msg
    data class InlinePage(
        val results: InlineBotResults?,
        val loading: Boolean = false,
        val error: Boolean = false,
    ) : Msg

    data class MentionQuery(val value: String?) : Msg
    data class MentionPage(
        val candidates: List<MentionCandidate>,
        val loading: Boolean = false,
        val hasMore: Boolean = false,
    ) : Msg

    data class DraftMentions(val value: List<DraftMention>) : Msg
    data class Membership(
        val left: Boolean? = null,
        val muted: Boolean? = null,
        val blockedByMe: Boolean? = null,
        val canSendPlain: Boolean? = null,
        val canSendPhotos: Boolean? = null,
        val canSendPolls: Boolean? = null,
    ) : Msg

    data class LinkPreview(
        val preview: WebpagePreview?,
        val url: String? = null,
        val fixed: Boolean = false,
        val loading: Boolean = false,
        val hidden: Boolean = false,
        val choice: String? = null,
        val urls: List<String> = emptyList(),
    ) : Msg
}
