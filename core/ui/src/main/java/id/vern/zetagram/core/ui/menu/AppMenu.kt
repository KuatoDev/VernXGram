package id.vern.zetagram.core.ui.menu

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import id.vern.zetagram.core.ui.animationsEnabled
import id.vern.zetagram.core.ui.components.verticalFadingEdges
import id.vern.zetagram.core.ui.ifAnimations
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import id.vern.zetagram.core.ui.components.AppBlurBackdrop
import id.vern.zetagram.core.ui.components.RegisterBlurOverlayRoot
import id.vern.zetagram.core.ui.components.AppDialogBlurDefaults
import id.vern.zetagram.core.ui.components.ControlMorphContent
import id.vern.zetagram.core.ui.components.ControlMotion
import id.vern.zetagram.core.ui.components.PeerAvatar
import java.io.File
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.appAnimateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.DpOffset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor

object AppMenuDefaults {
    val ContainerShape = RoundedCornerShape(20.dp)
    // Aplikasi-HD dropdown item clip: 14.dp rounded bounds.
    val ItemShape = RoundedCornerShape(14.dp)
    val ContainerPadding = 6.dp
    val ItemHorizontalPadding = 12.dp
    val ItemMinHeight = 48.dp
    val IconSize = 24.dp
    val IconLabelGap = 12.dp
    val GroupGap = 8.dp

    val SurfaceGap = 8.dp
    val MinWidth = 112.dp
    val MaxWidth = 280.dp
}

object AppMenuMotion {
    val OpenSpec: FiniteAnimationSpec<Float>
        @Composable get() = ControlMotion.enter()
    val CloseSpec: FiniteAnimationSpec<Float>
        @Composable get() = ControlMotion.exit()
    val ResizeSpec: FiniteAnimationSpec<androidx.compose.ui.unit.IntSize>
        @Composable get() = ControlMotion.size()
    val ContentEnterSpec: FiniteAnimationSpec<Float>
        @Composable get() = ControlMotion.enter()
    val ContentExitSpec: FiniteAnimationSpec<Float>
        @Composable get() = ControlMotion.exit()
    const val InitialScale = 0.94f
}

internal fun appMenuStateLayerAlpha(
    pressed: Boolean,
    focused: Boolean,
    hovered: Boolean,
    enabled: Boolean,
): Float =
    when {
        !enabled -> 0f
        pressed -> 0.12f
        focused -> 0.10f
        hovered -> 0.08f
        else -> 0f
    }

@Composable
fun AppMenuSurface(
    modifier: Modifier = Modifier,
    width: Dp? = null,
    scrollState: ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Aplikasi-HD MD3 dropdown surface, exact: shape 20.dp, background
    // #1E1E22 (dark) / white (light), 1.dp border #333338 (dark) /
    // outlineVariant at 0.5 alpha (light), 14.dp shadow with spot black
    // at 0.65 (dark) / 0.15 (light) alpha, no tonal/shadow elevation.
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = if (isDark) Color(0xFF1E1E22) else Color(0xFFFFFFFF)
    val borderColor = if (isDark) {
        Color(0xFF333338)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    Surface(
        modifier =
            modifier
                .shadow(
                    elevation = 14.dp,
                    shape = AppMenuDefaults.ContainerShape,
                    spotColor = if (isDark) {
                        Color.Black.copy(alpha = 0.65f)
                    } else {
                        Color.Black.copy(alpha = 0.15f)
                    },
                )
                .border(BorderStroke(1.dp, borderColor), AppMenuDefaults.ContainerShape)
                .then(
                    if (width != null) {
                        Modifier.width(width)
                    } else {
                        Modifier.widthIn(AppMenuDefaults.MinWidth, AppMenuDefaults.MaxWidth)
                    },
                ),
        shape = AppMenuDefaults.ContainerShape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .padding(AppMenuDefaults.ContainerPadding)
                    .then(if (scrollState != null) Modifier.verticalFadingEdges(scrollState).verticalScroll(scrollState) else Modifier),
            verticalArrangement =
                if (scrollState != null) {
                    Arrangement.Top
                } else {
                    Arrangement.spacedBy(AppMenuDefaults.GroupGap)
                },
            content = content,
        )
    }
}

@Composable
fun AppMenuGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), content = content)
}

@Composable
fun AppMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(vertical = 4.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

data class AppMenuAvatar(
    val label: String,
    val imageFile: File? = null,
    val previewBytes: ByteArray? = null,
)

@Composable
fun AppMenuAvatarStack(
    avatars: List<AppMenuAvatar>,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    max: Int = 3,
) {
    val shown = remember(avatars, max) { avatars.take(max) }
    if (shown.isEmpty()) return
    val overlap = size * 0.3f
    val stackWidth = size + overlap * (shown.size - 1)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier =
            modifier
                .width(stackWidth)
                .heightIn(min = size),
    ) {
        shown.forEachIndexed { index, avatar ->
            PeerAvatar(
                title = avatar.label,
                imageFile = avatar.imageFile,
                previewBytes = avatar.previewBytes,
                size = size,
                modifier =
                    Modifier
                        .offset(x = if (rtl) stackWidth - size - overlap * index else overlap * index)
                        .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape),
            )
        }
    }
}

@Composable
fun AppMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    supportingText: String? = null,
    leadingSpinner: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    contentDescription: String? = null,
    selected: Boolean? = null,
    labelMaxLines: Int = 1,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val overlayAlpha = appMenuStateLayerAlpha(pressed, focused, hovered, enabled)
    val disabledAlpha = if (enabled) 1f else 0.38f
    val selectedBackground by appAnimateColorAsState(
        targetValue = if (selected == true) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = ControlMotion.effects(),
        label = "appMenuItemSelected",
    )
    val labelColor =
        when {
            destructive -> MaterialTheme.colorScheme.error
            selected == true -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurface
        }.copy(alpha = disabledAlpha)
    val iconColor =
        when {
            destructive -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }.copy(alpha = disabledAlpha)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = AppMenuDefaults.ItemMinHeight)
                .clip(AppMenuDefaults.ItemShape)
                .then(
                    if (selected != null) {
                        Modifier.semantics {
                            this.selected = selected
                        }
                    } else {
                        Modifier
                    },
                )
                .background(selectedBackground)
                .background(
                    if (overlayAlpha > 0f) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = overlayAlpha)
                    } else {
                        Color.Transparent
                    },
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = AppMenuDefaults.ItemHorizontalPadding)
                .then(
                    if (contentDescription != null) {
                        Modifier.semantics { this.contentDescription = contentDescription }
                    } else {
                        Modifier
                    },
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> {
                leading()
                Spacer(Modifier.width(AppMenuDefaults.IconLabelGap))
            }

            leadingSpinner || icon != null -> {
                ControlMorphContent(state = leadingSpinner, label = "appMenuLeading") { spinner ->
                    if (spinner) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(AppMenuDefaults.IconSize * 0.75f),
                            strokeWidth = 2.dp,
                            color = iconColor,
                        )
                    } else if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(AppMenuDefaults.IconSize),
                        )
                    }
                }
                Spacer(Modifier.width(AppMenuDefaults.IconLabelGap))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = labelColor,
                maxLines = labelMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = disabledAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = disabledAlpha),
                maxLines = 1,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.alpha(disabledAlpha)) { trailing() }
        }
    }
}

@Composable
fun AppMenuScrim(
    modifier: Modifier = Modifier,
    progress: () -> Float = { 1f },
    onClick: () -> Unit,
) {
    AppBlurBackdrop(
        modifier = modifier,
        progress = progress,
        scrimColor = AppDialogBlurDefaults.MenuScrimColor,
        onClick = onClick,
    )
}

@Composable
fun AppMenuScrimPopup(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    // Blur radius and scrim follow the same spring as the menu; with
    // Animations off the spec snaps, so the backdrop is simply present.
    // The backdrop composes in the same pass that opens the menu, before
    // the menu sibling registers its overlay root, so its fallback
    // snapshot holds only the overlays below the menu and its popup
    // window stacks below the menu window. [mounted] only retains the
    // backdrop while the close animation runs.
    var mounted by remember { mutableStateOf(visible) }
    val backdropProgress = remember { Animatable(0f) }
    val openSpec = AppMenuMotion.OpenSpec
    val closeSpec = AppMenuMotion.CloseSpec
    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            backdropProgress.animateTo(1f, openSpec)
        } else if (mounted) {
            backdropProgress.animateTo(0f, closeSpec)
            mounted = false
        }
    }
    if (!visible && !mounted) return
    androidx.compose.ui.window.Popup(
        popupPositionProvider =
            remember {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: androidx.compose.ui.unit.IntRect,
                        windowSize: androidx.compose.ui.unit.IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: androidx.compose.ui.unit.IntSize,
                    ): IntOffset = IntOffset.Zero
                }
            },
        properties =
            androidx.compose.ui.window.PopupProperties(
                focusable = false,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                clippingEnabled = false,
            ),
        onDismissRequest = onDismiss,
    ) {
        AppMenuScrim(progress = { backdropProgress.value }, onClick = onDismiss)
    }
}

@Composable
fun AppMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    touch: androidx.compose.ui.geometry.Offset? = null,
    alignToAnchorEnd: Boolean = false,
    topInset: Dp = AppMenuSystemBarInset,
    bottomInset: Dp = AppMenuSystemBarInset,
    scrim: Boolean = true,
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = expanded
    if (transition.isIdle && !transition.currentState && !transition.targetState) return
    val placement = remember { AppMenuPlacementState() }
    if (scrim) AppMenuScrimPopup(visible = expanded, onDismiss = onDismiss)
    androidx.compose.ui.window.Popup(
        popupPositionProvider =
            rememberAppMenuPositionProvider(
                touch = touch,
                alignToAnchorEnd = alignToAnchorEnd,
                topInset = topInset,
                bottomInset = bottomInset,
                placementState = placement,
            ),
        onDismissRequest = onDismiss,
        properties =
            androidx.compose.ui.window.PopupProperties(
                focusable = true,
                clippingEnabled = false,
            ),
    ) {
        RegisterBlurOverlayRoot()
        val origin =
            TransformOrigin(
                pivotFractionX = if (alignToAnchorEnd) 1f else 0f,
                pivotFractionY = if (placement.growth == AppMenuGrowth.Above) 1f else 0f,
            )
        AppAnimatedVisibility(
            visibleState = transition,
            enter =
                (fadeIn(AppMenuMotion.OpenSpec) +
                        scaleIn(
                            AppMenuMotion.OpenSpec,
                            initialScale = AppMenuMotion.InitialScale,
                            transformOrigin = origin,
                        )).ifAnimations(animationsEnabled()),
            exit = (fadeOut(AppMenuMotion.CloseSpec) +
                scaleOut(
                    AppMenuMotion.CloseSpec,
                    targetScale = AppMenuMotion.InitialScale,
                    transformOrigin = origin,
                )).ifAnimations(animationsEnabled()),
            modifier = modifier,
        ) {
            content()
        }
    }
}

/**
 * Material 3 dropdown menu over the shared blurred backdrop: the
 * background behind the menu blurs while the menu itself stays sharp.
 * Null parameters take the Aplikasi-HD MD3 dropdown surface (see
 * [AppMenuSurface]); a parameter the caller passes is honored as-is.
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    containerColor: Color? = null,
    tonalElevation: Dp? = null,
    shadowElevation: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppMenuScrimPopup(visible = expanded, onDismiss = onDismissRequest)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val resolvedShape = shape ?: AppMenuDefaults.ContainerShape
    val resolvedContainerColor = containerColor
        ?: if (isDark) Color(0xFF1E1E22) else Color(0xFFFFFFFF)
    val borderColor = if (isDark) {
        Color(0xFF333338)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    MaterialTheme(
        // Aplikasi-HD dropdown extraSmall shape: 16.dp.
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(16.dp)),
    ) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier
                .shadow(
                    elevation = shadowElevation ?: 14.dp,
                    shape = resolvedShape,
                    spotColor = if (isDark) {
                        Color.Black.copy(alpha = 0.65f)
                    } else {
                        Color.Black.copy(alpha = 0.15f)
                    },
                )
                .clip(resolvedShape)
                .background(color = resolvedContainerColor, shape = resolvedShape)
                .border(BorderStroke(1.dp, borderColor), shape = resolvedShape),
            offset = DpOffset(0.dp, 6.dp),
            shape = resolvedShape,
            containerColor = resolvedContainerColor,
            tonalElevation = tonalElevation ?: 0.dp,
            shadowElevation = 0.dp,
            content = {
                // Register the dropdown popup root so a nested overlay's
                // backdrop snapshot captures this menu below it.
                RegisterBlurOverlayRoot()
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                ) {
                    // The menu list scrolls here, under our own state, so
                    // its ends fade only while content is hidden there;
                    // DropdownMenu's internal scroll has no state to read.
                    // The viewport cap plus the menu's own vertical
                    // padding keeps the previous 380.dp menu height.
                    val menuScrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .heightIn(max = 364.dp)
                            .verticalFadingEdges(menuScrollState)
                            .verticalScroll(menuScrollState),
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .width(IntrinsicSize.Max),
                            content = content,
                        )
                    }
                }
            },
        )
    }
}
