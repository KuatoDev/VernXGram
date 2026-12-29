package id.vern.zetagram.core.ui

import androidx.compose.ui.graphics.Color

object FolderTagPalette {
    val colors: List<Color> = listOf(
        Color(0xFF5B8DEF),
        Color(0xFF4FB286),
        Color(0xFFE8A13A),
        Color(0xFFE05B5B),
        Color(0xFF9B6DD6),
        Color(0xFF3FA7C4),
        Color(0xFFD65BA8),
    )

    fun color(index: Int?): Color = colors[(index ?: 0).mod(colors.size)]
}
