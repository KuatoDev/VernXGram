package org.monogram.mtproto

import java.io.File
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
import uniffi.monogram_mtproto.DialogsPageDto
import uniffi.monogram_mtproto.DiscussionDto
import uniffi.monogram_mtproto.FolderDto
import uniffi.monogram_mtproto.ForumTopicsPageDto
import uniffi.monogram_mtproto.GlobalMessageSearchDto
import uniffi.monogram_mtproto.GroupAdminRightsDto
import uniffi.monogram_mtproto.GroupBannedRightsDto
import uniffi.monogram_mtproto.GroupManagementStateDto
import uniffi.monogram_mtproto.InitConnectionInfo
import uniffi.monogram_mtproto.InlineBotResultsDto
import uniffi.monogram_mtproto.InstantViewDto
import uniffi.monogram_mtproto.InvitePreviewDto
import uniffi.monogram_mtproto.MessageDto
import uniffi.monogram_mtproto.MessagesPageDto
import uniffi.monogram_mtproto.MtprotoException
import uniffi.monogram_mtproto.NotifyExceptionDto
import uniffi.monogram_mtproto.NotifySettingsDto
import uniffi.monogram_mtproto.OutboxReadDto
import uniffi.monogram_mtproto.ParticipantRightsDto
import uniffi.monogram_mtproto.PollVotersDto
import uniffi.monogram_mtproto.ProfileDto
import uniffi.monogram_mtproto.ReactionChoiceDto
import uniffi.monogram_mtproto.ReactionPeersDto
import uniffi.monogram_mtproto.ReadParticipantsDto
import uniffi.monogram_mtproto.ReadReceiptConfigDto
import uniffi.monogram_mtproto.ResolvedPeerDto
import uniffi.monogram_mtproto.RichMessagePolicyDto
import uniffi.monogram_mtproto.SavedGifDto
import uniffi.monogram_mtproto.StickerCatalogDto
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
import uniffi.monogram_mtproto.acceptLoginToken as nativeAcceptLoginToken
import uniffi.monogram_mtproto.acknowledgeUpdateBatch as nativeAcknowledgeUpdateBatch
import uniffi.monogram_mtproto.addGroupMember as nativeAddGroupMember
import uniffi.monogram_mtproto.addContact as nativeAddContact
import uniffi.monogram_mtproto.animatedEmojiMax as nativeAnimatedEmojiMax
import uniffi.monogram_mtproto.apiLayer as nativeApiLayer
import uniffi.monogram_mtproto.appendTodoItems as nativeAppendTodoItems
import uniffi.monogram_mtproto.archiveChat as nativeArchiveChat
import uniffi.monogram_mtproto.canManageInvites as nativeCanManageInvites
import uniffi.monogram_mtproto.blockUser as nativeBlockUser
import uniffi.monogram_mtproto.canPinMessages as nativeCanPinMessages
import uniffi.monogram_mtproto.checkChatInvite as nativeCheckChatInvite
import uniffi.monogram_mtproto.checkPassword as nativeCheckPassword
import uniffi.monogram_mtproto.checkSharedFolderInvite as nativeCheckSharedFolderInvite
import uniffi.monogram_mtproto.clearActiveDialog as nativeClearActiveDialog
import uniffi.monogram_mtproto.clearHistory as nativeClearHistory
import uniffi.monogram_mtproto.clearProxy as nativeClearProxy
import uniffi.monogram_mtproto.clientApiId as nativeClientApiId
import uniffi.monogram_mtproto.clientExists as nativeClientExists
import uniffi.monogram_mtproto.clientUsesTestDc as nativeClientUsesTestDc
import uniffi.monogram_mtproto.composeTextWithAi as nativeComposeTextWithAi
import uniffi.monogram_mtproto.connect as nativeConnect
import uniffi.monogram_mtproto.contactsSearch as nativeContactsSearch
import uniffi.monogram_mtproto.createAiTextTone as nativeCreateAiTextTone
import uniffi.monogram_mtproto.createChannel as nativeCreateChannel
import uniffi.monogram_mtproto.createEncryptedClient as nativeCreateEncryptedClient
import uniffi.monogram_mtproto.createGroup as nativeCreateGroup
import uniffi.monogram_mtproto.createForumTopic as nativeCreateForumTopic
import uniffi.monogram_mtproto.customEmojiIsFree as nativeCustomEmojiIsFree
import uniffi.monogram_mtproto.decodeRichDraftMarkdown as nativeDecodeRichDraftMarkdown
import uniffi.monogram_mtproto.decryptPushPayload as nativeDecryptPushPayload
import uniffi.monogram_mtproto.deleteAiTextTone as nativeDeleteAiTextTone
import uniffi.monogram_mtproto.deleteDialog as nativeDeleteDialog
import uniffi.monogram_mtproto.deleteFolder as nativeDeleteFolder
import uniffi.monogram_mtproto.deleteForumTopic as nativeDeleteForumTopic
import uniffi.monogram_mtproto.deleteMessage as nativeDeleteMessage
import uniffi.monogram_mtproto.deleteSharedFolderInvite as nativeDeleteSharedFolderInvite
import uniffi.monogram_mtproto.destroyClient as nativeDestroyClient
import uniffi.monogram_mtproto.downloadCustomEmoji as nativeDownloadCustomEmoji
import uniffi.monogram_mtproto.downloadMessageMedia as nativeDownloadMessageMedia
import uniffi.monogram_mtproto.downloadMessageThumb as nativeDownloadMessageThumb
import uniffi.monogram_mtproto.drainUpdates as nativeDrainUpdates
import uniffi.monogram_mtproto.editForumTopic as nativeEditForumTopic
import uniffi.monogram_mtproto.editForumTopicHidden as nativeEditForumTopicHidden
import uniffi.monogram_mtproto.editSharedFolderInvite as nativeEditSharedFolderInvite
import uniffi.monogram_mtproto.editTextMessage as nativeEditTextMessage
import uniffi.monogram_mtproto.exportSharedFolderInvite as nativeExportSharedFolderInvite
import uniffi.monogram_mtproto.editRichMessage as nativeEditRichMessage
import uniffi.monogram_mtproto.fetchEditableRichDocument as nativeFetchEditableRichDocument
import uniffi.monogram_mtproto.forwardMessages as nativeForwardMessages
import uniffi.monogram_mtproto.getAiTextTone as nativeGetAiTextTone
import uniffi.monogram_mtproto.getAiTextToneExample as nativeGetAiTextToneExample
import uniffi.monogram_mtproto.getAiTextTones as nativeGetAiTextTones
import uniffi.monogram_mtproto.getAllStickers as nativeGetAllStickers
import uniffi.monogram_mtproto.getArchiveSettings as nativeGetArchiveSettings
import uniffi.monogram_mtproto.getBlockedPeers as nativeGetBlockedPeers
import uniffi.monogram_mtproto.getBotCallbackAnswer as nativeGetBotCallbackAnswer
import uniffi.monogram_mtproto.getChats as nativeGetChats
import uniffi.monogram_mtproto.getChatsPage as nativeGetChatsPage
import uniffi.monogram_mtproto.getCommonChats as nativeGetCommonChats
import uniffi.monogram_mtproto.getDefaultReaction as nativeGetDefaultReaction
import uniffi.monogram_mtproto.getDeviceSessions as nativeGetDeviceSessions
import uniffi.monogram_mtproto.getDiscussionMessage as nativeGetDiscussionMessage
import uniffi.monogram_mtproto.getEmojiStickers as nativeGetEmojiStickers
import uniffi.monogram_mtproto.getFilteredMessageReactionsPage as nativeGetFilteredMessageReactionsPage
import uniffi.monogram_mtproto.getFolderDialogs as nativeGetFolderDialogs
import uniffi.monogram_mtproto.getFolders as nativeGetFolders
import uniffi.monogram_mtproto.getForumTopics as nativeGetForumTopics
import uniffi.monogram_mtproto.getForumTopicNotifications as nativeGetForumTopicNotifications
import uniffi.monogram_mtproto.getForumTopicsById as nativeGetForumTopicsById
import uniffi.monogram_mtproto.getGroupAdminTags as nativeGetGroupAdminTags
import uniffi.monogram_mtproto.getGroupManagementState as nativeGetGroupManagementState
import uniffi.monogram_mtproto.getHistory as nativeGetHistory
import uniffi.monogram_mtproto.getHistoryPage as nativeGetHistoryPage
import uniffi.monogram_mtproto.getInlineBotResults as nativeGetInlineBotResults
import uniffi.monogram_mtproto.getMessageReactionsList as nativeGetMessageReactionsList
import uniffi.monogram_mtproto.getMessageReadParticipants as nativeGetMessageReadParticipants
import uniffi.monogram_mtproto.getNotifyExceptions as nativeGetNotifyExceptions
import uniffi.monogram_mtproto.getNotifySettings as nativeGetNotifySettings
import uniffi.monogram_mtproto.getOutboxReadDate as nativeGetOutboxReadDate
import uniffi.monogram_mtproto.getParticipantRights as nativeGetParticipantRights
import uniffi.monogram_mtproto.getParticipants as nativeGetParticipants
import uniffi.monogram_mtproto.getPinnedMessages as nativeGetPinnedMessages
import uniffi.monogram_mtproto.getPollVotes as nativeGetPollVotes
import uniffi.monogram_mtproto.getProfile as nativeGetProfile
import uniffi.monogram_mtproto.getReadReceiptConfig as nativeGetReadReceiptConfig
import uniffi.monogram_mtproto.getRecentReactions as nativeGetRecentReactions
import uniffi.monogram_mtproto.getReplies as nativeGetReplies
import uniffi.monogram_mtproto.getRichMessagePolicy as nativeGetRichMessagePolicy
import uniffi.monogram_mtproto.getSavedGifs as nativeGetSavedGifs
import uniffi.monogram_mtproto.getSearchCounters as nativeGetSearchCounters
import uniffi.monogram_mtproto.getSharedFolderInvites as nativeGetSharedFolderInvites
import uniffi.monogram_mtproto.getSharedFolderLeaveSuggestions as nativeGetSharedFolderLeaveSuggestions
import uniffi.monogram_mtproto.getSharedFolderRights as nativeGetSharedFolderRights
import uniffi.monogram_mtproto.getSharedFolderUpdates as nativeGetSharedFolderUpdates
import uniffi.monogram_mtproto.getStandardReactions as nativeGetStandardReactions
import uniffi.monogram_mtproto.getStickerPack as nativeGetStickerPack
import uniffi.monogram_mtproto.getStickerSet as nativeGetStickerSet
import uniffi.monogram_mtproto.getStickers as nativeGetStickers
import uniffi.monogram_mtproto.getTextToolsAvailability as nativeGetTextToolsAvailability
import uniffi.monogram_mtproto.getTextToolsConfig as nativeGetTextToolsConfig
import uniffi.monogram_mtproto.getUnreadMentions as nativeGetUnreadMentions
import uniffi.monogram_mtproto.getUnreadReactions as nativeGetUnreadReactions
import uniffi.monogram_mtproto.getUpdatesState as nativeGetUpdatesState
import uniffi.monogram_mtproto.getWebPage as nativeGetWebPage
import uniffi.monogram_mtproto.getWebPagePreview as nativeGetWebPagePreview
import uniffi.monogram_mtproto.inviteChannelMembers as nativeInviteChannelMembers
import uniffi.monogram_mtproto.hideSharedFolderUpdates as nativeHideSharedFolderUpdates
import uniffi.monogram_mtproto.isAuthorized as nativeIsAuthorized
import uniffi.monogram_mtproto.joinChat as nativeJoinChat
import uniffi.monogram_mtproto.joinSharedFolderInvite as nativeJoinSharedFolderInvite
import uniffi.monogram_mtproto.joinSharedFolderUpdates as nativeJoinSharedFolderUpdates
import uniffi.monogram_mtproto.leaveChat as nativeLeaveChat
import uniffi.monogram_mtproto.leaveSharedFolder as nativeLeaveSharedFolder
import uniffi.monogram_mtproto.libraryVersion as nativeLibraryVersion
import uniffi.monogram_mtproto.loadMoreChats as nativeLoadMoreChats
import uniffi.monogram_mtproto.loadMoreChatsPage as nativeLoadMoreChatsPage
import uniffi.monogram_mtproto.logout as nativeLogout
import uniffi.monogram_mtproto.markDialogUnread as nativeMarkDialogUnread
import uniffi.monogram_mtproto.peekMessageInlineThumb as nativePeekMessageInlineThumb
import uniffi.monogram_mtproto.peekPeerInlineThumb as nativePeekPeerInlineThumb
import uniffi.monogram_mtproto.pendingUpdateBatches as nativePendingUpdateBatches
import uniffi.monogram_mtproto.deleteChatInvite as nativeDeleteChatInvite
import uniffi.monogram_mtproto.editChatInvite as nativeEditChatInvite
import uniffi.monogram_mtproto.exportChatInvite as nativeExportChatInvite
import uniffi.monogram_mtproto.getChatInviteImporters as nativeGetChatInviteImporters
import uniffi.monogram_mtproto.getChatInvites as nativeGetChatInvites
import uniffi.monogram_mtproto.joinChatInvite as nativeJoinChatInvite
import uniffi.monogram_mtproto.pinForumTopic as nativePinForumTopic
import uniffi.monogram_mtproto.pinChat as nativePinChat
import uniffi.monogram_mtproto.pinMessage as nativePinMessage
import uniffi.monogram_mtproto.resolveAllChatJoinRequests as nativeResolveAllChatJoinRequests
import uniffi.monogram_mtproto.resolveChatJoinRequest as nativeResolveChatJoinRequest
import uniffi.monogram_mtproto.pingProxy as nativePingProxy
import uniffi.monogram_mtproto.readDiscussion as nativeReadDiscussion
import uniffi.monogram_mtproto.readHistory as nativeReadHistory
import uniffi.monogram_mtproto.readMentions as nativeReadMentions
import uniffi.monogram_mtproto.readMessageContents as nativeReadMessageContents
import uniffi.monogram_mtproto.readReactions as nativeReadReactions
import uniffi.monogram_mtproto.registerDevice as nativeRegisterDevice
import uniffi.monogram_mtproto.removeGroupMember as nativeRemoveGroupMember
import uniffi.monogram_mtproto.replaceUploadedMedia as nativeReplaceUploadedMedia
import uniffi.monogram_mtproto.requestBackgroundUpdateDifference as nativeRequestBackgroundUpdateDifference
import uniffi.monogram_mtproto.resendAuthCode as nativeResendAuthCode
import uniffi.monogram_mtproto.reorderPinnedForumTopics as nativeReorderPinnedForumTopics
import uniffi.monogram_mtproto.resetNotifySettings as nativeResetNotifySettings
import uniffi.monogram_mtproto.resolveUsername as nativeResolveUsername
import uniffi.monogram_mtproto.revokeDeviceSession as nativeRevokeDeviceSession
import uniffi.monogram_mtproto.saveAiTextTone as nativeSaveAiTextTone
import uniffi.monogram_mtproto.saveRichCloudDraft as nativeSaveRichCloudDraft
import uniffi.monogram_mtproto.searchGifs as nativeSearchGifs
import uniffi.monogram_mtproto.searchGlobal as nativeSearchGlobal
import uniffi.monogram_mtproto.searchGlobalFiltered as nativeSearchGlobalFiltered
import uniffi.monogram_mtproto.searchMessages as nativeSearchMessages
import uniffi.monogram_mtproto.searchMessagesFiltered as nativeSearchMessagesFiltered
import uniffi.monogram_mtproto.searchMessagesPage as nativeSearchMessagesPage
import uniffi.monogram_mtproto.searchMessagesPageInTopic as nativeSearchMessagesPageInTopic
import uniffi.monogram_mtproto.sendAuthCode as nativeSendAuthCode
import uniffi.monogram_mtproto.sendInlineBotResult as nativeSendInlineBotResult
import uniffi.monogram_mtproto.sendLocation as nativeSendLocation
import uniffi.monogram_mtproto.sendPhotoMessage as nativeSendPhotoMessage
import uniffi.monogram_mtproto.sendPollVote as nativeSendPollVote
import uniffi.monogram_mtproto.sendReaction as nativeSendReaction
import uniffi.monogram_mtproto.sendRichMessage as nativeSendRichMessage
import uniffi.monogram_mtproto.sendSavedGif as nativeSendSavedGif
import uniffi.monogram_mtproto.sendSticker as nativeSendSticker
import uniffi.monogram_mtproto.sendTextMessage as nativeSendTextMessage
import uniffi.monogram_mtproto.sendUploadedAlbum as nativeSendUploadedAlbum
import uniffi.monogram_mtproto.sendUploadedAlbumWithOptions as nativeSendUploadedAlbumWithOptions
import uniffi.monogram_mtproto.sendUploadedMedia as nativeSendUploadedMedia
import uniffi.monogram_mtproto.sendUploadedMediaWithOptions as nativeSendUploadedMediaWithOptions
import uniffi.monogram_mtproto.setArchiveSettings as nativeSetArchiveSettings
import uniffi.monogram_mtproto.setChannelAdmin as nativeSetChannelAdmin
import uniffi.monogram_mtproto.setChannelRestrictions as nativeSetChannelRestrictions
import uniffi.monogram_mtproto.setClientTestDc as nativeSetClientTestDc
import uniffi.monogram_mtproto.setContactJoinedSilent as nativeSetContactJoinedSilent
import uniffi.monogram_mtproto.setDefaultRestrictions as nativeSetDefaultRestrictions
import uniffi.monogram_mtproto.setForumEnabled as nativeSetForumEnabled
import uniffi.monogram_mtproto.setGroupAbout as nativeSetGroupAbout
import uniffi.monogram_mtproto.setGroupAdmin as nativeSetGroupAdmin
import uniffi.monogram_mtproto.setGroupPhoto as nativeSetGroupPhoto
import uniffi.monogram_mtproto.setGroupTitle as nativeSetGroupTitle
import uniffi.monogram_mtproto.setGroupUsername as nativeSetGroupUsername
import uniffi.monogram_mtproto.setForumTopicMute as nativeSetForumTopicMute
import uniffi.monogram_mtproto.setForumTopicNotifications as nativeSetForumTopicNotifications
import uniffi.monogram_mtproto.setChatActivity as nativeSetChatActivity
import uniffi.monogram_mtproto.setDefaultEmojiReaction as nativeSetDefaultEmojiReaction
import uniffi.monogram_mtproto.setInitConnectionInfo as nativeSetInitConnectionInfo
import uniffi.monogram_mtproto.setProxy as nativeSetProxy
import uniffi.monogram_mtproto.setTransportMode as nativeSetTransportMode
import uniffi.monogram_mtproto.setTyping as nativeSetTyping
import uniffi.monogram_mtproto.setVisibleUpdateDialog as nativeSetVisibleUpdateDialog
import uniffi.monogram_mtproto.signIn as nativeSignIn
import uniffi.monogram_mtproto.startUpdates as nativeStartUpdates
import uniffi.monogram_mtproto.summarizeMessageText as nativeSummarizeMessageText
import uniffi.monogram_mtproto.suspendSettledBackgroundUpdates as nativeSuspendSettledBackgroundUpdates
import uniffi.monogram_mtproto.togglePeerTextTranslations as nativeTogglePeerTextTranslations
import uniffi.monogram_mtproto.toggleTodoCompleted as nativeToggleTodoCompleted
import uniffi.monogram_mtproto.transferGroupOwnership as nativeTransferGroupOwnership
import uniffi.monogram_mtproto.translateMessageTexts as nativeTranslateMessageTexts
import uniffi.monogram_mtproto.translateTexts as nativeTranslateTexts
import uniffi.monogram_mtproto.unblockUser as nativeUnblockUser
import uniffi.monogram_mtproto.uniffiEnsureInitialized
import uniffi.monogram_mtproto.unregisterDevice as nativeUnregisterDevice
import uniffi.monogram_mtproto.updateAiTextTone as nativeUpdateAiTextTone
import uniffi.monogram_mtproto.updateFolder as nativeUpdateFolder
import uniffi.monogram_mtproto.updateFolderOrder as nativeUpdateFolderOrder
import uniffi.monogram_mtproto.updateLazySyncConfig as nativeUpdateLazySyncConfig
import uniffi.monogram_mtproto.updateNotifySettings as nativeUpdateNotifySettings
import uniffi.monogram_mtproto.updateSelfBio as nativeUpdateSelfBio
import uniffi.monogram_mtproto.updateSelfName as nativeUpdateSelfName
import uniffi.monogram_mtproto.updateSelfUsername as nativeUpdateSelfUsername
import uniffi.monogram_mtproto.updateStatus as nativeUpdateStatus
import uniffi.monogram_mtproto.uploadSelfPhoto as nativeUploadSelfPhoto

object MtprotoNativeUniFfi : MtprotoNative {
    override fun getDeviceSessions(handle: Long) = nativeGetDeviceSessions(handle.toULong())

    override fun acceptLoginToken(
        handle: Long,
        token: ByteArray,
    ) = nativeAcceptLoginToken(handle.toULong(), token)

    override fun revokeDeviceSession(
        handle: Long,
        hash: Long,
    ) = nativeRevokeDeviceSession(handle.toULong(), hash)

    override fun passkeysEnabled(handle: Long) = uniffi.monogram_mtproto.passkeysEnabled(handle.toULong())

    override fun initPasskeyLogin(handle: Long) = uniffi.monogram_mtproto.initPasskeyLogin(handle.toULong())

    override fun finishPasskeyLogin(
        handle: Long,
        credential: uniffi.monogram_mtproto.PasskeyCredentialDto,
        dcId: Int,
        authKeyId: Long,
    ) = uniffi.monogram_mtproto.finishPasskeyLogin(handle.toULong(), credential, dcId, authKeyId)

    override fun initPasskeyRegistration(handle: Long) = uniffi.monogram_mtproto.initPasskeyRegistration(handle.toULong())

    override fun registerPasskey(
        handle: Long,
        credential: uniffi.monogram_mtproto.PasskeyCredentialDto,
    ) = uniffi.monogram_mtproto.registerPasskey(handle.toULong(), credential)

    override fun getPasskeys(handle: Long) = uniffi.monogram_mtproto.getPasskeys(handle.toULong())

    override fun deletePasskey(
        handle: Long,
        id: String,
    ) = uniffi.monogram_mtproto.deletePasskey(handle.toULong(), id)

    override fun exportLoginToken(handle: Long) = uniffi.monogram_mtproto.exportLoginToken(handle.toULong())

    override fun pollLoginToken(handle: Long) = uniffi.monogram_mtproto.pollLoginToken(handle.toULong())

    override fun downloadMessageMediaChecked(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
        expectedCacheKey: String,
        kind: String,
        offset: Long?,
    ): String =
        uniffi.monogram_mtproto.downloadMessageMediaChecked(
            handle.toULong(),
            chatId,
            messageId,
            destPath,
            expectedCacheKey,
            kind,
            offset,
        )

    override fun downloadMessageMediaChunk(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
        offset: Long,
    ): String =
        uniffi.monogram_mtproto.downloadMessageMediaChunk(
            handle.toULong(),
            chatId,
            messageId,
            destPath,
            offset,
        )

    override fun createRequestControl(): Long = uniffi.monogram_mtproto.createRequestControl().toLong()

    override fun bindRequestControl(id: Long): Long = uniffi.monogram_mtproto.bindRequestControl(id.toULong()).toLong()

    override fun cancelRequestControl(id: Long) = uniffi.monogram_mtproto.cancelRequestControl(id.toULong())

    override fun promoteRequestControl(
        id: Long,
        dispatchClass: Int,
    ) = uniffi.monogram_mtproto.promoteRequestControl(id.toULong(), dispatchClass)

    override fun releaseRequestControl(id: Long) = uniffi.monogram_mtproto.releaseRequestControl(id.toULong())

    override fun setDispatchClass(classId: Int) = uniffi.monogram_mtproto.setDispatchClass(classId)

    override fun setDownloadConcurrency(
        lanes: Int,
        parts: Int,
    ) = uniffi.monogram_mtproto.setDownloadConcurrency(lanes, parts)

    override fun downloadConcurrency(): List<Int> = uniffi.monogram_mtproto.downloadConcurrency()

    override fun setFilePartKib(kib: Int) = uniffi.monogram_mtproto.setFilePartKib(kib)

    override fun setDownloadChunkKib(kib: Int) = uniffi.monogram_mtproto.setDownloadChunkKib(kib)

    override fun downloadChunkKib(): Int = uniffi.monogram_mtproto.downloadChunkKib()

    override fun setDownloadProgressListener(listener: ((String, Long, Long) -> Unit)?) {
        val cb = listener ?: return
        uniffi.monogram_mtproto.setDownloadProgressListener(
            object : uniffi.monogram_mtproto.DownloadProgressListener {
                override fun onProgress(
                    path: String,
                    downloaded: Long,
                    total: Long,
                ) {
                    cb(path, downloaded, total)
                }
            },
        )
    }

    init {
        uniffiEnsureInitialized()
    }

    override fun setTransportMode(mode: String) = nativeSetTransportMode(mode)

    override fun setProxy(
        kind: String,
        host: String,
        port: Int,
        username: String?,
        password: String?,
        secret: ByteArray,
    ) = nativeSetProxy(kind, host, port.toUShort(), username, password, secret)

    override fun pingProxy(
        kind: String,
        host: String,
        port: Int,
        username: String?,
        password: String?,
        secret: ByteArray,
    ): Long = nativePingProxy(kind, host, port.toUShort(), username, password, secret)

    override fun clearProxy() = nativeClearProxy()

    override fun libraryVersion(): String = nativeLibraryVersion()

    override fun apiLayer(): Int = nativeApiLayer().toInt()

    override fun setInitConnectionInfo(
        deviceModel: String,
        systemVersion: String,
        appVersion: String,
        systemLangCode: String,
        langPack: String,
        langCode: String,
    ) = nativeSetInitConnectionInfo(
        InitConnectionInfo(
            deviceModel = deviceModel,
            systemVersion = systemVersion,
            appVersion = appVersion,
            systemLangCode = systemLangCode,
            langPack = langPack,
            langCode = langCode,
        ),
    )

    override fun perfSetEnabled(enabled: Boolean) = uniffi.monogram_mtproto.perfSetEnabled(enabled)

    override fun perfSnapshot(reset: Boolean): String = uniffi.monogram_mtproto.perfSnapshot(reset)

    override fun createClient(
        apiId: Int,
        apiHash: String,
        sessionPath: String,
    ): Long {
        val key =
            try {
                SessionKeyStore.loadOrCreate(sessionPath)
            } catch (_: Exception) {
                throw MtprotoException.Message("session key unavailable")
            }
        return try {
            nativeCreateEncryptedClient(
                apiId,
                apiHash,
                File(sessionPath).canonicalPath,
                key,
            ).toLong()
        } finally {
            key.fill(0)
        }
    }

    override fun setTestDc(
        handle: Long,
        enabled: Boolean,
    ) {
        nativeSetClientTestDc(handle.toULong(), enabled)
    }

    override fun usesTestDc(handle: Long): Boolean = nativeClientUsesTestDc(handle.toULong())

    override fun isAuthorized(handle: Long): Boolean = nativeIsAuthorized(handle.toULong())

    override fun connect(handle: Long) {
        nativeConnect(handle.toULong())
    }

    override fun destroyClient(handle: Long) {
        nativeDestroyClient(handle.toULong())
    }

    override fun clientExists(handle: Long): Boolean = nativeClientExists(handle.toULong())

    override fun clientApiId(handle: Long): Int = nativeClientApiId(handle.toULong())

    override fun sendAuthCode(
        handle: Long,
        phone: String,
    ): AuthCodeSent = nativeSendAuthCode(handle.toULong(), phone)

    override fun resendAuthCode(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
    ): AuthCodeSent = nativeResendAuthCode(handle.toULong(), phone, phoneCodeHash)

    override fun signIn(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ): AuthSignedIn = nativeSignIn(handle.toULong(), phone, phoneCodeHash, phoneCode)

    override fun checkPassword(
        handle: Long,
        password: String,
    ): AuthSignedIn = nativeCheckPassword(handle.toULong(), password)

    override fun logout(handle: Long) {
        nativeLogout(handle.toULong())
    }

    override fun getChats(handle: Long): List<ChatDto> = nativeGetChats(handle.toULong())

    override fun getChatsPage(handle: Long): DialogsPageDto = nativeGetChatsPage(handle.toULong())

    override fun getWallpapers(
        handle: Long,
        hash: Long,
    ) = uniffi.monogram_mtproto.getWallpapers(handle.toULong(), hash)

    override fun getCallConfig(handle: Long) =
        uniffi.monogram_mtproto.getCallConfig(handle.toULong())

    override fun requestCall(
        handle: Long,
        userId: Long,
        video: Boolean,
        randomId: Int,
        gAHash: ByteArray,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ) = uniffi.monogram_mtproto.requestCall(
        handle.toULong(),
        userId,
        video,
        randomId,
        gAHash,
        protocol,
    )

    override fun acceptCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        gB: ByteArray,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ) = uniffi.monogram_mtproto.acceptCall(handle.toULong(), callId, accessHash, gB, protocol)

    override fun confirmCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        gA: ByteArray,
        keyFingerprint: Long,
        protocol: uniffi.monogram_mtproto.CallProtocolDto,
    ) = uniffi.monogram_mtproto.confirmCall(
        handle.toULong(),
        callId,
        accessHash,
        gA,
        keyFingerprint,
        protocol,
    )

    override fun receivedCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
    ) = uniffi.monogram_mtproto.receivedCall(handle.toULong(), callId, accessHash)

    override fun discardCall(
        handle: Long,
        callId: Long,
        accessHash: Long,
        video: Boolean,
        duration: Int,
        reason: String,
        connectionId: Long,
    ) = uniffi.monogram_mtproto.discardCall(
        handle.toULong(),
        callId,
        accessHash,
        video,
        duration,
        reason,
        connectionId,
    )

    override fun sendCallSignalingData(
        handle: Long,
        callId: Long,
        accessHash: Long,
        data: ByteArray,
    ) = uniffi.monogram_mtproto.sendCallSignalingData(handle.toULong(), callId, accessHash, data)

    override fun setCallRating(
        handle: Long,
        callId: Long,
        accessHash: Long,
        userInitiative: Boolean,
        rating: Int,
        comment: String,
    ) = uniffi.monogram_mtproto.setCallRating(
        handle.toULong(),
        callId,
        accessHash,
        userInitiative,
        rating,
        comment,
    )

    override fun saveCallDebug(
        handle: Long,
        callId: Long,
        accessHash: Long,
        debugJson: String,
    ) = uniffi.monogram_mtproto.saveCallDebug(handle.toULong(), callId, accessHash, debugJson)

    override fun getDhConfig(handle: Long, version: Int) =
        uniffi.monogram_mtproto.getDhConfig(handle.toULong(), version)

    override fun createCallDh(g: Int, p: ByteArray, serverRandom: ByteArray) =
        uniffi.monogram_mtproto.createCallDh(g, p, serverRandom)

    override fun deriveCallKey(
        sessionId: Long,
        peerPublic: ByteArray,
        expectedPublicHash: ByteArray?,
    ) = uniffi.monogram_mtproto.deriveCallKey(sessionId.toULong(), peerPublic, expectedPublicHash)

    override fun destroyCallDh(sessionId: Long) =
        uniffi.monogram_mtproto.destroyCallDh(sessionId.toULong())


    override fun downloadWallpaper(
        handle: Long,
        id: Long,
        accessHash: Long,
        destPath: String,
    ) = uniffi.monogram_mtproto.downloadWallpaper(handle.toULong(), id, accessHash, destPath)

    override fun getWebPage(
        handle: Long,
        url: String,
        hash: Int,
    ): InstantViewDto = nativeGetWebPage(handle.toULong(), url, hash)

    override fun getWebPagePreview(
        handle: Long,
        message: String,
    ): InstantViewDto = nativeGetWebPagePreview(handle.toULong(), message)

    override fun getFolders(handle: Long): List<FolderDto> = nativeGetFolders(handle.toULong())

    override fun getFolderDialogs(
        handle: Long,
        ids: List<Long>,
    ): List<ChatDto> = nativeGetFolderDialogs(handle.toULong(), ids)

    override fun updateFolder(
        handle: Long,
        folder: FolderDto,
    ) = nativeUpdateFolder(handle.toULong(), folder)

    override fun deleteFolder(
        handle: Long,
        id: Int,
    ) = nativeDeleteFolder(handle.toULong(), id)

    override fun updateFolderOrder(
        handle: Long,
        order: List<Int>,
    ) = nativeUpdateFolderOrder(handle.toULong(), order)

    override fun exportSharedFolderInvite(
        handle: Long,
        filterId: Int,
        title: String,
        chatIds: List<Long>,
    ) = nativeExportSharedFolderInvite(handle.toULong(), filterId, title, chatIds)

    override fun editSharedFolderInvite(
        handle: Long,
        filterId: Int,
        slug: String,
        title: String?,
        chatIds: List<Long>?,
    ) = nativeEditSharedFolderInvite(handle.toULong(), filterId, slug, title, chatIds)

    override fun deleteSharedFolderInvite(
        handle: Long,
        filterId: Int,
        slug: String,
    ) = nativeDeleteSharedFolderInvite(handle.toULong(), filterId, slug)

    override fun getSharedFolderInvites(
        handle: Long,
        filterId: Int,
    ) = nativeGetSharedFolderInvites(handle.toULong(), filterId)

    override fun checkSharedFolderInvite(
        handle: Long,
        slug: String,
    ) = nativeCheckSharedFolderInvite(handle.toULong(), slug)

    override fun joinSharedFolderInvite(
        handle: Long,
        slug: String,
        chatIds: List<Long>,
    ) = nativeJoinSharedFolderInvite(handle.toULong(), slug, chatIds)

    override fun getSharedFolderUpdates(
        handle: Long,
        filterId: Int,
    ) = nativeGetSharedFolderUpdates(handle.toULong(), filterId)

    override fun joinSharedFolderUpdates(
        handle: Long,
        filterId: Int,
        chatIds: List<Long>,
    ) = nativeJoinSharedFolderUpdates(handle.toULong(), filterId, chatIds)

    override fun hideSharedFolderUpdates(
        handle: Long,
        filterId: Int,
    ) = nativeHideSharedFolderUpdates(handle.toULong(), filterId)

    override fun getSharedFolderLeaveSuggestions(
        handle: Long,
        filterId: Int,
    ) = nativeGetSharedFolderLeaveSuggestions(handle.toULong(), filterId)

    override fun leaveSharedFolder(
        handle: Long,
        filterId: Int,
        chatIds: List<Long>,
    ) = nativeLeaveSharedFolder(handle.toULong(), filterId, chatIds)

    override fun getSharedFolderRights(
        handle: Long,
        filterId: Int,
    ) = nativeGetSharedFolderRights(handle.toULong(), filterId)

    override fun archiveChat(
        handle: Long,
        chatId: Long,
        archived: Boolean,
    ) = nativeArchiveChat(handle.toULong(), chatId, archived)

    override fun getArchiveSettings(handle: Long): ArchiveSettingsDto =
        nativeGetArchiveSettings(handle.toULong())

    override fun setArchiveSettings(
        handle: Long,
        settings: ArchiveSettingsDto,
    ): ArchiveSettingsDto = nativeSetArchiveSettings(handle.toULong(), settings)

    override fun getHistory(
        handle: Long,
        chatId: Long,
        limit: Int,
    ): List<MessageDto> = nativeGetHistory(handle.toULong(), chatId, limit)

    override fun getMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): MessageDto? = uniffi.monogram_mtproto.getMessage(handle.toULong(), chatId, messageId)

    override fun getHistoryPage(
        handle: Long,
        chatId: Long,
        limit: Int,
        offsetId: Int,
        offsetDate: Int,
        addOffset: Int,
    ) = nativeGetHistoryPage(handle.toULong(), chatId, limit, offsetId, offsetDate, addOffset)

    override fun getReplies(
        handle: Long,
        chatId: Long,
        msgId: Int,
        limit: Int,
        offsetId: Int,
        addOffset: Int,
    ): List<MessageDto> = nativeGetReplies(handle.toULong(), chatId, msgId, limit, offsetId, addOffset)

    override fun getNewerHistoryPage(
        handle: Long,
        chatId: Long,
        limit: Int,
        offsetId: Int,
    ) = uniffi.monogram_mtproto.getNewerHistoryPage(handle.toULong(), chatId, limit, offsetId)

    override fun getNewerRepliesPage(
        handle: Long,
        chatId: Long,
        msgId: Int,
        limit: Int,
        offsetId: Int,
    ) = uniffi.monogram_mtproto.getNewerRepliesPage(handle.toULong(), chatId, msgId, limit, offsetId)

    override fun getForumTopics(
        handle: Long,
        chatId: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetTopic: Int,
        limit: Int,
    ): ForumTopicsPageDto = nativeGetForumTopics(handle.toULong(), chatId, offsetDate, offsetId, offsetTopic, limit)

    override fun getForumTopicsById(
        handle: Long,
        chatId: Long,
        topicIds: List<Int>,
    ): ForumTopicsPageDto = nativeGetForumTopicsById(handle.toULong(), chatId, topicIds)

    override fun editForumTopicHidden(
        handle: Long,
        chatId: Long,
        topicId: Int,
        hidden: Boolean,
    ) {
        nativeEditForumTopicHidden(handle.toULong(), chatId, topicId, hidden)
    }

    override fun createForumTopic(
        handle: Long,
        chatId: Long,
        title: String,
        randomId: Long,
        iconColor: Int?,
        iconEmojiId: Long?,
    ) {
        nativeCreateForumTopic(handle.toULong(), chatId, title, randomId, iconColor, iconEmojiId)
    }

    override fun editForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        title: String?,
        iconEmojiId: Long?,
    ) {
        nativeEditForumTopic(handle.toULong(), chatId, topicId, title, iconEmojiId)
    }

    override fun pinForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        pinned: Boolean,
    ) {
        nativePinForumTopic(handle.toULong(), chatId, topicId, pinned)
    }

    override fun reorderPinnedForumTopics(
        handle: Long,
        chatId: Long,
        order: List<Int>,
        force: Boolean,
    ) {
        nativeReorderPinnedForumTopics(handle.toULong(), chatId, order, force)
    }

    override fun deleteForumTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
    ) {
        nativeDeleteForumTopic(handle.toULong(), chatId, topicId)
    }

    override fun getForumTopicNotifications(
        handle: Long,
        chatId: Long,
        topicId: Int,
    ) = nativeGetForumTopicNotifications(handle.toULong(), chatId, topicId)

    override fun setForumTopicNotifications(
        handle: Long,
        chatId: Long,
        topicId: Int,
        showPreviews: Boolean?,
        silent: Boolean?,
        muteUntil: Int?,
        storiesMuted: Boolean?,
        storiesHideSender: Boolean?,
        sound: String,
    ) {
        nativeSetForumTopicNotifications(
            handle.toULong(),
            chatId,
            topicId,
            showPreviews,
            silent,
            muteUntil,
            storiesMuted,
            storiesHideSender,
            sound,
        )
    }

    override fun setForumTopicMute(
        handle: Long,
        chatId: Long,
        topicId: Int,
        muteUntil: Int,
    ) {
        nativeSetForumTopicMute(handle.toULong(), chatId, topicId, muteUntil)
    }

    override fun loadMoreChats(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        folderId: Int,
    ): List<ChatDto> = nativeLoadMoreChats(handle.toULong(), offsetDate, offsetId, offsetPeerId, folderId)

    override fun loadMoreChatsPage(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        folderId: Int,
    ): DialogsPageDto = nativeLoadMoreChatsPage(handle.toULong(), offsetDate, offsetId, offsetPeerId, folderId)

    override fun searchMessages(
        handle: Long,
        chatId: Long,
        query: String,
        limit: Int,
    ): List<MessageDto> = nativeSearchMessages(handle.toULong(), chatId, query, limit)

    override fun searchMessagesFiltered(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): List<MessageDto> =
        nativeSearchMessagesFiltered(
            handle.toULong(),
            chatId,
            query,
            filter,
            offsetId,
            addOffset,
            limit,
        )

    override fun searchMessagesPage(
        handle: Long,
        chatId: Long,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): MessagesPageDto =
        nativeSearchMessagesPage(
            handle.toULong(),
            chatId,
            query,
            filter,
            offsetId,
            addOffset,
            limit,
        )

    override fun contactsSearch(
        handle: Long,
        query: String,
        limit: Int,
    ): ContactsSearchDto = nativeContactsSearch(handle.toULong(), query, limit)

    override fun searchGlobal(
        handle: Long,
        query: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): GlobalMessageSearchDto =
        nativeSearchGlobal(
            handle.toULong(),
            query,
            offsetRate,
            offsetPeerId,
            offsetId,
            limit,
            folderId,
        )

    override fun getPinnedMessages(
        handle: Long,
        chatId: Long,
        limit: Int,
    ): List<MessageDto> = nativeGetPinnedMessages(handle.toULong(), chatId, limit)

    override fun pinMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        pinned: Boolean,
    ) = nativePinMessage(handle.toULong(), chatId, messageId, pinned)

    override fun canPinMessages(
        handle: Long,
        chatId: Long,
    ): Boolean = nativeCanPinMessages(handle.toULong(), chatId)

    override fun canManageInvites(
        handle: Long,
        chatId: Long,
    ): Boolean = nativeCanManageInvites(handle.toULong(), chatId)

    override fun exportChatInvite(
        handle: Long,
        chatId: Long,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean,
    ): ChatInviteLinkDto = nativeExportChatInvite(
        handle.toULong(),
        chatId,
        title,
        expireDate,
        usageLimit,
        requestNeeded,
    )

    override fun editChatInvite(
        handle: Long,
        chatId: Long,
        link: String,
        title: String?,
        expireDate: Int?,
        usageLimit: Int?,
        requestNeeded: Boolean?,
        revoked: Boolean,
    ): ChatInviteLinkDto = nativeEditChatInvite(
        handle.toULong(),
        chatId,
        link,
        title,
        expireDate,
        usageLimit,
        requestNeeded,
        revoked,
    )

    override fun getChatInvites(
        handle: Long,
        chatId: Long,
        revoked: Boolean,
        offsetDate: Int?,
        offsetLink: String?,
        limit: Int,
    ): ChatInvitesPageDto = nativeGetChatInvites(
        handle.toULong(),
        chatId,
        revoked,
        offsetDate,
        offsetLink,
        limit,
    )

    override fun deleteChatInvite(
        handle: Long,
        chatId: Long,
        link: String,
    ) = nativeDeleteChatInvite(handle.toULong(), chatId, link)

    override fun checkChatInvite(
        handle: Long,
        hash: String,
    ): InvitePreviewDto = nativeCheckChatInvite(handle.toULong(), hash)

    override fun joinChatInvite(
        handle: Long,
        hash: String,
    ): Long = nativeJoinChatInvite(handle.toULong(), hash)

    override fun getChatInviteImporters(
        handle: Long,
        chatId: Long,
        link: String?,
        requested: Boolean,
        offsetDate: Int?,
        offsetUserId: Long?,
        limit: Int,
    ): ChatInviteImportersPageDto = nativeGetChatInviteImporters(
        handle.toULong(),
        chatId,
        link,
        requested,
        offsetDate,
        offsetUserId,
        limit,
    )

    override fun resolveChatJoinRequest(
        handle: Long,
        chatId: Long,
        userId: Long,
        approved: Boolean,
    ) = nativeResolveChatJoinRequest(handle.toULong(), chatId, userId, approved)

    override fun resolveAllChatJoinRequests(
        handle: Long,
        chatId: Long,
        link: String?,
        approved: Boolean,
    ) = nativeResolveAllChatJoinRequests(handle.toULong(), chatId, link, approved)

    override fun getMessageReadParticipants(
        handle: Long,
        chatId: Long,
        msgId: Int,
    ): ReadParticipantsDto = nativeGetMessageReadParticipants(handle.toULong(), chatId, msgId)

    override fun getMessageReactionsPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
    ) = uniffi.monogram_mtproto.getMessageReactionsPage(handle.toULong(), chatId, messageId, offset)

    override fun getPollVotesPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
    ) = uniffi.monogram_mtproto.getPollVotesPage(handle.toULong(), chatId, messageId, offset)

    override fun getMessageReactionsList(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): ReactionPeersDto = nativeGetMessageReactionsList(handle.toULong(), chatId, messageId)

    override fun getPollVotes(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): PollVotersDto = nativeGetPollVotes(handle.toULong(), chatId, messageId)

    override fun getOutboxReadDate(
        handle: Long,
        chatId: Long,
        msgId: Int,
    ): OutboxReadDto = nativeGetOutboxReadDate(handle.toULong(), chatId, msgId)

    override fun getReadReceiptConfig(handle: Long): ReadReceiptConfigDto = nativeGetReadReceiptConfig(handle.toULong())

    override fun importContacts(
        handle: Long,
        contacts: List<uniffi.monogram_mtproto.ContactImportSpec>,
    ) = uniffi.monogram_mtproto.importContacts(handle.toULong(), contacts)

    override fun deleteSyncedContacts(handle: Long) =
        uniffi.monogram_mtproto.deleteSyncedContacts(handle.toULong())

    override fun getBotCommands(
        handle: Long,
        peerId: Long,
    ): List<uniffi.monogram_mtproto.BotCommandDto> =
        uniffi.monogram_mtproto.getBotCommands(handle.toULong(), peerId)

    override fun getContacts(handle: Long): List<uniffi.monogram_mtproto.SearchPeerDto> =
        uniffi.monogram_mtproto.getContacts(handle.toULong())

    override fun sendLocationWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.LocationSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ) = uniffi.monogram_mtproto.sendLocationWithOptions(
        handle.toULong(),
        chatId,
        spec,
        replyToMsgId,
        topMsgId,
        randomId,
        options,
    )

    override fun sendContactWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.ContactSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ) = uniffi.monogram_mtproto.sendContactWithOptions(
        handle.toULong(),
        chatId,
        spec,
        replyToMsgId,
        topMsgId,
        randomId,
        options,
    )

    override fun sendChecklistWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.ChecklistSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ) = uniffi.monogram_mtproto.sendChecklistWithOptions(
        handle.toULong(),
        chatId,
        spec,
        replyToMsgId,
        topMsgId,
        randomId,
        options,
    )

    override fun sendPollWithOptions(
        handle: Long,
        chatId: Long,
        spec: uniffi.monogram_mtproto.PollSendSpec,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ) = uniffi.monogram_mtproto.sendPollWithOptions(
        handle.toULong(),
        chatId,
        spec,
        replyToMsgId,
        topMsgId,
        randomId,
        options,
    )

    override fun sendDiceWithOptions(
        handle: Long,
        chatId: Long,
        emoticon: String,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ) = uniffi.monogram_mtproto.sendDiceWithOptions(
        handle.toULong(),
        chatId,
        emoticon,
        replyToMsgId,
        topMsgId,
        randomId,
        options,
    )

    override fun sendTextMessageWithOptions(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        entitiesJson: String?,
        topMsgId: Int,
        webpageUrl: String?,
        randomId: Long,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult =
        uniffi.monogram_mtproto.sendTextMessageWithOptions(
            handle.toULong(),
            chatId,
            text,
            replyToMsgId,
            entitiesJson,
            topMsgId,
            webpageUrl,
            randomId,
            options,
        )

    override fun getScheduledHistory(
        handle: Long,
        chatId: Long,
    ): List<uniffi.monogram_mtproto.ScheduledMessageDto> = uniffi.monogram_mtproto.getScheduledHistory(handle.toULong(), chatId)

    override fun getScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ): List<uniffi.monogram_mtproto.ScheduledMessageDto> = uniffi.monogram_mtproto.getScheduledMessages(handle.toULong(), chatId, ids)

    override fun sendScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ) = uniffi.monogram_mtproto.sendScheduledMessages(handle.toULong(), chatId, ids)

    override fun deleteScheduledMessages(
        handle: Long,
        chatId: Long,
        ids: List<Int>,
    ) = uniffi.monogram_mtproto.deleteScheduledMessages(handle.toULong(), chatId, ids)

    override fun editScheduledMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        scheduleDate: Int,
        text: String?,
        entitiesJson: String?,
        noWebpage: Boolean,
    ) = uniffi.monogram_mtproto.editScheduledMessage(
        handle.toULong(),
        chatId,
        messageId,
        scheduleDate,
        text,
        entitiesJson,
        noWebpage,
    )

    override fun getCloudDrafts(handle: Long): List<uniffi.monogram_mtproto.CloudDraft> =
        uniffi.monogram_mtproto.getCloudDrafts(handle.toULong())

    override fun saveCloudDraft(
        handle: Long,
        draft: uniffi.monogram_mtproto.CloudDraft,
    ) = uniffi.monogram_mtproto.saveCloudDraft(handle.toULong(), draft)

    override fun sendTextMessage(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        entitiesJson: String?,
        topMsgId: Int,
        webpageUrl: String?,
        randomId: Long,
    ): MessageDto =
        nativeSendTextMessage(
            handle.toULong(),
            chatId,
            text,
            replyToMsgId,
            entitiesJson,
            topMsgId,
            webpageUrl,
            randomId,
        )

    override fun sendPhotoMessage(
        handle: Long,
        chatId: Long,
        path: String,
        caption: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
    ): MessageDto =
        nativeSendPhotoMessage(
            handle.toULong(),
            chatId,
            path,
            caption,
            replyToMsgId,
            topMsgId,
            entitiesJson,
        )

    override fun replaceUploadedMedia(
        handle: Long,
        chatId: Long,
        messageId: Int,
        expectedKey: String,
        item: UploadItemDto,
    ): MessageDto = nativeReplaceUploadedMedia(handle.toULong(), chatId, messageId, expectedKey, item)

    override fun sendUploadedMedia(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
    ): MessageDto =
        nativeSendUploadedMedia(
            handle.toULong(),
            chatId,
            item,
            replyToMsgId,
            topMsgId,
            entitiesJson,
        )

    override fun sendUploadedAlbum(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
    ): List<MessageDto> =
        nativeSendUploadedAlbum(
            handle.toULong(),
            chatId,
            items,
            replyToMsgId,
            topMsgId,
        )

    override fun sendUploadedMediaWithOptions(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult =
        nativeSendUploadedMediaWithOptions(
            handle.toULong(),
            chatId,
            item,
            replyToMsgId,
            topMsgId,
            entitiesJson,
            options,
        )

    override fun sendUploadedAlbumWithOptions(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        nativeSendUploadedAlbumWithOptions(
            handle.toULong(),
            chatId,
            items,
            replyToMsgId,
            topMsgId,
            options,
        )

    override fun editTextMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        text: String,
        entitiesJson: String?,
    ): MessageDto = nativeEditTextMessage(handle.toULong(), chatId, messageId, text, entitiesJson)

    override fun forwardMessages(
        handle: Long,
        fromChatId: Long,
        messageIds: List<Int>,
        toChatId: Long,
        dropAuthor: Boolean,
    ): List<MessageDto> = nativeForwardMessages(handle.toULong(), fromChatId, messageIds, toChatId, dropAuthor)

    override fun deleteMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revoke: Boolean,
    ) {
        nativeDeleteMessage(handle.toULong(), chatId, messageId, revoke)
    }

    override fun clearHistory(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    ) {
        nativeClearHistory(handle.toULong(), chatId, maxId, revoke)
    }

    override fun deleteDialog(
        handle: Long,
        chatId: Long,
        maxId: Int,
        revoke: Boolean,
    ) {
        nativeDeleteDialog(handle.toULong(), chatId, maxId, revoke)
    }

    override fun leaveChat(handle: Long, chatId: Long) {
        nativeLeaveChat(handle.toULong(), chatId)
    }

    override fun readHistory(
        handle: Long,
        chatId: Long,
        maxId: Int,
    ) {
        nativeReadHistory(handle.toULong(), chatId, maxId)
    }

    override fun readMessageContents(
        handle: Long,
        chatId: Long,
        messageIds: List<Int>,
    ) {
        nativeReadMessageContents(handle.toULong(), chatId, messageIds)
    }

    override fun markDialogUnread(
        handle: Long,
        chatId: Long,
        unread: Boolean,
    ) {
        nativeMarkDialogUnread(handle.toULong(), chatId, unread)
    }

    override fun getUnreadMentions(
        handle: Long,
        chatId: Long,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
        topMsgId: Int,
    ): List<MessageDto> = nativeGetUnreadMentions(handle.toULong(), chatId, offsetId, addOffset, limit, topMsgId)

    override fun readMentions(
        handle: Long,
        chatId: Long,
        topMsgId: Int,
    ) {
        nativeReadMentions(handle.toULong(), chatId, topMsgId)
    }

    override fun getUnreadReactions(
        handle: Long,
        chatId: Long,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
        topMsgId: Int,
    ): List<MessageDto> = nativeGetUnreadReactions(handle.toULong(), chatId, offsetId, addOffset, limit, topMsgId)

    override fun readReactions(
        handle: Long,
        chatId: Long,
        topMsgId: Int,
    ) {
        nativeReadReactions(handle.toULong(), chatId, topMsgId)
    }

    override fun readDiscussion(
        handle: Long,
        chatId: Long,
        msgId: Int,
        readMaxId: Int,
    ) {
        nativeReadDiscussion(handle.toULong(), chatId, msgId, readMaxId)
    }

    override fun setTyping(
        handle: Long,
        chatId: Long,
        typing: Boolean,
    ) {
        nativeSetTyping(handle.toULong(), chatId, typing)
    }

    override fun updateStatus(
        handle: Long,
        offline: Boolean,
    ) {
        nativeUpdateStatus(handle.toULong(), offline)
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
        nativeRegisterDevice(
            handle.toULong(),
            tokenType,
            token,
            secret,
            noMuted,
            appSandbox,
            otherUids,
        )
    }

    override fun unregisterDevice(
        handle: Long,
        tokenType: Int,
        token: String,
        otherUids: List<Long>,
    ) {
        nativeUnregisterDevice(handle.toULong(), tokenType, token, otherUids)
    }

    override fun getNotifySettings(
        handle: Long,
        peerKind: String,
        chatId: Long,
    ): NotifySettingsDto = nativeGetNotifySettings(handle.toULong(), peerKind, chatId)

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
        nativeUpdateNotifySettings(
            handle.toULong(),
            peerKind,
            chatId,
            showPreviews,
            silent,
            muteUntil,
            storiesMuted,
            sound,
        )
    }

    override fun resetNotifySettings(handle: Long) {
        nativeResetNotifySettings(handle.toULong())
    }

    override fun joinChat(
        handle: Long,
        chatId: Long,
    ): NativeJoinResult {
        val joined = nativeJoinChat(handle.toULong(), chatId)
        return NativeJoinResult(
            joined = joined.joined,
            canSendPlain = joined.canSendPlain,
            canSendPhotos = joined.canSendPhotos,
            canSendPolls = joined.canSendPolls,
        )
    }

    override fun unblockUser(
        handle: Long,
        chatId: Long,
    ) {
        nativeUnblockUser(handle.toULong(), chatId)
    }

    override fun setContactJoinedSilent(
        handle: Long,
        silent: Boolean,
    ) {
        nativeSetContactJoinedSilent(handle.toULong(), silent)
    }

    override fun getNotifyExceptions(
        handle: Long,
        compareSound: Boolean,
    ): List<NotifyExceptionDto> = nativeGetNotifyExceptions(handle.toULong(), compareSound)

    override fun decryptPushPayload(
        secret: ByteArray,
        payload: String,
    ): String = nativeDecryptPushPayload(secret, payload)

    override fun getProfile(
        handle: Long,
        peerId: Long,
    ): ProfileDto = nativeGetProfile(handle.toULong(), peerId)

    override fun updateSelfName(
        handle: Long,
        firstName: String,
        lastName: String,
    ) = nativeUpdateSelfName(handle.toULong(), firstName, lastName)

    override fun updateSelfBio(
        handle: Long,
        about: String,
    ) = nativeUpdateSelfBio(handle.toULong(), about)

    override fun updateSelfUsername(
        handle: Long,
        username: String,
    ) = nativeUpdateSelfUsername(handle.toULong(), username)

    override fun uploadSelfPhoto(
        handle: Long,
        item: UploadItemDto,
    ) = nativeUploadSelfPhoto(handle.toULong(), item)

    override fun createGroup(
        handle: Long,
        title: String,
        memberIds: List<Long>,
    ): CreatedChatDto = nativeCreateGroup(handle.toULong(), title, memberIds)

    override fun createChannel(
        handle: Long,
        title: String,
        about: String,
        kind: String,
    ): CreatedChatDto = nativeCreateChannel(handle.toULong(), title, about, kind)

    override fun inviteChannelMembers(
        handle: Long,
        chatId: Long,
        memberIds: List<Long>,
    ): List<Long> = nativeInviteChannelMembers(handle.toULong(), chatId, memberIds)

    override fun addGroupMember(
        handle: Long,
        chatId: Long,
        userId: Long,
        forwardLimit: Int,
    ): List<Long> = nativeAddGroupMember(handle.toULong(), chatId, userId, forwardLimit)

    override fun removeGroupMember(
        handle: Long,
        chatId: Long,
        userId: Long,
        revokeHistory: Boolean,
    ) = nativeRemoveGroupMember(handle.toULong(), chatId, userId, revokeHistory)

    override fun setChannelAdmin(
        handle: Long,
        chatId: Long,
        userId: Long,
        rights: GroupAdminRightsDto,
        rank: String?,
    ) = nativeSetChannelAdmin(handle.toULong(), chatId, userId, rights, rank)

    override fun setGroupAdmin(
        handle: Long,
        chatId: Long,
        userId: Long,
        isAdmin: Boolean,
    ) = nativeSetGroupAdmin(handle.toULong(), chatId, userId, isAdmin)

    override fun setChannelRestrictions(
        handle: Long,
        chatId: Long,
        participantId: Long,
        rights: GroupBannedRightsDto,
    ) = nativeSetChannelRestrictions(handle.toULong(), chatId, participantId, rights)

    override fun setGroupTitle(
        handle: Long,
        chatId: Long,
        title: String,
    ) = nativeSetGroupTitle(handle.toULong(), chatId, title)

    override fun setGroupPhoto(
        handle: Long,
        chatId: Long,
        item: UploadItemDto,
    ) = nativeSetGroupPhoto(handle.toULong(), chatId, item)

    override fun setGroupAbout(
        handle: Long,
        chatId: Long,
        about: String,
    ) = nativeSetGroupAbout(handle.toULong(), chatId, about)

    override fun setGroupUsername(
        handle: Long,
        chatId: Long,
        username: String,
    ) = nativeSetGroupUsername(handle.toULong(), chatId, username)

    override fun setDefaultRestrictions(
        handle: Long,
        chatId: Long,
        rights: GroupBannedRightsDto,
    ) = nativeSetDefaultRestrictions(handle.toULong(), chatId, rights)

    override fun transferGroupOwnership(
        handle: Long,
        chatId: Long,
        userId: Long,
        password: String,
    ) = nativeTransferGroupOwnership(handle.toULong(), chatId, userId, password)

    override fun setForumEnabled(
        handle: Long,
        chatId: Long,
        enabled: Boolean,
        tabs: Boolean,
    ) = nativeSetForumEnabled(handle.toULong(), chatId, enabled, tabs)

    override fun getGroupManagementState(
        handle: Long,
        chatId: Long,
    ): GroupManagementStateDto = nativeGetGroupManagementState(handle.toULong(), chatId)


    override fun getParticipantRights(
        handle: Long,
        chatId: Long,
        userId: Long,
    ): ParticipantRightsDto = nativeGetParticipantRights(handle.toULong(), chatId, userId)

    override fun getGroupAdminTags(
        handle: Long,
        chatId: Long,
    ): String = nativeGetGroupAdminTags(handle.toULong(), chatId)

    override fun getSearchCounters(
        handle: Long,
        chatId: Long,
        filters: List<String>,
    ): String = nativeGetSearchCounters(handle.toULong(), chatId, filters)

    override fun getParticipants(
        handle: Long,
        chatId: Long,
        filter: String,
        query: String,
        offset: Int,
        limit: Int,
    ): String = nativeGetParticipants(handle.toULong(), chatId, filter, query, offset, limit)

    override fun getCommonChats(
        handle: Long,
        userId: Long,
        maxId: Long,
        limit: Int,
    ): String = nativeGetCommonChats(handle.toULong(), userId, maxId, limit)

    override fun startUpdates(handle: Long) {
        nativeStartUpdates(handle.toULong())
    }

    override fun suspendSettledBackgroundUpdates(handle: Long): Long? =
        nativeSuspendSettledBackgroundUpdates(handle.toULong())?.toLong()

    override fun requestBackgroundUpdateDifference(handle: Long): Boolean =
        nativeRequestBackgroundUpdateDifference(handle.toULong())

    override fun updateLazySyncConfig(
        handle: Long,
        lazy: Boolean,
        exceptions: List<Long>,
    ) {
        nativeUpdateLazySyncConfig(handle.toULong(), lazy, exceptions)
    }

    override fun clearActiveDialog(handle: Long) {
        nativeClearActiveDialog(handle.toULong())
    }

    override fun setVisibleUpdateDialog(handle: Long, peerId: Long?) {
        nativeSetVisibleUpdateDialog(handle.toULong(), peerId)
    }

    override fun drainUpdates(handle: Long): List<UpdateEventDto> =
        nativeDrainUpdates(handle.toULong()).let { it.batches.flatMap { batch -> batch.events } + it.liveEvents }

    override fun drainUpdateBatches(handle: Long): UpdateDrainDto = nativeDrainUpdates(handle.toULong())

    override fun pendingUpdateBatches(handle: Long): List<UpdateBatchDto> = nativePendingUpdateBatches(handle.toULong())

    override fun acknowledgeUpdateBatch(
        handle: Long,
        accountGeneration: Long,
        batchId: Long,
    ) {
        nativeAcknowledgeUpdateBatch(handle.toULong(), accountGeneration, batchId)
    }

    override fun downloadMessageMedia(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String = nativeDownloadMessageMedia(handle.toULong(), chatId, messageId, destPath)

    override fun downloadMessageThumb(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String = nativeDownloadMessageThumb(handle.toULong(), chatId, messageId, destPath)

    override fun peekMessageInlineThumb(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): ByteArray? = nativePeekMessageInlineThumb(handle.toULong(), chatId, messageId)

    override fun peekPeerInlineThumb(
        handle: Long,
        peerId: Long,
    ): ByteArray? = nativePeekPeerInlineThumb(handle.toULong(), peerId)

    override fun downloadMessageDisplay(
        handle: Long,
        chatId: Long,
        messageId: Int,
        destPath: String,
    ): String = nativeDownloadMessageMedia(handle.toULong(), chatId, messageId, destPath)

    override fun downloadCustomEmoji(
        handle: Long,
        documentId: Long,
        destPath: String,
    ): String = nativeDownloadCustomEmoji(handle.toULong(), documentId, destPath)

    override fun getStickerPack(
        handle: Long,
        documentId: Long,
    ): StickerPackDto = nativeGetStickerPack(handle.toULong(), documentId)

    override fun getStickerSet(
        handle: Long,
        setId: Long,
        accessHash: Long,
    ): StickerPackDto = nativeGetStickerSet(handle.toULong(), setId, accessHash)

    override fun getAllStickers(
        handle: Long,
        hash: Long,
    ): StickerCatalogDto = nativeGetAllStickers(handle.toULong(), hash)

    override fun getEmojiStickers(
        handle: Long,
        hash: Long,
    ): StickerCatalogDto = nativeGetEmojiStickers(handle.toULong(), hash)

    override fun getStickers(
        handle: Long,
        emoticon: String,
        hash: Long,
    ): StickerListDto = nativeGetStickers(handle.toULong(), emoticon, hash)

    override fun resolveUsername(
        handle: Long,
        username: String,
    ): ResolvedPeerDto = nativeResolveUsername(handle.toULong(), username)

    override fun getInlineBotResults(
        handle: Long,
        chatId: Long,
        botId: Long,
        query: String,
        offset: String,
    ): InlineBotResultsDto = nativeGetInlineBotResults(handle.toULong(), chatId, botId, query, offset)

    override fun sendInlineBotResult(
        handle: Long,
        chatId: Long,
        queryId: Long,
        resultId: String,
        replyToMsgId: Int,
        topMsgId: Int,
    ): MessageDto =
        nativeSendInlineBotResult(
            handle.toULong(),
            chatId,
            queryId,
            resultId,
            replyToMsgId,
            topMsgId,
        )

    override fun getSavedGifs(handle: Long): List<SavedGifDto> = nativeGetSavedGifs(handle.toULong())

    override fun getBotCallbackAnswer(
        handle: Long,
        chatId: Long,
        messageId: Int,
        dataHex: String,
    ): BotCallbackAnswerDto = nativeGetBotCallbackAnswer(handle.toULong(), chatId, messageId, dataHex)

    override fun toggleTodoCompleted(
        handle: Long,
        chatId: Long,
        messageId: Int,
        completed: List<Int>,
        incompleted: List<Int>,
    ) {
        nativeToggleTodoCompleted(handle.toULong(), chatId, messageId, completed, incompleted)
    }

    override fun editLiveLocation(
        handle: Long,
        chatId: Long,
        messageId: Int,
        latitude: Double?,
        longitude: Double?,
        heading: Int?,
        stopped: Boolean,
    ) = uniffi.monogram_mtproto.editLiveLocation(
        handle.toULong(),
        chatId,
        messageId,
        latitude,
        longitude,
        heading,
        stopped,
    )

    override fun sendLocation(
        handle: Long,
        chatId: Long,
        latitude: Double,
        longitude: Double,
        livePeriodSeconds: Int,
        heading: Int,
        replyToMsgId: Int,
    ) {
        nativeSendLocation(
            handle.toULong(),
            chatId,
            latitude,
            longitude,
            livePeriodSeconds,
            heading,
            replyToMsgId,
        )
    }

    override fun removeChecklistItem(
        handle: Long,
        chatId: Long,
        messageId: Int,
        edit: uniffi.monogram_mtproto.ChecklistTextEditDto,
    ) = uniffi.monogram_mtproto.removeChecklistItem(handle.toULong(), chatId, messageId, edit)

    override fun editChecklistText(
        handle: Long,
        chatId: Long,
        messageId: Int,
        edit: uniffi.monogram_mtproto.ChecklistTextEditDto,
    ) = uniffi.monogram_mtproto.editChecklistText(handle.toULong(), chatId, messageId, edit)

    override fun editChecklistTitle(
        handle: Long,
        chatId: Long,
        messageId: Int,
        title: String,
    ) = uniffi.monogram_mtproto.editChecklistTitle(handle.toULong(), chatId, messageId, title)

    override fun closePoll(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ) = uniffi.monogram_mtproto.closePoll(handle.toULong(), chatId, messageId)

    override fun sendPollVote(
        handle: Long,
        chatId: Long,
        messageId: Int,
        options: List<ByteArray>,
    ) {
        nativeSendPollVote(handle.toULong(), chatId, messageId, options)
    }

    override fun appendTodoItems(
        handle: Long,
        chatId: Long,
        messageId: Int,
        firstId: Int,
        titles: List<String>,
    ) {
        nativeAppendTodoItems(handle.toULong(), chatId, messageId, firstId, titles)
    }

    override fun sendSavedGif(
        handle: Long,
        chatId: Long,
        documentId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
    ): MessageDto = nativeSendSavedGif(handle.toULong(), chatId, documentId, replyToMsgId, topMsgId)

    override fun sendSticker(
        handle: Long,
        chatId: Long,
        setId: Long,
        accessHash: Long,
        documentId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
        randomId: Long,
    ): MessageDto = nativeSendSticker(
        handle.toULong(), chatId, setId, accessHash, documentId, replyToMsgId, topMsgId, randomId,
    )

    override fun sendReaction(
        handle: Long,
        chatId: Long,
        messageId: Int,
        emoticon: String,
        documentId: Long,
    ) {
        nativeSendReaction(handle.toULong(), chatId, messageId, emoticon, documentId)
    }

    override fun getDiscussionMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): DiscussionDto = nativeGetDiscussionMessage(handle.toULong(), chatId, messageId)

    override fun animatedEmojiMax(handle: Long): Int = nativeAnimatedEmojiMax(handle.toULong())

    override fun customEmojiIsFree(
        handle: Long,
        documentId: Long,
    ): Boolean = nativeCustomEmojiIsFree(handle.toULong(), documentId)

    override fun getRecentReactions(handle: Long): List<ReactionChoiceDto> = nativeGetRecentReactions(handle.toULong())

    override fun getUpdatesState(handle: Long): UpdatesStateDto = nativeGetUpdatesState(handle.toULong())

    override fun getTextToolsAvailability(
        handle: Long,
        chatId: Long,
    ): TextToolsAvailabilityDto = nativeGetTextToolsAvailability(handle.toULong(), chatId)

    override fun getTextToolsConfig(handle: Long): TextToolsConfigDto = nativeGetTextToolsConfig(handle.toULong())

    override fun translateMessageTexts(
        handle: Long,
        chatId: Long,
        messageIds: List<Int>,
        toLang: String,
    ): List<TextToolTextDto> = nativeTranslateMessageTexts(handle.toULong(), chatId, messageIds, toLang)

    override fun translateTexts(
        handle: Long,
        texts: List<TextToolTextDto>,
        toLang: String,
    ): List<TextToolTextDto> = nativeTranslateTexts(handle.toULong(), texts, toLang)

    override fun summarizeMessageText(
        handle: Long,
        chatId: Long,
        messageId: Int,
        toLang: String?,
        tone: String?,
    ): TextToolTextDto = nativeSummarizeMessageText(handle.toULong(), chatId, messageId, toLang, tone)

    override fun composeTextWithAi(
        handle: Long,
        text: TextToolTextDto,
        proofread: Boolean,
        emojify: Boolean,
        toLang: String?,
        tone: String?,
    ): AiTextResultDto = nativeComposeTextWithAi(handle.toULong(), text, proofread, emojify, toLang, tone)

    override fun getAiTextTones(handle: Long): List<AiTextToneDto> = nativeGetAiTextTones(handle.toULong())

    override fun togglePeerTextTranslations(
        handle: Long,
        chatId: Long,
        disabled: Boolean,
    ) {
        nativeTogglePeerTextTranslations(handle.toULong(), chatId, disabled)
    }

    override fun createAiTextTone(
        handle: Long,
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): AiTextToneDto = nativeCreateAiTextTone(handle.toULong(), title, prompt, emojiId, displayAuthor)

    override fun updateAiTextTone(
        handle: Long,
        key: String,
        title: String,
        prompt: String,
        emojiId: Long,
        displayAuthor: Boolean,
    ): AiTextToneDto = nativeUpdateAiTextTone(handle.toULong(), key, title, prompt, emojiId, displayAuthor)

    override fun saveAiTextTone(
        handle: Long,
        key: String,
        unsave: Boolean,
    ) {
        nativeSaveAiTextTone(handle.toULong(), key, unsave)
    }

    override fun deleteAiTextTone(
        handle: Long,
        key: String,
    ) {
        nativeDeleteAiTextTone(handle.toULong(), key)
    }

    override fun getAiTextTone(
        handle: Long,
        key: String,
    ): AiTextToneDto = nativeGetAiTextTone(handle.toULong(), key)

    override fun getAiTextToneExample(
        handle: Long,
        key: String,
    ): TextToolTextDto = nativeGetAiTextToneExample(handle.toULong(), key)

    override fun pinChat(handle: Long, chatId: Long, pinned: Boolean) =
        nativePinChat(handle.toULong(), chatId, pinned)

    override fun blockUser(handle: Long, chatId: Long) =
        nativeBlockUser(handle.toULong(), chatId)

    override fun getBlockedPeers(handle: Long, offset: Int): BlockedPeersPage =
        nativeGetBlockedPeers(handle.toULong(), offset)

    override fun addContact(handle: Long, peerId: Long, firstName: String, lastName: String) =
        nativeAddContact(handle.toULong(), peerId, firstName, lastName)

    override fun searchGifs(
        handle: Long,
        chatId: Long,
        query: String,
        offset: String,
    ): InlineBotResultsDto = nativeSearchGifs(handle.toULong(), chatId, query, offset)

    override fun getFilteredMessageReactionsPage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        offset: String?,
        filter: ReactionChoiceDto?,
    ): ReactionPeersDto = nativeGetFilteredMessageReactionsPage(
        handle.toULong(), chatId, messageId, offset, filter,
    )

    override fun searchMessagesPageInTopic(
        handle: Long,
        chatId: Long,
        topicId: Int,
        query: String,
        filter: String,
        offsetId: Int,
        addOffset: Int,
        limit: Int,
    ): MessagesPageDto = nativeSearchMessagesPageInTopic(
        handle.toULong(), chatId, topicId, query, filter, offsetId, addOffset, limit,
    )

    override fun searchGlobalFiltered(
        handle: Long,
        query: String,
        filter: String,
        offsetRate: Int,
        offsetPeerId: Long,
        offsetId: Int,
        limit: Int,
        folderId: Int,
    ): GlobalMessageSearchDto = nativeSearchGlobalFiltered(
        handle.toULong(), query, filter, offsetRate, offsetPeerId, offsetId, limit, folderId,
    )

    override fun setChatActivity(
        handle: Long,
        chatId: Long,
        topicId: Int,
        action: String,
        progress: Int,
    ) = nativeSetChatActivity(handle.toULong(), chatId, topicId, action, progress)

    override fun getDefaultReaction(handle: Long): ReactionChoiceDto? =
        nativeGetDefaultReaction(handle.toULong())

    override fun getStandardReactions(handle: Long): List<String> =
        nativeGetStandardReactions(handle.toULong())

    override fun setDefaultEmojiReaction(handle: Long, emoticon: String): Boolean =
        nativeSetDefaultEmojiReaction(handle.toULong(), emoticon)

    override fun saveRichCloudDraft(
        handle: Long,
        draft: uniffi.monogram_mtproto.CloudDraft,
        markdown: String,
    ) = nativeSaveRichCloudDraft(handle.toULong(), draft, markdown)

    override fun decodeRichDraftMarkdown(layer: UInt, tl: ByteArray): String? =
        nativeDecodeRichDraftMarkdown(layer, tl)

    override fun sendRichMessage(
        handle: Long,
        chatId: Long,
        replyToMsgId: Int,
        topMsgId: Int,
        clientRandomId: Long,
        markdown: String,
        options: uniffi.monogram_mtproto.SendOptions,
    ): uniffi.monogram_mtproto.OutgoingMessageResult = nativeSendRichMessage(
        handle.toULong(), chatId, replyToMsgId, topMsgId, clientRandomId, markdown, options,
    )

    override fun editRichMessage(handle: Long, chatId: Long, messageId: Int, markdown: String) =
        nativeEditRichMessage(handle.toULong(), chatId, messageId, markdown)

    override fun fetchEditableRichDocument(
        handle: Long,
        chatId: Long,
        messageId: Int,
        revision: Long,
    ): String? = nativeFetchEditableRichDocument(handle.toULong(), chatId, messageId, revision)

    override fun getRichMessagePolicy(handle: Long): RichMessagePolicyDto =
        nativeGetRichMessagePolicy(handle.toULong())
}
