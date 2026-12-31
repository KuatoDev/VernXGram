package id.vern.zetagram

import android.Manifest.permission
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.material3.ComposeMaterial3Flags
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.content.ContextCompat
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.DebugLog
import id.vern.zetagram.core.common.DebugStats
import id.vern.zetagram.core.common.MediaCacheLimitStore
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.PerfLog
import id.vern.zetagram.core.common.RuntimePressure
import id.vern.zetagram.core.common.TelegramCredentials
import id.vern.zetagram.core.common.TextToolsProviderSettings
import id.vern.zetagram.core.common.push.NotificationLocalStore
import id.vern.zetagram.core.database.DatabaseProvider
import id.vern.zetagram.core.database.MonogramDatabase
import id.vern.zetagram.core.database.OfflineWarmup
import id.vern.zetagram.core.database.OutgoingMediaFiles
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.models.AuthSession
import id.vern.zetagram.core.models.GeoPlace
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.DownloadState
import id.vern.zetagram.core.ui.FileLeases
import id.vern.zetagram.core.ui.ForumTopicsViewSettings
import id.vern.zetagram.core.ui.ImageCache
import id.vern.zetagram.core.ui.StoriesVisibilitySettings
import id.vern.zetagram.core.ui.TextToolsSettings
import id.vern.zetagram.core.ui.currentLocation
import id.vern.zetagram.core.ui.perf.perfSpan
import id.vern.zetagram.feature.chats.AccountMenuItem
import id.vern.zetagram.feature.dialog.clearDialogMemory
import id.vern.zetagram.feature.dialog.ui.stopAudioMessagePlayback
import id.vern.zetagram.feature.settings.ProxySettingsStore
import id.vern.zetagram.feature.settings.SettingsAccountDetails
import id.vern.zetagram.mtproto.MtprotoNativeLoader
import id.vern.zetagram.network.bridge.BridgedMtprotoClient
import id.vern.zetagram.network.bridge.ClientInitInfo
import id.vern.zetagram.network.bridge.MtprotoClient
import id.vern.zetagram.network.bridge.MtprotoTransportMode
import id.vern.zetagram.network.bridge.MtprotoUpdate
import id.vern.zetagram.network.bridge.ProxyConfig
import id.vern.zetagram.network.bridge.ProxyType
import id.vern.zetagram.network.bridge.defaultNetworkReconnects
import id.vern.zetagram.network.http.MediaFetchKind
import id.vern.zetagram.network.http.MediaPriority
import id.vern.zetagram.network.http.MediaRepository
import id.vern.zetagram.network.http.TelegramChunkFetcher
import id.vern.zetagram.network.http.TelegramInlineThumbPeek
import id.vern.zetagram.network.http.TelegramMediaFetcher
import id.vern.zetagram.network.http.TelegramPeerInlineThumbPeek
import id.vern.zetagram.push.AccountPushRouter
import id.vern.zetagram.push.FcmIngressTiming
import id.vern.zetagram.push.NotificationPresenter
import id.vern.zetagram.push.PushCoordinator
import id.vern.zetagram.push.SharedPushSecret
import id.vern.zetagram.push.startupPushOwner
import id.vern.zetagram.root.AccountDurableUpdateSink
import id.vern.zetagram.secret.SecretChatManager
import id.vern.zetagram.root.CloudDraftSync
import id.vern.zetagram.root.LiveLocationRuntime
import id.vern.zetagram.root.OutgoingTextSync
import id.vern.zetagram.root.editRetainedLiveLocation
import id.vern.zetagram.root.sendRetainedMessage
import id.vern.zetagram.sponsor.SponsorSyncManager
import id.vern.zetagram.widget.clearChatHomeEntries
import java.io.File
import java.util.Locale
import java.util.UUID

class MonogramApp : Application() {
    private lateinit var credentials: TelegramCredentials
    lateinit var accountRegistry: AccountRegistry
        private set
    lateinit var accountRuntimeManager: AccountRuntimeManager
        private set
    lateinit var client: BridgedMtprotoClient
        private set
    lateinit var mediaRepository: MediaRepository
        private set
    lateinit var notifications: NotificationLocalStore
        private set
    lateinit var push: PushCoordinator
    lateinit var pushRouter: AccountPushRouter
        private set

    lateinit var sponsorSync: SponsorSyncManager
        private set
    lateinit var sessionStore: SessionMetadataStore
        private set
    lateinit var warmup: OfflineWarmup
        private set

    private val settingsScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val accountOperations = Mutex()
    private val accountWorkManager: AccountWorkManager<AccountRuntime> by lazy {
        AccountWorkManager(
            scope = settingsScope,
            accountId = { it.account.userId },
            prepare = {
                it.markAuthorized()
                it.warmup.activateOutgoingAccount()
            },
        ) { runtime ->
            val draft =
                CloudDraftSync(
                    runtime.warmup,
                    runtime.client::getCloudDrafts,
                    { draft ->
                        val richMarkdown = draft.richMarkdown
                        if (!richMarkdown.isNullOrBlank()) {
                            runtime.client.saveRichCloudDraft(draft, richMarkdown)
                        } else {
                            runtime.client.saveCloudDraft(draft)
                        }
                    },
                )
            val outgoing =
                OutgoingTextSync(
                    runtime.warmup,
                    send = { row -> sendRetainedMessage(runtime.client, row) },
                    sendMedia = { row ->
                        id.vern.zetagram.root.sendRetainedMedia(
                            runtime.warmup,
                            runtime.client,
                            row,
                            secretClient = runtime.client,
                        )
                    },
                )
            object : AccountBackgroundWork {
                @Volatile
                private var running = false
                private var updateJob: Job? = null
                private var sessionLostJob: Job? = null

                override fun isRunning(): Boolean = running

                override fun start(scope: CoroutineScope) {
                    running = true
                    runtime.client.installDurableUpdateSink(
                        AccountDurableUpdateSink(
                            cache = runtime.warmup,
                            onSecretUpdate = { update ->
                                SecretChatManager.obtain(
                                    this@MonogramApp,
                                    runtime.client,
                                    runtime.account.userId.toString(),
                                ).onUpdate(update)
                            },
                        ),
                    )
                    draft.start(scope)
                    outgoing.start(scope)
                    updateJob =
                        scope.launch {
                            runtime.client.updates().collect { update ->
                                when (update) {
                                    is MtprotoUpdate.ChatsChanged -> {
                                        runtime.warmup.upsertChats(
                                            update.chats,
                                        )
                                    }

                                    is MtprotoUpdate.SyncState -> {
                                        if (!update.isSyncing) resume()
                                    }

                                    else -> {
                                        Unit
                                    }
                                }
                            }
                        }
                    sessionLostJob =
                        scope.launch {
                            runtime.client.sessionLost().first()
                            runtime.markSignInRequired()
                            accountStatusEvents.tryEmit(runtime.account.userId)
                            running = false
                            updateJob?.cancel()
                            outgoing.stop()
                            draft.stop()
                            runtime.warmup.deactivateOutgoingAccount()
                        }
                }

                override fun resume() {
                    if (!running) return
                    draft.resume()
                    outgoing.resume()
                }

                override suspend fun stop() {
                    running = false
                    updateJob?.cancelAndJoin()
                    updateJob = null
                    sessionLostJob?.cancelAndJoin()
                    sessionLostJob = null
                    outgoing.stop()
                    draft.stop()
                    runtime.warmup.deactivateOutgoingAccount()
                }
            }
        }
    }
    private val sharedPushSecret by lazy { SharedPushSecret(this) }
    private val accountStatusEvents = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val accountStatusChanges = accountStatusEvents.asSharedFlow()
    private val pushRouterCoordinatorIds = mutableSetOf<Long>()
    private val accountPushes = mutableMapOf<Long, PushCoordinator>()
    private val accountMediaRepositories =
        java.util.concurrent.ConcurrentHashMap<Long, MediaRepository>()

    @Volatile
    private var bootstrapMediaRepository: MediaRepository? = null

    // The native download-progress listener is process-global, so route each
    // callback to the account repository that owns the destination path.
    private val progressRepositories =
        java.util.concurrent.ConcurrentHashMap<String, MediaRepository>()

    private val ready = CompletableDeferred<Unit>()
    private val pushReady = StartupPushReadiness()
    private var downloadSettingsJob: Job? = null
    private val accountLiveLocations = mutableMapOf<BridgedMtprotoClient, LiveLocationRuntime>()
    internal val liveLocations: LiveLocationRuntime
        get() {
            val client = client
            val warmup = warmup
            return accountLiveLocations.getOrPut(client) {
                LiveLocationRuntime(activityScope, warmup, context = this, sample = {
                    currentLocation(
                        this,
                        allowCached = false,
                    )?.let {
                        GeoPlace(it.first, it.second)
                    }
                }, permitted = {
                    ContextCompat.checkSelfPermission(
                        this,
                        permission.ACCESS_COARSE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                        this,
                        permission.ACCESS_FINE_LOCATION,
                    ) == PackageManager.PERMISSION_GRANTED
                }, edit = { id, point ->
                    val epoch = warmup.outgoingAccountEpoch()
                    editRetainedLiveLocation(
                        client,
                        id,
                        point,
                    ) { warmup.outgoingAccountIsCurrent(epoch) }
                })
            }
        }
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val startedActivities = mutableSetOf<MainActivity>()
    private var activityIdleJob: Job? = null

    internal fun activityStarted(activity: MainActivity) {
        startedActivities.add(activity)
        updateActivityForeground()
    }

    internal fun activityStopped(activity: MainActivity) {
        startedActivities.remove(activity)
        updateActivityForeground()
    }

    private fun updateActivityForeground() {
        activityIdleJob?.cancel()
        activityIdleJob =
            activityScope.launch {
                awaitReady()
                val foreground = startedActivities.isNotEmpty()
                accountRuntimeManager.setUpdatesForeground(foreground)
                val activeUserId = accountRegistry.activeUserId
                if (activeUserId == null) push.setForeground(foreground)
                pushRouter.setForeground(foreground, activeUserId)
            }
    }

    private suspend fun startAccountPushes(
        readyUserIds: Set<Long>? = null,
        reregister: Boolean = true,
    ) {
        accountRuntimeManager.all().forEach { runtime ->
            val userId = runtime.account.userId
            if (readyUserIds != null && userId !in readyUserIds) return@forEach
            val existing = accountPushes[userId]
            if (
                userId in pushRouterCoordinatorIds &&
                accountPushCurrent(
                    existing,
                    pushRouter.coordinator(userId),
                    existing?.usesClient(runtime.client) == true,
                )
            ) {
                return@forEach
            }
            if (runtime.sessionStore.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0") return@forEach
            ensureAccountPush(runtime)
        }
        if (reregister) accountPushes.values.toList().forEach(PushCoordinator::requestReregister)
    }

    private fun createAccountPush(runtime: AccountRuntime): PushCoordinator {
        val userId = runtime.account.userId
        val coordinator =
            PushCoordinator(
                this,
                runtime.client,
                NotificationLocalStore(
                    this,
                    userId,
                    migrateLegacy = runtime.account.databaseName == "monogram.db",
                ),
                accountMedia(runtime),
                DefaultStoreFactory(),
                runtime.sessionStore,
                otherAccountUserIds = {
                    accountRegistry.all().map { it.userId }
                },
                sharedPushSecret = sharedPushSecret::get,
                notificationCache = runtime.warmup,
            )
        coordinator.setAccountUserId(userId)
        return coordinator
    }

    // Callers must only call this for an authorized account; a signed-out
    // account gets no coordinator and no push registration.
    // Returns the coordinator bound to the runtime client, or null on failure.
    private suspend fun ensureAccountPush(runtime: AccountRuntime): PushCoordinator? {
        val userId = runtime.account.userId
        var created: PushCoordinator? = null
        try {
            val existing = accountPushes[userId]
            val coordinator =
                when {
                    accountPushCurrent(
                        existing,
                        pushRouter.coordinator(userId),
                        existing?.usesClient(runtime.client) == true,
                    ) -> checkNotNull(existing)

                    existing != null -> {
                        // An unrouted coordinator was already stopped by its
                        // teardown; reusing it would register a dead scope.
                        accountPushes.remove(userId)
                        val routed = pushRouter.coordinator(userId)
                        val wasRouted = pushRouterCoordinatorIds.remove(userId)
                        if (routed !== existing) existing.stop()
                        if (wasRouted) pushRouter.unregister(userId)
                        createAccountPush(runtime).also { created = it }
                    }

                    ::push.isInitialized && push.usesClient(runtime.client) &&
                        accountPushes.none { (owner, candidate) -> owner != userId && candidate === push } -> push

                    else -> createAccountPush(runtime).also { created = it }
                }
            coordinator.setAccountUserId(userId)
            val routed = pushRouter.coordinator(userId)
            if (routed !== coordinator) {
                // Registering over a routed coordinator would leave the old
                // one started and push-registered for this account.
                if (routed != null) pushRouter.unregister(userId)
                coordinator.start()
                pushRouter.register(userId, coordinator)
                pushRouterCoordinatorIds += userId
            }
            accountPushes[userId] = coordinator
            return coordinator
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { discardCreatedAccountPush(userId, created) }
            throw cancelled
        } catch (_: Exception) {
            withContext(NonCancellable) {
                discardCreatedAccountPush(userId, created)
                // A stale routed id would make startAccountPushes skip every
                // retry for this account.
                if (pushRouter.coordinator(userId) == null) {
                    pushRouterCoordinatorIds.remove(userId)
                }
            }
            AppLog.warn("push", "account push setup unavailable")
            return null
        }
    }

    private suspend fun discardCreatedAccountPush(
        userId: Long,
        created: PushCoordinator?,
    ) {
        if (created == null) return
        runCatching {
            if (pushRouter.coordinator(userId) === created) {
                pushRouter.unregister(userId)
            } else {
                created.stop()
            }
        }
        if (accountPushes[userId] === created) accountPushes.remove(userId)
        if (pushRouter.coordinator(userId) == null) pushRouterCoordinatorIds.remove(userId)
    }

    data class PendingAccountAuthorization(
        val client: BridgedMtprotoClient,
        val sessionPath: File,
    )

    fun beginAdditionalAuthorization(): PendingAccountAuthorization {
        val path = File(filesDir, "accounts/.pending/${UUID.randomUUID()}/mtproto.session.json")
        return PendingAccountAuthorization(
            BridgedMtprotoClient(
                credentials = credentials,
                sessionPath = path.absolutePath,
                initConnection = monogramInitConnection(),
            ),
            path,
        )
    }

    suspend fun discardAdditionalAuthorization(pending: PendingAccountAuthorization) {
        withContext(Dispatchers.IO) {
            pending.client.close()
            val directory = pendingDirectory(pending)
            if (directory != null) {
                directory.deleteRecursively()
            } else {
                deleteAccountSessionFiles(pending.sessionPath)
            }
            Unit
        }
    }

    private fun pendingDirectory(pending: PendingAccountAuthorization): File? =
        pending.sessionPath.parentFile?.takeIf { it.parentFile?.name == ".pending" }

    suspend fun adoptAdditionalAuthorized(
        session: AuthSession,
        pending: PendingAccountAuthorization,
    ): Boolean = accountOperations.withLock { adoptAdditionalLocked(session, pending) }

    private suspend fun adoptAdditionalLocked(
        session: AuthSession,
        pending: PendingAccountAuthorization,
    ): Boolean {
        if (session.userId.value <= 0L || session.dcId <= 0) {
            AppLog.warn(
                "account",
                "Ignoring additional authorization with invalid account identity",
            )
            discardAdditionalAuthorization(pending)
            return false
        }
        val accountId = session.userId.value
        if (accountRegistry.get(accountId) != null) {
            // A fresh pending session cannot replace a stored session in place.
            discardAdditionalAuthorization(pending)
            return switchToRegisteredAccount(accountId)
        }
        val sessionPath = File(filesDir, "accounts/$accountId/mtproto.session.json")
        val previousAccountId = accountRuntimeManager.activeUserId() ?: accountRegistry.activeUserId
        var accountClient: BridgedMtprotoClient? = null
        var runtimeAdopted = false
        var storageClaimed = false
        var ensuredAccount: AccountRecord? = null
        try {
            withContext(Dispatchers.IO) {
                requireVacantAccountStorage(
                    filesDir,
                    noBackupFilesDir,
                    getDatabasePath("monogram-account-$accountId.db"),
                    accountId,
                )
            }
            storageClaimed = true
            val account =
                withContext(Dispatchers.IO) {
                    sessionPath.parentFile?.mkdirs()
                    pending.client.close()
                    MtprotoNativeLoader.promoteSession(pending.sessionPath, sessionPath)
                    accountRegistry.ensure(session, activate = false)
                }
            ensuredAccount = account
            check(account.sessionPath == sessionPath) { "Promoted session path mismatch" }
            val database = DatabaseProvider.get(this, account.userId)
            val accountSessionStore = SessionMetadataStore(database)
            accountSessionStore.saveAuthorized(session)
            val accountWarmup =
                OfflineWarmup(
                    database,
                    outgoingMediaFiles =
                        OutgoingMediaFiles(
                            File(noBackupFilesDir, "outgoing-media/${account.userId}"),
                        ),
                )
            val client =
                BridgedMtprotoClient(
                    credentials = credentials,
                    sessionPath = account.sessionPath.absolutePath,
                    initConnection = monogramInitConnection(),
                    providerAccountId = account.userId,
                )
            accountClient = client
            accountRuntimeManager.adopt(
                account,
                client,
                database,
                accountSessionStore,
                accountWarmup,
            )
            runtimeAdopted = true
            accountWorkManager.start(accountRuntimeManager.switchTo(account.userId))
            client.connect()
            startAccountPushes()
            check(accountPushes[account.userId]?.usesClient(client) == true) {
                "Account push coordinator unavailable"
            }
            bindActiveRuntime(accountRuntimeManager.switchTo(account.userId))
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                cleanupFailedAdditionalAdoption(
                    accountId,
                    pending,
                    accountClient,
                    runtimeAdopted,
                    storageClaimed,
                    ensuredAccount,
                    previousAccountId,
                )
            }
            throw cancelled
        } catch (_: Throwable) {
            AppLog.warn("account", "additional account adoption failed")
            withContext(NonCancellable) {
                cleanupFailedAdditionalAdoption(
                    accountId,
                    pending,
                    accountClient,
                    runtimeAdopted,
                    storageClaimed,
                    ensuredAccount,
                    previousAccountId,
                )
            }
            return false
        }
        withContext(NonCancellable) {
            runCatching { discardAdditionalAuthorization(pending) }
        }
        if (::sponsorSync.isInitialized) sponsorSync.onAuthStateChanged()
        return true
    }

    private suspend fun cleanupFailedAdditionalAdoption(
        accountId: Long,
        pending: PendingAccountAuthorization,
        accountClient: BridgedMtprotoClient?,
        runtimeAdopted: Boolean,
        storageClaimed: Boolean,
        ensuredAccount: AccountRecord?,
        previousAccountId: Long?,
    ) {
        runCatching { if (!runtimeAdopted) accountClient?.close() }
        runCatching { discardAdditionalAuthorization(pending) }
        if (ensuredAccount != null) {
            rollbackAdditionalAccount(ensuredAccount, runtimeAdopted)
        } else if (storageClaimed) {
            rollbackAdditionalStorage(accountId)
        }
        runCatching { restoreActiveAccount(previousAccountId) }
            .onFailure { AppLog.warn("account", "previous account restore failed") }
    }

    private suspend fun rollbackAdditionalAccount(
        account: AccountRecord,
        runtimeAdopted: Boolean,
    ) {
        if (runtimeAdopted) {
            runCatching { teardownAccountRuntime(account.userId) }
                .onFailure { AppLog.warn("account", "additional account rollback teardown failed") }
        }
        runCatching {
            NotificationPresenter.ordered {
                NotificationPresenter.clear(this, account.userId)
                NotificationLocalStore.clearAccount(this, account.userId)
            }
        }
        runCatching { ImageCache.release(account.mediaPath) }
        // Storage was vacant before this attempt, so removal cannot delete prior account data.
        runCatching { accountRuntimeManager.close(account.userId, removeStorage = true) }
            .onFailure {
                AppLog.warn("account", "additional account rollback failed; account remains registered")
            }
    }

    private fun rollbackAdditionalStorage(accountId: Long) {
        if (accountId <= 0L) return
        val database = getDatabasePath("monogram-account-$accountId.db")
        val paths =
            listOf(
                File(filesDir, "accounts/$accountId"),
                File(filesDir, "session-identity-$accountId.json"),
                File(noBackupFilesDir, "outgoing-media/$accountId"),
                database,
                File("${database.path}-journal"),
                File("${database.path}-wal"),
                File("${database.path}-shm"),
            )
        val removed = paths.map { path -> !path.exists() || path.deleteRecursively() }.all { it }
        if (!removed) {
            AppLog.warn("account", "additional account storage rollback failed")
        }
    }

    private suspend fun restoreActiveAccount(previousAccountId: Long?) {
        if (previousAccountId == null || accountRegistry.get(previousAccountId) == null) return
        val restored = accountRuntimeManager.switchTo(previousAccountId)
        startAccountPushes()
        bindActiveRuntime(restored)
    }

    private suspend fun switchToRegisteredAccount(userId: Long): Boolean {
        val previousAccountId = accountRuntimeManager.activeUserId() ?: accountRegistry.activeUserId
        return try {
            val runtime = accountRuntimeManager.switchTo(userId)
            startAccountPushes()
            val signedOut =
                runtime.status == AccountRuntimeStatus.SignInRequired ||
                    runtime.sessionStore.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0"
            check(signedOut || accountPushes[userId]?.usesClient(runtime.client) == true) {
                "Account push coordinator unavailable"
            }
            bindActiveRuntime(runtime)
            if (!signedOut) {
                try {
                    accountWorkManager.start(runtime)
                    runtime.client.connect()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    AppLog.warn("account", "registered account work start failed")
                }
            }
            true
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                if (previousAccountId != userId) {
                    runCatching { restoreActiveAccount(previousAccountId) }
                        .onFailure { AppLog.warn("account", "previous account restore failed") }
                }
            }
            throw cancelled
        } catch (_: Exception) {
            AppLog.warn("account", "switching to registered account failed")
            withContext(NonCancellable) {
                if (previousAccountId != userId) {
                    runCatching { restoreActiveAccount(previousAccountId) }
                        .onFailure { AppLog.warn("account", "previous account restore failed") }
                }
            }
            false
        }
    }

    private suspend fun teardownAccountRuntime(userId: Long) {
        // Entries go before unregistering suspends, so cancellation there
        // cannot strand a stopped coordinator for a later restore.
        val coordinator = accountPushes.remove(userId)
        pushRouterCoordinatorIds.remove(userId)
        if (pushRouter.coordinator(userId) !== coordinator) coordinator?.stop()
        pushRouter.unregister(userId)
        accountWorkManager.stop(userId)
        accountMediaRepositories.remove(userId)?.shutdown()
        accountRuntimeManager.all().firstOrNull { it.account.userId == userId }?.let { runtime ->
            clearDialogMemory(runtime.client)
            if (runtime.client === client) stopAudioMessagePlayback()
            accountLiveLocations.remove(runtime.client)?.stopAuthorized()
        }
        accountRuntimeManager.detach(userId)
    }

    suspend fun adoptAuthorizedAccount(session: AuthSession): Boolean =
        accountOperations.withLock {
            if (session.userId.value <= 0L || session.dcId <= 0) {
                AppLog.warn("account", "Ignoring authorization with invalid account identity")
                sessionStore.clearAuthorized()
                return@withLock false
            }
            val route =
                accountAuthorizationRoute(
                    accountRegistry.all().map { it.userId },
                    accountRegistry.activeUserId,
                    session.userId.value,
                )
            if (route != AccountAuthorizationRoute.Current) {
                val previous = accountRegistry.activeUserId?.let(accountRegistry::get)
                if (previous == null) {
                    AppLog.warn("account", "authorization has no account runtime to replace")
                    return@withLock false
                }
                return@withLock adoptReplacementLocked(session, previous)
            }
            // Reject before the registry adopts the account; failing after
            // adoption would leave a registered account with no live runtime.
            val existingMedia = accountMediaRepositories[session.userId.value]
            if (existingMedia != null && existingMedia !== mediaRepository) {
                AppLog.warn("account", "account media repository mismatch")
                return@withLock false
            }
            val account = withContext(Dispatchers.IO) { accountRegistry.adoptAuthorized(session) }
            accountMediaRepositories.putIfAbsent(account.userId, mediaRepository)
            val database =
                if (account.databaseName == "monogram.db") {
                    DatabaseProvider.get(this)
                } else {
                    DatabaseProvider.get(this, account.userId)
                }
            accountRuntimeManager.adopt(account, client, database, sessionStore, warmup)
            bootstrapMediaRepository = null
            val runtime = accountRuntimeManager.switchTo(account.userId)
            accountWorkManager.start(runtime)
            runtime.sessionStore.saveAuthorized(session)
            // A signed-out registered account has no coordinator yet; create and
            // bind it now that this account is authorized again. The account
            // is already adopted and authorized, so a push failure must not
            // report the adoption itself as failed; the next account switch
            // or startup retries the coordinator.
            val coordinator = ensureAccountPush(runtime)
            if (coordinator == null) {
                AppLog.warn("account", "authorized account push coordinator unavailable")
            } else if (!::push.isInitialized || push !== coordinator) {
                push = coordinator
                coordinator.requestReregister()
            }
            pushRouter.setForeground(startedActivities.isNotEmpty(), account.userId)
            if (::sponsorSync.isInitialized) sponsorSync.onAuthStateChanged()
            true
        }

    private suspend fun adoptReplacementLocked(
        session: AuthSession,
        previous: AccountRecord,
    ): Boolean =
        try {
            // Auth ran on the previous account's client, so its session file now
            // holds this account. The previous account stays registered, signed out.
            val pending = PendingAccountAuthorization(client, previous.sessionPath)
            sessionStore.clearAuthorized()
            teardownAccountRuntime(previous.userId)
            if (accountRegistry.get(session.userId.value) != null) {
                withContext(Dispatchers.IO) { deleteAccountSessionFiles(previous.sessionPath) }
                switchToRegisteredAccount(session.userId.value)
            } else {
                adoptAdditionalLocked(session, pending)
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                runCatching { restoreActiveAccount(previous.userId) }
                    .onFailure { AppLog.warn("account", "previous account restore failed") }
            }
            throw cancelled
        } catch (_: Exception) {
            AppLog.warn("account", "replacement account adoption failed")
            withContext(NonCancellable) {
                runCatching { restoreActiveAccount(previous.userId) }
                    .onFailure { AppLog.warn("account", "previous account restore failed") }
            }
            false
        }

    internal data class RootAccountBindings(
        val account: AccountRecord?,
        val accountUserIds: List<Long>,
        val client: BridgedMtprotoClient,
        val sessionStore: SessionMetadataStore,
        val warmup: OfflineWarmup,
        val mediaRepository: MediaRepository,
        val notifications: NotificationLocalStore,
        val push: PushCoordinator?,
        val liveLocations: LiveLocationRuntime,
    )

    internal suspend fun rootAccountBindings(): RootAccountBindings =
        accountOperations.withLock {
            val accounts = accountRegistry.all()
            val activeId = accountRegistry.activeUserId
            val account = activeId?.let { id -> accounts.firstOrNull { it.userId == id } }
            check(activeId == null || account != null) { "Active account unavailable" }
            if (account != null) {
                val runtime = accountRuntimeManager.active()
                check(
                    runtime != null && runtime.isValid() && runtime.account.userId == account.userId && runtime.client === client &&
                        runtime.sessionStore === sessionStore &&
                        runtime.warmup === warmup &&
                        accountMediaRepositories[account.userId] === mediaRepository,
                ) { "Active account runtime mismatch" }
            }
            val coordinator =
                if (activeId == null) push else pushRouter.coordinator(activeId) as? PushCoordinator
            RootAccountBindings(
                account,
                accounts.map { it.userId },
                client,
                sessionStore,
                warmup,
                mediaRepository,
                notifications,
                coordinator?.takeIf { it.usesClient(client) },
                liveLocations,
            )
        }

    suspend fun switchAccount(userId: Long) =
        accountOperations.withLock {
            if (accountRuntimeManager.activeUserId() != userId) {
                stopAudioMessagePlayback()
            }
            val runtime = accountRuntimeManager.switchTo(userId)
            startAccountPushes(setOf(userId), reregister = false)
            bindActiveRuntime(runtime)
            settingsScope.launch {
                if (!runtime.isValid() || runtime.status == AccountRuntimeStatus.SignInRequired || runtime.sessionStore.readMeta(
                        SessionMetadataStore.KEY_AUTHORIZED,
                    ) == "0"
                ) {
                    return@launch
                }
                runtime.client.connect()
            }
        }

    suspend fun removeAccount(userId: Long) =
        accountOperations.withLock {
            val account = accountRegistry.get(userId) ?: return@withLock
            require(canRemoveAccount(accountRegistry.all().size)) { "Cannot remove the last account" }
            accountRuntimeManager.requireAvailable(userId)
            teardownAccountRuntime(userId)
            NotificationPresenter.ordered {
                NotificationPresenter.clear(this, userId)
                NotificationLocalStore.clearAccount(this, userId)
                clearChatHomeEntries(this, userId)
            }
            ImageCache.release(account.mediaPath)
            accountRuntimeManager.close(userId, removeStorage = true)
            val nextId = accountRuntimeManager.activeUserId() ?: accountRegistry.activeUserId
            val nextRuntime = nextId?.let { accountRuntimeManager.switchTo(it) }
            startAccountPushes()
            nextRuntime?.let(::bindActiveRuntime)
            if (nextRuntime != null) {
                try {
                    if (nextRuntime.isValid() && nextRuntime.status != AccountRuntimeStatus.SignInRequired &&
                        nextRuntime.sessionStore.readMeta(
                            SessionMetadataStore.KEY_AUTHORIZED,
                        ) != "0"
                    ) {
                        if (nextRuntime.client.connect() is Outcome.Err) {
                            AppLog.warn("account", "remaining account connection failed")
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    AppLog.warn("account", "remaining account connection failed unexpectedly")
                }
            }
        }

    private fun bindActiveRuntime(runtime: AccountRuntime) {
        client = runtime.client
        mediaRepository = accountMedia(runtime)
        notifications =
            NotificationLocalStore(
                this,
                runtime.account.userId,
                migrateLegacy = runtime.account.databaseName == "monogram.db",
            )
        sessionStore = runtime.sessionStore
        warmup = runtime.warmup
        accountPushes[runtime.account.userId]
            ?.takeIf { it.usesClient(runtime.client) }
            ?.let { push = it }
        val foreground = startedActivities.isNotEmpty()
        pushRouter.setForeground(foreground, runtime.account.userId)
        applyDownloadSettingsToClient(runtime.client, DownloadSettings.state.value)
        settingsScope.launch {
            val premium = runtime.sessionStore.readPremium()
            if (runtime.isValid() && client === runtime.client) {
                DownloadSettings.setPremium(premium)
                applyDownloadSettingsToClient(runtime.client, DownloadSettings.state.value, isPremium = premium == true)
            }
        }
    }

    suspend fun accountMenuItems(): List<AccountMenuItem> =
        buildAccountMenuItems(
            accounts = accountRegistry.all(),
            activeUserId = accountRegistry.activeUserId,
            fallbackTitle = { userId ->
                getString(
                    id.vern.zetagram.feature.chats.R.string.chats_account_fallback,
                    userId,
                )
            },
            onError = { AppLog.warn("account", "account information unavailable") },
        ) { account ->
            val runtime = accountRuntimeManager.openIfPresent(account.userId)
            if (runtime != null) {
                AccountMenuMetadata(
                    authorized = runtime.status != AccountRuntimeStatus.SignInRequired && runtime.sessionStore.isAuthorized(),
                    profile = runtime.sessionStore.readProfile(account.userId),
                    mediaRepository = accountMedia(runtime),
                )
            } else {
                val (authorized, profile) = accountRuntimeManager.readMetadata(account)
                AccountMenuMetadata(
                    authorized = authorized,
                    profile = profile,
                    mediaRepository = accountMediaRepositories[account.userId],
                )
            }
        }

    suspend fun loadSettingsAccountDetails(
        userId: Long,
        publish: suspend (SettingsAccountDetails) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val (runtime, repository, cached) =
            accountOperations.withLock {
                val account = accountRegistry.get(userId) ?: return@withContext
                val runtime = accountRuntimeManager.open(account)
                Triple(runtime, accountMedia(runtime), runtime.sessionStore.readProfile(userId))
            }
        publish(
            SettingsAccountDetails(
                title = cached?.title?.takeIf { it.isNotBlank() },
                avatarCacheKey = cached?.avatarCacheKey,
                mediaRepository = repository,
                username = cached?.username,
                phone = cached?.phone,
            ),
        )
        currentCoroutineContext().ensureActive()
        if (!runtime.isValid() || runtime.status == AccountRuntimeStatus.SignInRequired || !runtime.sessionStore.isAuthorized() ||
            runtime.sessionStore.readAuthorizedUserId()?.value != userId
        ) {
            return@withContext
        }

        val fresh =
            (runtime.client.getProfile(PeerId(0)) as? Outcome.Ok)?.value?.takeIf { it.id.value == userId }
                ?: return@withContext
        val updated =
            accountOperations.withLock {
                if (accountRegistry.get(userId) == null || !runtime.isValid() ||
                    accountRuntimeManager
                        .all()
                        .none { it === runtime } || runtime.status == AccountRuntimeStatus.SignInRequired ||
                    !runtime.sessionStore.isAuthorized() ||
                    runtime.sessionStore.readAuthorizedUserId()?.value != userId
                ) {
                    return@withLock null
                }
                currentCoroutineContext().ensureActive()
                runtime.sessionStore.upsertProfile(fresh)
                val stored = runtime.sessionStore.readProfile(userId)
                SettingsAccountDetails(
                    title = stored?.title?.takeIf { it.isNotBlank() },
                    avatarCacheKey = stored?.avatarCacheKey,
                    mediaRepository = repository,
                    username = stored?.username,
                    phone = stored?.phone,
                )
            }
        currentCoroutineContext().ensureActive()
        if (updated != null) publish(updated)
    }

    suspend fun stopAccountWork(userId: Long) {
        accountWorkManager.stop(userId)
    }

    fun resumeActiveAccountWork() {
        val userId = accountRegistry.activeUserId ?: return
        settingsScope.launch { accountWorkManager.resume(userId) }
    }

    suspend fun awaitReady() = ready.await()

    fun handleFcm(
        payload: String?,
        ingress: FcmIngressTiming? = null,
        onComplete: (() -> Unit)? = null,
    ) {
        pushRouter.handleFcm(payload, ingress, onComplete)
    }

    fun awaitReadyBlocking(timeoutMs: Long = 20_000L): Boolean =
        runBlocking {
            try {
                withTimeout(timeoutMs) { ready.await() }
                true
            } catch (_: Exception) {
                false
            }
        }

    fun awaitPushReadyBlocking(timeoutMs: Long = 20_000L): Boolean = awaitFcmReadyBlocking(null, timeoutMs)

    internal fun awaitFcmReadyBlocking(
        payload: String?,
        timeoutMs: Long,
    ): Boolean =
        runBlocking {
            try {
                withTimeoutOrNull(timeoutMs) {
                    val owner =
                        if (payload != null && !pushReady.isComplete) {
                            ready.await()
                            withContext(Dispatchers.IO) { startupPushOwner(payload) }
                        } else {
                            null
                        }
                    pushReady.await(owner)
                    true
                } ?: false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
        }

    private fun startupPushOwner(payload: String): Long? =
        try {
            val secret = sharedPushSecret.readExisting()
            if (secret == null) {
                null
            } else {
                startupPushOwner(payload) { cipher -> client.decryptPushPayload(secret, cipher) }
                    ?.takeIf { accountRegistry.get(it) != null }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    fun launchWhenReady(block: suspend () -> Unit): Job =
        settingsScope.launch {
            ready.await()
            block()
        }

    fun launchWhenPushReady(block: suspend () -> Unit): Job =
        settingsScope.launch {
            pushReady.await()
            block()
        }

    private fun startObservingDownloadSettings() {
        downloadSettingsJob?.cancel()
        downloadSettingsJob =
            observePerAccountDownloadSettingsConcurrency(
                scope = settingsScope,
                states = DownloadSettings.state,
                clients = { state ->
                    val active =
                        if (::accountRuntimeManager.isInitialized) {
                            accountRuntimeManager.all().map { it.client to it.sessionStore.readPremium() }
                        } else {
                            emptyList()
                        }
                    active.ifEmpty { listOf(client to state.premium) }
                },
            )
    }

    private fun createMediaRepository(
        client: BridgedMtprotoClient,
        root: File,
        database: MonogramDatabase,
    ): MediaRepository {
        val repository =
            MediaRepository(
                cacheRoot = root,
                telegramChunkFetcher =
                    object : TelegramChunkFetcher {
                        override suspend fun fetch(
                            chatId: PeerId,
                            messageId: Int,
                            destPath: String,
                            offset: Long,
                        ): Outcome<String> = client.downloadMessageMediaChunk(chatId, messageId, destPath, offset)

                        override suspend fun fetchExpected(
                            chatId: PeerId,
                            messageId: Int,
                            destPath: String,
                            offset: Long,
                            expectedCacheKey: String,
                        ): Outcome<String> =
                            client.downloadMessageMediaChecked(
                                chatId,
                                messageId,
                                destPath,
                                expectedCacheKey,
                                MediaFetchKind.Full,
                                MediaPriority.VISIBLE,
                                offset,
                            )
                    },
                telegramFetcher =
                    object : TelegramMediaFetcher {
                        override suspend fun fetchExpectedMedia(
                            chatId: PeerId,
                            messageId: Int,
                            destPath: String,
                            kind: MediaFetchKind,
                            priority: Int,
                            expectedCacheKey: String,
                        ): Outcome<String> =
                            client.downloadMessageMediaChecked(
                                chatId,
                                messageId,
                                destPath,
                                expectedCacheKey,
                                kind,
                                priority,
                            )

                        override fun promote(
                            destPath: String,
                            priority: Int,
                        ) = client.promoteDownload(destPath, priority)

                        override suspend fun fetchMessageMedia(
                            chatId: PeerId,
                            messageId: Int,
                            destPath: String,
                            kind: MediaFetchKind,
                            priority: Int,
                        ): Outcome<String> =
                            when (kind) {
                                MediaFetchKind.Thumb -> {
                                    client.downloadMessageThumb(
                                        chatId,
                                        messageId,
                                        destPath,
                                        priority,
                                    )
                                }

                                MediaFetchKind.Display -> {
                                    client.downloadMessageDisplay(
                                        chatId,
                                        messageId,
                                        destPath,
                                        priority,
                                    )
                                }

                                MediaFetchKind.Full -> {
                                    client.downloadMessageMedia(
                                        chatId,
                                        messageId,
                                        destPath,
                                        priority,
                                    )
                                }
                            }
                    },
                customEmojiFetcher = { documentId, path, priority ->
                    client.downloadCustomEmoji(documentId, path, priority)
                },
                inlineThumbPeek =
                    TelegramInlineThumbPeek { chatId, messageId ->
                        client.peekMessageInlineThumb(chatId, messageId)
                    },
                peerInlineThumbPeek =
                    TelegramPeerInlineThumbPeek { peerId ->
                        client.peekPeerInlineThumb(peerId)
                    },
                cacheLimitBytes = MediaCacheLimitStore.current.value.bytes,
                accountPremium =
                    database.metaDao().observe(SessionMetadataStore.KEY_PREMIUM).map { it?.value == "1" },
            )
        progressRepositories[root.absolutePath] = repository
        client.setDownloadProgressListener { path, downloaded, total ->
            val owner = progressRepositories.entries
                .filter { (rootPath, _) -> path.startsWith(rootPath + File.separator) }
                .maxByOrNull { (rootPath, _) -> rootPath.length }
                ?.value ?: repository
            owner.onNativeProgress(path, downloaded, total)
        }
        return repository
    }

    private fun accountMedia(runtime: AccountRuntime): MediaRepository =
        accountMediaRepositories.computeIfAbsent(runtime.account.userId) {
            createMediaRepository(runtime.client, runtime.account.mediaPath, runtime.database)
        }

    private fun leaseAccountMediaFile(file: File): AutoCloseable? =
        acquireAccountMediaLease(file, accountMediaRepositories.values, bootstrapMediaRepository)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate() {
        super.onCreate()
        // Local settings (animations, gallery export, keep media, call data)
        // must be live before background downloads or calls read them.
        AccountLocalSettings.install(this)
        ComposeMaterial3Flags.isCheckboxStylingFixEnabled = true
        val startedAt = PerfLog.nowMs()
        PerfLog.event("startup:begin")
        perfSpan("app:settings") {
            AppLog.init(cacheDir)
        }
        RuntimePressure.networkConstrained = {
            getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork == null
        }
        RuntimePressure.thermal = {
            if (Build.VERSION.SDK_INT < 29) {
                false
            } else {
                val status =
                    getSystemService(android.os.PowerManager::class.java)?.currentThermalStatus ?: 0
                status >= android.os.PowerManager.THERMAL_STATUS_SEVERE
            }
        }
        RuntimePressure.databaseBusy = {
            DatabaseProvider.roomQueueDepth() > 4
        }
        settingsScope.launch(Dispatchers.IO) {
            perfSpan("app:debugStats") {
                DebugStats.install(BuildConfig.DEBUG, cacheDir)
                DebugLog.install(BuildConfig.DEBUG || BuildConfig.BUILD_TYPE == "beta")
            }
        }
        settingsScope.launch(Dispatchers.IO) {
            try {
                val steps = firstPaintSteps()
                runFirstPaintStartup(settingsScope, steps)
                ready.complete(Unit)
                PerfLog.mark("app:ready", PerfLog.nowMs() - startedAt)
                settingsScope.launch { steps.mediaMigration() }
                startAfterFirstPaint(steps, settingsScope)
                settingsScope.launch {
                    defaultNetworkReconnects(this@MonogramApp).collect {
                        accountRuntimeManager.wakeUpdatesOnReconnect()
                    }
                }
                pushReady.complete()
            } catch (cancelled: CancellationException) {
                ready.completeExceptionally(cancelled)
                pushReady.complete(cancelled)
                throw cancelled
            } catch (error: Throwable) {
                AppLog.warn("startup", "init failed")
                ready.completeExceptionally(error)
                pushReady.complete(error)
            }
        }
        PerfLog.mark("app:onCreate", PerfLog.nowMs() - startedAt)
    }

    private fun firstPaintSteps(): StartupSteps {
        credentials =
            TelegramCredentials(
                apiId = BuildConfig.TELEGRAM_API_ID,
                apiHash = BuildConfig.TELEGRAM_API_HASH,
            )
        val durableMedia = File(filesDir, "media")
        val cacheMedia = File(cacheDir, "media")

        fun currentAccount(): AccountRecord? =
            if (::accountRegistry.isInitialized) {
                accountRegistry.activeUserId?.let(accountRegistry::get)
            } else {
                null
            }

        fun currentMediaRoot(): File = currentAccount()?.mediaPath ?: durableMedia
        lateinit var db: MonogramDatabase
        lateinit var startupWarmup: OfflineWarmup
        return StartupSteps(
            openDatabase = {
                accountRegistry = AccountRegistry(filesDir).also { it.load() }
                val account = accountRegistry.activeForStartup()
                db =
                    perfSpan("app:database") {
                        if (account == null || account.databaseName == "monogram.db") {
                            DatabaseProvider.get(this)
                        } else {
                            DatabaseProvider.get(this, account.userId)
                        }
                    }
                warmup =
                    OfflineWarmup(
                        db,
                        outgoingMediaFiles =
                            OutgoingMediaFiles(
                                File(noBackupFilesDir, "outgoing-media"),
                            ),
                    )
                sessionStore = SessionMetadataStore(db)
            },
            installAppearance = {
                perfSpan("app:appearance") {
                    AppearanceSettings.install(this)
                    ChatLock.install(this)
                    TextToolsSettings.install(this)
                    TextToolsProviderSettings.install(this)
                    ForumTopicsViewSettings.install(this)
                    StoriesVisibilitySettings.install(this)
                }
            },
            createClient = {
                MtprotoNativeLoader.initializePlatformVerifier(this)
                val sessionFile =
                    currentAccount()?.sessionPath ?: File(filesDir, "mtproto.session.json")
                if (currentAccount()?.databaseName == null || currentAccount()?.databaseName == "monogram.db") {
                    perfSpan("app:tdlibImport") {
                        runCatching {
                            TdlibSessionImport.maybeImport(filesDir, sessionFile, cacheDir)
                        }.onFailure { AppLog.warn("session", "tdlib import failed") }
                    }
                }
                accountRuntimeManager =
                    AccountRuntimeManager(
                        context = this,
                        registry = accountRegistry,
                        credentials = credentials,
                        initConnection = monogramInitConnection(),
                    )
                val runtime =
                    currentAccount()?.let {
                        accountRuntimeManager.switchTo(it.userId)
                    }
                client = runtime?.client ?: perfSpan("app:client") {
                    BridgedMtprotoClient(
                        credentials = credentials,
                        sessionPath = sessionFile.absolutePath,
                        initConnection = monogramInitConnection(),
                        providerAccountId = currentAccount()?.userId,
                    )
                }
                if (runtime != null) {
                    warmup = runtime.warmup
                    sessionStore = runtime.sessionStore
                }
                ProxySettingsStore.load(this)?.let { saved ->
                    val applied =
                        runCatching {
                            val transportMode =
                                MtprotoTransportMode.valueOf(saved.transportMode.uppercase())
                            val proxyType = ProxyType.valueOf(saved.kind)
                            if (proxyType == ProxyType.NONE) {
                                false
                            } else {
                                client.setTransportMode(
                                    transportMode,
                                ) is Outcome.Ok &&
                                    client.configureProxy(
                                        ProxyConfig(
                                            proxyType,
                                            saved.host,
                                            saved.port,
                                            saved.username,
                                            saved.password,
                                            saved.secret,
                                        ),
                                    ) is Outcome.Ok
                            }
                        }.getOrDefault(false)
                    if (!applied) {
                        runCatching { client.clearProxy() }
                        runCatching { client.setTransportMode(MtprotoTransportMode.PADDED_INTERMEDIATE) }
                        ProxySettingsStore.clearActive(this)
                        ProxySettingsStore.markStartupFailure(this)
                        AppLog.warn("proxy", "stored proxy settings rejected")
                    }
                }
                startupWarmup = warmup
            },
            installImageCache = {
                perfSpan("app:imageCache") { ImageCache.install(this) }
            },
            cleanup = {
                sessionStore.readAuthorizedUserId()?.let { userId ->
                    check(currentAccount()?.userId?.let { it == userId.value } != false) {
                        "Account registry and database identity differ"
                    }
                    val dcId = sessionStore.readMeta(SessionMetadataStore.KEY_DC_ID)?.toIntOrNull()
                    if (userId.value <= 0L || dcId == null || dcId <= 0) {
                        AppLog.warn("account", "Ignoring invalid persisted account identity")
                        sessionStore.clearAuthorized()
                    } else {
                        val account = accountRegistry.adoptLegacy(AuthSession(userId, dcId))
                        accountRuntimeManager.adopt(
                            account = account,
                            client = client,
                            database = db,
                            sessionStore = sessionStore,
                            warmup = warmup,
                        )
                    }
                }
                try {
                    startupWarmup.prepareStartupSnapshot(sessionStore)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    AppLog.warn("warmup", "startup cleanup failed")
                }
            },
            maintainCache = {
                val started = PerfLog.nowMs()
                try {
                    startupWarmup.pruneExpiredCache(force = true)
                } finally {
                    PerfLog.mark("cache:startupPrune", PerfLog.nowMs() - started)
                }
            },
            prewarm = {
                if (BuildConfig.STARTUP_PREWARM && sessionStore.readMeta(SessionMetadataStore.KEY_AUTHORIZED) != "0") {
                    val started = PerfLog.nowMs()
                    when (val result = runCatching { client.connect() }.getOrNull()) {
                        is Outcome.Ok -> {
                            PerfLog.mark(
                                "app:prewarm",
                                PerfLog.nowMs() - started,
                                "result=ok",
                            )
                        }

                        is Outcome.Err -> {
                            PerfLog.mark(
                                "app:prewarm",
                                PerfLog.nowMs() - started,
                                "result=err",
                            )
                        }

                        null -> {
                            PerfLog.mark(
                                "app:prewarm",
                                PerfLog.nowMs() - started,
                                "result=throw",
                            )
                        }
                    }
                }
            },
            mediaMigration = {
                TdlibSessionImport.wipeTdlib(filesDir, cacheDir)
                val durableMedia = currentMediaRoot()
                if ((currentAccount() == null || currentAccount()?.databaseName == "monogram.db") && !durableMedia.exists() &&
                    cacheMedia.exists()
                ) {
                    runCatching {
                        cacheMedia.copyRecursively(
                            durableMedia,
                            overwrite = false,
                        )
                    }.onFailure { AppLog.warn("media", "cache migration failed") }
                }
            },
            installDownloadSettings = {
                perfSpan("app:downloadConcurrency") {
                    installAndApplyDownloadSettings(
                        install = { DownloadSettings.install(this) },
                        readPremium = sessionStore::readPremium,
                        setPremium = DownloadSettings::setPremium,
                        readState = { DownloadSettings.state.value },
                        applyToClient = { state -> applyDownloadSettingsToClient(client, state) },
                    )
                    startObservingDownloadSettings()
                    MediaCacheLimitStore.install(filesDir)
                }
            },
            createMedia = {
                val durableMedia = currentMediaRoot()
                val mediaDatabase = accountRuntimeManager.active()?.database ?: db
                val client = client
                val warmup = warmup
                mediaRepository =
                    perfSpan("app:mediaRepository") {
                        createMediaRepository(client, durableMedia, mediaDatabase)
                    }
                val accountId = currentAccount()?.userId
                if (accountId != null) {
                    accountMediaRepositories[accountId] = mediaRepository
                } else {
                    bootstrapMediaRepository = mediaRepository
                }
                val repository = mediaRepository
                FileLeases.leaser = ::leaseAccountMediaFile
                settingsScope.launch {
                    ready.await()
                    warmup.prepareRecentHistory()
                    warmup.recentHistory.warmedMessages().forEach { message ->
                        if (!message.thumbCacheKey.isNullOrBlank()) {
                            repository.ensureLocalMessageThumb(message, MediaPriority.THUMB)
                        }
                    }
                }
            },
            createPush = {
                notifications =
                    NotificationLocalStore(
                        this,
                        currentAccount()?.userId,
                        migrateLegacy = currentAccount()?.databaseName == "monogram.db",
                    )
                push =
                    perfSpan("app:push") {
                        PushCoordinator(
                            this,
                            client,
                            notifications,
                            mediaRepository,
                            DefaultStoreFactory(),
                            sessionStore,
                            otherAccountUserIds = {
                                accountRegistry.all().map { it.userId }
                            },
                            sharedPushSecret = sharedPushSecret::get,
                            notificationCache = warmup,
                        )
                    }
                pushRouter = AccountPushRouter()
                currentAccount()?.userId?.let { userId ->
                    push.setAccountUserId(userId)
                    pushRouter.register(userId, push)
                    accountPushes[userId] = push
                    pushRouterCoordinatorIds += userId
                }
                sponsorSync =
                    SponsorSyncManager(
                        settingsScope,
                        client,
                        db.sponsorDao(),
                        sessionStore,
                    )
            },
            startPush = {
                runCatching { push.start() }.onFailure {
                    AppLog.warn(
                        "startup",
                        "push start failed",
                    )
                }
            },
            startAccounts = {
                try {
                    val readyUserIds =
                        accountOperations.withLock {
                            val ready =
                                prepareStartupAccounts(
                                    accounts = accountRegistry.all(),
                                    activeUserId = accountRegistry.activeUserId,
                                    onUnavailable = {
                                        AppLog.warn(
                                            "startup",
                                            "account storage unavailable",
                                        )
                                    },
                                    preferredUserId = { pushReady.preferredOwner },
                                ) { account ->
                                    val runtime = accountRuntimeManager.open(account)
                                    runtime.client.installDurableUpdateSink(
                                        AccountDurableUpdateSink(
                                            cache = runtime.warmup,
                                            onSecretUpdate = { update ->
                                                SecretChatManager.obtain(
                                                    this@MonogramApp,
                                                    runtime.client,
                                                    runtime.account.userId.toString(),
                                                ).onUpdate(update)
                                            },
                                        ),
                                    )
                                    if (runtime.client !== client) {
                                        val premium = runtime.sessionStore.readPremium()
                                        applyDownloadSettingsToClient(
                                            runtime.client,
                                            DownloadSettings.state.value,
                                            isPremium = premium == true,
                                        )
                                    }
                                    startAccountPushes(setOf(account.userId), reregister = false)
                                    if (pushRouter.coordinator(account.userId) != null) {
                                        pushReady.markOwnerReady(account.userId)
                                    }
                                }
                            accountPushes.values.toList().forEach(PushCoordinator::requestReregister)
                            pushReady.complete()
                            ready
                        }
                    accountRuntimeManager.startAll(readyUserIds)
                    accountOperations.withLock {
                        for (runtime in accountRuntimeManager.all()) {
                            if (runtime.account.userId !in readyUserIds) continue
                            try {
                                if (runtime.sessionStore.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0") continue
                                if (runtime.client.isLocallyAuthorized() == Outcome.Ok(true)) {
                                    accountWorkManager.start(runtime)
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                AppLog.warn("startup", "account background work unavailable")
                            }
                        }
                        startAccountPushes(readyUserIds)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    AppLog.warn("startup", "account clients start failed")
                    throw error
                }
            },
            startSponsor = {
                runCatching { sponsorSync.start() }.onFailure {
                    AppLog.warn(
                        "startup",
                        "sponsor start failed",
                    )
                }
            },
        )
    }

    private fun monogramInitConnection(): ClientInitInfo {
        val locale = Locale.getDefault()
        return ClientInitInfo(
            deviceModel = initDeviceModel(),
            systemVersion =
                Build.VERSION.RELEASE.orEmpty().ifBlank {
                    "SDK ${Build.VERSION.SDK_INT}"
                },
            appVersion = BuildConfig.VERSION_NAME.ifBlank { "0" },
            systemLangCode = locale.language.ifBlank { "en" },
            langPack = "android",
            langCode = locale.toLanguageTag().ifBlank { "en" },
        )
    }
}

internal fun acquireAccountMediaLease(
    file: File,
    repositories: Collection<MediaRepository>,
    bootstrap: MediaRepository?,
): AutoCloseable? = repositories.firstNotNullOfOrNull { it.leaseFile(file) } ?: bootstrap?.leaseFile(file)

internal fun canRemoveAccount(accountCount: Int): Boolean = accountCount > 1

internal enum class AccountAuthorizationRoute {
    Current,
    Additional,
    Registered,
}

internal fun accountAuthorizationRoute(
    registeredUserIds: Collection<Long>,
    activeUserId: Long?,
    sessionUserId: Long,
): AccountAuthorizationRoute =
    when {
        registeredUserIds.isEmpty() || activeUserId == sessionUserId -> AccountAuthorizationRoute.Current
        sessionUserId in registeredUserIds -> AccountAuthorizationRoute.Registered
        else -> AccountAuthorizationRoute.Additional
    }

internal fun <T> accountPushCurrent(
    existing: T?,
    routed: T?,
    usesRuntimeClient: Boolean,
): Boolean = existing != null && routed === existing && usesRuntimeClient

internal fun shouldRecreateAfterAuthorization(
    adopted: Boolean,
    registeredChanged: Boolean,
    activeChanged: Boolean,
    clientChanged: Boolean,
    pushBoundBefore: Boolean,
    pushBoundAfter: Boolean,
): Boolean =
    clientChanged ||
        (adopted && (registeredChanged || activeChanged || (!pushBoundBefore && pushBoundAfter)))

internal suspend fun installAndApplyDownloadSettings(
    install: () -> Unit,
    readPremium: suspend () -> Boolean?,
    setPremium: (Boolean?) -> Unit,
    readState: () -> DownloadState,
    applyToClient: (DownloadState) -> Unit,
) {
    install()
    setPremium(readPremium())
    applyToClient(readState())
}

internal fun applyDownloadSettingsToClient(
    targetClient: MtprotoClient,
    state: DownloadState,
    isPremium: Boolean? = state.premium,
) {
    targetClient.applyDownloadConcurrency(state.effectiveLanesFor(isPremium == true), state.parts)
    targetClient.setFilePartKib(state.filePartKib)
    targetClient.setDownloadChunkKib(256)
}

internal fun observeDownloadSettingsConcurrency(
    scope: CoroutineScope,
    states: Flow<DownloadState>,
    clients: suspend () -> List<MtprotoClient>,
): Job =
    observePerAccountDownloadSettingsConcurrency(scope, states) { state ->
        clients().map { it to state.premium }
    }

internal fun observePerAccountDownloadSettingsConcurrency(
    scope: CoroutineScope,
    states: Flow<DownloadState>,
    clients: suspend (DownloadState) -> List<Pair<MtprotoClient, Boolean?>>,
): Job =
    scope.launch {
        states
            .distinctUntilChangedBy { Triple(it.effectiveLanes, it.parts, it.filePartKib) }
            .collect { state ->
                clients(state).forEach { (target, isPremium) ->
                    applyDownloadSettingsToClient(target, state, isPremium = isPremium)
                }
            }
    }

private fun initDeviceModel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    if (isEmulatorDevice(model)) return "Android Emulator"
    return when {
        model.isEmpty() && manufacturer.isEmpty() -> "Android"
        model.isEmpty() -> manufacturer
        manufacturer.isEmpty() || model.startsWith(manufacturer, ignoreCase = true) -> model
        else -> "$manufacturer $model"
    }
}

private fun isEmulatorDevice(model: String): Boolean {
    val fingerprint = Build.FINGERPRINT.orEmpty()
    val product = Build.PRODUCT.orEmpty()
    val hardware = Build.HARDWARE.orEmpty()
    return fingerprint.startsWith("generic") ||
        fingerprint.contains(
            "emulator",
            ignoreCase = true,
        ) || product.contains("sdk", ignoreCase = true) ||
        hardware.contains(
            "goldfish",
            ignoreCase = true,
        ) || hardware.contains("ranchu", ignoreCase = true) ||
        model.contains(
            "sdk_gphone",
            ignoreCase = true,
        ) || model.contains("emulator", ignoreCase = true) ||
        model.contains(
            "google_sdk",
            ignoreCase = true,
        )
}
