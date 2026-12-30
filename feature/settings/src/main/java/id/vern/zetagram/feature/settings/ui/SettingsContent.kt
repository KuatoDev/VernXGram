package id.vern.zetagram.feature.settings.ui

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import id.vern.zetagram.core.ui.components.AppScaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.Direction
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.predictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.predictiveBackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimator
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.backhandler.BackHandler
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.DebugLog
import id.vern.zetagram.core.common.DebugStats
import id.vern.zetagram.core.common.MediaCacheLimitStore
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.peerAvatarCacheKey
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.DownloadSettings
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.components.AppBarSyncTitle
import id.vern.zetagram.core.ui.components.AppStatusBanner
import id.vern.zetagram.core.ui.components.AppSyncStatus
import id.vern.zetagram.core.ui.components.LocalNavSharedActive
import id.vern.zetagram.core.ui.components.LocalNavSharedDepth
import id.vern.zetagram.core.ui.components.SettingsStaggerScope
import id.vern.zetagram.core.ui.components.navSettingsTitleKey
import id.vern.zetagram.core.ui.components.navSharedBounds
import id.vern.zetagram.core.ui.components.navSpringSpec
import id.vern.zetagram.core.ui.components.rememberAvatarVideoPoster
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.rememberCacheGeneration
import id.vern.zetagram.core.ui.rememberEnsuredFile
import id.vern.zetagram.core.ui.rememberStrippedPreview
import id.vern.zetagram.feature.settings.DevicesStore
import id.vern.zetagram.feature.settings.R
import id.vern.zetagram.feature.settings.SettingsComponent
import id.vern.zetagram.feature.settings.SettingsFolderHost
import id.vern.zetagram.feature.settings.SettingsPage
import id.vern.zetagram.feature.settings.confirmedChatClear
import id.vern.zetagram.feature.settings.kindsToClear
import id.vern.zetagram.feature.settings.selectableCacheKinds
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.components.AppTopBar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalDecomposeApi::class)
@Composable
fun SettingsContent(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
    gestureDispatcher: BackDispatcher? = null,
    folders: SettingsFolderHost? = null,
) {
    val state by component.state.collectAsStateWithLifecycle()
    val chatLock by ChatLock.state.collectAsStateWithLifecycle()
    // Collected here so notification exception lists and counts re-run the
    // moment the vault relocks, instead of keeping locked names on screen.
    val hiddenLockedIds = if (chatLock.sessionUnlocked) emptySet() else chatLock.lockedIds
    // Locked chats stay unnamed in the storage list while the vault is closed.
    val visibleCacheChats = remember(state.cacheChats, chatLock.lockedIds, chatLock.sessionUnlocked) {
        if (chatLock.sessionUnlocked) {
            state.cacheChats
        } else {
            state.cacheChats.filter { it.chatId !in chatLock.lockedIds }
        }
    }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var confirmRemoveAccount by remember { mutableStateOf<Long?>(null) }
    var confirmClearLogs by rememberSaveable { mutableStateOf(false) }
    var logQuery by rememberSaveable { mutableStateOf("") }
    var logKindName by rememberSaveable { mutableStateOf("all") }
    var logShareFailed by rememberSaveable { mutableStateOf(false) }
    val logContext = LocalContext.current
    var clearSelection by remember { mutableStateOf<Set<String>?>(null) }
    var confirmChatId by remember { mutableStateOf<Long?>(null) }
    var debugStatsExpanded by rememberSaveable { mutableStateOf("") }
    val pages by component.pages.subscribeAsState()
    val page = pages.active.instance
    val layoutDirection = LocalLayoutDirection.current
    val direction = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
    val motion = animationsEnabled()
    val pageBackHandler = remember(component, gestureDispatcher) {
        MultiBackHandler(listOfNotNull(component.backHandler, gestureDispatcher))
    }
    SideEffect { component.setPageBackHandler(folders?.onBack) }
    DisposableEffect(Unit) { onDispose { component.setPageBackHandler(null) } }
    val pageAnimation = remember(pageBackHandler, direction, motion) {
        // Same navigation spring as the root stack; Animations off snaps and
        // the predictive-back gesture moves nothing.
        val spec: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
            if (motion) navSpringSpec() else snap()
        // Same opaque morph as the root stack: the back page stays
        // static, opaque and full-size, and only the front page morphs
        // (slide, grow from 94%, rounded corners, shadow) over it.
        // Parallaxing and shrinking the back page opened a band of plain
        // Scaffold background between the pages mid-transition: the
        // flash on opening a sub-page and on going back.
        val pageSlide = stackAnimator(animationSpec = spec) { factor, animDirection, content ->
            content(
                Modifier.graphicsLayer {
                    val width = size.width
                    // Spring overshoot pushes factor below 0 on settle;
                    // the morph follows its magnitude so no gap opens.
                    val morph = kotlin.math.abs(factor).coerceIn(0f, 1f)
                    when (animDirection) {
                        Direction.ENTER_FRONT, Direction.EXIT_FRONT -> {
                            translationX = direction * width * factor
                            val scale = 1f - 0.06f * morph
                            scaleX = scale
                            scaleY = scale
                            shape = RoundedCornerShape((28f * morph).dp)
                            clip = morph > 0f
                            shadowElevation = 24f * morph
                        }

                        // Static, opaque, full-size: no transform at all.
                        Direction.ENTER_BACK, Direction.EXIT_BACK -> Unit
                    }
                },
            )
        }
        predictiveBackAnimation<SettingsPage, SettingsPage>(
            backHandler = pageBackHandler,
            fallbackAnimation = stackAnimation(pageSlide),
            selector = { event, _, _ ->
                predictiveBackAnimatable(
                    initialBackEvent = event,
                    // Animations off: no finger-following translation; the
                    // gesture still commits/cancels through the same handler.
                    exitModifier = { progress, _ ->
                        if (!motion) {
                            Modifier
                        } else {
                            Modifier.graphicsLayer {
                                translationX = size.width * progress * direction
                                val scale = 1f - 0.08f * progress
                                scaleX = scale
                                scaleY = scale
                                shape = RoundedCornerShape((28f * progress).dp)
                                clip = true
                                shadowElevation = 24f * progress
                            }
                        }
                    },
                    // Revealed page static, opaque, full-size, exactly
                    // as in the fallback animation above.
                    enterModifier = { _, _ -> Modifier },
                )
            },
            onBack = component::popPage,
        )
    }
    // Forward pushes morph the tile title into the top-bar title; on back the
    // exiting title morphs to the tile and the revealed title just appears.
    val pageDepth = pages.items.size
    var previousPageDepth by remember { mutableStateOf(pageDepth) }
    val pageForward = pageDepth >= previousPageDepth
    SideEffect { previousPageDepth = pageDepth }
    val pageStates = rememberSaveableStateHolder()
    // Page keys that have already staggered in this Settings session.
    // A page revealed by back recomposes from scratch; without this it
    // staggered again on every return instead of resting in place.
    val staggeredPages = remember { mutableSetOf<String>() }
    val profile = state.profile
    val title = when (page) {
        SettingsPage.Home -> {
            stringResource(R.string.settings_title)
        }

        SettingsPage.Search -> {
            stringResource(R.string.settings_search_title)
        }

        SettingsPage.Passkeys -> {
            stringResource(R.string.settings_passkeys)
        }

        SettingsPage.Devices -> {
            stringResource(R.string.settings_devices)
        }

        SettingsPage.Contacts -> {
            stringResource(R.string.settings_contacts)
        }

        SettingsPage.DeviceScanner -> {
            stringResource(R.string.settings_devices_link)
        }

        SettingsPage.Proxy -> {
            stringResource(R.string.settings_proxy)
        }

        SettingsPage.Data -> {
            stringResource(R.string.settings_data)
        }

        SettingsPage.DebugStats -> {
            stringResource(R.string.settings_debug_stats)
        }

        SettingsPage.Logs -> {
            stringResource(R.string.settings_logs)
        }

        is SettingsPage.AutoDownload -> {
            stringResource(
                when (page.network) {
                    "mobile" -> R.string.settings_autodownload_mobile
                    "roaming" -> R.string.settings_autodownload_roaming
                    else -> R.string.settings_autodownload_wifi
                },
            )
        }

        SettingsPage.Appearance -> {
            stringResource(R.string.settings_storage_chats)
        }

        SettingsPage.TextTools -> {
            stringResource(R.string.settings_text_tools)
        }

        SettingsPage.Premium -> {
            stringResource(R.string.settings_premium)
        }

        SettingsPage.Commerce -> {
            stringResource(R.string.settings_commerce)
        }

        SettingsPage.Notifications -> {
            stringResource(R.string.settings_notifications)
        }

        is SettingsPage.NotificationCategory -> {
            stringResource(
                when (page.kind) {
                    "chats" -> R.string.settings_notifications_groups
                    "broadcasts" -> R.string.settings_notifications_channels
                    else -> R.string.settings_notifications_private
                },
            )
        }

        SettingsPage.NotificationExceptions -> {
            stringResource(R.string.settings_notifications_exceptions)
        }

        SettingsPage.NotificationDebug -> {
            stringResource(R.string.settings_notifications_debug)
        }

        SettingsPage.Wallpaper -> {
            stringResource(R.string.settings_wallpaper)
        }

        SettingsPage.Folders -> {
            folders?.title ?: stringResource(R.string.settings_folders)
        }

        SettingsPage.Archive -> {
            stringResource(R.string.settings_archive)
        }

        SettingsPage.Privacy -> {
            stringResource(R.string.settings_privacy)
        }

        SettingsPage.StickersGifs -> {
            stringResource(R.string.settings_stickers_gifs)
        }

        SettingsPage.Account -> {
            stringResource(R.string.settings_account)
        }

        SettingsPage.Themes -> {
            stringResource(R.string.settings_theme_catalog)
        }
    }

    AppScaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (page != SettingsPage.DeviceScanner) {
                AppTopBar(
                    windowInsets = WindowInsets.statusBars,
                    title = {
                        AppAnimatedContent(
                            targetState = Triple(
                                title,
                                page == SettingsPage.Home,
                                settingsPageKey(page),
                            ),
                            // The new title enters opaque, morphing by
                            // scale on the navigation spring while the
                            // shared bounds carry it between tile and
                            // top bar; it never dips invisible. The old
                            // title fades out fast instead of staying
                            // opaque under the new one and popping away
                            // when the spring settles.
                            transitionSpec = {
                                if (motion) {
                                    scaleIn(navSpringSpec(), initialScale = 0.85f) togetherWith
                                        fadeOut(tween(90)) +
                                        scaleOut(navSpringSpec(), targetScale = 0.85f)
                                } else {
                                    scaleIn(snap(), initialScale = 1f) togetherWith
                                        scaleOut(snap(), targetScale = 1f)
                                }
                            },
                            label = "settingsTitle",
                        ) { (barTitle, home, pageKey) ->
                            if (home) {
                                AppBarSyncTitle(
                                    idleTitle = barTitle,
                                    sync = when {
                                        state.loading && profile == null -> AppSyncStatus.Connecting
                                        state.loading -> AppSyncStatus.Syncing
                                        else -> AppSyncStatus.Hidden
                                    },
                                )
                            } else {
                                CompositionLocalProvider(
                                    LocalNavSharedDepth provides 100,
                                    LocalNavSharedActive provides
                                        (pageKey == settingsPageKey(page)),
                                ) {
                                    Text(
                                        barTitle,
                                        style = MaterialTheme.typography.titleLargeEmphasized,
                                        maxLines = 1,
                                        modifier = Modifier.navSharedBounds(
                                            navSettingsTitleKey(pageKey),
                                            enterFromShared = pageForward,
                                            crossFade = false,
                                        ),
                                    )
                                }
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (page == SettingsPage.Home) {
                                    component.onBack()
                                } else {
                                    component.popPage()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.settings_back),
                            )
                        }
                    },
                    actions = {
                        if (page == SettingsPage.Home) {
                            IconButton(
                                onClick = { component.openPage(SettingsPage.Search) },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(
                                        R.string.settings_search_title,
                                    ),
                                )
                            }
                        }
                        if (page == SettingsPage.Devices) {
                            val devices by component.devices.collectAsStateWithLifecycle()
                            IconButton(
                                onClick = { component.onDevices(DevicesStore.Intent.Refresh) },
                                enabled = !devices.loading,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.settings_devices_refresh),
                                )
                            }
                        }
                        if (page == SettingsPage.Logs) {
                            LogsTopActions(
                                onShare = {
                                    val kind = debugLogKind(logKindName)
                                    logShareFailed = !shareDebugLog(
                                        logContext,
                                        DebugLog.exportText(kind, logQuery),
                                    )
                                },
                                onClear = { confirmClearLogs = true },
                            )
                        }
                        if (page == SettingsPage.Folders && folders != null) {
                            AppAnimatedContent(
                                targetState = folders.isEditing,
                                // Same rule as the title: new actions
                                // opaque, old actions fade out fast so
                                // nothing pops at the end.
                                transitionSpec = {
                                    if (motion) {
                                        scaleIn(navSpringSpec(), initialScale = 0.7f) togetherWith
                                            fadeOut(tween(90)) +
                                            scaleOut(navSpringSpec(), targetScale = 0.7f)
                                    } else {
                                        scaleIn(snap(), initialScale = 1f) togetherWith
                                            scaleOut(snap(), targetScale = 1f)
                                    }
                                },
                                label = "foldersActions",
                            ) { editing ->
                                Row {
                                    if (editing) {
                                        TextButton(
                                            onClick = folders.onSave,
                                            enabled = folders.canSave,
                                        ) {
                                            Text(stringResource(R.string.settings_save))
                                        }
                                    } else {
                                        IconButton(onClick = folders.onAdd) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = stringResource(R.string.settings_folders_add),
                                            )
                                        }
                                        IconButton(onClick = folders.onRefresh) {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = stringResource(R.string.settings_folders_refresh),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Children(
            stack = component.pages,
            modifier = Modifier.fillMaxSize(),
            animation = pageAnimation,
        ) { child ->
            val childIndex = pages.items.indexOfFirst { it.instance === child.instance }
            CompositionLocalProvider(
                LocalNavSharedDepth provides (10 + childIndex.coerceAtLeast(0)),
                LocalNavSharedActive provides (child.instance == page),
            ) {
            pageStates.SaveableStateProvider(settingsPageKey(child.instance)) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                SettingsStaggerScope(
                    animateEntrance = settingsPageKey(child.instance) !in staggeredPages,
                ) {
                    SideEffect { staggeredPages.add(settingsPageKey(child.instance)) }
                    when (val visiblePage = child.instance) {
                        SettingsPage.Search -> {
                            SettingsSearch(
                                component,
                                innerPadding,
                                isPremium = profile?.isPremium,
                            )
                        }

                        SettingsPage.Passkeys -> {
                            PasskeysSettings(
                                component,
                                innerPadding,
                            )
                        }

                        SettingsPage.Devices -> {
                            DevicesSettings(
                                component,
                                innerPadding,
                            )
                        }

                        SettingsPage.Contacts -> {
                            ContactSyncSettings(
                                component,
                                innerPadding,
                            )
                        }

                        SettingsPage.DeviceScanner -> {
                            DeviceQrScanner(
                                onScanned = component::onDeviceScanned,
                                onBack = component::popPage,
                                modifier = Modifier,
                            )
                        }

                        SettingsPage.Home -> {
                            val accountDetails by component.accountDetails.collectAsStateWithLifecycle()
                            val cacheGeneration = rememberCacheGeneration(
                                remember(component.mediaRepository, profile?.id, profile?.avatarCacheKey) {
                                    profile?.id?.let { peer ->
                                        component.mediaRepository?.cacheGeneration(
                                            listOf(
                                                peerAvatarCacheKey(peer, profile.avatarCacheKey),
                                                peerAvatarCacheKey(peer),
                                            ),
                                        )
                                    }
                                },
                            )
                            val avatarFile = rememberEnsuredFile(
                                generation = cacheGeneration,
                                identity = Triple(component.mediaRepository, profile?.id?.value, profile?.avatarCacheKey),
                                resolve = {
                                    val peer = profile?.id ?: return@rememberEnsuredFile null
                                    val cacheKey = profile.avatarCacheKey ?: return@rememberEnsuredFile null
                                    component.mediaRepository?.cachedFile(peerAvatarCacheKey(peer, cacheKey))
                                },
                                ensure = {
                                    val repo = component.mediaRepository ?: return@rememberEnsuredFile null
                                    val peer = profile?.id ?: return@rememberEnsuredFile null
                                    val key = peerAvatarCacheKey(peer, profile.avatarCacheKey)
                                    when (val result = repo.ensureLocalAvatar(peer, key)) {
                                        is Outcome.Ok -> result.value
                                        is Outcome.Err -> null
                                    }
                                },
                            )
                            val selfAvatarPreview = rememberStrippedPreview(
                                identity = Triple(
                                    component.mediaRepository,
                                    profile?.id,
                                    profile?.avatarCacheKey,
                                ),
                                demand = avatarFile == null && profile?.avatarCacheKey != null,
                            ) {
                                profile?.id?.let {
                                    component.mediaRepository?.peerInlineThumbJpeg(
                                        it,
                                        profile.avatarCacheKey,
                                    )
                                }
                            }
                            val accountTitle = profile?.title ?: stringResource(R.string.settings_account)
                            val accountSubtitle = profileSubtitle(
                                username = profile?.username,
                                phone = profile?.phone,
                                loaded = profile != null,
                            )
                            val avatarPoster =
                                rememberAvatarVideoPoster(avatarFile, cacheGeneration)
                            SettingsPageList(innerPadding) {
                                if (state.error != null) {
                                    item(key = "settings-home-error") {
                                        AppStatusBanner(
                                            sync = AppSyncStatus.Hidden,
                                            error = state.error,
                                            onRetry = component::onRefresh,
                                        )
                                    }
                                }
                                homeItems(
                                    component = component,
                                    stateTitle = accountTitle,
                                    stateSubtitle = accountSubtitle,
                                    avatarFile = avatarFile,
                                    avatarPreview = selfAvatarPreview,
                                    avatarPoster = avatarPoster,
                                    onOpen = component::openPage,
                                    onLogout = { confirmLogout = true },
                                    loading = state.loading || state.loggingOut,
                                    devicesSubtitle = null,
                                    accountUserIds = component.accountUserIds,
                                    accountDetails = accountDetails,
                                    activeAccountUserId = component.activeAccountUserId,
                                    accountNeedsSignInIds = component.accountNeedsSignInIds,
                                    onRemoveAccount = { confirmRemoveAccount = it },
                                    onAddAccount = component::addAccount,
                                    isPremium = profile?.isPremium,
                                )
                            }
                        }

                        SettingsPage.Proxy -> {
                            ProxySettings(
                                component,
                                innerPadding,
                            )
                        }

                        SettingsPage.Data -> {
                            LaunchedEffect(component) { component.onRefreshCache() }
                            val download by DownloadSettings.state.collectAsStateWithLifecycle()
                            val cacheLimit by MediaCacheLimitStore.current.collectAsStateWithLifecycle()
                            SettingsPageList(innerPadding) {
                                dataItems(
                                    cacheBytes = state.cacheBytes,
                                    cacheByKind = state.cacheByKind,
                                    cacheChats = visibleCacheChats,
                                    cacheMessage = state.cacheMessage,
                                    clearingCache = state.clearingCache,
                                    cacheClearedGeneration = state.cacheClearedGeneration,
                                    loading = state.loading || state.loggingOut,
                                    download = download,
                                    onOpenAutoDownload = { network ->
                                        component.openPage(
                                            SettingsPage.AutoDownload(autoDownloadNetworkKey(network)),
                                        )
                                    },
                                    cacheLimit = cacheLimit,
                                    onSelectLimit = { limit ->
                                        component.onCacheLimit(logContext.filesDir, limit)
                                    },
                                    onClear = {
                                        clearSelection =
                                            selectableCacheKinds(state.cacheByKind).toSet()
                                    },
                                    onClearChat = { confirmChatId = it },
                                    onOpenDebugStats = if (DebugStats.enabled) {
                                        { component.openPage(SettingsPage.DebugStats) }
                                    } else {
                                        null
                                    },
                                    onOpenLogs = if (DebugLog.enabled) {
                                        { component.openPage(SettingsPage.Logs) }
                                    } else {
                                        null
                                    },
                                    mediaRepository = component.mediaRepository,
                                )
                            }
                        }

                        SettingsPage.Logs -> {
                            SettingsLogs(
                                query = logQuery,
                                kind = debugLogKind(logKindName),
                                shareFailed = logShareFailed,
                                onQuery = {
                                    logQuery = it
                                    logShareFailed = false
                                },
                                onKind = { kind ->
                                    logKindName = kind?.name?.lowercase() ?: "all"
                                    logShareFailed = false
                                },
                                innerPadding = innerPadding,
                            )
                        }

                        SettingsPage.DebugStats -> {
                            SettingsPageList(innerPadding) {
                                val expanded =
                                    debugStatsExpanded.split(',').filter { it.isNotEmpty() }.toSet()
                                debugStatsItems(
                                    exportMessage = state.debugExportMessage,
                                    expanded = expanded,
                                    onToggleSection = { key ->
                                        debugStatsExpanded = if (key in expanded) {
                                            expanded.minus(key).joinToString(",")
                                        } else {
                                            expanded.plus(key).joinToString(",")
                                        }
                                    },
                                    onExport = component::onExportDebugStats,
                                    onClear = component::onClearDebugStats,
                                )
                            }
                        }

                        is SettingsPage.AutoDownload -> {
                            val download by DownloadSettings.state.collectAsStateWithLifecycle()
                            val network = parseAutoDownloadNetwork(visiblePage.network)
                            SettingsPageList(innerPadding) {
                                autoDownloadItems(
                                    network = network,
                                    preset = download.presetFor(network),
                                )
                            }
                        }

                        SettingsPage.Appearance -> {
                            val appearance by AppearanceSettings.state.collectAsStateWithLifecycle()
                            SettingsPageList(innerPadding) {
                                appearanceItems(
                                    component = component,
                                    appearance = appearance,
                                    activeAccountUserId = component.activeAccountUserId,
                                    onOpenWallpaper = { component.openPage(SettingsPage.Wallpaper) },
                                    onOpenTextTools = { component.openPage(SettingsPage.TextTools) },
                                )
                            }
                        }

                        SettingsPage.TextTools -> {
                            TextToolsSettings(
                                component = component,
                                innerPadding = innerPadding,
                                isPremium = profile?.isPremium,
                            )
                        }

                        SettingsPage.Premium -> {
                            PremiumSettings(
                                isPremium = profile?.isPremium,
                                innerPadding = innerPadding,
                            )
                        }

                        SettingsPage.Commerce -> {
                            val commerce by component.commerce.collectAsStateWithLifecycle()
                            CommerceSettings(
                                state = commerce,
                                innerPadding = innerPadding,
                                onIntent = component::onCommerce,
                                isPremium = profile?.isPremium,
                            )
                        }

                        SettingsPage.Notifications -> {
                            val notifications by component.notifications.collectAsStateWithLifecycle()
                            SettingsPageList(innerPadding) {
                                notificationsItems(
                                    component,
                                    notifications,
                                    hiddenLockedIds,
                                    debug = component.debugNotifications,
                                    onOpenDebug = { component.openPage(SettingsPage.NotificationDebug) },
                                    onOpenCategory = { kind ->
                                        component.openPage(SettingsPage.NotificationCategory(kind))
                                    },
                                    onOpenExceptions = { component.openPage(SettingsPage.NotificationExceptions) },
                                )
                            }
                        }

                        is SettingsPage.NotificationCategory -> {
                            val notifications by component.notifications.collectAsStateWithLifecycle()
                            SettingsPageList(innerPadding) {
                                notificationCategoryItems(
                                    component,
                                    notifications,
                                    hiddenLockedIds,
                                    visiblePage.kind,
                                    onOpenExceptions = { component.openPage(SettingsPage.NotificationExceptions) },
                                )
                            }
                        }

                        SettingsPage.NotificationExceptions -> {
                            val notifications by component.notifications.collectAsStateWithLifecycle()
                            var editingChatId by remember { mutableStateOf<Long?>(null) }
                            var exceptionsQuery by remember { mutableStateOf("") }
                            SettingsPageList(innerPadding) {
                                notificationExceptionItems(
                                    component,
                                    notifications,
                                    hiddenLockedIds,
                                    query = exceptionsQuery,
                                    onQueryChange = { exceptionsQuery = it },
                                    onEditChat = { editingChatId = it },
                                )
                            }
                            editingChatId?.takeUnless { it in hiddenLockedIds }?.let { chatId ->
                                NotificationChatModeDialog(
                                    component = component,
                                    state = notifications,
                                    chatId = chatId,
                                    onDismiss = { editingChatId = null },
                                )
                            }
                        }

                        SettingsPage.NotificationDebug -> {
                            val notifications by component.notifications.collectAsStateWithLifecycle()
                            SettingsPageList(innerPadding) {
                                notificationDebugItems(component, notifications)
                            }
                        }

                        SettingsPage.Wallpaper -> {
                            WallpaperSettings(
                                component,
                                innerPadding,
                            )
                        }

                        SettingsPage.Folders -> {
                            folders?.content(innerPadding)
                        }

                        SettingsPage.Archive -> {
                            SettingsPageList(innerPadding) {
                                archiveSettingsItems(
                                    component,
                                    isPremium = profile?.isPremium,
                                )
                            }
                        }

                        SettingsPage.Privacy -> {
                            SettingsPageList(innerPadding) {
                                privacySettingsItems(component, isPremium = profile?.isPremium)
                            }
                        }

                        SettingsPage.StickersGifs -> {
                            SettingsPageList(innerPadding) {
                                stickersGifsItems(component, isPremium = profile?.isPremium)
                            }
                        }

                        SettingsPage.Account -> {
                            AccountSettings(
                                component = component,
                                innerPadding = innerPadding,
                                username = profile?.username,
                                phone = profile?.phone,
                            )
                        }

                        SettingsPage.Themes -> {
                            ThemeCatalogSettings(
                                component = component,
                                innerPadding = innerPadding,
                            )
                        }
                    }
                }
                }
            }
            }
        }
    }

    if (confirmRemoveAccount != null) {
        AppAlertDialog(
            onDismissRequest = { confirmRemoveAccount = null },
            title = { Text(stringResource(R.string.settings_remove_account)) },
            text = { Text(stringResource(R.string.settings_remove_account_confirm)) },
            confirmButton = {
                SettingsSecondaryButton(
                    onClick = {
                        confirmRemoveAccount?.let(component::removeAccount)
                        confirmRemoveAccount = null
                    },
                    contentColor = MaterialTheme.colorScheme.error,
                ) { Text(stringResource(R.string.settings_remove_account)) }
            },
            dismissButton = {
                SettingsSecondaryButton(onClick = { confirmRemoveAccount = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (confirmLogout || state.loggingOut) {
        AppAlertDialog(
            onDismissRequest = {
                if (!state.loggingOut) confirmLogout = false
            },
            title = { Text(stringResource(R.string.settings_logout)) },
            text = {
                Text(
                    stringResource(
                        if (state.loggingOut) {
                            R.string.settings_logout_working
                        } else {
                            R.string.settings_logout_confirm
                        },
                    ),
                )
            },
            confirmButton = {
                SettingsSecondaryButton(
                    onClick = { component.onLogout() },
                    enabled = !state.loggingOut,
                    contentColor = MaterialTheme.colorScheme.error,
                ) {
                    Text(
                        stringResource(
                            if (state.loggingOut) {
                                R.string.settings_logout_working
                            } else {
                                R.string.settings_logout_action
                            },
                        ),
                    )
                }
            },
            dismissButton = {
                SettingsSecondaryButton(
                    onClick = { confirmLogout = false },
                    enabled = !state.loggingOut,
                ) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    clearSelection?.let { selected ->
        CacheClearDialog(
            byKind = state.cacheByKind,
            selected = selected,
            onToggle = { kind ->
                clearSelection = selected.let { current ->
                    if (kind in current) current - kind else current + kind
                }
            },
            onDismiss = { clearSelection = null },
            onConfirm = {
                val kinds = kindsToClear(selected, confirmed = true)
                clearSelection = null
                if (kinds.isNotEmpty()) component.onClearKinds(kinds)
            },
        )
    }
    confirmChatId?.takeUnless { ChatLock.blocksOpen(it) }?.let { chatId ->
        val bytes = visibleCacheChats.firstOrNull { it.chatId == chatId }?.bytes ?: 0L
        CacheChatClearSheet(
            bytesLabel = formatBytes(bytes),
            onDismiss = { confirmChatId = null },
            onConfirm = {
                val confirmed = confirmedChatClear(chatId, confirmed = true)
                confirmChatId = null
                if (confirmed != null) component.onClearChatCache(confirmed)
            },
        )
    }

    if (confirmClearLogs) {
        AppAlertDialog(
            onDismissRequest = { confirmClearLogs = false },
            title = { Text(stringResource(R.string.settings_logs_clear)) },
            text = { Text(stringResource(R.string.settings_logs_clear_confirm)) },
            confirmButton = {
                SettingsSecondaryButton(
                    onClick = {
                        confirmClearLogs = false
                        DebugLog.clear()
                    },
                    contentColor = MaterialTheme.colorScheme.error,
                ) {
                    Text(stringResource(R.string.settings_logs_clear_action))
                }
            },
            dismissButton = {
                SettingsSecondaryButton(onClick = { confirmClearLogs = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}

@Composable
internal fun SettingsPageList(
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 720.dp).verticalFadingEdges(listState, topInset = innerPadding.calculateTopPadding()),
        state = listState,
        contentPadding = PaddingValues(
            start = 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            end = 16.dp,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        content = content,
    )
}

internal fun settingsPageKey(page: SettingsPage): String = when (page) {
    SettingsPage.Home -> "home"
    SettingsPage.Search -> "search"
    SettingsPage.Passkeys -> "passkeys"
    SettingsPage.Devices -> "devices"
    SettingsPage.Contacts -> "contacts"
    SettingsPage.DeviceScanner -> "device-scanner"
    SettingsPage.Folders -> "folders"
    SettingsPage.Archive -> "archive"
    SettingsPage.Privacy -> "privacy"
    SettingsPage.StickersGifs -> "stickers-gifs"
    SettingsPage.Data -> "data"
    SettingsPage.Proxy -> "proxy"
    SettingsPage.DebugStats -> "debug-stats"
    SettingsPage.Logs -> "logs"
    is SettingsPage.AutoDownload -> "autodownload:${page.network}"
    SettingsPage.Appearance -> "appearance"
    SettingsPage.TextTools -> "text-tools"
    SettingsPage.Premium -> "premium"
    SettingsPage.Commerce -> "commerce"
    SettingsPage.Wallpaper -> "wallpaper"
    SettingsPage.Notifications -> "notifications"
    is SettingsPage.NotificationCategory -> "notifications:${page.kind}"
    SettingsPage.NotificationExceptions -> "notifications:exceptions"
    SettingsPage.NotificationDebug -> "notifications:debug"
    SettingsPage.Account -> "account"
    SettingsPage.Themes -> "themes"
}

private class MultiBackHandler(
    private val handlers: List<BackHandler>,
) : BackHandler {
    override fun isRegistered(callback: BackCallback): Boolean =
        handlers.any { it.isRegistered(callback) }

    override fun register(callback: BackCallback) = handlers.forEach { it.register(callback) }

    override fun unregister(callback: BackCallback) = handlers.forEach { it.unregister(callback) }
}
