package id.vern.zetagram.core.common

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.edit
import java.io.File

/**
 * Applies the Save to gallery and Download folder settings to real media:
 * a completed incoming download is copied into the gallery (MediaStore,
 * Pictures/Movies under Zetagram) and/or into the user-picked SAF tree,
 * and media sent from this device is copied into the gallery. Each media
 * key is exported once per destination; a failed copy stays unmarked so a
 * later download retries it. All calls block on IO.
 */
object MediaExport {
    private const val PREFS = "media_export"
    private const val KEY_EXPORTED = "exported"
    private const val MAX_EXPORTED = 4_000
    private const val ALBUM = "Zetagram"

    @Volatile
    private var appContext: Context? = null

    private val lock = Any()

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    /** Incoming full download finished (or was already cached): apply both settings. */
    fun exportDownloaded(
        key: String,
        file: File,
        mediaKind: String?,
        fileName: String?,
    ) {
        val context = appContext ?: return
        if (!file.isFile || file.length() <= 0L) return
        val settings = AccountLocalSettings.state.value
        val name = displayName(key, mediaKind, fileName)
        val mime = mimeFor(name, mediaKind)
        if (settings.saveToGallery && isGalleryKind(mediaKind)) {
            exportOnce(context, "gallery:$key") {
                saveToGallery(context, file, mime, name)
            }
        }
        val folder = settings.downloadFolder
        if (folder.isNotBlank() && isDownloadKind(mediaKind)) {
            exportOnce(context, "folder:${folder.hashCode()}:$key") {
                copyToTree(context, folder, file, mime, name)
            }
        }
    }

    /** Media sent from this device: gallery copy only, never the download folder. */
    fun exportSent(
        file: File,
        kind: String,
        fileName: String?,
        mimeType: String?,
    ) {
        val context = appContext ?: return
        if (!file.isFile || file.length() <= 0L) return
        if (!AccountLocalSettings.state.value.saveToGallery) return
        if (!isGalleryKind(kind)) return
        val name = displayName(file.name, kind, fileName)
        val mime = mimeType?.takeIf { it.isNotBlank() } ?: mimeFor(name, kind)
        val dedup = "sent:${file.absolutePath}:${file.length()}:${file.lastModified()}"
        exportOnce(context, dedup) {
            saveToGallery(context, file, mime, name)
        }
    }

    private fun exportOnce(
        context: Context,
        dedupKey: String,
        copy: () -> Boolean,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        synchronized(lock) {
            val exported = prefs.getStringSet(KEY_EXPORTED, emptySet()).orEmpty()
            if (dedupKey in exported) return
            // Mark before copying so concurrent downloads of the same media
            // cannot produce two gallery/folder copies.
            mark(prefs, exported + dedupKey)
        }
        val done = runCatching { copy() }.getOrDefault(false)
        if (!done) {
            synchronized(lock) {
                val exported = prefs.getStringSet(KEY_EXPORTED, emptySet()).orEmpty()
                mark(prefs, exported - dedupKey)
            }
            AppLog.warn("media_export", "FAILED export $dedupKey")
        }
    }

    private fun mark(
        prefs: SharedPreferences,
        exported: Set<String>,
    ) {
        val bounded =
            if (exported.size > MAX_EXPORTED) {
                exported.drop(exported.size - MAX_EXPORTED / 2).toSet()
            } else {
                exported
            }
        prefs.edit { putStringSet(KEY_EXPORTED, bounded) }
    }

    private fun saveToGallery(
        context: Context,
        file: File,
        mime: String,
        displayName: String,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return saveToLegacyGallery(context, file, mime, displayName)
        }
        val isVideo = mime.startsWith("video/")
        val collection =
            if (isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES}/$ALBUM",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return false
        val written =
            runCatching {
                resolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                } != null
            }.getOrDefault(false)
        if (!written) {
            runCatching { resolver.delete(uri, null, null) }
            return false
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        return resolver.update(uri, values, null, null) > 0
    }

    // Pre-Q has no scoped-storage insert: the copy writes the public album
    // directly under WRITE_EXTERNAL_STORAGE (declared maxSdkVersion 28).
    // Without the runtime grant the write fails and is reported honestly.
    private fun saveToLegacyGallery(
        context: Context,
        file: File,
        mime: String,
        displayName: String,
    ): Boolean {
        @Suppress("DEPRECATION")
        val root = Environment.getExternalStoragePublicDirectory(
            if (mime.startsWith("video/")) {
                Environment.DIRECTORY_MOVIES
            } else {
                Environment.DIRECTORY_PICTURES
            },
        )
        val dir = File(root, ALBUM)
        if (!dir.isDirectory && !dir.mkdirs()) return false
        val destination = File(dir, displayName)
        val written =
            runCatching {
                file.inputStream().use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                }
                true
            }.getOrDefault(false)
        if (!written) {
            runCatching { destination.delete() }
            return false
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(destination.absolutePath),
            arrayOf(mime),
            null,
        )
        return true
    }

    private fun copyToTree(
        context: Context,
        treeUriString: String,
        file: File,
        mime: String,
        displayName: String,
    ): Boolean {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        val resolver = context.contentResolver
        val parentDocumentId =
            runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return false
        val parentUri =
            DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocumentId)
        val created =
            runCatching {
                DocumentsContract.createDocument(resolver, parentUri, mime, displayName)
            }.getOrNull() ?: return false
        val written = runCatching {
            resolver.openOutputStream(created, "wt")?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            } != null
        }.getOrDefault(false)
        if (!written) {
            // Never leave the empty document createDocument made behind.
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
        }
        return written
    }

    private fun isGalleryKind(mediaKind: String?): Boolean =
        mediaKind == "photo" || mediaKind == "video" || mediaKind == "gif"

    private fun isDownloadKind(mediaKind: String?): Boolean =
        isGalleryKind(mediaKind) || mediaKind == "document" || mediaKind == "audio" ||
            mediaKind == "voice" || mediaKind == "video_note"

    private fun displayName(
        key: String,
        mediaKind: String?,
        fileName: String?,
    ): String {
        val raw = fileName?.trim().orEmpty()
        val safe =
            raw.replace(Regex("[/\\\\]"), "_").takeIf { it.isNotBlank() }
                ?: "Zetagram_${key.hashCode().toUInt().toString(16)}"
        return if (safe.contains('.')) safe else "$safe.${extensionFor(mediaKind)}"
    }

    private fun extensionFor(mediaKind: String?): String =
        when (mediaKind) {
            "video", "gif", "video_note" -> "mp4"
            "voice" -> "ogg"
            "audio" -> "mp3"
            "document" -> "bin"
            else -> "jpg"
        }

    private fun mimeFor(
        displayName: String,
        mediaKind: String?,
    ): String {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.let { return it }
        return when (mediaKind) {
            "video", "gif", "video_note" -> "video/mp4"
            "voice" -> "audio/ogg"
            "audio" -> "audio/mpeg"
            "document" -> "application/octet-stream"
            else -> "image/jpeg"
        }
    }
}
