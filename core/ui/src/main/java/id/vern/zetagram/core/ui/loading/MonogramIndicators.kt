package id.vern.zetagram.core.ui.loading

import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.vern.zetagram.core.ui.R
import id.vern.zetagram.core.ui.AppAnimatedContent
import id.vern.zetagram.core.ui.components.ControlMotion
import id.vern.zetagram.core.ui.components.navMorphWindowActive

@Composable
internal fun monoDefaultStatus(): String = stringResource(R.string.mono_loading)

val MonogramLoadingInlineSize: Dp = 20.dp

val MonogramLoadingListSize: Dp = 24.dp

val MonogramLoadingHeroSize: Dp = 48.dp

val MonogramLoadingMediaSize: Dp = 38.dp

val MonogramLoadingBarHeight: Dp = 4.dp

@Composable
fun MonogramLoading(
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = MonogramLoadingListSize,
    generation: Int = 0,
    color: Color = MaterialTheme.colorScheme.primary,
    status: String? = monoDefaultStatus(),
) {
    MonogramOverlayHost(
        visible = visible,
        modifier = modifier,
        generation = generation,
        semantics = Modifier.monoProgressSemantics(progress = null, status = status),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(size), color = color, strokeWidth = 3.dp)
    }
}

@Composable
fun MonogramLoadingContained(
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    size: Dp = MonogramLoadingHeroSize,
    generation: Int = 0,
    progress: (() -> Float)? = null,
    status: String? = monoDefaultStatus(),
) {
    val eased = rememberMonoProgress(generation, progress)
    MonogramOverlayHost(
        visible = visible,
        modifier = modifier,
        generation = generation,
        semantics = Modifier.monoProgressSemantics(
            progress = if (progress != null) eased else null,
            status = status,
        ),
    ) {
        val mark = { eased }
        if (progress != null) {
            CircularProgressIndicator(
                progress = mark,
                modifier = Modifier.size(size),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                strokeWidth = 4.dp,
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(size),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp,
            )
        }
    }
}

@Composable
fun MonogramLinearProgress(
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    generation: Int = 0,
    height: Dp? = MonogramLoadingBarHeight,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    status: String? = monoDefaultStatus(),
) {
    val eased = rememberMonoProgress(generation, progress)
    MonogramBarHost(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        generation = generation,
        semantics = Modifier.monoProgressSemantics(
            progress = if (progress != null) eased else null,
            status = status,
        ),
    ) {
        val sizing = if (height != null) Modifier.height(height) else Modifier
        val mark = { eased }
        if (progress != null) {
            LinearProgressIndicator(
                progress = mark,
                modifier = Modifier.fillMaxWidth().then(sizing),
                color = color,
                trackColor = trackColor,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().then(sizing),
                color = color,
                trackColor = trackColor,
            )
        }
    }
}

@Composable
private fun MediaProgressRing(
    size: Dp,
    color: Color,
    trackColor: Color,
    eased: Float,
    determinate: Boolean,
    showPercent: Boolean,
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        if (determinate) {
            CircularProgressIndicator(
                progress = { eased },
                modifier = Modifier.size(size),
                color = color,
                trackColor = trackColor,
                strokeWidth = 4.dp,
            )
            if (showPercent) {
                val percent = if (eased >= 0.999f) {
                    100
                } else {
                    (eased * 100).toInt().coerceIn(1, 99)
                }
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = if (size < 36.dp) {
                        9.sp
                    } else {
                        MaterialTheme.typography.labelSmall.fontSize
                    },
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
            }
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(size),
                color = color,
                trackColor = trackColor,
                strokeWidth = 4.dp,
            )
        }
    }
}

@Composable
fun MonogramCircularProgress(
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    progress: (() -> Float)? = null,
    generation: Int = 0,
    size: Dp = MonogramLoadingMediaSize,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    status: String? = monoDefaultStatus(),
    showPercent: Boolean = false,
) {
    val eased = rememberMonoProgress(generation, progress)
    MonogramOverlayHost(
        visible = visible,
        modifier = modifier,
        generation = generation,
        semantics = Modifier.monoProgressSemantics(
            progress = if (progress != null) eased else null,
            status = status,
        ),
    ) {
        MediaProgressRing(
            size = size,
            color = color,
            trackColor = trackColor,
            eased = eased,
            determinate = progress != null,
            showPercent = showPercent,
        )
    }
}

@Composable
fun MonogramProgressSettled(
    progress: (() -> Float)?,
    generation: Int = 0,
    onSettled: () -> Unit,
): Boolean {
    val eased = rememberMonoProgress(generation, progress)
    val settled = progress != null && eased >= 0.999f
    androidx.compose.runtime.LaunchedEffect(settled, generation) {
        if (!settled) return@LaunchedEffect
        kotlinx.coroutines.delay(MonogramMotion.SettleMillis)
        onSettled()
    }
    return settled
}

@Composable
fun MonogramMediaLoadingOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
    generation: Int = 0,
    progress: (() -> Float)? = null,
    size: Dp = MonogramLoadingMediaSize,
    scrim: Color = Color.Black.copy(alpha = 0.28f),
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
    status: String? = monoDefaultStatus(),
    showPercent: Boolean = false,
) {
    val eased = rememberMonoProgress(generation, progress)
    MonogramOverlayHost(
        visible = visible,
        modifier = modifier.fillMaxSize(),
        generation = generation,
        semantics = Modifier.monoProgressSemantics(
            progress = if (progress != null) eased else null,
            status = status,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(scrim),
            contentAlignment = Alignment.Center,
        ) {
            MediaProgressRing(
                size = size,
                color = color,
                trackColor = trackColor,
                eased = eased,
                determinate = progress != null,
                showPercent = showPercent,
            )
        }
    }
}

@Composable
fun <T> MonogramStateSwap(
    state: T,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    label: String = "monoStateSwap",
    content: @Composable (T) -> Unit,
) {
    val appear = MonogramMotion.appear
    val disappear = MonogramMotion.disappear
    val sizeSpec = ControlMotion.size()
    val morphWindow = navMorphWindowActive()
    AppAnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            if (morphWindow) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (fadeIn(appear) + scaleIn(appear, initialScale = MonogramMotion.AppearScale)) togetherWith
                    (fadeOut(disappear) + scaleOut(disappear, targetScale = MonogramMotion.DisappearScale)) using
                    SizeTransform(clip = false) { _, _ -> sizeSpec }
            }
        },
        contentAlignment = contentAlignment,
        label = label,
    ) { value -> content(value) }
}
