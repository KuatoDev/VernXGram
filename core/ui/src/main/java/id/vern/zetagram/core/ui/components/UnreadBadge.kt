package id.vern.zetagram.core.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.AppAnimatedVisibility

@Composable
fun UnreadCountRow(
    unmuted: Int,
    muted: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    unmutedColor: Color? = null,
    mutedColor: Color? = null,
) {
    // Static inside the chat morph window: opening a chat drops its
    // unread/folder counts in the same frame the avatar/title morph
    // starts, and a count landing on the pop must not scale/expand
    // alongside the morph back either.
    val animations = animationsEnabled() && !navMorphWindowActive()
    val visible = unmuted > 0 || muted > 0
    // Counts drop to zero before the exit runs; keep the last shown pair so
    // the badges fade out with their numbers instead of vanishing first.
    // Callers must compose this unconditionally (for the counts) or neither
    // enter nor exit ever runs. The modifier sits inside the visibility
    // container, so caller start padding collapses with the row.
    var lastUnmuted by remember { mutableIntStateOf(unmuted) }
    var lastMuted by remember { mutableIntStateOf(muted) }
    LaunchedEffect(unmuted, muted) {
        if (visible) {
            lastUnmuted = unmuted
            lastMuted = muted
        }
    }
    val shownUnmuted = if (visible) unmuted else lastUnmuted
    val shownMuted = if (visible) muted else lastMuted
    AppAnimatedVisibility(
        visible = visible,
        enter = if (animations) {
            fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.72f) +
                expandHorizontally(
                    spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                )
        } else {
            EnterTransition.None
        },
        exit = if (animations) {
            fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.72f) +
                shrinkHorizontally(
                    spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                )
        } else {
            ExitTransition.None
        },
    ) {
    Row(
        modifier = modifier.animateContentSize(
            animationSpec = if (animations) {
                spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            } else {
                snap<IntSize>()
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (shownUnmuted > 0) {
            UnreadBadge(
                count = shownUnmuted,
                muted = false,
                compact = compact,
                unmutedColor = unmutedColor,
                mutedColor = mutedColor,
            )
        }
        if (shownMuted > 0) {
            UnreadBadge(
                count = shownMuted,
                muted = true,
                compact = compact,
                unmutedColor = unmutedColor,
                mutedColor = mutedColor,
            )
        }
    }
    }
}

@Composable
fun UnreadBadge(
    count: Int,
    muted: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    description: String? = null,
    unmutedColor: Color? = null,
    mutedColor: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (muted) {
        mutedColor ?: scheme.surfaceVariant
    } else {
        unmutedColor ?: scheme.primary
    }
    val content = contentColorFor(container).takeIf { it != Color.Unspecified }
        ?: if (muted) scheme.onSurfaceVariant else scheme.onPrimary
    val animations = animationsEnabled() && !navMorphWindowActive()
    // As in UnreadCountRow: exit runs after count reaches zero, so render
    // the last positive value while leaving instead of rolling down to 0.
    var lastCount by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > 0) lastCount = count
    }
    val shownCount = if (count > 0) count else lastCount
    AppAnimatedVisibility(
        visible = count > 0,
        modifier = modifier.then(
            if (description.isNullOrBlank()) {
                Modifier
            } else {
                Modifier.semantics { contentDescription = description }
            },
        ),
        enter = if (animations) {
            fadeIn(ControlMotion.effects()) +
                scaleIn(ControlMotion.morph(), initialScale = 0.72f)
        } else {
            EnterTransition.None
        },
        exit = if (animations) {
            fadeOut(ControlMotion.effects()) +
                scaleOut(ControlMotion.exit(), targetScale = 0.72f)
        } else {
            ExitTransition.None
        },
    ) {
        Box(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = if (animations) {
                        spring<IntSize>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                    } else {
                        snap<IntSize>()
                    },
                )
                .clip(CircleShape)
                .background(container)
                .padding(
                    horizontal = if (compact) 6.dp else 7.dp,
                    vertical = if (compact) 1.dp else 2.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            RollingNumberText(
                value = shownCount.toLong(),
                format = { if (it > 999) "999+" else it.toString() },
                style = if (compact) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = content,
            )
        }
    }
}
