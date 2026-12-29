package id.vern.zetagram.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class DialogMotionState(
    val progress: Animatable<Float, AnimationVector1D>,
    val requestDismiss: () -> Unit,
)

@Composable
internal fun rememberDialogMotion(onDismissRequest: () -> Unit): DialogMotionState {
    val progress = remember { Animatable(0f) }
    val enterSpec = rememberUpdatedState(ControlMotion.enter<Float>())
    val exitSpec = rememberUpdatedState(ControlMotion.exit<Float>())
    val dismissRequest = rememberUpdatedState(onDismissRequest)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { progress.animateTo(1f, enterSpec.value) }
    val requestDismiss = remember(scope, progress) {
        {
            if (!closing) {
                closing = true
                scope.launch {
                    progress.animateTo(0f, exitSpec.value)
                    dismissRequest.value()
                    delay(64)
                    closing = false
                    progress.animateTo(1f, enterSpec.value)
                }
            }
        }
    }
    return remember(progress, requestDismiss) {
        DialogMotionState(progress, requestDismiss)
    }
}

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
    val motion = rememberDialogMotion(onDismissRequest)
    // Full-screen backdrop behind the wrap-content dialog window, so the
    // blur stays visible around the card on every device.
    AppDialogBackdropPopup(
        progress = { motion.progress.value },
        onClick = if (properties.dismissOnClickOutside) motion.requestDismiss else null,
    )
    AlertDialog(
        onDismissRequest = motion.requestDismiss,
        confirmButton = {
            RegisterDialogWindow()
            confirmButton()
        },
        modifier = modifier.graphicsLayer {
            val progress = motion.progress.value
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
