package org.monogram.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.monogram.core.ui.AppearanceMode
import org.monogram.core.ui.theme.AppearanceTokens
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.appearanceBorder
import org.monogram.core.ui.theme.appearanceElevation
import org.monogram.core.ui.theme.drawSegmentedStroke

val SettingsGroupCorner: Dp = 24.dp
val SettingsGroupGap: Dp = 8.dp
private val RowIconSize = 40.dp
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val RowIconGap = 16.dp
private val DividerInset = RowHorizontalPadding + RowIconSize + RowIconGap

fun settingsGroupShape(tokens: AppearanceTokens, position: ItemPosition): RoundedCornerShape =
    when (position) {
        ItemPosition.TOP -> RoundedCornerShape(
            topStart = tokens.cardCornerRadius,
            topEnd = tokens.cardCornerRadius,
        )

        ItemPosition.MIDDLE -> RoundedCornerShape(0.dp)

        ItemPosition.BOTTOM -> RoundedCornerShape(
            bottomStart = tokens.cardCornerRadius,
            bottomEnd = tokens.cardCornerRadius,
        )

        ItemPosition.STANDALONE -> RoundedCornerShape(tokens.cardCornerRadius)
    }

/**
 * Outer edge only for a grouped segment, so stacked segments never double the border
 * at the join. [ItemPosition.TOP] also serves a bottom sheet: top and side edges.
 */
fun Modifier.appearanceGroupBorder(
    tokens: AppearanceTokens,
    position: ItemPosition,
    cornerRadius: Dp = tokens.cardCornerRadius,
    selected: Boolean = false,
): Modifier {
    val width = if (selected) tokens.selectedBorderWidth else tokens.borderWidth
    if (width <= 0.dp) return this
    val color = if (selected) tokens.accent else tokens.borderColor
    return drawWithContent {
        drawContent()
        val stroke = width.toPx()
        val top = position == ItemPosition.TOP || position == ItemPosition.STANDALONE
        val bottom = position == ItemPosition.BOTTOM || position == ItemPosition.STANDALONE
        // A selected segment carries the accent border around its whole perimeter,
        // including the join edge; unselected segments draw only the outer edge.
        drawSegmentedStroke(
            color = color,
            width = stroke,
            inset = stroke / 2f,
            topRadius = if (top) cornerRadius.toPx() else 0f,
            bottomRadius = if (bottom) cornerRadius.toPx() else 0f,
            drawTop = top || selected,
            drawBottom = bottom || selected,
        )
    }
}

@Composable
fun appearanceSwitchColors(): SwitchColors {
    val tokens = LocalAppearanceTokens.current
    val checkedThumb = if (tokens.isMaterial) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        tokens.onAccent
    }
    val checkedTrack = tokens.accent
    val uncheckedThumb = if (tokens.isMaterial) {
        MaterialTheme.colorScheme.outline
    } else {
        tokens.onSurfaceVariant
    }
    val uncheckedTrack = if (tokens.isMaterial) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        tokens.surfaceContainerHigh
    }
    val uncheckedBorder = when {
        tokens.borderWidth > 0.dp -> tokens.borderColor
        tokens.isMaterial -> MaterialTheme.colorScheme.outline
        else -> tokens.onSurfaceVariant.copy(alpha = 0.5f)
    }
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
    val tokens = LocalAppearanceTokens.current
    val shape = settingsGroupShape(tokens, position)
    val baseContainer = when (tokens.mode) {
        AppearanceMode.Neumorphism -> tokens.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val container by animateColorAsState(
        targetValue = if (selected == true) {
            tokens.selectedContainer(baseContainer)
        } else {
            baseContainer
        },
        animationSpec = tween(durationMillis = 200),
        label = "settingsCardContainer",
    )
    val contentColor = MaterialTheme.colorScheme.onSurface
    Surface(
        color = container,
        contentColor = contentColor,
        shape = shape,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .appearanceGroupBorder(tokens, position, selected = selected == true)
            .appearanceElevation(
                tokens,
                shape,
                topEdge = position == ItemPosition.TOP ||
                    position == ItemPosition.STANDALONE,
                bottomEdge = position == ItemPosition.BOTTOM ||
                    position == ItemPosition.STANDALONE,
                topCornerRadius = tokens.cardCornerRadius,
                bottomCornerRadius = tokens.cardCornerRadius,
            )
            .then(
                when {
                    onLongClick != null && enabled -> {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClick = onLongClick,
                            onLongClickLabel = onLongClickLabel,
                        )
                    }

                    onClick != null && enabled -> {
                        Modifier.clickable(onClick = onClick)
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
                                if (tokens.borderWidth > 0.dp) {
                                    tokens.borderColor.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                },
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
    iconTint: Color? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
    toggle: Boolean? = null,
    onToggle: ((Boolean) -> Unit)? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    val tokens = LocalAppearanceTokens.current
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
                    .background(color = iconColor.copy(alpha = 0.16f), shape = CircleShape)
                    .appearanceBorder(tokens, CircleShape),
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
            )
            if (subtitle != null) {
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
            )
        } else if (selected != null) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = tokens.accent,
                modifier = Modifier
                    .size(20.dp)
                    .alpha(if (selected) 1f else 0f),
            )
        }
    }
}

@Composable
fun SettingsTile(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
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
) {
    SettingsCard(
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
            titleColor = titleColor,
            // The card alpha above fades a disabled tile once; the row must not fade again.
            enabled = true,
            selected = selected,
            trailingContent = trailingContent,
            leadingContent = leadingContent,
        )
    }
}
