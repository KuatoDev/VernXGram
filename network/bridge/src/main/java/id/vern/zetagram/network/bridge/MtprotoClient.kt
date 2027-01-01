package id.vern.zetagram.network.bridge

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.CloudDraft
import id.vern.zetagram.core.models.Folder
import id.vern.zetagram.core.models.Message
import id.vern.zetagram.core.models.OutgoingMessageResult
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PhoneCall
import id.vern.zetagram.core.models.ScheduledMessage
import id.vern.zetagram.network.bridge.account.AccountOps
import id.vern.zetagram.network.bridge.bot.BotOps
import id.vern.zetagram.core.models.SecretChatInfo
import id.vern.zetagram.core.models.SecretIncomingMessage
import id.vern.zetagram.network.bridge.calls.CallOps
import id.vern.zetagram.network.bridge.commerce.CommerceOps
import id.vern.zetagram.network.bridge.groupmanage.GroupManageOps
import id.vern.zetagram.network.bridge.chat.ChatListOps
import id.vern.zetagram.network.bridge.chat.ChatOps
import id.vern.zetagram.network.bridge.media.MediaCreationOps
import id.vern.zetagram.network.bridge.media.MediaOps
import id.vern.zetagram.network.bridge.message.MessageOps
import id.vern.zetagram.network.bridge.nearby.NearbyOps
import id.vern.zetagram.network.bridge.notify.NotifyOps
import id.vern.zetagram.network.bridge.profile.ProfileOps
import id.vern.zetagram.network.bridge.secret.SecretOps
import id.vern.zetagram.network.bridge.session.SessionOps
import id.vern.zetagram.network.bridge.stories.StoriesOps
import id.vern.zetagram.network.bridge.text.TextToolsOps
import id.vern.zetagram.network.bridge.updates.UpdatesOps
import id.vern.zetagram.network.bridge.web.WebOps

interface MtprotoClient : SessionOps, ChatOps, MessageOps, ProfileOps, MediaOps, MediaCreationOps, WebOps, NotifyOps,
    UpdatesOps, TextToolsOps, CallOps, StoriesOps, NearbyOps, CommerceOps, GroupManageOps, AccountOps, ChatListOps, SecretOps, BotOps {
    /** Collect from the selected account's client; cancel collection when switching accounts. */
    fun observeConnectionStatus(context: Context): Flow<ConnectionStatus> =
        flowOf(ConnectionStatus.Idle)
}

data class UpdatesCursor(
    val pts: Int,
    val qts: Int,
    val date: Int,
    val seq: Int,
)

data class DurableUpdateBatch(
    val accountGeneration: Long,
    val batchId: Long,
    val updates: List<MtprotoUpdate>,
    val cursor: UpdatesCursor?,
    val channelCursors: Map<Long, Int>,
)

data class DurableUpdateCommit(
    val committed: Boolean,
    val chatRows: List<Chat> = emptyList(),
)

fun interface DurableUpdateSink {
    suspend fun commit(batch: DurableUpdateBatch): Boolean

    /** Rows must come from the same transaction as a new message-only batch. Replayed receipts return no rows. */
    suspend fun commitWithChatRows(batch: DurableUpdateBatch): DurableUpdateCommit = DurableUpdateCommit(commit(batch))
}

sealed class MtprotoUpdate {
    data class ChatsChanged(
        val chats: List<Chat>,
    ) : MtprotoUpdate()

    data class NewMessage(
        val message: Message,
        val accountGeneration: Long = 0,
        val acceptedOrder: Long = 0,
        val projectedInChatList: Boolean = false,
    ) : MtprotoUpdate()

    data class CommittedChatRows(
        val accountGeneration: Long,
        val batchId: Long,
        val chats: List<Chat>,
    ) : MtprotoUpdate()

    data class OutgoingMessageAcknowledged(
        val randomId: Long,
        val result: OutgoingMessageResult,
    ) : MtprotoUpdate()

    data class OutgoingMessageId(
        val randomId: Long,
        val messageId: Int,
    ) : MtprotoUpdate()

    data class ScheduledMessageChanged(
        val message: ScheduledMessage,
    ) : MtprotoUpdate()

    data class ScheduledMessagesDeleted(
        val chatId: PeerId,
        val messageIds: List<Int>,
        val sentMessageIds: List<Int>?,
    ) : MtprotoUpdate()

    data class PollChanged(
        val pollId: Long,
    ) : MtprotoUpdate()

    data class DraftChanged(
        val draft: CloudDraft,
    ) : MtprotoUpdate()

    data class MessageEdited(
        val message: Message,
    ) : MtprotoUpdate()

    data class MessagesDeleted(
        val chatId: PeerId?,
        val messageIds: List<Int>,
        val persisted: Boolean = false,
    ) : MtprotoUpdate()

    data class MessagePinsChanged(val chatId: PeerId) : MtprotoUpdate()

    data class FoldersChanged(
        val folders: List<Folder>,
    ) : MtprotoUpdate()

    data class PeerTyping(
        val chatId: PeerId,
        val userId: PeerId,
        val typing: Boolean,
        val action: String = "",
        val threadId: Int? = null,
    ) : MtprotoUpdate()

    data class PeerStatus(
        val userId: PeerId,
        val status: String?,
        val statusAt: Long?,
    ) : MtprotoUpdate()

    data class PeerEmojiStatus(
        val userId: PeerId,
        val documentId: Long?,
    ) : MtprotoUpdate()

    data class ReadInbox(
        val chatId: PeerId,
        val maxId: Int,
        val stillUnread: Int,
    ) : MtprotoUpdate()

    data class ReadHistoryConfirmed(
        val chatId: PeerId,
        val maxId: Int,
    ) : MtprotoUpdate()

    /** A dialog's manual unread mark changed; emitted locally and by `updateDialogUnreadMark`. */
    data class DialogUnreadMark(
        val chatId: PeerId,
        val unread: Boolean,
    ) : MtprotoUpdate()

    /**
     * Notification settings changed: the per-type defaults (`users` / `chats` / `broadcasts` with
     * [chatId] 0, cached defaults must be re-read) or one peer ([peerKind] `peer`, whose dialog row
     * has to show the bell right away instead of waiting for the next dialog page).
     */
    data class NotifySettingsChanged(
        val peerKind: String,
        val chatId: PeerId,
        val muteUntil: Int,
        val topicId: Int? = null,
        /** False when `mute_until` was absent, so the dialog still inherits its type default. */
        val muteSpecified: Boolean = true,
    ) : MtprotoUpdate()

    data class ReadOutbox(
        val chatId: PeerId,
        val maxId: Int,
    ) : MtprotoUpdate()

    data class Ignored(
        val kind: String,
    ) : MtprotoUpdate()

    data object SavedGifsChanged : MtprotoUpdate()

    data class AccountPremium(
        val isPremium: Boolean,
    ) : MtprotoUpdate()

    data class MessageReactions(
        val chatId: PeerId,
        val messageId: Int,
        val reactionsJson: String,
    ) : MtprotoUpdate()

    data class DiscussionInbox(
        val channelId: PeerId,
        val topMessageId: Int,
        val readMaxId: Int,
    ) : MtprotoUpdate()

    /** Remaining unread mentions for a dialog. [stillUnread] is absolute. */
    data class UnreadMentions(
        val chatId: PeerId,
        val stillUnread: Int,
    ) : MtprotoUpdate()

    /** Remaining unread reactions for a dialog. [stillUnread] is absolute. */
    data class UnreadReactions(
        val chatId: PeerId,
        val stillUnread: Int,
    ) : MtprotoUpdate()

    data class UnreadMentionsDelta(
        val chatId: PeerId,
        val delta: Int,
        val projectedInChatList: Boolean = false,
    ) : MtprotoUpdate()

    data class UnreadReactionsDelta(
        val chatId: PeerId,
        val delta: Int,
    ) : MtprotoUpdate()

    /** Live-only `updatePhoneCall`; never persisted or replayed. */
    class PhoneCallChanged(
        val call: PhoneCall,
    ) : MtprotoUpdate()

    /** Live-only `updatePhoneCallSignalingData` for the active call. */
    class PhoneCallSignalingData(
        val phoneCallId: Long,
        val data: ByteArray,
    ) : MtprotoUpdate()

    /** Catch-up edge from the native client. Not a banner; collectors may ignore it. */
    data class SyncState(
        val isSyncing: Boolean,
    ) : MtprotoUpdate()

    /** `updateEncryption`: secret chat handshake state changed. */
    class SecretChatChanged(
        val chat: SecretChatInfo,
    ) : MtprotoUpdate()

    /** `updateNewEncryptedMessage`: raw payload; qts already applied natively. */
    class SecretMessageReceived(
        val message: SecretIncomingMessage,
    ) : MtprotoUpdate()

    class SecretChatTyping(
        val chatId: Int,
    ) : MtprotoUpdate()

    class SecretMessagesRead(
        val chatId: Int,
        val maxDate: Int,
    ) : MtprotoUpdate()
}
