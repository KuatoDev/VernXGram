package org.monogram.core.ui.theme

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * A Telegram Android theme (`.attheme`) converted to Monogram color tokens.
 * [colors] keeps the raw ARGB values by their Telegram key so the theme can
 * be persisted and re-applied without the original file.
 */
data class ImportedTheme(
    val name: String,
    val colors: Map<String, Int>,
) {
    val dark: Boolean
        get() = colors[KEY_BACKGROUND]?.let { Color(it).luminance() < 0.5f } ?: false

    fun encode(): String = buildString {
        append(name.replace('\n', ' '))
        colors.entries.sortedBy { it.key }.forEach { (key, value) ->
            append('\n').append(key).append('=').append(value)
        }
    }

    companion object {
        const val KEY_BACKGROUND = "windowBackgroundWhite"

        fun decode(raw: String?): ImportedTheme? {
            if (raw.isNullOrBlank()) return null
            val lines = raw.lineSequence().iterator()
            if (!lines.hasNext()) return null
            val name = lines.next().trim()
            val colors = mutableMapOf<String, Int>()
            while (lines.hasNext()) {
                val line = lines.next()
                val separator = line.indexOf('=')
                if (separator <= 0) continue
                val value = line.substring(separator + 1).trim().toIntOrNull() ?: continue
                colors[line.substring(0, separator).trim()] = value
            }
            if (name.isEmpty() || KEY_BACKGROUND !in colors) return null
            return ImportedTheme(name, colors)
        }
    }
}

/**
 * Parses `.attheme` text: one `key=value` per line, where the value is a
 * signed decimal ARGB int as written by Telegram Android, or `#RRGGBB` /
 * `#AARRGGBB` as written by some theme editors. Wallpaper entries and
 * unknown keys are kept raw but do not affect conversion. Returns null when
 * the text carries no usable background color, so callers fail loudly
 * instead of applying a half theme.
 */
fun parseTelegramTheme(name: String, text: String): ImportedTheme? {
    val colors = mutableMapOf<String, Int>()
    text.lineSequence().forEach { rawLine ->
        val line = rawLine.trim().removePrefix("\uFEFF")
        if (line.isEmpty() || line.startsWith("//") || line.startsWith("#") && '=' !in line) {
            return@forEach
        }
        val separator = line.indexOf('=')
        if (separator <= 0) return@forEach
        val key = line.substring(0, separator).trim()
        if (key.isEmpty() || key.any { it.isWhitespace() }) return@forEach
        val value = parseThemeColor(line.substring(separator + 1).trim()) ?: return@forEach
        colors[key] = value
    }
    if (ImportedTheme.KEY_BACKGROUND !in colors) return null
    val cleanName = name.substringBeforeLast('.').trim().ifEmpty { "Telegram" }
    return ImportedTheme(cleanName, colors)
}

private fun parseThemeColor(raw: String): Int? {
    if (raw.startsWith("#")) {
        val hex = raw.removePrefix("#")
        val parsed = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            6 -> (0xFF000000L or parsed).toInt()
            8 -> parsed.toInt()
            else -> null
        }
    }
    return raw.toLongOrNull()?.takeIf { it in Int.MIN_VALUE.toLong()..0xFFFFFFFFL }?.toInt()
}

/** Reads and parses a theme file picked by the user; null means not a theme. */
suspend fun importTelegramTheme(context: Context, uri: Uri): ImportedTheme? =
    withContext(Dispatchers.IO) {
        try {
            val name = displayName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(MAX_THEME_BYTES + 1)
                var total = 0
                while (total < buffer.size) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer, total, buffer.size - total)
                    if (count < 0) break
                    total += count
                }
                if (total > MAX_THEME_BYTES) return@withContext null
                buffer.copyOf(total)
            } ?: return@withContext null
            parseTelegramTheme(name, bytes.toString(Charsets.UTF_8))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

private const val MAX_THEME_BYTES = 1024 * 1024

private fun displayName(context: Context, uri: Uri): String {
    val queried = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
    return queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "Telegram"
}

internal fun ColorScheme.withTelegramTheme(theme: ImportedTheme): ColorScheme {
    fun color(vararg keys: String): Color? =
        keys.firstNotNullOfOrNull { theme.colors[it] }?.let { Color(it).copy(alpha = 1f) }

    val background = color(ImportedTheme.KEY_BACKGROUND) ?: return this
    val onBackground = color("windowBackgroundWhiteBlackText")
        ?: readableOn(background)
    val primary = color("actionBarDefault", "chats_actionBackground", "windowBackgroundWhiteBlueText")
        ?: this.primary
    val onPrimary = color("actionBarDefaultTitle") ?: readableOn(primary)
    val gray = color("windowBackgroundGray")
    val containerBase = gray ?: lerp(background, onBackground, 0.06f)
    val outBubble = color("chat_outBubble")
    val inBubble = color("chat_inBubble")
    val secondary = color("chats_unreadCounter", "windowBackgroundWhiteBlueText") ?: primary
    val tertiary = color("windowBackgroundWhiteBlueText", "chats_nameMessage_threeLines")
        ?: secondary
    val error = color("windowBackgroundWhiteRedText", "chat_RedRegular") ?: this.error
    val divider = color("divider", "windowBackgroundWhiteGrayText3")
    return copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = outBubble ?: lerp(primary, background, 0.75f),
        onPrimaryContainer = color("chat_messageTextOut") ?: readableOn(outBubble ?: background),
        secondary = secondary,
        onSecondary = readableOn(secondary),
        secondaryContainer = inBubble ?: containerBase,
        onSecondaryContainer = color("chat_messageTextIn") ?: onBackground,
        tertiary = tertiary,
        onTertiary = readableOn(tertiary),
        tertiaryContainer = lerp(tertiary, background, 0.8f),
        onTertiaryContainer = onBackground,
        error = error,
        onError = readableOn(error),
        background = background,
        onBackground = onBackground,
        surface = background,
        onSurface = onBackground,
        surfaceVariant = containerBase,
        onSurfaceVariant = color(
            "windowBackgroundWhiteGrayText2",
            "windowBackgroundWhiteGrayText",
            "chats_message",
        ) ?: lerp(onBackground, background, 0.35f),
        surfaceTint = primary,
        inverseSurface = onBackground,
        inverseOnSurface = background,
        inversePrimary = color("actionBarDefault") ?: primary,
        outline = divider ?: lerp(onBackground, background, 0.55f),
        outlineVariant = divider ?: lerp(onBackground, background, 0.8f),
        surfaceContainerLowest = lerp(background, if (theme.dark) Color.Black else Color.White, 0.4f),
        surfaceContainerLow = lerp(background, containerBase, 0.5f),
        surfaceContainer = containerBase,
        surfaceContainerHigh = lerp(containerBase, onBackground, 0.06f),
        surfaceContainerHighest = lerp(containerBase, onBackground, 0.12f),
    )
}

private fun readableOn(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF111111) else Color.White
