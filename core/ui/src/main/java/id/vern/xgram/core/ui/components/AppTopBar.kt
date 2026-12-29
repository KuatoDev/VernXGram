package id.vern.xgram.core.ui.components

import android.annotation.SuppressLint
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted top bar, exactly the Aplikasi-HD Material Design 3
 * AppTopBarSurface values: 16.dp blur radius with vibrancy (saturation
 * 1.5) over a container of white at 0.22 alpha (light) or #141414 at
 * 0.25 alpha (dark), a 1.dp bottom line of black at 0.06 alpha (light)
 * or white at 0.10 alpha (dark), and the no-backdrop fallback gradient
 * of the same container at 0.65 -> 0.45 alpha (light) or 0.60 -> 0.40
 * alpha (dark).
 *
 * The blurred content is real: [AppScaffold] records its content into a
 * sampling layer and the bar redraws that layer, blurred and clipped to
 * the bar, under the container color. Content that extends behind the
 * bar (scroll viewports using top content padding, see
 * [AppTopBarScrollLayout]) shows through frosted. Below API 31 there is
 * no RenderEffect blur, so the Aplikasi-HD fallback gradient is used,
 * without the bottom line: the line belongs to the backdrop branch.
 */
object AppTopBarDefaults {
    val BlurRadius = 16.dp
    const val VibrancySaturation: Float = 1.5f
    val ContainerLight: Color = Color.White.copy(alpha = 0.22f)
    val ContainerDark: Color = Color(0xFF141414).copy(alpha = 0.25f)
    val LineLight: Color = Color.Black.copy(alpha = 0.06f)
    val LineDark: Color = Color.White.copy(alpha = 0.10f)
}

val LocalTopBarBackdropLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

private fun vibrancyColorMatrix(): FloatArray {
    val saturation = AppTopBarDefaults.VibrancySaturation
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    return floatArrayOf(
        r + saturation, g, b, 0f, 0f,
        r, g + saturation, b, 0f, 0f,
        r, g, b + saturation, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** Vibrancy then blur, the Aplikasi-HD top bar effect order. API 31+. */
@RequiresApi(Build.VERSION_CODES.S)
fun AppTopBarDefaults.blurRenderEffect(radiusPx: Float): RenderEffect {
    val vibrancy = AndroidRenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(android.graphics.ColorMatrix(vibrancyColorMatrix())),
    )
    val blur = AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
    return AndroidRenderEffect.createChainEffect(blur, vibrancy).asComposeRenderEffect()
}

@SuppressLint("NewApi")
@Composable
fun AppTopBarSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) {
        AppTopBarDefaults.ContainerDark
    } else {
        AppTopBarDefaults.ContainerLight
    }
    val backdropLayer = LocalTopBarBackdropLayer.current
    val canBlur = backdropLayer != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { AppTopBarDefaults.BlurRadius.toPx() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        if (canBlur && backdropLayer != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        renderEffect = AppTopBarDefaults.blurRenderEffect(blurRadiusPx)
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent { drawLayer(backdropLayer) },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerColor),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                containerColor.copy(alpha = if (isDark) 0.60f else 0.65f),
                                containerColor.copy(alpha = if (isDark) 0.40f else 0.45f),
                            ),
                        ),
                    ),
            )
        }
        content()
        if (canBlur) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        if (isDark) AppTopBarDefaults.LineDark else AppTopBarDefaults.LineLight,
                    ),
            )
        }
    }
}

/** Material 3 top app bar on the frosted [AppTopBarSurface]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
) {
    val contentColor = MaterialTheme.colorScheme.onSurface
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
        navigationIconContentColor = contentColor,
        titleContentColor = contentColor,
        actionIconContentColor = contentColor,
    )
    AppTopBarSurface(modifier = modifier) {
        if (subtitle != null) {
            TopAppBar(
                title = title,
                subtitle = subtitle,
                navigationIcon = navigationIcon,
                actions = actions,
                windowInsets = windowInsets,
                colors = colors,
            )
        } else {
            TopAppBar(
                title = title,
                navigationIcon = navigationIcon,
                actions = actions,
                windowInsets = windowInsets,
                colors = colors,
            )
        }
    }
}

/**
 * Scaffold that records its content into the sampling layer the frosted
 * top bar blurs. Layout, slots and the [PaddingValues] handed to
 * [content] are the Material 3 Scaffold's own, unchanged; the content
 * area already extends behind the bar, so a scroll viewport that takes
 * the top padding as content padding scrolls under the frosted bar.
 */
@Composable
fun AppScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    content: @Composable (PaddingValues) -> Unit,
) {
    val contentLayer = rememberGraphicsLayer()
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    CompositionLocalProvider(LocalTopBarBackdropLayer provides contentLayer) {
        Scaffold(
            modifier = modifier,
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            containerColor = containerColor,
            contentWindowInsets = contentWindowInsets,
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (canBlur) {
                            contentLayer.record { this@drawWithContent.drawContent() }
                        }
                        drawContent()
                    },
            ) {
                content(padding)
            }
        }
    }
}

/**
 * Scroll viewport behind the frosted top bar with the screen's pinned
 * header rows kept in place. [header] is measured first (it carries its
 * own top padding for the bar, and paints its background only below the
 * bar so the sampled layer behind the bar stays the scroll content);
 * [content] then fills the whole area and receives the measured header
 * height to use as its top content padding, so the resting distance is
 * exactly the pinned layout's and scrolled content passes behind the
 * header rows and the bar. Taps on the header area do not fall through
 * to the content behind it.
 */
@Composable
fun AppTopBarScrollLayout(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable (headerHeight: Dp) -> Unit,
) {
    SubcomposeLayout(modifier = modifier) { constraints ->
        val headerPlaceables = subcompose("header") {
            Box(
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {},
                        onDoubleTap = {},
                        onLongPress = {},
                    )
                },
            ) {
                header()
            }
        }.map { it.measure(constraints.copy(minHeight = 0)) }
        val headerHeight = headerPlaceables.maxOfOrNull { it.height } ?: 0
        val contentPlaceables = subcompose("content") {
            content(headerHeight.toDp())
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            contentPlaceables.forEach { it.place(0, 0) }
            headerPlaceables.forEach { it.place(0, 0) }
        }
    }
}
