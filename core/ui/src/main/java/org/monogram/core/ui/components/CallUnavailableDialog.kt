package org.monogram.core.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.monogram.core.ui.R

/**
 * Shown from the voice/video call entry points. Monogram has no call stack yet,
 * so tapping call must say so plainly instead of doing nothing; no microphone
 * or camera permission is requested because no call can start.
 */
@Composable
fun CallUnavailableDialog(
    video: Boolean,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (video) R.string.call_video_call else R.string.call_voice_call
                )
            )
        },
        text = {
            Text(
                text = stringResource(
                    if (video) R.string.call_unavailable_body_video
                    else R.string.call_unavailable_body_voice
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.call_unavailable_close))
            }
        },
    )
}
