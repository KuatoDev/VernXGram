package id.vern.zetagram.core.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.vern.zetagram.core.common.AccountLocalSettings

/**
 * The Animations toggle (AccountLocalSettings.animations), observed so flipping
 * it recomposes list motion at once. Reading state.value directly never
 * recomposed, so the toggle appeared dead for lists already on screen.
 */
@Composable
fun animationsEnabled(): Boolean {
    val local by AccountLocalSettings.state.collectAsStateWithLifecycle()
    return local.animations
}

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
 * always attached with the row's stable key; Animations off only nulls the
 * specs, which snaps placement and appearance with no stagger.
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
 * top on a new message glides instead of teleporting. Animations off snaps.
 */
@Composable
fun LazyItemScope.chatListItemMotion(index: Int = 0): Modifier {
    val animations = animationsEnabled()
    return Modifier.animateItem(
        fadeInSpec = if (animations) {
            tween(durationMillis = 300, delayMillis = listStaggerDelayMillis(index))
        } else {
            null
        },
        fadeOutSpec = if (animations) tween(durationMillis = 120) else null,
        placementSpec = if (animations) placementSpring() else null,
    )
}
