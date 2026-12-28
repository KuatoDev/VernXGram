package id.vern.xgram.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * Animations setting, provided by the theme root. Material 3 motion
 * specs already snap through the theme motion scheme; every custom
 * transition in the app goes through the App* wrappers below (or the
 * ifAnimations helpers) so turning Animations off really stops them:
 * visibility/content transitions become [EnterTransition.None] /
 * [ExitTransition.None] and value animations snap.
 */
val LocalAnimationsEnabled = compositionLocalOf { true }

@Composable
fun animationsEnabled(): Boolean = LocalAnimationsEnabled.current

fun EnterTransition.ifAnimations(enabled: Boolean): EnterTransition =
    if (enabled) this else EnterTransition.None

fun ExitTransition.ifAnimations(enabled: Boolean): ExitTransition =
    if (enabled) this else ExitTransition.None

fun <T> FiniteAnimationSpec<T>.ifAnimations(enabled: Boolean): FiniteAnimationSpec<T> =
    if (enabled) this else snap()

@Composable
fun AppAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandVertically(),
    exit: ExitTransition = fadeOut() + shrinkVertically(),
    label: String = "AnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val enabled = animationsEnabled()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter.ifAnimations(enabled),
        exit = exit.ifAnimations(enabled),
        label = label,
        content = content,
    )
}

@Composable
fun AppAnimatedVisibility(
    visibleState: MutableTransitionState<Boolean>,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandVertically(),
    exit: ExitTransition = fadeOut() + shrinkVertically(),
    label: String = "AnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val enabled = animationsEnabled()
    AnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = enter.ifAnimations(enabled),
        exit = exit.ifAnimations(enabled),
        label = label,
        content = content,
    )
}

@Composable
fun ColumnScope.AppAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandVertically(),
    exit: ExitTransition = fadeOut() + shrinkVertically(),
    label: String = "AnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val enabled = animationsEnabled()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter.ifAnimations(enabled),
        exit = exit.ifAnimations(enabled),
        label = label,
        content = content,
    )
}

@Composable
fun RowScope.AppAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandHorizontally(),
    exit: ExitTransition = fadeOut() + shrinkHorizontally(),
    label: String = "AnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val enabled = animationsEnabled()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = enter.ifAnimations(enabled),
        exit = exit.ifAnimations(enabled),
        label = label,
        content = content,
    )
}

@Composable
fun <S> AppAnimatedContent(
    targetState: S,
    modifier: Modifier = Modifier,
    transitionSpec: AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        fadeIn(animationSpec = tween(220, delayMillis = 90)) +
            scaleIn(initialScale = 0.92f, animationSpec = tween(220, delayMillis = 90)) togetherWith
            fadeOut(animationSpec = tween(90))
    },
    contentAlignment: Alignment = Alignment.TopStart,
    label: String = "AnimatedContent",
    contentKey: (targetState: S) -> Any? = { it },
    content: @Composable AnimatedContentScope.(targetState: S) -> Unit,
) {
    val enabled = animationsEnabled()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (enabled) {
                transitionSpec()
            } else {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            }
        },
        contentAlignment = contentAlignment,
        label = label,
        contentKey = contentKey,
        content = content,
    )
}

@Composable
fun <T> AppCrossfade(
    targetState: T,
    modifier: Modifier = Modifier,
    animationSpec: FiniteAnimationSpec<Float> = tween(300),
    label: String = "Crossfade",
    content: @Composable (T) -> Unit,
) {
    val enabled = animationsEnabled()
    Crossfade(
        targetState = targetState,
        modifier = modifier,
        animationSpec = animationSpec.ifAnimations(enabled),
        label = label,
        content = content,
    )
}

@Composable
fun appAnimateFloatAsState(
    targetValue: Float,
    animationSpec: FiniteAnimationSpec<Float> = spring(),
    label: String = "FloatAnimation",
    finishedListener: ((Float) -> Unit)? = null,
): State<Float> = animateFloatAsState(
    targetValue = targetValue,
    animationSpec = animationSpec.ifAnimations(animationsEnabled()),
    label = label,
    finishedListener = finishedListener,
)

@Composable
fun appAnimateColorAsState(
    targetValue: Color,
    animationSpec: FiniteAnimationSpec<Color> = spring(),
    label: String = "ColorAnimation",
    finishedListener: ((Color) -> Unit)? = null,
): State<Color> = animateColorAsState(
    targetValue = targetValue,
    animationSpec = animationSpec.ifAnimations(animationsEnabled()),
    label = label,
    finishedListener = finishedListener,
)

@Composable
fun appAnimateDpAsState(
    targetValue: Dp,
    animationSpec: FiniteAnimationSpec<Dp> = spring(visibilityThreshold = Dp.VisibilityThreshold),
    label: String = "DpAnimation",
    finishedListener: ((Dp) -> Unit)? = null,
): State<Dp> = animateDpAsState(
    targetValue = targetValue,
    animationSpec = animationSpec.ifAnimations(animationsEnabled()),
    label = label,
    finishedListener = finishedListener,
)
