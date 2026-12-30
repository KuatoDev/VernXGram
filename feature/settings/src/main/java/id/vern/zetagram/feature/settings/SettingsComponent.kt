package id.vern.zetagram.feature.settings

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.arkivanov.mvikotlin.extensions.coroutines.stateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.MediaCacheLimit
import id.vern.zetagram.core.common.MediaCacheLimitStore
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.push.NotificationLocalStore
import id.vern.zetagram.core.common.push.PushRegistration
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.StickerPack
import id.vern.zetagram.feature.settings.ui.ProxySession
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoTransportMode
import id.vern.zetagram.network.bridge.ProxyConfig
import id.vern.zetagram.network.http.MediaRepository

data class SettingsAccountDetails(
    val title: String?,
    val avatarCacheKey: String?,
    val mediaRepository: MediaRepository?,
    val username: String? = null,
    val phone: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsComponent(
    componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val client: MtprotoClient,
    sessionStore: SessionMetadataStore?,
    warmup: OfflineWarmup?,
    val mediaRepository: MediaRepository?,
    private val onBack: () -> Unit,
    private val onOpenProfile: (PeerId) -> Unit,
    private val onLoggedOut: () -> Unit,
    val pushRegistration: PushRegistration? = null,
    val debugNotifications: Boolean = false,
    notificationLocal: NotificationLocalStore? = null,
    openFolders: Boolean = false,
    openProxy: Boolean = false,
    openNotifications: Boolean = false,
    onBeforeLogout: suspend () -> Unit = {},
    val accountUserIds: List<Long> = emptyList(),
    private val loadAccountDetails: suspend (Long, suspend (SettingsAccountDetails) -> Unit) -> Unit = { _, _ -> },
    val activeAccountUserId: Long? = null,
    val accountNeedsSignInIds: Set<Long> = emptySet(),
    private val onSwitchAccount: suspend (Long) -> Unit = {},
    private val onRemoveAccount: suspend (Long) -> Unit = {},
    private val onAddAccount: () -> Unit = {},
) : ComponentContext by componentContext, ProxySession {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = instanceKeeper.getStore {
        SettingsStoreFactory(
            storeFactory = storeFactory,
            client = client,
            sessionStore = sessionStore,
            warmup = warmup,
            mediaRepository = mediaRepository,
            pushRegistration = pushRegistration,
            beforeLogout = onBeforeLogout,
        ).create()
    }

    val state: StateFlow<SettingsStore.State> = store.stateFlow
    private val mutableAccountDetails =
        MutableStateFlow<Map<Long, SettingsAccountDetails>>(emptyMap())
    val accountDetails: StateFlow<Map<Long, SettingsAccountDetails>> =
        mutableAccountDetails.asStateFlow()
    val passkeysEnabled = MutableStateFlow(false)
    fun refreshPasskeysEnabled() {
        scope.launch {
            val result = client.passkeysEnabled()
            passkeysEnabled.value = (result as? Outcome.Ok)?.value == true
        }
    }

    private val passkeysStore by lazy {
        instanceKeeper.getStore("passkeys") { PasskeysStoreFactory(storeFactory, client).create() }
    }
    val passkeys: StateFlow<PasskeysStore.State> by lazy { passkeysStore.stateFlow }

    private val commerceStore by lazy {
        instanceKeeper.getStore("commerce") { CommerceStoreFactory(storeFactory, client).create() }
    }
    val commerce: StateFlow<CommerceStore.State> by lazy { commerceStore.stateFlow }
    fun onCommerce(intent: CommerceStore.Intent) = commerceStore.accept(intent)
    fun onPasskeys(intent: PasskeysStore.Intent) = passkeysStore.accept(intent)

    private val devicesStore by lazy {
        instanceKeeper.getStore("devices") { DevicesStoreFactory(storeFactory, client).create() }
    }
    val devices: StateFlow<DevicesStore.State> by lazy { devicesStore.stateFlow }
    fun onDevices(intent: DevicesStore.Intent) = devicesStore.accept(intent)

    private val contactSyncStore by lazy {
        instanceKeeper.getStore("contact-sync") {
            ContactSyncStoreFactory(storeFactory, client).create()
        }
    }
    val contactSync: StateFlow<ContactSyncStore.State> by lazy { contactSyncStore.stateFlow }
    fun onContactSync(intent: ContactSyncStore.Intent) = contactSyncStore.accept(intent)

    fun onDeviceScanned(link: String) {
        if (pages.value.active.configuration != SettingsPage.DeviceScanner) return
        pageNavigation.pop()
        onDevices(DevicesStore.Intent.Accept(link))
    }

    private val notificationsStore by lazy {
        instanceKeeper.getStore("notifications") {
            NotificationsStoreFactory(
                storeFactory,
                client,
                notificationLocal,
                pushRegistration,
                warmup,
            ).create()
        }
    }
    val notifications: StateFlow<NotificationsStore.State> by lazy { notificationsStore.stateFlow }
    private val archiveSettingsStore by lazy {
        instanceKeeper.getStore("archive-settings") {
            ArchiveSettingsStoreFactory(storeFactory, client).create()
        }
    }
    val archiveSettings: StateFlow<ArchiveSettingsStore.State> by lazy { archiveSettingsStore.stateFlow }
    fun onArchiveSettings(intent: ArchiveSettingsStore.Intent) = archiveSettingsStore.accept(intent)
    private val privacySettingsStore by lazy {
        instanceKeeper.getStore("privacy-settings") {
            PrivacySettingsStoreFactory(storeFactory, client).create()
        }
    }
    val privacySettings: StateFlow<PrivacySettingsStore.State> by lazy {
        privacySettingsStore.stateFlow
    }

    fun onPrivacySettings(intent: PrivacySettingsStore.Intent) =
        privacySettingsStore.accept(intent)
    private val stickersGifsStore by lazy {
        instanceKeeper.getStore("stickers-gifs") {
            StickersGifsStoreFactory(storeFactory, client).create()
        }
    }
    val stickersGifs: StateFlow<StickersGifsStore.State> by lazy { stickersGifsStore.stateFlow }

    fun onStickersGifs(intent: StickersGifsStore.Intent) = stickersGifsStore.accept(intent)

    private val packPreviewDocuments = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /**
     * First real preview document of [pack], loading the full set once.
     * Catalog rows (installed, emoji, trending, archived) carry at most a
     * cover/thumb document id whose native file location was never
     * indexed, so downloading it directly always failed and every row
     * fell back to the generic icon. `messages.getStickerSet` indexes
     * the pack documents natively, which makes the preview download
     * work; the result is cached per pack for the component's life.
     */
    suspend fun stickerPackPreviewDocument(pack: StickerPack): Long? {
        packPreviewDocuments[pack.id]?.let { return it }
        val detail = when (val result = client.getStickerSet(pack.id, pack.accessHash)) {
            is Outcome.Ok -> result.value
            is Outcome.Err -> return null
        }
        val documentId = pack.previewDocumentIds.firstOrNull { it in detail.previewDocumentIds }
            ?: detail.previewDocumentIds.firstOrNull()
            ?: return null
        packPreviewDocuments[pack.id] = documentId
        return documentId
    }

    private val wallpaperStore by lazy {
        instanceKeeper.getStore("wallpapers") {
            WallpaperStoreFactory(storeFactory) { WallpaperRepository(it, client) }.create()
        }
    }
    val wallpapers: StateFlow<WallpaperStore.State> by lazy { wallpaperStore.stateFlow }

    private val accountStore by lazy {
        instanceKeeper.getStore("account") {
            AccountStoreFactory(storeFactory, client).create()
        }
    }
    val account: StateFlow<AccountStore.State> by lazy { accountStore.stateFlow }
    fun onAccount(intent: AccountStore.Intent) = accountStore.accept(intent)

    private val pageNavigation = StackNavigation<SettingsPage>()

    val pages: Value<ChildStack<SettingsPage, SettingsPage>> = childStack(
        source = pageNavigation,
        serializer = SettingsPage.serializer(),
        initialConfiguration = when {
            openProxy -> SettingsPage.Proxy
            openFolders -> SettingsPage.Folders
            openNotifications -> SettingsPage.Notifications
            else -> SettingsPage.Home
        },
        childFactory = { page, _ -> page },
    )

    /**
     * Back inside the currently visible page. The folders page installs a handler while an
     * editor is open so the first back press closes the editor instead of leaving Settings.
     */
    private var pageBackHandler: (() -> Boolean)? = null

    fun setPageBackHandler(handler: (() -> Boolean)?) {
        pageBackHandler = handler
    }

    init {
        accountUserIds.distinct().filter { it != activeAccountUserId }.forEach { userId ->
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        loadAccountDetails(userId) { details ->
                            mutableAccountDetails.update { it + (userId to details) }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the cached details if the refresh fails.
                }
            }
        }
        scope.launch {
            store.labels.collect { label ->
                when (label) {
                    SettingsStore.Label.LoggedOut -> onLoggedOut()
                }
            }
        }
        lifecycle.doOnDestroy { scope.cancel() }
    }

    override fun configureProxy(config: ProxyConfig) = client.configureProxy(config)
    override fun clearProxy() = client.clearProxy()
    override fun setTransportMode(mode: MtprotoTransportMode) = client.setTransportMode(mode)
    override suspend fun testProxyConnection() = client.connect()
    override suspend fun pingProxy(config: ProxyConfig) = client.pingProxy(config)

    fun onRefresh() = store.accept(SettingsStore.Intent.Refresh)
    fun onRefreshCache() = store.accept(SettingsStore.Intent.RefreshCache)
    fun onOpenWallpapers(cacheDirectory: java.io.File) = wallpaperStore.accept(
        WallpaperStore.Intent.Open(
            java.io.File(cacheDirectory, "wallpapers/${state.value.profile?.id?.value ?: 0L}"),
        )
    )

    fun onRetryWallpapers() = wallpaperStore.accept(WallpaperStore.Intent.Retry)
    fun onPreviewWallpaper(wallpaper: id.vern.zetagram.core.models.Wallpaper) =
        wallpaperStore.accept(WallpaperStore.Intent.Preview(wallpaper))

    fun onCloseWallpapers() = wallpaperStore.accept(WallpaperStore.Intent.Close)
    fun onClearCache() = store.accept(SettingsStore.Intent.ClearCache)
    fun onClearChatCache(chatId: Long) = store.accept(SettingsStore.Intent.ClearChatCache(chatId))
    fun onClearKinds(kinds: Set<String>) = store.accept(SettingsStore.Intent.ClearKinds(kinds))
    fun onCacheLimit(directory: java.io.File, limit: MediaCacheLimit) {
        scope.launch(Dispatchers.IO) { MediaCacheLimitStore.write(directory, limit) }
        mediaRepository?.setCacheLimit(limit.bytes)
    }

    fun onLogout() = store.accept(SettingsStore.Intent.Logout)
    fun onExportDebugStats() = store.accept(SettingsStore.Intent.ExportDebugStats)
    fun onClearDebugStats() = store.accept(SettingsStore.Intent.ClearDebugStats)
    fun openPage(page: SettingsPage) {
        if (page == SettingsPage.Data) onRefreshCache()
        pageNavigation.pushNew(page)
    }
    fun popPage() {
        if (pageBackHandler?.invoke() == true) return
        if (pages.value.backStack.isEmpty()) onBack() else pageNavigation.pop()
    }

    fun onBack() = onBack.invoke()
    fun onOpenProfile() = onOpenProfile(PeerId(0L))
    fun onNotification(intent: NotificationsStore.Intent) = notificationsStore.accept(intent)
    fun switchAccount(userId: Long) {
        if (userId == activeAccountUserId) return
        scope.launch { onSwitchAccount(userId) }
    }

    fun removeAccount(userId: Long) = scope.launch { onRemoveAccount(userId) }
    fun addAccount() = onAddAccount()
}
