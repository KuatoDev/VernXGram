package id.vern.zetagram.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.File
import id.vern.zetagram.core.ui.GeneratedWallpaperStyle
import id.vern.zetagram.core.ui.WallpaperMode
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import id.vern.zetagram.core.ui.AppCrossfade
import id.vern.zetagram.core.ui.appAnimateFloatAsState

@Composable
fun ChatWallpaper(
    path: String?,
    dim: Float,
    mode: WallpaperMode,
    modifier: Modifier = Modifier,
    generatedStyle: GeneratedWallpaperStyle = GeneratedWallpaperStyle.Gradient,
) {
    // Inside the chat morph window the wallpaper is already at its final
    // state: no crossfade or dim sweep alongside the avatar/title morph.
    val morphWindow = navMorphWindowActive()
    val dimming by appAnimateFloatAsState(
        dim.coerceIn(0f, 0.8f),
        animationSpec = if (morphWindow) snap() else spring(),
        label = "wallpaper-dim",
    )
    Box(modifier.background(MaterialTheme.colorScheme.surface)) {
        AppCrossfade(
            targetState = Triple(mode, path, generatedStyle),
            animationSpec = if (morphWindow) snap() else tween(220),
            label = "wallpaper",
        ) { (visibleMode, visiblePath, visibleStyle) ->
            if (visibleMode == WallpaperMode.Monogram) MonogramWallpaper(Modifier.fillMaxSize())
            if (visibleMode == WallpaperMode.Generated) {
                GeneratedChatWallpaper(visibleStyle, Modifier.fillMaxSize())
            }
            if (visibleMode == WallpaperMode.Image && visiblePath != null) {
                AsyncImage(model = File(visiblePath), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dimming)))
            }
        }
    }
}
