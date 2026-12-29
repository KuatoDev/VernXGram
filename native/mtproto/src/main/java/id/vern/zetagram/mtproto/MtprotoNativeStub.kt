package id.vern.zetagram.mtproto

import uniffi.monogram_mtproto.AuthCodeSent
import uniffi.monogram_mtproto.AuthSignedIn
import uniffi.monogram_mtproto.BlockedPeersPage
import uniffi.monogram_mtproto.ChatDto
import uniffi.monogram_mtproto.ChatInviteImportersPageDto
import uniffi.monogram_mtproto.ChatInviteLinkDto
import uniffi.monogram_mtproto.ChatInvitesPageDto
import uniffi.monogram_mtproto.InvitePreviewDto
import uniffi.monogram_mtproto.ContactsSearchDto
import uniffi.monogram_mtproto.CreatedChatDto
import uniffi.monogram_mtproto.FolderDto
import uniffi.monogram_mtproto.GlobalMessageSearchDto
import uniffi.monogram_mtproto.GroupAdminRightsDto
import uniffi.monogram_mtproto.GroupBannedRightsDto
import uniffi.monogram_mtproto.GroupManagementStateDto
import uniffi.monogram_mtproto.AdminLogPageDto
import uniffi.monogram_mtproto.BannedParticipantsDto
import uniffi.monogram_mtproto.BoostListDto
import uniffi.monogram_mtproto.BoostStatusDto
import uniffi.monogram_mtproto.ChatStatsDto
import uniffi.monogram_mtproto.GiveawayOptionDto
import uniffi.monogram_mtproto.ConferenceCallDto
import uniffi.monogram_mtproto.GroupCallConnectionDto
import uniffi.monogram_mtproto.GroupCallDto
import uniffi.monogram_mtproto.GroupCallParticipantsDto
import uniffi.monogram_mtproto.GroupManageSettingsDto
import uniffi.monogram_mtproto.MyBoostDto
import uniffi.monogram_mtproto.PeerRefDto
import uniffi.monogram_mtproto.RtmpUrlDto
import uniffi.monogram_mtproto.StarRefBotDto
import uniffi.monogram_mtproto.SuggestedPostDto
import uniffi.monogram_mtproto.StarsRevenueDto
import uniffi.monogram_mtproto.GroupStarsStatusDto
import uniffi.monogram_mtproto.SuggestedStarRefDto
import uniffi.monogram_mtproto.WelcomeMessageDto
import uniffi.monogram_mtproto.HistoryPageDto
import uniffi.monogram_mtproto.MessageDto
import uniffi.monogram_mtproto.MtprotoException
import uniffi.monogram_mtproto.NotifyExceptionDto
import uniffi.monogram_mtproto.NotifySettingsDto
import uniffi.monogram_mtproto.ParticipantRightsDto
import uniffi.monogram_mtproto.InlineBotResultsDto
import uniffi.monogram_mtproto.MessagesPageDto
import uniffi.monogram_mtproto.PrivacyKeyDto
import uniffi.monogram_mtproto.PrivacySettingsDto
import uniffi.monogram_mtproto.ProfileDto
import uniffi.monogram_mtproto.ReactionChoiceDto
import uniffi.monogram_mtproto.ReactionPeersDto
import uniffi.monogram_mtproto.RichMessagePolicyDto
import uniffi.monogram_mtproto.UpdateEventDto
import uniffi.monogram_mtproto.UpdatesStateDto
import uniffi.monogram_mtproto.UploadItemDto

object MtprotoNativeStub : MtprotoNative {
    private fun nativeUnavailable(): Nothing =
        throw MtprotoException.Message("native library failed to load")

    override fun libraryVersion(): String = "stub-0.0.1"

    override fun apiLayer(): Int = 0

    override fun setTransportMode(mode: String) = Unit
    override fun setProxy(
        kind: String,
        host: String,
        port: Int,
        username: String?,
        password: String?,
        secret: ByteArray
    ) = Unit

    override fun clearProxy() = Unit

    override fun createClient(apiId: Int, apiHash: String, sessionPath: String): Long = 1L

    override fun isAuthorized(handle: Long): Boolean = false

    override fun connect(handle: Long) {
        nativeUnavailable()
    }

    override fun destroyClient(handle: Long) = Unit

    override fun sendAuthCode(handle: Long, phone: String): AuthCodeSent {
        nativeUnavailable()
    }

    override fun signIn(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): AuthSignedIn {
        nativeUnavailable()
    }

    override fun checkPassword(handle: Long, password: String): AuthSignedIn {
        nativeUnavailable()
    }

    override fun logout(handle: Long) {
        nativeUnavailable()
    }

    override fun getChats(handle: Long): List<ChatDto> {
        nativeUnavailable()
    }

    override fun getFolders(handle: Long): List<FolderDto> {
        nativeUnavailable()
    }

    override fun getHistory(handle: Long, chatId: Long, limit: Int): List<MessageDto> {
        nativeUnavailable()
    }

    override fun getHistoryPage(
        handle: Long,
        chatId: Long,
        limit: Int,
        offsetId: Int,
        offsetDate: Int,
        addOffset: Int,
    ): HistoryPageDto {
        nativeUnavailable()
    }

    override fun loadMoreChats(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        folderId: Int,
    ): List<ChatDto> {
        nativeUnavailable()
    }

    override fun searchMessages(
        handle: Long,
        chatId: Long,
        query: String,
        limit: Int,
    ): List<MessageDto> {
        nativeUnavailable()
    }

    override fun searchMessagesFiltered(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): List<MessageDto> {
        nativeUnavailable()
    }

    override fun searchMessagesPage(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): uniffi.monogram_mtproto.MessagesPageDto {
        nativeUnavailable()
    }

    override fun contactsSearch(
        handle: Long,
        query: String,
        limit: Int,
    ): ContactsSearchDto {
        nativeUnavailable()
    }

    override fun getContacts(handle: Long): List<uniffi.monogram_mtproto.SearchPeerDto> {
        nativeUnavailable()
    }

    override fun searchGlobal(
        handle: Long,
        query: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): GlobalMessageSearchDto {
        nativeUnavailable()
    }

    override fun getPinnedMessages(
        handle: Long,
        chatId: Long,
        limit: Int,
    ): List<MessageDto> {
        nativeUnavailable()
    }

    override fun pinMessage(handle: Long, chatId: Long, messageId: Int, pinned: Boolean) {
        nativeUnavailable()
    }

    override fun canPinMessages(handle: Long, chatId: Long): Boolean {
        nativeUnavailable()
    }

    override fun canManageInvites(handle: Long, chatId: Long): Boolean {
        nativeUnavailable()
    }

    override fun exportChatInvite(
        handle: Long,
        chatId: Long,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ): ChatInviteLinkDto {
        nativeUnavailable()
    }

    override fun editChatInvite(
        handle: Long,
        chatId: Long,
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ): ChatInviteLinkDto {
        nativeUnavailable()
    }

    override fun getChatInvites(
        handle: Long,
        chatId: Long,
        revoked: Boolean,
        offsetDate: Int?,
        offsetLink: String?,
        limit: Int,
    ): ChatInvitesPageDto {
        nativeUnavailable()
    }

    override fun deleteChatInvite(handle: Long, chatId: Long, link: String) {
        nativeUnavailable()
    }

    override fun checkChatInvite(handle: Long, hash: String): InvitePreviewDto {
        nativeUnavailable()
    }

    override fun joinChatInvite(handle: Long, hash: String): Long {
        nativeUnavailable()
    }

    override fun getChatInviteImporters(
        handle: Long,
        chatId: Long,
        link: String?,
        requested: Boolean,
        offsetDate: Int?,
        offsetUserId: Long?,
        limit: Int,
    ): ChatInviteImportersPageDto {
        nativeUnavailable()
    }

    override fun resolveChatJoinRequest(
        handle: Long,
        chatId: Long,
        userId: Long,
        approved: Boolean,
    ) {
        nativeUnavailable()
    }

    override fun resolveAllChatJoinRequests(
        handle: Long,
        chatId: Long,
        link: String?,
        approved: Boolean,
    ) {
        nativeUnavailable()
    }

    override fun sendTextMessage(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        entitiesJson: String?,
        topMsgId: Int,
        webpageUrl: String?,
        randomId: Long,
    ): MessageDto {
        nativeUnavailable()
    }

    override fun sendPhotoMessage(
        handle: Long,
        chatId: Long,
        path: String,
        caption: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
    ): MessageDto {
        nativeUnavailable()
    }

    override fun sendUploadedMedia(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
    ): MessageDto {
        nativeUnavailable()
    }

    override fun sendUploadedAlbum(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
    ): List<MessageDto> {
        nativeUnavailable()
    }

    override fun editTextMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        text: String,
        entitiesJson: String?,
    ): MessageDto {
        nativeUnavailable()
    }

    override fun deleteMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revoke: Boolean,
    ) {
        nativeUnavailable()
    }

    override fun clearHistory(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    ) {
        nativeUnavailable()
    }

    override fun deleteDialog(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    ) {
        nativeUnavailable()
    }

    override fun leaveChat(handle: Long, chatId: Long) {
        nativeUnavailable()
    }

    override fun forwardMessages(
        handle: Long,
        fromChatId: Long,
        messageIds: List<Int>,
        toChatId: Long,
        dropAuthor: Boolean,
        dropMediaCaptions: Boolean,
    ): List<MessageDto> {
        nativeUnavailable()
    }

    override fun readHistory(handle: Long, chatId: Long, maxId: Int) {
        nativeUnavailable()
    }

    override fun markDialogUnread(handle: Long, chatId: Long, unread: Boolean) {
        nativeUnavailable()
    }

    override fun setTyping(handle: Long, chatId: Long, typing: Boolean) {
        nativeUnavailable()
    }

    override fun updateStatus(handle: Long, offline: Boolean) {
        nativeUnavailable()
    }

    override fun registerDevice(
        handle: Long,
        tokenType: Int,
        token: String,
        secret: ByteArray,
        noMuted: Boolean,
        appSandbox: Boolean,
        otherUids: List<Long>,
    ) {
        nativeUnavailable()
    }

    override fun unregisterDevice(
        handle: Long,
        tokenType: Int,
        token: String,
        otherUids: List<Long>,
    ) {
        nativeUnavailable()
    }

    override fun getNotifySettings(
        handle: Long, peerKind: String, chatId: Long
    ): NotifySettingsDto {
        nativeUnavailable()
    }

    override fun updateNotifySettings(
        handle: Long,
        peerKind: String,
        chatId: Long,
        showPreviews: Boolean?,
        silent: Boolean,
        muteUntil: Int,
        storiesMuted: Boolean,
        sound: String,
    ) {
        nativeUnavailable()
    }

    override fun resetNotifySettings(handle: Long) {
        nativeUnavailable()
    }

    override fun joinChat(handle: Long, chatId: Long): NativeJoinResult {
        nativeUnavailable()
    }

    override fun unblockUser(handle: Long, chatId: Long) {
        nativeUnavailable()
    }

    override fun setContactJoinedSilent(handle: Long, silent: Boolean) {
        nativeUnavailable()
    }

    override fun getNotifyExceptions(
        handle: Long, compareSound: Boolean
    ): List<NotifyExceptionDto> {
        nativeUnavailable()
    }

    override fun decryptPushPayload(secret: ByteArray, payload: String): String {
        nativeUnavailable()
    }

    override fun getProfile(handle: Long, peerId: Long): ProfileDto {
        nativeUnavailable()
    }

    override fun updateSelfName(handle: Long, firstName: String, lastName: String) {
        nativeUnavailable()
    }

    override fun updateSelfBio(handle: Long, about: String) {
        nativeUnavailable()
    }

    override fun updateSelfUsername(handle: Long, username: String) {
        nativeUnavailable()
    }

    override fun uploadSelfPhoto(handle: Long, item: UploadItemDto) {
        nativeUnavailable()
    }

    override fun createGroup(handle: Long, title: String, memberIds: List<Long>): CreatedChatDto {
        nativeUnavailable()
    }

    override fun createChannel(handle: Long, title: String, about: String, kind: String): CreatedChatDto {
        nativeUnavailable()
    }

    override fun inviteChannelMembers(handle: Long, chatId: Long, memberIds: List<Long>): List<Long> {
        nativeUnavailable()
    }

    override fun addGroupMember(handle: Long, chatId: Long, userId: Long, forwardLimit: Int): List<Long> {
        nativeUnavailable()
    }

    override fun removeGroupMember(handle: Long, chatId: Long, userId: Long, revokeHistory: Boolean) {
        nativeUnavailable()
    }

    override fun setChannelAdmin(handle: Long, chatId: Long, userId: Long, rights: GroupAdminRightsDto, rank: String?) {
        nativeUnavailable()
    }

    override fun setGroupAdmin(handle: Long, chatId: Long, userId: Long, isAdmin: Boolean) {
        nativeUnavailable()
    }

    override fun setChannelRestrictions(handle: Long, chatId: Long, participantId: Long, rights: GroupBannedRightsDto) {
        nativeUnavailable()
    }

    override fun setGroupTitle(handle: Long, chatId: Long, title: String) {
        nativeUnavailable()
    }

    override fun setGroupPhoto(handle: Long, chatId: Long, item: UploadItemDto) {
        nativeUnavailable()
    }

    override fun setGroupAbout(handle: Long, chatId: Long, about: String) {
        nativeUnavailable()
    }

    override fun setGroupUsername(handle: Long, chatId: Long, username: String) {
        nativeUnavailable()
    }

    override fun setDefaultRestrictions(handle: Long, chatId: Long, rights: GroupBannedRightsDto) {
        nativeUnavailable()
    }

    override fun transferGroupOwnership(handle: Long, chatId: Long, userId: Long, password: String) {
        nativeUnavailable()
    }

    override fun setForumEnabled(handle: Long, chatId: Long, enabled: Boolean, tabs: Boolean) {
        nativeUnavailable()
    }

    override fun getGroupManagementState(handle: Long, chatId: Long): GroupManagementStateDto {
        nativeUnavailable()
    }


    override fun getParticipantRights(
        handle: Long,
        chatId: Long,
        userId: Long,
    ): ParticipantRightsDto {
        nativeUnavailable()
    }

    override fun getGroupAdminTags(handle: Long, chatId: Long): String {
        nativeUnavailable()
    }

    override fun getSearchCounters(handle: Long, chatId: Long, filters: List<String>): String {
        nativeUnavailable()
    }

    override fun getParticipants(
        handle: Long,
        chatId: Long,
        filter: String,
        query: String,
        offset: Int,
        limit: Int,
    ): String {
        nativeUnavailable()
    }

    override fun getCommonChats(handle: Long, userId: Long, maxId: Long, limit: Int): String {
        nativeUnavailable()
    }

    override fun startUpdates(handle: Long) {
        nativeUnavailable()
    }

    override fun drainUpdates(handle: Long): List<UpdateEventDto> = emptyList()

    override fun downloadMessageMedia(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String {
        nativeUnavailable()
    }

    override fun getUpdatesState(handle: Long): UpdatesStateDto {
        nativeUnavailable()
    }

    override fun pinChat(handle: Long, chatId: Long, pinned: Boolean) {
        nativeUnavailable()
    }

    override fun blockUser(handle: Long, chatId: Long) {
        nativeUnavailable()
    }

    override fun getBlockedPeers(handle: Long, offset: Int): BlockedPeersPage {
        nativeUnavailable()
    }

    override fun getPrivacySettings(handle: Long, key: PrivacyKeyDto): PrivacySettingsDto {
        nativeUnavailable()
    }

    override fun setPrivacySettings(handle: Long, value: PrivacySettingsDto): PrivacySettingsDto {
        nativeUnavailable()
    }

    override fun addContact(handle: Long, peerId: Long, firstName: String, lastName: String) {
        nativeUnavailable()
    }

    override fun searchGifs(
        handle: Long,
        chatId: Long,
        query: String,
        offset: String,
    ): InlineBotResultsDto {
        nativeUnavailable()
    }

    override fun getFilteredMessageReactionsPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
        filter: ReactionChoiceDto?,
    ): ReactionPeersDto {
        nativeUnavailable()
    }

    override fun searchMessagesPageInTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): MessagesPageDto {
        nativeUnavailable()
    }

    override fun searchGlobalFiltered(
        handle: Long,
        query: String,
        filter: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): GlobalMessageSearchDto {
        nativeUnavailable()
    }

    override fun setChatActivity(
        handle: Long,
        chatId: Long,
        topicId: Int,
        action: String,
        progress: Int,
    ) {
        nativeUnavailable()
    }

    override fun getDefaultReaction(handle: Long): ReactionChoiceDto? {
        nativeUnavailable()
    }

    override fun getStandardReactions(handle: Long): List<String> {
        nativeUnavailable()
    }

    override fun setDefaultEmojiReaction(handle: Long, emoticon: String): Boolean {
        nativeUnavailable()
    }

    override fun saveRichCloudDraft(
        handle: Long,
        draft: uniffi.monogram_mtproto.CloudDraft,
        markdown: String,
    ) {
        nativeUnavailable()
    }

    override fun decodeRichDraftMarkdown(layer: UInt, tl: ByteArray): String? {
        nativeUnavailable()
    }

    override fun sendRichMessage(
        handle: Long,
        chatId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
        clientRandomId: Long,
        markdown: String,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult {
        nativeUnavailable()
    }

    override fun editRichMessage(handle: Long, chatId: Long, messageId: Int, markdown: String) {
        nativeUnavailable()
    }

    override fun fetchEditableRichDocument(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revision: Long,
    ): String? {
        nativeUnavailable()
    }

    override fun getRichMessagePolicy(handle: Long): RichMessagePolicyDto {
        nativeUnavailable()
    }
    override fun getGroupManageSettings(handle: Long, chatId: Long): GroupManageSettingsDto {
        nativeUnavailable()
    }

    override fun setSlowMode(handle: Long, chatId: Long, seconds: Int): Unit {
        nativeUnavailable()
    }

    override fun setSignatures(handle: Long, chatId: Long, enabled: Boolean, profiles: Boolean): Unit {
        nativeUnavailable()
    }

    override fun getDiscussionGroups(handle: Long, chatId: Long): List<PeerRefDto> {
        nativeUnavailable()
    }

    override fun setDiscussionGroup(handle: Long, chatId: Long, groupChatId: Long): Unit {
        nativeUnavailable()
    }

    override fun setDirectMessagesPrice(handle: Long, chatId: Long, stars: Long, broadcastAllowed: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setNoForwards(handle: Long, chatId: Long, enabled: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setPreHistoryHidden(handle: Long, chatId: Long, enabled: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setGroupHistoryTtl(handle: Long, chatId: Long, period: Int): Unit {
        nativeUnavailable()
    }

    override fun setJoinRequest(handle: Long, chatId: Long, enabled: Boolean, applyToInvites: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setAntiSpam(handle: Long, chatId: Long, enabled: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setAvailableReactions(handle: Long, chatId: Long, mode: String, reactions: List<String>, limit: Int, allowCustom: Boolean, paidEnabled: Boolean?): Unit {
        nativeUnavailable()
    }

    override fun setChannelEmojiStatus(handle: Long, chatId: Long, documentId: Long): Unit {
        nativeUnavailable()
    }

    override fun setChannelColor(handle: Long, chatId: Long, forProfile: Boolean, color: Int, backgroundEmojiId: Long): Unit {
        nativeUnavailable()
    }

    override fun getBannedParticipants(handle: Long, chatId: Long, kicked: Boolean, offset: Int, limit: Int): BannedParticipantsDto {
        nativeUnavailable()
    }

    override fun deleteGroupOrChannel(handle: Long, chatId: Long): Unit {
        nativeUnavailable()
    }

    override fun getWelcomeMessages(handle: Long, chatId: Long): List<WelcomeMessageDto> {
        nativeUnavailable()
    }

    override fun sendWelcomeMessage(handle: Long, chatId: Long, message: String): Unit {
        nativeUnavailable()
    }

    override fun deleteWelcomeMessage(handle: Long, chatId: Long, messageId: Int): Unit {
        nativeUnavailable()
    }

    override fun deleteAllWelcomeMessages(handle: Long, chatId: Long): Unit {
        nativeUnavailable()
    }

    override fun createGroupCall(handle: Long, chatId: Long, title: String?, scheduleDate: Int, rtmp: Boolean): GroupCallDto {
        nativeUnavailable()
    }

    override fun getGroupCall(handle: Long, callId: Long, callAccessHash: Long, limit: Int): GroupCallDto {
        nativeUnavailable()
    }

    override fun getGroupCallParticipants(handle: Long, callId: Long, callAccessHash: Long, offset: String, limit: Int): GroupCallParticipantsDto {
        nativeUnavailable()
    }

    override fun startScheduledGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit {
        nativeUnavailable()
    }

    override fun discardGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit {
        nativeUnavailable()
    }

    override fun editGroupCallTitle(handle: Long, callId: Long, callAccessHash: Long, title: String): Unit {
        nativeUnavailable()
    }

    override fun setGroupCallSettings(handle: Long, callId: Long, callAccessHash: Long, joinMuted: Boolean?, messagesEnabled: Boolean?, resetInviteHash: Boolean): Unit {
        nativeUnavailable()
    }

    override fun setGroupCallRecord(handle: Long, callId: Long, callAccessHash: Long, start: Boolean, video: Boolean, title: String?): Unit {
        nativeUnavailable()
    }

    override fun editGroupCallParticipant(handle: Long, callId: Long, callAccessHash: Long, peerId: Long, muted: Boolean?, raiseHand: Boolean?, volume: Int?, videoStopped: Boolean?): Unit {
        nativeUnavailable()
    }

    override fun inviteToGroupCall(handle: Long, callId: Long, callAccessHash: Long, userIds: List<Long>): Unit {
        nativeUnavailable()
    }

    override fun joinGroupCall(handle: Long, callId: Long, callAccessHash: Long, joinAsId: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): GroupCallConnectionDto {
        nativeUnavailable()
    }

    override fun leaveGroupCall(handle: Long, callId: Long, callAccessHash: Long, source: Int): Unit {
        nativeUnavailable()
    }

    override fun createConferenceCall(handle: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): ConferenceCallDto {
        nativeUnavailable()
    }

    override fun inviteConferenceCallParticipant(handle: Long, callId: Long, callAccessHash: Long, userId: Long, video: Boolean): Unit {
        nativeUnavailable()
    }

    override fun getRtmpUrl(handle: Long, chatId: Long, revoke: Boolean): RtmpUrlDto {
        nativeUnavailable()
    }

    override fun getGroupCallJoinAs(handle: Long, chatId: Long): List<PeerRefDto> {
        nativeUnavailable()
    }

    override fun saveGroupCallJoinAs(handle: Long, chatId: Long, joinAsId: Long): Unit {
        nativeUnavailable()
    }

    override fun setGroupCallStartSubscription(handle: Long, callId: Long, callAccessHash: Long, subscribed: Boolean): Unit {
        nativeUnavailable()
    }

    override fun getChatStats(handle: Long, chatId: Long, broadcast: Boolean): ChatStatsDto {
        nativeUnavailable()
    }

    override fun getAdminLog(handle: Long, chatId: Long, query: String, filter: String, maxId: Long, limit: Int): AdminLogPageDto {
        nativeUnavailable()
    }

    override fun getSendAsPeers(handle: Long, chatId: Long): List<PeerRefDto> {
        nativeUnavailable()
    }

    override fun saveDefaultSendAs(handle: Long, chatId: Long, sendAsId: Long): Unit {
        nativeUnavailable()
    }

    override fun getSimilarChannels(handle: Long, chatId: Long): List<PeerRefDto> {
        nativeUnavailable()
    }

    override fun getBoostStatus(handle: Long, chatId: Long): BoostStatusDto {
        nativeUnavailable()
    }

    override fun getBoostsList(handle: Long, chatId: Long, offset: String, limit: Int): BoostListDto {
        nativeUnavailable()
    }

    override fun applyBoost(handle: Long, chatId: Long, slots: List<Int>): List<MyBoostDto> {
        nativeUnavailable()
    }

    override fun getMyBoosts(handle: Long): List<MyBoostDto> {
        nativeUnavailable()
    }

    override fun launchPrepaidGiveaway(handle: Long, chatId: Long, giveawayId: Long, stars: Long, quantity: Int, months: Int, untilDate: Int, onlyNewSubscribers: Boolean, winnersAreVisible: Boolean, prizeDescription: String?): Unit {
        nativeUnavailable()
    }

    override fun getStarsGiveawayOptions(handle: Long): List<GiveawayOptionDto> {
        nativeUnavailable()
    }

    override fun getStarsStatus(handle: Long, chatId: Long): GroupStarsStatusDto {
        nativeUnavailable()
    }

    override fun getStarsTransactions(handle: Long, chatId: Long, offset: String, limit: Int, inbound: Boolean): GroupStarsStatusDto {
        nativeUnavailable()
    }

    override fun getStarsRevenue(handle: Long, chatId: Long): StarsRevenueDto {
        nativeUnavailable()
    }

    override fun getStarsWithdrawalUrl(handle: Long, chatId: Long, password: String): String {
        nativeUnavailable()
    }

    override fun getConnectedStarRefBots(handle: Long, chatId: Long): List<StarRefBotDto> {
        nativeUnavailable()
    }

    override fun getSuggestedStarRefBots(handle: Long, chatId: Long): List<SuggestedStarRefDto> {
        nativeUnavailable()
    }

    override fun connectStarRefBot(handle: Long, chatId: Long, botId: Long): List<StarRefBotDto> {
        nativeUnavailable()
    }

    override fun editConnectedStarRefBot(handle: Long, chatId: Long, link: String, revoked: Boolean): List<StarRefBotDto> {
        nativeUnavailable()
    }

    override fun sendSuggestedPost(handle: Long, monoforumChatId: Long, message: String, priceStars: Long, scheduleDate: Int): Unit {
        nativeUnavailable()
    }

    override fun getSuggestedPosts(handle: Long, monoforumChatId: Long, limit: Int): List<SuggestedPostDto> {
        nativeUnavailable()
    }

    override fun setSuggestedPostApproval(handle: Long, monoforumChatId: Long, messageId: Int, approved: Boolean, scheduleDate: Int, rejectComment: String?): Unit {
        nativeUnavailable()
    }
}
