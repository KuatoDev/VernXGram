package id.vern.zetagram.core.ui.loading

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.controlMotionEnabled
import id.vern.zetagram.core.ui.components.navMorphWindowActive

object MonogramMotion {

    val appear: FiniteAnimationSpec<Float>
        @Composable get() = if (controlMotionEnabled()) {
            spring(
                dampingRatio = 0.72f,
                stiffness = 520f,
                visibilityThreshold = 0.001f,
            )
        } else {
            snap()
        }

    val disappear: FiniteAnimationSpec<Float>
        @Composable get() = if (controlMotionEnabled()) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
                visibilityThreshold = 0.001f,
            )
        } else {
            snap()
        }

    val barSize: FiniteAnimationSpec<IntSize>
        @Composable get() = if (controlMotionEnabled()) {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 600f,
                visibilityThreshold = IntSize.VisibilityThreshold,
            )
        } else {
            snap()
        }

    val progress: AnimationSpec<Float>
        @Composable get() = if (controlMotionEnabled()) {
            spring(dampingRatio = 0.88f, stiffness = 360f, visibilityThreshold = 0.001f)
        } else {
            snap()
        }

    const val AppearScale: Float = 0.92f

    const val DisappearScale: Float = 0.96f

    const val SettleMillis: Long = 210L
}

@Composable
internal fun MonogramOverlayHost(
    visible: Boolean,
    modifier: Modifier = Modifier,
    generation: Int = 0,
    semantics: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val morphWindow = navMorphWindowActive()
    AppAnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (morphWindow) {
            EnterTransition.None
        } else {
            fadeIn(MonogramMotion.appear) + scaleIn(MonogramMotion.appear, initialScale = MonogramMotion.AppearScale)
        },
        exit = if (morphWindow) {
            ExitTransition.None
        } else {
            fadeOut(MonogramMotion.disappear) + scaleOut(MonogramMotion.disappear, targetScale = MonogramMotion.DisappearScale)
        },
    ) {
        Box(modifier = semantics, contentAlignment = contentAlignment) {
            key(generation) { content() }
        }
    }
}

@Composable
internal fun MonogramBarHost(
    visible: Boolean,
    modifier: Modifier = Modifier,
    generation: Int = 0,
    semantics: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val morphWindow = navMorphWindowActive()
    AppAnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (morphWindow) {
            EnterTransition.None
        } else {
            fadeIn(MonogramMotion.appear) + expandVertically(MonogramMotion.barSize, expandFrom = Alignment.Top)
        },
        exit = if (morphWindow) {
            ExitTransition.None
        } else {
            fadeOut(MonogramMotion.disappear) + shrinkVertically(MonogramMotion.barSize, shrinkTowards = Alignment.Top)
        },
    ) {
        Box(modifier = semantics) {
            key(generation) { content() }
        }
    }
}

@Composable
internal fun rememberMonoProgress(
    generation: Int,
    progress: (() -> Float)?,
): Float {
    val target = progress?.invoke()?.coerceIn(0f, 1f) ?: 0f
    val animations = animationsEnabled()
    val morphWindow = navMorphWindowActive()
    val progressSpec = MonogramMotion.progress
    val animated = remember { Animatable(0f) }
    var seenGeneration by remember { mutableIntStateOf(generation) }
    LaunchedEffect(generation, target, animations, morphWindow, progressSpec) {
        val fresh = seenGeneration != generation
        seenGeneration = generation
        // Visual easing only: the fraction itself keeps updating.
        if (!animations || morphWindow) {
            animated.snapTo(target)
            return@LaunchedEffect
        }
        when {
            fresh -> animated.snapTo(0f)
            target < animated.value -> animated.snapTo(target)
        }
        animated.animateTo(target, progressSpec)
    }
    return animated.value
}

internal fun Modifier.monoProgressSemantics(
    progress: Float?,
    status: String?,
): Modifier = semantics(mergeDescendants = true) {
    progressBarRangeInfo =
        if (progress != null) ProgressBarRangeInfo(progress, 0f..1f) else ProgressBarRangeInfo.Indeterminate
    if (!status.isNullOrBlank()) contentDescription = status
}
