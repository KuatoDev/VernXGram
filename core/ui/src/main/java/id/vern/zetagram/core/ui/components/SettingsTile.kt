package id.vern.zetagram.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.AppAnimatedVisibility
import id.vern.zetagram.core.ui.appAnimateColorAsState
import id.vern.zetagram.core.ui.appAnimateFloatAsState
import kotlinx.coroutines.delay

val SettingsGroupCorner: Dp = 24.dp
val SettingsGroupGap: Dp = 8.dp
private val RowIconSize = 40.dp
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val RowIconGap = 16.dp
private val DividerInset = RowHorizontalPadding + RowIconSize + RowIconGap

@Composable
fun appearanceSwitchColors(): SwitchColors {
    val scheme = MaterialTheme.colorScheme
    val checkedThumb = scheme.onPrimary
    val checkedTrack = scheme.primary
    val uncheckedThumb = scheme.outline
    val uncheckedTrack = scheme.surfaceContainerHighest
    val uncheckedBorder = scheme.outline
    // Disabled colors match enabled colors: the card/row alpha fades a disabled
    // switch once, so the switch must not apply its own disabled alpha on top.
    return SwitchDefaults.colors(
        checkedThumbColor = checkedThumb,
        checkedTrackColor = checkedTrack,
        checkedBorderColor = checkedTrack,
        checkedIconColor = MaterialTheme.colorScheme.primaryContainer,
        uncheckedThumbColor = uncheckedThumb,
        uncheckedTrackColor = uncheckedTrack,
        uncheckedBorderColor = uncheckedBorder,
        uncheckedIconColor = uncheckedTrack,
        disabledCheckedThumbColor = checkedThumb,
        disabledCheckedTrackColor = checkedTrack,
        disabledCheckedBorderColor = checkedTrack,
        disabledCheckedIconColor = MaterialTheme.colorScheme.primaryContainer,
        disabledUncheckedThumbColor = uncheckedThumb,
        disabledUncheckedTrackColor = uncheckedTrack,
        disabledUncheckedBorderColor = uncheckedBorder,
        disabledUncheckedIconColor = uncheckedTrack,
    )
}

/** Plain circular loading for settings surfaces, centered when [centered]. */
@Composable
fun SettingsCircularLoading(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    centered: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary,
    status: String? = null,
) {
    val indicator: @Composable () -> Unit = {
        CircularProgressIndicator(
            modifier = Modifier
                .size(size)
                .then(
                    if (status != null) {
                        Modifier.semantics { contentDescription = status }
                    } else {
                        Modifier
                    },
                ),
            color = color,
            strokeWidth = 3.dp,
        )
    }
    if (centered) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { indicator() }
    } else {
        Box(modifier, contentAlignment = Alignment.Center) { indicator() }
    }
}

/**
 * Settings list stagger (Aplikasi-HD animation rules): cards and section
 * headers inside a settings page morph in one after another on a spring,
 * rising 28dp and growing from 96%. Alpha is never touched, so every item
 * stays opaque for the whole entrance; the old lazy-list fade-in started
 * each item transparent over the page background, which flashed on page
 * open and again on back when the revealed page recomposed. Only items
 * first composed within the page-entry window stagger, so scrolling a
 * long page and opening a dialog later never replay it. The caller marks
 * each page key once it has been shown and passes animateEntrance=false
 * after that, so a page revealed by back composes at rest instead of
 * staggering again. Animations off composes every item at rest. Pages
 * outside a scope (chat, profile, folders sheets) are untouched.
 */
class SettingsStaggerState(val animateEntrance: Boolean) {
    var nextIndex: Int = 0
    val startNanos: Long = System.nanoTime()
}

val LocalSettingsStagger = compositionLocalOf<SettingsStaggerState?> { null }

@Composable
fun SettingsStaggerScope(
    animateEntrance: Boolean = true,
    content: @Composable () -> Unit,
) {
    // Captured on first composition: the caller marks the page shown
    // right after this entry, and that must not cancel the running
    // stagger of the page that is entering now.
    val state = remember { SettingsStaggerState(animateEntrance) }
    CompositionLocalProvider(LocalSettingsStagger provides state) { content() }
}

@Composable
fun Modifier.settingsStagger(): Modifier {
    val scope = LocalSettingsStagger.current ?: return this
    val animations = animationsEnabled()
    val index = remember(scope) { scope.nextIndex++ }
    val animate = remember(scope) {
        scope.animateEntrance && animations &&
            (System.nanoTime() - scope.startNanos) / 1_000_000L < 700L
    }
    if (!animate) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(scope) {
        // 30ms steps for the first screenful; delay plus the spring
        // settle stays inside the 50-600ms budget.
        delay(if (index in 0..7) index * 30L else 0L)
        progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f))
    }
    return graphicsLayer {
        val value = progress.value
        translationY = (1f - value) * 28.dp.toPx()
        val scale = 0.96f + 0.04f * value
        scaleX = scale
        scaleY = scale
    }
}

/** The one settings card chrome. Every group in settings is this, and nothing else. */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    position: ItemPosition = ItemPosition.STANDALONE,
    selected: Boolean? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = when (position) {
        ItemPosition.TOP -> RoundedCornerShape(
            topStart = SettingsGroupCorner,
            topEnd = SettingsGroupCorner,
        )

        ItemPosition.MIDDLE -> RoundedCornerShape(0.dp)

        ItemPosition.BOTTOM -> RoundedCornerShape(
            bottomStart = SettingsGroupCorner,
            bottomEnd = SettingsGroupCorner,
        )

        ItemPosition.STANDALONE -> RoundedCornerShape(SettingsGroupCorner)
    }
    val container by appAnimateColorAsState(
        targetValue = if (selected == true) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = ControlMotion.effects(),
        label = "settingsCardContainer",
    )
    val contentColor = if (selected == true) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // Press morph: a tappable card springs to 98% while pressed and back
    // on release, inside Settings only. SettingsCard is also used on
    // profile and folders surfaces, where no stagger scope is provided
    // and the card must behave exactly as before. Animations off snaps
    // through ControlMotion.
    val inSettings = LocalSettingsStagger.current != null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by appAnimateFloatAsState(
        targetValue = if (inSettings && pressed && enabled &&
            (onClick != null || onLongClick != null)
        ) {
            0.98f
        } else {
            1f
        },
        animationSpec = ControlMotion.morph(),
        label = "settingsCardPress",
    )
    Surface(
        color = container,
        contentColor = contentColor,
        shape = shape,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .settingsStagger()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .controlSelectedScale(selected == true, selectedScale = 1.015f)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .then(
                when {
                    onLongClick != null && enabled -> {
                        Modifier.combinedClickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick,
                            onLongClickLabel = onLongClickLabel,
                        )
                    }

                    onClick != null && enabled -> {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = onClick,
                        )
                    }

                    else -> {
                        Modifier
                    }
                },
            )
            .then(
                if (selected != null) {
                    Modifier.semantics {
                        this.selected = selected
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Column {
                if (selected != true && (position == ItemPosition.MIDDLE || position == ItemPosition.BOTTOM)) {
                    Box(
                        modifier = Modifier
                            .padding(start = DividerInset)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            ),
                    )
                }
                content()
            }
        }
    }
}

/** A row inside a [SettingsCard]. Carries no surface of its own. */
@Composable
fun SettingsCardRow(
    icon: ImageVector,
    title: String,
    iconColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleContent: @Composable (() -> Unit)? = null,
    iconTint: Color? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
    toggle: Boolean? = null,
    onToggle: ((Boolean) -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    sharedKey: String? = null,
) {
    // A switch row is toggled by the whole row, not just the switch: tapping the title has to work.
    val interaction = when {
        toggle != null && onToggle != null -> {
            Modifier.toggleable(
                value = toggle,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onToggle,
            )
        }

        onClick != null -> {
            Modifier.clickable(enabled = enabled, onClick = onClick)
        }

        else -> {
            Modifier
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .then(interaction)
            .padding(horizontal = RowHorizontalPadding, vertical = RowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else {
            Box(
                modifier = Modifier
                    .size(RowIconSize)
                    .background(color = iconColor.copy(alpha = 0.16f), shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = iconTint ?: iconColor,
                )
            }
        }
        Spacer(Modifier.width(RowIconGap))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                // Tile title morphs into the subpage top-bar title. The key is
                // fixed per call site, so the modifier is never added or
                // removed while a transition is running.
                modifier = if (sharedKey != null) {
                    Modifier.navSharedBounds(sharedKey, crossFade = false)
                } else {
                    Modifier
                },
            )
            if (subtitleContent != null) {
                subtitleContent()
            } else if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(8.dp))
            trailingContent()
        } else if (toggle != null) {
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Switch(
                checked = toggle,
                onCheckedChange = null,
                enabled = enabled,
                colors = appearanceSwitchColors(),
                thumbContent = if (toggle) {
                    {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(
                                androidx.compose.material3.SwitchDefaults.IconSize,
                            ),
                        )
                    }
                } else {
                    null
                },
            )
        } else if (selected != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppAnimatedVisibility(
                    visible = selected,
                    enter = fadeIn(ControlMotion.effects()) +
                        scaleIn(ControlMotion.morph(), initialScale = 0.6f),
                    exit = fadeOut(ControlMotion.effects()) +
                        scaleOut(ControlMotion.exit(), targetScale = 0.6f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    subtitleContent: @Composable (() -> Unit)? = null,
    iconColor: Color,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    position: ItemPosition = ItemPosition.STANDALONE,
    onClick: (() -> Unit)?,
    enabled: Boolean = true,
    selected: Boolean? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    sharedKey: String? = null,
) {
    SettingsCard(
        modifier = modifier,
        position = position,
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
    ) {
        SettingsCardRow(
            icon = icon,
            iconColor = iconColor,
            title = title,
            subtitle = subtitle,
            subtitleContent = subtitleContent,
            titleColor = titleColor,
            // The card alpha above fades a disabled tile once; the row must not fade again.
            enabled = true,
            selected = selected,
            trailingContent = trailingContent,
            leadingContent = leadingContent,
            sharedKey = sharedKey,
        )
    }
}
