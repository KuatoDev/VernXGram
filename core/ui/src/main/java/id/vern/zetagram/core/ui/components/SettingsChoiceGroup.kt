@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package id.vern.zetagram.core.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val SettingsChoicePadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
private val SettingsChoiceIconSize = 18.dp
private val SettingsChoiceIconSpacing = 6.dp

data class SettingsChoice(
    val label: String,
    val icon: ImageVector? = null,
)

@Composable
fun SettingsChoiceGroup(
    options: List<SettingsChoice>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .selectableGroup(),
        // Buttons stay spaced apart, never touching.
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val shapes =
                ToggleButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight)
            val selected = index == selectedIndex
            ToggleButton(
                checked = selected,
                onCheckedChange = { onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .height(ButtonDefaults.MediumContainerHeight)
                    .controlSelectedScale(selected)
                    .animateContentSize(ControlMotion.size())
                    .semantics { role = Role.RadioButton },
                shapes = shapes,
                contentPadding = SettingsChoicePadding,
            ) {
                val leading = if (selected) Icons.Outlined.Check else option.icon
                ControlMorphContent(state = leading, label = "settingsChoiceIcon") { icon ->
                    if (icon != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(SettingsChoiceIconSize),
                            )
                            Spacer(Modifier.size(SettingsChoiceIconSpacing))
                        }
                    }
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}
