package id.vern.zetagram.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.components.ControlMorphContent
import id.vern.zetagram.core.ui.components.ItemPosition
import id.vern.zetagram.core.ui.components.SettingsCard
import id.vern.zetagram.core.ui.components.SettingsCardRow
import id.vern.zetagram.core.ui.menu.AppMenuGroup
import id.vern.zetagram.core.ui.menu.AppMenuItem
import id.vern.zetagram.core.ui.menu.AppMenuPopup
import id.vern.zetagram.core.ui.menu.AppMenuSurface

/**
 * Secondary action for settings dialogs and rows: pill shape, 48dp minimum
 * height, optional content color (for example error for destructive actions).
 */
@Composable
internal fun SettingsSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(percent = 50),
        colors = if (contentColor != null) {
            ButtonDefaults.textButtonColors(contentColor = contentColor)
        } else {
            ButtonDefaults.textButtonColors()
        },
        content = content,
    )
}

/**
 * Switch colors for settings rows. Disabled colors match enabled colors: the
 * card/row alpha fades a disabled switch once, so the switch must not apply
 * its own disabled alpha on top.
 */
@Composable
internal fun settingsSwitchColors(): SwitchColors {
    val scheme = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = scheme.onPrimary,
        checkedTrackColor = scheme.primary,
        checkedBorderColor = scheme.primary,
        checkedIconColor = scheme.primaryContainer,
        uncheckedThumbColor = scheme.outline,
        uncheckedTrackColor = scheme.surfaceContainerHighest,
        uncheckedBorderColor = scheme.outline,
        uncheckedIconColor = scheme.surfaceContainerHighest,
        disabledCheckedThumbColor = scheme.onPrimary,
        disabledCheckedTrackColor = scheme.primary,
        disabledCheckedBorderColor = scheme.primary,
        disabledCheckedIconColor = scheme.primaryContainer,
        disabledUncheckedThumbColor = scheme.outline,
        disabledUncheckedTrackColor = scheme.surfaceContainerHighest,
        disabledUncheckedBorderColor = scheme.outline,
        disabledUncheckedIconColor = scheme.surfaceContainerHighest,
    )
}

/**
 * One-row dropdown for a single-choice option with several values: the row
 * shows the chosen value, tapping it opens a menu. Options are never a
 * permanent list on the settings page.
 */
@Composable
internal fun SettingsDropdownCardRow(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsCardRow(
        icon = icon,
        iconColor = iconColor,
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        enabled = enabled,
        onClick = if (enabled) ({ expanded = true }) else null,
        trailingContent = {
            Box {
                DropdownValueLabel(options.getOrNull(selectedIndex).orEmpty())
                DropdownOptionsMenu(
                    expanded = expanded,
                    options = options,
                    selectedIndex = selectedIndex,
                    onDismiss = { expanded = false },
                    onSelect = {
                        expanded = false
                        onSelect(it)
                    },
                )
            }
        },
    )
}

/** [SettingsDropdownCardRow] as its own grouped card, for lazy-list pages. */
@Composable
internal fun SettingsDropdownTile(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    position: ItemPosition = ItemPosition.STANDALONE,
) {
    SettingsCard(modifier = modifier, position = position, enabled = enabled) {
        SettingsDropdownCardRow(
            icon = icon,
            iconColor = iconColor,
            title = title,
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            subtitle = subtitle,
            enabled = enabled,
        )
    }
}

/** Dropdown row without the settings icon tile, for dialogs and editor sheets. */
@Composable
internal fun SettingsDropdownPlainRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled) { expanded = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            DropdownValueLabel(options.getOrNull(selectedIndex).orEmpty())
        }
        DropdownOptionsMenu(
            expanded = expanded,
            options = options,
            selectedIndex = selectedIndex,
            onDismiss = { expanded = false },
            onSelect = {
                expanded = false
                onSelect(it)
            },
        )
    }
}

@Composable
private fun DropdownValueLabel(value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The chosen value morphs (scale and size on springs) when the
        // selection changes instead of swapping in one frame. Animations
        // off snaps through the shared control-motion gate.
        ControlMorphContent(state = value, label = "settingsDropdownValue") { chosen ->
            Text(
                text = chosen,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
        }
        Icon(
            Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun DropdownOptionsMenu(
    expanded: Boolean,
    options: List<String>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AppMenuPopup(
        expanded = expanded,
        onDismiss = onDismiss,
        alignToAnchorEnd = true,
    ) {
        AppMenuSurface(
            modifier = Modifier.heightIn(max = 360.dp),
            scrollState = rememberScrollState(),
        ) {
            AppMenuGroup {
                options.forEachIndexed { index, label ->
                    AppMenuItem(
                        text = label,
                        selected = index == selectedIndex,
                        trailing = if (index == selectedIndex) {
                            {
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSelect(index) },
                    )
                }
            }
        }
    }
}
