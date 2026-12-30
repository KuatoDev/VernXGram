package id.vern.zetagram.root

import android.content.Context

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.doOnStart
import com.arkivanov.essenty.lifecycle.doOnStop
import com.arkivanov.mvikotlin.core.store.StoreFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import id.vern.zetagram.BuildConfig
import id.vern.zetagram.MonogramApp.PendingAccountAuthorization
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.SecretChatGateway
import id.vern.zetagram.secret.SecretChatManager
import id.vern.zetagram.core.common.push.NotificationLocalStore
import id.vern.zetagram.core.common.push.PushRegistration
import id.vern.zetagram.core.common.telegram.TelegramLink
import id.vern.zetagram.core.common.telegram.parseTelegramLink
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.markup.NativeMarkupParser
import id.vern.zetagram.core.models.AccountState
import id.vern.zetagram.core.models.AuthSession
import id.vern.zetagram.core.models.InvitePreview
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.SharedFolderPreview
import id.vern.zetagram.core.models.requiresForwardPhotoRight
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.ImageCache
import id.vern.zetagram.core.ui.media.MediaPlaybackHolder
import id.vern.zetagram.feature.auth.AuthComponent
import id.vern.zetagram.feature.call.CallComponent
import id.vern.zetagram.feature.call.CallHistoryComponent
import id.vern.zetagram.feature.call.CallRatingState
import id.vern.zetagram.feature.call.CallSession
import id.vern.zetagram.feature.call.CallState
import id.vern.zetagram.feature.call.isLive
import id.vern.zetagram.feature.call.isVideo
import id.vern.zetagram.feature.call.peerIdOrNull
import id.vern.zetagram.feature.chats.AccountMenuItem
import id.vern.zetagram.feature.chats.ChatsComponent
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.HISTORY_FIRST_LIMIT
import id.vern.zetagram.feature.dialog.clearDialogMemory
import id.vern.zetagram.feature.dialog.scheduled.ScheduledQueueComponent
import id.vern.zetagram.feature.dialog.ui.stopAudioMessagePlayback
import id.vern.zetagram.feature.folders.FoldersComponent
import id.vern.zetagram.feature.profile.ProfileComponent
import id.vern.zetagram.feature.settings.SettingsAccountDetails
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.SettingsPage
import id.vern.zetagram.feature.settings.ui.ProxySession
import id.vern.zetagram.network.bridge.BridgedMtprotoClient
import id.vern.zetagram.network.bridge.DurableUpdateSink
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.discardPreparedDialogHistory
import id.vern.zetagram.network.http.MediaRepository

class RootComponent(
    componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val client: MtprotoClient,
    private val warmup: OfflineWarmup?,
    private val sessionStore: SessionMetadataStore?,
    private val mediaRepository: MediaRepository?,
    startOnHome: Boolean,
    accountSwitchDestination: Config? = null,
    private val accountState: AccountState = AccountState(),
    private val pushRegistration: PushRegistration? = null,
    private val notificationLocal: NotificationLocalStore? = null,
    private val onIncomingShareConsumed: () -> Unit = {},
    private val bubbleChatId: Long? = null,
    private val liveLocations: LiveLocationRuntime? = null,
    private val onRootBack: () -> Unit = {},
    private val onAccountAuthorized: suspend (AuthSession) -> Boolean = { true },
    private val onAccountLoggedOut: suspend () -> Unit = {},
    private val onAccountWorkStop: suspend () -> Unit = {},
    private val onAccountWorkResume: () -> Unit = {},
    private val onBeginAddAccount: suspend () -> PendingAccountAuthorization = { error("Add account unavailable") },
    private val onAdditionalAccountAuthorized: suspend (AuthSession, PendingAccountAuthorization) -> Boolean =
        { _, _ -> true },
    private val onDiscardAddAccount: suspend (PendingAccountAuthorization) -> Unit = {},
    private var accountUserIds: List<Long> = emptyList(),
    private var activeAccountUserId: Long? = null,
    private var activeAccountDcId: Int? = null,
    private val loadAccountMenuItems: (suspend () -> List<AccountMenuItem>)? = null,
    private val loadAccountDetails: suspend (Long, suspend (SettingsAccountDetails) -> Unit) -> Unit = { _, _ -> },
    private val onSwitchAccount: suspend (Long) -> Unit = {},
    private val onRemoveAccount: suspend (Long) -> Unit = {},
    private val appContext: Context? = null,
) : ComponentContext by componentContext {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // One call session per account client, shared with the push
    // coordinator so a push-woken call is the call this root answers;
    // bubbles never ring or place calls.
    private val callSession: CallSession? = if (appContext != null && bubbleChatId == null) {
        CallSession.obtain(appContext, client, sessionStore, mediaRepository)
    } else {
        null
    }
    private val accountMenu =
        MutableStateFlow<List<AccountMenuItem>?>(
            if (loadAccountMenuItems == null || accountUserIds.isEmpty()) emptyList() else null,
        )
    internal val accountMenuItems = accountMenu.asStateFlow()

    private val inviteLink = MutableStateFlow<InviteLinkState?>(null)
    internal val inviteLinkState = inviteLink.asStateFlow()
    private var accountMenuJob: Job? = null
    private var pendingAdditionalAuthorization: PendingAccountAuthorization? = null

    internal fun loadAccountMenuAfterDraw() {
        val load = loadAccountMenuItems ?: return
        if (accountMenu.value != null || accountMenuJob?.isActive == true) return
        accountMenuJob = scope.launch {
            accountMenu.value =
                try {
                    load()
                        .filter { it.userId in accountUserIds }
                        .map { it.copy(active = it.userId == activeAccountUserId) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    AppLog.warn("account", "account information unavailable")
                    emptyList()
                }
        }
    }

    fun beginAddAccount() {
        if (pendingAdditionalAuthorization != null) return
        if (stack.value.items.any { it.configuration == Config.AddAccount }) return
        scope.launch {
            if (pendingAdditionalAuthorization != null) return@launch
            pendingAdditionalAuthorization = onBeginAddAccount()
            navigation.navigate { configurations ->
                if (configurations.any { it == Config.AddAccount }) {
                    configurations
                } else {
                    configurations + Config.AddAccount
                }
            }
        }
    }

    private val navigation = StackNavigation<Config>()
    private val peerStatusTracker = PeerStatusUpdateTracker()
    private var expiringSession = false
    private var rootForeground =
        lifecycle.state == Lifecycle.State.STARTED || lifecycle.state == Lifecycle.State.RESUMED
    private var accountFlagsVersion = 0L
    private var listDetailVisible = false
    private val incomingShareState = MutableStateFlow<IncomingShare?>(null)
    val incomingShare: kotlinx.coroutines.flow.StateFlow<IncomingShare?> = incomingShareState
    private var pendingIncomingShare: IncomingShare?
        get() = incomingShareState.value
        set(value) {
            incomingShareState.value = value
        }

    fun accountSwitchDestination(): Config {
        val active = stack.value.active
        val page =
            (active.instance as? Child.Settings)?.component?.pages?.value?.active?.configuration
        return accountSwitchDestination(active.configuration, page)
    }

    fun setListDetailVisible(visible: Boolean) {
        listDetailVisible = visible
    }

    internal val proxySession: ProxySession = ClientProxySession(client)

    fun openFromNotification(
        chatId: Long,
        messageId: Int = 0,
        threadTopMsgId: Int = 0,
        openSecretChat: Boolean = false,
    ) {
        if (stack.value.active.configuration.isAuthArea()) {
            return
        }
        if (ChatLock.blocksOpen(chatId)) {
            ChatLock.requestUnlock(chatId)
            return
        }
        AppLog.api("notify", "open chat=$chatId")
        pushRegistration?.onVisibleChat(chatId)
        val destination =
            Config.Dialog(
                chatId,
                jumpToMessageId = messageId,
                threadTopMsgId = threadTopMsgId,
                // A topic id only exists on forums; seed it so the dialog does
                // not flash the topic list while forum state resolves.
                isForum = true.takeIf { threadTopMsgId > 0 },
                openSecretChat = openSecretChat,
            )
        if (bubbleChatId != null) {
            navigation.replaceAll(destination)
            return
        }
        navigation.navigate { configurations ->
            // A secret-chat notice must land in the secret chatroom even
            // when the plain dialog for the peer is already in the stack.
            val base =
                if (openSecretChat) {
                    configurations.filterNot {
                        it is Config.Dialog && it.chatId == chatId
                    }
                } else {
                    configurations
                }
            chatSelectionStack(base, destination, listDetailVisible)
        }
    }

    fun openChatForPlayback(
        chatId: Long,
        messageId: Int = 0,
    ) {
        if (stack.value.active.configuration.isAuthArea()) {
            return
        }
        if (ChatLock.blocksOpen(chatId)) {
            ChatLock.requestUnlock(chatId)
            return
        }
        navigation.navigate { configurations ->
            chatSelectionStack(
                configurations,
                Config.Dialog(chatId, jumpToMessageId = messageId),
                listDetailVisible,
            )
        }
    }

    fun openIncomingShare(share: IncomingShare) {
        if (share.isEmpty()) return
        pendingIncomingShare = share
        if (!stack.value.active.configuration.isAuthArea()) {
            openRecipientPicker(RecipientRequest(share = share))
            pendingIncomingShare = null
            onIncomingShareConsumed()
        }
    }

    private fun openRecipientPicker(request: RecipientRequest) {
        navigation.navigate { configurations ->
            configurations.filterNot { it is Config.Recipients } + Config.Recipients(request)
        }
    }

    fun hasIncomingShare(): Boolean =
        pendingIncomingShare != null || stack.value.items.any { item ->
            (item.configuration as? Config.Dialog)?.incomingShare != null || (item.configuration as? Config.Recipients)?.request?.share != null
        }

    fun cancelIncomingShare() {
        pendingIncomingShare = null
        onIncomingShareConsumed()
    }

    private fun openChatFromList(
        peer: PeerId,
        forum: Boolean,
        messageId: Int = 0,
        replyToMessageId: Int = 0,
        threadTopMsgId: Int = 0,
    ) {
        if (ChatLock.blocksOpen(peer.value)) {
            ChatLock.requestUnlock(peer.value)
            return
        }
        val destination = Config.Dialog(
            chatId = peer.value,
            isForum = forum,
            jumpToMessageId = messageId,
            replyToMessageId = replyToMessageId,
            threadTopMsgId = threadTopMsgId,
        )
        navigation.navigate { configurations ->
            chatSelectionStack(configurations, destination, listDetailVisible)
        }
    }

    /**
     * Opens a peer's profile. A profile may already be in the stack (member lists,
     * shared chats), so return to that child instead of pushing an equal configuration:
     * Decompose rejects a stack holding two equal configurations.
     */
    private fun openProfile(peer: PeerId) {
        // A locked peer's profile shows shared media and common chats, so it
        // needs the same authentication as opening the chat itself.
        if (ChatLock.blocksOpen(peer.value)) {
            ChatLock.requestProfileUnlock(peer.value)
            return
        }
        navigation.navigate { configurations ->
            uniqueStack(configurations, Config.Profile(peer.value))
        }
    }

    /** Voice/video call button from a chat header or profile. */
    fun startCall(peer: PeerId, video: Boolean) {
        val session = callSession ?: return
        if (stack.value.active.configuration.isAuthArea()) return
        if (session.controller.state.value.isLive()) {
            openCallScreen()
            return
        }
        navigation.navigate { configurations ->
            // Drop a finished call screen still in the stack so the new
            // component auto-starts this call instead of showing the old end.
            configurations.filterNot { it is Config.Call } +
                Config.Call(peer.value, video = video, outgoing = true)
        }
    }

    /** Brings the live call screen forward (notification/full-screen intent). */
    fun openCallScreen() {
        val session = callSession ?: return
        if (stack.value.active.configuration.isAuthArea()) return
        val state = session.controller.state.value
        val peer = state.peerIdOrNull() ?: return
        if (!state.isLive()) return
        val outgoing = when (state) {
            is CallState.Outgoing -> true
            is CallState.Connecting -> state.outgoing
            is CallState.Active -> state.outgoing
            else -> false
        }
        navigation.navigate { configurations ->
            uniqueStack(
                configurations,
                Config.Call(peer.value, video = state.isVideo(), outgoing = outgoing),
            )
        }
    }

    /**
     * Brings the call screen forward for a pending rating prompt, e.g.
     * after declining/ending from the notification with no UI open: the
     * prompt is on top when the user next opens the app.
     */
    fun openRatingScreen() {
        val session = callSession ?: return
        if (stack.value.active.configuration.isAuthArea()) return
        if (stack.value.active.configuration is Config.Call) return
        if (session.controller.state.value.isLive()) return
        if (session.controller.rating.value is CallRatingState.Idle) return
        val peer = session.peerInfo.value.peerId?.value ?: 0L
        navigation.navigate { configurations ->
            configurations.filterNot { it is Config.Call } +
                Config.Call(peer, video = false, outgoing = false)
        }
    }

    /** Calls tab: server call log. */
    fun openCallHistory() {
        if (stack.value.active.configuration.isAuthArea()) return
        navigation.navigate { configurations ->
            uniqueStack(configurations, Config.CallHistory)
        }
    }

    fun openProxy() {
        navigation.navigate { configurations -> uniqueStack(configurations, Config.Proxy) }
    }

    fun openNotificationSettings() {
        openSettings(openNotifications = true)
    }

    private fun openSettings(
        openFolders: Boolean = false,
        openProxy: Boolean = false,
        openNotifications: Boolean = false,
    ) {
        navigation.navigate { configurations ->
            uniqueStack(
                configurations,
                Config.Settings(
                    openFolders = openFolders,
                    openProxy = openProxy,
                    openNotifications = openNotifications,
                ),
            )
        }
    }

    /**
     * Opens a peer's chat from a profile. The chat is usually still open behind the
     * profile, so return to that child keeping the thread view it was opened with
     * instead of pushing an equal configuration.
     */
    private fun openChatFromProfile(peer: PeerId) {
        if (ChatLock.blocksOpen(peer.value)) {
            ChatLock.requestUnlock(peer.value)
            return
        }
        navigation.navigate { configurations ->
            val opened = configurations.filterIsInstance<Config.Dialog>()
                .lastOrNull { it.chatId == peer.value }
            chatSelectionStack(
                configurations,
                opened ?: Config.Dialog(peer.value),
                listDetailVisible,
            )
        }
    }

    /**
     * Opens the peer's chat with the secret chat sheet already open, so the
     * New Secret Chat and profile entries land in the secret chatroom
     * (create/accept, messages, self-destruct timer, key fingerprint)
     * instead of a plain chat. Any dialog for the same peer already in the
     * stack is replaced, never duplicated.
     */
    private fun openSecretChat(peer: PeerId) {
        if (peer.value <= 0) return
        if (ChatLock.blocksOpen(peer.value)) {
            ChatLock.requestUnlock(peer.value)
            return
        }
        navigation.navigate { configurations ->
            chatSelectionStack(
                configurations.filterNot {
                    it is Config.Dialog && it.chatId == peer.value
                },
                Config.Dialog(peer.value, openSecretChat = true),
                listDetailVisible,
            )
        }
    }

    /**
     * A locked chat must not stay on screen after the vault relocks (app
     * backgrounded, or the chat was locked from the list beside it). That
     * covers its profile and scheduled queue, not only the dialog.
     */
    fun closeLockedChats() {
        if (ChatLock.state.value.sessionUnlocked) return
        if (stack.value.active.configuration.isAuthArea()) return
        val lockedOpen = stack.value.items.any { item ->
            item.configuration.lockedChatId()?.let { ChatLock.isLocked(it) } == true
        }
        if (lockedOpen) {
            navigation.navigate { configurations ->
                withoutLockedConfigs(configurations) { ChatLock.isLocked(it) }
            }
        }
    }

    /** After vault authentication, open the locked screen that asked for it. */
    fun openPendingUnlock() {
        val pending = ChatLock.state.value.pending
        ChatLock.clearPending()
        if (pending == null || stack.value.active.configuration.isAuthArea()) return
        when (pending) {
            is ChatLock.Pending.Chat ->
                navigation.navigate { configurations ->
                    chatSelectionStack(
                        configurations,
                        Config.Dialog(pending.chatId),
                        listDetailVisible,
                    )
                }

            is ChatLock.Pending.Profile ->
                navigation.navigate { configurations ->
                    uniqueStack(configurations, Config.Profile(pending.peerId))
                }
        }
    }

    private var restoringSignedOutStack = !startOnHome

    val stack: Value<ChildStack<Config, Child>> = childStack(
        source = navigation,
        key = "root:${activeAccountUserId ?: "unauthenticated"}",
        serializer = Config.serializer(),
        initialConfiguration = if (!startOnHome) {
            Config.Auth
        } else {
            bubbleChatId
                ?.takeUnless { ChatLock.blocksOpen(it) }
                ?.let { Config.Dialog(it) } ?: Config.Home
        },
        handleBackButton = true,
        childFactory = ::child,
    )

    fun onBack() {
        if (stack.value.active.configuration == Config.AddAccount) {
            pendingAdditionalAuthorization?.let { pending ->
                pendingAdditionalAuthorization = null
                scope.launch { onDiscardAddAccount(pending) }
            }
        }
        if (stack.value.backStack.isEmpty()) onRootBack() else navigation.pop()
    }

    /** Preview dialog for an opened shared-folder invite link. */
    data class SharedFolderJoinState(
        val slug: String,
        val preview: SharedFolderPreview? = null,
        val busy: Boolean = true,
        val error: id.vern.zetagram.core.common.telegram.TelegramError? = null,
    )

    private val sharedFolderJoinState = MutableStateFlow<SharedFolderJoinState?>(null)
    val sharedFolderJoin: StateFlow<SharedFolderJoinState?> = sharedFolderJoinState.asStateFlow()

    private suspend fun openSharedFolderInvite(slug: String) {
        sharedFolderJoinState.value = SharedFolderJoinState(slug = slug)
        when (val result = client.checkSharedFolderInvite(slug)) {
            is Outcome.Ok -> {
                sharedFolderJoinState.value = SharedFolderJoinState(
                    slug = slug,
                    preview = result.value,
                    busy = false,
                )
            }

            is Outcome.Err -> {
                sharedFolderJoinState.value = SharedFolderJoinState(
                    slug = slug,
                    busy = false,
                    error = result.telegramError,
                )
            }
        }
    }

    fun onJoinSharedFolder(chatIds: List<PeerId>) {
        val state = sharedFolderJoinState.value ?: return
        val preview = state.preview ?: return
        sharedFolderJoinState.value = state.copy(busy = true, error = null)
        scope.launch {
            val result = if (preview.alreadyJoined) {
                client.joinSharedFolderUpdates(preview.filterId, chatIds)
            } else {
                client.joinSharedFolderInvite(state.slug, chatIds)
            }
            when (result) {
                is Outcome.Ok -> {
                    sharedFolderJoinState.value = null
                    stack.value.items.forEach { item ->
                        when (val instance = item.instance) {
                            is Child.Home -> instance.component.folders.onRefresh()
                            is Child.Settings -> instance.folders.onRefresh()
                            else -> Unit
                        }
                    }
                }

                is Outcome.Err -> {
                    sharedFolderJoinState.value = state.copy(
                        busy = false,
                        error = result.telegramError,
                    )
                }
            }
        }
    }

    fun onDismissSharedFolderJoin() {
        sharedFolderJoinState.value = null
    }

    fun openTelegramUri(uri: String): Boolean {
        val link = parseTelegramLink(uri) ?: return false
        if (stack.value.active.configuration.isAuthArea()) {
            return true
        }
        scope.launch { openTelegramLink(link) }
        return true
    }

    private suspend fun openTelegramLink(link: TelegramLink) {
        when (link) {
            is TelegramLink.Username -> {
                when (val resolved = client.resolveUsername(link.username)) {
                    is Outcome.Ok -> {
                        openFromNotification(
                            resolved.value.peerId.value,
                            link.messageId ?: 0,
                        )
                    }

                    is Outcome.Err -> {
                        AppLog.warn("t.me", "resolve failed")
                    }
                }
            }

            is TelegramLink.PrivateChannel -> {
                openFromNotification(link.chatId, link.messageId)
            }

            is TelegramLink.Invite -> showInvitePreview(link.hash)

            is TelegramLink.AddList -> {
                openSharedFolderInvite(link.slug)
            }

            is TelegramLink.Share -> {
                AppLog.api("t.me", "link type ignored")
            }
        }
    }

    private fun showInvitePreview(hash: String) {
        inviteLink.value = InviteLinkState.Loading(hash)
        scope.launch {
            when (val result = client.checkChatInvite(hash)) {
                is Outcome.Ok -> inviteLink.value =
                    InviteLinkState.Preview(hash, result.value)

                is Outcome.Err -> inviteLink.value =
                    InviteLinkState.Failed(hash, result.message, joining = false)
            }
        }
    }

    internal fun retryInvitePreview() {
        val state = inviteLink.value as? InviteLinkState.Failed ?: return
        if (state.joining) joinInvite() else showInvitePreview(state.hash)
    }

    internal fun dismissInviteLink() {
        inviteLink.value = null
    }

    internal fun joinInvite() {
        val state = inviteLink.value ?: return
        val (hash, preview) = when (state) {
            is InviteLinkState.Preview -> state.hash to state.preview
            is InviteLinkState.Failed -> state.hash to state.preview
            is InviteLinkState.Loading, is InviteLinkState.Joining,
            is InviteLinkState.RequestSent -> return
        }
        if (preview?.alreadyJoined == true && preview.chatId.value != 0L) {
            inviteLink.value = null
            openFromNotification(preview.chatId.value)
            return
        }
        inviteLink.value = InviteLinkState.Joining(hash, preview)
        scope.launch {
            when (val result = client.joinChatInvite(hash)) {
                is Outcome.Ok -> {
                    inviteLink.value = null
                    val chatId = result.value.value.takeIf { it != 0L }
                        ?: preview?.chatId?.value?.takeIf { it != 0L }
                    if (chatId != null) openFromNotification(chatId)
                }

                is Outcome.Err -> inviteLink.value =
                    if (result.telegramError.type == "INVITE_REQUEST_SENT") {
                        // The server reports a sent join request as an RPC error;
                        // it is the success outcome of a request-needed invite.
                        InviteLinkState.RequestSent(hash, preview)
                    } else {
                        InviteLinkState.Failed(
                            hash,
                            result.message,
                            joining = true,
                            preview = preview,
                        )
                    }
            }
        }
    }

    private val secretChatManager: SecretChatManager?
        get() {
            val context = appContext ?: return null
            val accountUserId = activeAccountUserId ?: return null
            return SecretChatManager.obtain(
                context = context,
                client = client,
                accountKey = accountUserId.toString(),
            )
        }

    private val durableUpdateSink = warmup?.let { cache ->
        AccountDurableUpdateSink(
            cache = cache,
            onSecretUpdate = { update -> secretChatManager?.onUpdate(update) ?: false },
        ) { !expiringSession }
    } ?: DurableUpdateSink { false }

    init {
        if (startOnHome && accountSwitchDestination != null && bubbleChatId == null) {
            navigation.navigate { accountSwitchStack(accountSwitchDestination) }
        }
        if (restoringSignedOutStack && stack.value.items.any { !it.configuration.isAuthArea() }) {
            navigation.replaceAll(Config.Auth)
        }
        if (stack.value.items.any { it.configuration == Config.AddAccount }) {
            navigation.navigate { configurations ->
                configurations.filterNot { it == Config.AddAccount }.ifEmpty {
                    listOf(if (startOnHome) Config.Home else Config.Auth)
                }
            }
        }
        if (stack.value.items.any { it.configuration is Config.Call }) {
            // A call screen restored after process death has no live call
            // behind it; the incoming-call collector reopens it if a real
            // call arrives.
            navigation.navigate { configurations ->
                configurations.filterNot { it is Config.Call }
                    .ifEmpty { listOf(if (startOnHome) Config.Home else Config.Auth) }
            }
        }
        restoringSignedOutStack = false
        if (startOnHome && stack.value.active.configuration is Config.Auth) {
            navigation.replaceAll(Config.Home)
        }
        if (startOnHome) {
            // A stack restored after process death can hold a locked chat,
            // its profile or its scheduled queue. The vault session never
            // survives process death, so drop those screens before they render.
            navigation.navigate { configurations ->
                withoutLockedConfigs(configurations) { ChatLock.blocksOpen(it) }
            }
        }
        stack.subscribe { childStack ->
            val dialog = childStack.active.configuration as? Config.Dialog
            pushRegistration?.onVisibleChat(
                dialog?.chatId, dialog?.threadTopMsgId?.takeIf { it > 0 })
        }
        lifecycle.doOnStart {
            onAccountWorkResume()
            if (!stack.value.active.configuration.isAuthArea()) {
                scope.launch {
                    sessionStore?.readAuthorizedUserId()?.value?.let {
                        pushRegistration?.setAccountUserId(
                            it,
                        )
                    }
                    runCatching { pushRegistration?.reregister() }
                }
            }
        }
        lifecycle.doOnDestroy {
            liveLocations?.setForeground(this@RootComponent, false)
            callSession?.detach()
            scope.cancel()
        }
        callSession?.let { session ->
            scope.launch {
                session.controller.state.collect { state ->
                    if (state is CallState.Incoming &&
                        !stack.value.active.configuration.isAuthArea()
                    ) {
                        openCallScreen()
                    }
                }
            }
            scope.launch {
                session.controller.rating.collect { rating ->
                    if (rating !is CallRatingState.Idle &&
                        !session.controller.state.value.isLive() &&
                        !stack.value.active.configuration.isAuthArea()
                    ) {
                        openRatingScreen()
                    }
                }
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.sessionLost().collect { expireSession() }
        }
        // Message, read-state and delta updates reach the cache only through the
        // durable batch commit; the live collector below must not apply them twice.
        (client as? BridgedMtprotoClient)?.installDurableUpdateSink(durableUpdateSink)
        scope.launch {
            client.updates().collect { update ->
                if (expiringSession) return@collect
                // Phone-call updates are forwarded by the account's push
                // coordinator, which also exists when FCM started the
                // process with no UI; forwarding here too would deliver
                // every signaling packet twice.
                try {
                    when (update) {
                        is MtprotoUpdate.SyncState -> {
                            if (!update.isSyncing) onAccountWorkResume()
                        }

                        is MtprotoUpdate.FoldersChanged -> {
                            warmup?.replaceFolders(update.folders)
                        }

                        is MtprotoUpdate.ChatsChanged -> {
                            warmup?.upsertChats(update.chats)
                            sessionStore?.upsertPeersFromChats(update.chats)
                            peerStatusTracker.seedFromChats(update.chats)
                        }

                        is MtprotoUpdate.PeerStatus -> {
                            val dialogHandlesPeer =
                                stack.value.items.any {
                                    (it.configuration as? Config.Dialog)?.chatId == update.userId.value
                                }
                            if (peerStatusTracker.recordPeerStatus(
                                    update.userId.value,
                                    update.status,
                                    update.statusAt,
                                    handledByActiveDialog = dialogHandlesPeer,
                                )
                            ) {
                                sessionStore?.updatePeerStatus(
                                    update.userId.value,
                                    update.status,
                                    update.statusAt,
                                )
                            }
                        }

                        is MtprotoUpdate.PeerEmojiStatus -> {
                            val dialogHandlesEmoji =
                                stack.value.items.any { it.instance is Child.Dialog }
                            if (peerStatusTracker.recordPeerEmojiStatus(
                                    update.userId.value,
                                    update.documentId,
                                    handledByActiveDialog = dialogHandlesEmoji,
                                )
                            ) {
                                sessionStore?.updatePeerEmojiStatus(
                                    update.userId.value,
                                    update.documentId,
                                )
                            }
                        }

                        is MtprotoUpdate.ReadInbox -> {
                            if (update.stillUnread <= 0) {
                                pushRegistration?.onChatRead(update.chatId.value)
                            }
                        }

                        is MtprotoUpdate.ReadHistoryConfirmed -> {
                            warmup?.markChatRead(
                                update.chatId,
                                update.maxId,
                            )
                            pushRegistration?.onChatRead(update.chatId.value)
                        }

                        is MtprotoUpdate.UnreadMentions -> {
                            warmup?.applyUnreadMentions(
                                update.chatId,
                                update.stillUnread,
                            )
                        }

                        is MtprotoUpdate.UnreadReactions -> {
                            warmup?.applyUnreadReactions(
                                update.chatId,
                                update.stillUnread,
                            )
                        }

                        // Secret updates are processed only on the durable
                        // sink path, never again from the live flow.
                        is MtprotoUpdate.SecretChatChanged,
                        is MtprotoUpdate.SecretMessageReceived,
                        is MtprotoUpdate.SecretChatTyping,
                        is MtprotoUpdate.SecretMessagesRead -> Unit

                        else -> {
                            Unit
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    AppLog.warn("read-state", "cache update failed")
                }
                if (!expiringSession && update is MtprotoUpdate.AccountPremium) {
                    accountFlagsVersion++
                    applyAccountPremium(update.isPremium)
                    sessionStore?.savePremium(update.isPremium)
                }
            }
        }
        scope.launch {
            val bridged = client as? BridgedMtprotoClient ?: return@launch
            if (sessionStore?.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0") return@launch
            if (id.vern.zetagram.BenchmarkSeed.isActive(sessionStore)) return@launch
            val result = withContext(Dispatchers.IO) { bridged.isAuthorized() }
            if (sessionStore?.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0") return@launch
            if (result is Outcome.Ok && result.value) {
                if (!expiringSession) {
                    startLiveLocations()
                }
                if (!expiringSession && stack.value.active.configuration.isAuthArea() && stack.value.active.configuration != Config.AddAccount) {
                    navigation.replaceAll(Config.Home)
                    pendingIncomingShare?.let(::openIncomingShare)
                }
                refreshAccountFlags()
            } else if (requiresSessionReset(result)) {
                expireSession()
            }
        }
        lifecycle.doOnStart {
            rootForeground = true
            liveLocations?.setForeground(this@RootComponent, true)
            scope.launch(Dispatchers.IO) { client.updateStatus(offline = false) }
        }
        lifecycle.doOnStop {
            rootForeground = false
            liveLocations?.setForeground(this@RootComponent, false)
            scope.launch(Dispatchers.IO) { client.updateStatus(offline = true) }
        }
    }

    private suspend fun startLiveLocations() {
        liveLocations?.setForeground(this, rootForeground)
        liveLocations?.startAuthorized()
    }

    private suspend fun stopLiveLocations() {
        liveLocations?.stopAuthorized()
    }

    private var knownPremium: Boolean? = null

    private fun applyAccountPremium(premium: Boolean) {
        val changed = knownPremium != premium
        knownPremium = premium
        accountState.isPremium = premium
        DownloadSettings.setPremium(premium)
        if (changed) {
            stack.value.items.forEach { item ->
                (item.instance as? Child.Dialog)?.component?.onTextTools(
                    id.vern.zetagram.feature.dialog.TextToolsAction.AccountPremium(premium),
                )
            }
        }
    }

    private suspend fun refreshAccountFlags() {
        if (expiringSession) return
        val version = accountFlagsVersion
        val cachedPremium = sessionStore?.readMeta(SessionMetadataStore.KEY_PREMIUM)
        if (expiringSession || version != accountFlagsVersion) return
        if (knownPremium == null && cachedPremium in setOf("0", "1")) applyAccountPremium(
            cachedPremium == "1"
        )
        when (val profile = client.getProfile(PeerId(0))) {
            is Outcome.Ok -> {
                if (expiringSession || version != accountFlagsVersion) return
                if (activeAccountUserId != null && profile.value.id.value != activeAccountUserId) {
                    AppLog.warn("account", "profile identity does not match active account")
                    return
                }
                applyAccountPremium(profile.value.isPremium)
                sessionStore?.savePremium(profile.value.isPremium)
                sessionStore?.upsertProfile(profile.value)
                if (expiringSession || version != accountFlagsVersion) return
                recoveredProfileSession(
                    profile.value.id,
                    activeAccountUserId,
                    activeAccountDcId,
                )?.let {
                    sessionStore?.recoverAuthorizedIfAbsent(it)
                }
            }

            is Outcome.Err -> {
                Unit
            }
        }
    }

    private suspend fun expireSession() {
        if (expiringSession) return
        expiringSession = true
        callSession?.endCall()
        clearDialogMemory(client)
        stopAudioMessagePlayback()
        onAccountWorkStop()
        stopLiveLocations()
        knownPremium = null
        accountState.isPremium = null
        // Destroy account screens and their collectors before clearing their cache.
        MediaPlaybackHolder.peek()?.stop()
        navigation.replaceAll(Config.Auth)
        withContext(Dispatchers.IO) {
            warmup?.clearAccountCache()
            sessionStore?.clearSession()
            mediaRepository?.clearCache()
            ImageCache.clear(mediaRepository?.cacheRoot)
        }
    }

    private fun child(
        config: Config,
        context: ComponentContext,
    ): Child = if (restoringSignedOutStack && !config.isAuthArea()) {
        // Decompose restores children before init can clear the signed-out stack.
        Child.Proxy
    } else if (config.lockedChatId()?.let { ChatLock.blocksOpen(it) } == true) {
        // Restored or relocked under us: never build the locked screen's
        // component, so its content cannot render or load before pruning.
        Child.Locked
    } else if (config == Config.AddAccount && pendingAdditionalAuthorization == null) {
        // Restored add-account screens have no pending client; init removes the placeholder.
        Child.Proxy
    } else {
        when (config) {
            is Config.Recipients -> {
                Child.Recipients(
                    RecipientPickerComponent(context, config.request, client, warmup) {
                        navigation.pop()
                    },
                )
            }

            Config.Auth -> {
                Child.Auth(
                    AuthComponent(context, storeFactory, client) { session ->
                        expiringSession = false
                        if (session.userId.value <= 0L || session.dcId <= 0) {
                            AppLog.warn(
                                "account",
                                "Ignoring authorization with invalid account identity",
                            )
                            scope.launch { sessionStore?.clearAuthorized() }
                            return@AuthComponent
                        }
                        val previousAccountUserId = activeAccountUserId
                        scope.launch {
                            if (!onAccountAuthorized(session)) return@launch
                            // Root bindings still belong to the previous account; the
                            // activity recreate rebinds them to the adopted account.
                            if (authorizationRebindsRoot(previousAccountUserId, session.userId.value)) {
                                return@launch
                            }
                            if (activeAccountUserId == null || activeAccountUserId == session.userId.value) {
                                sessionStore?.saveAuthorized(session)
                            }
                            if (expiringSession) return@launch
                            activeAccountUserId = session.userId.value
                            activeAccountDcId = session.dcId
                            if (session.userId.value !in accountUserIds) {
                                accountUserIds = accountUserIds + session.userId.value
                            }
                            accountMenuJob?.cancel()
                            if (loadAccountMenuItems != null) accountMenu.value = null
                            navigation.replaceAll(Config.Home)
                            pendingIncomingShare?.let(::openIncomingShare)
                            startLiveLocations()
                            pushRegistration?.setAccountUserId(session.userId.value)
                            refreshAccountFlags()
                            runCatching { pushRegistration?.reregister() }
                        }
                    },
                )
            }

            Config.AddAccount -> {
                Child.Auth(
                    AuthComponent(
                        context,
                        storeFactory,
                        checkNotNull(pendingAdditionalAuthorization).client,
                    ) { session ->
                        val pending = pendingAdditionalAuthorization ?: return@AuthComponent
                        scope.launch {
                            val adopted = onAdditionalAccountAuthorized(session, pending)
                            pendingAdditionalAuthorization = null
                            if (adopted) {
                                navigation.replaceAll(Config.Home)
                            } else {
                                navigation.pop()
                            }
                        }
                    },
                )
            }

            Config.Proxy -> {
                Child.Proxy
            }

            Config.Home -> {
                Child.Home(
                    HomeComponent(
                        componentContext = context,
                        storeFactory = storeFactory,
                        client = client,
                        warmup = warmup,
                        sessionStore = sessionStore,
                        notificationLocal = notificationLocal,
                        mediaRepository = mediaRepository,
                        onOpenChat = ::openChatFromList,
                        onOpenProfile = ::openProfile,
                        onOpenSecretChat = ::openSecretChat,
                        secretChatGateway = { secretChatManager },
                        onOpenSettings = { openSettings() },
                        onOpenCalls = ::openCallHistory,
                        onOpenProxy = { openSettings(openProxy = true) },
                        onOpenFolders = { openSettings(openFolders = true) },
                        accountMenuItems = accountMenuItems,
                        accountUserId = { activeAccountUserId },
                        onSwitchAccount = { userId -> scope.launch { onSwitchAccount(userId) } },
                        onAddAccount = ::beginAddAccount,
                    ),
                )
            }

            is Config.Dialog -> {
                val liveDialogEpoch = warmup?.outgoingAccountEpoch()
                val component = DialogComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    client = client,
                    warmup = warmup,
                    sessionStore = sessionStore,
                    mediaRepository = mediaRepository,
                    secretChatGateway = { secretChatManager },
                    openSecretChatInitially = config.openSecretChat,
                    chatId = PeerId(config.chatId),
                    jumpToMessageId = config.jumpToMessageId,
                    replyToMessageId = config.replyToMessageId,
                    threadTopMsgId = config.threadTopMsgId,
                    isForum = config.isForum,
                    markup = NativeMarkupParser(),
                    isPremium = { accountState.isPremium == true },
                    knownPremium = { accountState.isPremium },
                    onBack = ::onBack,
                    onOpenScheduledQueue = {
                        if (ChatLock.blocksOpen(config.chatId)) {
                            ChatLock.requestUnlock(config.chatId)
                        } else {
                            navigation.navigate {
                                uniqueStack(
                                    it,
                                    Config.ScheduledQueue(config.chatId),
                                )
                            }
                        }
                    },
                    onResumeLiveLocation = liveLocations?.takeIf { liveDialogEpoch != null }
                        ?.let { runtime ->
                            { id ->
                                runtime.resume(
                                    id,
                                    liveDialogEpoch,
                                )
                            }
                        },
                    onStopLiveLocation = liveLocations?.takeIf { liveDialogEpoch != null }
                        ?.let { runtime ->
                            { id ->
                                runtime.requestStop(
                                    id,
                                    liveDialogEpoch,
                                )
                            }
                        },
                    liveLocationErrors = liveLocations?.errors ?: kotlinx.coroutines.flow.flowOf(
                        emptyMap(),
                    ),
                    liveLocationFailure = liveLocations?.failure ?: kotlinx.coroutines.flow.flowOf(
                        null,
                    ),
                    showBackButton = config.chatId != bubbleChatId || config.threadTopMsgId != 0,
                    onOpenProfile = ::openProfile,
                    onStartCallRequest = ::startCall,
                    onOpenChat = { peer, jump, threadTop ->
                        // Discussion-group comments open a different chat than
                        // the channel on screen; it may be locked on its own.
                        if (ChatLock.blocksOpen(peer.value)) {
                            ChatLock.requestUnlock(peer.value)
                        } else {
                            navigation.navigate { configurations ->
                                uniqueStack(
                                    configurations,
                                    dialogDestination(
                                        peerId = peer.value,
                                        jumpToMessageId = jump,
                                        threadTopMsgId = threadTop,
                                        isForum = if (peer.value == config.chatId) config.isForum else false,
                                    ),
                                )
                            }
                        }
                    },
                    onReplaceDialog = { peer, jump, threadTop ->
                        navigation.navigate { configurations ->
                            uniqueStack(
                                configurations.dropLast(1),
                                dialogDestination(
                                    peerId = peer.value,
                                    jumpToMessageId = jump,
                                    threadTopMsgId = threadTop,
                                    isForum = if (peer.value == config.chatId) config.isForum else false,
                                ),
                            )
                        }
                    },
                    onRequestForward = { messages ->
                        openRecipientPicker(
                            RecipientRequest(
                                fromChatId = config.chatId,
                                messageIds = messages.map { it.id.id },
                                requiresPhotos = messages.any { it.requiresForwardPhotoRight() },
                            ),
                        )
                    },
                )
                config.incomingShare?.let { share ->
                    if (share.text.isNotBlank()) component.onDraftChanged(share.text)
                    val items = share.attachments.map(IncomingShareAttachment::toUploadItem)
                    if (items.isNotEmpty()) component.onAttachMedia(items)
                }
                Child.Dialog(component)
            }

            is Config.ScheduledQueue -> {
                Child.ScheduledQueue(
                    ScheduledQueueComponent(
                        context,
                        storeFactory,
                        client,
                        warmup,
                        PeerId(config.chatId),
                        ::onBack,
                        mediaRepository,
                    ),
                )
            }

            is Config.Profile -> {
                Child.Profile(
                    ProfileComponent(
                        componentContext = context,
                        storeFactory = storeFactory,
                        client = client,
                        sessionStore = sessionStore,
                        mediaRepository = mediaRepository,
                        peerId = PeerId(config.peerId),
                        onBack = { navigation.pop() },
                        onOpenChat = ::openChatFromProfile,
                        onOpenProfile = ::openProfile,
                        onStartCallRequest = ::startCall,
                        onOpenSecretChat = ::openSecretChat,
                    ),
                )
            }

            is Config.Call -> {
                val session = callSession
                if (session == null) {
                    Child.Proxy
                } else {
                    Child.Call(
                        CallComponent(
                            componentContext = context,
                            session = session,
                            peerId = PeerId(config.peerId),
                            video = config.video,
                            outgoing = config.outgoing,
                            onClose = {
                                if (stack.value.active.configuration is Config.Call) {
                                    navigation.pop()
                                }
                            },
                        ),
                    )
                }
            }

            Config.CallHistory -> {
                Child.CallHistory(
                    CallHistoryComponent(
                        componentContext = context,
                        client = client,
                        onBack = { navigation.pop() },
                        onOpenChat = { peer -> openChatFromProfile(peer) },
                        onStartCall = ::startCall,
                    ),
                )
            }

            is Config.Settings -> {
                Child.Settings(
                    folders = FoldersComponent(
                        componentContext = context,
                        storeFactory = storeFactory,
                        client = client,
                        warmup = warmup,
                        accountUserId = { activeAccountUserId },
                    ),
                ) {
                    SettingsComponent(
                        componentContext = context,
                        storeFactory = storeFactory,
                        client = client,
                        sessionStore = sessionStore,
                        warmup = warmup,
                        mediaRepository = mediaRepository,
                        onBack = { navigation.pop() },
                        onOpenProfile = ::openProfile,
                        accountUserIds = accountUserIds,
                        activeAccountUserId = activeAccountUserId,
                        accountNeedsSignInIds = accountMenu.value.orEmpty()
                            .filter { it.needsSignIn }
                            .mapTo(mutableSetOf()) { it.userId },
                        loadAccountDetails = loadAccountDetails,
                        onRemoveAccount = onRemoveAccount,
                        onAddAccount = ::beginAddAccount,
                        onSwitchAccount = onSwitchAccount,
                        onBeforeLogout = {
                            expiringSession = true
                            callSession?.endCall()
                            clearDialogMemory(client)
                            stopAudioMessagePlayback()
                            onAccountWorkStop()
                            stopLiveLocations()
                        },
                        onLoggedOut = {
                            expiringSession = true
                            scope.launch {
                                onAccountLoggedOut()
                                stopLiveLocations()
                                MediaPlaybackHolder.peek()?.stop()
                                navigation.replaceAll(Config.Auth)
                            }
                        },
                        pushRegistration = pushRegistration,
                        debugNotifications = BuildConfig.DEBUG,
                        notificationLocal = notificationLocal,
                        openFolders = config.openFolders,
                        openProxy = config.openProxy,
                        openNotifications = config.openNotifications,
                    )
                }
            }
        }
    }

    sealed class Child {
        class Recipients(
            val component: RecipientPickerComponent,
        ) : Child()

        class Auth(
            val component: AuthComponent,
        ) : Child()

        object Proxy : Child()

        /** Placeholder for a locked screen that must not render its content. */
        object Locked : Child()

        class Home(
            val component: HomeComponent,
        ) : Child()

        class ScheduledQueue(
            val component: ScheduledQueueComponent,
        ) : Child()

        class Dialog(
            val component: DialogComponent,
        ) : Child()

        class Profile(
            val component: ProfileComponent,
        ) : Child()

        class Call(
            val component: CallComponent,
        ) : Child()

        class CallHistory(
            val component: CallHistoryComponent,
        ) : Child()

        class Settings(
            val folders: FoldersComponent,
            createComponent: () -> SettingsComponent,
        ) : Child() {
            val component: SettingsComponent by lazy(LazyThreadSafetyMode.NONE, createComponent)
        }
    }

    @Serializable
    sealed interface Config {
        @Serializable
        data class Recipients(
            val request: RecipientRequest,
        ) : Config

        @Serializable
        data object Auth : Config

        @Serializable
        data object AddAccount : Config

        @Serializable
        data object Proxy : Config

        @Serializable
        data object Home : Config

        @Serializable
        data class Dialog(
            val chatId: Long,
            val jumpToMessageId: Int = 0,
            val replyToMessageId: Int = 0,
            val threadTopMsgId: Int = 0,
            val isForum: Boolean? = null,
            val incomingShareId: Long = 0L,
            val incomingShare: IncomingShare? = null,
            val openSecretChat: Boolean = false,
        ) : Config

        @Serializable
        data class ScheduledQueue(
            val chatId: Long,
        ) : Config

        @Serializable
        data class Profile(
            val peerId: Long,
        ) : Config

        @Serializable
        data class Call(
            val peerId: Long,
            val video: Boolean = false,
            val outgoing: Boolean = false,
        ) : Config

        @Serializable
        data object CallHistory : Config

        @Serializable
        data class Settings(
            val openFolders: Boolean = false,
            val openProxy: Boolean = false,
            val openNotifications: Boolean = false,
        ) : Config
    }
}

internal fun authorizationRebindsRoot(
    previousAccountUserId: Long?,
    sessionUserId: Long,
): Boolean = previousAccountUserId != null && previousAccountUserId != sessionUserId

internal fun recoveredProfileSession(
    profileUserId: PeerId,
    accountUserId: Long?,
    accountDcId: Int?,
): AuthSession? =
    if (profileUserId.value > 0 && profileUserId.value == accountUserId && accountDcId != null && accountDcId > 0) {
        AuthSession(profileUserId, accountDcId)
    } else {
        null
    }

internal fun RootComponent.Config.isAuthArea(): Boolean =
    this is RootComponent.Config.Auth || this is RootComponent.Config.AddAccount || this is RootComponent.Config.Proxy

/** The chat a screen exposes, when locking that chat must hide the screen. */
internal fun RootComponent.Config.lockedChatId(): Long? = when (this) {
    is RootComponent.Config.Dialog -> chatId
    is RootComponent.Config.Profile -> peerId
    is RootComponent.Config.ScheduledQueue -> chatId
    // A forward picker carries messages out of its source chat; relocking
    // must prune it like the chat itself. An incoming share has no source.
    is RootComponent.Config.Recipients -> request.fromChatId
    else -> null
}

/** Drops screens exposing a blocked chat, keeping the rest of the stack. */
internal fun withoutLockedConfigs(
    configurations: List<RootComponent.Config>,
    isBlocked: (Long) -> Boolean,
): List<RootComponent.Config> =
    configurations
        .filterNot { config -> config.lockedChatId()?.let(isBlocked) == true }
        .ifEmpty { listOf(RootComponent.Config.Home) }

internal fun RootComponent.Child.isSignedOut(): Boolean =
    this is RootComponent.Child.Auth || this is RootComponent.Child.Proxy

internal fun requiresSessionReset(result: Outcome<Boolean>): Boolean = when (result) {
    is Outcome.Ok -> !result.value
    is Outcome.Err -> result.telegramError.requiresReauth
}

internal fun accountSwitchDestination(
    configuration: RootComponent.Config,
    settingsPage: SettingsPage?,
): RootComponent.Config = when (configuration) {
    is RootComponent.Config.Settings -> {
        when (settingsPage) {
            SettingsPage.Proxy -> RootComponent.Config.Settings(openProxy = true)
            SettingsPage.Folders -> RootComponent.Config.Settings(openFolders = true)
            SettingsPage.Notifications -> RootComponent.Config.Settings(openNotifications = true)
            else -> RootComponent.Config.Settings()
        }
    }

    RootComponent.Config.Proxy -> {
        RootComponent.Config.Proxy
    }

    else -> {
        RootComponent.Config.Home
    }
}

internal fun accountSwitchStack(destination: RootComponent.Config): List<RootComponent.Config> =
    if (destination == RootComponent.Config.Home) {
        listOf(destination)
    } else {
        listOf(RootComponent.Config.Home, destination)
    }

internal fun chatSelectionStack(
    configurations: List<RootComponent.Config>,
    destination: RootComponent.Config.Dialog,
    listDetailVisible: Boolean,
): List<RootComponent.Config> {
    val homeIndex = configurations.indexOf(RootComponent.Config.Home)
    return if (listDetailVisible && homeIndex >= 0) {
        uniqueStack(configurations.take(homeIndex + 1), destination)
    } else {
        uniqueStack(configurations, destination)
    }
}

/**
 * Dialog opened from another dialog: a forum topic, the topic list, or a
 * discussion thread. [threadTopMsgId] must land in its own field; passing it
 * positionally after the jump id puts it in `replyToMessageId` and the forum
 * falls back to the topic list.
 */
internal fun dialogDestination(
    peerId: Long,
    jumpToMessageId: Int,
    threadTopMsgId: Int,
    isForum: Boolean?,
): RootComponent.Config.Dialog = RootComponent.Config.Dialog(
    chatId = peerId,
    jumpToMessageId = jumpToMessageId,
    threadTopMsgId = threadTopMsgId,
    isForum = isForum,
)

/**
 * Returns to [destination] when an equal configuration is already in the stack, dropping
 * whatever was open above it. Decompose rejects a stack holding two equal configurations,
 * which happens whenever a screen reopens a chat or profile that is still below it.
 */
internal fun <C> uniqueStack(
    configurations: List<C>,
    destination: C,
): List<C> {
    val existing = configurations.indexOf(destination)
    return if (existing >= 0) configurations.take(existing + 1) else configurations + destination
}

class HomeComponent(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    client: MtprotoClient,
    warmup: OfflineWarmup?,
    sessionStore: SessionMetadataStore?,
    mediaRepository: MediaRepository?,
    notificationLocal: NotificationLocalStore? = null,
    onOpenChat: (PeerId, Boolean, Int, Int, Int) -> Unit,
    onOpenProfile: (PeerId) -> Unit,
    onOpenSecretChat: (PeerId) -> Unit = {},
    secretChatGateway: () -> SecretChatGateway? = { null },
    onOpenSettings: () -> Unit,
    onOpenCalls: () -> Unit = {},
    onOpenProxy: () -> Unit = {},
    onOpenFolders: () -> Unit,
    accountMenuItems: StateFlow<List<AccountMenuItem>?>,
    accountUserId: () -> Long?,
    onSwitchAccount: (Long) -> Unit = {},
    onAddAccount: () -> Unit = {},
) : ComponentContext by componentContext {
    private val historyWarmupScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var historyWarmupPeer: PeerId? = null
    private var historyWarmupJob: Job? = null

    init {
        lifecycle.doOnDestroy { historyWarmupScope.cancel() }
    }

    val chats = ChatsComponent(
        componentContext = componentContext,
        storeFactory = storeFactory,
        client = client,
        warmup = warmup,
        sessionStore = sessionStore,
        notifications = notificationLocal,
        mediaRepository = mediaRepository,
        onOpenChat = onOpenChat,
        onWarmChat = { peer, pressed ->
            if (pressed) {
                if (historyWarmupPeer != peer || historyWarmupJob?.isActive != true) {
                    historyWarmupJob?.cancel()
                    historyWarmupPeer = peer
                    historyWarmupJob = historyWarmupScope.launch {
                        withTimeoutOrNull(750L) {
                            client.getHistoryPageBackground(peer, HISTORY_FIRST_LIMIT, 0, 0, 0)
                        }
                    }
                }
            } else if (historyWarmupPeer == peer) {
                client.discardPreparedDialogHistory()
                historyWarmupJob?.cancel()
                historyWarmupPeer = null
            }
        },
        onOpenProfile = onOpenProfile,
        onOpenSecretChat = onOpenSecretChat,
        secretChatGateway = secretChatGateway,
        onOpenSelfProfile = { onOpenProfile(PeerId(0L)) },
        onOpenSettings = onOpenSettings,
        onOpenCalls = onOpenCalls,
        onOpenProxy = onOpenProxy,
        onOpenFolders = onOpenFolders,
        accountMenuItems = accountMenuItems,
        onSwitchAccount = onSwitchAccount,
        onAddAccount = onAddAccount,
    )
    val folders = FoldersComponent(componentContext, storeFactory, client, warmup, accountUserId)
}

internal class PeerStatusUpdateTracker(
    private val maxEntries: Int = 512,
) {
    private val statuses = object : LinkedHashMap<Long, Pair<String?, Long?>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Pair<String?, Long?>>): Boolean =
            size > maxEntries
    }
    private val emojiStatuses = object : LinkedHashMap<Long, Long?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Long?>): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun seedFromChats(chats: List<id.vern.zetagram.core.models.Chat>) {
        chats.forEach { chat ->
            val id = chat.id.value
            if (chat.peerStatus != null || chat.peerStatusAt != null) {
                statuses[id] = chat.peerStatus to chat.peerStatusAt
            }
            if (chat.emojiStatusDocumentId != null) {
                emojiStatuses[id] = chat.emojiStatusDocumentId
            }
        }
    }

    @Synchronized
    fun recordPeerStatus(
        userId: Long,
        status: String?,
        statusAt: Long?,
        handledByActiveDialog: Boolean,
    ): Boolean {
        val next = status to statusAt
        if (statuses.containsKey(userId) && statuses[userId] == next) return false
        statuses[userId] = next
        return !handledByActiveDialog
    }

    @Synchronized
    fun recordPeerEmojiStatus(
        userId: Long,
        documentId: Long?,
        handledByActiveDialog: Boolean,
    ): Boolean {
        if (emojiStatuses.containsKey(userId) && emojiStatuses[userId] == documentId) return false
        emojiStatuses[userId] = documentId
        return !handledByActiveDialog
    }
}

/** Invite-link (`t.me/+…`) preview dialog state, owned by the root. */
internal sealed interface InviteLinkState {
    val hash: String

    data class Loading(override val hash: String) : InviteLinkState

    data class Preview(
        override val hash: String,
        val preview: InvitePreview,
    ) : InviteLinkState

    data class Joining(
        override val hash: String,
        val preview: InvitePreview?,
    ) : InviteLinkState

    data class RequestSent(
        override val hash: String,
        val preview: InvitePreview?,
    ) : InviteLinkState

    data class Failed(
        override val hash: String,
        val message: String,
        val joining: Boolean,
        val preview: InvitePreview? = null,
    ) : InviteLinkState
}
