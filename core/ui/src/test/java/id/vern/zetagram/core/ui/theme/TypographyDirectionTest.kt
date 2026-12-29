package id.vern.zetagram.core.ui.theme

import androidx.compose.ui.text.style.TextDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class TypographyDirectionTest {
    @Test
    fun everyStyleFollowsContentDirection() {
        val styles = listOf(
            Typography.displayLarge,
            Typography.displayMedium,
            Typography.displaySmall,
            Typography.headlineLarge,
            Typography.headlineMedium,
            Typography.headlineSmall,
            Typography.titleLarge,
            Typography.titleMedium,
            Typography.titleSmall,
            Typography.bodyLarge,
            Typography.bodyMedium,
            Typography.bodySmall,
            Typography.labelLarge,
            Typography.labelMedium,
            Typography.labelSmall,
        )
        styles.forEach { style ->
            assertEquals(TextDirection.Content, style.textDirection)
        }
    }

    @Test
    fun customStylesKeepTheirMetrics() {
        assertEquals(28f, Typography.headlineMedium.fontSize.value, 0f)
        assertEquals(16f, Typography.bodyLarge.fontSize.value, 0f)
        assertEquals(14f, Typography.labelLarge.fontSize.value, 0f)
    }
}
