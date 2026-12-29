package id.vern.zetagram.core.ui.components

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.ui.GeneratedWallpaperStyle

class GeneratedChatWallpaperTest {
    @Test fun gradientFollowsSchemeColors() {
        val warm = lightColorScheme(primary = Color(0xFFB3261E), primaryContainer = Color(0xFFF9DEDC))
        val cool = lightColorScheme(primary = Color(0xFF0061A4), primaryContainer = Color(0xFFD1E4FF))

        val warmColors = generatedWallpaperColors(warm, GeneratedWallpaperStyle.Gradient)
        val coolColors = generatedWallpaperColors(cool, GeneratedWallpaperStyle.Gradient)

        assertEquals(4, warmColors.size)
        assertNotEquals(warmColors, coolColors)
        // First stop blends container toward primary: redder for the warm scheme.
        assertTrue(warmColors[0].red > warmColors[0].blue)
        assertTrue(coolColors[0].blue > coolColors[0].red)
    }

    @Test fun glowUsesPrimarySecondaryTertiary() {
        val scheme = darkColorScheme()
        assertEquals(
            listOf(scheme.primary, scheme.secondary, scheme.tertiary),
            generatedWallpaperColors(scheme, GeneratedWallpaperStyle.Glow),
        )
    }

    @Test fun patternStaysNearSurface() {
        val scheme = lightColorScheme()
        val colors = generatedWallpaperColors(scheme, GeneratedWallpaperStyle.Pattern)
        assertEquals(2, colors.size)
        colors.forEach { color ->
            // Tinted surface, never a saturated fill behind message bubbles.
            assertTrue(color.red > 0.75f && color.green > 0.75f && color.blue > 0.75f)
        }
    }

    @Test fun inkIsTranslucentInBothThemes() {
        for (scheme in listOf(lightColorScheme(), darkColorScheme())) {
            for (style in GeneratedWallpaperStyle.entries) {
                val ink = generatedWallpaperInk(scheme, style)
                assertTrue("$style", ink.alpha in 0.05f..0.2f)
            }
        }
    }
}
