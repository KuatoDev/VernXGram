package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import id.vern.zetagram.core.ui.menu.AppDropdownMenu

data class SettingsDropdownOption<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val iconColor: Color? = null,
)

/** Material 3 dropdown menu for a single-choice settings preference. */
@Composable
fun <T> SettingsDropdownMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    options: List<SettingsDropdownOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    AppDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        options.forEach { option ->
            DropdownMenuItem(
                text = { Text(option.label) },
                leadingIcon = option.icon?.let { icon ->
                    { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) }
                },
                trailingIcon = if (option.value == selected) {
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
                onClick = {
                    onSelect(option.value)
                    onDismiss()
                },
            )
        }
    }
}

/**
 * One settings row showing the selected value; tapping it opens a dropdown
 * with every option instead of listing them permanently.
 */
@Composable
fun <T> SettingsDropdownTile(
    options: List<SettingsDropdownOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    position: ItemPosition = ItemPosition.STANDALONE,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.value == selected } ?: options.first()
    SettingsTile(
        icon = current.icon ?: Icons.Outlined.KeyboardArrowDown,
        title = current.label,
        subtitle = subtitle,
        iconColor = current.iconColor ?: MaterialTheme.colorScheme.primary,
        position = position,
        enabled = enabled,
        onClick = if (enabled) ({ expanded = true }) else null,
        trailingContent = {
            Box {
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SettingsDropdownMenu(
                    expanded = expanded,
                    onDismiss = { expanded = false },
                    options = options,
                    selected = selected,
                    onSelect = onSelect,
                )
            }
        },
    )
}
