package id.vern.zetagram.mtproto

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
import uniffi.monogram_mtproto.EmojiStatusOptionDto
import uniffi.monogram_mtproto.FavoriteStickerDto
import uniffi.monogram_mtproto.FolderDto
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
import uniffi.monogram_mtproto.InitConnectionInfo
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
import uniffi.monogram_mtproto.ReactionChoiceDto
import uniffi.monogram_mtproto.ReactionPeersDto
import uniffi.monogram_mtproto.ReadParticipantsDto
import uniffi.monogram_mtproto.ReadReceiptConfigDto
import uniffi.monogram_mtproto.ResolvedPeerDto
import uniffi.monogram_mtproto.RichMessagePolicyDto
import uniffi.monogram_mtproto.SelfProfileExtrasDto
import uniffi.monogram_mtproto.SavedGifDto
import uniffi.monogram_mtproto.StickerCatalogDto
import uniffi.monogram_mtproto.StickerPackDetailDto
import uniffi.monogram_mtproto.StickerSuggestionListDto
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
import uniffi.monogram_mtproto.getGroupManageSettings as nativeGetGroupManageSettings
import uniffi.monogram_mtproto.setSlowMode as nativeSetSlowMode
import uniffi.monogram_mtproto.setSignatures as nativeSetSignatures
import uniffi.monogram_mtproto.getDiscussionGroups as nativeGetDiscussionGroups
import uniffi.monogram_mtproto.setDiscussionGroup as nativeSetDiscussionGroup
import uniffi.monogram_mtproto.setDirectMessagesPrice as nativeSetDirectMessagesPrice
import uniffi.monogram_mtproto.setNoForwards as nativeSetNoForwards
import uniffi.monogram_mtproto.setPreHistoryHidden as nativeSetPreHistoryHidden
import uniffi.monogram_mtproto.setGroupHistoryTtl as nativeSetGroupHistoryTtl
import uniffi.monogram_mtproto.setJoinRequest as nativeSetJoinRequest
import uniffi.monogram_mtproto.setAntiSpam as nativeSetAntiSpam
import uniffi.monogram_mtproto.setAvailableReactions as nativeSetAvailableReactions
import uniffi.monogram_mtproto.setChannelEmojiStatus as nativeSetChannelEmojiStatus
import uniffi.monogram_mtproto.setChannelColor as nativeSetChannelColor
import uniffi.monogram_mtproto.getBannedParticipants as nativeGetBannedParticipants
import uniffi.monogram_mtproto.deleteGroupOrChannel as nativeDeleteGroupOrChannel
import uniffi.monogram_mtproto.getWelcomeMessages as nativeGetWelcomeMessages
import uniffi.monogram_mtproto.sendWelcomeMessage as nativeSendWelcomeMessage
import uniffi.monogram_mtproto.deleteWelcomeMessage as nativeDeleteWelcomeMessage
import uniffi.monogram_mtproto.deleteAllWelcomeMessages as nativeDeleteAllWelcomeMessages
import uniffi.monogram_mtproto.createGroupCall as nativeCreateGroupCall
import uniffi.monogram_mtproto.getGroupCall as nativeGetGroupCall
import uniffi.monogram_mtproto.getGroupCallParticipants as nativeGetGroupCallParticipants
import uniffi.monogram_mtproto.startScheduledGroupCall as nativeStartScheduledGroupCall
import uniffi.monogram_mtproto.discardGroupCall as nativeDiscardGroupCall
import uniffi.monogram_mtproto.editGroupCallTitle as nativeEditGroupCallTitle
import uniffi.monogram_mtproto.setGroupCallSettings as nativeSetGroupCallSettings
import uniffi.monogram_mtproto.setGroupCallRecord as nativeSetGroupCallRecord
import uniffi.monogram_mtproto.editGroupCallParticipant as nativeEditGroupCallParticipant
import uniffi.monogram_mtproto.inviteToGroupCall as nativeInviteToGroupCall
import uniffi.monogram_mtproto.joinGroupCall as nativeJoinGroupCall
import uniffi.monogram_mtproto.leaveGroupCall as nativeLeaveGroupCall
import uniffi.monogram_mtproto.createConferenceCall as nativeCreateConferenceCall
import uniffi.monogram_mtproto.inviteConferenceCallParticipant as nativeInviteConferenceCallParticipant
import uniffi.monogram_mtproto.getRtmpUrl as nativeGetRtmpUrl
import uniffi.monogram_mtproto.getGroupCallJoinAs as nativeGetGroupCallJoinAs
import uniffi.monogram_mtproto.saveGroupCallJoinAs as nativeSaveGroupCallJoinAs
import uniffi.monogram_mtproto.setGroupCallStartSubscription as nativeSetGroupCallStartSubscription
import uniffi.monogram_mtproto.getChatStats as nativeGetChatStats
import uniffi.monogram_mtproto.getAdminLog as nativeGetAdminLog
import uniffi.monogram_mtproto.getSendAsPeers as nativeGetSendAsPeers
import uniffi.monogram_mtproto.saveDefaultSendAs as nativeSaveDefaultSendAs
import uniffi.monogram_mtproto.getSimilarChannels as nativeGetSimilarChannels
import uniffi.monogram_mtproto.getBoostStatus as nativeGetBoostStatus
import uniffi.monogram_mtproto.getBoostsList as nativeGetBoostsList
import uniffi.monogram_mtproto.applyBoost as nativeApplyBoost
import uniffi.monogram_mtproto.getMyBoosts as nativeGetMyBoosts
import uniffi.monogram_mtproto.launchPrepaidGiveaway as nativeLaunchPrepaidGiveaway
import uniffi.monogram_mtproto.getStarsGiveawayOptions as nativeGetStarsGiveawayOptions
import uniffi.monogram_mtproto.getGroupStarsStatus as nativeGetGroupStarsStatus
import uniffi.monogram_mtproto.getGroupStarsTransactions as nativeGetGroupStarsTransactions
import uniffi.monogram_mtproto.getStarsRevenue as nativeGetStarsRevenue
import uniffi.monogram_mtproto.getStarsWithdrawalUrl as nativeGetStarsWithdrawalUrl
import uniffi.monogram_mtproto.getConnectedStarRefBots as nativeGetConnectedStarRefBots
import uniffi.monogram_mtproto.getSuggestedStarRefBots as nativeGetSuggestedStarRefBots
import uniffi.monogram_mtproto.connectStarRefBot as nativeConnectStarRefBot
import uniffi.monogram_mtproto.editConnectedStarRefBot as nativeEditConnectedStarRefBot
import uniffi.monogram_mtproto.sendSuggestedPost as nativeSendSuggestedPost
import uniffi.monogram_mtproto.setSuggestedPostApproval as nativeSetSuggestedPostApproval
import uniffi.monogram_mtproto.getSuggestedPosts as nativeGetSuggestedPosts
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
import uniffi.monogram_mtproto.getPrivacySettings as nativeGetPrivacySettings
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
import uniffi.monogram_mtproto.setPrivacySettings as nativeSetPrivacySettings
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
import uniffi.monogram_mtproto.getGifCandidates as nativeGetGifCandidates
import uniffi.monogram_mtproto.setSavedGif as nativeSetSavedGif
import uniffi.monogram_mtproto.installStickerSet as nativeInstallStickerSet
import uniffi.monogram_mtproto.uninstallStickerSet as nativeUninstallStickerSet
import uniffi.monogram_mtproto.setStickerSetArchived as nativeSetStickerSetArchived
import uniffi.monogram_mtproto.getTrendingStickerSets as nativeGetTrendingStickerSets
import uniffi.monogram_mtproto.getArchivedStickerSets as nativeGetArchivedStickerSets
import uniffi.monogram_mtproto.getFavoriteStickers as nativeGetFavoriteStickers
import uniffi.monogram_mtproto.getStickerCandidates as nativeGetStickerCandidates
import uniffi.monogram_mtproto.setFavoriteSticker as nativeSetFavoriteSticker
import uniffi.monogram_mtproto.getDefaultBackgroundEmojis as nativeGetDefaultBackgroundEmojis
import uniffi.monogram_mtproto.getEmojiStatusOptions as nativeGetEmojiStatusOptions
import uniffi.monogram_mtproto.setEmojiStatus as nativeSetEmojiStatus
import uniffi.monogram_mtproto.getSelfProfileExtras as nativeGetSelfProfileExtras
import uniffi.monogram_mtproto.setBirthday as nativeSetBirthday
import uniffi.monogram_mtproto.setPersonalChannel as nativeSetPersonalChannel
import uniffi.monogram_mtproto.getMusicCandidates as nativeGetMusicCandidates
import uniffi.monogram_mtproto.setProfileMusic as nativeSetProfileMusic
import uniffi.monogram_mtproto.setProfileColor as nativeSetProfileColor
import uniffi.monogram_mtproto.setUsernameActive as nativeSetUsernameActive
import uniffi.monogram_mtproto.reorderUsernames as nativeReorderUsernames
import uniffi.monogram_mtproto.uploadSelfProfileVideo as nativeUploadSelfProfileVideo
import uniffi.monogram_mtproto.addSuggestedFolder as nativeAddSuggestedFolder
import uniffi.monogram_mtproto.getFolderTags as nativeGetFolderTags
import uniffi.monogram_mtproto.getInviteText as nativeGetInviteText
import uniffi.monogram_mtproto.getSavedReactionTags as nativeGetSavedReactionTags
import uniffi.monogram_mtproto.getSuggestedFolders as nativeGetSuggestedFolders
import uniffi.monogram_mtproto.reportChat as nativeReportChat
import uniffi.monogram_mtproto.reportMessage as nativeReportMessage
import uniffi.monogram_mtproto.getFolderFields as nativeGetFolderFields
import uniffi.monogram_mtproto.getHistoryTtl as nativeGetHistoryTtl
import uniffi.monogram_mtproto.restoreFolderFields as nativeRestoreFolderFields
import uniffi.monogram_mtproto.pinChatInFolder as nativePinChatInFolder
import uniffi.monogram_mtproto.searchSavedTagMessages as nativeSearchSavedTagMessages
import uniffi.monogram_mtproto.setNotifyMute as nativeSetNotifyMute
import uniffi.monogram_mtproto.updateFolderMembership as nativeUpdateFolderMembership
import uniffi.monogram_mtproto.sendQuotedReply as nativeSendQuotedReply
import uniffi.monogram_mtproto.setChatWallpaperBlur as nativeSetChatWallpaperBlur
import uniffi.monogram_mtproto.setFolderColor as nativeSetFolderColor
import uniffi.monogram_mtproto.setFolderTagsEnabled as nativeSetFolderTagsEnabled
import uniffi.monogram_mtproto.setHistoryTtl as nativeSetHistoryTtl
import uniffi.monogram_mtproto.updateSavedReactionTag as nativeUpdateSavedReactionTag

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
    override fun getTwoStepState(handle: Long) =
        uniffi.monogram_mtproto.getTwoStepState(handle.toULong())

    override fun getTwoStepEmail(handle: Long, currentPassword: String) =
        uniffi.monogram_mtproto.getTwoStepEmail(handle.toULong(), currentPassword)

    override fun updateTwoStep(
        handle: Long,
        currentPassword: String?,
        newPassword: String?,
        hint: String,
        email: String?,
    ) = uniffi.monogram_mtproto.updateTwoStep(
        handle.toULong(), currentPassword, newPassword, hint, email,
    )

    override fun deleteAccount(handle: Long, reason: String, password: String?) =
        uniffi.monogram_mtproto.deleteAccount(handle.toULong(), reason, password)

    override fun getAccountTtlDays(handle: Long) =
        uniffi.monogram_mtproto.getAccountTtlDays(handle.toULong())

    override fun setAccountTtlDays(handle: Long, days: Int) =
        uniffi.monogram_mtproto.setAccountTtlDays(handle.toULong(), days)

    override fun sendChangePhoneCode(handle: Long, phone: String) =
        uniffi.monogram_mtproto.sendChangePhoneCode(handle.toULong(), phone)

    override fun changePhone(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        phoneCode: String,
    ) = uniffi.monogram_mtproto.changePhone(handle.toULong(), phone, phoneCodeHash, phoneCode)

    override fun terminateOtherSessions(handle: Long) =
        uniffi.monogram_mtproto.terminateOtherSessions(handle.toULong())

    override fun signUp(
        handle: Long,
        phone: String,
        phoneCodeHash: String,
        firstName: String,
        lastName: String,
    ) = uniffi.monogram_mtproto.signUp(handle.toULong(), phone, phoneCodeHash, firstName, lastName)

    override fun getThemes(handle: Long) =
        uniffi.monogram_mtproto.getThemes(handle.toULong())

    override fun installTheme(handle: Long, id: Long, accessHash: Long, dark: Boolean) =
        uniffi.monogram_mtproto.installTheme(handle.toULong(), id, accessHash, dark)

    override fun saveTheme(handle: Long, id: Long, accessHash: Long, unsave: Boolean) =
        uniffi.monogram_mtproto.saveTheme(handle.toULong(), id, accessHash, unsave)

    override fun createTheme(
        handle: Long,
        title: String,
        slug: String,
        accentColor: Int,
        dark: Boolean,
    ) = uniffi.monogram_mtproto.createTheme(handle.toULong(), title, slug, accentColor, dark)

    override fun getChatThemes(handle: Long) =
        uniffi.monogram_mtproto.getChatThemes(handle.toULong())

    override fun setChatTheme(handle: Long, chatId: Long, emoticon: String?, giftSlug: String?) =
        uniffi.monogram_mtproto.setChatTheme(handle.toULong(), chatId, emoticon, giftSlug)

    override fun setChatWallpaper(
        handle: Long,
        chatId: Long,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        revert: Boolean,
    ) = uniffi.monogram_mtproto.setChatWallpaper(
        handle.toULong(), chatId, wallpaperId, accessHash, forBoth, revert,
    )

    override fun importHistory(handle: Long, chatId: Long, filePath: String) =
        uniffi.monogram_mtproto.importHistory(handle.toULong(), chatId, filePath)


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

    override fun getPasswordHint(handle: Long): String? =
        uniffi.monogram_mtproto.getPasswordHint(handle.toULong())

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
        conferenceSlug: String?,
    ) = uniffi.monogram_mtproto.discardCall(
        handle.toULong(),
        callId,
        accessHash,
        video,
        duration,
        reason,
        connectionId,
        conferenceSlug,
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

    override fun searchCallHistory(
        handle: Long,
        missedOnly: Boolean,
        offsetId: Int,
        limit: Int,
    ) = uniffi.monogram_mtproto.searchCallHistory(handle.toULong(), missedOnly, offsetId, limit)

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

override fun getAllStories(handle: Long, stateToken: String?, hidden: Boolean) =
        uniffi.monogram_mtproto.getAllStories(handle.toULong(), stateToken, hidden)

    override fun getPeerStories(handle: Long, peerId: Long) =
        uniffi.monogram_mtproto.getPeerStories(handle.toULong(), peerId)

    override fun getStoryViewsList(
        handle: Long,
        peerId: Long,
        storyId: Int,
        offset: String,
        limit: Int,
        justContacts: Boolean,
        reactionsFirst: Boolean,
        forwardsFirst: Boolean,
    ) = uniffi.monogram_mtproto.getStoryViewsList(
        handle.toULong(), peerId, storyId, offset, limit,
        justContacts, reactionsFirst, forwardsFirst,
    )

    override fun getStoryAlbums(handle: Long, peerId: Long) =
        uniffi.monogram_mtproto.getStoryAlbums(handle.toULong(), peerId)

    override fun getAlbumStories(handle: Long, peerId: Long, albumId: Int) =
        uniffi.monogram_mtproto.getAlbumStories(handle.toULong(), peerId, albumId)

    override fun getPeerProfileMusic(handle: Long, peerId: Long, offset: Int, limit: Int) =
        uniffi.monogram_mtproto.getPeerProfileMusic(handle.toULong(), peerId, offset, limit)

    override fun getSavedDialogs(
        handle: Long,
        offsetDate: Int,
        offsetId: Int,
        offsetPeerId: Long,
        limit: Int,
    ) = uniffi.monogram_mtproto.getSavedDialogs(
        handle.toULong(), offsetDate, offsetId, offsetPeerId, limit,
    )

    override fun getSavedHistory(handle: Long, peerId: Long, limit: Int, offsetId: Int) =
        uniffi.monogram_mtproto.getSavedHistory(handle.toULong(), peerId, limit, offsetId)

    override fun toggleSavedDialogPin(handle: Long, peerId: Long, pinned: Boolean) =
        uniffi.monogram_mtproto.toggleSavedDialogPin(handle.toULong(), peerId, pinned)

    override fun reorderPinnedSavedDialogs(handle: Long, peerIds: List<Long>) =
        uniffi.monogram_mtproto.reorderPinnedSavedDialogs(handle.toULong(), peerIds)

    override fun deleteSavedHistory(handle: Long, peerId: Long) =
        uniffi.monogram_mtproto.deleteSavedHistory(handle.toULong(), peerId)

    override fun getArchiveUnreadChats(handle: Long): Int? =
        uniffi.monogram_mtproto.getArchiveUnreadChats(handle.toULong())

    override fun readStories(handle: Long, peerId: Long, maxId: Int) =
        uniffi.monogram_mtproto.readStories(handle.toULong(), peerId, maxId)

    override fun downloadStoryMedia(handle: Long, peerId: Long, storyId: Int, destPath: String) =
        uniffi.monogram_mtproto.downloadStoryMedia(handle.toULong(), peerId, storyId, destPath)

    override fun sendStory(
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
    ) = uniffi.monogram_mtproto.sendStory(
        handle.toULong(),
        peerId,
        path,
        kind,
        mimeType,
        fileName,
        caption,
        privacy,
        selectedPeerIds,
        period,
        pinned,
        noforwards,
        width,
        height,
        duration,
    )

    override fun sendStoryReaction(handle: Long, peerId: Long, storyId: Int, emoticon: String) =
        uniffi.monogram_mtproto.sendStoryReaction(handle.toULong(), peerId, storyId, emoticon)

    override fun replyToStory(handle: Long, peerId: Long, storyId: Int, text: String) =
        uniffi.monogram_mtproto.replyToStory(handle.toULong(), peerId, storyId, text)

    override fun getStoriesArchive(handle: Long, peerId: Long, offsetId: Int, limit: Int) =
        uniffi.monogram_mtproto.getStoriesArchive(handle.toULong(), peerId, offsetId, limit)

    override fun deleteStories(handle: Long, peerId: Long, ids: List<Int>) =
        uniffi.monogram_mtproto.deleteStories(handle.toULong(), peerId, ids)

    override fun toggleStoryPinned(handle: Long, peerId: Long, ids: List<Int>, pinned: Boolean) =
        uniffi.monogram_mtproto.toggleStoryPinned(handle.toULong(), peerId, ids, pinned)

    override fun startLiveStory(
        handle: Long,
        peerId: Long,
        caption: String,
        privacy: String,
        selectedPeerIds: List<Long>,
        rtmpStream: Boolean,
        messagesEnabled: Boolean,
    ) = uniffi.monogram_mtproto.startLiveStory(
        handle.toULong(),
        peerId,
        caption,
        privacy,
        selectedPeerIds,
        rtmpStream,
        messagesEnabled,
    )

    override fun getLiveStoryRtmpUrl(handle: Long, peerId: Long) =
        uniffi.monogram_mtproto.getLiveStoryRtmpUrl(handle.toULong(), peerId)
    override fun getNearbyPeers(
        handle: Long,
        latitude: Double,
        longitude: Double,
        accuracyRadius: Int?,
        selfExpires: Int?,
    ): uniffi.monogram_mtproto.NearbyResultDto =
        uniffi.monogram_mtproto.getNearbyPeers(
            handle.toULong(),
            latitude,
            longitude,
            accuracyRadius,
            selfExpires,
        )

    override fun getSponsoredMessages(
        handle: Long,
        peerId: Long,
    ): uniffi.monogram_mtproto.SponsoredMessagesDto =
        uniffi.monogram_mtproto.getSponsoredMessages(handle.toULong(), peerId)

    override fun viewSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
    ): Boolean = uniffi.monogram_mtproto.viewSponsoredMessage(handle.toULong(), randomId)

    override fun clickSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
        media: Boolean,
        fullscreen: Boolean,
    ): Boolean = uniffi.monogram_mtproto.clickSponsoredMessage(
        handle.toULong(),
        randomId,
        media,
        fullscreen,
    )

    override fun reportSponsoredMessage(
        handle: Long,
        randomId: ByteArray,
        option: ByteArray,
    ): uniffi.monogram_mtproto.SponsoredReportResultDto =
        uniffi.monogram_mtproto.reportSponsoredMessage(handle.toULong(), randomId, option)

    override fun getContacts(handle: Long): List<uniffi.monogram_mtproto.SearchPeerDto> =
        uniffi.monogram_mtproto.getContacts(handle.toULong())

    override fun getChatHistoryTtl(handle: Long, chatId: Long): Int =
        uniffi.monogram_mtproto.getChatHistoryTtl(handle.toULong(), chatId)

    override fun setChatHistoryTtl(handle: Long, chatId: Long, periodSeconds: Int) =
        uniffi.monogram_mtproto.setChatHistoryTtl(handle.toULong(), chatId, periodSeconds)

    override fun prepareSecretChatRequest(handle: Long, peerUserId: Long) =
        uniffi.monogram_mtproto.prepareSecretChatRequest(handle.toULong(), peerUserId)

    override fun transmitSecretChatRequest(handle: Long, stateJson: String) =
        uniffi.monogram_mtproto.transmitSecretChatRequest(handle.toULong(), stateJson)

    override fun prepareSecretChatAccept(
        handle: Long,
        chat: uniffi.monogram_mtproto.SecretChatDto,
    ) = uniffi.monogram_mtproto.prepareSecretChatAccept(handle.toULong(), chat)

    override fun transmitSecretChatAccept(handle: Long, stateJson: String) =
        uniffi.monogram_mtproto.transmitSecretChatAccept(handle.toULong(), stateJson)

    override fun applySecretChatUpdate(
        handle: Long,
        stateJson: String,
        chat: uniffi.monogram_mtproto.SecretChatDto,
    ) = uniffi.monogram_mtproto.applySecretChatUpdate(handle.toULong(), stateJson, chat)

    override fun discardSecretChat(handle: Long, stateJson: String, deleteHistory: Boolean) =
        uniffi.monogram_mtproto.discardSecretChat(handle.toULong(), stateJson, deleteHistory)

    override fun discardSecretChatById(handle: Long, chatId: Int, deleteHistory: Boolean) =
        uniffi.monogram_mtproto.discardSecretChatById(handle.toULong(), chatId, deleteHistory)

    override fun flushSecretPending(handle: Long, stateJson: String) =
        uniffi.monogram_mtproto.flushSecretPending(handle.toULong(), stateJson)

    override fun sendSecretText(handle: Long, stateJson: String, text: String, ttlSeconds: Int) =
        uniffi.monogram_mtproto.sendSecretText(handle.toULong(), stateJson, text, ttlSeconds)

    override fun sendSecretMedia(
        handle: Long,
        stateJson: String,
        media: uniffi.monogram_mtproto.SecretMediaDto,
        filePath: String,
        caption: String,
        ttlSeconds: Int,
    ) = uniffi.monogram_mtproto.sendSecretMedia(
        handle.toULong(),
        stateJson,
        media,
        filePath,
        caption,
        ttlSeconds,
    )

    override fun sendSecretSticker(
        handle: Long,
        stateJson: String,
        setId: Long,
        setAccessHash: Long,
        documentId: Long,
        ttlSeconds: Int,
    ) = uniffi.monogram_mtproto.sendSecretSticker(
        handle.toULong(),
        stateJson,
        setId,
        setAccessHash,
        documentId,
        ttlSeconds,
    )

    override fun downloadSecretMedia(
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
    ) = uniffi.monogram_mtproto.downloadSecretMedia(
        handle.toULong(),
        fileId,
        fileAccessHash,
        fileSize,
        fileDcId,
        fileKeyFingerprint,
        key,
        iv,
        size,
        destPath,
    )

    override fun downloadSecretExternal(
        handle: Long,
        documentId: Long,
        accessHash: Long,
        dcId: Int,
        size: Long,
        destPath: String,
    ) = uniffi.monogram_mtproto.downloadSecretExternal(
        handle.toULong(),
        documentId,
        accessHash,
        dcId,
        size,
        destPath,
    )

    override fun setSecretTtl(handle: Long, stateJson: String, ttlSeconds: Int) =
        uniffi.monogram_mtproto.setSecretTtl(handle.toULong(), stateJson, ttlSeconds)

    override fun readSecretHistory(handle: Long, stateJson: String, maxDate: Int) =
        uniffi.monogram_mtproto.readSecretHistory(handle.toULong(), stateJson, maxDate)

    override fun processSecretMessage(
        handle: Long,
        stateJson: String,
        message: uniffi.monogram_mtproto.SecretEncryptedMessageDto,
    ) = uniffi.monogram_mtproto.processSecretMessage(handle.toULong(), stateJson, message)

    override fun sendUploadedMediaSecret(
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
        uniffi.monogram_mtproto.sendUploadedMediaSecret(
            handle.toULong(),
            chatId,
            item,
            replyToMsgId,
            topMsgId,
            entitiesJson,
            options,
            spoiler,
            ttlSeconds,
        )

    override fun sendUploadedAlbumSpoiler(
        handle: Long,
        chatId: Long,
        items: List<uniffi.monogram_mtproto.UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        uniffi.monogram_mtproto.sendUploadedAlbumSpoiler(
            handle.toULong(),
            chatId,
            items,
            replyToMsgId,
            topMsgId,
            options,
        )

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
        dropMediaCaptions: Boolean,
    ): List<MessageDto> =
        nativeForwardMessages(handle.toULong(), fromChatId, messageIds, toChatId, dropAuthor, dropMediaCaptions)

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
    ): StickerPackDetailDto = nativeGetStickerPack(handle.toULong(), documentId)

    override fun getStickerSet(
        handle: Long,
        setId: Long,
        accessHash: Long,
    ): StickerPackDetailDto = nativeGetStickerSet(handle.toULong(), setId, accessHash)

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
    ): StickerSuggestionListDto = nativeGetStickers(handle.toULong(), emoticon, hash)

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

    override fun getPrivacySettings(handle: Long, key: PrivacyKeyDto): PrivacySettingsDto =
        nativeGetPrivacySettings(handle.toULong(), key)

    override fun setPrivacySettings(handle: Long, value: PrivacySettingsDto): PrivacySettingsDto =
        nativeSetPrivacySettings(handle.toULong(), value)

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

    override fun getGifCandidates(handle: Long): List<SavedGifDto> =
        nativeGetGifCandidates(handle.toULong())

    override fun setSavedGif(handle: Long, documentId: Long, unsave: Boolean): Boolean =
        nativeSetSavedGif(handle.toULong(), documentId, unsave)

    override fun installStickerSet(
        handle: Long,
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Boolean = nativeInstallStickerSet(handle.toULong(), setId, accessHash, archived)

    override fun uninstallStickerSet(handle: Long, setId: Long, accessHash: Long): Boolean =
        nativeUninstallStickerSet(handle.toULong(), setId, accessHash)

    override fun setStickerSetArchived(
        handle: Long,
        setId: Long,
        accessHash: Long,
        archived: Boolean,
    ): Boolean = nativeSetStickerSetArchived(handle.toULong(), setId, accessHash, archived)

    override fun getTrendingStickerSets(handle: Long): List<ManagedStickerPackDto> =
        nativeGetTrendingStickerSets(handle.toULong())

    override fun getArchivedStickerSets(handle: Long): List<ManagedStickerPackDto> =
        nativeGetArchivedStickerSets(handle.toULong())

    override fun getFavoriteStickers(handle: Long): List<FavoriteStickerDto> =
        nativeGetFavoriteStickers(handle.toULong())

    override fun getStickerCandidates(handle: Long): List<FavoriteStickerDto> =
        nativeGetStickerCandidates(handle.toULong())

    override fun setFavoriteSticker(handle: Long, documentId: Long, unfave: Boolean): Boolean =
        nativeSetFavoriteSticker(handle.toULong(), documentId, unfave)

    override fun getEmojiStatusOptions(handle: Long): List<EmojiStatusOptionDto> =
        nativeGetEmojiStatusOptions(handle.toULong())

    override fun setEmojiStatus(
        handle: Long,
        documentId: Long,
        collectibleId: Long?,
        until: Int?,
    ): Boolean = nativeSetEmojiStatus(handle.toULong(), documentId, collectibleId, until)

    override fun getDefaultBackgroundEmojis(handle: Long): List<Long> =
        nativeGetDefaultBackgroundEmojis(handle.toULong())

    override fun getSelfProfileExtras(handle: Long): SelfProfileExtrasDto =
        nativeGetSelfProfileExtras(handle.toULong())

    override fun setBirthday(handle: Long, day: Int, month: Int, year: Int?): Boolean =
        nativeSetBirthday(handle.toULong(), day, month, year)

    override fun setPersonalChannel(handle: Long, channelId: Long): Boolean =
        nativeSetPersonalChannel(handle.toULong(), channelId)

    override fun getMusicCandidates(handle: Long): List<ProfileMusicTrackDto> =
        nativeGetMusicCandidates(handle.toULong())

    override fun setProfileMusic(handle: Long, documentId: Long, unsave: Boolean): Boolean =
        nativeSetProfileMusic(handle.toULong(), documentId, unsave)

    override fun setProfileColor(
        handle: Long,
        forProfile: Boolean,
        color: Int?,
        backgroundEmojiId: Long?,
    ): Boolean = nativeSetProfileColor(handle.toULong(), forProfile, color, backgroundEmojiId)

    override fun setUsernameActive(handle: Long, username: String, active: Boolean): Boolean =
        nativeSetUsernameActive(handle.toULong(), username, active)

    override fun reorderUsernames(handle: Long, order: List<String>): Boolean =
        nativeReorderUsernames(handle.toULong(), order)

    override fun uploadSelfProfileVideo(handle: Long, item: UploadItemDto) =
        nativeUploadSelfProfileVideo(handle.toULong(), item)
    override fun setUploadProgressListener(
        handle: Long,
        listener: ((Long, Int, Int, Int, Int) -> Unit)?,
    ) {
        uniffi.monogram_mtproto.setUploadProgressListener(
            handle.toULong(),
            listener?.let { cb ->
                object : uniffi.monogram_mtproto.UploadProgressListener {
                    override fun onUploadProgress(
                        randomId: Long,
                        uploadedParts: Int,
                        totalParts: Int,
                        itemIndex: Int,
                        itemCount: Int,
                    ) {
                        cb(randomId, uploadedParts, totalParts, itemIndex, itemCount)
                    }
                }
            },
        )
    }

    override fun transcribeAudio(
        handle: Long,
        chatId: Long,
        messageId: Int,
    ): uniffi.monogram_mtproto.TranscriptionDto =
        uniffi.monogram_mtproto.transcribeAudio(handle.toULong(), chatId, messageId)

    override fun getAvailableEffects(
        handle: Long,
    ): List<uniffi.monogram_mtproto.MessageEffectDto> =
        uniffi.monogram_mtproto.getAvailableEffects(handle.toULong())

    override fun sendTextWithEffect(
        handle: Long,
        chatId: Long,
        text: String,
        replyToMsgId: Int,
        topMsgId: Int,
        entitiesJson: String?,
        randomId: Long,
        effectId: Long,
        webpageUrl: String?,
    ): MessageDto = uniffi.monogram_mtproto.sendTextWithEffect(
        handle.toULong(), chatId, text, replyToMsgId, topMsgId, entitiesJson, randomId, effectId,
        webpageUrl,
    )

    override fun sendMediaItems(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long?,
        waveform: ByteArray?,
    ): List<MessageDto> = uniffi.monogram_mtproto.sendMediaItems(
        handle.toULong(), chatId, items, replyToMsgId, topMsgId, effectId, waveform,
    )

    override fun sendMediaItemsWithOptions(
        handle: Long,
        chatId: Long,
        items: List<UploadItemDto>,
        replyToMsgId: Int,
        topMsgId: Int,
        effectId: Long?,
        options: uniffi.monogram_mtproto.SendOptions,
    ): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        uniffi.monogram_mtproto.sendMediaItemsWithOptions(
            handle.toULong(), chatId, items, replyToMsgId, topMsgId, effectId, options,
        )

    override fun createStickerSet(
        handle: Long,
        title: String,
        shortName: String,
        path: String,
        mimeType: String,
        emoji: String,
        emojis: Boolean,
        randomId: Long,
    ): uniffi.monogram_mtproto.CreatedStickerSetDto =
        uniffi.monogram_mtproto.createStickerSet(
            handle.toULong(), title, shortName, path, mimeType, emoji, emojis, randomId,
        )

    override fun addStickerToSet(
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
        uniffi.monogram_mtproto.addStickerToSet(
            handle.toULong(), setId, setAccessHash, shortName, path, mimeType, emoji, emojis,
            randomId,
        )
    override fun getStarsStatus(handle: Long, peerId: Long, ton: Boolean): uniffi.monogram_mtproto.StarsStatusDto =
        uniffi.monogram_mtproto.getStarsStatus(handle.toULong(), peerId, ton)

    override fun getStarsTransactions(handle: Long, peerId: Long, ton: Boolean, inbound: Boolean, outbound: Boolean, offset: String, limit: Int): uniffi.monogram_mtproto.StarsStatusDto =
        uniffi.monogram_mtproto.getStarsTransactions(handle.toULong(), peerId, ton, inbound, outbound, offset, limit)

    override fun getStarsSubscriptions(handle: Long, peerId: Long, offset: String): uniffi.monogram_mtproto.StarsStatusDto =
        uniffi.monogram_mtproto.getStarsSubscriptions(handle.toULong(), peerId, offset)

    override fun changeStarsSubscription(handle: Long, peerId: Long, subscriptionId: String, canceled: Boolean): Boolean =
        uniffi.monogram_mtproto.changeStarsSubscription(handle.toULong(), peerId, subscriptionId, canceled)

    override fun getStarGifts(handle: Long, hash: Int): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getStarGifts(handle.toULong(), hash)

    override fun getSavedStarGifts(handle: Long, peerId: Long, offset: String, limit: Int, collectionId: Int?): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getSavedStarGifts(handle.toULong(), peerId, offset, limit, collectionId)

    override fun checkCanSendGift(handle: Long, giftId: Long): String =
        uniffi.monogram_mtproto.checkCanSendGift(handle.toULong(), giftId)

    override fun upgradeStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, keepOriginalDetails: Boolean): Unit =
        uniffi.monogram_mtproto.upgradeStarGift(handle.toULong(), peerId, msgId, savedId, slug, keepOriginalDetails)

    override fun saveStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, unsave: Boolean): Boolean =
        uniffi.monogram_mtproto.saveStarGift(handle.toULong(), peerId, msgId, savedId, slug, unsave)

    override fun convertStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String): Boolean =
        uniffi.monogram_mtproto.convertStarGift(handle.toULong(), peerId, msgId, savedId, slug)

    override fun deleteStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String): Boolean =
        uniffi.monogram_mtproto.deleteStarGift(handle.toULong(), peerId, msgId, savedId, slug)

    override fun transferStarGift(handle: Long, peerId: Long, msgId: Int, savedId: Long, slug: String, toPeerId: Long): Unit =
        uniffi.monogram_mtproto.transferStarGift(handle.toULong(), peerId, msgId, savedId, slug, toPeerId)

    override fun getStarGiftCollections(handle: Long, peerId: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getStarGiftCollections(handle.toULong(), peerId)

    override fun createStarGiftCollection(handle: Long, peerId: Long, title: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.createStarGiftCollection(handle.toULong(), peerId, title)

    override fun deleteStarGiftCollection(handle: Long, peerId: Long, collectionId: Int): Boolean =
        uniffi.monogram_mtproto.deleteStarGiftCollection(handle.toULong(), peerId, collectionId)

    override fun renameStarGiftCollection(handle: Long, peerId: Long, collectionId: Int, title: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.renameStarGiftCollection(handle.toULong(), peerId, collectionId, title)

    override fun reorderStarGiftCollections(handle: Long, peerId: Long, order: List<Int>): Boolean =
        uniffi.monogram_mtproto.reorderStarGiftCollections(handle.toULong(), peerId, order)

    override fun getPaymentForm(handle: Long, peerId: Long, msgId: Int, slug: String): uniffi.monogram_mtproto.PaymentFormDto =
        uniffi.monogram_mtproto.getPaymentForm(handle.toULong(), peerId, msgId, slug)

    override fun validateRequestedInfo(handle: Long, peerId: Long, msgId: Int, slug: String, save: Boolean, name: String, phone: String, email: String, streetLine1: String, streetLine2: String, city: String, region: String, countryIso2: String, postCode: String): uniffi.monogram_mtproto.ValidatedInfoDto =
        uniffi.monogram_mtproto.validateRequestedInfo(handle.toULong(), peerId, msgId, slug, save, name, phone, email, streetLine1, streetLine2, city, region, countryIso2, postCode)

    override fun sendStarsPaymentForm(handle: Long, formId: Long, peerId: Long, msgId: Int, slug: String): uniffi.monogram_mtproto.PaymentResultDto =
        uniffi.monogram_mtproto.sendStarsPaymentForm(handle.toULong(), formId, peerId, msgId, slug)

    override fun sendPaymentForm(handle: Long, formId: Long, peerId: Long, msgId: Int, slug: String, requestedInfoId: String?, shippingOptionId: String?, savedCredentialsId: String, password: String, tipAmount: Long): uniffi.monogram_mtproto.PaymentResultDto =
        uniffi.monogram_mtproto.sendPaymentForm(handle.toULong(), formId, peerId, msgId, slug, requestedInfoId, shippingOptionId, savedCredentialsId, password, tipAmount)

    override fun getPaymentReceipt(handle: Long, peerId: Long, msgId: Int): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.getPaymentReceipt(handle.toULong(), peerId, msgId)

    override fun getSavedPaymentInfo(handle: Long): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.getSavedPaymentInfo(handle.toULong())

    override fun clearSavedPaymentInfo(handle: Long, credentials: Boolean, info: Boolean): Boolean =
        uniffi.monogram_mtproto.clearSavedPaymentInfo(handle.toULong(), credentials, info)

    override fun getPremiumPromo(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getPremiumPromo(handle.toULong())

    override fun checkGiftCode(handle: Long, slug: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.checkGiftCode(handle.toULong(), slug)

    override fun applyGiftCode(handle: Long, slug: String): Unit =
        uniffi.monogram_mtproto.applyGiftCode(handle.toULong(), slug)

    override fun getQuickReplies(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getQuickReplies(handle.toULong())

    override fun getQuickReplyMessages(handle: Long, shortcutId: Int): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getQuickReplyMessages(handle.toULong(), shortcutId)

    override fun getBusinessSettings(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getBusinessSettings(handle.toULong())

    override fun editQuickReplyShortcut(handle: Long, shortcutId: Int, shortcut: String): Boolean =
        uniffi.monogram_mtproto.editQuickReplyShortcut(handle.toULong(), shortcutId, shortcut)

    override fun deleteQuickReplyShortcut(handle: Long, shortcutId: Int): Boolean =
        uniffi.monogram_mtproto.deleteQuickReplyShortcut(handle.toULong(), shortcutId)

    override fun reorderQuickReplies(handle: Long, order: List<Int>): Boolean =
        uniffi.monogram_mtproto.reorderQuickReplies(handle.toULong(), order)

    override fun sendQuickReplyMessages(handle: Long, peerId: Long, shortcutId: Int, messageIds: List<Int>, randomIds: List<Long>): Unit =
        uniffi.monogram_mtproto.sendQuickReplyMessages(handle.toULong(), peerId, shortcutId, messageIds, randomIds)

    override fun deleteQuickReplyMessages(handle: Long, shortcutId: Int, messageIds: List<Int>): Unit =
        uniffi.monogram_mtproto.deleteQuickReplyMessages(handle.toULong(), shortcutId, messageIds)

    override fun updateBusinessGreeting(handle: Long, shortcutId: Int, noActivityDays: Int, clear: Boolean, confirmAllPrivateChats: Boolean): Boolean =
        uniffi.monogram_mtproto.updateBusinessGreeting(handle.toULong(), shortcutId, noActivityDays, clear, confirmAllPrivateChats)

    override fun updateBusinessAway(handle: Long, shortcutId: Int, schedule: String, offlineOnly: Boolean, clear: Boolean, confirmAllPrivateChats: Boolean): Boolean =
        uniffi.monogram_mtproto.updateBusinessAway(handle.toULong(), shortcutId, schedule, offlineOnly, clear, confirmAllPrivateChats)

    override fun updateBusinessWorkHours(handle: Long, timezoneId: String, weeklyOpen: String, clear: Boolean): Boolean =
        uniffi.monogram_mtproto.updateBusinessWorkHours(handle.toULong(), timezoneId, weeklyOpen, clear)

    override fun updateBusinessLocation(handle: Long, latitude: Double, longitude: Double, address: String, clear: Boolean): Boolean =
        uniffi.monogram_mtproto.updateBusinessLocation(handle.toULong(), latitude, longitude, address, clear)

    override fun updateBusinessIntro(handle: Long, title: String, description: String, clear: Boolean): Boolean =
        uniffi.monogram_mtproto.updateBusinessIntro(handle.toULong(), title, description, clear)

    override fun getConnectedBots(handle: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getConnectedBots(handle.toULong())

    override fun updateConnectedBot(handle: Long, botPeerId: Long, rights: String, deleted: Boolean, confirmAllPrivateChats: Boolean): Unit =
        uniffi.monogram_mtproto.updateConnectedBot(handle.toULong(), botPeerId, rights, deleted, confirmAllPrivateChats)

    override fun toggleConnectedBotPaused(handle: Long, peerId: Long, paused: Boolean): Boolean =
        uniffi.monogram_mtproto.toggleConnectedBotPaused(handle.toULong(), peerId, paused)

    override fun disablePeerConnectedBot(handle: Long, peerId: Long): Boolean =
        uniffi.monogram_mtproto.disablePeerConnectedBot(handle.toULong(), peerId)

    override fun getPaidMessagesRevenue(handle: Long, userPeerId: Long, parentPeerId: Long?): Long =
        uniffi.monogram_mtproto.getPaidMessagesRevenue(handle.toULong(), userPeerId, parentPeerId)

    override fun toggleNoPaidMessagesException(handle: Long, userPeerId: Long, requirePayment: Boolean, refundCharged: Boolean, parentPeerId: Long?): Boolean =
        uniffi.monogram_mtproto.toggleNoPaidMessagesException(handle.toULong(), userPeerId, requirePayment, refundCharged, parentPeerId)

    override fun toggleSuggestedPostApproval(handle: Long, peerId: Long, msgId: Int, reject: Boolean, scheduleDate: Int?, rejectComment: String?): Unit =
        uniffi.monogram_mtproto.toggleSuggestedPostApproval(handle.toULong(), peerId, msgId, reject, scheduleDate, rejectComment)

    override fun sendPaidReaction(handle: Long, peerId: Long, msgId: Int, count: Int, anonymous: Boolean, privacyPeerId: Long?): Unit =
        uniffi.monogram_mtproto.sendPaidReaction(handle.toULong(), peerId, msgId, count, anonymous, privacyPeerId)

    override fun togglePaidReactionPrivacy(handle: Long, peerId: Long, msgId: Int, anonymous: Boolean, privacyPeerId: Long?): Boolean =
        uniffi.monogram_mtproto.togglePaidReactionPrivacy(handle.toULong(), peerId, msgId, anonymous, privacyPeerId)


    override fun sendPaidMediaUpload(handle: Long, peerId: Long, starsAmount: Long, item: uniffi.monogram_mtproto.UploadItemDto, payload: String): Unit =
        uniffi.monogram_mtproto.sendPaidMediaUpload(handle.toULong(), peerId, starsAmount, item, payload)

    override fun requestBotWebView(handle: Long, peerId: Long, botPeerId: Long, mode: String, url: String, startParam: String, appShortName: String, platform: String): uniffi.monogram_mtproto.WebViewDto =
        uniffi.monogram_mtproto.requestBotWebView(handle.toULong(), peerId, botPeerId, mode, url, startParam, appShortName, platform)

    override fun sendWebViewData(handle: Long, botPeerId: Long, buttonText: String, data: String): Unit =
        uniffi.monogram_mtproto.sendWebViewData(handle.toULong(), botPeerId, buttonText, data)

    override fun getBotApp(handle: Long, botPeerId: Long, shortName: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.getBotApp(handle.toULong(), botPeerId, shortName)

    override fun getBotMenuButton(handle: Long, botPeerId: Long): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.getBotMenuButton(handle.toULong(), botPeerId)

    override fun getGameHighScores(handle: Long, peerId: Long, msgId: Int, userPeerId: Long): List<uniffi.monogram_mtproto.CommerceRowDto> =
        uniffi.monogram_mtproto.getGameHighScores(handle.toULong(), peerId, msgId, userPeerId)

    override fun getGameCallbackUrl(handle: Long, peerId: Long, msgId: Int): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.getGameCallbackUrl(handle.toULong(), peerId, msgId)

    override fun requestUrlAuth(handle: Long, peerId: Long, msgId: Int, buttonId: Int, url: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.requestUrlAuth(handle.toULong(), peerId, msgId, buttonId, url)

    override fun acceptUrlAuth(handle: Long, peerId: Long, msgId: Int, buttonId: Int, url: String, writeAllowed: Boolean, sharePhoneNumber: Boolean): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.acceptUrlAuth(handle.toULong(), peerId, msgId, buttonId, url, writeAllowed, sharePhoneNumber)

    override fun declineUrlAuth(handle: Long, url: String): Boolean =
        uniffi.monogram_mtproto.declineUrlAuth(handle.toULong(), url)

    override fun getStarGiftPaymentForm(handle: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): uniffi.monogram_mtproto.PaymentFormDto =
        uniffi.monogram_mtproto.getStarGiftPaymentForm(handle.toULong(), peerId, giftId, message, hideName, includeUpgrade)

    override fun sendStarGiftForm(handle: Long, formId: Long, peerId: Long, giftId: Long, message: String, hideName: Boolean, includeUpgrade: Boolean): uniffi.monogram_mtproto.PaymentResultDto =
        uniffi.monogram_mtproto.sendStarGiftForm(handle.toULong(), formId, peerId, giftId, message, hideName, includeUpgrade)

    override fun updateStarGiftCollectionGifts(handle: Long, peerId: Long, collectionId: Int, add: Boolean, msgId: Int, savedId: Long, slug: String): uniffi.monogram_mtproto.CommerceRowDto =
        uniffi.monogram_mtproto.updateStarGiftCollectionGifts(handle.toULong(), peerId, collectionId, add, msgId, savedId, slug)

    override fun createQuickReply(handle: Long, shortcut: String, message: String): Unit =
        uniffi.monogram_mtproto.createQuickReply(handle.toULong(), shortcut, message)

    override fun updatePaidMessagesPrice(handle: Long, peerId: Long, stars: Long, broadcastMessagesAllowed: Boolean): Unit =
        uniffi.monogram_mtproto.updatePaidMessagesPrice(handle.toULong(), peerId, stars, broadcastMessagesAllowed)
    override fun getGroupManageSettings(handle: Long, chatId: Long): GroupManageSettingsDto =
        nativeGetGroupManageSettings(handle.toULong(), chatId)

    override fun setSlowMode(handle: Long, chatId: Long, seconds: Int): Unit =
        nativeSetSlowMode(handle.toULong(), chatId, seconds)

    override fun setSignatures(handle: Long, chatId: Long, enabled: Boolean, profiles: Boolean): Unit =
        nativeSetSignatures(handle.toULong(), chatId, enabled, profiles)

    override fun getDiscussionGroups(handle: Long, chatId: Long): List<PeerRefDto> =
        nativeGetDiscussionGroups(handle.toULong(), chatId)

    override fun setDiscussionGroup(handle: Long, chatId: Long, groupChatId: Long): Unit =
        nativeSetDiscussionGroup(handle.toULong(), chatId, groupChatId)

    override fun setDirectMessagesPrice(handle: Long, chatId: Long, stars: Long, broadcastAllowed: Boolean): Unit =
        nativeSetDirectMessagesPrice(handle.toULong(), chatId, stars, broadcastAllowed)

    override fun setNoForwards(handle: Long, chatId: Long, enabled: Boolean): Unit =
        nativeSetNoForwards(handle.toULong(), chatId, enabled)

    override fun setPreHistoryHidden(handle: Long, chatId: Long, enabled: Boolean): Unit =
        nativeSetPreHistoryHidden(handle.toULong(), chatId, enabled)

    override fun setGroupHistoryTtl(handle: Long, chatId: Long, period: Int): Unit =
        nativeSetGroupHistoryTtl(handle.toULong(), chatId, period)

    override fun setJoinRequest(handle: Long, chatId: Long, enabled: Boolean, applyToInvites: Boolean): Unit =
        nativeSetJoinRequest(handle.toULong(), chatId, enabled, applyToInvites)

    override fun setAntiSpam(handle: Long, chatId: Long, enabled: Boolean): Unit =
        nativeSetAntiSpam(handle.toULong(), chatId, enabled)

    override fun setAvailableReactions(handle: Long, chatId: Long, mode: String, reactions: List<String>, limit: Int, allowCustom: Boolean, paidEnabled: Boolean?): Unit =
        nativeSetAvailableReactions(handle.toULong(), chatId, mode, reactions, limit, allowCustom, paidEnabled)

    override fun setChannelEmojiStatus(handle: Long, chatId: Long, documentId: Long): Unit =
        nativeSetChannelEmojiStatus(handle.toULong(), chatId, documentId)

    override fun setChannelColor(handle: Long, chatId: Long, forProfile: Boolean, color: Int, backgroundEmojiId: Long): Unit =
        nativeSetChannelColor(handle.toULong(), chatId, forProfile, color, backgroundEmojiId)

    override fun getBannedParticipants(handle: Long, chatId: Long, kicked: Boolean, offset: Int, limit: Int): BannedParticipantsDto =
        nativeGetBannedParticipants(handle.toULong(), chatId, kicked, offset, limit)

    override fun deleteGroupOrChannel(handle: Long, chatId: Long): Unit =
        nativeDeleteGroupOrChannel(handle.toULong(), chatId)

    override fun getWelcomeMessages(handle: Long, chatId: Long): List<WelcomeMessageDto> =
        nativeGetWelcomeMessages(handle.toULong(), chatId)

    override fun sendWelcomeMessage(handle: Long, chatId: Long, message: String): Unit =
        nativeSendWelcomeMessage(handle.toULong(), chatId, message)

    override fun deleteWelcomeMessage(handle: Long, chatId: Long, messageId: Int): Unit =
        nativeDeleteWelcomeMessage(handle.toULong(), chatId, messageId)

    override fun deleteAllWelcomeMessages(handle: Long, chatId: Long): Unit =
        nativeDeleteAllWelcomeMessages(handle.toULong(), chatId)

    override fun createGroupCall(handle: Long, chatId: Long, title: String?, scheduleDate: Int, rtmp: Boolean): GroupCallDto =
        nativeCreateGroupCall(handle.toULong(), chatId, title, scheduleDate, rtmp)

    override fun getGroupCall(handle: Long, callId: Long, callAccessHash: Long, limit: Int): GroupCallDto =
        nativeGetGroupCall(handle.toULong(), callId, callAccessHash, limit)

    override fun getGroupCallParticipants(handle: Long, callId: Long, callAccessHash: Long, offset: String, limit: Int): GroupCallParticipantsDto =
        nativeGetGroupCallParticipants(handle.toULong(), callId, callAccessHash, offset, limit)

    override fun startScheduledGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit =
        nativeStartScheduledGroupCall(handle.toULong(), callId, callAccessHash)

    override fun discardGroupCall(handle: Long, callId: Long, callAccessHash: Long): Unit =
        nativeDiscardGroupCall(handle.toULong(), callId, callAccessHash)

    override fun editGroupCallTitle(handle: Long, callId: Long, callAccessHash: Long, title: String): Unit =
        nativeEditGroupCallTitle(handle.toULong(), callId, callAccessHash, title)

    override fun setGroupCallSettings(handle: Long, callId: Long, callAccessHash: Long, joinMuted: Boolean?, messagesEnabled: Boolean?, resetInviteHash: Boolean): Unit =
        nativeSetGroupCallSettings(handle.toULong(), callId, callAccessHash, joinMuted, messagesEnabled, resetInviteHash)

    override fun setGroupCallRecord(handle: Long, callId: Long, callAccessHash: Long, start: Boolean, video: Boolean, title: String?): Unit =
        nativeSetGroupCallRecord(handle.toULong(), callId, callAccessHash, start, video, title)

    override fun editGroupCallParticipant(handle: Long, callId: Long, callAccessHash: Long, peerId: Long, muted: Boolean?, raiseHand: Boolean?, volume: Int?, videoStopped: Boolean?): Unit =
        nativeEditGroupCallParticipant(handle.toULong(), callId, callAccessHash, peerId, muted, raiseHand, volume, videoStopped)

    override fun inviteToGroupCall(handle: Long, callId: Long, callAccessHash: Long, userIds: List<Long>): Unit =
        nativeInviteToGroupCall(handle.toULong(), callId, callAccessHash, userIds)

    override fun joinGroupCall(handle: Long, callId: Long, callAccessHash: Long, joinAsId: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): GroupCallConnectionDto =
        nativeJoinGroupCall(handle.toULong(), callId, callAccessHash, joinAsId, muted, videoStopped, paramsJson)

    override fun leaveGroupCall(handle: Long, callId: Long, callAccessHash: Long, source: Int): Unit =
        nativeLeaveGroupCall(handle.toULong(), callId, callAccessHash, source)

    override fun createConferenceCall(handle: Long, muted: Boolean, videoStopped: Boolean, paramsJson: String): ConferenceCallDto =
        nativeCreateConferenceCall(handle.toULong(), muted, videoStopped, paramsJson)

    override fun inviteConferenceCallParticipant(handle: Long, callId: Long, callAccessHash: Long, userId: Long, video: Boolean): Unit =
        nativeInviteConferenceCallParticipant(handle.toULong(), callId, callAccessHash, userId, video)

    override fun getRtmpUrl(handle: Long, chatId: Long, revoke: Boolean): RtmpUrlDto =
        nativeGetRtmpUrl(handle.toULong(), chatId, revoke)

    override fun getGroupCallJoinAs(handle: Long, chatId: Long): List<PeerRefDto> =
        nativeGetGroupCallJoinAs(handle.toULong(), chatId)

    override fun saveGroupCallJoinAs(handle: Long, chatId: Long, joinAsId: Long): Unit =
        nativeSaveGroupCallJoinAs(handle.toULong(), chatId, joinAsId)

    override fun setGroupCallStartSubscription(handle: Long, callId: Long, callAccessHash: Long, subscribed: Boolean): Unit =
        nativeSetGroupCallStartSubscription(handle.toULong(), callId, callAccessHash, subscribed)

    override fun getChatStats(handle: Long, chatId: Long, broadcast: Boolean): ChatStatsDto =
        nativeGetChatStats(handle.toULong(), chatId, broadcast)

    override fun getAdminLog(handle: Long, chatId: Long, query: String, filter: String, maxId: Long, limit: Int): AdminLogPageDto =
        nativeGetAdminLog(handle.toULong(), chatId, query, filter, maxId, limit)

    override fun getSendAsPeers(handle: Long, chatId: Long): List<PeerRefDto> =
        nativeGetSendAsPeers(handle.toULong(), chatId)

    override fun saveDefaultSendAs(handle: Long, chatId: Long, sendAsId: Long): Unit =
        nativeSaveDefaultSendAs(handle.toULong(), chatId, sendAsId)

    override fun sendTextMessageSendAs(handle: Long, chatId: Long, text: String, replyToMsgId: Int, entitiesJson: String?, topMsgId: Int, webpageUrl: String?, clientRandomId: Long, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): uniffi.monogram_mtproto.OutgoingMessageResult =
        uniffi.monogram_mtproto.sendTextMessageSendAs(handle.toULong(), chatId, text, replyToMsgId, entitiesJson, topMsgId, webpageUrl, clientRandomId, options, sendAsId)

    override fun sendDiceSendAs(handle: Long, chatId: Long, emoticon: String, replyToMsgId: Int, topMsgId: Int, clientRandomId: Long, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): uniffi.monogram_mtproto.OutgoingMessageResult =
        uniffi.monogram_mtproto.sendDiceSendAs(handle.toULong(), chatId, emoticon, replyToMsgId, topMsgId, clientRandomId, options, sendAsId)

    override fun sendMediaItemsSendAs(handle: Long, chatId: Long, items: List<UploadItemDto>, replyToMsgId: Int, topMsgId: Int, options: uniffi.monogram_mtproto.SendOptions, sendAsId: Long): List<uniffi.monogram_mtproto.OutgoingMessageResult> =
        uniffi.monogram_mtproto.sendMediaItemsSendAs(handle.toULong(), chatId, items, replyToMsgId, topMsgId, options, sendAsId)

    override fun getRequestPeerButton(handle: Long, chatId: Long, msgId: Int, buttonIndex: Int, buttonText: String): uniffi.monogram_mtproto.RequestPeerButtonDto =
        uniffi.monogram_mtproto.getRequestPeerButton(handle.toULong(), chatId, msgId, buttonIndex, buttonText)

    override fun getRequestPeerTargetFlags(handle: Long, botPeerId: Long, peerIds: List<Long>, needPremium: Boolean, needCreator: Boolean, needHasUsername: Boolean, needBotParticipant: Boolean): List<uniffi.monogram_mtproto.RequestPeerTargetDto> =
        uniffi.monogram_mtproto.getRequestPeerTargetFlags(handle.toULong(), botPeerId, peerIds, needPremium, needCreator, needHasUsername, needBotParticipant)

    override fun sendBotRequestedPeer(handle: Long, chatId: Long, msgId: Int, buttonId: Int, peerIds: List<Long>): Unit =
        uniffi.monogram_mtproto.sendBotRequestedPeer(handle.toULong(), chatId, msgId, buttonId, peerIds)

    override fun allowBotSendMessage(handle: Long, botPeerId: Long): Boolean =
        uniffi.monogram_mtproto.allowBotSendMessage(handle.toULong(), botPeerId)

    override fun invokeWebViewCustomMethod(handle: Long, botPeerId: Long, customMethod: String, paramsJson: String): String =
        uniffi.monogram_mtproto.invokeWebViewCustomMethod(handle.toULong(), botPeerId, customMethod, paramsJson)

    override fun prolongWebView(handle: Long, peerId: Long, botPeerId: Long, queryId: Long): Boolean =
        uniffi.monogram_mtproto.prolongWebView(handle.toULong(), peerId, botPeerId, queryId)

    override fun setOwnEmojiStatus(handle: Long, documentId: Long, until: Int): Boolean =
        uniffi.monogram_mtproto.setOwnEmojiStatus(handle.toULong(), documentId, until)

    override fun sendPreparedInlineMessage(handle: Long, peerId: Long, botPeerId: Long, preparedId: String): Unit =
        uniffi.monogram_mtproto.sendPreparedInlineMessage(handle.toULong(), peerId, botPeerId, preparedId)

    override fun getSimilarChannels(handle: Long, chatId: Long): List<PeerRefDto> =
        nativeGetSimilarChannels(handle.toULong(), chatId)

    override fun getBoostStatus(handle: Long, chatId: Long): BoostStatusDto =
        nativeGetBoostStatus(handle.toULong(), chatId)

    override fun getBoostsList(handle: Long, chatId: Long, offset: String, limit: Int): BoostListDto =
        nativeGetBoostsList(handle.toULong(), chatId, offset, limit)

    override fun applyBoost(handle: Long, chatId: Long, slots: List<Int>): List<MyBoostDto> =
        nativeApplyBoost(handle.toULong(), chatId, slots)

    override fun getMyBoosts(handle: Long): List<MyBoostDto> =
        nativeGetMyBoosts(handle.toULong())

    override fun launchPrepaidGiveaway(handle: Long, chatId: Long, giveawayId: Long, stars: Long, quantity: Int, months: Int, untilDate: Int, onlyNewSubscribers: Boolean, winnersAreVisible: Boolean, prizeDescription: String?): Unit =
        nativeLaunchPrepaidGiveaway(handle.toULong(), chatId, giveawayId, stars, quantity, months, untilDate, onlyNewSubscribers, winnersAreVisible, prizeDescription)

    override fun getStarsGiveawayOptions(handle: Long): List<GiveawayOptionDto> =
        nativeGetStarsGiveawayOptions(handle.toULong())

    override fun getStarsStatus(handle: Long, chatId: Long): GroupStarsStatusDto =
        nativeGetGroupStarsStatus(handle.toULong(), chatId)

    override fun getStarsTransactions(handle: Long, chatId: Long, offset: String, limit: Int, inbound: Boolean): GroupStarsStatusDto =
        nativeGetGroupStarsTransactions(handle.toULong(), chatId, offset, limit, inbound)

    override fun getStarsRevenue(handle: Long, chatId: Long): StarsRevenueDto =
        nativeGetStarsRevenue(handle.toULong(), chatId)

    override fun getStarsWithdrawalUrl(handle: Long, chatId: Long, password: String): String =
        nativeGetStarsWithdrawalUrl(handle.toULong(), chatId, password)

    override fun getConnectedStarRefBots(handle: Long, chatId: Long): List<StarRefBotDto> =
        nativeGetConnectedStarRefBots(handle.toULong(), chatId)

    override fun getSuggestedStarRefBots(handle: Long, chatId: Long): List<SuggestedStarRefDto> =
        nativeGetSuggestedStarRefBots(handle.toULong(), chatId)

    override fun connectStarRefBot(handle: Long, chatId: Long, botId: Long): List<StarRefBotDto> =
        nativeConnectStarRefBot(handle.toULong(), chatId, botId)

    override fun editConnectedStarRefBot(handle: Long, chatId: Long, link: String, revoked: Boolean): List<StarRefBotDto> =
        nativeEditConnectedStarRefBot(handle.toULong(), chatId, link, revoked)

    override fun sendSuggestedPost(handle: Long, monoforumChatId: Long, message: String, priceStars: Long, scheduleDate: Int): Unit =
        nativeSendSuggestedPost(handle.toULong(), monoforumChatId, message, priceStars, scheduleDate)

    override fun getSuggestedPosts(handle: Long, monoforumChatId: Long, limit: Int): List<SuggestedPostDto> =
        nativeGetSuggestedPosts(handle.toULong(), monoforumChatId, limit)

    override fun setSuggestedPostApproval(handle: Long, monoforumChatId: Long, messageId: Int, approved: Boolean, scheduleDate: Int, rejectComment: String?): Unit =
        nativeSetSuggestedPostApproval(handle.toULong(), monoforumChatId, messageId, approved, scheduleDate, rejectComment)
    override fun reportChat(handle: Long, chatId: Long, reason: String, message: String) =
        nativeReportChat(handle.toULong(), chatId, reason, message)

    override fun reportMessage(
        handle: Long,
        chatId: Long,
        messageId: Int,
        option: ByteArray,
        message: String,
    ) = nativeReportMessage(handle.toULong(), chatId, messageId, option, message)

    override fun getSavedReactionTags(handle: Long) =
        nativeGetSavedReactionTags(handle.toULong())

    override fun updateSavedReactionTag(
        handle: Long,
        emoticon: String,
        documentId: Long,
        title: String?,
    ) = nativeUpdateSavedReactionTag(handle.toULong(), emoticon, documentId, title)

    override fun searchSavedTagMessages(
        handle: Long,
        emoticon: String,
        documentId: Long,
        offsetId: Int,
    ) = nativeSearchSavedTagMessages(handle.toULong(), emoticon, documentId, offsetId)

    override fun getInviteText(handle: Long) = nativeGetInviteText(handle.toULong())

    override fun getFolderTags(handle: Long) = nativeGetFolderTags(handle.toULong())

    override fun setFolderTagsEnabled(handle: Long, enabled: Boolean) =
        nativeSetFolderTagsEnabled(handle.toULong(), enabled)

    override fun setFolderColor(handle: Long, folderId: Int, color: Int?) =
        nativeSetFolderColor(handle.toULong(), folderId, color)

    override fun getSuggestedFolders(handle: Long) =
        nativeGetSuggestedFolders(handle.toULong())

    override fun addSuggestedFolder(handle: Long, title: String) =
        nativeAddSuggestedFolder(handle.toULong(), title)

    override fun setHistoryTtl(handle: Long, chatId: Long, period: Int) =
        nativeSetHistoryTtl(handle.toULong(), chatId, period)

    override fun setChatWallpaper(
        handle: Long,
        chatId: Long,
        wallpaperId: Long,
        accessHash: Long,
        forBoth: Boolean,
        blur: Boolean,
        intensity: Int?,
    ) = nativeSetChatWallpaperBlur(
        handle.toULong(),
        chatId,
        wallpaperId,
        accessHash,
        forBoth,
        blur,
        intensity,
    )

    override fun pinChatInFolder(handle: Long, folderId: Int, chatId: Long, pinned: Boolean) =
        nativePinChatInFolder(handle.toULong(), folderId, chatId, pinned)

    override fun setNotifyMute(handle: Long, chatId: Long, muteUntil: Int) =
        nativeSetNotifyMute(handle.toULong(), chatId, muteUntil)

    override fun sendQuotedReply(
        handle: Long,
        targetChatId: Long,
        sourceChatId: Long,
        sourceMessageId: Int,
        quoteText: String,
        text: String,
        randomId: Long,
    ) = nativeSendQuotedReply(
        handle.toULong(), targetChatId, sourceChatId, sourceMessageId, quoteText, text, randomId,
    )

    override fun getHistoryTtl(handle: Long, chatId: Long) =
        nativeGetHistoryTtl(handle.toULong(), chatId)

    override fun updateFolderMembership(
        handle: Long,
        folderId: Int,
        chatId: Long,
        included: Boolean,
    ) = nativeUpdateFolderMembership(handle.toULong(), folderId, chatId, included)

    override fun getFolderFields(handle: Long, folderId: Int) =
        nativeGetFolderFields(handle.toULong(), folderId)

    override fun restoreFolderFields(
        handle: Long,
        folderId: Int,
        color: Int?,
        emoticon: String,
        titleNoanimate: Boolean,
    ) = nativeRestoreFolderFields(
        handle.toULong(), folderId, color, emoticon, titleNoanimate,
    )
}
