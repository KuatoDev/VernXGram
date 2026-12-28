package org.monogram.core.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import org.monogram.core.common.AccountLocalSettings

fun LazyItemScope.listItemMotion(
    animateAppearance: Boolean = true,
    animatePlacement: Boolean = true,
): Modifier {
    val animations = AccountLocalSettings.state.value.animations
    return Modifier.animateItem(
        fadeInSpec = if (animateAppearance && animations) tween(durationMillis = 220) else null,
        fadeOutSpec = if (animateAppearance && animations) tween(durationMillis = 160) else null,
        placementSpec = if (animatePlacement && animations) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = IntOffset.VisibilityThreshold,
            )
        } else {
            null
        },
    )
}

/** Chat list: fade new rows, never slide existing ones when order updates. */
fun LazyItemScope.chatListItemMotion(): Modifier {
    val animations = AccountLocalSettings.state.value.animations
    return Modifier.animateItem(
        fadeInSpec = if (animations) tween(durationMillis = 220) else null,
        fadeOutSpec = if (animations) tween(durationMillis = 120) else null,
        placementSpec = null,
    )
}
