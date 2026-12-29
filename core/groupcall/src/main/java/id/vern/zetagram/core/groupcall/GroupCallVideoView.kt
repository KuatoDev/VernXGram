package id.vern.zetagram.core.groupcall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

/** Renders one group-call video track (local preview or remote media). */
@Composable
fun GroupCallVideoView(
    attach: (SurfaceViewRenderer) -> Unit,
    detach: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rendererRef = remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                rendererRef.value = this
                attach(this)
            }
        },
        modifier = modifier,
    )
    DisposableEffect(Unit) {
        onDispose {
            detach()
            rendererRef.value?.release()
            rendererRef.value = null
        }
    }
}
