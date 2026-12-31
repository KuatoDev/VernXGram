package id.vern.zetagram.feature.dialog

import android.os.Looper.getMainLooper
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import kotlinx.coroutines.Dispatchers
import id.vern.zetagram.core.common.telegram.TelegramError
import id.vern.zetagram.core.database.CloudDraftSyncStatus
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.OutgoingSendSyncState
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.database.entity.OutgoingMediaSend
import id.vern.zetagram.core.database.entity.OutgoingTextSendEntity
import id.vern.zetagram.core.markup.KotlinMarkupParser
import id.vern.zetagram.core.markup.MarkupParser
import id.vern.zetagram.core.models.BotCommand
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.CommerceRow
import id.vern.zetagram.core.models.ContactImportAttempt
import id.vern.zetagram.core.models.ContactSendSpec
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.ForumTopic
import id.vern.zetagram.core.models.InlineBotResults
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.MessageSendOptions
import id.vern.zetagram.core.models.MessageViewer
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.MessageViewers
import id.vern.zetagram.core.models.OutboxReadState
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PeerRef
import id.vern.zetagram.core.models.Profile
import id.vern.zetagram.core.models.RequestPeerSpec
import id.vern.zetagram.core.models.ReactionChoice
import id.vern.zetagram.core.models.ReadReceiptConfig
import id.vern.zetagram.core.models.ReplyButton
import id.vern.zetagram.core.models.RichMessagePolicy
import id.vern.zetagram.core.models.SavedGif
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.core.models.StyledText
import id.vern.zetagram.core.models.TextEntities
import id.vern.zetagram.core.models.TextEntity
import id.vern.zetagram.core.models.TypingPresence
import id.vern.zetagram.core.models.UploadItem
import id.vern.zetagram.core.models.ValidatedPaymentInfo
import id.vern.zetagram.core.models.WebpagePreview
import id.vern.zetagram.feature.dialog.store.DialogExecutor
import id.vern.zetagram.feature.dialog.store.DialogReducer
import id.vern.zetagram.network.bridge.MtprotoClient
import kotlin.coroutines.CoroutineContext

data class ViewerPageState(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val nextOffset: String? = null,
    val consumedOffsets: Set<String> = emptySet(),
)

interface DialogStore : Store<DialogStore.Intent, DialogStore.State, Nothing> {
    sealed interface Intent {
        data class TextTools(
            val action: TextToolsAction,
        ) : Intent

        data class MediaCreation(
            val action: MediaCreationAction,
        ) : Intent

        data object Refresh : Intent

        data object RefreshPresence : Intent

        data object LoadOlder : Intent

        data object LoadNewer : Intent

        data class OlderViewport(
            val nearEdge: Boolean,
        ) : Intent

        data class NewerViewport(
            val nearEdge: Boolean,
        ) : Intent

        /** Drop in-flight history prefetch. Painted messages stay. */
        data object Leave : Intent

        data object Resume : Intent

        data class DraftChanged(
            val value: String,
        ) : Intent

        data class SetDraftFormatting(
            val enabled: Boolean,
        ) : Intent

        data class SetDraftEntities(
            val entities: List<TextEntity>,
        ) : Intent

        data class AttachPhoto(
            val path: String,
        ) : Intent

        data class ReplaceAttachment(
            val messageId: Int,
            val expectedKey: String,
            val item: UploadItem,
        ) : Intent

        data class AttachMedia(
            val items: List<UploadItem>,
        ) : Intent

        data class AppendMedia(
            val items: List<UploadItem>,
        ) : Intent

        data object ClearAttach : Intent

        data object FixLinkPreview : Intent

        data object DismissLinkPreview : Intent

        data object RestoreLinkPreview : Intent

        data class SelectLinkPreview(
            val url: String,
        ) : Intent

        data class ReplyTo(
            val message: Message,
            val focusComposer: Boolean = false,
        ) : Intent

        data object ClearReply : Intent

        data object DiscardDraft : Intent

        data object RetryDraftSync : Intent

        data class Edit(
            val message: Message,
            val itemId: Int? = null,
        ) : Intent

        data object CancelEdit : Intent

        data class Delete(
            val messageId: Int,
            val revoke: Boolean,
        ) : Intent

        /** Delete every message in this chat; [revoke] deletes for everyone where supported. */
        data class ClearHistory(
            val revoke: Boolean,
        ) : Intent

        data class ForwardPick(
            val message: Message,
        ) : Intent

        data object ClearForward : Intent

        data class ForwardQuery(
            val value: String,
        ) : Intent

        data class ForwardTo(
            val chatId: PeerId,
            val dropAuthor: Boolean = false,
            val dropMediaCaptions: Boolean = false,
        ) : Intent

        data object ClearForwardHint : Intent

        data class LoadContactImport(
            val spec: ContactSendSpec,
        ) : Intent

        data class ImportContact(
            val spec: ContactSendSpec,
            val retry: Boolean,
        ) : Intent

        data class SendContact(
            val spec: ContactSendSpec,
            val options: MessageSendOptions = MessageSendOptions(),
        ) : Intent

        data class SendContacts(
            val specs: List<ContactSendSpec>,
            val options: MessageSendOptions = MessageSendOptions(),
        ) : Intent

        data object ClearContactRequest : Intent

        data class SendChecklist(
            val spec: id.vern.zetagram.core.models.ChecklistSendSpec,
            val options: MessageSendOptions = MessageSendOptions(),
        ) : Intent

        data class SendPoll(
            val spec: id.vern.zetagram.core.models.PollSendSpec,
            val options: MessageSendOptions = MessageSendOptions(),
        ) : Intent

        data class SendWithOptions(
            val text: String?,
            val options: MessageSendOptions,
        ) : Intent

        data class RetryMediaSend(
            val batchId: Long,
        ) : Intent

        data class RetryTextSend(
            val randomId: Long,
        ) : Intent

        data class Send(
            val text: String? = null,
        ) : Intent

        data class SendBotCommand(
            val command: String,
        ) : Intent

        data object RetryFailed : Intent

        data class Search(
            val query: String,
        ) : Intent

        data class JumpToDate(
            val epochSeconds: Int,
        ) : Intent

        data object ClearSearch : Intent

        data class SaveScroll(
            val messageId: Int,
        ) : Intent

        data class PinMessage(
            val messageId: Int,
            val pinned: Boolean,
        ) : Intent

        data object NextPinned : Intent

        data object OpenPinnedList : Intent

        data object ClosePinnedList : Intent

        data class JumpToPinned(
            val messageId: Int,
        ) : Intent

        data class JumpToMessage(
            val messageId: Int,
        ) : Intent

        data object JumpUnread : Intent

        data object JumpMention : Intent

        data object JumpUnreadReaction : Intent

        data object JumpLatest : Intent

        data object MarkRead : Intent

        data class ReadReceipts(
            val enabled: Boolean,
        ) : Intent

        /** The user can see messages up to this id in the open history. */
        data class VisibleRead(
            val messageId: Int,
            val atLiveEdge: Boolean = false,
        ) : Intent

        data class VisibleWindow(
            val messageIds: Set<Int>,
        ) : Intent

        data object ToggleGifPicker : Intent

        data object ToggleAttachSheet : Intent

        data object CloseAttachSheet : Intent

        data object ToggleEmojiPanel : Intent

        data object ReloadPickerContent : Intent

        data class SetEmojiTab(
            val tab: String,
        ) : Intent

        data class InsertEmoji(
            val glyph: String,
        ) : Intent

        data class SendUpload(
            val path: String,
            val kind: String,
            val fileName: String = "",
            val mimeType: String = "",
            val duration: Int = 0,
            val width: Int = 0,
            val height: Int = 0,
        ) : Intent

        data class SendAlbum(
            val items: List<UploadItem>,
        ) : Intent

        data class OpenStickerPack(
            val setId: Long,
            val accessHash: Long,
        ) : Intent

        data object LoadSavedGifs : Intent

        data class SendSavedGif(
            val documentId: Long,
        ) : Intent

        data class SearchGifs(
            val query: String,
        ) : Intent

        data object LoadMoreGifSearch : Intent

        data class SendGifSearchResult(
            val resultId: String,
        ) : Intent

        data class SetRichComposer(
            val enabled: Boolean,
        ) : Intent

        data object ClearRichError : Intent

        data class SendSticker(
            val pack: StickerPack,
            val documentId: Long,
        ) : Intent

        data class LoadStickerSuggestions(
            val emoticon: String,
        ) : Intent

        data class SendSuggestedSticker(
            val documentId: Long,
        ) : Intent

        data class React(
            val messageId: Int,
            val emoticon: String = "",
            val documentId: Long = 0L,
        ) : Intent

        data class OpenComments(
            val message: Message,
        ) : Intent

        data object ClearPendingChat : Intent

        /** Load the topic list for the tab strip inside an open topic. */
        data object LoadTopics : Intent

        data object LoadMoreTopics : Intent

        data class ToggleTopicHidden(
            val topicId: Int,
            val hidden: Boolean,
        ) : Intent

        data class CreateTopic(
            val title: String,
            val randomId: Long,
            val iconColor: Int?,
            val iconEmojiId: Long?,
        ) : Intent

        data class EditTopic(
            val topicId: Int,
            val title: String?,
            val iconEmojiId: Long?,
        ) : Intent

        data class PinTopic(
            val topicId: Int,
            val pinned: Boolean,
        ) : Intent

        data class ReorderPinnedTopics(
            val order: List<Int>,
        ) : Intent

        data class DeleteTopic(
            val topicId: Int,
        ) : Intent

        data class LoadTopicNotifications(
            val topicId: Int,
        ) : Intent

        data class SetTopicNotifications(
            val topicId: Int,
            val settings: NotifySettings,
        ) : Intent

        data class SetTopicMute(
            val topicId: Int,
            val muteUntil: Int,
        ) : Intent

        data object ClearTopicActionError : Intent

        data object LoadEmojiCatalog : Intent

        data class SendInlineResult(
            val resultId: String,
        ) : Intent

        data object LoadMoreInlineResults : Intent

        data object RetryInlineResults : Intent

        data class SelectMention(
            val candidate: MentionCandidate,
        ) : Intent

        data object LoadMoreMentions : Intent

        data class BotButton(
            val messageId: Int,
            val button: ReplyButton,
            val fromKeyboard: Boolean,
            val buttonIndex: Int = -1,
        ) : Intent

        data class RemoveChecklistItem(
            val message: Message,
            val itemId: Int,
        ) : Intent

        data class ToggleChecklist(
            val messageId: Int,
            val itemId: Int,
        ) : Intent

        /** Raw option bytes from the poll payload. */
        data class ClosePoll(
            val messageId: Int,
        ) : Intent

        data class VotePoll(
            val messageId: Int,
            val options: List<ByteArray>,
        ) : Intent

        data class AppendChecklistItems(
            val messageId: Int,
            val firstId: Int,
            val titles: List<String>,
        ) : Intent

        data class SendLocation(
            val latitude: Double,
            val longitude: Double,
            val livePeriodSeconds: Int,
        ) : Intent

        data object ClearBotNotice : Intent

        data object DismissBotAlert : Intent

        data object ClearBotUrl : Intent

        data object ConfirmBotPayment : Intent

        data object CancelBotPayment : Intent

        /** Validate requested info / shipping for the open invoice checkout. */
        data class ValidateBotPayment(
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
        ) : Intent

        /** Pay the open provider invoice with a saved card (2FA password if set). */
        data class PayBotCard(
            val savedCredentialsId: String,
            val password: String,
            val shippingOptionId: String?,
        ) : Intent

        /** Open the payment provider page for the open invoice. */
        data object OpenBotPaymentProvider : Intent

        data class ConfirmBotLogin(
            val writeAllowed: Boolean,
            val sharePhoneNumber: Boolean,
        ) : Intent

        data object CancelBotLogin : Intent

        data object ClearBotKeyboardRequest : Intent

        /** Load `channels.getSendAs` peers for the per-message send-as picker. */
        data object LoadSendAsPeers : Intent

        data object ClearSendAsPeers : Intent

        data class ConfirmRequestPeer(val peerIds: List<PeerId>) : Intent

        data object CancelRequestPeer : Intent

        /** Open the bot menu-button WebApp (`messages.requestMainWebView`). */
        data object OpenBotMenuWebApp : Intent

        data object CloseBotWebApp : Intent

        /** `Telegram.WebApp.sendData` from the open WebApp. */
        data class BotWebAppSendData(val data: String) : Intent

        /** `Telegram.WebApp.openInvoice` slug from the open WebApp. */
        data class BotWebAppInvoice(val slug: String) : Intent

        data object BotWebAppWriteAccess : Intent

        data object BotWebAppRequestContact : Intent

        /** CloudStorage/custom method: `bots.invokeWebViewCustomMethod`. */
        data class BotWebAppCustomMethod(
            val requestId: String,
            val method: String,
            val paramsJson: String,
        ) : Intent

        data class BotWebAppEmojiStatus(val documentId: Long, val until: Int) : Intent

        /** `Telegram.WebApp.shareMessage`: open the chat picker for it. */
        data class BotWebAppShareMessage(val preparedId: String) : Intent

        data class ConfirmBotShare(val peerId: PeerId) : Intent

        data object CancelBotShare : Intent

        data class BotWebAppSwitchInline(val query: String, val chatTypes: List<String>) : Intent

        data object BotWebAppProlong : Intent

        data class ClearBotWebAppEvent(val seq: Long) : Intent

        data class BotWebAppNotice(val text: String) : Intent

        data class LoadReadReceipts(
            val messageId: Int,
        ) : Intent

        data class LoadReactionUsers(
            val messageId: Int,
        ) : Intent

        data class LoadFilteredReactionUsers(
            val messageId: Int,
            val emoticon: String,
            val documentId: Long,
        ) : Intent

        data class LoadPollVoters(
            val messageId: Int,
        ) : Intent

        data object ClearCopyText : Intent

        data object ReadOnlyBar : Intent

        data object ToggleMute : Intent

        data class BlockStateChanged(val blocked: Boolean) : Intent
        /** Load the server auto-delete period for the selector. */
        data object LoadAutoDelete : Intent

        /** Set the auto-delete period in seconds; 0 turns it off. */
        data class SetAutoDelete(val periodSeconds: Int) : Intent
    }

    data class State(
        val chatId: PeerId,
        val textTools: DialogTextToolsState = DialogTextToolsState(),
        val mediaCreation: MediaCreationState = MediaCreationState(),
        val title: String = "",
        val isSelf: Boolean = false,
        val isGroup: Boolean = false,
        val isChannel: Boolean = false,
        val isBot: Boolean = false,
        val botCommands: List<BotCommand> = emptyList(),
        val isForum: Boolean = false,
        val emojiStatusDocumentId: Long? = null,
        val messages: List<Message> = emptyList(),
        val senders: Map<PeerId, Profile> = emptyMap(),
        val senderTags: Map<PeerId, String> = emptyMap(),
        val draft: String = "",
        val draftFormatting: Boolean = false,
        val draftReplyId: Int = 0,
        val draftUnsupported: Boolean = false,
        val outgoingMediaSends: List<OutgoingMediaSend> = emptyList(),
        val contactImportAttempt: ContactImportAttempt? = null,
        val contactImportBusy: Boolean = false,
        val contactImportError: TelegramError? = null,
        val contactAdmissionId: Long? = null,
        val contactRequestSpec: ContactSendSpec? = null,
        val checklistAdmissionId: Long? = null,
        val pollAdmissionId: Long? = null,
        val outgoingTextSends: List<OutgoingTextSendEntity> = emptyList(),
        val outgoingSendSync: OutgoingSendSyncState = OutgoingSendSyncState(),
        val draftSync: CloudDraftSyncStatus = CloudDraftSyncStatus(),
        val draftEntities: List<TextEntity> = emptyList(),
        val draftPreview: StyledText? = null,
        val draftHasMarkdown: Boolean = false,
        val attachmentRevision: Long = 0,
        val composerRevision: Long = 0,
        val pendingAttach: List<UploadItem> = emptyList(),
        val linkPreview: WebpagePreview? = null,
        val linkPreviewUrl: String? = null,
        val linkPreviewFixed: Boolean = false,
        val linkPreviewLoading: Boolean = false,
        val linkPreviewHidden: Boolean = false,
        val linkPreviewChoice: String? = null,
        val linkPreviewUrls: List<String> = emptyList(),
        val replyTo: Message? = null,
        val composerFocusSeq: Int = 0,
        val editingChecklistItemId: Int? = null,
        val editing: Message? = null,
        val forwardMessage: Message? = null,
        val forwardTargets: List<Chat> = emptyList(),
        val forwardQuery: String = "",
        val forwarding: Boolean = false,
        val forwardHint: String? = null,
        val accessKnown: Boolean = false,
        val canView: Boolean = true,
        val canSendPlain: Boolean = true,
        val canSendPhotos: Boolean = true,
        val canSendPolls: Boolean = false,
        val left: Boolean = false,
        val muted: Boolean = false,
        val blockedByMe: Boolean = false,
        val canForward: Boolean = true,
        val canDeleteOthers: Boolean = false,
        /** Creator or `pin_messages` admin right, proven by the server object. */
        val canPinMessages: Boolean = false,
        val clearingHistory: Boolean = false,
        /** Server auto-delete period in seconds; null until loaded, 0 is off. */
        val autoDeletePeriod: Int? = null,
        val autoDeleteBusy: Boolean = false,
        /** Named auto-delete load/set failure shown inside the sheet; null is none. */
        val autoDeleteError: String? = null,
        /** Latest selection made while a load/set was in flight; applied next. */
        val autoDeleteQueuedPeriod: Int? = null,
        /** Period whose set failed; retry re-runs this set, not a load. */
        val autoDeleteFailedPeriod: Int? = null,
        val canManageTopics: Boolean = false,
        val searchQuery: String = "",
        val searching: Boolean = false,
        val loading: Boolean = false,
        val loadingOlder: Boolean = false,
        /** True while [loadingOlder] came from the automatic post-open prefetch. */
        val prefetchingOlder: Boolean = false,
        val loadingNewer: Boolean = false,
        internal val serverHistoryBoundaryId: Int? = null,
        val error: TelegramError? = null,
        val historyError: TelegramError? = null,
        val historyRetrying: Boolean = false,
        val fromCache: Boolean = false,
        val hasOlder: Boolean = true,
        val hasNewer: Boolean = false,
        val pinnedListOpen: Boolean = false,
        val sending: Boolean = false,
        val unreadCount: Int = 0,
        val unreadMentionsCount: Int = 0,
        val unreadReactionsCount: Int = 0,
        val readInboxMaxId: Int = 0,
        val pinnedMessages: List<Message> = emptyList(),
        val pinnedIndex: Int = 0,
        val typing: Boolean = false,
        val typingUsers: Map<PeerId, TypingPresence> = emptyMap(),
        val peerStatus: String? = null,
        val peerStatusAt: Long? = null,
        val membersCount: Int? = null,
        val onlineCount: Int? = null,
        val readOutboxMaxId: Int = 0,
        val photoCacheKey: String? = null,
        val anchorMessageId: Int? = null,
        val anchorRequestId: String? = null,
        /** The anchor is the first unread row: show it at the top edge, like Telegram does. */
        val anchorAtTop: Boolean = false,
        val savedGifs: List<SavedGif> = emptyList(),
        val savedGifsLoaded: Boolean = false,
        val gifSearchQuery: String = "",
        val gifSearchResults: InlineBotResults? = null,
        val gifSearchLoading: Boolean = false,
        val gifSearchError: Boolean = false,
        val richComposer: Boolean = false,
        val richPolicy: RichMessagePolicy? = null,
        val richError: String? = null,
        val savedGifsError: Boolean = false,
        val gifPickerOpen: Boolean = false,
        val composerPanel: String? = null,
        val emojiTab: String = ComposerPanels.TAB_EMOJI,
        val stickerSets: List<StickerPack> = emptyList(),
        val stickerSetsLoaded: Boolean = false,
        val stickerSetsError: Boolean = false,
        val emojiSets: List<StickerPack> = emptyList(),
        val emojiSetsLoaded: Boolean = false,
        val emojiSetsError: Boolean = false,
        val openStickerPack: StickerPack? = null,
        val loadedStickerPacks: Map<Long, StickerPack> = emptyMap(),
        val loadingStickerPackIds: Set<Long> = emptySet(),
        val failedStickerPackIds: Set<Long> = emptySet(),
        val stickerSuggestionsEmoticon: String? = null,
        val stickerSuggestionIds: List<Long> = emptyList(),
        val stickerSuggestionPremiumIds: List<Long> = emptyList(),
        val stickerSuggestionsLoading: Boolean = false,
        val stickerSuggestionsError: Boolean = false,
        val pendingChatId: PeerId? = null,
        val pendingChatMessageId: Int? = null,
        val discussionUnread: Int = 0,
        val recentReactions: List<ReactionChoice> = emptyList(),
        val threadTopId: Int = 0,
        val topics: List<ForumTopic> = emptyList(),
        val topicsCount: Int = 0,
        val loadingTopics: Boolean = false,
        val hasMoreTopics: Boolean = false,
        /** Topic ids with a management or notification write in flight; 0 is create/reorder. */
        val topicActionsInFlight: Set<Int> = emptySet(),
        val topicActionError: TelegramError? = null,
        val topicNotifySettings: Map<Int, NotifySettings> = emptyMap(),
        val topicNotifyLoading: Set<Int> = emptySet(),
        val topicClosed: Boolean = false,
        val topicIconColor: Int = 0,
        val topicIconEmojiId: Long? = null,
        val botNotice: String? = null,
        val botAlert: Boolean = false,
        /** Bot button with a request in flight; -2 is the bot menu button. */
        val botBusyMessageId: Int? = null,
        val botBusyButtonIndex: Int = -1,
        val botUrl: String? = null,
        val botPayment: BotPaymentConfirmation? = null,
        val botLogin: BotLoginConfirmation? = null,
        val botKeyboardRequest: String? = null,
        /** Send-as picker rows; null is closed, empty is still loading. */
        val sendAsPeers: List<PeerRef>? = null,
        val sendAsLoading: Boolean = false,
        val botRequestPeer: BotRequestPeerState? = null,
        val botWebApp: BotWebAppSession? = null,
        /** Native-to-JS WebApp events, delivered in order, cleared per seq. */
        val botWebAppEvents: List<BotWebAppEvent> = emptyList(),
        val botWebAppEventSeq: Long = 0L,
        val botShare: BotShareState? = null,
        /** Bot menu-button label when the bot set a WebApp menu button. */
        val botMenuButtonText: String? = null,
        val copyText: String? = null,
        val readReceiptConfig: ReadReceiptConfig = ReadReceiptConfig.Fallback,
        val messageViewers: Map<Int, MessageViewers> = emptyMap(),
        val reactionPages: Map<Int, ViewerPageState> = emptyMap(),
        val pollVoterPages: Map<Int, ViewerPageState> = emptyMap(),
        val reactionUsers: Map<Int, List<MessageViewer>> = emptyMap(),
        val filteredReactionUsers: Map<String, List<MessageViewer>> = emptyMap(),
        val filteredReactionPages: Map<String, ViewerPageState> = emptyMap(),
        val checklistMutations: Set<Int> = emptySet(),
        val pollVotesInFlight: Set<Int> = emptySet(),
        val pollVoters: Map<Int, List<MessageViewer>> = emptyMap(),
        val outboxReadStates: Map<Int, OutboxReadState> = emptyMap(),
        val keyboardDismissedKey: String? = null,
        val inlineQuery: InlineBotQuery? = null,
        val inlineResults: InlineBotResults? = null,
        val inlineLoading: Boolean = false,
        val inlineError: Boolean = false,
        val mentionToken: String? = null,
        val mentionCandidates: List<MentionCandidate> = emptyList(),
        val mentionLoading: Boolean = false,
        val mentionHasMore: Boolean = false,
        val draftMentions: List<DraftMention> = emptyList(),
    ) {
        val canCreatePoll: Boolean get() = accessKnown && canView && !left && !blockedByMe && canSendPolls
        val canCreateChecklist: Boolean
            get() = accessKnown && canView && !left && !blockedByMe && !isChannel && (if (isGroup) canSendPolls else canSendPlain)
        val isCommentThread: Boolean get() = threadTopId > 0 && !isForum
        val showTopicList: Boolean get() = ForumIo.showTopicList(isForum, threadTopId)
        val inForumTopic: Boolean get() = isForum && threadTopId > 0
    }
}

internal class DialogStoreFactory(
    private val storeFactory: StoreFactory,
    private val client: MtprotoClient,
    private val warmup: OfflineWarmup?,
    private val sessionStore: SessionMetadataStore?,
    private val chatId: PeerId,
    private val jumpToMessageId: Int = 0,
    private val threadTopMsgId: Int = 0,
    private val seedIsForum: Boolean? = null,
    private val mainContext: CoroutineContext = Dispatchers.Main,
    private val markup: MarkupParser = KotlinMarkupParser(),
    private val isPremium: () -> Boolean = { false },
    private val knownPremium: () -> Boolean? = { null },
    private val markupContext: CoroutineContext = Dispatchers.Default,
    private val initialChecklistEdit: ChecklistEditState? = null,
    private val memory: DialogMemory = DialogMemory.legacy,
) {
    fun create(): DialogStore {
        val editing = initialChecklistEdit?.message(chatId, threadTopMsgId)
        val restored = initialChecklistEdit?.takeIf { editing != null }
        val initialMessages =
            if (threadTopMsgId == 0 && jumpToMessageId == 0) {
                warmup?.recentHistory?.peek(chatId.value).orEmpty()
            } else {
                emptyList()
            }
        val initialReactions =
            if (memory.cacheAccountGlobals) memory.recentReactions.orEmpty() else emptyList()
        // Navigation calls this on the main thread. A blocking catalog read there
        // freezes the window (ANR) and leaves "Updating" on screen. The executor
        // hydrates the same catalogs off the main thread.
        if (!onAndroidMainThread()) warmPickerMemory(sessionStore, memory)
        return object : DialogStore,
            Store<DialogStore.Intent, DialogStore.State, Nothing> by storeFactory.create(
                name = "DialogStore",
                initialState = DialogStore.State(
                    chatId = chatId,
                    canSendPlain = chatId.value > 0,
                    canSendPhotos = chatId.value > 0,
                    editing = editing,
                    editingChecklistItemId = restored?.itemId,
                    draft = restored?.draft.orEmpty(),
                    draftEntities = TextEntities.parse(restored?.entitiesJson),
                    draftFormatting = restored?.markdown == true && isPremium(),
                    messages = initialMessages,
                    fromCache = initialMessages.isNotEmpty(),
                    loading = initialMessages.isEmpty(),
                    recentReactions = initialReactions,
                    pinnedMessages = memory.pins.get(chatId.value)?.messages.orEmpty(),
                    pinnedIndex = memory.pins.get(chatId.value)?.index ?: 0,
                    senderTags = memory.tags.get(chatId.value),
                    topics = memory.topics.get(chatId.value),
                    threadTopId = threadTopMsgId,
                    isForum = seedIsForum == true,
                    savedGifs = memory.gifs.get().orEmpty(),
                    savedGifsLoaded = memory.gifs.get() != null,
                    stickerSets = memory.catalogs.get(false)?.sets.orEmpty(),
                    stickerSetsLoaded = memory.catalogs.get(false) != null,
                    emojiSets = memory.catalogs.get(true)?.sets.orEmpty(),
                    emojiSetsLoaded = memory.catalogs.get(true) != null,
                    loadedStickerPacks = memory.packs.snapshot(),
                ),
                bootstrapper = SimpleBootstrapper(Unit),
                executorFactory = {
                    DialogExecutor(
                        client = client,
                        memory = memory,
                        warmup = warmup,
                        sessionStore = sessionStore,
                        chatId = chatId,
                        jumpToMessageId = jumpToMessageId,
                        threadTopMsgId = threadTopMsgId,
                        seedIsForum = seedIsForum,
                        markup = markup,
                        isPremium = isPremium,
                        knownPremium = knownPremium,
                        markupContext = markupContext,
                        mainContext = mainContext,
                    )
                },
                reducer = DialogReducer,
            ) {}
    }
}

private fun onAndroidMainThread(): Boolean = try {
    val main = getMainLooper() ?: return false
    android.os.Looper.myLooper() === main
} catch (_: RuntimeException) {
    false
}

/**
 * Open invoice checkout, frozen from `payments.getPaymentForm`: Stars
 * invoices pay with Stars, provider invoices with a saved card or on the
 * provider page. [validatedInfo] is filled after requested-info
 * validation and carries the shipping options to pick from.
 */
data class BotPaymentConfirmation(
    val formId: Long,
    val messageId: Int,
    val title: String,
    val total: Long,
    val currency: String,
    /** Invoice slug for WebApp `openInvoice`; empty for message invoices. */
    val slug: String = "",
    val kind: String = "stars",
    val description: String = "",
    val prices: List<CommerceRow> = emptyList(),
    val savedCredentials: List<CommerceRow> = emptyList(),
    val passwordMissing: Boolean = false,
    val providerUrl: String = "",
    val needsName: Boolean = false,
    val needsPhone: Boolean = false,
    val needsEmail: Boolean = false,
    val needsShipping: Boolean = false,
    val flexible: Boolean = false,
    val validatedInfo: ValidatedPaymentInfo? = null,
    val busy: Boolean = false,
)

data class BotRequestPeerState(
    val messageId: Int,
    val spec: RequestPeerSpec,
    val targets: List<Chat> = emptyList(),
    val loading: Boolean = true,
    val sending: Boolean = false,
)

/** One open bot WebApp/mini app in the in-dialog WebView. */
data class BotWebAppSession(
    val url: String,
    val botId: PeerId,
    val buttonText: String,
    val queryId: Long?,
    val fullsize: Boolean = false,
)

/** One native-to-JS WebApp event, delivered once by sequence. */
data class BotWebAppEvent(
    val seq: Long,
    val type: String,
    val dataJson: String,
)

data class BotShareState(
    val preparedId: String,
    val targets: List<Chat> = emptyList(),
    val loading: Boolean = true,
    val sending: Boolean = false,
)

data class BotLoginConfirmation(
    val messageId: Int,
    val buttonId: Int,
    val url: String,
    val domain: String,
    val requestWriteAccess: Boolean,
    val requestPhoneNumber: Boolean,
    val requestWallet: Boolean = false,
)
