package id.vern.zetagram.feature.dialog.ui

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import id.vern.zetagram.core.ui.AppearanceSettings
import id.vern.zetagram.core.ui.components.AppTopBarDefaults
import id.vern.zetagram.core.ui.components.frostedBarRenderEffect
import id.vern.zetagram.core.ui.components.rememberAppTopBarLensShader
import id.vern.zetagram.feature.dialog.R

internal val DockInset = 16.dp

@Composable
internal fun navBarInset(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

private data class AttachAction(
    val icon: ImageVector,
    val label: Int,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val selected: Boolean = false,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AttachDock(
    current: AttachBody,
    canSendPhotos: Boolean,
    canSendFiles: Boolean,
    onSelectGallery: () -> Unit,
    onPickFile: () -> Unit,
    onPickArchive: (() -> Unit)? = null,
    onSendLocation: () -> Unit,
    canSendLocation: Boolean = true,
    onCreatePoll: (() -> Unit)? = null,
    onCreateChecklist: (() -> Unit)? = null,
    onSendContact: (() -> Unit)? = null,
    onToggleRich: (() -> Unit)? = null,
    richSelected: Boolean = false,
    onOpenCamera: (() -> Unit)? = null,
    onRecord: (() -> Unit)? = null,
    onCreateSticker: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    bottomInset: Dp? = null,
) {
    val actions = buildList {
        if (canSendPhotos) add(
            AttachAction(
                Icons.Outlined.PhotoLibrary, R.string.dialog_attach_gallery,
                onSelectGallery, selected = current == AttachBody.Gallery
            )
        )
        if (canSendFiles) add(
            AttachAction(
                Icons.AutoMirrored.Outlined.InsertDriveFile,
                R.string.dialog_attach_file, onPickFile
            )
        )
        onPickArchive?.let {
            add(
                AttachAction(
                    Icons.Outlined.FolderZip,
                    R.string.dialog_attach_archive, it
                )
            )
        }
        add(
            AttachAction(
                Icons.Outlined.LocationOn, R.string.dialog_location_action, onSendLocation,
                enabled = canSendLocation
            )
        )
        onCreatePoll?.let {
            add(
                AttachAction(
                    Icons.Outlined.Poll,
                    R.string.dialog_poll_create,
                    it
                )
            )
        }
        onCreateChecklist?.let {
            add(
                AttachAction(
                    Icons.Outlined.Checklist,
                    R.string.dialog_checklist_create,
                    it
                )
            )
        }
        onSendContact?.let {
            add(
                AttachAction(
                    Icons.Outlined.Person,
                    R.string.dialog_contact_send,
                    it
                )
            )
        }
        onOpenCamera?.let {
            add(
                AttachAction(
                    Icons.Outlined.PhotoCamera, R.string.dialog_mc_camera, it
                )
            )
        }
        onRecord?.let {
            add(
                AttachAction(
                    Icons.Outlined.Mic, R.string.dialog_mc_record_voice, it
                )
            )
        }
        onCreateSticker?.let {
            add(
                AttachAction(
                    Icons.Outlined.EmojiEmotions, R.string.dialog_mc_sticker_create, it
                )
            )
        }
        onToggleRich?.let {
            add(
                AttachAction(
                    Icons.Outlined.Article,
                    R.string.dialog_rich_message,
                    it,
                    selected = richSelected,
                )
            )
        }
    }
    // Fixed grid over the media grid's bottom edge: every option stays fully
    // readable without horizontal scrolling, the grid rests above the bar via
    // its bottom content padding, and tiles scroll under the frosted bar.
    val barShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    var barOffset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .fillMaxWidth()
            .clip(barShape)
            .onGloballyPositioned { barOffset = it.positionInParent() }
    ) {
        FrostedBarBackdrop(
            backdropLayer = backdropLayer,
            barOffset = barOffset,
            lineAtTop = true,
            topCornerRadius = 24.dp,
            bottomCornerRadius = 0.dp,
            modifier = Modifier.matchParentSize(),
        )
        BoxWithConstraints(
            Modifier.padding(
                start = DockInset, end = DockInset, top = 12.dp,
                bottom = bottomInset ?: (navBarInset() + 12.dp)
            )
        ) {
            val columns = (maxWidth / 84.dp).toInt().coerceIn(4, 6)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.chunked(columns).forEach { rowActions ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        rowActions.forEach { action ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f),
                            ) {
                                FilledTonalIconButton(
                                    onClick = action.onClick,
                                    enabled = action.enabled,
                                    colors = if (action.selected) {
                                        IconButtonDefaults.filledIconButtonColors()
                                    } else {
                                        IconButtonDefaults.filledTonalIconButtonColors()
                                    },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .semantics { selected = action.selected },
                                ) {
                                    Icon(
                                        action.icon,
                                        contentDescription = stringResource(action.label),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(action.label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .heightIn(min = 32.dp),
                                )
                            }
                        }
                        repeat(columns - rowActions.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
        }
        }
    }
}

/**
 * Frosted bar backdrop with the exact Aplikasi-HD MD3 AppTopBar values,
 * reusing [AppTopBarDefaults] and its effect chain: vibrancy saturation
 * 1.5, then 16.dp blur, then the refractive lens on API 33+ (refraction
 * height 23 x 0.25, refraction amount 128 x 0.3, depth effect on) with
 * this bar's own corner radii, container white at 0.22 alpha (light) or
 * 0xFF141414 at 0.25 alpha (dark), 1.dp line black at 0.06 alpha
 * (light) or white at 0.10 alpha (dark), and the no-backdrop fallback
 * gradient of the same container at 0.65 -> 0.45 alpha (light) or
 * 0.60 -> 0.40 alpha (dark) below API 31 or without a recorded
 * backdrop. The caller records the content behind the bar into
 * [backdropLayer] and reports the bar's offset inside that content as
 * [barOffset], so the blurred copy lines up with the real content
 * under the bar.
 */
@SuppressLint("NewApi")
@Composable
internal fun FrostedBarBackdrop(
    backdropLayer: GraphicsLayer?,
    barOffset: Offset,
    lineAtTop: Boolean,
    topCornerRadius: Dp,
    bottomCornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) {
        Color(0xFF141414).copy(alpha = 0.25f)
    } else {
        AppTopBarDefaults.ContainerLight
    }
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
    val topCornerRadiusPx = with(density) { topCornerRadius.toPx() }
    val bottomCornerRadiusPx = with(density) { bottomCornerRadius.toPx() }
    val lensShader = rememberAppTopBarLensShader()
    val effectPaddingPx = if (lensShader != null) {
        (blurRadiusPx - refractionHeightPx).coerceAtLeast(0f)
    } else {
        blurRadiusPx
    }
    val blurPaddingPx = effectPaddingPx.toInt()
    val effectCache = remember { FrostedBarEffectCache() }
    Box(modifier = modifier.clipToBounds()) {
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
                            effectCache.topCornerRadiusPx != topCornerRadiusPx ||
                            effectCache.bottomCornerRadiusPx != bottomCornerRadiusPx ||
                            effectCache.lensShader !== lensShader
                        ) {
                            effectCache.effect = AppTopBarDefaults.frostedBarRenderEffect(
                                radiusPx = blurRadiusPx,
                                lensShader = lensShader,
                                widthPx = widthPx,
                                heightPx = heightPx,
                                paddingPx = effectPaddingPx,
                                refractionHeightPx = refractionHeightPx,
                                refractionAmountPx = refractionAmountPx,
                                cornerRadiiPx = floatArrayOf(
                                    topCornerRadiusPx,
                                    topCornerRadiusPx,
                                    bottomCornerRadiusPx,
                                    bottomCornerRadiusPx,
                                ),
                            )
                            effectCache.widthPx = widthPx
                            effectCache.heightPx = heightPx
                            effectCache.blurRadiusPx = blurRadiusPx
                            effectCache.paddingPx = effectPaddingPx
                            effectCache.refractionHeightPx = refractionHeightPx
                            effectCache.refractionAmountPx = refractionAmountPx
                            effectCache.topCornerRadiusPx = topCornerRadiusPx
                            effectCache.bottomCornerRadiusPx = bottomCornerRadiusPx
                            effectCache.lensShader = lensShader
                        }
                        renderEffect = effectCache.effect
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        withTransform({
                            translate(
                                -barOffset.x + blurPaddingPx,
                                -barOffset.y + blurPaddingPx,
                            )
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
            // Blur off means a solid bar: the content scrolling under
            // this bar does not show through it.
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
        if (lineAtTop) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        if (isDark) AppTopBarDefaults.LineDark else AppTopBarDefaults.LineLight,
                    ),
            )
        }
    }
}

/**
 * The bar's chained RenderEffect, rebuilt only when an input changes,
 * mirroring AppTopBarSurface: the graphicsLayer block runs on every
 * draw, and allocating a fresh blur/vibrancy/lens chain there forced
 * the render pipeline to rebuild the effect each frame.
 */
private class FrostedBarEffectCache {
    var widthPx: Float = -1f
    var heightPx: Float = -1f
    var blurRadiusPx: Float = Float.NaN
    var paddingPx: Float = Float.NaN
    var refractionHeightPx: Float = Float.NaN
    var refractionAmountPx: Float = Float.NaN
    var topCornerRadiusPx: Float = Float.NaN
    var bottomCornerRadiusPx: Float = Float.NaN
    var lensShader: android.graphics.RuntimeShader? = null
    var effect: RenderEffect? = null
}
