package id.vern.zetagram.feature.chats

import id.vern.zetagram.core.models.Chat
import id.vern.zetagram.core.models.ForumIo
import id.vern.zetagram.core.models.PeerId

/**
 * How a chat-list row is removed, mirroring Telegram: private and bot chats
 * delete the dialog, a basic group is left and then deleted, and a
 */
internal enum class DeleteChatKind {
    Saved,
    User,
    Bot,
    BasicGroup,
    Supergroup,
    Channel,
    ;

    /** `messages.deleteHistory` revoke (delete for both sides) exists for private chats only. */
    val revokeOffer: Boolean get() = this == User

    /** Leaving is the whole removal; there is no dialog history to delete. */
    val leaveOnly: Boolean get() = this == Supergroup || this == Channel
}

internal fun deleteChatKind(
    chat: Chat,
    selfPeerId: PeerId?,
): DeleteChatKind =
    when {
        chat.id == selfPeerId -> DeleteChatKind.Saved
        chat.isChannel -> DeleteChatKind.Channel
        ForumIo.isChannelPeer(chat.id) -> DeleteChatKind.Supergroup
        chat.id.value < 0 -> DeleteChatKind.BasicGroup
        chat.isBot -> DeleteChatKind.Bot
        else -> DeleteChatKind.User
    }
