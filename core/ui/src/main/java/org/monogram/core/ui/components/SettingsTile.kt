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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val SettingsGroupCorner: Dp = 24.dp
val SettingsGroupGap: Dp = 8.dp
private val RowIconSize = 40.dp
private val RowHorizontalPadding = 16.dp
private val RowVerticalPadding = 12.dp
private val RowIconGap = 16.dp
private val DividerInset = RowHorizontalPadding + RowIconSize + RowIconGap

/**
 * Accent border around a selected grouped segment. The whole perimeter is drawn,
 * including the join edge, so selection reads as tint plus border.
 */
private fun Modifier.selectedGroupBorder(position: ItemPosition, color: Color): Modifier =
    drawWithContent {
        drawContent()
        val width = 1.5.dp.toPx()
        val top = position == ItemPosition.TOP || position == ItemPosition.STANDALONE
        val bottom = position == ItemPosition.BOTTOM || position == ItemPosition.STANDALONE
        drawSegmentedStroke(
            color = color,
            width = width,
            inset = width / 2f,
            topRadius = if (top) SettingsGroupCorner.toPx() else 0f,
            bottomRadius = if (bottom) SettingsGroupCorner.toPx() else 0f,
            drawTop = true,
            drawBottom = true,
        )
    }

/** Full-perimeter stroke inside the bounds, with separate top/bottom corner radii. */
private fun DrawScope.drawSegmentedStroke(
    color: Color,
    width: Float,
    inset: Float,
    topRadius: Float,
    bottomRadius: Float,
    drawTop: Boolean = true,
    drawBottom: Boolean = true,
) {
    val topR = topRadius.coerceAtMost(size.height / 2f)
    val bottomR = bottomRadius.coerceAtMost(size.height / 2f)
    if (drawTop) {
        drawLine(color, Offset(topR, inset), Offset(size.width - topR, inset), width)
        if (topR > width / 2f) {
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(topR * 2f - width, topR * 2f - width),
                style = Stroke(width),
            )
            drawArc(
                color = color,
                startAngle = 270f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(size.width - topR * 2f + inset, inset),
                size = Size(topR * 2f - width, topR * 2f - width),
                style = Stroke(width),
            )
        }
    }
    if (drawBottom) {
        drawLine(
            color,
            Offset(bottomR, size.height - inset),
            Offset(size.width - bottomR, size.height - inset),
            width,
        )
        if (bottomR > width / 2f) {
            drawArc(
                color = color,
                startAngle = 90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(inset, size.height - bottomR * 2f + inset),
                size = Size(bottomR * 2f - width, bottomR * 2f - width),
                style = Stroke(width),
            )
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(
                    size.width - bottomR * 2f + inset,
                    size.height - bottomR * 2f + inset,
                ),
                size = Size(bottomR * 2f - width, bottomR * 2f - width),
                style = Stroke(width),
            )
        }
    }
    drawLine(
        color,
        Offset(inset, if (drawTop) topR else 0f),
        Offset(inset, size.height - if (drawBottom) bottomR else 0f),
        width,
    )
    drawLine(
        color,
        Offset(size.width - inset, if (drawTop) topR else 0f),
        Offset(size.width - inset, size.height - if (drawBottom) bottomR else 0f),
        width,
    )
}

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

/** The one settings card chrome. Every group in settings is this, and nothing else. */
@Composable
fun SettingsCard(
    modifier: Modifier = Modifier,
    position: ItemPosition = ItemPosition.STANDALONE,
    selected: Boolean? = null,
    // Only the Settings account row opts out of the accent border; its
    // selected state is the Material 3 secondaryContainer indicator alone.
    // Every other selected card keeps the border exactly as before.
    showSelectedBorder: Boolean = true,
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
    val container by animateColorAsState(
        targetValue = if (selected == true) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(durationMillis = 200),
        label = "settingsCardContainer",
    )
    val contentColor = if (selected == true) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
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
            .then(
                if (selected == true && showSelectedBorder) {
                    Modifier.selectedGroupBorder(
                        position,
                        MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Modifier
                },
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
                tint = MaterialTheme.colorScheme.primary,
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
    showSelectedBorder: Boolean = true,
    leadingContent: @Composable (() -> Unit)? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
) {
    SettingsCard(
        position = position,
        selected = selected,
        showSelectedBorder = showSelectedBorder,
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
