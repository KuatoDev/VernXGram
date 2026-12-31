package id.vern.zetagram.core.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset

/**
 * Animations are always on; there is no setting that can turn list
 * motion off.
 */
@Composable
fun animationsEnabled(): Boolean = true

/**
 * Stagger step per row, only for the first screenful: delay plus the 300ms
 * fade stays under 600ms, and rows past the cap get no delay at all instead
 * of the maximum, so scrolling deep into a list (chat history above all)
 * never waits on a stagger meant for the rows first on screen. The earlier
 * 25ms step with a 220ms fade read as no animation at all on device.
 */
fun listStaggerDelayMillis(index: Int): Int = if (index in 0..8) index * 35 else 0

private fun placementSpring() = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

/**
 * Staggered fade-in plus spring placement for one lazy row. The modifier is
 * always attached with the row's stable key.
 */
@Composable
fun LazyItemScope.listItemMotion(
    index: Int = 0,
    animateAppearance: Boolean = true,
    animatePlacement: Boolean = true,
): Modifier {
    val animations = animationsEnabled()
    return Modifier.animateItem(
        fadeInSpec = if (animateAppearance && animations) {
            tween(durationMillis = 300, delayMillis = listStaggerDelayMillis(index))
        } else {
            null
        },
        fadeOutSpec = if (animateAppearance && animations) tween(durationMillis = 140) else null,
        placementSpec = if (animatePlacement && animations) placementSpring() else null,
    )
}

/**
 * Chat rows: staggered fade-in and spring placement, so a chat jumping to the
 * top on a new message glides instead of teleporting. Static inside the
 * chat morph window: a row jumping to the top (or appearing/leaving) on
 * the push/pop must not glide/fade alongside the avatar/title morph; the
 * specs return after the window and placed rows do not replay.
 *
 * The fade-in belongs to the first screenful only, the same rows the
 * stagger delay covers. A row past that cap enters because the user
 * scrolled to it; fading it in over 300ms kept several rows
 * semi-transparent with an alpha layer each for the whole fling, which
 * read as stutter against a list whose rows arrive solid. Placement
 * still springs at any index, so a chat jumping to the top glides.
 */
@Composable
fun LazyItemScope.chatListItemMotion(index: Int = 0): Modifier {
    val animations = animationsEnabled() && !navMorphWindowActive()
    return Modifier.animateItem(
        fadeInSpec = if (animations && index in 0..8) {
            tween(durationMillis = 300, delayMillis = listStaggerDelayMillis(index))
        } else {
            null
        },
        fadeOutSpec = if (animations) tween(durationMillis = 120) else null,
        placementSpec = if (animations) placementSpring() else null,
    )
}

/**
 * Grid twin of [listItemMotion]: same staggered fade-in plus spring
 * placement, for lazy grids (attach gallery, composer panels, filmstrip
 * overview) whose item scope cannot call the list version.
 */
@Composable
fun LazyGridItemScope.gridItemMotion(
    index: Int = 0,
    animateAppearance: Boolean = true,
    animatePlacement: Boolean = true,
): Modifier {
    val animations = animationsEnabled()
    return Modifier.animateItem(
        fadeInSpec = if (animateAppearance && animations) {
            tween(durationMillis = 300, delayMillis = listStaggerDelayMillis(index))
        } else {
            null
        },
        fadeOutSpec = if (animateAppearance && animations) tween(durationMillis = 140) else null,
        placementSpec = if (animatePlacement && animations) placementSpring() else null,
    )
}
