package id.vern.zetagram.core.ui.components

import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.appAnimateFloatAsState

/**
 * Control motion gate: the in-app Animations setting alone. The platform
 * animator scale used to veto this too, so with the toggle ON every morph,
 * rolling number and navigation transform still snapped when the device
 * animator scale was 0, with nothing on screen saying why. Compose
 * animations do not read that scale; the toggle the user sees is the one
 * control. Off snaps every spec below to its target state.
 */
@Composable
fun controlMotionEnabled(): Boolean = animationsEnabled()

/**
 * Motion scheme for Material components that pace themselves from the theme
 * (modal sheets): the theme scheme while control motion is on, snap specs
 * while it is off.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun gatedMotionScheme(): MotionScheme {
    val enabled = controlMotionEnabled()
    val themeScheme = MaterialTheme.motionScheme
    return remember(enabled, themeScheme) {
        if (enabled) {
            themeScheme
        } else {
            object : MotionScheme {
                override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
                override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
            }
        }
    }
}

object ControlMotion {
    // Spring physics only. Stiffness 350-700 with these damping ratios settles
    // in roughly 200-450ms, inside the 50-600ms band; no tween durations.
    @Composable
    fun <T> morph(): FiniteAnimationSpec<T> =
        if (controlMotionEnabled()) {
            spring(dampingRatio = 0.72f, stiffness = 520f)
        } else {
            snap()
        }

    @Composable
    fun <T> enter(): FiniteAnimationSpec<T> =
        if (controlMotionEnabled()) {
            spring(dampingRatio = 0.82f, stiffness = 420f)
        } else {
            snap()
        }

    @Composable
    fun <T> exit(): FiniteAnimationSpec<T> =
        if (controlMotionEnabled()) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f)
        } else {
            snap()
        }

    @Composable
    fun <T> effects(): FiniteAnimationSpec<T> =
        if (controlMotionEnabled()) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 600f)
        } else {
            snap()
        }

    @Composable
    fun size(): FiniteAnimationSpec<IntSize> =
        if (controlMotionEnabled()) {
            spring(
                dampingRatio = 0.82f,
                stiffness = 420f,
                visibilityThreshold = IntSize.VisibilityThreshold,
            )
        } else {
            snap()
        }

    @Composable
    fun offset(): FiniteAnimationSpec<IntOffset> =
        if (controlMotionEnabled()) {
            spring(
                dampingRatio = 0.85f,
                stiffness = Spring.StiffnessMediumLow,
                visibilityThreshold = IntOffset.VisibilityThreshold,
            )
        } else {
            snap()
        }

    @Composable
    fun <T> rolling(): FiniteAnimationSpec<T> =
        if (controlMotionEnabled()) {
            spring(dampingRatio = 0.88f, stiffness = 360f)
        } else {
            snap()
        }
}

/** Selected controls grow slightly on a spring; layout around them is untouched. */
@Composable
fun Modifier.controlSelectedScale(selected: Boolean, selectedScale: Float = 1.04f): Modifier {
    val scale by appAnimateFloatAsState(
        targetValue = if (selected) selectedScale else 1f,
        // Static inside the chat morph window (composer send button).
        animationSpec = if (navMorphWindowActive()) snap() else ControlMotion.morph(),
        label = "controlSelectedScale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Morphs one control state into the next: scale, fade and size on springs. */
@Composable
fun <T> ControlMorphContent(
    state: T,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    label: String = "controlMorph",
    content: @Composable (T) -> Unit,
) {
    val morph = ControlMotion.morph<Float>()
    val effects = ControlMotion.effects<Float>()
    val size = ControlMotion.size()
    // A control flip inside the chat morph window (composer slot/send
    // icons) lands statically instead of morphing alongside it.
    val morphWindow = navMorphWindowActive()
    AppAnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            if (morphWindow) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (fadeIn(effects) + scaleIn(morph, initialScale = 0.72f)) togetherWith
                    (fadeOut(effects) + scaleOut(morph, targetScale = 0.72f)) using
                    SizeTransform(clip = false) { _, _ -> size }
            }
        },
        contentAlignment = contentAlignment,
        label = label,
    ) { value -> content(value) }
}

/**
 * Rolling number: each digit rolls vertically on a spring in the direction of
 * the value change, separators stay put. [format] renders the final value, so
 * grouping and units match the caller's existing text exactly.
 */
@Composable
fun RollingNumberText(
    value: Long,
    modifier: Modifier = Modifier,
    format: (Long) -> String = { it.toString() },
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalContentColor.current,
) {
    val text = format(value)
    val previous = remember { longArrayOf(value) }
    val direction = when {
        value > previous[0] -> 1
        value < previous[0] -> -1
        else -> 1
    }
    if (previous[0] != value) previous[0] = value
    val morphWindow = navMorphWindowActive()
    val rolling = ControlMotion.rolling<Float>()
    val rollingOffset = ControlMotion.rolling<IntOffset>()
    val size = ControlMotion.size()
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        text.forEachIndexed { index, char ->
            if (char.isDigit()) {
                AppAnimatedContent(
                    targetState = char,
                    transitionSpec = {
                        if (morphWindow) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (slideInVertically(rollingOffset) { height -> direction * height } +
                                fadeIn(rolling)) togetherWith
                                (slideOutVertically(rollingOffset) { height -> -direction * height } +
                                    fadeOut(rolling)) using
                                SizeTransform(clip = true) { _, _ -> size }
                        }
                    },
                    label = "rollingDigit$index",
                ) { digit ->
                    Text(text = digit.toString(), style = style, color = color)
                }
            } else {
                Text(text = char.toString(), style = style, color = color)
            }
        }
    }
}
