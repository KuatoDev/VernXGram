package id.vern.zetagram.feature.dialog

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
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
 * Writes every entry of [sources] into a real .zip under [directory] on the IO
 * dispatcher and returns it, or null when any source is missing or empty, or the
 * archive cannot be written within the size cap. A partial archive is never
 * returned as success. The file keeps the `attach-` prefix so the existing send
 * path releases it after the upload copy is retained.
 */
internal suspend fun createArchiveZip(
    directory: File,
    archiveName: String,
    sources: List<ArchiveSource>,
): File? = withContext(Dispatchers.IO) {
    if (sources.isEmpty() || sources.any { !it.file.isFile || it.file.length() <= 0L }) {
        return@withContext null
    }
    if (sources.sumOf { it.file.length() } > 4L * 1024 * 1024 * 1024) return@withContext null
    val destination = File(directory, "attach-${System.nanoTime()}-$archiveName")
    val used = mutableSetOf<String>()
    try {
        ZipOutputStream(BufferedOutputStream(destination.outputStream())).use { zip ->
            val buffer = ByteArray(64 * 1024)
            for (source in sources) {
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
        return@withContext null
    }
    if (!destination.isFile || destination.length() <= 0L) {
        destination.delete()
        return@withContext null
    }
    destination
}
