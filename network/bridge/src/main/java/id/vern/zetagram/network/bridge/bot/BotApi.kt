package id.vern.zetagram.network.bridge.bot

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.RequestPeerSpec
import id.vern.zetagram.core.models.RequestPeerTargetFlags
import id.vern.zetagram.network.bridge.session.SessionCore

internal class BotApi(private val core: SessionCore) : BotOps {

    private suspend fun <T> read(fallback: String, block: (Long) -> T): Outcome<T> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc(fallback) { handle -> block(handle) }
    }

    private suspend fun <T> write(fallback: String, block: (Long) -> T): Outcome<T> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpcWrite(fallback) { handle -> block(handle) }
    }

    override suspend fun getRequestPeerButton(
        chatId: PeerId,
        messageId: Int,
        buttonIndex: Int,
        buttonText: String,
    ): Outcome<RequestPeerSpec> = read("getRequestPeerButton failed") { handle ->
        val dto = core.native.getRequestPeerButton(
            handle, chatId.value, messageId, buttonIndex, buttonText,
        )
        RequestPeerSpec(
            buttonId = dto.buttonId,
            kind = dto.kind,
            maxQuantity = dto.maxQuantity,
            bot = dto.bot,
            premium = dto.premium,
            creator = dto.creator,
            botParticipant = dto.botParticipant,
            hasUsername = dto.hasUsername,
            forum = dto.forum,
            suggestedName = dto.suggestedName,
            suggestedUsername = dto.suggestedUsername,
        )
    }

    override suspend fun getRequestPeerTargetFlags(
        botPeerId: PeerId,
        peerIds: List<PeerId>,
        needPremium: Boolean,
        needCreator: Boolean,
        needHasUsername: Boolean,
        needBotParticipant: Boolean,
    ): Outcome<List<RequestPeerTargetFlags>> = read("getRequestPeerTargetFlags failed") { handle ->
        core.native.getRequestPeerTargetFlags(
            handle,
            botPeerId.value,
            peerIds.map { it.value },
            needPremium,
            needCreator,
            needHasUsername,
            needBotParticipant,
        ).map { dto ->
            RequestPeerTargetFlags(
                peerId = PeerId(dto.peerId),
                premium = dto.premium,
                creator = dto.creator,
                hasUsername = dto.hasUsername,
                botParticipant = dto.botParticipant,
            )
        }
    }

    override suspend fun sendBotRequestedPeer(
        chatId: PeerId,
        messageId: Int,
        buttonId: Int,
        peerIds: List<PeerId>,
    ): Outcome<Unit> = write("sendBotRequestedPeer failed") { handle ->
        core.native.sendBotRequestedPeer(
            handle, chatId.value, messageId, buttonId, peerIds.map { it.value },
        )
    }

    override suspend fun allowBotSendMessage(botPeerId: PeerId): Outcome<Boolean> =
        write("allowBotSendMessage failed") { handle ->
            core.native.allowBotSendMessage(handle, botPeerId.value)
        }

    override suspend fun invokeWebViewCustomMethod(
        botPeerId: PeerId,
        customMethod: String,
        paramsJson: String,
    ): Outcome<String> = write("invokeWebViewCustomMethod failed") { handle ->
        core.native.invokeWebViewCustomMethod(handle, botPeerId.value, customMethod, paramsJson)
    }

    override suspend fun prolongWebView(
        peerId: PeerId,
        botPeerId: PeerId,
        queryId: Long,
    ): Outcome<Boolean> = write("prolongWebView failed") { handle ->
        core.native.prolongWebView(handle, peerId.value, botPeerId.value, queryId)
    }

    override suspend fun setOwnEmojiStatus(documentId: Long, until: Int): Outcome<Boolean> =
        write("setOwnEmojiStatus failed") { handle ->
            core.native.setOwnEmojiStatus(handle, documentId, until)
        }

    override suspend fun sendPreparedInlineMessage(
        peerId: PeerId,
        botPeerId: PeerId,
        preparedId: String,
    ): Outcome<Unit> = write("sendPreparedInlineMessage failed") { handle ->
        core.native.sendPreparedInlineMessage(handle, peerId.value, botPeerId.value, preparedId)
    }
}
