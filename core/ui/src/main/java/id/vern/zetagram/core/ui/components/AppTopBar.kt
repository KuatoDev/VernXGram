package id.vern.zetagram.core.ui.components

import android.annotation.SuppressLint
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.AppearanceSettings
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Frosted top bar, exactly the Aplikasi-HD Material Design 3
 * AppTopBarSurface values: vibrancy (saturation 1.5), then 16.dp blur,
 * then the refractive lens (refraction height 23 x 0.25, refraction
 * amount 128 x 0.3, depth effect on, API 33+) over a container of
 * white at 0.22 alpha (light) or black at 0.25 alpha (dark), a 1.dp
 * bottom line of black at 0.06 alpha (light)
 * or white at 0.10 alpha (dark), and the no-backdrop fallback gradient
 * of the same container at 0.65 -> 0.45 alpha (light) or 0.60 -> 0.40
 * alpha (dark).
 *
 * The blurred content is real: [AppScaffold] records its content into a
 * sampling layer and the bar redraws that layer, blurred and clipped to
 * the bar, under the container color. Content that extends behind the
 * bar (scroll viewports using top content padding, see
 * [AppTopBarScrollLayout]) shows through frosted. Below API 31 there is
 * no RenderEffect blur, so the Aplikasi-HD fallback gradient is used.
 */
object AppTopBarDefaults {
    val BlurRadius = 16.dp
    const val VibrancySaturation: Float = 1.5f
    val ContainerLight: Color = Color.White.copy(alpha = 0.22f)
    val ContainerDark: Color = Color.Black.copy(alpha = 0.25f)
    val LineLight: Color = Color.Black.copy(alpha = 0.06f)
    val LineDark: Color = Color.White.copy(alpha = 0.10f)
    const val RefractionHeight: Float = 23f
    const val RefractionAmount: Float = 128f
}

val LocalTopBarBackdropLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

internal class TopBarBackdropState(val layer: GraphicsLayer) {
    val generation = mutableIntStateOf(0)
    val contentPosition = mutableStateOf(Offset.Zero)

    /**
     * Window bounds of the strip the bar samples: the bar expanded by
     * the effect padding, snapped outward to whole pixels. Only that
     * strip is recorded into the backdrop layer, so a scroll frame
     * re-rasters the strip instead of the whole screen. Null until a
     * bar with a backdrop is positioned.
     */
    val sampledBounds = mutableStateOf<Rect?>(null)

    /**
     * Exact window bounds of the bar itself, without the effect padding.
     * With blur off the scaffold clips its content at this bar's bottom
     * edge, so content sits below the solid bar instead of scrolling
     * behind it. Null until a bar with a backdrop is positioned.
     */
    val barBounds = mutableStateOf<Rect?>(null)
}

internal val LocalTopBarBackdropState =
    staticCompositionLocalOf<TopBarBackdropState?> { null }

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
private fun AppTopBarDefaults.blurAndroidRenderEffect(radiusPx: Float): AndroidRenderEffect {
    val vibrancy = AndroidRenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(android.graphics.ColorMatrix(vibrancyColorMatrix())),
    )
    val blur = AndroidRenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
    return AndroidRenderEffect.createChainEffect(blur, vibrancy)
}

/** Vibrancy then blur, the Aplikasi-HD top bar effect order. API 31+. */
@RequiresApi(Build.VERSION_CODES.S)
fun AppTopBarDefaults.blurRenderEffect(radiusPx: Float): RenderEffect =
    blurAndroidRenderEffect(radiusPx).asComposeRenderEffect()

/** The AppTopBar refractive-lens shader, or null below API 33. */
@Composable
fun rememberAppTopBarLensShader(): RuntimeShader? = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        AppTopBarDefaults.RefractionHeight > 0f &&
        AppTopBarDefaults.RefractionAmount > 0f
    ) {
        RuntimeShader(TopBarRefractionShader)
    } else {
        null
    }
}

/**
 * The AppTopBar frosted effect chain for a bar other than the top bar:
 * vibrancy, then blur, then the refractive lens on API 33+ when
 * [lensShader] is present, with the bar's own [cornerRadiiPx] in
 * top-start, top-end, bottom-end, bottom-start order. The refraction
 * values are the caller's, taken from [AppTopBarDefaults] exactly as
 * [AppTopBarSurface] computes them.
 */
@RequiresApi(Build.VERSION_CODES.S)
fun AppTopBarDefaults.frostedBarRenderEffect(
    radiusPx: Float,
    lensShader: RuntimeShader?,
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    cornerRadiiPx: FloatArray,
): RenderEffect {
    val blurEffect = blurAndroidRenderEffect(radiusPx)
    return if (lensShader != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
        lensRenderEffect(
            inner = blurEffect,
            shader = lensShader,
            widthPx = widthPx,
            heightPx = heightPx,
            paddingPx = paddingPx,
            refractionHeightPx = refractionHeightPx,
            refractionAmountPx = refractionAmountPx,
            depthEffect = true,
            cornerRadiiPx = cornerRadiiPx,
        )
    } else {
        blurEffect.asComposeRenderEffect()
    }
}

private const val TopBarRefractionShader = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

float radiusAt(float2 coord, float4 radii) {
    if (coord.x >= 0.0) {
        if (coord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (coord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * normalize(centeredCoord));

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

/** Refractive lens after vibrancy and blur, the Aplikasi-HD order. API 33+. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensRenderEffect(
    inner: AndroidRenderEffect,
    shader: RuntimeShader,
    widthPx: Float,
    heightPx: Float,
    paddingPx: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Boolean,
    cornerRadiiPx: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
): RenderEffect {
    shader.setFloatUniform("size", widthPx, heightPx)
    shader.setFloatUniform("offset", -paddingPx, -paddingPx)
    shader.setFloatUniform(
        "cornerRadii",
        cornerRadiiPx[0],
        cornerRadiiPx[1],
        cornerRadiiPx[2],
        cornerRadiiPx[3],
    )
    shader.setFloatUniform("refractionHeight", refractionHeightPx)
    shader.setFloatUniform("refractionAmount", -refractionAmountPx)
    shader.setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
    val lens = AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
    return AndroidRenderEffect.createChainEffect(lens, inner).asComposeRenderEffect()
}

/**
 * The bar's chained RenderEffect, rebuilt only when an input changes.
 * The graphicsLayer block runs on every draw of the bar, which is every
 * scroll frame; allocating a fresh blur/vibrancy/lens chain there
 * forced the render pipeline to rebuild the effect each frame.
 */
private class TopBarEffectCache {
    var widthPx: Float = -1f
    var heightPx: Float = -1f
    var blurRadiusPx: Float = Float.NaN
    var paddingPx: Float = Float.NaN
    var refractionHeightPx: Float = Float.NaN
    var refractionAmountPx: Float = Float.NaN
    var lensShader: RuntimeShader? = null
    var effect: RenderEffect? = null
}

/**
 * The frosted bar surface. A bottom bar passes [lineAtTop] so the 1.dp
 * line sits on the edge facing the content, and [backdropOrigin], the
 * window position of the external backdrop layer's origin, so the
 * blurred sample lines up with the content behind a bar that is not at
 * the window origin. [backdropRevision] is bumped by a caller whose
 * external layer is re-recorded outside the scaffold's generation, so
 * the bar redraws and samples the new recording.
 */
@SuppressLint("NewApi")
@Composable
fun AppTopBarSurface(
    modifier: Modifier = Modifier,
    lineAtTop: Boolean = false,
    backdropOrigin: Offset? = null,
    backdropRevision: Int = 0,
    content: @Composable () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) {
        AppTopBarDefaults.ContainerDark
    } else {
        AppTopBarDefaults.ContainerLight
    }
    val backdropLayer = LocalTopBarBackdropLayer.current
    val backdropState = LocalTopBarBackdropState.current
    // A bar with an external layer (media viewer) inherits the outer
    // scaffold's state but must not publish or sample its strip bounds;
    // only the scaffold's own layer owns that state.
    val scaffoldBackdropState = backdropState?.takeIf { backdropLayer === it.layer }
    val appearance by AppearanceSettings.state.collectAsState()
    val canBlur = appearance.blurEnabled && backdropLayer != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val density = LocalDensity.current
    val blurRadiusPx = with(density) { AppTopBarDefaults.BlurRadius.toPx() }
    val refractionHeightPx = with(density) {
        (AppTopBarDefaults.RefractionHeight * 0.25f).dp.toPx()
    }
    val refractionAmountPx = with(density) {
        (AppTopBarDefaults.RefractionAmount * 0.3f).dp.toPx()
    }
    val lensShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            AppTopBarDefaults.RefractionHeight > 0f &&
            AppTopBarDefaults.RefractionAmount > 0f
        ) {
            RuntimeShader(TopBarRefractionShader)
        } else {
            null
        }
    }
    val effectPaddingPx = if (lensShader != null) {
        (blurRadiusPx - refractionHeightPx).coerceAtLeast(0f)
    } else {
        blurRadiusPx
    }
    val blurPaddingPx = effectPaddingPx.toInt()
    val surfacePosition = remember { mutableStateOf(Offset.Zero) }
    val effectCache = remember { TopBarEffectCache() }
    // A screen can drop its top bar (the proxy page, the device
    // scanner). Clear the bounds this bar published when it leaves, so
    // the scaffold does not keep clipping content for a bar that is
    // gone. A replacement bar that already published its own bounds
    // keeps them.
    val publishedBarBounds = remember { mutableStateOf<Rect?>(null) }
    DisposableEffect(scaffoldBackdropState) {
        onDispose {
            val state = scaffoldBackdropState ?: return@onDispose
            if (state.barBounds.value == publishedBarBounds.value) {
                state.barBounds.value = null
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                surfacePosition.value = position
                if (scaffoldBackdropState != null) {
                    val bounds = Rect(
                        left = position.x,
                        top = position.y,
                        right = position.x + coordinates.size.width,
                        bottom = position.y + coordinates.size.height,
                    )
                    publishedBarBounds.value = bounds
                    scaffoldBackdropState.barBounds.value = bounds
                    scaffoldBackdropState.sampledBounds.value = Rect(
                        left = floor(position.x - effectPaddingPx),
                        top = floor(position.y - effectPaddingPx),
                        right = ceil(position.x + coordinates.size.width + effectPaddingPx),
                        bottom = ceil(position.y + coordinates.size.height + effectPaddingPx),
                    )
                }
            },
    ) {
        if (canBlur && backdropLayer != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            Constraints.fixed(
                                constraints.maxWidth + blurPaddingPx * 2,
                                constraints.maxHeight + blurPaddingPx * 2,
                            ),
                        )
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(-blurPaddingPx, -blurPaddingPx)
                        }
                    }
                    .graphicsLayer {
                        val widthPx = size.width - blurPaddingPx * 2
                        val heightPx = size.height - blurPaddingPx * 2
                        if (effectCache.effect == null ||
                            effectCache.widthPx != widthPx ||
                            effectCache.heightPx != heightPx ||
                            effectCache.blurRadiusPx != blurRadiusPx ||
                            effectCache.paddingPx != effectPaddingPx ||
                            effectCache.refractionHeightPx != refractionHeightPx ||
                            effectCache.refractionAmountPx != refractionAmountPx ||
                            effectCache.lensShader !== lensShader
                        ) {
                            val blurEffect =
                                AppTopBarDefaults.blurAndroidRenderEffect(blurRadiusPx)
                            effectCache.effect = if (lensShader != null) {
                                lensRenderEffect(
                                    inner = blurEffect,
                                    shader = lensShader,
                                    widthPx = widthPx,
                                    heightPx = heightPx,
                                    paddingPx = effectPaddingPx,
                                    refractionHeightPx = refractionHeightPx,
                                    refractionAmountPx = refractionAmountPx,
                                    depthEffect = true,
                                )
                            } else {
                                blurEffect.asComposeRenderEffect()
                            }
                            effectCache.widthPx = widthPx
                            effectCache.heightPx = heightPx
                            effectCache.blurRadiusPx = blurRadiusPx
                            effectCache.paddingPx = effectPaddingPx
                            effectCache.refractionHeightPx = refractionHeightPx
                            effectCache.refractionAmountPx = refractionAmountPx
                            effectCache.lensShader = lensShader
                        }
                        renderEffect = effectCache.effect
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        backdropState?.generation?.intValue
                        // A bumped revision recomposes the surface with
                        // a new draw lambda, so this draw runs again and
                        // re-samples an externally re-recorded layer.
                        backdropRevision
                        // The strip layer's origin is the sampled bounds'
                        // top-left. An external layer (media viewer) keeps
                        // the pre-strip translate exactly and never reads
                        // the scaffold's sampled bounds.
                        val sampledBounds = scaffoldBackdropState?.sampledBounds?.value
                        val translate = when {
                            backdropOrigin != null ->
                                backdropOrigin - surfacePosition.value +
                                    Offset(effectPaddingPx, effectPaddingPx)
                            sampledBounds != null ->
                                sampledBounds.topLeft - surfacePosition.value +
                                    Offset(effectPaddingPx, effectPaddingPx)
                            scaffoldBackdropState == null && backdropState != null ->
                                backdropState.contentPosition.value -
                                    surfacePosition.value +
                                    Offset(effectPaddingPx, effectPaddingPx)
                            else -> Offset(effectPaddingPx, effectPaddingPx)
                        }
                        withTransform({
                            translate(translate.x, translate.y)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    },
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(containerColor),
            )
        } else if (!appearance.blurEnabled) {
            // Blur off means a solid bar: nothing behind it shows
            // through, and the scaffold keeps content below the bar.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.surface),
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
        Box(
            modifier = Modifier
                .align(if (lineAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    if (isDark) AppTopBarDefaults.LineDark else AppTopBarDefaults.LineLight,
                ),
        )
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
 * Scaffold that records the content behind the bar into the sampling
 * layer the frosted top bar blurs. Layout, slots and the
 * [PaddingValues] handed to [content] are the Material 3 Scaffold's
 * own, unchanged; the content area already extends behind the bar, so
 * a scroll viewport that takes the top padding as content padding
 * scrolls under the frosted bar.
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
    val backdropState = remember(contentLayer) { TopBarBackdropState(contentLayer) }
    val appearance by AppearanceSettings.state.collectAsState()
    val canBlur = appearance.blurEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    CompositionLocalProvider(
        LocalTopBarBackdropLayer provides contentLayer,
        LocalTopBarBackdropState provides backdropState,
    ) {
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
                    .onGloballyPositioned {
                        backdropState.contentPosition.value = it.positionInWindow()
                    }
                    .drawWithContent {
                        val sampledBounds = if (canBlur) {
                            backdropState.sampledBounds.value
                        } else {
                            null
                        }
                        if (sampledBounds != null) {
                            // Record only the strip behind the bar (bar
                            // plus effect padding), clipped, into a
                            // strip-sized layer. Recording the whole
                            // screen made every scroll frame re-raster a
                            // full-screen layer for a bar-height sample.
                            // Pixels match the old full-screen record:
                            // container color inside the content bounds,
                            // transparent outside them.
                            val contentPosition = backdropState.contentPosition.value
                            val stripLeft = sampledBounds.left - contentPosition.x
                            val stripTop = sampledBounds.top - contentPosition.y
                            val stripWidth = sampledBounds.width.toInt().coerceAtLeast(1)
                            val stripHeight = sampledBounds.height.toInt().coerceAtLeast(1)
                            val clipLeft = maxOf(0f, stripLeft)
                            val clipTop = maxOf(0f, stripTop)
                            val clipRight = minOf(size.width, stripLeft + stripWidth)
                            val clipBottom = minOf(size.height, stripTop + stripHeight)
                            contentLayer.record(IntSize(stripWidth, stripHeight)) {
                                if (clipRight > clipLeft && clipBottom > clipTop) {
                                    drawRect(
                                        color = containerColor,
                                        topLeft = Offset(
                                            clipLeft - stripLeft,
                                            clipTop - stripTop,
                                        ),
                                        size = Size(
                                            clipRight - clipLeft,
                                            clipBottom - clipTop,
                                        ),
                                    )
                                    withTransform({
                                        clipRect(
                                            left = clipLeft - stripLeft,
                                            top = clipTop - stripTop,
                                            right = clipRight - stripLeft,
                                            bottom = clipBottom - stripTop,
                                        )
                                        translate(-stripLeft, -stripTop)
                                    }) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            }
                            backdropState.generation.intValue++
                        }
                        val barBottom = if (!appearance.blurEnabled) {
                            backdropState.barBounds.value?.bottom
                                ?.minus(backdropState.contentPosition.value.y)
                                ?.coerceIn(0f, size.height)
                        } else {
                            null
                        }
                        if (barBottom != null && barBottom > 0f) {
                            // Blur off: content ends at the bar's bottom
                            // edge. Layout and resting padding stay as
                            // they are, so nothing shifts or doubles;
                            // scrolled content is cut at the bar instead
                            // of passing behind it.
                            withTransform({
                                clipRect(
                                    left = 0f,
                                    top = barBottom,
                                    right = size.width,
                                    bottom = size.height,
                                )
                            }) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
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
