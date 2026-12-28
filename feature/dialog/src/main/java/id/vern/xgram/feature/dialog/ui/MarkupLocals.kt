package id.vern.xgram.feature.dialog.ui

import androidx.compose.runtime.staticCompositionLocalOf
import id.vern.xgram.core.markup.KotlinMarkupParser
import id.vern.xgram.core.markup.MarkupParser

internal val LocalMarkupParser = staticCompositionLocalOf<MarkupParser> { KotlinMarkupParser() }
