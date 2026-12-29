package id.vern.zetagram.feature.dialog.ui

import androidx.compose.runtime.staticCompositionLocalOf
import id.vern.zetagram.core.markup.KotlinMarkupParser
import id.vern.zetagram.core.markup.MarkupParser

internal val LocalMarkupParser = staticCompositionLocalOf<MarkupParser> { KotlinMarkupParser() }
