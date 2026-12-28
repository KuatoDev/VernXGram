package org.monogram.feature.settings.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
