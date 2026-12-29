package id.vern.xgram.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Material Design 3 alert dialog with the app container color. */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
) {
    val entry = remember { Animatable(0f) }
    val enterSpec = ControlMotion.enter<Float>()
    LaunchedEffect(Unit) { entry.animateTo(1f, enterSpec) }
    // Full-screen backdrop behind the wrap-content dialog window, so the
    // blur stays visible around the card on the fallback path too.
    AppDialogBackdropPopup(
        progress = { entry.value },
        onClick = if (properties.dismissOnClickOutside) onDismissRequest else null,
    )
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            ClearDialogWindowDim()
            confirmButton()
        },
        modifier = modifier.graphicsLayer {
            val progress = entry.value
            alpha = progress.coerceIn(0f, 1f)
            val scale = 0.92f + 0.08f * progress
            scaleX = scale
            scaleY = scale
        },
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = 6.dp,
        properties = properties,
    )
}

/**
 * Secondary action: pill shaped, at least 48.dp tall. A lone caller passes
 * fillMaxWidth in [modifier]; side-by-side callers keep spacing between them.
 */
@Composable
fun AppearanceSecondaryButton(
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
