package id.vern.zetagram

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.arkivanov.decompose.defaultComponentContext
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.common.PerfLog
import id.vern.zetagram.core.database.SessionMetadataStore
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.ImageCache
import id.vern.zetagram.core.ui.ThemePreference
import id.vern.zetagram.core.ui.media.LocalPictureInPictureActive
import id.vern.zetagram.core.ui.media.LocalPictureInPictureController
import id.vern.zetagram.core.ui.media.MediaPlaybackHolder
import id.vern.zetagram.core.ui.media.MediaSurface
import id.vern.zetagram.core.ui.media.MediaViewerPipStage
import id.vern.zetagram.core.ui.media.MediaViewerSharedRoot
import id.vern.zetagram.core.ui.media.PictureInPictureController
import id.vern.zetagram.core.ui.theme.MonogramTheme
import id.vern.zetagram.feature.call.CallSession
import id.vern.zetagram.push.NotificationAccountRoute
import id.vern.zetagram.push.NotificationPresenter
import id.vern.zetagram.push.notificationAccountRoute
import id.vern.zetagram.root.IncomingShare
import id.vern.zetagram.root.IncomingShareStager
import id.vern.zetagram.root.RootComponent
import id.vern.zetagram.root.RootContent
import android.graphics.Color as AndroidColor

open class MainActivity : ComponentActivity() {
    private lateinit var root: RootComponent
    private val startupReady = CompletableDeferred<Unit>()
    private var startJob: Job? = null
    private var inPictureInPicture by mutableStateOf(false)
    private var pendingIncomingShare: IncomingShare? = null
    private var shareIntentHandled = false
    private var notificationIntentHandled = false
    private var linkIntentHandled = false
    private var accountSwitchUserId: Long? = null
    private var accountSwitchDestination: RootComponent.Config? = null

    companion object {
        private const val STATE_INCOMING_SHARE = "main.incoming_share"
        private const val STATE_SHARE_INTENT_HANDLED = "main.share_intent_handled"
        private const val STATE_NOTIFICATION_INTENT_HANDLED = "main.notification_intent_handled"
        private const val STATE_LINK_INTENT_HANDLED = "main.link_intent_handled"
        private const val STATE_SWITCH_USER_ID = "main.switch_user_id"
        private const val STATE_SWITCH_DESTINATION = "main.switch_destination"
    }

    /** Only this activity owns the PiP window; the media viewer stays in its dialog. */
    private val pictureInPicture =
        object : PictureInPictureController {
            override val supported: Boolean
                get() =
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        packageManager.hasSystemFeature(
                            PackageManager.FEATURE_PICTURE_IN_PICTURE,
                        )

            override fun enter() {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
                if (!supported) return
                // Last gate for every caller: the PiP stage renders the session
                // queue, and locked-chat media must not float over other apps
                // while PiP keeps the vault session open (no onStop relock).
                val queue = MediaPlaybackHolder.peek()?.queue.orEmpty()
                if (queue.any { it.sourceChatId?.let(ChatLock::isLocked) == true }) return
                val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                runCatching { enterPictureInPictureMode(params) }
            }

            override fun updateActions(
                playing: Boolean,
                canSkipNext: Boolean,
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
                if (!supported) return
                runCatching {
                    setPictureInPictureParams(
                        PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build(),
                    )
                }
            }
        }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPictureInPicture = isInPictureInPictureMode
        if (isInPictureInPictureMode && ChatLock.requiresSecureWindow()) {
            // PiP never stops the activity, so onStop would not relock the
            // vault: tapping the PiP window would return to unlocked locked
            // chats with no authentication. Relock on entry instead. The
            // playing video is from an ordinary chat (enter() refuses locked
            // queues), so it keeps playing; stopLockedPlayback only drops a
            // locked queue if one somehow got in.
            ChatLock.relock()
            MediaPlaybackHolder.peek()?.stopLockedPlayback()
        }
        MediaPlaybackHolder.peek()?.attachSurface(
            if (isInPictureInPictureMode) {
                MediaSurface.PIP
            } else {
                MediaSurface.MINI_PLAYER
            },
        )
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        // In-app language (A32) for pre-API-33; newer Android uses LocaleManager.
        val tag = AccountLocalSettings.languageTag(newBase)
        if (tag.isBlank() || Build.VERSION.SDK_INT >= 33) {
            super.attachBaseContext(newBase)
            return
        }
        val locale = java.util.Locale.forLanguageTag(tag)
        java.util.Locale.setDefault(locale)
        val config = android.content.res.Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AccountLocalSettings.install(this)
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !startupReady.isCompleted }
        super.onCreate(savedInstanceState)
        pendingIncomingShare =
            IncomingShare.fromBundle(
                savedInstanceState?.getBundle(STATE_INCOMING_SHARE),
            )
        shareIntentHandled = savedInstanceState?.getBoolean(STATE_SHARE_INTENT_HANDLED) == true
        notificationIntentHandled =
            savedInstanceState?.getBoolean(STATE_NOTIFICATION_INTENT_HANDLED) == true
        linkIntentHandled = savedInstanceState?.getBoolean(STATE_LINK_INTENT_HANDLED) == true
        accountSwitchUserId = savedInstanceState?.getLong(STATE_SWITCH_USER_ID)?.takeIf { it != 0L }
        accountSwitchDestination =
            accountSwitchDestinationFromKey(
                savedInstanceState?.getString(STATE_SWITCH_DESTINATION),
            )
        val crashLog = AppLog.readCrashLog()
        if (crashLog != null) {
            AppLog.clearCrashLog()
            startActivity(CrashActivity.intent(this, crashLog))
            finish()
            return
        }
        if (this !is BubbleActivity) {
            enableEdgeToEdge(
                statusBarStyle =
                    SystemBarStyle.auto(
                        lightScrim = AndroidColor.TRANSPARENT,
                        darkScrim = AndroidColor.TRANSPARENT,
                    ),
                navigationBarStyle =
                    SystemBarStyle.auto(
                        lightScrim = AndroidColor.TRANSPARENT,
                        darkScrim = AndroidColor.TRANSPARENT,
                    ),
            )
        }
        val app = application as MonogramApp
        val componentContext = defaultComponentContext()
        lifecycleScope.launch {
            app.accountStatusChanges.collect {
                if (startupReady.isCompleted && !isFinishing) recreate()
            }
        }
        lifecycleScope.launch {
            app.awaitReady()
            withContext(Dispatchers.IO) {
                BenchmarkSeed.prepareForLaunch(app, intent)
            }
            if (!notificationIntentHandled && isNotificationIntent(intent.action)) {
                when (
                    val route =
                        notificationAccountRoute(
                            intent.getLongExtra(NotificationPresenter.EXTRA_ACCOUNT_USER_ID, 0L),
                            app.accountRegistry.activeUserId,
                            app.accountRegistry.all(),
                        )
                ) {
                    NotificationAccountRoute.Reject -> {
                        finish()
                        return@launch
                    }

                    NotificationAccountRoute.Open -> {
                        Unit
                    }

                    is NotificationAccountRoute.Switch -> {
                        app.switchAccount(route.userId)
                    }
                }
            }
            val bindings = app.rootAccountBindings()

            fun boundAccountId(): Long? =
                bindings.account?.userId
                    ?: app.accountRegistry.activeUserId?.takeIf { app.client === bindings.client }

            val startOnHome =
                withContext(Dispatchers.IO) {
                    resolveStartOnHome(
                        sessionAuthorized = { bindings.sessionStore.isAuthorized() },
                        locallyAuthorized = { bindings.client.isLocallyAuthorized() },
                        explicitlySignedOut = {
                            bindings.sessionStore.readMeta(SessionMetadataStore.KEY_AUTHORIZED) == "0"
                        },
                    )
                }
            // An existing session skips onboarding for good, not just this launch.
            if (startOnHome) OnboardingStore.markCompleted(this@MainActivity)
            root =
                RootComponent(
                    componentContext = componentContext,
                    storeFactory = DefaultStoreFactory(),
                    client = bindings.client,
                    warmup = bindings.warmup,
                    sessionStore = bindings.sessionStore,
                    mediaRepository = bindings.mediaRepository,
                    startOnHome = startOnHome,
                    accountSwitchDestination =
                        accountSwitchDestination.takeIf {
                            accountSwitchUserId == bindings.account?.userId
                        },
                    pushRegistration = bindings.push,
                    notificationLocal = bindings.notifications,
                    onIncomingShareConsumed = { pendingIncomingShare = null },
                    bubbleChatId =
                        if (this@MainActivity is BubbleActivity) {
                            intent.getLongExtra(NotificationPresenter.EXTRA_CHAT_ID, 0L).takeIf { it != 0L }
                        } else {
                            null
                        },
                    liveLocations = bindings.liveLocations,
                    onRootBack = { finish() },
                    onAccountWorkStop = {
                        boundAccountId()?.let { app.stopAccountWork(it) }
                    },
                    onAccountWorkResume = {
                        if (app.client === bindings.client) app.resumeActiveAccountWork()
                    },
                    onAccountAuthorized = { session ->
                        val registeredBefore = app.accountRegistry.all().map { it.userId }
                        val activeBefore = app.accountRegistry.activeUserId
                        val pushBoundBefore = app.push.usesClient(bindings.client)
                        val adopted = app.adoptAuthorizedAccount(session)
                        if (
                            shouldRecreateAfterAuthorization(
                                adopted = adopted,
                                registeredChanged =
                                    app.accountRegistry.all().map { it.userId } != registeredBefore,
                                activeChanged = app.accountRegistry.activeUserId != activeBefore,
                                clientChanged = app.client !== bindings.client,
                                pushBoundBefore = pushBoundBefore,
                                pushBoundAfter = app.push.usesClient(app.client),
                            )
                        ) {
                            recreate()
                        }
                        adopted
                    },
                    onBeginAddAccount = app::beginAdditionalAuthorization,
                    onAdditionalAccountAuthorized = { session, pending ->
                        val clientBefore = app.client
                        val adopted = app.adoptAdditionalAuthorized(session, pending)
                        if (adopted || app.client !== clientBefore) recreate()
                        adopted
                    },
                    onDiscardAddAccount = app::discardAdditionalAuthorization,
                    onAccountLoggedOut = {
                        val userId = boundAccountId()
                        if (userId != null) app.stopAccountWork(userId)
                        if (userId != null && app.accountRegistry.all().size > 1) {
                            app.removeAccount(userId)
                            recreate()
                        }
                    },
                    accountUserIds = bindings.accountUserIds,
                    loadAccountMenuItems = {
                        val started = PerfLog.nowMs()
                        val items = withContext(Dispatchers.IO) { app.accountMenuItems() }
                        PerfLog.mark(
                            "startup:accountMenuItems",
                            PerfLog.nowMs() - started,
                            "accounts=${items.size}",
                        )
                        items
                    },
                    loadAccountDetails = app::loadSettingsAccountDetails,
                    activeAccountUserId = bindings.account?.userId,
                    activeAccountDcId = bindings.account?.dcId,
                    onSwitchAccount = { userId ->
                        val destination = root.accountSwitchDestination()
                        app.switchAccount(userId)
                        accountSwitchUserId = userId
                        accountSwitchDestination = destination
                        recreate()
                    },
                    onRemoveAccount = { userId ->
                        app.removeAccount(userId)
                        recreate()
                    },
                    appContext = applicationContext,
                )
            accountSwitchUserId = null
            accountSwitchDestination = null
            if (pendingIncomingShare != null) {
                root.openIncomingShare(pendingIncomingShare!!)
            } else if (shouldHandleIncomingIntent(
                    intent.action,
                    shareIntentHandled,
                    notificationIntentHandled,
                    linkIntentHandled,
                )
            ) {
                handleIncomingIntent(intent)
            }
            val imageCacheRoot = bindings.mediaRepository.cacheRoot
            setContent {
                ImageCache.AccountScope(imageCacheRoot) {
                    val appearance by AppearanceSettings.state.collectAsState()
                    val accountLocal by AccountLocalSettings.state.collectAsState()
                    var minuteOfDay by remember {
                        mutableIntStateOf(
                            java.util.Calendar.getInstance().let {
                                it.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                                    it.get(java.util.Calendar.MINUTE)
                            },
                        )
                    }
                    LaunchedEffect(accountLocal.nightSchedule) {
                        while (accountLocal.nightSchedule) {
                            minuteOfDay = java.util.Calendar.getInstance().let {
                                it.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                                    it.get(java.util.Calendar.MINUTE)
                            }
                            kotlinx.coroutines.delay(30_000)
                        }
                    }
                    // FLAG_SECURE has one owner: this activity. The effect
                    // stays composed while the passcode lock screen replaces
                    // RootContent, so the lock screen and the recents
                    // thumbnail stay secure; RootContent only reports a
                    // locked chat in its stack through ChatLock.
                    val chatLock by ChatLock.state.collectAsState()
                    val secureWindow = accountLocal.screenshotBlock ||
                        (accountLocal.hasPasscode && !accountLocal.unlocked) ||
                        (chatLock.sessionUnlocked && chatLock.lockedIds.isNotEmpty()) ||
                        chatLock.lockedChatOnScreen
                    DisposableEffect(secureWindow) {
                        if (secureWindow) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            setRecentsScreenshotEnabled(!secureWindow)
                        }
                        onDispose { }
                    }
                    val locked = accountLocal.hasPasscode && !accountLocal.unlocked
                    val systemDark = isSystemInDarkTheme()
                    val darkTheme =
                        if (accountLocal.nightSchedule) {
                            AccountLocalSettings.isScheduledNight(minuteOfDay)
                        } else {
                            when (appearance.theme) {
                                ThemePreference.Light -> false
                                ThemePreference.Dark -> true
                                ThemePreference.System -> systemDark
                            }
                        }
                    MonogramTheme(
                        darkTheme = darkTheme,
                        dynamicColor = appearance.dynamicColor,
                        accentPreset = appearance.accentPreset,
                        fontWeightDelta = appearance.fontWeightDelta,
                        fontWidth = appearance.fontWidth,
                        fontRoundness = appearance.fontRoundness,
                    ) {
                        val pip = remember { pictureInPicture }
                        CompositionLocalProvider(
                            LocalPictureInPictureController provides pip,
                            LocalPictureInPictureActive provides inPictureInPicture,
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.surface,
                            ) {
                                var showOnboarding by remember {
                                    mutableStateOf(
                                        this@MainActivity !is BubbleActivity &&
                                            OnboardingStore.shouldShow(
                                                this@MainActivity,
                                                startOnHome,
                                            ),
                                    )
                                }
                                if (locked) {
                                    PasscodeLockScreen(modifier = Modifier.fillMaxSize())
                                } else if (showOnboarding) {
                                    OnboardingScreen(
                                        onFinished = {
                                            OnboardingStore.markCompleted(this@MainActivity)
                                            showOnboarding = false
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else if (inPictureInPicture) {
                                    val session = MediaPlaybackHolder.peek()
                                    if (session?.current != null) {
                                        MediaViewerPipStage(
                                            session = session,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        RootContent(
                                            component = root,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                } else {
                                    MediaViewerSharedRoot {
                                        RootContent(
                                            component = root,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            startupReady.complete(Unit)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            shareIntentHandled = false
        }
        if (isNotificationIntent(intent.action)) notificationIntentHandled = false
        if (intent.dataString != null) linkIntentHandled = false
        if (startupReady.isCompleted) handleIncomingIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingIncomingShare?.toBundle()?.let { outState.putBundle(STATE_INCOMING_SHARE, it) }
        outState.putBoolean(STATE_NOTIFICATION_INTENT_HANDLED, notificationIntentHandled)
        outState.putBoolean(STATE_LINK_INTENT_HANDLED, linkIntentHandled)
        accountSwitchUserId?.let { outState.putLong(STATE_SWITCH_USER_ID, it) }
        accountSwitchDestination?.let {
            outState.putString(STATE_SWITCH_DESTINATION, accountSwitchDestinationKey(it))
        }
        outState.putBoolean(
            STATE_SHARE_INTENT_HANDLED,
            shareIntentHandled || runCatching { root.hasIncomingShare() }.getOrDefault(false),
        )
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        AccountLocalSettings.onForeground()
        startJob?.cancel()
        val app = application as MonogramApp
        app.activityStarted(this)
        startJob =
            lifecycleScope.launch {
                app.awaitReady()
                // First run asks from onboarding, with an explanation first.
                if (OnboardingStore.isCompleted(this@MainActivity)) {
                    app.push.requestPermission(this@MainActivity)
                }
                startupReady.await()
                val started = PerfLog.nowMs()
                when (val result = runCatching { app.client.connect() }.getOrNull()) {
                    is Outcome.Ok -> {
                        PerfLog.mark(
                            "activity:connect",
                            PerfLog.nowMs() - started,
                            "result=ok",
                        )
                    }

                    is Outcome.Err -> {
                        PerfLog.mark(
                            "activity:connect",
                            PerfLog.nowMs() - started,
                            "result=err",
                        )
                    }

                    null -> {
                        PerfLog.mark("activity:connect", PerfLog.nowMs() - started, "result=throw")
                    }
                }
            }
    }

    override fun onStop() {
        // Locked chats hide again as soon as the app leaves the foreground.
        // The device-credential prompt also stops us; relock keeps the
        // pending unlock alive for that stop only.
        ChatLock.relock()
        AccountLocalSettings.onBackground()
        // Locked-chat audio must not keep playing into the background, and
        // its sender/caption must leave the media notification with it.
        MediaPlaybackHolder.peek()?.stopLockedPlayback()
        val app = application as MonogramApp
        startJob?.cancel()
        app.activityStopped(this)
        super.onStop()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            lifecycleScope.launch {
                val share =
                    withContext(Dispatchers.IO) {
                        IncomingShareStager.stage(
                            this@MainActivity,
                            intent,
                            isPremium = DownloadSettings.state.value.premium == true,
                        )
                    } ?: return@launch
                pendingIncomingShare = share
                shareIntentHandled = true
                root.openIncomingShare(share)
            }
            return
        }
        if (isNotificationIntent(intent.action)) {
            val registry = (application as MonogramApp).accountRegistry
            val accountId = intent.getLongExtra(NotificationPresenter.EXTRA_ACCOUNT_USER_ID, 0L)
            when (
                val route =
                    notificationAccountRoute(
                        accountId,
                        registry.activeUserId,
                        registry.all(),
                    )
            ) {
                NotificationAccountRoute.Reject -> {
                    notificationIntentHandled = true
                    return
                }

                NotificationAccountRoute.Open -> {
                    Unit
                }

                is NotificationAccountRoute.Switch -> {
                    lifecycleScope.launch {
                        (application as MonogramApp).switchAccount(route.userId)
                        recreate()
                    }
                    return
                }
            }
            notificationIntentHandled = true
        }
        if (intent.action == CallSession.ACTION_OPEN_CALL) {
            root.openCallScreen()
            return
        }
        if (intent.action == NotificationPresenter.ACTION_OPEN_CHAT) {
            val chatId = intent.getLongExtra(NotificationPresenter.EXTRA_CHAT_ID, 0L)
            val messageId = intent.getIntExtra(NotificationPresenter.EXTRA_MESSAGE_ID, 0)
            val topicId = intent.getIntExtra(NotificationPresenter.EXTRA_TOPIC_ID, 0)
            val secretChat = intent.getBooleanExtra(NotificationPresenter.EXTRA_SECRET_CHAT, false)
            if (chatId != 0L) {
                root.openFromNotification(chatId, messageId, topicId, openSecretChat = secretChat)
            }
            return
        }
        if (intent.action == NotificationPresenter.ACTION_OPEN_NOTIFICATIONS) {
            root.openNotificationSettings()
            return
        }
        val uri = intent.dataString ?: return
        root.openTelegramUri(uri)
        linkIntentHandled = true
    }
}

internal fun isNotificationIntent(action: String?): Boolean =
    action == NotificationPresenter.ACTION_OPEN_CHAT || action == NotificationPresenter.ACTION_OPEN_NOTIFICATIONS

internal fun shouldHandleIncomingIntent(
    action: String?,
    shareHandled: Boolean,
    notificationHandled: Boolean,
    linkHandled: Boolean = false,
): Boolean =
    when {
        action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE -> !shareHandled
        isNotificationIntent(action) -> !notificationHandled
        else -> !linkHandled
    }

internal fun accountSwitchDestinationKey(destination: RootComponent.Config): String =
    when (destination) {
        is RootComponent.Config.Settings -> {
            when {
                destination.openProxy -> "settings_proxy"
                destination.openFolders -> "settings_folders"
                destination.openNotifications -> "settings_notifications"
                else -> "settings"
            }
        }

        RootComponent.Config.Proxy -> {
            "proxy"
        }

        else -> {
            "home"
        }
    }

internal fun accountSwitchDestinationFromKey(key: String?): RootComponent.Config? =
    when (key) {
        "home" -> RootComponent.Config.Home
        "settings" -> RootComponent.Config.Settings()
        "settings_proxy" -> RootComponent.Config.Settings(openProxy = true)
        "settings_folders" -> RootComponent.Config.Settings(openFolders = true)
        "settings_notifications" -> RootComponent.Config.Settings(openNotifications = true)
        "proxy" -> RootComponent.Config.Proxy
        else -> null
    }
