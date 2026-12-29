package id.vern.zetagram.network.bridge.commerce

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.BotWebView
import id.vern.zetagram.core.models.CommerceRow
import id.vern.zetagram.core.models.PaymentForm
import id.vern.zetagram.core.models.PaymentResult
import id.vern.zetagram.core.models.StarsStatus
import id.vern.zetagram.core.models.ValidatedPaymentInfo
import id.vern.zetagram.network.bridge.session.SessionCore

internal class CommerceApi(private val core: SessionCore) : CommerceOps {
    override suspend fun getStarsStatus(peerId: Long, ton: Boolean): Outcome<StarsStatus> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarsStatus failed") { handle -> core.native.getStarsStatus(handle, peerId, ton).let { it.toModel() } }
    }
    override suspend fun getStarsTransactions(peerId: Long, ton: Boolean, inbound: Boolean, outbound: Boolean, offset: String, limit: Int): Outcome<StarsStatus> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarsTransactions failed") { handle -> core.native.getStarsTransactions(handle, peerId, ton, inbound, outbound, offset, limit).let { it.toModel() } }
    }
    override suspend fun getStarsSubscriptions(peerId: Long, offset: String): Outcome<StarsStatus> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarsSubscriptions failed") { handle -> core.native.getStarsSubscriptions(handle, peerId, offset).let { it.toModel() } }
    }
    override suspend fun changeStarsSubscription(peerId: Long, subscriptionId: String, canceled: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("changeStarsSubscription failed") { handle -> core.native.changeStarsSubscription(handle, peerId, subscriptionId, canceled) }
    }
    override suspend fun getStarGifts(hash: Int): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarGifts failed") { handle -> core.native.getStarGifts(handle, hash).map { it.toModel() } }
    }
    override suspend fun getSavedStarGifts(peerId: Long, offset: String, limit: Int, collectionId: Int?): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSavedStarGifts failed") { handle -> core.native.getSavedStarGifts(handle, peerId, offset, limit, collectionId).map { it.toModel() } }
    }
    override suspend fun checkCanSendGift(giftId: Long): Outcome<String> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("checkCanSendGift failed") { handle -> core.native.checkCanSendGift(handle, giftId) }
    }
    override suspend fun upgradeStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, keepOriginalDetails: Boolean): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("upgradeStarGift failed") { handle -> core.native.upgradeStarGift(handle, peerId, msgId, savedId, slug, keepOriginalDetails) }
    }
    override suspend fun saveStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, unsave: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("saveStarGift failed") { handle -> core.native.saveStarGift(handle, peerId, msgId, savedId, slug, unsave) }
    }
    override suspend fun convertStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("convertStarGift failed") { handle -> core.native.convertStarGift(handle, peerId, msgId, savedId, slug) }
    }
    override suspend fun deleteStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("deleteStarGift failed") { handle -> core.native.deleteStarGift(handle, peerId, msgId, savedId, slug) }
    }
    override suspend fun transferStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, toPeerId: Long): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("transferStarGift failed") { handle -> core.native.transferStarGift(handle, peerId, msgId, savedId, slug, toPeerId) }
    }
    override suspend fun getStarGiftCollections(peerId: Long): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarGiftCollections failed") { handle -> core.native.getStarGiftCollections(handle, peerId).map { it.toModel() } }
    }
    override suspend fun createStarGiftCollection(peerId: Long, title: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("createStarGiftCollection failed") { handle -> core.native.createStarGiftCollection(handle, peerId, title).let { it.toModel() } }
    }
    override suspend fun deleteStarGiftCollection(peerId: Long, collectionId: Int): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("deleteStarGiftCollection failed") { handle -> core.native.deleteStarGiftCollection(handle, peerId, collectionId) }
    }
    override suspend fun renameStarGiftCollection(peerId: Long, collectionId: Int, title: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("renameStarGiftCollection failed") { handle -> core.native.renameStarGiftCollection(handle, peerId, collectionId, title).let { it.toModel() } }
    }
    override suspend fun reorderStarGiftCollections(peerId: Long, order: List<Int>): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("reorderStarGiftCollections failed") { handle -> core.native.reorderStarGiftCollections(handle, peerId, order) }
    }
    override suspend fun getPaymentForm(peerId: Long, msgId: Int, slug: String): Outcome<PaymentForm> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getPaymentForm failed") { handle -> core.native.getPaymentForm(handle, peerId, msgId, slug).let { it.toModel() } }
    }
    override suspend fun validateRequestedInfo(peerId: Long, msgId: Int, slug: String, save: Boolean, name: String, phone: String, email: String, streetLine1: String, streetLine2: String, city: String, region: String, countryIso2: String, postCode: String): Outcome<ValidatedPaymentInfo> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("validateRequestedInfo failed") { handle -> core.native.validateRequestedInfo(handle, peerId, msgId, slug, save, name, phone, email, streetLine1, streetLine2, city, region, countryIso2, postCode).let { it.toModel() } }
    }
    override suspend fun sendStarsPaymentForm(formId: Long, peerId: Long, msgId: Int, slug: String): Outcome<PaymentResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendStarsPaymentForm failed") { handle -> core.native.sendStarsPaymentForm(handle, formId, peerId, msgId, slug).let { it.toModel() } }
    }
    override suspend fun sendPaymentForm(formId: Long, peerId: Long, msgId: Int, slug: String, requestedInfoId: String?, shippingOptionId: String?, savedCredentialsId: String, password: String, tipAmount: Long): Outcome<PaymentResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendPaymentForm failed") { handle -> core.native.sendPaymentForm(handle, formId, peerId, msgId, slug, requestedInfoId, shippingOptionId, savedCredentialsId, password, tipAmount).let { it.toModel() } }
    }
    override suspend fun getPaymentReceipt(peerId: Long, msgId: Int): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getPaymentReceipt failed") { handle -> core.native.getPaymentReceipt(handle, peerId, msgId).let { it.toModel() } }
    }
    override suspend fun getSavedPaymentInfo(): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getSavedPaymentInfo failed") { handle -> core.native.getSavedPaymentInfo(handle).let { it.toModel() } }
    }
    override suspend fun clearSavedPaymentInfo(credentials: Boolean, info: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("clearSavedPaymentInfo failed") { handle -> core.native.clearSavedPaymentInfo(handle, credentials, info) }
    }
    override suspend fun getPremiumPromo(): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getPremiumPromo failed") { handle -> core.native.getPremiumPromo(handle).map { it.toModel() } }
    }
    override suspend fun checkGiftCode(slug: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("checkGiftCode failed") { handle -> core.native.checkGiftCode(handle, slug).let { it.toModel() } }
    }
    override suspend fun applyGiftCode(slug: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("applyGiftCode failed") { handle -> core.native.applyGiftCode(handle, slug) }
    }
    override suspend fun getQuickReplies(): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getQuickReplies failed") { handle -> core.native.getQuickReplies(handle).map { it.toModel() } }
    }
    override suspend fun getQuickReplyMessages(shortcutId: Int): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getQuickReplyMessages failed") { handle -> core.native.getQuickReplyMessages(handle, shortcutId).map { it.toModel() } }
    }
    override suspend fun getBusinessSettings(): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getBusinessSettings failed") { handle -> core.native.getBusinessSettings(handle).map { it.toModel() } }
    }
    override suspend fun editQuickReplyShortcut(shortcutId: Int, shortcut: String): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("editQuickReplyShortcut failed") { handle -> core.native.editQuickReplyShortcut(handle, shortcutId, shortcut) }
    }
    override suspend fun deleteQuickReplyShortcut(shortcutId: Int): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("deleteQuickReplyShortcut failed") { handle -> core.native.deleteQuickReplyShortcut(handle, shortcutId) }
    }
    override suspend fun reorderQuickReplies(order: List<Int>): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("reorderQuickReplies failed") { handle -> core.native.reorderQuickReplies(handle, order) }
    }
    override suspend fun sendQuickReplyMessages(peerId: Long, shortcutId: Int, messageIds: List<Int>, randomIds: List<Long>): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendQuickReplyMessages failed") { handle -> core.native.sendQuickReplyMessages(handle, peerId, shortcutId, messageIds, randomIds) }
    }
    override suspend fun deleteQuickReplyMessages(shortcutId: Int, messageIds: List<Int>): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("deleteQuickReplyMessages failed") { handle -> core.native.deleteQuickReplyMessages(handle, shortcutId, messageIds) }
    }
    override suspend fun updateBusinessGreeting(shortcutId: Int, noActivityDays: Int, clear: Boolean, confirmAllPrivateChats: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateBusinessGreeting failed") { handle -> core.native.updateBusinessGreeting(handle, shortcutId, noActivityDays, clear, confirmAllPrivateChats) }
    }
    override suspend fun updateBusinessAway(shortcutId: Int, schedule: String, offlineOnly: Boolean, clear: Boolean, confirmAllPrivateChats: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateBusinessAway failed") { handle -> core.native.updateBusinessAway(handle, shortcutId, schedule, offlineOnly, clear, confirmAllPrivateChats) }
    }
    override suspend fun updateBusinessWorkHours(timezoneId: String, weeklyOpen: String, clear: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateBusinessWorkHours failed") { handle -> core.native.updateBusinessWorkHours(handle, timezoneId, weeklyOpen, clear) }
    }
    override suspend fun updateBusinessLocation(latitude: Double, longitude: Double, address: String, clear: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateBusinessLocation failed") { handle -> core.native.updateBusinessLocation(handle, latitude, longitude, address, clear) }
    }
    override suspend fun updateBusinessIntro(title: String, description: String, clear: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateBusinessIntro failed") { handle -> core.native.updateBusinessIntro(handle, title, description, clear) }
    }
    override suspend fun getConnectedBots(): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getConnectedBots failed") { handle -> core.native.getConnectedBots(handle).map { it.toModel() } }
    }
    override suspend fun updateConnectedBot(botPeerId: Long, rights: String, deleted: Boolean, confirmAllPrivateChats: Boolean): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateConnectedBot failed") { handle -> core.native.updateConnectedBot(handle, botPeerId, rights, deleted, confirmAllPrivateChats) }
    }
    override suspend fun toggleConnectedBotPaused(peerId: Long, paused: Boolean): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("toggleConnectedBotPaused failed") { handle -> core.native.toggleConnectedBotPaused(handle, peerId, paused) }
    }
    override suspend fun disablePeerConnectedBot(peerId: Long): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("disablePeerConnectedBot failed") { handle -> core.native.disablePeerConnectedBot(handle, peerId) }
    }
    override suspend fun getPaidMessagesRevenue(userPeerId: Long, parentPeerId: Long?): Outcome<Long> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getPaidMessagesRevenue failed") { handle -> core.native.getPaidMessagesRevenue(handle, userPeerId, parentPeerId) }
    }
    override suspend fun toggleNoPaidMessagesException(userPeerId: Long, requirePayment: Boolean, refundCharged: Boolean, parentPeerId: Long?): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("toggleNoPaidMessagesException failed") { handle -> core.native.toggleNoPaidMessagesException(handle, userPeerId, requirePayment, refundCharged, parentPeerId) }
    }
    override suspend fun toggleSuggestedPostApproval(peerId: Long, msgId: Int, reject: Boolean, scheduleDate: Int?, rejectComment: String?): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("toggleSuggestedPostApproval failed") { handle -> core.native.toggleSuggestedPostApproval(handle, peerId, msgId, reject, scheduleDate, rejectComment) }
    }
    override suspend fun sendPaidReaction(peerId: Long, msgId: Int, count: Int, anonymous: Boolean, privacyPeerId: Long?): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendPaidReaction failed") { handle -> core.native.sendPaidReaction(handle, peerId, msgId, count, anonymous, privacyPeerId) }
    }
    override suspend fun togglePaidReactionPrivacy(peerId: Long, msgId: Int, anonymous: Boolean, privacyPeerId: Long?): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("togglePaidReactionPrivacy failed") { handle -> core.native.togglePaidReactionPrivacy(handle, peerId, msgId, anonymous, privacyPeerId) }
    }
    override suspend fun sendPaidMediaUpload(peerId: Long, starsAmount: Long, item: id.vern.zetagram.core.models.UploadItem, payload: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendPaidMediaUpload failed") { handle ->
            core.native.sendPaidMediaUpload(
                handle, peerId, starsAmount,
                uniffi.monogram_mtproto.UploadItemDto(
                    path = item.path,
                    kind = item.kind,
                    mimeType = item.mimeType,
                    fileName = item.fileName,
                    caption = item.caption,
                    entitiesJson = null,
                    duration = item.duration,
                    width = item.width,
                    height = item.height,
                    randomId = item.randomId,
                ),
                payload,
            )
        }
    }
    override suspend fun requestBotWebView(peerId: Long, botPeerId: Long, mode: String, url: String, startParam: String, appShortName: String, platform: String): Outcome<BotWebView> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("requestBotWebView failed") { handle -> core.native.requestBotWebView(handle, peerId, botPeerId, mode, url, startParam, appShortName, platform).let { it.toModel() } }
    }
    override suspend fun sendWebViewData(botPeerId: Long, buttonText: String, data: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendWebViewData failed") { handle -> core.native.sendWebViewData(handle, botPeerId, buttonText, data) }
    }
    override suspend fun getBotApp(botPeerId: Long, shortName: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getBotApp failed") { handle -> core.native.getBotApp(handle, botPeerId, shortName).let { it.toModel() } }
    }
    override suspend fun getBotMenuButton(botPeerId: Long): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getBotMenuButton failed") { handle -> core.native.getBotMenuButton(handle, botPeerId).let { it.toModel() } }
    }
    override suspend fun getGameHighScores(peerId: Long, msgId: Int, userPeerId: Long): Outcome<List<CommerceRow>> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getGameHighScores failed") { handle -> core.native.getGameHighScores(handle, peerId, msgId, userPeerId).map { it.toModel() } }
    }
    override suspend fun getGameCallbackUrl(peerId: Long, msgId: Int): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getGameCallbackUrl failed") { handle -> core.native.getGameCallbackUrl(handle, peerId, msgId).let { it.toModel() } }
    }
    override suspend fun requestUrlAuth(peerId: Long, msgId: Int, buttonId: Int, url: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("requestUrlAuth failed") { handle -> core.native.requestUrlAuth(handle, peerId, msgId, buttonId, url).let { it.toModel() } }
    }
    override suspend fun acceptUrlAuth(peerId: Long, msgId: Int, buttonId: Int, url: String, writeAllowed: Boolean, sharePhoneNumber: Boolean): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("acceptUrlAuth failed") { handle -> core.native.acceptUrlAuth(handle, peerId, msgId, buttonId, url, writeAllowed, sharePhoneNumber).let { it.toModel() } }
    }
    override suspend fun declineUrlAuth(url: String): Outcome<Boolean> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("declineUrlAuth failed") { handle -> core.native.declineUrlAuth(handle, url) }
    }
    override suspend fun getStarGiftPaymentForm(peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): Outcome<PaymentForm> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("getStarGiftPaymentForm failed") { handle -> core.native.getStarGiftPaymentForm(handle, peerId, giftId, message, hideName, includeUpgrade).let { it.toModel() } }
    }
    override suspend fun sendStarGiftForm(formId: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): Outcome<PaymentResult> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("sendStarGiftForm failed") { handle -> core.native.sendStarGiftForm(handle, formId, peerId, giftId, message, hideName, includeUpgrade).let { it.toModel() } }
    }
    override suspend fun updateStarGiftCollectionGifts(peerId: Long, collectionId: Int, add: Boolean, msgId: Int, savedId: Long, slug: String): Outcome<CommerceRow> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updateStarGiftCollectionGifts failed") { handle -> core.native.updateStarGiftCollectionGifts(handle, peerId, collectionId, add, msgId, savedId, slug).let { it.toModel() } }
    }
    override suspend fun createQuickReply(shortcut: String, message: String): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("createQuickReply failed") { handle -> core.native.createQuickReply(handle, shortcut, message) }
    }
    override suspend fun updatePaidMessagesPrice(peerId: Long, stars: Long, broadcastMessagesAllowed: Boolean): Outcome<Unit> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        return core.rpc("updatePaidMessagesPrice failed") { handle -> core.native.updatePaidMessagesPrice(handle, peerId, stars, broadcastMessagesAllowed) }
    }
}

private fun uniffi.monogram_mtproto.CommerceRowDto.toModel() = CommerceRow(
    id, title, subtitle, amount, extra,
    stickerDocumentId = extra.split(' ')
        .firstOrNull { it.startsWith("sticker=") }
        ?.substringAfter('=')?.toLongOrNull() ?: 0L,
)

private fun uniffi.monogram_mtproto.StarsStatusDto.toModel() =
    StarsStatus(balance, nanos, ton, nextOffset, rows.map { it.toModel() })

private fun uniffi.monogram_mtproto.PaymentFormDto.toModel() = PaymentForm(
    formId, kind, title, description, currency, total, url, nativeProvider,
    canSaveCredentials, passwordMissing, savedCredentials.map { it.toModel() },
    prices.map { it.toModel() }, needsName, needsPhone, needsEmail, needsShipping, flexible,
)

private fun uniffi.monogram_mtproto.ValidatedInfoDto.toModel() =
    ValidatedPaymentInfo(id, shippingOptions.map { it.toModel() })

private fun uniffi.monogram_mtproto.PaymentResultDto.toModel() = PaymentResult(kind, url)

private fun uniffi.monogram_mtproto.WebViewDto.toModel() = BotWebView(url, queryId, fullsize)
