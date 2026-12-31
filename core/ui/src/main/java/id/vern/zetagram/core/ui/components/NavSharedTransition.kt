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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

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
 * would otherwise animate inside the chat room during this window (message
 * stagger, pinned bar, status subtitle) stays static, and the screens
 * themselves neither slide nor fade. The root keeps the exiting screen
 * composed, opaque and unmoving, for the same window so the morph overlay
 * travels over it and the screen swap is a cut after the element lands.
 */
const val NAV_MORPH_WINDOW_MILLIS = 550

/**
 * True while the chat room is inside its opening morph window. Provided by
 * the dialog screen for [NAV_MORPH_WINDOW_MILLIS] from its first
 * composition; readers combine it with [LocalNavSharedActive] so the
 * closing morph is covered too. Dynamic, not static: flipping it must
 * recompose only the readers, not the whole chat room.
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

/** Both the source row and the destination screen must be descendants of this one layout. */
@Composable
fun NavSharedRoot(content: @Composable () -> Unit) {
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        val state = remember(this) { NavSharedState(this) }
        CompositionLocalProvider(LocalNavSharedState provides state) { content() }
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
    // Chat list -> chat room avatar/title: one solid element travels.
    // The symmetric 220ms crossfade made both copies ghost at half
    // alpha mid-travel while the screen slide (same spring) finished
    // around them, so the morph was declared but not felt. Solid
    // travel brings the destination in opaque almost at once, holds
    // the source opaque under it, then fades the source out late
    // (its online dot / emphasised title weight leave mid-travel,
    // never as a pop at landing), and slows the bounds spring so the
    // element is still gliding into the top bar after the screen
    // slide has settled. Settles inside the 50-600ms budget.
    solidTravel: Boolean = false,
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
    val spatial: FiniteAnimationSpec<Rect> = when {
        !motion -> snap()
        solidTravel -> spring(dampingRatio = 0.92f, stiffness = 150f)
        else -> navSpringSpec()
    }
    val effects: FiniteAnimationSpec<Float> =
        if (motion) tween(durationMillis = 220) else snap()
    val enter = when {
        solidTravel && motion -> fadeIn(tween(durationMillis = 90))
        solidTravel -> EnterTransition.None
        crossFade -> fadeIn(effects)
        else -> EnterTransition.None
    }
    val exit = when {
        solidTravel && motion ->
            fadeOut(tween(durationMillis = 180, delayMillis = 260))
        solidTravel -> ExitTransition.None
        crossFade -> fadeOut(effects)
        else -> ExitTransition.None
    }
    return with(state.scope) {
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
}
