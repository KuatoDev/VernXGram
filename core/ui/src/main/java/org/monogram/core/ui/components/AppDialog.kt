package org.monogram.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import org.monogram.core.ui.theme.LocalAppearanceTokens
import org.monogram.core.ui.theme.applyWindowBlurBehind
import org.monogram.core.ui.theme.appearanceElevation

@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val tokens = LocalAppearanceTokens.current
    val shape = RoundedCornerShape(tokens.floatingCornerRadius)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            Box {
                FrostedDialogBlur()
                confirmButton()
            }
        },
        modifier = modifier
            .appearanceGroupBorder(
                tokens,
                ItemPosition.STANDALONE,
                cornerRadius = tokens.floatingCornerRadius,
            )
            .appearanceElevation(tokens, shape),
        dismissButton = dismissButton,
        title = title,
        text = text,
        shape = shape,
        containerColor = tokens.floatingColor(MaterialTheme.colorScheme.surfaceContainerHigh),
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = if (tokens.isMaterial) 6.dp else 0.dp,
        properties = properties,
    )
}

/**
 * Glass backdrop blur through the dialog window on API 31+. Below API 31 there is
 * no blur and [org.monogram.core.ui.theme.AppearanceTokens.floatingColor] keeps
 * the container near-opaque instead.
 */
@Composable
private fun FrostedDialogBlur() {
    val tokens = LocalAppearanceTokens.current
    val view = LocalView.current
    SideEffect {
        var current: android.view.View? = view
        var window: android.view.Window? = null
        while (current != null && window == null) {
            window = (current as? DialogWindowProvider)?.window
            current = current.parent as? android.view.View
        }
        applyWindowBlurBehind(window, tokens.frostedBlurSupported)
    }
}

/**
 * Secondary action with the mode surface and border, always pill shaped. Material
 * keeps the plain text button; a lone caller passes fillMaxWidth in [modifier].
 */
@Composable
fun AppearanceSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = LocalAppearanceTokens.current
    val sized = modifier.heightIn(min = 48.dp)
    if (tokens.isMaterial) {
        TextButton(
            onClick = onClick,
            modifier = sized,
            enabled = enabled,
            shape = RoundedCornerShape(percent = 50),
            colors = if (contentColor != null) {
                ButtonDefaults.textButtonColors(contentColor = contentColor)
            } else {
                ButtonDefaults.textButtonColors()
            },
            content = content,
        )
    } else {
        val container = tokens.floatingColor(MaterialTheme.colorScheme.surfaceContainerHigh)
        val resolvedContentColor = contentColor ?: MaterialTheme.colorScheme.onSurface
        Button(
            onClick = onClick,
            modifier = sized,
            enabled = enabled,
            shape = RoundedCornerShape(percent = 50),
            colors = ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = resolvedContentColor,
                disabledContainerColor = container.copy(alpha = container.alpha * 0.38f),
                disabledContentColor = resolvedContentColor.copy(alpha = 0.38f),
            ),
            border = if (tokens.borderWidth > 0.dp) {
                BorderStroke(
                    tokens.borderWidth,
                    tokens.borderColor.copy(
                        alpha = tokens.borderColor.alpha * if (enabled) 1f else 0.38f,
                    ),
                )
            } else {
                null
            },
            elevation = null,
            content = content,
        )
    }
}
