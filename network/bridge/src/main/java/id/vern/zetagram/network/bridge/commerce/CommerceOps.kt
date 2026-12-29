package id.vern.zetagram.network.bridge.commerce

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.BotWebView
import id.vern.zetagram.core.models.CommerceRow
import id.vern.zetagram.core.models.PaymentForm
import id.vern.zetagram.core.models.PaymentResult
import id.vern.zetagram.core.models.StarsStatus
import id.vern.zetagram.core.models.ValidatedPaymentInfo

/** Commerce operations; peer id 0 means the signed-in account. */
interface CommerceOps {
    suspend fun getStarsStatus(peerId: Long, ton: Boolean): Outcome<StarsStatus> = Outcome.Err("commerce unsupported")
    suspend fun getStarsTransactions(peerId: Long, ton: Boolean, inbound: Boolean, outbound: Boolean, offset: String, limit: Int): Outcome<StarsStatus> = Outcome.Err("commerce unsupported")
    suspend fun getStarsSubscriptions(peerId: Long, offset: String): Outcome<StarsStatus> = Outcome.Err("commerce unsupported")
    suspend fun changeStarsSubscription(peerId: Long, subscriptionId: String, canceled: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getStarGifts(hash: Int): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun getSavedStarGifts(peerId: Long, offset: String, limit: Int, collectionId: Int?): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun checkCanSendGift(giftId: Long): Outcome<String> = Outcome.Err("commerce unsupported")
    suspend fun upgradeStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, keepOriginalDetails: Boolean): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun saveStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, unsave: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun convertStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun deleteStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun transferStarGift(peerId: Long, msgId: Int, savedId: Long, slug: String, toPeerId: Long): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun getStarGiftCollections(peerId: Long): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun createStarGiftCollection(peerId: Long, title: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun deleteStarGiftCollection(peerId: Long, collectionId: Int): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun renameStarGiftCollection(peerId: Long, collectionId: Int, title: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun reorderStarGiftCollections(peerId: Long, order: List<Int>): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getPaymentForm(peerId: Long, msgId: Int, slug: String): Outcome<PaymentForm> = Outcome.Err("commerce unsupported")
    suspend fun validateRequestedInfo(peerId: Long, msgId: Int, slug: String, save: Boolean, name: String, phone: String, email: String, streetLine1: String, streetLine2: String, city: String, region: String, countryIso2: String, postCode: String): Outcome<ValidatedPaymentInfo> = Outcome.Err("commerce unsupported")
    suspend fun sendStarsPaymentForm(formId: Long, peerId: Long, msgId: Int, slug: String): Outcome<PaymentResult> = Outcome.Err("commerce unsupported")
    /** Card checkout with a saved card; [password] is the Two-Step Verification password, empty when none is set. */
    suspend fun sendPaymentForm(formId: Long, peerId: Long, msgId: Int, slug: String, requestedInfoId: String?, shippingOptionId: String?, savedCredentialsId: String, password: String, tipAmount: Long): Outcome<PaymentResult> = Outcome.Err("commerce unsupported")
    suspend fun getPaymentReceipt(peerId: Long, msgId: Int): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun getSavedPaymentInfo(): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun clearSavedPaymentInfo(credentials: Boolean, info: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getPremiumPromo(): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun checkGiftCode(slug: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun applyGiftCode(slug: String): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun getQuickReplies(): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun getQuickReplyMessages(shortcutId: Int): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    /** Current Business settings, one row per section (greeting, away, work_hours, location, intro, paid_messages). */
    suspend fun getBusinessSettings(): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun editQuickReplyShortcut(shortcutId: Int, shortcut: String): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun deleteQuickReplyShortcut(shortcutId: Int): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun reorderQuickReplies(order: List<Int>): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun sendQuickReplyMessages(peerId: Long, shortcutId: Int, messageIds: List<Int>, randomIds: List<Long>): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun deleteQuickReplyMessages(shortcutId: Int, messageIds: List<Int>): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun updateBusinessGreeting(shortcutId: Int, noActivityDays: Int, clear: Boolean, confirmAllPrivateChats: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun updateBusinessAway(shortcutId: Int, schedule: String, offlineOnly: Boolean, clear: Boolean, confirmAllPrivateChats: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun updateBusinessWorkHours(timezoneId: String, weeklyOpen: String, clear: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun updateBusinessLocation(latitude: Double, longitude: Double, address: String, clear: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun updateBusinessIntro(title: String, description: String, clear: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getConnectedBots(): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun updateConnectedBot(botPeerId: Long, rights: String, deleted: Boolean, confirmAllPrivateChats: Boolean): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun toggleConnectedBotPaused(peerId: Long, paused: Boolean): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun disablePeerConnectedBot(peerId: Long): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getPaidMessagesRevenue(userPeerId: Long, parentPeerId: Long?): Outcome<Long> = Outcome.Err("commerce unsupported")
    suspend fun toggleNoPaidMessagesException(userPeerId: Long, requirePayment: Boolean, refundCharged: Boolean, parentPeerId: Long?): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun toggleSuggestedPostApproval(peerId: Long, msgId: Int, reject: Boolean, scheduleDate: Int?, rejectComment: String?): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun sendPaidReaction(peerId: Long, msgId: Int, count: Int, anonymous: Boolean, privacyPeerId: Long?): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun togglePaidReactionPrivacy(peerId: Long, msgId: Int, anonymous: Boolean, privacyPeerId: Long?): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun sendPaidMediaUpload(peerId: Long, starsAmount: Long, item: id.vern.zetagram.core.models.UploadItem, payload: String): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun requestBotWebView(peerId: Long, botPeerId: Long, mode: String, url: String, startParam: String, appShortName: String, platform: String): Outcome<BotWebView> = Outcome.Err("commerce unsupported")
    suspend fun sendWebViewData(botPeerId: Long, buttonText: String, data: String): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun getBotApp(botPeerId: Long, shortName: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun getBotMenuButton(botPeerId: Long): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun getGameHighScores(peerId: Long, msgId: Int, userPeerId: Long): Outcome<List<CommerceRow>> = Outcome.Err("commerce unsupported")
    suspend fun getGameCallbackUrl(peerId: Long, msgId: Int): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun requestUrlAuth(peerId: Long, msgId: Int, buttonId: Int, url: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun acceptUrlAuth(peerId: Long, msgId: Int, buttonId: Int, url: String, writeAllowed: Boolean, sharePhoneNumber: Boolean): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun declineUrlAuth(url: String): Outcome<Boolean> = Outcome.Err("commerce unsupported")
    suspend fun getStarGiftPaymentForm(peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): Outcome<PaymentForm> = Outcome.Err("commerce unsupported")
    suspend fun sendStarGiftForm(formId: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): Outcome<PaymentResult> = Outcome.Err("commerce unsupported")
    suspend fun updateStarGiftCollectionGifts(peerId: Long, collectionId: Int, add: Boolean, msgId: Int, savedId: Long, slug: String): Outcome<CommerceRow> = Outcome.Err("commerce unsupported")
    suspend fun createQuickReply(shortcut: String, message: String): Outcome<Unit> = Outcome.Err("commerce unsupported")
    suspend fun updatePaidMessagesPrice(peerId: Long, stars: Long, broadcastMessagesAllowed: Boolean): Outcome<Unit> = Outcome.Err("commerce unsupported")
}
