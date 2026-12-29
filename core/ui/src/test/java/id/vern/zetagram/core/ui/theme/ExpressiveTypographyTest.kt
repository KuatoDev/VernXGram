package id.vern.zetagram.core.ui.theme

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import id.vern.zetagram.core.ui.AppearanceSettings

class ExpressiveTypographyTest {
    @Test fun axesClampAndSnapToSteps() {
        assertEquals(-200, AppearanceSettings.parseFontWeightDelta(-999))
        assertEquals(200, AppearanceSettings.parseFontWeightDelta(999))
        assertEquals(50, AppearanceSettings.parseFontWeightDelta(60))
        assertEquals(75, AppearanceSettings.parseFontWidth(0))
        assertEquals(125, AppearanceSettings.parseFontWidth(999))
        assertEquals(110, AppearanceSettings.parseFontWidth(112))
        assertEquals(0, AppearanceSettings.parseFontRoundness(-5))
        assertEquals(100, AppearanceSettings.parseFontRoundness(999))
        assertEquals(40, AppearanceSettings.parseFontRoundness(44))
    }

    @Test fun defaultAxesKeepBaseTypography() {
        assertSame(Typography, expressiveTypography(0, 100, 0))
    }

    @Test fun weightDeltaShiftsEveryStyleAndClamps() {
        val shifted = expressiveTypography(100, 100, 0)
        assertNotSame(Typography, shifted)
        assertEquals(
            FontWeight((Typography.bodyLarge.fontWeight!!.weight + 100).coerceAtMost(900)),
            shifted.bodyLarge.fontWeight,
        )
        assertEquals(
            FontWeight((Typography.titleMediumEmphasized.fontWeight!!.weight + 100).coerceAtMost(900)),
            shifted.titleMediumEmphasized.fontWeight,
        )
        val maxed = expressiveTypography(200, 125, 100)
        assertEquals(FontWeight(800), maxed.headlineMedium.fontWeight)
    }
}
