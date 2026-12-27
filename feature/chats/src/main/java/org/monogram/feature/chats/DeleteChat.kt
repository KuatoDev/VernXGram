package org.monogram.feature.chats

import org.monogram.core.models.Chat
import org.monogram.core.models.ForumIo
import org.monogram.core.models.PeerId

/**
 * How a chat-list row is removed, mirroring Telegram: private and bot chats
 * delete the dialog, a basic group is left and then deleted, and a
 * supergroup or channel is left. Saved Messages gets no option.
 */
internal enum class DeleteChatKind {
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
): DeleteChatKind? =
    when {
        chat.id == selfPeerId -> null
        chat.isChannel -> DeleteChatKind.Channel
        ForumIo.isChannelPeer(chat.id) -> DeleteChatKind.Supergroup
        chat.id.value < 0 -> DeleteChatKind.BasicGroup
        chat.isBot -> DeleteChatKind.Bot
        else -> DeleteChatKind.User
    }
