package id.vern.zetagram.core.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Navigation shared-element transform (Aplikasi-HD animation rules): the avatar
 * and title of the tapped row morph into the destination screen instead of the
 * screen only sliding. Decompose stack children have no AnimatedVisibilityScope,
 * so each element carries its own visibility transition driven by whether its
 * screen is the active one ([LocalNavSharedActive], provided by the root per
 * stack child). The modifier is always attached with a stable key; it is never
 * added or removed conditionally, which is what left lookahead delegates
 * unmeasured in earlier crashes.
 */
val LocalNavSharedActive = staticCompositionLocalOf { true }

/**
 * Length of the chat list <-> chat room morph window. One transition runs
 * exactly one main animation, the avatar/title morph, so everything that
 * would otherwise animate inside the chat room (message stagger, pinned
 * bar, status subtitle) or on the chat list (unread/folder badges, typing
 * preview, row placement/appearance, folder chips/pill) during this
 * window stays static. The screen itself
 * slides with the exact same spring as the bounds, so slide and morph are
 * one movement and land together; the root keeps the exiting screen
 * composed for the window so the morph overlay travels over it.
 */
const val NAV_MORPH_WINDOW_MILLIS = 550

/**
 * True while a screen is inside the chat morph window. The dialog screen
 * provides it for [NAV_MORPH_WINDOW_MILLIS] from its first composition;
 * the root provides the same window to the compact chat list on both the
 * Home -> Dialog push and the Dialog -> Home pop. Readers combine it
 * with [LocalNavSharedActive] so the closing morph is covered too.
 * Dynamic, not static: flipping it must recompose only the readers, not
 * the whole screen.
 */
val LocalNavMorphWindow = compositionLocalOf { false }

/**
 * False in the expanded list-detail layout, where the chat pair keeps its
 * old slide transition and no avatar/title morph runs (both panes stay
 * active, so the owner guard never pairs the row with the top bar).
 * Readers gate every morph-window hold on this, so expanded keeps its
 * exact old behaviour: slide, stagger, pinned bar, subtitle and jump
 * buttons all animate as before. Compact provides true.
 */
val LocalNavChatMorphEnabled = compositionLocalOf { true }

/**
 * True while the chat room or the chat list sits inside the morph window:
 * the [NAV_MORPH_WINDOW_MILLIS] the root/dialog provide, or inactive under
 * the closing morph (the retained list under the chat room, predictive
 * reveal included, and the retained room under a profile). Animations
 * that would otherwise run alongside the avatar/title morph read this
 * and stay static (snap/None) while it holds, then take their old specs
 * back once it clears; a settled state does not replay when the specs
 * return. Expanded list-detail never satisfies it: both panes stay
 * active there and no window is provided, so nothing gates.
 */
@Composable
fun navMorphWindowActive(): Boolean =
    LocalNavChatMorphEnabled.current &&
        (LocalNavMorphWindow.current || !LocalNavSharedActive.current)

/**
 * Navigation spring: settles in roughly 400ms (inside the 50-600ms budget)
 * with a slight overshoot, instead of a fixed-duration tween. The stiffer
 * 500f spring finished before the eye registered the transform at all.
 */
fun <T> navSpringSpec(): FiniteAnimationSpec<T> =
    spring(dampingRatio = 0.85f, stiffness = 380f)

fun navChatAvatarKey(chatId: Long): String = "nav-chat-avatar:$chatId"

fun navChatTitleKey(chatId: Long): String = "nav-chat-title:$chatId"

fun navSettingsTitleKey(pageKey: String): String = "nav-settings-title:$pageKey"

/** Stack depth of the owning screen: list 0, chat/settings 1, profile 2. */
val LocalNavSharedDepth = staticCompositionLocalOf { 0 }

private data class NavSharedOwner(val id: Any, val depth: Int, val active: Boolean)

private class NavSharedState(val scope: SharedTransitionScope) {
    val owners: SnapshotStateMap<String, List<NavSharedOwner>> = mutableStateMapOf()
}

private val LocalNavSharedState = staticCompositionLocalOf<NavSharedState?> { null }

/**
 * Signed pixel translation of the front chat screen while it slides, published
 * by the root animator (open/close) and the predictive-back animatable
 * (gesture commit finish). The shared-element overlay sits at the root, outside
 * the sliding screen's layer, so the chat pair reads this to offset its overlay
 * copy with the screen instead of detaching from the top-bar slot it morphs
 * into. Zero whenever no chat screen is sliding.
 */
val LocalNavChatSlideTranslationPx = compositionLocalOf<MutableFloatState?> { null }

/**
 * True only for the actual compact Home <-> Dialog transition, published by
 * the root when its animator selector picks that pair (predictive-back
 * selector at gesture start, fallback selector otherwise) and held until
 * the next transition selector or a predictive cancel. The owner pair alone
 * cannot prove the transition: Dialog -> Dialog and CallHistory -> Dialog
 * also leave a depth-1 dialog over the depth-0 list, and that pair forms
 * again in the tail of a profile close once the profile owner leaves.
 */
val LocalNavChatPairTransition = compositionLocalOf<MutableState<Boolean>?> { null }

/** Both the source row and the destination screen must be descendants of this one layout. */
@Composable
fun NavSharedRoot(content: @Composable () -> Unit) {
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val state = remember(this) { NavSharedState(this) }
        val chatSlideTranslationPx = remember { mutableFloatStateOf(0f) }
        val chatPairTransition = remember { mutableStateOf(false) }
        CompositionLocalProvider(
            LocalNavSharedState provides state,
            LocalNavChatSlideTranslationPx provides chatSlideTranslationPx,
            LocalNavChatPairTransition provides chatPairTransition,
        ) { content() }
    }
}

/**
 * Morphs this element with the element carrying the same [key] on the adjacent
 * screen. [enterFromShared] marks destination elements (chat top bar,
 * settings top-bar title): they start in PreEnter so the bounds animate
 * from the source. Source rows start Visible so scrolling a row into the list
 * never plays a fade. The in-app Animations toggle off snaps the bounds
 * and the fade, so navigation is instant with no transform. The platform
 * animator scale does not veto this: it silently killed every transform
 * while the toggle showed ON.
 *
 * The same chat can be composed more than once (folder neighbour pages, the
 * retained list under a chat, a profile over both). Only the top two owners by
 * [LocalNavSharedDepth] may hold the real key, and only as an active/inactive
 * pair; every other copy keeps the modifier under a private key instead of
 * dropping it, mirroring the media viewer duplicate guard.
 */
@Composable
fun Modifier.navSharedBounds(
    key: String,
    enterFromShared: Boolean = false,
    depth: Int? = null,
    // Settings titles morph by bounds alone: the enter/exit fade dipped
    // the title to invisible while the bounds were still travelling,
    // which read as a flash on every sub-page open and back.
    crossFade: Boolean = true,
    // Profile header avatar/title: one solid element travels. Solid
    // travel brings the destination in opaque almost at once, holds
    // the source opaque under it, then fades the source out late
    // (its online dot / emphasised title weight leave mid-travel,
    // never as a pop at landing), and slows the bounds spring so the
    // element is still gliding into the header after the screen
    // slide has settled. Settles inside the 50-600ms budget.
    solidTravel: Boolean = false,
    // Chat list <-> chat room avatar/title only, separate from the
    // profile spec above: bounds use the exact same spring as the
    // screen slide so slide and morph are one movement, and exactly
    // one copy is drawn for the whole morph (destination opaque at
    // once, source gone at once; any crossfade drew both copies at
    // the same bounds as a ghost). The overlay copy is offset with
    // the sliding screen below. Outside the chat pair (profile over
    // the chat, settings over the list, expanded panes) these
    // elements keep the solid-travel spec exactly.
    chatPairTravel: Boolean = false,
): Modifier {
    val state = LocalNavSharedState.current ?: return this
    val active = LocalNavSharedActive.current
    val ownerDepth = depth ?: LocalNavSharedDepth.current
    val owner = remember { Any() }
    DisposableEffect(state, key, owner) {
        val current = state.owners[key].orEmpty()
        if (current.none { it.id === owner }) {
            state.owners[key] = current + NavSharedOwner(owner, ownerDepth, active)
        }
        onDispose {
            val remaining = state.owners[key].orEmpty().filterNot { it.id === owner }
            if (remaining.isEmpty()) state.owners.remove(key) else state.owners[key] = remaining
        }
    }
    SideEffect {
        val current = state.owners[key].orEmpty()
        val mine = current.firstOrNull { it.id === owner }
        if (mine != null && (mine.depth != ownerDepth || mine.active != active)) {
            state.owners[key] = current.map {
                if (it.id === owner) NavSharedOwner(owner, ownerDepth, active) else it
            }
        }
    }
    val registered = state.owners[key].orEmpty()
    val owners = if (registered.any { it.id === owner }) {
        registered
    } else {
        registered + NavSharedOwner(owner, ownerDepth, active)
    }
    val ranked = owners.withIndex()
        .sortedWith(compareByDescending<IndexedValue<NavSharedOwner>> { it.value.depth }
            .thenBy { it.index })
        .map { it.value }
    val rank = ranked.indexOfFirst { it.id === owner }
    val top = ranked.firstOrNull()
    // The top owner always keeps the real key, even while every copy is
    // inactive (the retained list parked under another chat). Dropping it
    // to a private key then and taking the real key back on return
    // re-registered the element against the shared state retained from
    // its last morph, flashing the previous chat's avatar and title at
    // the old top-bar bounds over the revealed list. Only the second
    // owner is conditional: it holds the real key solely as the other
    // half of an active/inactive pair.
    val realKey = when {
        rank == 0 -> true
        rank == 1 && active && top?.active == false -> true
        rank == 1 && !active && top?.active == true -> true
        else -> false
    }
    val sharedKey = if (realKey) key else key + "#" + System.identityHashCode(owner)
    val target = if (active) EnterExitState.Visible else EnterExitState.PostExit
    // Both halves must flip in the same frame, like AnimatedContent
    // does: the destination starts at PreEnter and targets Visible in
    // the very composition where the source targets PostExit. The old
    // LaunchedEffect flip entered the destination one frame later,
    // after the source transition (no animation of its own registered
    // yet, its enter/exit modifier stays disabled until a match is
    // found) had already settled at PostExit. The pair was never in
    // flight together, so the bounds animation started at its target
    // and the avatar/title simply appeared in the top bar while the
    // screen slid, however slow the bounds spring was made.
    val transitionState = remember(key) {
        MutableTransitionState(
            if (enterFromShared) EnterExitState.PreEnter else target,
        )
    }
    transitionState.targetState = target
    val transition = rememberTransition(transitionState, label = "navSharedBounds")
    val motion = animationsEnabled()
    // A real child animation keeps this transition in flight for the
    // whole morph, so currentState lags targetState exactly as it does
    // under AnimatedVisibility. Without it the transition settles the
    // instant the target flips and sharedBounds sees neither an
    // entering nor an exiting element. The value itself is unused;
    // the visible fade is the enter/exit below.
    transition.animateFloat(
        transitionSpec = {
            if (motion) tween(durationMillis = NAV_MORPH_WINDOW_MILLIS) else snap()
        },
        label = "navSharedKeepAlive",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    val visibility = remember(transition) {
        object : AnimatedVisibilityScope {
            override val transition = transition
        }
    }
    // The owner pair only identifies the counterpart (depth-1 chat
    // screen against the depth-0 list, one side active); the root
    // state identifies the transition. Both must hold: without the
    // root gate, Dialog -> Dialog, CallHistory -> Dialog, and the
    // tail of a profile close (profile owner gone, dialog over list
    // again) all read as the chat pair and took the single-copy
    // slide spec instead of solid travel. The root state is latched
    // when the transition starts, so owner changes mid-flight
    // cannot flip the spec. A profile counterpart (top depth 2),
    // both panes active (expanded), or no counterpart at all keeps
    // the solid-travel spec exactly.
    val second = ranked.getOrNull(1)
    val chatPairTransition = LocalNavChatPairTransition.current?.value == true
    val chatPair = chatPairTravel && chatPairTransition &&
        top != null && second != null &&
        top.depth == 1 && second.depth == 0 && top.active != second.active
    val solid = solidTravel || (chatPairTravel && !chatPair)
    val spatial: FiniteAnimationSpec<Rect> = when {
        !motion -> snap()
        chatPair -> navSpringSpec()
        solid -> spring(dampingRatio = 0.92f, stiffness = 150f)
        else -> navSpringSpec()
    }
    val effects: FiniteAnimationSpec<Float> =
        if (motion) tween(durationMillis = 220) else snap()
    val enter = when {
        // One copy only: the destination is opaque from the first
        // frame and the source is gone from the first frame below,
        // so nothing crossfades at the travelling bounds.
        chatPair -> EnterTransition.None
        solid && motion -> fadeIn(tween(durationMillis = 90))
        solid -> EnterTransition.None
        crossFade -> fadeIn(effects)
        else -> EnterTransition.None
    }
    val exit = when {
        chatPair && motion -> fadeOut(snap())
        chatPair -> ExitTransition.None
        solid && motion ->
            fadeOut(tween(durationMillis = 180, delayMillis = 260))
        solid -> ExitTransition.None
        crossFade -> fadeOut(effects)
        else -> ExitTransition.None
    }
    // Morph progress on the same spring as the bounds and the screen
    // slide, for the overlay offset below. Only chat-pair elements
    // carry it; every other element keeps its exact old transition.
    val morphProgress = if (chatPairTravel) {
        transition.animateFloat(
            transitionSpec = { if (motion) navSpringSpec() else snap() },
            label = "navChatMorphProgress",
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    } else {
        null
    }
    val shared = with(state.scope) {
        this@navSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(sharedKey),
            animatedVisibilityScope = visibility,
            boundsTransform = BoundsTransform { _, _ -> spatial },
            enter = enter,
            exit = exit,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            zIndexInOverlay = 2f,
        )
    }
    if (!chatPairTravel) return shared
    // The overlay copy is rendered at the root, outside the sliding
    // screen's layer, while the slot it morphs into (top bar on open,
    // row on close) rides that slide: unoffset, the avatar/title
    // detached from the screen for the whole travel. Offset the
    // overlay content (inside sharedBounds, so it is part of the
    // recorded overlay copy; RemeasureToBounds keeps the offset in
    // unscaled pixels) by the screen translation weighted by the
    // morph: on open the element interpolates from the static row
    // to the still-sliding top-bar slot, offset = translation * p;
    // on close and predictive commit it interpolates from the
    // sliding top-bar slot to the static row, offset =
    // translation * (1 - p), so it starts exactly under the finger
    // and lands exactly on the row. Only while the morph runs: at
    // rest, and during the undecided predictive gesture, the element
    // sits in its placeholder inside the screen and already rides
    // the slide, so any offset would double it.
    val slideTranslationPx = LocalNavChatSlideTranslationPx.current
    val morphRunning = transition.isRunning
    val opening = (ownerDepth == 1) == active
    return shared.graphicsLayer {
        val progress = morphProgress?.value ?: 0f
        val p = if (target == EnterExitState.Visible) progress else 1f - progress
        translationX = if (chatPair && morphRunning) {
            (slideTranslationPx?.floatValue ?: 0f) * if (opening) p else 1f - p
        } else {
            0f
        }
    }
}
