package id.vern.zetagram.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperModeTest {
    @Test fun newInstallUsesMonogram() {
        assertEquals(WallpaperMode.Monogram, restoreWallpaperMode(null, null))
    }

    @Test fun legacyImageIsPreserved() {
        assertEquals(WallpaperMode.Image, restoreWallpaperMode(null, "/wallpaper.jpg"))
    }

    @Test fun noWallpaperSurvivesRestore() {
        assertEquals(WallpaperMode.None, restoreWallpaperMode("None", null))
    }

    @Test fun missingImageFallsBackToDefault() {
        assertEquals(WallpaperMode.Monogram, restoreWallpaperMode("Image", null))
    }

    @Test fun generatedModeSurvivesRestoreWithoutImage() {
        assertEquals(WallpaperMode.Generated, restoreWallpaperMode("Generated", null))
    }

    @Test fun generatedStyleRestoresAndDefaultsToGradient() {
        assertEquals(
            GeneratedWallpaperStyle.Glow,
            restoreGeneratedWallpaperStyle("Glow"),
        )
        assertEquals(
            GeneratedWallpaperStyle.Pattern,
            restoreGeneratedWallpaperStyle("Pattern"),
        )
        assertEquals(
            GeneratedWallpaperStyle.Gradient,
            restoreGeneratedWallpaperStyle("unknown"),
        )
        assertEquals(
            GeneratedWallpaperStyle.Gradient,
            restoreGeneratedWallpaperStyle(null),
        )
    }
}
