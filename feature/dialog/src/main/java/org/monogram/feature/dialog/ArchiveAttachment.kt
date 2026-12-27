package org.monogram.feature.dialog

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class ArchiveSource(
    val name: String,
    val file: File,
)

internal fun archiveFileName(now: Date): String =
    "archive-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(now) + ".zip"

internal fun archiveEntryName(rawName: String, used: MutableSet<String>): String {
    val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        .takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "file"
    if (used.add(base)) return base
    val dot = base.lastIndexOf('.')
    val stem = if (dot > 0) base.substring(0, dot) else base
    val extension = if (dot > 0) base.substring(dot) else ""
    var index = 2
    while (true) {
        val candidate = "$stem ($index)$extension"
        if (used.add(candidate)) return candidate
        index++
    }
}

/**
 * Writes [sources] into a real .zip under [directory] and returns it, or null when
 * nothing usable was selected or the archive cannot be written within the size cap.
 * The file keeps the `attach-` prefix so the existing send path releases it after
 * the upload copy is retained.
 */
internal suspend fun createArchiveZip(
    directory: File,
    archiveName: String,
    sources: List<ArchiveSource>,
): File? {
    val usable = sources.filter { it.file.isFile && it.file.length() > 0L }
    if (usable.isEmpty()) return null
    if (usable.sumOf { it.file.length() } > 4L * 1024 * 1024 * 1024) return null
    val destination = File(directory, "attach-${System.nanoTime()}-$archiveName")
    val used = mutableSetOf<String>()
    try {
        ZipOutputStream(BufferedOutputStream(destination.outputStream())).use { zip ->
            val buffer = ByteArray(64 * 1024)
            for (source in usable) {
                currentCoroutineContext().ensureActive()
                val entry = ZipEntry(archiveEntryName(source.name, used))
                entry.time = source.file.lastModified()
                zip.putNextEntry(entry)
                source.file.inputStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        zip.write(buffer, 0, count)
                    }
                }
                zip.closeEntry()
            }
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        destination.delete()
        throw cancelled
    } catch (_: IOException) {
        destination.delete()
        return null
    }
    if (!destination.isFile || destination.length() <= 0L) {
        destination.delete()
        return null
    }
    return destination
}
