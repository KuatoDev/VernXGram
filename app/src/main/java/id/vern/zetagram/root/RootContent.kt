package id.vern.zetagram.root

import android.content.Context
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.FaultyDecomposeApi
import com.arkivanov.decompose.extensions.compose.stack.Children
import com.arkivanov.decompose.extensions.compose.stack.animation.Direction
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.PredictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.predictiveBackAnimatable
import com.arkivanov.decompose.extensions.compose.stack.animation.predictiveback.predictiveBackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimation
import com.arkivanov.decompose.extensions.compose.stack.animation.stackAnimator
import com.arkivanov.essenty.backhandler.BackEvent
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import kotlinx.coroutines.delay
import id.vern.zetagram.R
import id.vern.zetagram.core.common.AccountLocalSettings
import id.vern.zetagram.core.common.ChatLock
import id.vern.zetagram.core.common.PerfLog
import id.vern.zetagram.core.models.canSelectAsForwardRecipient
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.ifAnimations
import id.vern.zetagram.core.ui.components.AppAlertDialog
import id.vern.zetagram.core.ui.collectWhenActive
import id.vern.zetagram.core.ui.components.LocalMediaAnimationEnabled
import id.vern.zetagram.core.ui.components.LocalNavChatPairTransition
import id.vern.zetagram.core.ui.components.LocalNavChatSlideTranslationPx
import id.vern.zetagram.core.ui.components.LocalNavMorphWindow
import id.vern.zetagram.core.ui.components.LocalNavSharedActive
import id.vern.zetagram.core.ui.components.LocalNavSharedDepth
import id.vern.zetagram.core.ui.components.NAV_MORPH_WINDOW_MILLIS
import id.vern.zetagram.core.ui.components.NavSharedRoot
import id.vern.zetagram.core.ui.components.navSpringSpec
import id.vern.zetagram.core.ui.media.LocalPictureInPictureActive
import id.vern.zetagram.core.ui.media.MediaMotion
import id.vern.zetagram.core.ui.media.MediaPlaybackHolder
import id.vern.zetagram.core.ui.media.MediaSurface
import id.vern.zetagram.core.ui.media.MiniPlayerBar
import id.vern.zetagram.core.ui.media.MiniPlayerRestoreViewer
import id.vern.zetagram.core.ui.media.mediaViewerMotionEnabled
import id.vern.zetagram.core.ui.media.showsMiniPlayer
import id.vern.zetagram.core.ui.perf.RecompositionProbe
import id.vern.zetagram.feature.auth.ui.AuthContent
import id.vern.zetagram.feature.chats.ui.ChatLockAuthDialog
import id.vern.zetagram.feature.chats.ui.ChatsContent
import id.vern.zetagram.feature.dialog.DialogComponent
import id.vern.zetagram.feature.dialog.scheduled.ScheduledQueueContent
import id.vern.zetagram.feature.dialog.ui.AudioMessagePlaybackScope
import id.vern.zetagram.feature.dialog.ui.DialogContent
import id.vern.zetagram.feature.call.ui.CallHistoryScreen
import id.vern.zetagram.feature.call.ui.CallScreen
import id.vern.zetagram.feature.profile.ui.ProfileContent
import id.vern.zetagram.feature.settings.ui.ProxySettingsContent
import id.vern.zetagram.feature.folders.ui.SharedFolderJoinDialog
import id.vern.zetagram.feature.settings.ui.SettingsContent
import id.vern.zetagram.push.NotificationPresenter
import kotlin.math.roundToInt
import id.vern.zetagram.core.ui.AppAnimatedVisibility

@Composable
@OptIn(ExperimentalDecomposeApi::class, FaultyDecomposeApi::class)
fun RootContent(
    component: RootComponent,
    modifier: Modifier = Modifier,
) {
    val stack by component.stack.subscribeAsState()
    val sharedFolderJoin by component.sharedFolderJoin.collectAsStateWithLifecycle()
    sharedFolderJoin?.let { join ->
        SharedFolderJoinDialog(
            preview = join.preview,
            busy = join.busy,
            error = join.error,
            onJoin = component::onJoinSharedFolder,
            onDismiss = component::onDismissSharedFolderJoin,
        )
    }
    val chatLock by ChatLock.state.collectAsStateWithLifecycle()
    val rootContext = LocalContext.current
    LaunchedEffect(chatLock.lockedIds) {
        NotificationPresenter.cancelLockedChats(rootContext, chatLock.lockedIds)
        id.vern.zetagram.core.common.home.ChatHomeShortcut.disableLockedChats(
            rootContext,
            chatLock.lockedIds,
            rootContext.getString(R.string.shortcut_unavailable),
        )
    }
    LaunchedEffect(chatLock.sessionUnlocked, chatLock.lockedIds, stack) {
        component.closeLockedChats()
        // Manual relock and locking the playing chat happen in the
        // foreground; background relock is handled in MainActivity.onStop.
        if (!chatLock.sessionUnlocked) {
            MediaPlaybackHolder.peek()?.stopLockedPlayback()
        }
    }
    // MainActivity is the single owner of FLAG_SECURE (it stays composed
    // while the passcode lock screen replaces this content). The root only
    // reports whether a locked chat is in the stack; disposing this content
    // must never clear the flag.
    val lockedChatOnScreen = stack.items.any { item ->
        item.configuration.lockedChatId() in chatLock.lockedIds
    }
    DisposableEffect(lockedChatOnScreen) {
        ChatLock.setLockedChatOnScreen(lockedChatOnScreen)
        onDispose { ChatLock.setLockedChatOnScreen(false) }
    }
    if (chatLock.pending != null) {
        ChatLockAuthDialog(
            onUnlocked = { component.openPendingUnlock() },
            onDismiss = { ChatLock.clearPending() },
        )
    }
    InviteLinkDialog(component)
    NavSharedRoot {
        AudioMessagePlaybackScope(
            enabled = !stack.active.instance.isSignedOut(),
        ) { togglePlayback -> RootPlaybackContent(component, stack, modifier, togglePlayback) }
    }
}

@Composable
@OptIn(ExperimentalDecomposeApi::class, FaultyDecomposeApi::class)
private fun RootPlaybackContent(
    component: RootComponent,
    currentStack: com.arkivanov.decompose.router.stack.ChildStack<RootComponent.Config, RootComponent.Child>,
    modifier: Modifier,
    togglePlayback: () -> Unit,
) {
    RecompositionProbe("AppRoot")
    val playbackContext = LocalContext.current
    val playbackSession = remember(playbackContext) { MediaPlaybackHolder.session(playbackContext) }
    val authenticated = !currentStack.active.instance.isSignedOut()
    val rootLifecycleState = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
    val showMessagePlayback =
        authenticated && playbackSession.isMessagePlayback && rootLifecycleState.isAtLeast(Lifecycle.State.STARTED) && !LocalPictureInPictureActive.current && playbackSession.surface != MediaSurface.VIEWER && playbackSession.surface != MediaSurface.PIP && currentStack.active.instance !is RootComponent.Child.Dialog
    val openPlaybackMessage: () -> Unit = {
        val item = playbackSession.current
        val chatId = item?.sourceChatId
        if (chatId != null) {
            if (item.isVideoNote) playbackSession.returnNoteInline(item.id)
            component.openChatForPlayback(chatId, item.sourceMessageId ?: 0)
        }
    }
    val activeDialog by rememberUpdatedState((currentStack.active.instance as? RootComponent.Child.Dialog)?.component)
    MessagePlaybackLifecycle(playbackSession)
    val home =
        (currentStack.items.firstOrNull { it.instance is RootComponent.Child.Home }?.instance as? RootComponent.Child.Home)?.component
    // Read straight from the current stack. A remembered derivedStateOf
    // here captured the first stack it was composed with (the parameter is
    // not snapshot state, so it never recalculated): a dialog present in
    // that first stack stayed the "covered" dialog forever, rendering its
    // chatroom under Children above the parked chat list, so returning
    // from any later chat flashed the first chatroom around the exiting
    // screen until the list was raised again.
    val dialogEntry =
        currentStack.items.lastOrNull { it.instance is RootComponent.Child.Dialog }
    val selectedChatId =
        (currentStack.items.lastOrNull {
            it.configuration is RootComponent.Config.Dialog
        }?.configuration as? RootComponent.Config.Dialog)?.chatId
    val homeState = rememberSaveableStateHolder()
    val recipient by rememberUpdatedState((currentStack.active.instance as? RootComponent.Child.Recipients)?.component)
    val homeContent = remember {
        movableContentOf<HomeComponent, Long?, Boolean> { homeComponent, selected, listActive ->
            homeState.SaveableStateProvider("home") {
                HomeContent(homeComponent, selected, listActive, recipient)
            }
        }
    }
    val dialogState = rememberSaveableStateHolder()
    val dialogContent = remember {
        movableContentOf<DialogComponent, String, Boolean> { component, entryKey, morphEnabled ->
            // Two navigation entries for the same conversation can overlap during animation.
            dialogState.SaveableStateProvider(entryKey) {
                CompositionLocalProvider(
                    id.vern.zetagram.feature.dialog.ui.LocalMessageConversationActive provides (component === activeDialog),
                ) { DialogContent(component, morphEnabled = morphEnabled) }
            }
        }
    }
    val layoutDirection = LocalLayoutDirection.current
    val direction = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
    // Navigation follows the in-app Animations toggle alone. Gating it on
    // the media-viewer motion check also read the platform animator scale,
    // so a device scale of 0 snapped every screen change and shared-element
    // transform while the toggle showed ON.
    val motion = animationsEnabled()
    // Expanded is only known inside BoxWithConstraints below, after this
    // animation is built. The fallback/selector lambdas read this state
    // when a transition actually starts, and the SideEffect under
    // BoxWithConstraints has set it before any navigation can run, so
    // the chat pair check sees the layout the transition runs in.
    val expandedState = remember { mutableStateOf(false) }
    val gestureDispatcher = remember {
        com.arkivanov.essenty.backhandler.BackDispatcher()
    }
    val backHandler = remember(component, gestureDispatcher) {
        GestureBackHandler(component.backHandler, gestureDispatcher)
    }
    // Front chat screen slide translation in pixels, published for the
    // shared-element overlay offset: the overlay renders at the root,
    // outside the sliding screen's layer. Width is only known inside
    // BoxWithConstraints below, so it is published there and read by
    // the animators when a transition actually runs.
    val chatSlideTranslationPx = LocalNavChatSlideTranslationPx.current
    val chatSlideWidthPx = remember { mutableFloatStateOf(0f) }
    // Actual transition pair for the shared-element gate: published by
    // the animator selectors below when a transition (or predictive
    // gesture) starts, Home <-> Dialog in compact only. The elements
    // must not infer the pair from their owners, which also forms on
    // Dialog -> Dialog, CallHistory -> Dialog, and in the tail of a
    // profile close.
    val chatPairTransition = LocalNavChatPairTransition.current
    val animation = remember(
        backHandler,
        direction,
        motion,
        chatSlideTranslationPx,
        chatSlideWidthPx,
        chatPairTransition,
    ) {
        // Spring physics instead of a fixed tween: the incoming screen
        // settles with a slight overshoot inside the 50-600ms budget. The
        // Animations toggle off snaps.
        val spec: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
            if (motion) navSpringSpec() else snap()
        // Both screens stay opaque and full-size for the whole transition.
        // The back screen never moves or shrinks: parallaxing it a quarter
        // width while the front screen slid in opened a band of plain
        // container background between the two screens, and shrinking it
        // exposed that background around every edge. That band was the
        // flash on opening Settings, opening a page inside it, and going
        // back. Only the front screen morphs (slide, grow from 94%,
        // rounded corners, shadow) over the static back screen, so what
        // shows around it is always the other screen, never background.
        val screenSlide = stackAnimator(animationSpec = spec) { factor, animDirection, content ->
            // No chat overlay offset outside the chat pair slide.
            SideEffect { chatSlideTranslationPx?.floatValue = 0f }
            content(
                Modifier.graphicsLayer {
                    val width = size.width
                    // Spring overshoot can push factor slightly below 0;
                    // translation keeps it for the settle, and the morph
                    // follows its magnitude so the front screen shrinks a
                    // touch on overshoot instead of leaving a gap.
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
        // Chat list <-> chat room is one unified movement: the screen
        // slides by translation only (no scale/corner/shadow, which
        // would be a second screen morph) with the exact same spring
        // as the avatar/title bounds, so slide and morph land
        // together instead of racing, and the back screen stays
        // static and opaque under it. Holding the screens frozen and
        // swapping them with a cut after the morph read as broken,
        // however clean the element travel was.
        val chatSlide = stackAnimator(animationSpec = spec) { factor, animDirection, content ->
            // Publish the front screen's slide translation so the
            // avatar/title overlay copy rides the slide instead of
            // detaching from the slot it morphs into. The back screen
            // stays static and must not overwrite it.
            if (animDirection == Direction.ENTER_FRONT ||
                animDirection == Direction.EXIT_FRONT
            ) {
                SideEffect {
                    chatSlideTranslationPx?.floatValue =
                        direction * chatSlideWidthPx.floatValue * factor
                }
            }
            content(
                Modifier.graphicsLayer {
                    when (animDirection) {
                        Direction.ENTER_FRONT, Direction.EXIT_FRONT ->
                            translationX = direction * size.width * factor
                        Direction.ENTER_BACK, Direction.EXIT_BACK -> Unit
                    }
                },
            )
        }
        // One pair test for both selectors, published for the
        // shared-element gate at the moment the selector runs, so the
        // spec is latched to the transition that actually starts.
        // Expanded list-detail is out of the morph scope: both panes
        // stay active there, the row/top-bar pair never forms, and
        // the pair keeps its old slide exactly.
        fun publishChatPairTransition(
            from: RootComponent.Child,
            to: RootComponent.Child,
        ): Boolean {
            val chatPair = !expandedState.value &&
                ((from is RootComponent.Child.Home &&
                    to is RootComponent.Child.Dialog) ||
                    (from is RootComponent.Child.Dialog &&
                        to is RootComponent.Child.Home))
            chatPairTransition?.value = chatPair
            return chatPair
        }
        predictiveBackAnimation<RootComponent.Config, RootComponent.Child>(
            backHandler = backHandler,
            // Settings and Proxy use the same opaque morph as every
            // other screen; their old fade+slide dipped to the
            // background on open and close.
            fallbackAnimation = stackAnimation { from, to, _ ->
                if (publishChatPairTransition(from.instance, to.instance)) {
                    chatSlide
                } else {
                    screenSlide
                }
            },
            selector = { event, from, to ->
                if (publishChatPairTransition(from.instance, to.instance)) {
                    // Translation follows the finger while the gesture is
                    // undecided, then continues out after commit with
                    // the same spring as the avatar/title morph back,
                    // one movement. The chat pair animatable below
                    // carries that finish; the default animatable's
                    // scale/corner/shadow would stack a second morph.
                    ChatPairPredictiveBackAnimatable(
                        initialBackEvent = event,
                        direction = direction,
                        motion = motion,
                        slideTranslationPx = chatSlideTranslationPx,
                        slideWidthPx = chatSlideWidthPx,
                        chatPairTransition = chatPairTransition,
                    )
                } else {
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
                        // The revealed screen stays static, opaque and
                        // full-size under the finger-dragged front screen;
                        // parallaxing and shrinking it exposed the container
                        // background around its edges during the gesture.
                        enterModifier = { _, _ -> Modifier },
                    )
                }
            },
            onBack = component::onBack,
        )
    }
    val defaultUriHandler = LocalUriHandler.current
    val uriContext = androidx.compose.ui.platform.LocalContext.current
    val telegramUriHandler = remember(component, defaultUriHandler, uriContext) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (component.openTelegramUri(uri)) return
                val web = uri.startsWith("http://") || uri.startsWith("https://")
                if (web && AccountLocalSettings.state.value.inAppBrowser) {
                    uriContext.startActivity(
                        id.vern.zetagram.InAppBrowserActivity.intent(uriContext, uri),
                    )
                } else {
                    defaultUriHandler.openUri(uri)
                }
            }
        }
    }
    val accountSurface = home != null || currentStack.active.instance is RootComponent.Child.Settings
    val view = LocalView.current
    val accountMenuLoadPosted = remember(component, home, accountSurface) { booleanArrayOf(false) }
    CompositionLocalProvider(LocalUriHandler provides telegramUriHandler) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    if (accountSurface && !accountMenuLoadPosted[0]) {
                        accountMenuLoadPosted[0] = true
                        view.post { component.loadAccountMenuAfterDraw() }
                    }
                    PerfLog.noteUpdateFrame()
                },
        ) {
            val density = LocalDensity.current
            val fold = rememberFoldLayout()
            val foldListMaxWidthDp =
                fold.hinge?.takeIf { fold.mode == FoldLayoutMode.VERTICAL_BOOK }
                    ?.let { (it.left / density.density).roundToInt() - 8 }
                    ?.takeIf { it >= AppearanceSettings.MIN_LIST_PANE_WIDTH }
            val foldHingeGapDp = fold.hinge?.takeIf { fold.mode == FoldLayoutMode.VERTICAL_BOOK }
                ?.let { (it.width / density.density).roundToInt().coerceAtLeast(14) }
            val tabletop = fold.mode == FoldLayoutMode.HORIZONTAL_TABLETOP && fold.hinge != null
            val tabletopListHeightDp =
                fold.hinge?.takeIf { tabletop }?.let { (it.top / density.density).roundToInt() - 8 }
                    ?.takeIf { it >= 240 }
            val expanded =
                home != null && (maxWidth >= 840.dp || foldListMaxWidthDp != null || tabletopListHeightDp != null)
            val appearance by AppearanceSettings.state.collectAsState()
            val defaultListWidthDp = (maxWidth * 0.35f).value.roundToInt()
                .coerceIn(AppearanceSettings.MIN_LIST_PANE_WIDTH, 420)
            val maxListWidthDp = (foldListMaxWidthDp
                ?: AppearanceSettings.MAX_LIST_PANE_WIDTH).coerceAtMost((maxWidth.value * 0.5f).roundToInt())
                .coerceAtLeast(AppearanceSettings.MIN_LIST_PANE_WIDTH)
            var dragWidthDp by remember { mutableIntStateOf(0) }
            val listWidthDp = when {
                dragWidthDp > 0 -> {
                    dragWidthDp.coerceIn(
                        AppearanceSettings.MIN_LIST_PANE_WIDTH,
                        maxListWidthDp,
                    )
                }

                appearance.listPaneWidth > 0 -> {
                    appearance.listPaneWidth.coerceIn(
                        AppearanceSettings.MIN_LIST_PANE_WIDTH,
                        maxListWidthDp,
                    )
                }

                else -> {
                    defaultListWidthDp.coerceAtMost(maxListWidthDp)
                }
            }
            val liveListWidthDp by rememberUpdatedState(listWidthDp)
            SideEffect {
                component.setListDetailVisible(expanded)
                expandedState.value = expanded
                chatSlideWidthPx.floatValue = maxWidth.value * density.density
            }
            // Both playback bars flip visible exactly on the chat pair
            // push/pop, so their slide+fade ran frame-for-frame with the
            // avatar/title morph, and the chat list underneath had no
            // gate at all: its badges, typing preview, row placement and
            // folder chips kept animating through the morph. Detect the
            // flip synchronously in this composition (an effect would
            // start after they already took their animated specs for the
            // flipped frame) and hold the window static; after it the
            // specs are the old ones again, and a settled state does not
            // replay when they return. Expanded never gates: its pair
            // keeps the old slide, bars and list included.
            val activeKind = when (currentStack.active.instance) {
                is RootComponent.Child.Home -> 0
                is RootComponent.Child.Dialog -> 1
                else -> 2
            }
            val morphGate = remember { ChatMorphGate() }
            val gateNow = android.os.SystemClock.uptimeMillis()
            // Publish the same pair synchronously on the active-instance
            // change, before the Layout children below compose with
            // flipped active flags, so the first flipped frame already
            // carries the latched spec whichever order Children runs
            // its selector in. Identity, not kind: Dialog -> Dialog
            // and CallHistory -> Dialog publish false here, and a
            // predictive gesture (active instance unchanged until
            // commit) never overwrites the selector's publish.
            val activeInstance = currentStack.active.instance
            if (morphGate.activeInstance !== activeInstance) {
                val previousInstance = morphGate.activeInstance
                morphGate.activeInstance = activeInstance
                chatPairTransition?.value = !expanded &&
                    previousInstance != null &&
                    ((previousInstance is RootComponent.Child.Home &&
                        activeInstance is RootComponent.Child.Dialog) ||
                        (previousInstance is RootComponent.Child.Dialog &&
                            activeInstance is RootComponent.Child.Home))
            }
            if (morphGate.activeKind != activeKind) {
                val previousKind = morphGate.activeKind
                morphGate.activeKind = activeKind
                if (!expanded &&
                    ((previousKind == 0 && activeKind == 1) ||
                        (previousKind == 1 && activeKind == 0))
                ) {
                    morphGate.staticUntilMillis = gateNow + NAV_MORPH_WINDOW_MILLIS
                }
            }
            var chatMorphStaticHeld by remember { mutableStateOf(false) }
            val chatMorphStatic = !expanded &&
                (chatMorphStaticHeld || gateNow < morphGate.staticUntilMillis)
            SideEffect {
                if (gateNow < morphGate.staticUntilMillis && !chatMorphStaticHeld) {
                    chatMorphStaticHeld = true
                }
            }
            LaunchedEffect(chatMorphStaticHeld, morphGate.staticUntilMillis) {
                if (chatMorphStaticHeld) {
                    delay(
                        (morphGate.staticUntilMillis -
                            android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L),
                    )
                    chatMorphStaticHeld = false
                }
            }
            // Compact chat list stays composed under overlays so Coil thumbs don't restart on back.
            val compactHome = !expanded && home != null
            val homeCovered =
                compactHome && currentStack.active.instance !is RootComponent.Child.Home && recipient == null
            val dialogCovered =
                dialogEntry != null && currentStack.active.instance !is RootComponent.Child.Dialog
            // Leave loops running through the screen change, then park them on frame 0.
            val homeMediaHeld = rememberDelayedHold(homeCovered)
            val dialogMediaHeld = rememberDelayedHold(dialogCovered)
            Layout(
                content = {
                    if (expanded) {
                        Box(
                            Modifier
                                .then(
                                    if (tabletopListHeightDp != null) {
                                        Modifier
                                            .fillMaxWidth()
                                            .height(tabletopListHeightDp.dp)
                                    } else {
                                        Modifier
                                            .width(
                                                listWidthDp.dp,
                                            )
                                            .fillMaxHeight()
                                    },
                                )
                                .clip(MaterialTheme.shapes.extraLarge)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            CompositionLocalProvider(
                                LocalNavSharedDepth provides 0,
                                LocalNavSharedActive provides true,
                            ) {
                                key(home) { homeContent(home, selectedChatId, true) }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .then(
                                    if (tabletopListHeightDp != null) {
                                        Modifier
                                            .fillMaxWidth()
                                            .height(
                                                ((fold.hinge.height / density.density).roundToInt()
                                                    .coerceAtLeast(14)).dp,
                                            )
                                    } else {
                                        Modifier
                                            .width((foldHingeGapDp ?: 14).dp)
                                            .fillMaxHeight()
                                    },
                                )
                                .pointerInput(maxListWidthDp, direction) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragWidthDp = liveListWidthDp },
                                        onDragEnd = {
                                            // Read the dragged state, not the captured composition value:
                                            // the pointerInput block is not restarted while the drag runs.
                                            if (dragWidthDp > 0) {
                                                AppearanceSettings.setListPaneWidth(
                                                    dragWidthDp,
                                                )
                                            }
                                            dragWidthDp = 0
                                        },
                                        onHorizontalDrag = { change, delta ->
                                            change.consume()
                                            dragWidthDp =
                                                (dragWidthDp + (delta * direction / density.density).roundToInt()).coerceIn(
                                                    AppearanceSettings.MIN_LIST_PANE_WIDTH,
                                                    maxListWidthDp,
                                                )
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            val dragging = dragWidthDp > 0
                            val nudge = remember { Animatable(0f) }
                            val animations = animationsEnabled()
                            LaunchedEffect(expanded, direction, animations) {
                                if (!expanded || !animations) return@LaunchedEffect
                                nudge.animateTo(5f * direction, tween(260))
                                nudge.animateTo(0f, tween(260))
                            }
                            Box(
                                Modifier
                                    .width(4.dp)
                                    .height(40.dp)
                                    .offset(x = nudge.value.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(
                                        if (dragging) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                    ),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(
                                if (expanded) {
                                    Modifier
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 32.dp,
                                                topEnd = 32.dp,
                                                bottomStart = 32.dp,
                                                bottomEnd = 32.dp,
                                            ),
                                        )
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainer,
                                        )
                                } else if (currentStack.active.instance
                                    is RootComponent.Child.Home
                                ) {
                                    // Compact with Home active stays
                                    // transparent: the retained chat list
                                    // sits at zIndex -1 inside this box, and
                                    // an opaque background here hid it
                                    // behind a blank surface from the frame
                                    // Children discards the exiting chat
                                    // room until the list is raised. Through
                                    // the empty Home box the list itself
                                    // shows, so no frame is blank whichever
                                    // of the discard/raise lands first, and
                                    // the strip beside a predictive-frozen
                                    // room shows the list it reveals. Every
                                    // other active screen keeps the opaque
                                    // background exactly as before.
                                    Modifier
                                } else {
                                    Modifier.background(
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                },
                            ),
                    ) {
                        val coveredEntry = dialogEntry
                        val coveredDialog =
                            (coveredEntry?.instance as? RootComponent.Child.Dialog)?.component
                        if (coveredEntry != null && coveredDialog != null && dialogCovered && !(recipient != null && expanded)) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .semantics { hideFromAccessibility() },
                            ) {
                                CompositionLocalProvider(
                                    LocalMediaAnimationEnabled provides
                                        !dialogMediaHeld,
                                    LocalNavSharedDepth provides 1,
                                    LocalNavSharedActive provides false,
                                ) {
                                    key(coveredDialog) {
                                        dialogContent(
                                            coveredDialog, coveredEntry.key, !expanded
                                        )
                                    }
                                }
                            }
                        }
                        Children(
                            stack = component.stack,
                            modifier = Modifier
                                .fillMaxSize()
                                .chatBackGesture(
                                    gestureDispatcher,
                                    layoutDirection,
                                    prioritizeChildren = { true },
                                ) {
                                    !expanded && when (component.stack.value.active.instance) {
                                        is RootComponent.Child.Dialog, is RootComponent.Child.Profile, is RootComponent.Child.Call, is RootComponent.Child.CallHistory, is RootComponent.Child.ScheduledQueue, is RootComponent.Child.Settings, is RootComponent.Child.Proxy -> true
                                        else -> false
                                    }
                                },
                            animation = animation,
                        ) { child ->
                            val instance = child.instance
                            val navDepth = when (instance) {
                                is RootComponent.Child.Home -> 0
                                is RootComponent.Child.Profile -> 2
                                else -> 1
                            }
                            val navActive = instance === currentStack.active.instance
                            CompositionLocalProvider(
                                LocalNavSharedDepth provides navDepth,
                                LocalNavSharedActive provides navActive,
                            ) {
                            when (instance) {
                                is RootComponent.Child.Recipients -> {
                                    if (expanded && recipient === instance.component) {
                                        val sourceEntry = dialogEntry
                                        val sourceDialog =
                                            (sourceEntry?.instance as? RootComponent.Child.Dialog)?.component
                                        if (sourceEntry == null || sourceDialog == null) {
                                            EmptyDetailContent()
                                        } else {
                                            Box(
                                                Modifier
                                                    .fillMaxSize()
                                                    .clearAndSetSemantics { },
                                            ) {
                                                CompositionLocalProvider(
                                                    LocalNavSharedActive provides false,
                                                ) {
                                                    key(sourceDialog) {
                                                        dialogContent(
                                                            sourceDialog, sourceEntry.key, !expanded
                                                        )
                                                    }
                                                }
                                                Box(
                                                    Modifier
                                                        .fillMaxSize()
                                                        .pointerInput(Unit) {
                                                            awaitPointerEventScope {
                                                                while (true) {
                                                                    awaitPointerEvent(
                                                                        PointerEventPass.Initial,
                                                                    ).changes.forEach { it.consume() }
                                                                }
                                                            }
                                                        },
                                                )
                                            }
                                        }
                                    } else {
                                        Box(Modifier.fillMaxSize())
                                    }
                                }

                                is RootComponent.Child.Auth -> {
                                    AuthContent(
                                        component = instance.component,
                                        onOpenProxy = component::openProxy,
                                    )
                                }

                                is RootComponent.Child.Proxy -> {
                                    ProxySettingsContent(
                                        session = component.proxySession,
                                        onBack = component::onBack,
                                        showAppBar = true,
                                    )
                                }

                                is RootComponent.Child.Locked -> {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(40.dp),
                                        )
                                    }
                                }

                                is RootComponent.Child.Home -> {
                                    if (expanded) {
                                        EmptyDetailContent()
                                    } else if (compactHome) {
                                        Box(Modifier.fillMaxSize())
                                    } else {
                                        CompositionLocalProvider(
                                            LocalNavMorphWindow provides chatMorphStatic,
                                        ) {
                                            homeContent(instance.component, selectedChatId, true)
                                        }
                                    }
                                }

                                is RootComponent.Child.Dialog -> {
                                    if (dialogCovered) {
                                        Box(Modifier.fillMaxSize())
                                    } else {
                                        key(instance.component) {
                                            dialogContent(
                                                instance.component, child.key, !expanded
                                            )
                                        }
                                    }
                                }

                                is RootComponent.Child.ScheduledQueue -> {
                                    ScheduledQueueContent(
                                        instance.component,
                                    )
                                }

                                is RootComponent.Child.Profile -> {
                                    ProfileContent(instance.component)
                                }

                                is RootComponent.Child.Call -> {
                                    CallScreen(instance.component)
                                }

                                is RootComponent.Child.CallHistory -> {
                                    CallHistoryScreen(instance.component)
                                }

                                is RootComponent.Child.Settings -> {
                                    SettingsContent(
                                        component = instance.component,
                                        gestureDispatcher = gestureDispatcher,
                                        folders = rememberSettingsFolderHost(instance.folders),
                                    )
                                }
                            }
                            }
                        }
                        if (compactHome) {
                            // On pop the stack already reports Home active
                            // while the front screen is still sliding out.
                            // Raising the list above Children in that same
                            // frame covered the exiting screen instantly,
                            // so back looked like a flash instead of a
                            // transform. Keep the list underneath until
                            // the exit spring has settled, then raise it
                            // so it receives touches again.
                            var homeRaised by remember { mutableStateOf(!homeCovered) }
                            // The chat pair slides out on the same spring
                            // as every other screen now, settling in
                            // roughly 400ms, so the same 450ms raise
                            // delay applies. With Home active the detail
                            // box is transparent, so the list shows
                            // through the empty Home box even if this
                            // raise lands a frame after the discard; no
                            // blank frame either order.
                            LaunchedEffect(homeCovered, motion) {
                                if (homeCovered) {
                                    homeRaised = false
                                } else if (!motion) {
                                    homeRaised = true
                                } else {
                                    delay(450L)
                                    homeRaised = true
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .zIndex(if (homeCovered || !homeRaised) -1f else 0f)
                                    .then(
                                        if (homeCovered) {
                                            Modifier.semantics { hideFromAccessibility() }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                CompositionLocalProvider(
                                    LocalMediaAnimationEnabled provides
                                        !homeMediaHeld,
                                    LocalNavSharedDepth provides 0,
                                    LocalNavSharedActive provides !homeCovered,
                                    // The list's half of the morph gate:
                                    // static for the window on push and
                                    // pop; while covered it is inactive,
                                    // which the readers also treat as
                                    // static, so the predictive reveal
                                    // is covered before the pop commits.
                                    LocalNavMorphWindow provides chatMorphStatic,
                                ) {
                                    homeContent(home, selectedChatId, !homeCovered)
                                }
                            }
                        }
                        var restoreMiniPlayer by remember { mutableStateOf(false) }
                        if (restoreMiniPlayer) {
                            val context = LocalContext.current
                            val session = remember(context) { MediaPlaybackHolder.session(context) }
                            MiniPlayerRestoreViewer(
                                session = session,
                                onDismiss = { restoreMiniPlayer = false },
                            )
                        }
                        PlaybackBar(
                            visible = recipient == null && currentStack.active.instance !is RootComponent.Child.Dialog && !restoreMiniPlayer,
                            staticTransitions = chatMorphStatic,
                            onExpand = { restoreMiniPlayer = true },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) { measurables, constraints ->
                if (measurables.size == 1) {
                    val content = measurables[0].measure(constraints)
                    layout(constraints.maxWidth, constraints.maxHeight) { content.place(0, 0) }
                } else {
                    val listMax =
                        if (tabletopListHeightDp != null) constraints.maxWidth else (listWidthDp * density.density).roundToInt()
                    val listHeight =
                        if (tabletopListHeightDp != null) (tabletopListHeightDp * density.density).roundToInt() else constraints.maxHeight
                    val list = measurables[0].measure(Constraints(0, listMax, 0, listHeight))
                    val dividerMax = if (tabletopListHeightDp != null) {
                        constraints.maxWidth
                    } else {
                        (foldHingeGapDp?.let { (it * density.density).roundToInt() }
                            ?: (14 * density.density).roundToInt())
                    }
                    val dividerHeight = if (tabletopListHeightDp != null) {
                        (fold.hinge.height / density.density).roundToInt().coerceAtLeast(14)
                    } else {
                        constraints.maxHeight
                    }
                    val divider =
                        measurables[1].measure(Constraints(0, dividerMax, 0, dividerHeight))
                    val detailTop =
                        if (tabletopListHeightDp != null) list.height + divider.height else 0
                    val detailLeft =
                        if (tabletopListHeightDp != null) 0 else list.width + divider.width
                    val detail = measurables[2].measure(
                        Constraints(
                            0,
                            (constraints.maxWidth - detailLeft).coerceAtLeast(0),
                            0,
                            (constraints.maxHeight - detailTop).coerceAtLeast(0),
                        ),
                    )
                    if (tabletopListHeightDp != null) {
                        val y = detailTop
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            list.place(0, 0)
                            divider.place(0, list.height)
                            detail.place(0, y)
                        }
                    } else {
                        val x = list.width + divider.width
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            list.place(0, 0)
                            divider.place(list.width, 0)
                            detail.place(x, 0)
                        }
                    }
                }
            }
            AppAnimatedVisibility(
                visible = showMessagePlayback,
                enter = if (chatMorphStatic) {
                    EnterTransition.None
                } else {
                    (slideInVertically(
                        initialOffsetY = { height -> height },
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    ) + fadeIn(animationSpec = tween(180))).ifAnimations(animationsEnabled())
                },
                exit = if (chatMorphStatic) {
                    ExitTransition.None
                } else {
                    (slideOutVertically(
                        targetOffsetY = { height -> height },
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ) + fadeOut(animationSpec = tween(140))).ifAnimations(animationsEnabled())
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                id.vern.zetagram.core.ui.media.MessagePlaybackBar(
                    session = playbackSession,
                    onOpenMessage = openPlaybackMessage,
                    onToggle = togglePlayback,
                    roundBottomCorners = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                )
            }
            if (showMessagePlayback) {
                id.vern.zetagram.core.ui.media.FloatingVideoNote(
                    session = playbackSession,
                    onOpenMessage = openPlaybackMessage,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 56.dp),
                )
            }
        }
    }
}

/** Last active screen kind and the end of the chat morph window, for the playback bar gate. */
private class ChatMorphGate {
    var activeKind: Int = -1
    var activeInstance: RootComponent.Child? = null
    var staticUntilMillis: Long = 0L
}

/**
 * Predictive back for the chat list <-> chat room pair only. The screen
 * follows the finger while the gesture is undecided (translation only, no
 * scale/corner/shadow morph), and [finish] continues the translation out
 * after commit with the same spring as the avatar/title morph back, so
 * slide and morph are one movement and land together. Cancel is the one
 * phase with no morph running, so the screen slides back alone there.
 */
@OptIn(ExperimentalDecomposeApi::class)
private class ChatPairPredictiveBackAnimatable(
    initialBackEvent: BackEvent,
    private val direction: Float,
    private val motion: Boolean,
    private val slideTranslationPx: MutableFloatState?,
    private val slideWidthPx: MutableFloatState,
    private val chatPairTransition: MutableState<Boolean>?,
) : PredictiveBackAnimatable {
    private val progress = Animatable(if (motion) initialBackEvent.progress else 0f)

    override val exitModifier: Modifier
        get() {
            // Read during composition so progress changes recompose the
            // animation item with a fresh layer.
            val current = progress.value
            return Modifier.graphicsLayer {
                translationX = size.width * current * direction
            }
        }

    override val enterModifier: Modifier = Modifier

    // Publish the slide translation for the avatar/title overlay
    // offset, on commit exactly as during the gesture, so the morph
    // copy starts under the finger and rides the screen out.
    private fun publishSlideTranslation(value: Float) {
        slideTranslationPx?.floatValue = direction * slideWidthPx.floatValue * value
    }

    override suspend fun animate(event: BackEvent) {
        progress.snapTo(if (motion) event.progress else 0f)
        publishSlideTranslation(progress.value)
    }

    override suspend fun finish() {
        if (motion) {
            progress.animateTo(1f, navSpringSpec()) {
                publishSlideTranslation(value)
            }
        } else {
            progress.snapTo(1f)
            publishSlideTranslation(1f)
        }
    }

    override suspend fun cancel() {
        // No transition runs after a cancel, so the latched pair the
        // selector published at gesture start must not stay armed.
        chatPairTransition?.value = false
        if (motion) {
            progress.animateTo(0f, tween(250, easing = FastOutSlowInEasing)) {
                publishSlideTranslation(value)
            }
        } else {
            progress.snapTo(0f)
            publishSlideTranslation(0f)
        }
    }
}

@Composable
private fun EmptyDetailContent() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier.size(96.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.select_chat),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HomeContent(
    component: HomeComponent,
    selectedChatId: Long?,
    listActive: Boolean,
    recipient: RecipientPickerComponent?,
) {
    val foldersState = collectWhenActive(component.folders.state, listActive)
    val selection = recipient?.state?.collectAsStateWithLifecycle()?.value
    val focusManager = LocalFocusManager.current
    LaunchedEffect(recipient) { focusManager.clearFocus() }
    LaunchedEffect(recipient, selection?.done) {
        if (selection?.done == true) recipient.onClose()
    }
    val onCancelSelection = remember(recipient) { { recipient?.onClose(); Unit } }
    val onToggleRecipient = remember(recipient) { { id: Long -> recipient?.onToggle(id); Unit } }
    val canSelectRecipient = remember(recipient, component) {
        { chat: id.vern.zetagram.core.models.Chat ->
            chat.canSelectAsForwardRecipient(
                requiresPhotos = recipient?.request?.needsPhotoSendRight == true,
                selfPeerId = component.chats.state.value.self?.id,
            )
        }
    }
    ChatsContent(
        component = component.chats,
        folders = foldersState.folders,
        selectedChatId = selectedChatId,
        listActive = listActive,
        selectingRecipient = recipient != null,
        onCancelSelection = onCancelSelection,
        recipientIds = selection?.selected.orEmpty(),
        recipientSelectionEnabled = selection?.started != true,
        canSelectRecipient = canSelectRecipient,
        onToggleRecipient = onToggleRecipient,
        selectionBottomBar = {
            if (recipient != null && selection != null) RecipientSelectionBar(recipient, selection)
        },
        modifier = Modifier
            .fillMaxSize()
            .then(if (recipient != null) Modifier.imePadding() else Modifier),
    )
}

@Composable
private fun PlaybackBar(
    visible: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    // True inside the chat morph window: the bar flips visible on the
    // same push/pop as the morph, so it cuts instead of sliding/fading
    // alongside it. Outside the window the old specs run unchanged.
    staticTransitions: Boolean = false,
) {
    val context = LocalContext.current
    val session = remember(context) { MediaPlaybackHolder.session(context) }
    val motion = mediaViewerMotionEnabled()
    val pictureInPicture = LocalPictureInPictureActive.current
    AppAnimatedVisibility(
        visible = visible && session.showsMiniPlayer(pictureInPicture),
        enter = if (staticTransitions) {
            EnterTransition.None
        } else {
            slideInVertically(MediaMotion.spatial(motion)) { it } + fadeIn(
                MediaMotion.effects(
                    motion,
                ),
            )
        },
        exit = if (staticTransitions) {
            ExitTransition.None
        } else {
            slideOutVertically(MediaMotion.spatial(motion)) { it } + fadeOut(
                MediaMotion.quick(
                    motion,
                ),
            )
        },
        modifier = modifier,
    ) {
        MiniPlayerBar(
            session = session,
            onExpand = onExpand,
            onStop = { session.stop() },
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 10.dp),
            shape = RoundedCornerShape(20.dp),
        )
    }
}

/** True only after [active] has stayed true briefly, so a short navigation does not blank loops. */
@Composable
private fun rememberDelayedHold(active: Boolean): Boolean {
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!active) {
            held = false
        } else {
            delay(320)
            held = true
        }
    }
    return held
}

/** Preview/join dialog for `t.me/+…` invite links. */
@Composable
private fun InviteLinkDialog(component: RootComponent) {
    val state by component.inviteLinkState.collectAsStateWithLifecycle()
    val current = state ?: return
    val preview = when (current) {
        is InviteLinkState.Preview -> current.preview
        is InviteLinkState.Joining -> current.preview
        is InviteLinkState.Failed -> current.preview
        is InviteLinkState.RequestSent -> current.preview
        is InviteLinkState.Loading -> null
    }
    val busy = current is InviteLinkState.Loading || current is InviteLinkState.Joining
    AppAlertDialog(
        onDismissRequest = { if (!busy) component.dismissInviteLink() },
        title = {
            Text(
                preview?.title?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.invite_preview_title),
            )
        },
        text = {
            Column {
                when (current) {
                    is InviteLinkState.Loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.invite_loading))
                    }

                    is InviteLinkState.Failed -> Text(
                        text = current.message,
                        color = MaterialTheme.colorScheme.error,
                    )

                    is InviteLinkState.RequestSent -> Text(
                        text = stringResource(R.string.invite_request_sent),
                    )

                    is InviteLinkState.Preview, is InviteLinkState.Joining -> Unit
                }
                preview?.let { invite ->
                    val kind = stringResource(
                        when {
                            invite.isBroadcast -> R.string.invite_channel
                            invite.isMegagroup || invite.isChannel -> R.string.invite_group
                            else -> R.string.invite_group
                        },
                    )
                    val meta = listOfNotNull(
                        kind,
                        invite.participantsCount.takeIf { it > 0 }?.let { count ->
                            stringResource(R.string.invite_members, count)
                        },
                        stringResource(R.string.invite_verified).takeIf { invite.verified },
                        stringResource(R.string.invite_scam).takeIf { invite.scam },
                        stringResource(R.string.invite_fake).takeIf { invite.fake },
                    ).joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    invite.about?.takeIf { it.isNotBlank() }?.let { about ->
                        Spacer(Modifier.height(8.dp))
                        Text(text = about, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (invite.requestNeeded && !invite.alreadyJoined) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.invite_request_needed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (current) {
                is InviteLinkState.Preview -> TextButton(onClick = component::joinInvite) {
                    Text(
                        stringResource(
                            when {
                                current.preview.alreadyJoined -> R.string.invite_open
                                current.preview.requestNeeded -> R.string.invite_request_to_join
                                else -> R.string.invite_join
                            },
                        ),
                    )
                }

                is InviteLinkState.Joining -> TextButton(onClick = {}, enabled = false) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.invite_joining))
                }

                is InviteLinkState.Failed -> TextButton(
                    onClick = component::retryInvitePreview,
                ) {
                    Text(stringResource(R.string.recipient_retry))
                }

                is InviteLinkState.RequestSent -> TextButton(
                    onClick = component::dismissInviteLink,
                ) {
                    Text(stringResource(R.string.invite_close))
                }

                is InviteLinkState.Loading -> Unit
            }
        },
        dismissButton = if (current is InviteLinkState.RequestSent) {
            null
        } else {
            {
                TextButton(
                    onClick = component::dismissInviteLink,
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.invite_cancel))
                }
            }
        },
    )
}
