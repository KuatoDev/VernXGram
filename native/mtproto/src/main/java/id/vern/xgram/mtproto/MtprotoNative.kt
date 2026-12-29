package id.vern.xgram.mtproto

import uniffi.monogram_mtproto.AiTextResultDto
import uniffi.monogram_mtproto.AiTextToneDto
import uniffi.monogram_mtproto.ArchiveSettingsDto
import uniffi.monogram_mtproto.AuthCodeSent
import uniffi.monogram_mtproto.AuthSignedIn
import uniffi.monogram_mtproto.BlockedPeersPage
import uniffi.monogram_mtproto.BotCallbackAnswerDto
import uniffi.monogram_mtproto.ChatDto
import uniffi.monogram_mtproto.ChatInviteImportersPageDto
import uniffi.monogram_mtproto.ChatInviteLinkDto
import uniffi.monogram_mtproto.ChatInvitesPageDto
import uniffi.monogram_mtproto.ContactsSearchDto
import uniffi.monogram_mtproto.CreatedChatDto
import uniffi.monogram_mtproto.DeviceSessionDto
import uniffi.monogram_mtproto.DialogsPageDto
import uniffi.monogram_mtproto.DiscussionDto
import uniffi.monogram_mtproto.EmojiStatusOptionDto
import uniffi.monogram_mtproto.FavoriteStickerDto
import uniffi.monogram_mtproto.FolderFieldsDto
import uniffi.monogram_mtproto.FolderDto
import uniffi.monogram_mtproto.FolderTagsDto
import uniffi.monogram_mtproto.ForumTopicsPageDto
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
import uniffi.monogram_mtproto.StarsStatusDto
import uniffi.monogram_mtproto.SuggestedStarRefDto
import uniffi.monogram_mtproto.WelcomeMessageDto
import uniffi.monogram_mtproto.InlineBotResultsDto
import uniffi.monogram_mtproto.InstantViewDto
import uniffi.monogram_mtproto.InvitePreviewDto
import uniffi.monogram_mtproto.ManagedStickerPackDto
import uniffi.monogram_mtproto.MessageDto
import uniffi.monogram_mtproto.MessagesPageDto
import uniffi.monogram_mtproto.MtprotoException
import uniffi.monogram_mtproto.NotifyExceptionDto
import uniffi.monogram_mtproto.NotifySettingsDto
import uniffi.monogram_mtproto.OutboxReadDto
import uniffi.monogram_mtproto.ParticipantRightsDto
import uniffi.monogram_mtproto.PollVotersDto
import uniffi.monogram_mtproto.PrivacyKeyDto
import uniffi.monogram_mtproto.PrivacySettingsDto
import uniffi.monogram_mtproto.ProfileMusicTrackDto
import uniffi.monogram_mtproto.ProfileDto
import uniffi.monogram_mtproto.QrLoginDto
import uniffi.monogram_mtproto.ReactionChoiceDto
import uniffi.monogram_mtproto.ReactionPeersDto
import uniffi.monogram_mtproto.ReadParticipantsDto
import uniffi.monogram_mtproto.ReadReceiptConfigDto
import uniffi.monogram_mtproto.ResolvedPeerDto
import uniffi.monogram_mtproto.RichMessagePolicyDto
import uniffi.monogram_mtproto.SelfProfileExtrasDto
import uniffi.monogram_mtproto.SavedGifDto
import uniffi.monogram_mtproto.ReportResultDto
import uniffi.monogram_mtproto.SavedTagDto
import uniffi.monogram_mtproto.SavedTagMessageDto
import uniffi.monogram_mtproto.SharedFolderChatDto
import uniffi.monogram_mtproto.SharedFolderInviteDto
import uniffi.monogram_mtproto.SharedFolderInvitesDto
import uniffi.monogram_mtproto.SharedFolderPreviewDto
import uniffi.monogram_mtproto.SharedFolderRightsDto
import uniffi.monogram_mtproto.SharedFolderUpdatesDto
import uniffi.monogram_mtproto.StickerCatalogDto
import uniffi.monogram_mtproto.SuggestedFolderDto
import uniffi.monogram_mtproto.StickerListDto
import uniffi.monogram_mtproto.StickerPackDto
import uniffi.monogram_mtproto.TextToolTextDto
import uniffi.monogram_mtproto.TextToolsAvailabilityDto
import uniffi.monogram_mtproto.TextToolsConfigDto
import uniffi.monogram_mtproto.UpdateBatchDto
import uniffi.monogram_mtproto.UpdateDrainDto
import uniffi.monogram_mtproto.UpdateEventDto
import uniffi.monogram_mtproto.UpdatesStateDto
import uniffi.monogram_mtproto.UploadItemDto

/**
 * Low-level UniFFI surface backed by the Mono MTProto runtime.
 */
data class NativeJoinResult(
    val joined: Boolean,
    val canSendPlain: Boolean,
    val canSendPhotos: Boolean,
    val canSendPolls: Boolean = false,
)

interface MtprotoNative {
    fun passkeysEnabled(handle: Long): Boolean = false

    fun initPasskeyLogin(handle: Long): uniffi.monogram_mtproto.PasskeyLoginOptionsDto = throw UnsupportedOperationException("passkeys")

    fun finishPasskeyLogin(
        handle: Long,
        credential: uniffi.monogram_mtproto.PasskeyCredentialDto,
        dcId: Int,
        authKeyId: Long,
    ): AuthSignedIn = throw UnsupportedOperationException("passkeys")

    fun initPasskeyRegistration(handle: Long): String = throw UnsupportedOperationException("passkeys")

    fun registerPasskey(
        handle: Long,
        credential: uniffi.monogram_mtproto.PasskeyCredentialDto,
    ): uniffi.monogram_mtproto.PasskeyDto = throw UnsupportedOperationException("passkeys")

    fun getPasskeys(handle: Long): List<uniffi.monogram_mtproto.PasskeyDto> = throw UnsupportedOperationException("passkeys")

    fun deletePasskey(
        handle: Long,
        id: String,
    ): Boolean = throw UnsupportedOperationException("passkeys")

    fun exportLoginToken(handle: Long): QrLoginDto = throw UnsupportedOperationException("QR login")

    fun pollLoginToken(handle: Long): Boolean = throw UnsupportedOperationException("QR login")

    fun getDeviceSessions(handle: Long): List<DeviceSessionDto> = throw UnsupportedOperationException("device sessions")

    fun acceptLoginToken(
        handle: Long,
        token: ByteArray,
    ): DeviceSessionDto = throw UnsupportedOperationException("QR login")

    fun revokeDeviceSession(
        handle: Long,
        hash: Long,
    ): Unit = throw UnsupportedOperationException("device session revocation")
    fun getTwoStepState(handle: Long): uniffi.monogram_mtproto.TwoStepStateDto =
        throw UnsupportedOperationException("two-step verification")

    fun getTwoStepEmail(handle: Long, currentPassword: String): String? =
        throw UnsupportedOperationException("two-step verification")

    fun updateTwoStep(
        handle: Long,
        currentPassword: String?,
        newPassword: String?,
        hint: String,
        email: String?,
    ): Unit = throw UnsupportedOperationException("two-step verification")

    fun deleteAccount(handle: Long, reason: String, password: String?): Unit =
        throw UnsupportedOperationException("account deletion")

    fun getAccountTtlDays(handle: Long): Int =
        throw UnsupportedOperationException("account TTL")

    fun setAccountTtlDays(handle: Long, days: Int): Unit =
        throw UnsupportedOperationException("account TTL")

    fun sendChangePhoneCode(handle: Long, phone: String): AuthCodeSent =
        throw UnsupportedOperationException("change phone")

    fun changePhone(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): Unit = throw UnsupportedOperationException("change phone")

    fun terminateOtherSessions(handle: Long): Unit =
        throw UnsupportedOperationException("session termination")

    fun signUp(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        firstName: String,
        lastName: String,
    ): AuthSignedIn = throw UnsupportedOperationException("sign up")

    fun getThemes(handle: Long): List<uniffi.monogram_mtproto.ThemeDto> =
        throw UnsupportedOperationException("themes")

    fun installTheme(handle: Long, id: Long, accessHash: Long, dark: Boolean): Unit =
        throw UnsupportedOperationException("themes")

    fun saveTheme(handle: Long, id: Long, accessHash: Long, unsave: Boolean): Unit =
        throw UnsupportedOperationException("themes")

    fun createTheme(
        handle: Long,
        title: String,
        slug: String,
        accentColor: Int,
        dark: Boolean,
    ): uniffi.monogram_mtproto.ThemeDto = throw UnsupportedOperationException("themes")

    fun getChatThemes(handle: Long): List<uniffi.monogram_mtproto.ChatThemeDto> =
        throw UnsupportedOperationException("chat themes")

    fun setChatTheme(handle: Long, chatId: Long, emoticon: String?, giftSlug: String?): Unit =
        throw UnsupportedOperationException("chat themes")

    fun setChatWallpaper(
        handle: Long,
        chatId: Long,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        revert: Boolean,
    ): Unit = throw UnsupportedOperationException("chat wallpaper")

    fun importHistory(handle: Long, chatId: Long, filePath: String): String =
        throw UnsupportedOperationException("history import")


    fun setTransportMode(mode: String) = Unit

    fun setProxy(
        kind: String,
        host: String,
        port: Int,
        username: String?,
        password: String?,
        secret: ByteArray,
    ) = Unit

    fun pingProxy(
        kind: String,
        host: String,
        port: Int,
        username: String?,
        password: String?,
        secret: ByteArray,
    ): Long = throw UnsupportedOperationException("proxy ping")

    fun clearProxy() = Unit

    fun createRequestControl(): Long = 0L

    fun bindRequestControl(id: Long): Long = 0L

    fun cancelRequestControl(id: Long) = Unit

    fun promoteRequestControl(
        id: Long,
        dispatchClass: Int,
    ) = Unit

    fun releaseRequestControl(id: Long) = Unit

    /** Dispatch class for the request on this thread. */
    fun setDispatchClass(classId: Int) = Unit

    /** Applies the "Faster downloads" setting: media lanes and parts in flight. */
    fun setDownloadConcurrency(
        lanes: Int,
        parts: Int,
    ) = Unit

    /** Effective `[lanes, parts]` after native clamping. */
    fun downloadConcurrency(): List<Int> = listOf(0, 0)

    /** Upload part size in KiB. 32 is default; 512 speeds up large sends. */
    fun setFilePartKib(kib: Int) = Unit

    /** Download chunk size in KiB. 128 is default; 512 speeds up downloads. */
    fun setDownloadChunkKib(kib: Int) = Unit

    /** Current download chunk size in KiB. */
    fun downloadChunkKib(): Int = 0

    /** Native download progress. Path is the destination/staging file. */
    fun setDownloadProgressListener(listener: ((String, Long, Long) -> Unit)?) = Unit

    fun libraryVersion(): String

    /** Telegram TL layer compiled into the native library. */
    fun apiLayer(): Int = 0

    fun setInitConnectionInfo(
        deviceModel: String,
        systemVersion: String,
        appVersion: String,
        systemLangCode: String,
        langPack: String,
        langCode: String,
    ) = Unit

    /** Switches Rust netcode timing spans on or off (off by default). */
    fun perfSetEnabled(enabled: Boolean) = Unit

    /** JSON timing snapshot of the Rust side; `reset` clears the window. */
    fun perfSnapshot(reset: Boolean): String = "{}"

    fun createClient(
        apiId: Int,
        apiHash: String,
        sessionPath: String,
    ): Long

    @Throws(MtprotoException::class)
    fun setTestDc(
        handle: Long,
        enabled: Boolean,
    ) = Unit

    fun usesTestDc(handle: Long): Boolean = false

    @Throws(MtprotoException::class)
    fun isAuthorized(handle: Long): Boolean

    @Throws(MtprotoException::class)
    fun connect(handle: Long)

    fun destroyClient(handle: Long)

    fun clientExists(handle: Long): Boolean = false

    fun clientApiId(handle: Long): Int = 0

    @Throws(MtprotoException::class)
    fun sendAuthCode(
        handle: Long,
        phone: String,
    ): AuthCodeSent

    @Throws(MtprotoException::class)
    fun resendAuthCode(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
    ): AuthCodeSent = sendAuthCode(handle, phone)

    @Throws(MtprotoException::class)
    fun signIn(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): AuthSignedIn

    @Throws(MtprotoException::class)
    fun checkPassword(
        handle: Long,
        password: String,
    ): AuthSignedIn

    @Throws(MtprotoException::class)
    @Throws(MtprotoException::class)
    fun getPasswordHint(handle: Long): String? =
        throw MtprotoException.Message("password hint unavailable")

    fun logout(handle: Long)

    @Throws(MtprotoException::class)
    fun getChats(handle: Long): List<ChatDto>

    @Throws(MtprotoException::class)
    fun getChatsPage(handle: Long): DialogsPageDto = throw UnsupportedOperationException("dialog paging")

    fun getWallpapers(
        handle: Long,
        hash: Long,
    ): uniffi.monogram_mtproto.WallpaperCatalogDto = error("Wallpaper catalog unavailable")

    fun getCallConfig(handle: Long): String = error("Call signaling unavailable")

    fun requestCall(
        handle: Long,
        userId: Long,
        video: Boolean,
        randomId: Int,
        gAHash: ByteArray,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ): uniffi.monogram_mtproto.PhoneCallDto = error("Call signaling unavailable")

    fun acceptCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        gB: ByteArray,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ): uniffi.monogram_mtproto.PhoneCallDto = error("Call signaling unavailable")

    fun confirmCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        gA: ByteArray,
        keyFingerprint: Long,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ): uniffi.monogram_mtproto.PhoneCallDto = error("Call signaling unavailable")

    fun receivedCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
    ): Boolean = error("Call signaling unavailable")

    fun discardCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        video: Boolean,
        duration: Int,
        reason: String,
        connectionId: Long,
        conferenceSlug: String?,
    ): uniffi.monogram_mtproto.PhoneCallDto? = error("Call signaling unavailable")

    fun sendCallSignalingData(
        handle: Long,
        callId: Long,
        accessHash: Long,
        data: ByteArray,
    ): Boolean = error("Call signaling unavailable")

    fun setCallRating(
        handle: Long,
        callId: Long,
        accessHash: Long,
        userInitiative: Boolean,
        rating: Int,
        comment: String,
    ): uniffi.monogram_mtproto.PhoneCallDto? = error("Call signaling unavailable")

    fun saveCallDebug(
        handle: Long,
        callId: Long,
        accessHash: Long,
        debugJson: String,
    ): Boolean = error("Call signaling unavailable")

    fun searchCallHistory(
        handle: Long,
        missedOnly: Boolean,
        offsetId: Int,
        limit: Int,
    ): uniffi.monogram_mtproto.CallHistoryPageDto = error("Call signaling unavailable")

    fun getDhConfig(
        handle: Long,
        version: Int,
    ): uniffi.monogram_mtproto.DhConfigDto = error("Call DH unavailable")

    fun createCallDh(
        g: Int,
        p: ByteArray,
        serverRandom: ByteArray,
    ): uniffi.monogram_mtproto.CallDhSessionDto = error("Call DH unavailable")

    fun deriveCallKey(
        sessionId: Long,
        peerPublic: ByteArray,
        expectedPublicHash: ByteArray?,
    ): uniffi.monogram_mtproto.CallKeyDto = error("Call DH unavailable")

    fun destroyCallDh(sessionId: Long) = Unit

    fun downloadWallpaper(
        handle: Long,
        id: Long,
        accessHash: Long,
        destPath: String,
    ): String = error("Wallpaper download unavailable")

    @Throws(MtprotoException::class)
    fun getWebPage(
        handle: Long,
        url: String,
        hash: Int,
    ): InstantViewDto = throw MtprotoException.Message("instant view requires native rebuild")

    @Throws(MtprotoException::class)
    fun getWebPagePreview(
        handle: Long,
        message: String,
    ): InstantViewDto = getWebPage(handle, message, 0)

    @Throws(MtprotoException::class)
    fun getFolders(handle: Long): List<FolderDto>

    @Throws(MtprotoException::class)
    fun getFolderDialogs(
        handle: Long,
        ids: List<Long>,
    ): List<ChatDto> = emptyList()

    @Throws(MtprotoException::class)
    fun updateFolder(
        handle: Long,
        folder: FolderDto,
    ): Unit = throw MtprotoException.Message("update folder requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteFolder(
        handle: Long,
        id: Int,
    ): Unit = throw MtprotoException.Message("delete folder requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateFolderOrder(
        handle: Long,
        order: List<Int>,
    ): Unit = throw MtprotoException.Message("folder order requires native rebuild")

    @Throws(MtprotoException::class)
    fun exportSharedFolderInvite(
        handle: Long,
        filterId: Int,
        title: String,
        chatIds: List<Long>,
    ): SharedFolderInviteDto = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun editSharedFolderInvite(
        handle: Long,
        filterId: Int,
        slug: String,
        title: String?,
        chatIds: List<Long>?,
    ): SharedFolderInviteDto = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun deleteSharedFolderInvite(
        handle: Long,
        filterId: Int,
        slug: String,
    ): Unit = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun getSharedFolderInvites(
        handle: Long,
        filterId: Int,
    ): SharedFolderInvitesDto = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun checkSharedFolderInvite(
        handle: Long,
        slug: String,
    ): SharedFolderPreviewDto = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun joinSharedFolderInvite(
        handle: Long,
        slug: String,
        chatIds: List<Long>,
    ): Unit = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun getSharedFolderUpdates(
        handle: Long,
        filterId: Int,
    ): SharedFolderUpdatesDto = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun joinSharedFolderUpdates(
        handle: Long,
        filterId: Int,
        chatIds: List<Long>,
    ): Unit = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun hideSharedFolderUpdates(
        handle: Long,
        filterId: Int,
    ): Unit = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun getSharedFolderLeaveSuggestions(
        handle: Long,
        filterId: Int,
    ): List<SharedFolderChatDto> =
        throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun leaveSharedFolder(
        handle: Long,
        filterId: Int,
        chatIds: List<Long>,
    ): Unit = throw MtprotoException.Message("shared folders require native rebuild")

    @Throws(MtprotoException::class)
    fun getSharedFolderRights(
        handle: Long,
        filterId: Int,
    ): SharedFolderRightsDto = throw MtprotoException.Message("shared folders require native rebuild")

    /** Moves a dialog into (`archived = true`, folder 1) or out of the archive. */
    @Throws(MtprotoException::class)
    fun archiveChat(
        handle: Long,
        chatId: Long,
        archived: Boolean,
    ): Unit = throw MtprotoException.Message("archive chat requires native rebuild")

    @Throws(MtprotoException::class)
    fun getArchiveSettings(handle: Long): ArchiveSettingsDto =
        throw MtprotoException.Message("archive settings require native rebuild")

    @Throws(MtprotoException::class)
    fun setArchiveSettings(
        handle: Long,
        settings: ArchiveSettingsDto,
    ): ArchiveSettingsDto = throw MtprotoException.Message("archive settings require native rebuild")

    @Throws(MtprotoException::class)
    fun getHistory(
        handle: Long,
        chatId: Long,
        limit: Int,
    ): List<MessageDto>

    @Throws(MtprotoException::class)
    fun getMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): MessageDto? = throw MtprotoException.Message("message lookup requires native rebuild")

    @Throws(MtprotoException::class)
    fun getHistoryPage(
        handle: Long,
        chatId: Long,
        limit: Int,
        offsetId: Int,
        offsetDate: Int,
        addOffset: Int,
    ): uniffi.monogram_mtproto.HistoryPageDto

    @Throws(MtprotoException::class)
    fun getReplies(
        handle: Long,
        chatId: Long,
        msgId: Int,
        limit: Int,
        offsetId: Int,
        addOffset: Int,
    ): List<MessageDto> = throw MtprotoException.Message("replies require native rebuild")

    @Throws(MtprotoException::class)
    fun getNewerHistoryPage(
        handle: Long,
        chatId: Long,
        limit: Int,
        offsetId: Int,
    ): uniffi.monogram_mtproto.HistoryPageDto = throw MtprotoException.Message("newer history paging requires native rebuild")

    @Throws(MtprotoException::class)
    fun getNewerRepliesPage(
        handle: Long,
        chatId: Long,
        msgId: Int,
        limit: Int,
        offsetId: Int,
    ): uniffi.monogram_mtproto.HistoryPageDto = throw MtprotoException.Message("newer replies paging requires native rebuild")

    @Throws(MtprotoException::class)
    fun getForumTopics(
        handle: Long,
        chatId: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetTopic: Int,
        limit: Int,
    ): ForumTopicsPageDto = throw MtprotoException.Message("forum topics require native rebuild")

    @Throws(MtprotoException::class)
    fun getForumTopicsById(
        handle: Long,
        chatId: Long,
        topicIds: List<Int>,
    ): ForumTopicsPageDto = throw MtprotoException.Message("forum topics require native rebuild")

    @Throws(MtprotoException::class)
    fun editForumTopicHidden(
        handle: Long,
        chatId: Long,
        topicId: Int,
        hidden: Boolean,
    ): Unit = throw MtprotoException.Message("edit forum topic requires native rebuild")

    @Throws(MtprotoException::class)
    fun createForumTopic(
        handle: Long,
        chatId: Long,
        title: String,
        randomId: Long,
        iconColor: Int?,
        iconEmojiId: Long?,
    ): Unit = throw MtprotoException.Message("create forum topic requires native rebuild")

    @Throws(MtprotoException::class)
    fun editForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        title: String?,
        iconEmojiId: Long?,
    ): Unit = throw MtprotoException.Message("edit forum topic requires native rebuild")

    @Throws(MtprotoException::class)
    fun pinForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        pinned: Boolean,
    ): Unit = throw MtprotoException.Message("pin forum topic requires native rebuild")

    @Throws(MtprotoException::class)
    fun reorderPinnedForumTopics(
        handle: Long,
        chatId: Long,
        order: List<Int>,
        force: Boolean,
    ): Unit = throw MtprotoException.Message("reorder pinned forum topics requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
    ): Unit = throw MtprotoException.Message("delete forum topic requires native rebuild")

    @Throws(MtprotoException::class)
    fun getForumTopicNotifications(
        handle: Long,
        chatId: Long,
        topicId: Int,
    ): NotifySettingsDto =
        throw MtprotoException.Message("forum topic notifications require native rebuild")

    @Throws(MtprotoException::class)
    fun setForumTopicNotifications(
        handle: Long,
        chatId: Long,
        topicId: Int,
        showPreviews: Boolean?,
        silent: Boolean?,
        muteUntil: Int?,
        storiesMuted: Boolean?,
        storiesHideSender: Boolean?,
        sound: String,
    ): Unit = throw MtprotoException.Message("forum topic notifications require native rebuild")

    @Throws(MtprotoException::class)
    fun setForumTopicMute(
        handle: Long,
        chatId: Long,
        topicId: Int,
        muteUntil: Int,
    ): Unit = throw MtprotoException.Message("forum topic mute requires native rebuild")

    @Throws(MtprotoException::class)
    fun loadMoreChats(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        folderId: Int,
    ): List<ChatDto>

    @Throws(MtprotoException::class)
    fun loadMoreChatsPage(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        folderId: Int,
    ): DialogsPageDto = throw UnsupportedOperationException("dialog paging")

    @Throws(MtprotoException::class)
    fun searchMessages(
        handle: Long,
        chatId: Long,
        query: String,
        limit: Int,
    ): List<MessageDto>

    @Throws(MtprotoException::class)
    fun searchMessagesFiltered(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): List<MessageDto> = throw MtprotoException.Message("filtered search requires native rebuild")

    @Throws(MtprotoException::class)
    fun searchMessagesPage(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): MessagesPageDto = throw MtprotoException.Message("search page requires native rebuild")

    @Throws(MtprotoException::class)
    fun contactsSearch(
        handle: Long,
        query: String,
        limit: Int,
    ): ContactsSearchDto = throw MtprotoException.Message("contacts search requires native rebuild")

    @Throws(MtprotoException::class)
    fun searchGlobal(
        handle: Long,
        query: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int = 0,
    ): GlobalMessageSearchDto = throw MtprotoException.Message("global search requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPinnedMessages(
        handle: Long,
        chatId: Long,
        limit: Int,
    ): List<MessageDto>

    @Throws(MtprotoException::class)
    fun pinMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        pinned: Boolean,
    ): Unit = throw MtprotoException.Message("pin message requires native rebuild")

    @Throws(MtprotoException::class)
    fun canPinMessages(
        handle: Long,
        chatId: Long,
    ): Boolean = throw MtprotoException.Message("pin rights require native rebuild")

    @Throws(MtprotoException::class)
    fun canManageInvites(
        handle: Long,
        chatId: Long,
    ): Boolean = throw MtprotoException.Message("invite rights require native rebuild")

    @Throws(MtprotoException::class)
    fun exportChatInvite(
        handle: Long,
        chatId: Long,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ): ChatInviteLinkDto = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun editChatInvite(
        handle: Long,
        chatId: Long,
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ): ChatInviteLinkDto = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun getChatInvites(
        handle: Long,
        chatId: Long,
        revoked: Boolean,
        offsetDate: Int?,
        offsetLink: String?,
        limit: Int,
    ): ChatInvitesPageDto = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun deleteChatInvite(
        handle: Long,
        chatId: Long,
        link: String,
    ): Unit = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun checkChatInvite(
        handle: Long,
        hash: String,
    ): InvitePreviewDto = throw MtprotoException.Message("invite links require native rebuild")

    /** Returns the joined chat's peer id, or 0 when the updates do not name it. */
    @Throws(MtprotoException::class)
    fun joinChatInvite(
        handle: Long,
        hash: String,
    ): Long = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun getChatInviteImporters(
        handle: Long,
        chatId: Long,
        link: String?,
        requested: Boolean,
        offsetDate: Int?,
        offsetUserId: Long?,
        limit: Int,
    ): ChatInviteImportersPageDto =
        throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun resolveChatJoinRequest(
        handle: Long,
        chatId: Long,
        userId: Long,
        approved: Boolean,
    ): Unit = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun resolveAllChatJoinRequests(
        handle: Long,
        chatId: Long,
        link: String?,
        approved: Boolean,
    ): Unit = throw MtprotoException.Message("invite links require native rebuild")

    @Throws(MtprotoException::class)
    fun getMessageReadParticipants(
        handle: Long,
        chatId: Long,
        msgId: Int,
    ): ReadParticipantsDto = throw MtprotoException.Message("read participants require native rebuild")

    @Throws(MtprotoException::class)
    fun getMessageReactionsPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
    ): uniffi.monogram_mtproto.ReactionPeersDto =
        if (offset == null) {
            getMessageReactionsList(handle, chatId, messageId)
        } else {
            throw MtprotoException.Message("reaction pages require native rebuild")
        }

    fun getPollVotesPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
    ): uniffi.monogram_mtproto.PollVotersDto =
        if (offset == null) {
            getPollVotes(
                handle,
                chatId,
                messageId,
            )
        } else {
            throw MtprotoException.Message("poll pages require native rebuild")
        }

    fun getMessageReactionsList(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): ReactionPeersDto = throw MtprotoException.Message("reaction list requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPollVotes(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): PollVotersDto = throw MtprotoException.Message("poll votes require native rebuild")

    @Throws(MtprotoException::class)
    fun getOutboxReadDate(
        handle: Long,
        chatId: Long,
        msgId: Int,
    ): OutboxReadDto = throw MtprotoException.Message("outbox read date requires native rebuild")

    @Throws(MtprotoException::class)
    fun getReadReceiptConfig(handle: Long): ReadReceiptConfigDto =
        ReadReceiptConfigDto(
            chatReadMarkSizeThreshold = 100,
            chatReadMarkExpirePeriod = 604800,
            pmReadDateExpirePeriod = 604800,
            fromServer = false,
        )

    fun importContacts(
        handle: Long,
        contacts: List<uniffi.monogram_mtproto.ContactImportSpec>,
    ): uniffi.monogram_mtproto.ContactImportResult = throw MtprotoException.Message("contact import unavailable")

    @Throws(MtprotoException::class)
    fun deleteSyncedContacts(handle: Long): Unit =
        throw MtprotoException.Message("delete synced contacts unavailable")

    @Throws(MtprotoException::class)
    fun getBotCommands(
        handle: Long,
        peerId: Long,
    ): List<uniffi.monogram_mtproto.BotCommandDto> =
        throw MtprotoException.Message("bot commands unavailable")

@Throws(MtprotoException::class)
    fun getAllStories(
        handle: Long,
        stateToken: String?,
        hidden: Boolean,
    ): uniffi.monogram_mtproto.StoriesFeedDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun getPeerStories(
        handle: Long,
        peerId: Long,
    ): uniffi.monogram_mtproto.PeerStoriesDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun readStories(handle: Long, peerId: Long, maxId: Int): List<Int> =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun downloadStoryMedia(
        handle: Long,
        peerId: Long,
        storyId: Int,
        destPath: String,
    ): String = throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun sendStory(
        handle: Long,
        peerId: Long,
        path: String,
        kind: String,
        mimeType: String,
        fileName: String,
        caption: String,
        privacy: String,
        selectedPeerIds: List<Long>,
        period: Int,
        pinned: Boolean,
        noforwards: Boolean,
        width: Int,
        height: Int,
        duration: Int,
    ): uniffi.monogram_mtproto.StoryDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun sendStoryReaction(
        handle: Long,
        peerId: Long,
        storyId: Int,
        emoticon: String,
    ): Unit = throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun replyToStory(
        handle: Long,
        peerId: Long,
        storyId: Int,
        text: String,
    ): Unit = throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun getStoriesArchive(
        handle: Long,
        peerId: Long,
        offsetId: Int,
        limit: Int,
    ): uniffi.monogram_mtproto.StoryArchiveDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun deleteStories(handle: Long, peerId: Long, ids: List<Int>): List<Int> =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun toggleStoryPinned(
        handle: Long,
        peerId: Long,
        ids: List<Int>,
        pinned: Boolean,
    ): List<Int> = throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun getStoryViewsList(
        handle: Long,
        peerId: Long,
        storyId: Int,
        offset: String,
        limit: Int,
        justContacts: Boolean,
        reactionsFirst: Boolean,
        forwardsFirst: Boolean,
    ): uniffi.monogram_mtproto.StoryViewsListDto =
        throw MtprotoException.Message("story views unavailable")

    @Throws(MtprotoException::class)
    fun getStoryAlbums(
        handle: Long,
        peerId: Long,
    ): List<uniffi.monogram_mtproto.StoryAlbumDto> =
        throw MtprotoException.Message("story albums unavailable")

    @Throws(MtprotoException::class)
    @Throws(MtprotoException::class)
    fun getAlbumStories(
        handle: Long,
        peerId: Long,
        albumId: Int,
    ): List<uniffi.monogram_mtproto.StoryDto> =
        throw MtprotoException.Message("story albums unavailable")

    @Throws(MtprotoException::class)
    fun getPeerProfileMusic(
        handle: Long,
        peerId: Long,
        offset: Int,
        limit: Int,
    ): List<ProfileMusicTrackDto> =
        throw MtprotoException.Message("profile music unavailable")

    @Throws(MtprotoException::class)
    fun getSavedDialogs(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        limit: Int,
    ): uniffi.monogram_mtproto.SavedDialogsPageDto =
        throw MtprotoException.Message("saved dialogs unavailable")

    @Throws(MtprotoException::class)
    fun getSavedHistory(
        handle: Long,
        peerId: Long,
        limit: Int,
        offsetId: Int,
    ): uniffi.monogram_mtproto.HistoryPageDto =
        throw MtprotoException.Message("saved history unavailable")

    @Throws(MtprotoException::class)
    fun toggleSavedDialogPin(handle: Long, peerId: Long, pinned: Boolean): Boolean =
        throw MtprotoException.Message("saved dialogs unavailable")

    @Throws(MtprotoException::class)
    fun reorderPinnedSavedDialogs(handle: Long, peerIds: List<Long>): Boolean =
        throw MtprotoException.Message("saved dialogs unavailable")

    @Throws(MtprotoException::class)
    fun deleteSavedHistory(handle: Long, peerId: Long): Unit =
        throw MtprotoException.Message("saved dialogs unavailable")

    @Throws(MtprotoException::class)
    fun getArchiveUnreadChats(handle: Long): Int? =
        throw MtprotoException.Message("archive unread unavailable")

    @Throws(MtprotoException::class)
    fun startLiveStory(
        handle: Long,
        peerId: Long,
        caption: String,
        privacy: String,
        selectedPeerIds: List<Long>,
        rtmpStream: Boolean,
        messagesEnabled: Boolean,
    ): uniffi.monogram_mtproto.StoryDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun getLiveStoryRtmpUrl(
        handle: Long,
        peerId: Long,
    ): uniffi.monogram_mtproto.LiveRtmpUrlDto =
        throw MtprotoException.Message("stories unavailable")

    @Throws(MtprotoException::class)
    fun getNearbyPeers(
        handle: Long,
        latitude: Double,
        longitude: Double,
        accuracyRadius: Int?,
        selfExpires: Int?,
    ): uniffi.monogram_mtproto.NearbyResultDto =
        throw MtprotoException.Message("people nearby unavailable")

    @Throws(MtprotoException::class)
    fun getSponsoredMessages(
        handle: Long,
        peerId: Long,
    ): uniffi.monogram_mtproto.SponsoredMessagesDto =
        throw MtprotoException.Message("sponsored messages unavailable")

    @Throws(MtprotoException::class)
    fun viewSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
    ): Boolean = throw MtprotoException.Message("sponsored messages unavailable")

    @Throws(MtprotoException::class)
    fun clickSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
        media: Boolean,
        fullscreen: Boolean,
    ): Boolean = throw MtprotoException.Message("sponsored messages unavailable")

    @Throws(MtprotoException::class)
    fun reportSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
        option: ByteArray,
    ): uniffi.monogram_mtproto.SponsoredReportResultDto =
        throw MtprotoException.Message("sponsored messages unavailable")

    @Throws(MtprotoException::class)
    fun getContacts(handle: Long): List<uniffi.monogram_mtproto.SearchPeerDto> =
        throw MtprotoException.Message("get contacts unavailable")

    /** Per-chat auto-delete timer in seconds; 0 is off. */
    @Throws(MtprotoException::class)
    fun getChatHistoryTtl(handle: Long, chatId: Long): Int =
        throw MtprotoException.Message("auto-delete timer unavailable")

    @Throws(MtprotoException::class)
    fun setChatHistoryTtl(handle: Long, chatId: Long, periodSeconds: Int): Unit =
        throw MtprotoException.Message("auto-delete timer unavailable")

    @Throws(MtprotoException::class)
    fun prepareSecretChatRequest(handle: Long, peerUserId: Long):
        uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun transmitSecretChatRequest(
        handle: Long,
        stateJson: String,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun prepareSecretChatAccept(
        handle: Long,
        chat: uniffi.monogram_mtproto.SecretChatDto,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun transmitSecretChatAccept(
        handle: Long,
        stateJson: String,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun applySecretChatUpdate(
        handle: Long,
        stateJson: String,
        chat: uniffi.monogram_mtproto.SecretChatDto,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun discardSecretChat(
        handle: Long,
        stateJson: String,
        deleteHistory: Boolean,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun discardSecretChatById(handle: Long, chatId: Int, deleteHistory: Boolean): Unit =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun flushSecretPending(
        handle: Long,
        stateJson: String,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun sendSecretText(
        handle: Long,
        stateJson: String,
        text: String,
        ttlSeconds: Int,
    ): uniffi.monogram_mtproto.SecretSendResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun sendSecretMedia(
        handle: Long,
        stateJson: String,
        media: uniffi.monogram_mtproto.SecretMediaDto,
        filePath: String,
        caption: String,
        ttlSeconds: Int,
    ): uniffi.monogram_mtproto.SecretSendResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun sendSecretSticker(
        handle: Long,
        stateJson: String,
        setId: Long,
        setAccessHash: Long,
        documentId: Long,
        ttlSeconds: Int,
    ): uniffi.monogram_mtproto.SecretSendResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun downloadSecretMedia(
        handle: Long,
        fileId: Long,
        fileAccessHash: Long,
        fileSize: Long,
        fileDcId: Int,
        fileKeyFingerprint: Int,
        key: ByteArray,
        iv: ByteArray,
        size: Long,
        destPath: String,
    ): Long =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun downloadSecretExternal(
        handle: Long,
        documentId: Long,
        accessHash: Long,
        dcId: Int,
        size: Long,
        destPath: String,
    ): Long =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun setSecretTtl(
        handle: Long,
        stateJson: String,
        ttlSeconds: Int,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun readSecretHistory(
        handle: Long,
        stateJson: String,
        maxDate: Int,
    ): uniffi.monogram_mtproto.SecretChatResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    @Throws(MtprotoException::class)
    fun processSecretMessage(
        handle: Long,
        stateJson: String,
        message: uniffi.monogram_mtproto.SecretEncryptedMessageDto,
    ): uniffi.monogram_mtproto.SecretProcessResultDto =
        throw MtprotoException.Message("SECRET_CHAT_FAILED:unavailable")

    /** Single photo/video with spoiler and/or self-destruct timer. */
    @Throws(MtprotoException::class)
    fun sendUploadedMediaSecret(
        handle: Long,
        chatId: Long,
        item: uniffi.monogram_mtproto.UploadItemDto,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        options: uniffi.monogram_mtproto.SendOptions,
        spoiler: Boolean,
        ttlSeconds: Int?,
    ): uniffi.monogram_mtproto.OutgoingMessageResult =
        throw MtprotoException.Message("secret media send unavailable")

    /** Album where every item carries the spoiler flag. */
    @Throws(MtprotoException::class)
    fun sendUploadedAlbumSpoiler(
        handle: Long,
        chatId: Long,
        items: List<uniffi.monogram_mtproto.UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        throw MtprotoException.Message("secret media send unavailable")

    fun sendLocationWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.LocationSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("location send unavailable")

    fun sendContactWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.ContactSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("contact send unavailable")

    fun sendChecklistWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.ChecklistSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("checklist send unavailable")

    fun sendPollWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.PollSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("poll send unavailable")

    fun sendDiceWithOptions(
        handle: Long,
        chatId: Long,
        emoticon: String,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("dice send requires native rebuild")

    fun sendTextMessageWithOptions(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        entitiesJson: String?,
        topMsgId: Int,
        webpageUrl: String?,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("send options require native rebuild")

    fun getScheduledHistory(
        handle: Long,
        chatId: Long,
    ): List<uniffi.monogram_mtproto.ScheduledMessageDto> = throw MtprotoException.Message("scheduled messages require native rebuild")

    fun getScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ): List<uniffi.monogram_mtproto.ScheduledMessageDto> = throw MtprotoException.Message("scheduled messages require native rebuild")

    fun sendScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ): Unit = throw MtprotoException.Message("scheduled messages require native rebuild")

    fun deleteScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ): Unit = throw MtprotoException.Message("scheduled messages require native rebuild")

    fun editScheduledMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        scheduleDate: Int,
        text: String?,
        entitiesJson: String?,
        noWebpage: Boolean,
    ): Unit = throw MtprotoException.Message("scheduled messages require native rebuild")

    fun getCloudDrafts(handle: Long): List<uniffi.monogram_mtproto.CloudDraft> =
        throw MtprotoException.Message("cloud drafts require native rebuild")

    fun saveCloudDraft(
        handle: Long,
        draft: uniffi.monogram_mtproto.CloudDraft,
    ): Unit = throw MtprotoException.Message("cloud drafts require native rebuild")

    @Throws(MtprotoException::class)
    fun sendTextMessage(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int = 0,
        entitiesJson: String? = null,
        topMsgId: Int = 0,
        webpageUrl: String? = null,
        randomId: Long = 0,
    ): MessageDto

    @Throws(MtprotoException::class)
    fun sendPhotoMessage(
        handle: Long,
        chatId: Long,
        path: String,
        caption: String,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
        entitiesJson: String? = null,
    ): MessageDto

    fun replaceUploadedMedia(
        handle: Long,
        chatId: Long,
        messageId: Int,
        expectedKey: String,
        item: UploadItemDto,
    ): MessageDto = throw MtprotoException.Message("media replacement requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendUploadedMedia(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
        entitiesJson: String? = null,
    ): MessageDto = throw MtprotoException.Message("upload requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendUploadedAlbum(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int = 0,
        topMsgId: Int = 0,
    ): List<MessageDto> = throw MtprotoException.Message("albums require native rebuild")

    fun sendUploadedMediaWithOptions(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = throw MtprotoException.Message("upload options require native rebuild")

    fun sendUploadedAlbumWithOptions(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> = throw MtprotoException.Message("album options require native rebuild")

    @Throws(MtprotoException::class)
    fun editTextMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        text: String,
        entitiesJson: String? = null,
    ): MessageDto

    @Throws(MtprotoException::class)
    fun deleteMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revoke: Boolean,
    )

    /** Deletes every message up to [maxId]; [revoke] also deletes for the other side where supported. */
    @Throws(MtprotoException::class)
    fun clearHistory(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    )

    /** Deletes the dialog itself (`messages.deleteHistory` without `just_clear`); user and basic-group peers only. */
    @Throws(MtprotoException::class)
    fun deleteDialog(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    )

    /** Leaves a channel/megagroup (`channels.leaveChannel`) or basic group (`messages.deleteChatUser` self). */
    @Throws(MtprotoException::class)
    fun leaveChat(
        handle: Long,
        chatId: Long,
    )

    @Throws(MtprotoException::class)
    fun forwardMessages(
        handle: Long,
        fromChatId: Long,
        messageIds: List<Int>,
        toChatId: Long,
        dropAuthor: Boolean,
        dropMediaCaptions: Boolean = false,
    ): List<MessageDto>

    @Throws(MtprotoException::class)
    fun readHistory(
        handle: Long,
        chatId: Long,
        maxId: Int,
    )

    /** Acknowledges the supplied mention/reaction message ids without clearing the dialog. */
    @Throws(MtprotoException::class)
    fun readMessageContents(
        handle: Long,
        chatId: Long,
        messageIds: List<Int>,
    ): Unit = throw MtprotoException.Message("message contents require native rebuild")

    /** `messages.markDialogUnread`: toggles the manual unread mark on a dialog. */
    @Throws(MtprotoException::class)
    fun markDialogUnread(
        handle: Long,
        chatId: Long,
        unread: Boolean,
    )

    /** `messages.getUnreadMentions` */
    @Throws(MtprotoException::class)
    fun getUnreadMentions(
        handle: Long,
        chatId: Long,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
        topMsgId: Int,
    ): List<MessageDto> = throw MtprotoException.Message("unread mentions require native rebuild")

    /** `messages.readMentions` */
    @Throws(MtprotoException::class)
    fun readMentions(
        handle: Long,
        chatId: Long,
        topMsgId: Int,
    ): Unit = throw MtprotoException.Message("unread mentions require native rebuild")

    /** `messages.getUnreadReactions` */
    @Throws(MtprotoException::class)
    fun getUnreadReactions(
        handle: Long,
        chatId: Long,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
        topMsgId: Int,
    ): List<MessageDto> = throw MtprotoException.Message("unread reactions require native rebuild")

    /** `messages.readReactions` */
    @Throws(MtprotoException::class)
    fun readReactions(
        handle: Long,
        chatId: Long,
        topMsgId: Int,
    ): Unit = throw MtprotoException.Message("unread reactions require native rebuild")

    @Throws(MtprotoException::class)
    fun readDiscussion(
        handle: Long,
        chatId: Long,
        msgId: Int,
        readMaxId: Int,
    ): Unit = throw MtprotoException.Message("forum topics require native rebuild")

    @Throws(MtprotoException::class)
    fun setTyping(
        handle: Long,
        chatId: Long,
        typing: Boolean,
    )

    @Throws(MtprotoException::class)
    fun updateStatus(
        handle: Long,
        offline: Boolean,
    )

    @Throws(MtprotoException::class)
    fun registerDevice(
        handle: Long,
        tokenType: Int,
        token: String,
        secret: ByteArray,
        noMuted: Boolean,
        appSandbox: Boolean,
        otherUids: List<Long> = emptyList(),
    )

    @Throws(MtprotoException::class)
    fun unregisterDevice(
        handle: Long,
        tokenType: Int,
        token: String,
        otherUids: List<Long> = emptyList(),
    )

    @Throws(MtprotoException::class)
    fun getNotifySettings(
        handle: Long,
        peerKind: String,
        chatId: Long,
    ): NotifySettingsDto

    @Throws(MtprotoException::class)
    fun updateNotifySettings(
        handle: Long,
        peerKind: String,
        chatId: Long,
        showPreviews: Boolean?,
        silent: Boolean,
        muteUntil: Int,
        storiesMuted: Boolean,
        sound: String,
    )

    @Throws(MtprotoException::class)
    fun resetNotifySettings(handle: Long)

    /** `channels.joinChannel` or `messages.addChatUser`. `joined` is false when membership was not granted. */
    @Throws(MtprotoException::class)
    fun joinChat(
        handle: Long,
        chatId: Long,
    ): NativeJoinResult

    /** `contacts.unblock` for a user peer. */
    @Throws(MtprotoException::class)
    fun unblockUser(
        handle: Long,
        chatId: Long,
    )

    @Throws(MtprotoException::class)
    fun setContactJoinedSilent(
        handle: Long,
        silent: Boolean,
    )

    @Throws(MtprotoException::class)
    fun getNotifyExceptions(
        handle: Long,
        compareSound: Boolean,
    ): List<NotifyExceptionDto>

    @Throws(MtprotoException::class)
    fun decryptPushPayload(
        secret: ByteArray,
        payload: String,
    ): String

    @Throws(MtprotoException::class)
    fun getProfile(
        handle: Long,
        peerId: Long,
    ): ProfileDto

    @Throws(MtprotoException::class)
    fun updateSelfName(
        handle: Long,
        firstName: String,
        lastName: String,
    )

    @Throws(MtprotoException::class)
    fun updateSelfBio(
        handle: Long,
        about: String,
    )

    @Throws(MtprotoException::class)
    fun updateSelfUsername(
        handle: Long,
        username: String,
    )

    @Throws(MtprotoException::class)
    fun uploadSelfPhoto(
        handle: Long,
        item: UploadItemDto,
    )

    @Throws(MtprotoException::class)
    fun createGroup(
        handle: Long,
        title: String,
        memberIds: List<Long>,
    ): CreatedChatDto = throw MtprotoException.Message("createGroup requires native rebuild")

    @Throws(MtprotoException::class)
    fun createChannel(
        handle: Long,
        title: String,
        about: String,
        kind: String,
    ): CreatedChatDto = throw MtprotoException.Message("createChannel requires native rebuild")

    @Throws(MtprotoException::class)
    fun inviteChannelMembers(
        handle: Long,
        chatId: Long,
        memberIds: List<Long>,
    ): List<Long> = throw MtprotoException.Message("inviteChannelMembers requires native rebuild")

    @Throws(MtprotoException::class)
    fun addGroupMember(
        handle: Long,
        chatId: Long,
        userId: Long,
        forwardLimit: Int,
    ): List<Long> = throw MtprotoException.Message("addGroupMember requires native rebuild")

    @Throws(MtprotoException::class)
    fun removeGroupMember(
        handle: Long,
        chatId: Long,
        userId: Long,
        revokeHistory: Boolean,
    ): Unit = throw MtprotoException.Message("removeGroupMember requires native rebuild")

    @Throws(MtprotoException::class)
    fun setChannelAdmin(
        handle: Long,
        chatId: Long,
        userId: Long,
        rights: GroupAdminRightsDto,
        rank: String?,
    ): Unit = throw MtprotoException.Message("setChannelAdmin requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupAdmin(
        handle: Long,
        chatId: Long,
        userId: Long,
        isAdmin: Boolean,
    ): Unit = throw MtprotoException.Message("setGroupAdmin requires native rebuild")

    @Throws(MtprotoException::class)
    fun setChannelRestrictions(
        handle: Long,
        chatId: Long,
        participantId: Long,
        rights: GroupBannedRightsDto,
    ): Unit = throw MtprotoException.Message("setChannelRestrictions requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupTitle(
        handle: Long,
        chatId: Long,
        title: String,
    ): Unit = throw MtprotoException.Message("setGroupTitle requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupPhoto(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
    ): Unit = throw MtprotoException.Message("setGroupPhoto requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupAbout(
        handle: Long,
        chatId: Long,
        about: String,
    ): Unit = throw MtprotoException.Message("setGroupAbout requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupUsername(
        handle: Long,
        chatId: Long,
        username: String,
    ): Unit = throw MtprotoException.Message("setGroupUsername requires native rebuild")

    @Throws(MtprotoException::class)
    fun setDefaultRestrictions(
        handle: Long,
        chatId: Long,
        rights: GroupBannedRightsDto,
    ): Unit = throw MtprotoException.Message("setDefaultRestrictions requires native rebuild")

    @Throws(MtprotoException::class)
    fun transferGroupOwnership(
        handle: Long,
        chatId: Long,
        userId: Long,
        password: String,
    ): Unit = throw MtprotoException.Message("transferGroupOwnership requires native rebuild")

    @Throws(MtprotoException::class)
    fun setForumEnabled(
        handle: Long,
        chatId: Long,
        enabled: Boolean,
        tabs: Boolean,
    ): Unit = throw MtprotoException.Message("setForumEnabled requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGroupManagementState(
        handle: Long,
        chatId: Long,
    ): GroupManagementStateDto = throw MtprotoException.Message("getGroupManagementState requires native rebuild")


    @Throws(MtprotoException::class)
    fun getParticipantRights(
        handle: Long,
        chatId: Long,
        userId: Long,
    ): ParticipantRightsDto = throw MtprotoException.Message("getParticipantRights requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGroupAdminTags(
        handle: Long,
        chatId: Long,
    ): String

    /** `messages.getSearchCounters` counts per filter, as compact JSON. */
    @Throws(MtprotoException::class)
    fun getSearchCounters(
        handle: Long,
        chatId: Long,
        filters: List<String>,
    ): String

    /** Participant page with roles, as compact JSON. */
    @Throws(MtprotoException::class)
    fun getParticipants(
        handle: Long,
        chatId: Long,
        filter: String,
        query: String,
        offset: Int,
        limit: Int,
    ): String

    /** Groups and channels shared with a user, as compact JSON. */
    @Throws(MtprotoException::class)
    fun getCommonChats(
        handle: Long,
        userId: Long,
        maxId: Long,
        limit: Int,
    ): String

    @Throws(MtprotoException::class)
    fun startUpdates(handle: Long)

    fun suspendSettledBackgroundUpdates(handle: Long): Long? = null

    fun requestBackgroundUpdateDifference(handle: Long): Boolean = false

    /**
     * Offscreen channels use `messages.getPeerDialogs`. The open chat stays on
     * channel difference through the native history cursor.
     */
    fun updateLazySyncConfig(
        handle: Long,
        lazy: Boolean,
        exceptions: List<Long>,
    ) = Unit

    @Throws(MtprotoException::class)
    fun clearActiveDialog(handle: Long) = Unit

    fun setVisibleUpdateDialog(handle: Long, peerId: Long?) = Unit

    @Throws(MtprotoException::class)
    fun drainUpdates(handle: Long): List<UpdateEventDto>

    @Throws(MtprotoException::class)
    fun drainUpdateBatches(handle: Long): UpdateDrainDto =
        UpdateDrainDto(
            batches = emptyList(),
            liveEvents = drainUpdates(handle),
            replayRequired = false,
        )

    @Throws(MtprotoException::class)
    fun pendingUpdateBatches(handle: Long): List<UpdateBatchDto> = emptyList()

    @Throws(MtprotoException::class)
    fun acknowledgeUpdateBatch(
        handle: Long,
        accountGeneration: Long,
        batchId: Long,
    ) = Unit

    @Throws(MtprotoException::class)
    fun downloadMessageMediaChecked(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
        expectedCacheKey: String,
        kind: String,
        offset: Long?,
    ): String = throw MtprotoException.Message("checked media download unavailable")

    @Throws(MtprotoException::class)
    fun downloadMessageMedia(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String

    fun downloadMessageMediaChunk(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
        offset: Long,
    ): String = throw MtprotoException.Message("media streaming unavailable")

    @Throws(MtprotoException::class)
    fun downloadMessageThumb(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String = downloadMessageMedia(handle, chatId, messageId, destPath)

    fun peekMessageInlineThumb(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): ByteArray? = null

    fun peekPeerInlineThumb(
        handle: Long,
        peerId: Long,
    ): ByteArray? = null

    @Throws(MtprotoException::class)
    fun downloadMessageDisplay(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String = downloadMessageMedia(handle, chatId, messageId, destPath)

    @Throws(MtprotoException::class)
    fun downloadCustomEmoji(
        handle: Long,
        documentId: Long,
        destPath: String,
    ): String = throw MtprotoException.Message("custom emoji requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStickerPack(
        handle: Long,
        documentId: Long,
    ): StickerPackDto = throw MtprotoException.Message("sticker pack requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStickerSet(
        handle: Long,
        setId: Long,
        accessHash: Long,
    ): StickerPackDto = throw MtprotoException.Message("sticker set requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAllStickers(
        handle: Long,
        hash: Long,
    ): StickerCatalogDto = throw MtprotoException.Message("sticker catalog requires native rebuild")

    @Throws(MtprotoException::class)
    fun getEmojiStickers(
        handle: Long,
        hash: Long,
    ): StickerCatalogDto = throw MtprotoException.Message("emoji stickers require native rebuild")

    @Throws(MtprotoException::class)
    fun getStickers(
        handle: Long,
        emoticon: String,
        hash: Long,
    ): StickerListDto = throw MtprotoException.Message("sticker suggestions require native rebuild")

    @Throws(MtprotoException::class)
    fun resolveUsername(
        handle: Long,
        username: String,
    ): ResolvedPeerDto = throw MtprotoException.Message("resolve username requires native rebuild")

    @Throws(MtprotoException::class)
    fun getInlineBotResults(
        handle: Long,
        chatId: Long,
        botId: Long,
        query: String,
        offset: String,
    ): InlineBotResultsDto = throw MtprotoException.Message("inline bots require native rebuild")

    @Throws(MtprotoException::class)
    fun sendInlineBotResult(
        handle: Long,
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMsgId: Int,
        topMsgId: Int,
    ): MessageDto = throw MtprotoException.Message("inline send requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSavedGifs(handle: Long): List<SavedGifDto> = throw MtprotoException.Message("saved gifs requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBotCallbackAnswer(
        handle: Long,
        chatId: Long,
        messageId: Int,
        dataHex: String,
    ): BotCallbackAnswerDto = throw MtprotoException.Message("bot callback requires native rebuild")

    @Throws(MtprotoException::class)
    fun toggleTodoCompleted(
        handle: Long,
        chatId: Long,
        messageId: Int,
        completed: List<Int>,
        incompleted: List<Int>,
    ): Unit = throw MtprotoException.Message("todo toggle requires native rebuild")

    @Throws(MtprotoException::class)
    fun editLiveLocation(
        handle: Long,
        chatId: Long,
        messageId: Int,
        latitude: Double?,
        longitude: Double?,
        heading: Int?,
        stopped: Boolean,
    ): Unit = throw UnsupportedOperationException("editLiveLocation")

    fun sendLocation(
        handle: Long,
        chatId: Long,
        latitude: Double,
        longitude: Double,
        livePeriodSeconds: Int,
        heading: Int,
        replyToMsgId: Int,
    ): Unit = throw MtprotoException.Message("location send requires native rebuild")

    @Throws(MtprotoException::class)
    fun removeChecklistItem(
        handle: Long,
        chatId: Long,
        messageId: Int,
        edit: uniffi.monogram_mtproto.ChecklistTextEditDto,
    ): Unit = throw UnsupportedOperationException("removeChecklistItem")

    fun editChecklistText(
        handle: Long,
        chatId: Long,
        messageId: Int,
        edit: uniffi.monogram_mtproto.ChecklistTextEditDto,
    ): Unit = throw UnsupportedOperationException("editChecklistText")

    fun editChecklistTitle(
        handle: Long,
        chatId: Long,
        messageId: Int,
        title: String,
    ): Unit = throw MtprotoException.Message("checklist editing unavailable")

    fun closePoll(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): Unit = throw MtprotoException.Message("poll close requires native rebuild")

    fun sendPollVote(
        handle: Long,
        chatId: Long,
        messageId: Int,
        options: List<ByteArray>,
    ): Unit = throw MtprotoException.Message("poll vote requires native rebuild")

    @Throws(MtprotoException::class)
    fun appendTodoItems(
        handle: Long,
        chatId: Long,
        messageId: Int,
        firstId: Int,
        titles: List<String>,
    ): Unit = throw MtprotoException.Message("checklist append requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendSavedGif(
        handle: Long,
        chatId: Long,
        documentId: Long,
        replyToMsgId: Int,
        topMsgId: Int = 0,
    ): MessageDto = throw MtprotoException.Message("saved gifs requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendSticker(
        handle: Long,
        chatId: Long,
        setId: Long,
        accessHash: Long,
        documentId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
    ): MessageDto = throw MtprotoException.Message("sending stickers requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendReaction(
        handle: Long,
        chatId: Long,
        messageId: Int,
        emoticon: String,
        documentId: Long,
    ): Unit = throw MtprotoException.Message("reactions require native rebuild")

    @Throws(MtprotoException::class)
    fun getDiscussionMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): DiscussionDto = throw MtprotoException.Message("discussion requires native rebuild")

    @Throws(MtprotoException::class)
    fun getRecentReactions(handle: Long): List<ReactionChoiceDto> = throw MtprotoException.Message("reactions require native rebuild")

    @Throws(MtprotoException::class)
    fun animatedEmojiMax(handle: Long): Int = 0

    @Throws(MtprotoException::class)
    fun customEmojiIsFree(
        handle: Long,
        documentId: Long,
    ): Boolean = false

    @Throws(MtprotoException::class)
    fun getUpdatesState(handle: Long): UpdatesStateDto

    /** Manual/auto translation availability plus per-peer restrictions. */
    @Throws(MtprotoException::class)
    fun getTextToolsAvailability(
        handle: Long,
        chatId: Long,
    ): TextToolsAvailabilityDto = throw MtprotoException.Message("text tools requires native rebuild")

    /** `translations_manual_enabled` / `translations_auto_enabled`, normalized. */
    @Throws(MtprotoException::class)
    fun getTextToolsConfig(handle: Long): TextToolsConfigDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun translateMessageTexts(
        handle: Long,
        chatId: Long,
        messageIds: List<Int>,
        toLang: String,
    ): List<TextToolTextDto> = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun translateTexts(
        handle: Long,
        texts: List<TextToolTextDto>,
        toLang: String,
    ): List<TextToolTextDto> = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun summarizeMessageText(
        handle: Long,
        chatId: Long,
        messageId: Int,
        toLang: String?,
        tone: String? = null,
    ): TextToolTextDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun composeTextWithAi(
        handle: Long,
        text: TextToolTextDto,
        proofread: Boolean,
        emojify: Boolean,
        toLang: String?,
        tone: String?,
    ): AiTextResultDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAiTextTones(handle: Long): List<AiTextToneDto> = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun togglePeerTextTranslations(
        handle: Long,
        chatId: Long,
        disabled: Boolean,
    ): Unit = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun createAiTextTone(
        handle: Long,
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): AiTextToneDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateAiTextTone(
        handle: Long,
        key: String,
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): AiTextToneDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun saveAiTextTone(
        handle: Long,
        key: String,
        unsave: Boolean,
    ): Unit = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteAiTextTone(
        handle: Long,
        key: String,
    ): Unit = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAiTextTone(
        handle: Long,
        key: String,
    ): AiTextToneDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAiTextToneExample(
        handle: Long,
        key: String,
    ): TextToolTextDto = throw MtprotoException.Message("text tools requires native rebuild")

    @Throws(MtprotoException::class)
    fun pinChat(handle: Long, chatId: Long, pinned: Boolean): Unit =
        throw MtprotoException.Message("pin chat requires native rebuild")

    @Throws(MtprotoException::class)
    fun blockUser(handle: Long, chatId: Long): Unit =
        throw MtprotoException.Message("block user requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBlockedPeers(handle: Long, offset: Int): BlockedPeersPage =
        throw MtprotoException.Message("blocked peers requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPrivacySettings(handle: Long, key: PrivacyKeyDto): PrivacySettingsDto =
        throw MtprotoException.Message("privacy settings require native rebuild")

    @Throws(MtprotoException::class)
    fun setPrivacySettings(handle: Long, value: PrivacySettingsDto): PrivacySettingsDto =
        throw MtprotoException.Message("privacy settings require native rebuild")

    @Throws(MtprotoException::class)
    fun addContact(handle: Long, peerId: Long, firstName: String, lastName: String): Unit =
        throw MtprotoException.Message("add contact requires native rebuild")

    @Throws(MtprotoException::class)
    fun searchGifs(handle: Long, chatId: Long, query: String, offset: String): InlineBotResultsDto =
        throw MtprotoException.Message("gif search requires native rebuild")

    @Throws(MtprotoException::class)
    fun getFilteredMessageReactionsPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
        filter: ReactionChoiceDto?,
    ): ReactionPeersDto =
        throw MtprotoException.Message("filtered reactions requires native rebuild")

    @Throws(MtprotoException::class)
    fun searchMessagesPageInTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): MessagesPageDto =
        throw MtprotoException.Message("topic search requires native rebuild")

    @Throws(MtprotoException::class)
    fun searchGlobalFiltered(
        handle: Long,
        query: String,
        filter: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): GlobalMessageSearchDto =
        throw MtprotoException.Message("filtered global search requires native rebuild")

    @Throws(MtprotoException::class)
    fun setChatActivity(
        handle: Long,
        chatId: Long,
        topicId: Int,
        action: String,
        progress: Int,
    ): Unit = throw MtprotoException.Message("chat activity requires native rebuild")

    @Throws(MtprotoException::class)
    fun getDefaultReaction(handle: Long): ReactionChoiceDto? =
        throw MtprotoException.Message("default reaction requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStandardReactions(handle: Long): List<String> =
        throw MtprotoException.Message("standard reactions requires native rebuild")

    @Throws(MtprotoException::class)
    fun setDefaultEmojiReaction(handle: Long, emoticon: String): Boolean =
        throw MtprotoException.Message("default reaction requires native rebuild")

    @Throws(MtprotoException::class)
    fun saveRichCloudDraft(
        handle: Long,
        draft: uniffi.monogram_mtproto.CloudDraft,
        markdown: String,
    ): Unit = throw MtprotoException.Message("rich draft requires native rebuild")

    @Throws(MtprotoException::class)
    fun decodeRichDraftMarkdown(layer: UInt, tl: ByteArray): String? =
        throw MtprotoException.Message("rich draft requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendRichMessage(
        handle: Long,
        chatId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
        clientRandomId: Long,
        markdown: String,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult =
        throw MtprotoException.Message("rich message requires native rebuild")

    @Throws(MtprotoException::class)
    fun editRichMessage(handle: Long, chatId: Long, messageId: Int, markdown: String): Unit =
        throw MtprotoException.Message("rich message requires native rebuild")

    @Throws(MtprotoException::class)
    fun fetchEditableRichDocument(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revision: Long,
    ): String? = throw MtprotoException.Message("rich message requires native rebuild")

    @Throws(MtprotoException::class)
    fun getRichMessagePolicy(handle: Long): RichMessagePolicyDto =
        throw MtprotoException.Message("rich message policy requires native rebuild")


    @Throws(MtprotoException::class)
    fun getGifCandidates(handle: Long): List<SavedGifDto> =
        throw MtprotoException.Message("saved gifs requires native rebuild")

    @Throws(MtprotoException::class)
    fun setSavedGif(handle: Long, documentId: Long, unsave: Boolean): Boolean =
        throw MtprotoException.Message("saved gifs requires native rebuild")

    @Throws(MtprotoException::class)
    fun installStickerSet(
        handle: Long,
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Boolean = throw MtprotoException.Message("sticker sets requires native rebuild")

    @Throws(MtprotoException::class)
    fun uninstallStickerSet(handle: Long, setId: Long, accessHash: Long): Boolean =
        throw MtprotoException.Message("sticker sets requires native rebuild")

    @Throws(MtprotoException::class)
    fun setStickerSetArchived(
        handle: Long,
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Boolean = throw MtprotoException.Message("sticker sets requires native rebuild")

    @Throws(MtprotoException::class)
    fun getTrendingStickerSets(handle: Long): List<ManagedStickerPackDto> =
        throw MtprotoException.Message("sticker sets requires native rebuild")

    @Throws(MtprotoException::class)
    fun getArchivedStickerSets(handle: Long): List<ManagedStickerPackDto> =
        throw MtprotoException.Message("sticker sets requires native rebuild")

    @Throws(MtprotoException::class)
    fun getFavoriteStickers(handle: Long): List<FavoriteStickerDto> =
        throw MtprotoException.Message("favorite stickers requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStickerCandidates(handle: Long): List<FavoriteStickerDto> =
        throw MtprotoException.Message("favorite stickers requires native rebuild")

    @Throws(MtprotoException::class)
    fun setFavoriteSticker(handle: Long, documentId: Long, unfave: Boolean): Boolean =
        throw MtprotoException.Message("favorite stickers requires native rebuild")

    @Throws(MtprotoException::class)
    fun getEmojiStatusOptions(handle: Long): List<EmojiStatusOptionDto> =
        throw MtprotoException.Message("emoji status requires native rebuild")

    @Throws(MtprotoException::class)
    fun setEmojiStatus(
        handle: Long,
        documentId: Long,
        collectibleId: Long?,
        until: Int?,
    ): Boolean = throw MtprotoException.Message("emoji status requires native rebuild")

    @Throws(MtprotoException::class)
    fun getDefaultBackgroundEmojis(handle: Long): List<Long> =
        throw MtprotoException.Message("profile color requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSelfProfileExtras(handle: Long): SelfProfileExtrasDto =
        throw MtprotoException.Message("profile extras requires native rebuild")

    @Throws(MtprotoException::class)
    fun setBirthday(handle: Long, day: Int, month: Int, year: Int?): Boolean =
        throw MtprotoException.Message("profile extras requires native rebuild")

    @Throws(MtprotoException::class)
    fun setPersonalChannel(handle: Long, channelId: Long): Boolean =
        throw MtprotoException.Message("profile extras requires native rebuild")

    @Throws(MtprotoException::class)
    fun getMusicCandidates(handle: Long): List<ProfileMusicTrackDto> =
        throw MtprotoException.Message("profile music requires native rebuild")

    @Throws(MtprotoException::class)
    fun setProfileMusic(handle: Long, documentId: Long, unsave: Boolean): Boolean =
        throw MtprotoException.Message("profile music requires native rebuild")

    @Throws(MtprotoException::class)
    fun setProfileColor(
        handle: Long,
        forProfile: Boolean,
        color: Int?,
        backgroundEmojiId: Long?,
    ): Boolean = throw MtprotoException.Message("profile color requires native rebuild")

    @Throws(MtprotoException::class)
    fun setUsernameActive(handle: Long, username: String, active: Boolean): Boolean =
        throw MtprotoException.Message("collectible usernames requires native rebuild")

    @Throws(MtprotoException::class)
    fun reorderUsernames(handle: Long, order: List<String>): Boolean =
        throw MtprotoException.Message("collectible usernames requires native rebuild")

    @Throws(MtprotoException::class)
    fun uploadSelfProfileVideo(handle: Long, item: UploadItemDto): Unit =
        throw MtprotoException.Message("profile video requires native rebuild")
    /** Real upload progress: (randomId, uploadedParts, totalParts, itemIndex, itemCount). */
    fun setUploadProgressListener(
        handle: Long,
        listener: ((Long, Int, Int, Int, Int) -> Unit)?,
    ) = Unit

    @Throws(MtprotoException::class)
    fun transcribeAudio(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): uniffi.monogram_mtproto.TranscriptionDto =
        throw MtprotoException.Message("transcription requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAvailableEffects(
        handle: Long,
    ): List<uniffi.monogram_mtproto.MessageEffectDto> =
        throw MtprotoException.Message("message effects require native rebuild")

    fun sendTextWithEffect(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        randomId: Long,
        effectId: Long,
        webpageUrl: String?,
    ): MessageDto = throw MtprotoException.Message("message effects require native rebuild")

    fun sendMediaItems(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long?,
        waveform: ByteArray?,
    ): List<MessageDto> = throw MtprotoException.Message("media send requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendMediaItemsWithOptions(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long?,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        throw MtprotoException.Message("media send requires native rebuild")

    @Throws(MtprotoException::class)
    fun createStickerSet(
        handle: Long,
        title: String,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): uniffi.monogram_mtproto.CreatedStickerSetDto =
        throw MtprotoException.Message("sticker creation requires native rebuild")

    @Throws(MtprotoException::class)
    fun addStickerToSet(
        handle: Long,
        setId: Long,
        setAccessHash: Long,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): uniffi.monogram_mtproto.CreatedStickerSetDto =
        throw MtprotoException.Message("sticker creation requires native rebuild")


    @Throws(MtprotoException::class)
    fun getStarsStatus(handle: Long, peerId: Long, ton: Boolean): uniffi.monogram_mtproto.StarsStatusDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsTransactions(handle: Long, peerId: Long, ton: Boolean, inbound: Boolean, outbound: Boolean, offset: String, limit: Int): uniffi.monogram_mtproto.StarsStatusDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsSubscriptions(handle: Long, peerId: Long, offset: String): uniffi.monogram_mtproto.StarsStatusDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun changeStarsSubscription(handle: Long, peerId: Long, subscriptionId: String, canceled: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarGifts(handle: Long, hash: Int): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSavedStarGifts(handle: Long, peerId: Long, offset: String, limit: Int, collectionId: Int?): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun checkCanSendGift(handle: Long, giftId: Long): String =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun upgradeStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, keepOriginalDetails: Boolean): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun saveStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, unsave: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun convertStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun transferStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, toPeerId: Long): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarGiftCollections(handle: Long, peerId: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun createStarGiftCollection(handle: Long, peerId: Long, title: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteStarGiftCollection(handle: Long, peerId: Long, collectionId: Int): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun renameStarGiftCollection(handle: Long, peerId: Long, collectionId: Int, title: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun reorderStarGiftCollections(handle: Long, peerId: Long, order: List<Int>): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPaymentForm(handle: Long, peerId: Long, msgId: Int, slug: String): uniffi.monogram_mtproto.PaymentFormDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun validateRequestedInfo(handle: Long, peerId: Long, msgId: Int, slug: String, save: Boolean, name: String, phone: String, email: String, streetLine1: String, streetLine2: String, city: String, region: String, countryIso2: String, postCode: String): uniffi.monogram_mtproto.ValidatedInfoDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendStarsPaymentForm(handle: Long, formId: Long, peerId: Long, msgId: Int, slug: String): uniffi.monogram_mtproto.PaymentResultDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendPaymentForm(handle: Long, formId: Long, peerId: Long, msgId: Int, slug: String, requestedInfoId: String?, shippingOptionId: String?, savedCredentialsId: String, password: String, tipAmount: Long): uniffi.monogram_mtproto.PaymentResultDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPaymentReceipt(handle: Long, peerId: Long, msgId: Int): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSavedPaymentInfo(handle: Long): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun clearSavedPaymentInfo(handle: Long, credentials: Boolean, info: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPremiumPromo(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun checkGiftCode(handle: Long, slug: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun applyGiftCode(handle: Long, slug: String): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getQuickReplies(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getQuickReplyMessages(handle: Long, shortcutId: Int): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBusinessSettings(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun editQuickReplyShortcut(handle: Long, shortcutId: Int, shortcut: String): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteQuickReplyShortcut(handle: Long, shortcutId: Int): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun reorderQuickReplies(handle: Long, order: List<Int>): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendQuickReplyMessages(handle: Long, peerId: Long, shortcutId: Int, messageIds: List<Int>, randomIds: List<Long>): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteQuickReplyMessages(handle: Long, shortcutId: Int, messageIds: List<Int>): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateBusinessGreeting(handle: Long, shortcutId: Int, noActivityDays: Int, clear: Boolean, confirmAllPrivateChats: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateBusinessAway(handle: Long, shortcutId: Int, schedule: String, offlineOnly: Boolean, clear: Boolean, confirmAllPrivateChats: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateBusinessWorkHours(handle: Long, timezoneId: String, weeklyOpen: String, clear: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateBusinessLocation(handle: Long, latitude: Double, longitude: Double, address: String, clear: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateBusinessIntro(handle: Long, title: String, description: String, clear: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getConnectedBots(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateConnectedBot(handle: Long, botPeerId: Long, rights: String, deleted: Boolean, confirmAllPrivateChats: Boolean): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun toggleConnectedBotPaused(handle: Long, peerId: Long, paused: Boolean): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun disablePeerConnectedBot(handle: Long, peerId: Long): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getPaidMessagesRevenue(handle: Long, userPeerId: Long, parentPeerId: Long?): Long =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun toggleNoPaidMessagesException(handle: Long, userPeerId: Long, requirePayment: Boolean, refundCharged: Boolean, parentPeerId: Long?): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun toggleSuggestedPostApproval(handle: Long, peerId: Long, msgId: Int, reject: Boolean, scheduleDate: Int?, rejectComment: String?): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendPaidReaction(handle: Long, peerId: Long, msgId: Int, count: Int, anonymous: Boolean, privacyPeerId: Long?): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun togglePaidReactionPrivacy(handle: Long, peerId: Long, msgId: Int, anonymous: Boolean, privacyPeerId: Long?): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")


    @Throws(MtprotoException::class)
    fun sendPaidMediaUpload(handle: Long, peerId: Long, starsAmount: Long, item: UploadItemDto, payload: String): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun requestBotWebView(handle: Long, peerId: Long, botPeerId: Long, mode: String, url: String, startParam: String, appShortName: String, platform: String): uniffi.monogram_mtproto.WebViewDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendWebViewData(handle: Long, botPeerId: Long, buttonText: String, data: String): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBotApp(handle: Long, botPeerId: Long, shortName: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBotMenuButton(handle: Long, botPeerId: Long): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGameHighScores(handle: Long, peerId: Long, msgId: Int, userPeerId: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGameCallbackUrl(handle: Long, peerId: Long, msgId: Int): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun requestUrlAuth(handle: Long, peerId: Long, msgId: Int, buttonId: Int, url: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun acceptUrlAuth(handle: Long, peerId: Long, msgId: Int, buttonId: Int, url: String, writeAllowed: Boolean, sharePhoneNumber: Boolean): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun declineUrlAuth(handle: Long, url: String): Boolean =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarGiftPaymentForm(handle: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): uniffi.monogram_mtproto.PaymentFormDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendStarGiftForm(handle: Long, formId: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): uniffi.monogram_mtproto.PaymentResultDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updateStarGiftCollectionGifts(handle: Long, peerId: Long, collectionId: Int, add: Boolean, msgId: Int, savedId: Long, slug: String): uniffi.monogram_mtproto.CommerceRowDto =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun createQuickReply(handle: Long, shortcut: String, message: String): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")

    @Throws(MtprotoException::class)
    fun updatePaidMessagesPrice(handle: Long, peerId: Long, stars: Long, broadcastMessagesAllowed: Boolean): Unit =
        throw MtprotoException.Message("commerce requires native rebuild")
    @Throws(MtprotoException::class)
    fun getGroupManageSettings(handle: Long, chatId: Long): GroupManageSettingsDto =
        throw MtprotoException.Message("getGroupManageSettings requires native rebuild")

    @Throws(MtprotoException::class)
    fun setSlowMode(handle: Long, chatId: Long, seconds: Int): Unit =
        throw MtprotoException.Message("setSlowMode requires native rebuild")

    @Throws(MtprotoException::class)
    fun setSignatures(handle: Long, chatId: Long, enabled: Boolean, profiles: Boolean): Unit =
        throw MtprotoException.Message("setSignatures requires native rebuild")

    @Throws(MtprotoException::class)
    fun getDiscussionGroups(handle: Long, chatId: Long): List<PeerRefDto> =
        throw MtprotoException.Message("getDiscussionGroups requires native rebuild")

    @Throws(MtprotoException::class)
    fun setDiscussionGroup(handle: Long, chatId: Long, groupChatId: Long): Unit =
        throw MtprotoException.Message("setDiscussionGroup requires native rebuild")

    @Throws(MtprotoException::class)
    fun setDirectMessagesPrice(handle: Long, chatId: Long, stars: Long, broadcastAllowed: Boolean): Unit =
        throw MtprotoException.Message("setDirectMessagesPrice requires native rebuild")

    @Throws(MtprotoException::class)
    fun setNoForwards(handle: Long, chatId: Long, enabled: Boolean): Unit =
        throw MtprotoException.Message("setNoForwards requires native rebuild")

    @Throws(MtprotoException::class)
    fun setPreHistoryHidden(handle: Long, chatId: Long, enabled: Boolean): Unit =
        throw MtprotoException.Message("setPreHistoryHidden requires native rebuild")

    @Throws(MtprotoException::class)
    fun setHistoryTtl(handle: Long, chatId: Long, period: Int): Unit =
        throw MtprotoException.Message("setHistoryTtl requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupHistoryTtl(handle: Long, chatId: Long, period: Int): Unit =
        throw MtprotoException.Message("setGroupHistoryTtl requires native rebuild")

    @Throws(MtprotoException::class)
    fun setJoinRequest(handle: Long, chatId: Long, enabled: Boolean, applyToInvites: Boolean): Unit =
        throw MtprotoException.Message("setJoinRequest requires native rebuild")

    @Throws(MtprotoException::class)
    fun setAntiSpam(handle: Long, chatId: Long, enabled: Boolean): Unit =
        throw MtprotoException.Message("setAntiSpam requires native rebuild")

    @Throws(MtprotoException::class)
    fun setAvailableReactions(handle: Long, chatId: Long, mode: String, reactions: List<String>, limit: Int, allowCustom: Boolean, paidEnabled: Boolean?): Unit =
        throw MtprotoException.Message("setAvailableReactions requires native rebuild")

    @Throws(MtprotoException::class)
    fun setChannelEmojiStatus(handle: Long, chatId: Long, documentId: Long): Unit =
        throw MtprotoException.Message("setChannelEmojiStatus requires native rebuild")

    @Throws(MtprotoException::class)
    fun setChannelColor(handle: Long, chatId: Long, forProfile: Boolean, color: Int, backgroundEmojiId: Long): Unit =
        throw MtprotoException.Message("setChannelColor requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBannedParticipants(handle: Long, chatId: Long, kicked: Boolean, offset: Int, limit: Int): BannedParticipantsDto =
        throw MtprotoException.Message("getBannedParticipants requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteGroupOrChannel(handle: Long, chatId: Long): Unit =
        throw MtprotoException.Message("deleteGroupOrChannel requires native rebuild")

    @Throws(MtprotoException::class)
    fun getWelcomeMessages(handle: Long, chatId: Long): List<WelcomeMessageDto> =
        throw MtprotoException.Message("getWelcomeMessages requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendWelcomeMessage(handle: Long, chatId: Long, message: String): Unit =
        throw MtprotoException.Message("sendWelcomeMessage requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteWelcomeMessage(handle: Long, chatId: Long, messageId: Int): Unit =
        throw MtprotoException.Message("deleteWelcomeMessage requires native rebuild")

    @Throws(MtprotoException::class)
    fun deleteAllWelcomeMessages(handle: Long, chatId: Long): Unit =
        throw MtprotoException.Message("deleteAllWelcomeMessages requires native rebuild")

    @Throws(MtprotoException::class)
    fun createGroupCall(handle: Long, chatId: Long, title: String?, scheduleDate: Int, rtmp: Boolean): GroupCallDto =
        throw MtprotoException.Message("createGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGroupCall(handle: Long, callId: Long, callAccessHash: Long, limit: Int): GroupCallDto =
        throw MtprotoException.Message("getGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGroupCallParticipants(handle: Long, callId: Long, callAccessHash: Long, offset: String, limit: Int): GroupCallParticipantsDto =
        throw MtprotoException.Message("getGroupCallParticipants requires native rebuild")

    @Throws(MtprotoException::class)
    fun startScheduledGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit =
        throw MtprotoException.Message("startScheduledGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun discardGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit =
        throw MtprotoException.Message("discardGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun editGroupCallTitle(handle: Long, callId: Long, callAccessHash: Long, title: String): Unit =
        throw MtprotoException.Message("editGroupCallTitle requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupCallSettings(handle: Long, callId: Long, callAccessHash: Long, joinMuted: Boolean?, messagesEnabled: Boolean?, resetInviteHash: Boolean): Unit =
        throw MtprotoException.Message("setGroupCallSettings requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupCallRecord(handle: Long, callId: Long, callAccessHash: Long, start: Boolean, video: Boolean, title: String?): Unit =
        throw MtprotoException.Message("setGroupCallRecord requires native rebuild")

    @Throws(MtprotoException::class)
    fun editGroupCallParticipant(handle: Long, callId: Long, callAccessHash: Long, peerId: Long, muted: Boolean?, raiseHand: Boolean?, volume: Int?, videoStopped: Boolean?): Unit =
        throw MtprotoException.Message("editGroupCallParticipant requires native rebuild")

    @Throws(MtprotoException::class)
    fun inviteToGroupCall(handle: Long, callId: Long, callAccessHash: Long, userIds: List<Long>): Unit =
        throw MtprotoException.Message("inviteToGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun joinGroupCall(handle: Long, callId: Long, callAccessHash: Long, joinAsId: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): GroupCallConnectionDto =
        throw MtprotoException.Message("joinGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun leaveGroupCall(handle: Long, callId: Long, callAccessHash: Long, source: Int): Unit =
        throw MtprotoException.Message("leaveGroupCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun createConferenceCall(handle: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): ConferenceCallDto =
        throw MtprotoException.Message("createConferenceCall requires native rebuild")

    @Throws(MtprotoException::class)
    fun inviteConferenceCallParticipant(handle: Long, callId: Long, callAccessHash: Long, userId: Long, video: Boolean): Unit =
        throw MtprotoException.Message("inviteConferenceCallParticipant requires native rebuild")

    @Throws(MtprotoException::class)
    fun getRtmpUrl(handle: Long, chatId: Long, revoke: Boolean): RtmpUrlDto =
        throw MtprotoException.Message("getRtmpUrl requires native rebuild")

    @Throws(MtprotoException::class)
    fun getGroupCallJoinAs(handle: Long, chatId: Long): List<PeerRefDto> =
        throw MtprotoException.Message("getGroupCallJoinAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun saveGroupCallJoinAs(handle: Long, chatId: Long, joinAsId: Long): Unit =
        throw MtprotoException.Message("saveGroupCallJoinAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun setGroupCallStartSubscription(handle: Long, callId: Long, callAccessHash: Long, subscribed: Boolean): Unit =
        throw MtprotoException.Message("setGroupCallStartSubscription requires native rebuild")

    @Throws(MtprotoException::class)
    fun getChatStats(handle: Long, chatId: Long, broadcast: Boolean): ChatStatsDto =
        throw MtprotoException.Message("getChatStats requires native rebuild")

    @Throws(MtprotoException::class)
    fun getAdminLog(handle: Long, chatId: Long, query: String, filter: String, maxId: Long, limit: Int): AdminLogPageDto =
        throw MtprotoException.Message("getAdminLog requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSendAsPeers(handle: Long, chatId: Long): List<PeerRefDto> =
        throw MtprotoException.Message("getSendAsPeers requires native rebuild")

    @Throws(MtprotoException::class)
    fun saveDefaultSendAs(handle: Long, chatId: Long, sendAsId: Long): Unit =
        throw MtprotoException.Message("saveDefaultSendAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendTextMessageSendAs(handle: Long, chatId: Long, text: String, replyToMsgId: Int, entitiesJson: String?, topMsgId: Int, webpageUrl: String?, clientRandomId: Long, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): uniffi.monogram_mtproto.OutgoingMessageResult =
        throw MtprotoException.Message("sendTextMessageSendAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendDiceSendAs(handle: Long, chatId: Long, emoticon: String, replyToMsgId: Int, topMsgId: Int, clientRandomId: Long, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): uniffi.monogram_mtproto.OutgoingMessageResult =
        throw MtprotoException.Message("sendDiceSendAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendMediaItemsSendAs(handle: Long, chatId: Long, items: List<UploadItemDto>, replyToMsgId: Int, topMsgId: Int, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        throw MtprotoException.Message("sendMediaItemsSendAs requires native rebuild")

    @Throws(MtprotoException::class)
    fun getRequestPeerButton(handle: Long, chatId: Long, msgId: Int, buttonIndex: Int, buttonText: String): uniffi.monogram_mtproto.RequestPeerButtonDto =
        throw MtprotoException.Message("getRequestPeerButton requires native rebuild")

    @Throws(MtprotoException::class)
    fun getRequestPeerTargetFlags(handle: Long, botPeerId: Long, peerIds: List<Long>, needPremium: Boolean, needCreator: Boolean, needHasUsername: Boolean, needBotParticipant: Boolean): List<uniffi.monogram_mtproto.RequestPeerTargetDto> =
        throw MtprotoException.Message("getRequestPeerTargetFlags requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendBotRequestedPeer(handle: Long, chatId: Long, msgId: Int, buttonId: Int, peerIds: List<Long>): Unit =
        throw MtprotoException.Message("sendBotRequestedPeer requires native rebuild")

    @Throws(MtprotoException::class)
    fun allowBotSendMessage(handle: Long, botPeerId: Long): Boolean =
        throw MtprotoException.Message("allowBotSendMessage requires native rebuild")

    @Throws(MtprotoException::class)
    fun invokeWebViewCustomMethod(handle: Long, botPeerId: Long, customMethod: String, paramsJson: String): String =
        throw MtprotoException.Message("invokeWebViewCustomMethod requires native rebuild")

    @Throws(MtprotoException::class)
    fun prolongWebView(handle: Long, peerId: Long, botPeerId: Long, queryId: Long): Boolean =
        throw MtprotoException.Message("prolongWebView requires native rebuild")

    @Throws(MtprotoException::class)
    fun setOwnEmojiStatus(handle: Long, documentId: Long, until: Int): Boolean =
        throw MtprotoException.Message("setOwnEmojiStatus requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendPreparedInlineMessage(handle: Long, peerId: Long, botPeerId: Long, preparedId: String): Unit =
        throw MtprotoException.Message("sendPreparedInlineMessage requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSimilarChannels(handle: Long, chatId: Long): List<PeerRefDto> =
        throw MtprotoException.Message("getSimilarChannels requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBoostStatus(handle: Long, chatId: Long): BoostStatusDto =
        throw MtprotoException.Message("getBoostStatus requires native rebuild")

    @Throws(MtprotoException::class)
    fun getBoostsList(handle: Long, chatId: Long, offset: String, limit: Int): BoostListDto =
        throw MtprotoException.Message("getBoostsList requires native rebuild")

    @Throws(MtprotoException::class)
    fun applyBoost(handle: Long, chatId: Long, slots: List<Int>): List<MyBoostDto> =
        throw MtprotoException.Message("applyBoost requires native rebuild")

    @Throws(MtprotoException::class)
    fun getMyBoosts(handle: Long): List<MyBoostDto> =
        throw MtprotoException.Message("getMyBoosts requires native rebuild")

    @Throws(MtprotoException::class)
    fun launchPrepaidGiveaway(handle: Long, chatId: Long, giveawayId: Long, stars: Long, quantity: Int, months: Int, untilDate: Int, onlyNewSubscribers: Boolean, winnersAreVisible: Boolean, prizeDescription: String?): Unit =
        throw MtprotoException.Message("launchPrepaidGiveaway requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsGiveawayOptions(handle: Long): List<GiveawayOptionDto> =
        throw MtprotoException.Message("getStarsGiveawayOptions requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsStatus(handle: Long, chatId: Long): GroupStarsStatusDto =
        throw MtprotoException.Message("getStarsStatus requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsTransactions(handle: Long, chatId: Long, offset: String, limit: Int, inbound: Boolean): GroupStarsStatusDto =
        throw MtprotoException.Message("getStarsTransactions requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsRevenue(handle: Long, chatId: Long): StarsRevenueDto =
        throw MtprotoException.Message("getStarsRevenue requires native rebuild")

    @Throws(MtprotoException::class)
    fun getStarsWithdrawalUrl(handle: Long, chatId: Long, password: String): String =
        throw MtprotoException.Message("getStarsWithdrawalUrl requires native rebuild")

    @Throws(MtprotoException::class)
    fun getConnectedStarRefBots(handle: Long, chatId: Long): List<StarRefBotDto> =
        throw MtprotoException.Message("getConnectedStarRefBots requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSuggestedStarRefBots(handle: Long, chatId: Long): List<SuggestedStarRefDto> =
        throw MtprotoException.Message("getSuggestedStarRefBots requires native rebuild")

    @Throws(MtprotoException::class)
    fun connectStarRefBot(handle: Long, chatId: Long, botId: Long): List<StarRefBotDto> =
        throw MtprotoException.Message("connectStarRefBot requires native rebuild")

    @Throws(MtprotoException::class)
    fun editConnectedStarRefBot(handle: Long, chatId: Long, link: String, revoked: Boolean): List<StarRefBotDto> =
        throw MtprotoException.Message("editConnectedStarRefBot requires native rebuild")

    @Throws(MtprotoException::class)
    fun sendSuggestedPost(handle: Long, monoforumChatId: Long, message: String, priceStars: Long, scheduleDate: Int): Unit =
        throw MtprotoException.Message("sendSuggestedPost requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSuggestedPosts(handle: Long, monoforumChatId: Long, limit: Int): List<SuggestedPostDto> =
        throw MtprotoException.Message("getSuggestedPosts requires native rebuild")

    @Throws(MtprotoException::class)
    fun setSuggestedPostApproval(handle: Long, monoforumChatId: Long, messageId: Int, approved: Boolean, scheduleDate: Int, rejectComment: String?): Unit =
        throw MtprotoException.Message("setSuggestedPostApproval requires native rebuild")
    @Throws(MtprotoException::class)
    fun reportChat(handle: Long, chatId: Long, reason: String, message: String): Unit =
        throw MtprotoException.Message("report requires native rebuild")

    @Throws(MtprotoException::class)
    fun reportMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        option: ByteArray,
        message: String,
    ): ReportResultDto =
        throw MtprotoException.Message("report requires native rebuild")

    @Throws(MtprotoException::class)
    fun getSavedReactionTags(handle: Long): List<SavedTagDto> =
        throw MtprotoException.Message("saved tags require native rebuild")

    fun updateSavedReactionTag(
        handle: Long,
        emoticon: String,
        documentId: Long,
        title: String?,
    ): Unit = throw MtprotoException.Message("saved tags require native rebuild")

    @Throws(MtprotoException::class)
    fun searchSavedTagMessages(
        handle: Long,
        emoticon: String,
        documentId: Long,
        offsetId: Int,
    ): List<SavedTagMessageDto> =
        throw MtprotoException.Message("saved tags require native rebuild")

    @Throws(MtprotoException::class)
    fun getInviteText(handle: Long): String =
        throw MtprotoException.Message("invite text requires native rebuild")

    @Throws(MtprotoException::class)
    fun getFolderTags(handle: Long): FolderTagsDto =
        throw MtprotoException.Message("folder tags require native rebuild")

    @Throws(MtprotoException::class)
    fun setFolderTagsEnabled(handle: Long, enabled: Boolean): Unit =
        throw MtprotoException.Message("folder tags require native rebuild")

    @Throws(MtprotoException::class)
    fun setFolderColor(handle: Long, folderId: Int, color: Int?): Unit =
        throw MtprotoException.Message("folder tags require native rebuild")

    @Throws(MtprotoException::class)
    fun getSuggestedFolders(handle: Long): List<SuggestedFolderDto> =
        throw MtprotoException.Message("suggested folders require native rebuild")

    @Throws(MtprotoException::class)
    fun addSuggestedFolder(handle: Long, title: String): Unit =
        throw MtprotoException.Message("suggested folders require native rebuild")

    fun setChatWallpaper(
        handle: Long,
        chatId: Long,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        blur: Boolean,
        intensity: Int?,
    ): Unit = throw MtprotoException.Message("chat wallpaper requires native rebuild")

    fun pinChatInFolder(
        handle: Long,
        folderId: Int,
        chatId: Long,
        pinned: Boolean,
    ): Unit = throw MtprotoException.Message("folder pin requires native rebuild")

    fun setNotifyMute(
        handle: Long,
        chatId: Long,
        muteUntil: Int,
    ): Unit = throw MtprotoException.Message("notify mute requires native rebuild")

    fun sendQuotedReply(
        handle: Long,
        targetChatId: Long,
        sourceChatId: Long,
        sourceMessageId: Int,
        quoteText: String,
        text: String,
        randomId: Long,
    ): Unit = throw MtprotoException.Message("quoted reply requires native rebuild")

    @Throws(MtprotoException::class)
    fun getHistoryTtl(handle: Long, chatId: Long): Int =
        throw MtprotoException.Message("auto-delete requires native rebuild")

    fun updateFolderMembership(
        handle: Long,
        folderId: Int,
        chatId: Long,
        included: Boolean,
    ): Unit = throw MtprotoException.Message("folder membership requires native rebuild")

    @Throws(MtprotoException::class)
    fun getFolderFields(handle: Long, folderId: Int): FolderFieldsDto =
        throw MtprotoException.Message("folder fields require native rebuild")

    fun restoreFolderFields(
        handle: Long,
        folderId: Int,
        color: Int?,
        emoticon: String,
        titleNoanimate: Boolean,
    ): Unit = throw MtprotoException.Message("folder fields require native rebuild")

    object Stub : MtprotoNative by MtprotoNativeStub

    object UniFfi : MtprotoNative by MtprotoNativeUniFfi
}
