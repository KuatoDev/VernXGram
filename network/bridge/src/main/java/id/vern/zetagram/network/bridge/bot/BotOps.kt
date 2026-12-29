package id.vern.zetagram.network.bridge.bot

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.RequestPeerSpec
import id.vern.zetagram.core.models.RequestPeerTargetFlags

/** Bot request-peer buttons and the calls behind the WebApp bridge. */
interface BotOps {
    /** Recover `button_id`/`peer_type` from the server copy of the bot message. */
    suspend fun getRequestPeerButton(
        chatId: PeerId,
        messageId: Int,
        buttonIndex: Int,
        buttonText: String,
    ): Outcome<RequestPeerSpec> = Outcome.Err("bot request-peer unavailable")

    /** Server flags (premium/creator/username/bot participation) per target. */
    suspend fun getRequestPeerTargetFlags(
        botPeerId: PeerId,
        peerIds: List<PeerId>,
        needPremium: Boolean,
        needCreator: Boolean,
        needHasUsername: Boolean,
        needBotParticipant: Boolean,
    ): Outcome<List<RequestPeerTargetFlags>> =
        Outcome.Err("bot request-peer unavailable")

    /** `messages.sendBotRequestedPeer`. */
    suspend fun sendBotRequestedPeer(
        chatId: PeerId,
        messageId: Int,
        buttonId: Int,
        peerIds: List<PeerId>,
    ): Outcome<Unit> = Outcome.Err("bot request-peer unavailable")

    /** `bots.allowSendMessage` for `Telegram.WebApp.requestWriteAccess`. */
    suspend fun allowBotSendMessage(botPeerId: PeerId): Outcome<Boolean> =
        Outcome.Err("bot write access unavailable")

    /** `bots.invokeWebViewCustomMethod` (CloudStorage and friends). */
    suspend fun invokeWebViewCustomMethod(
        botPeerId: PeerId,
        customMethod: String,
        paramsJson: String,
    ): Outcome<String> = Outcome.Err("webapp custom method unavailable")

    /** `messages.prolongWebView` while a keyboard WebApp stays open. */
    suspend fun prolongWebView(
        peerId: PeerId,
        botPeerId: PeerId,
        queryId: Long,
    ): Outcome<Boolean> = Outcome.Err("webapp prolong unavailable")

    /** `account.updateEmojiStatus` for `Telegram.WebApp.setEmojiStatus`. */
    suspend fun setOwnEmojiStatus(documentId: Long, until: Int): Outcome<Boolean> =
        Outcome.Err("emoji status unavailable")

    /** Send a prepared inline message for `Telegram.WebApp.shareMessage`. */
    suspend fun sendPreparedInlineMessage(
        peerId: PeerId,
        botPeerId: PeerId,
        preparedId: String,
    ): Outcome<Unit> = Outcome.Err("prepared message unavailable")
}
