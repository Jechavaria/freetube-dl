package com.local.dl.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

enum class MediaKind { VIDEO, AUDIO, IMAGE }

data class DownloadItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mime: String,
    val kind: MediaKind,
    val dateAdded: Long = 0L,
) {
    val isVideo get() = kind == MediaKind.VIDEO
    val isImage get() = kind == MediaKind.IMAGE
}

/**
 * Publica un archivo descargado (en la carpeta privada de la app) a la
 * colección pública correspondiente (Movies / Music / Pictures) para que
 * aparezca en la Galería. Scoped storage, sin permisos de almacenamiento.
 */
object MediaStoreUtil {

    private val AUDIO_EXT = setOf("m4a", "mp3", "opus", "aac", "ogg", "flac", "wav")

    /**
     * [isAudio] lo decide quien descarga (sabe si el formato era solo-audio), no
     * la extensión: el audio de YouTube llega a menudo como Opus en .webm, y
     * clasificarlo por extensión lo mandaba a Movies/ como vídeo. Si no se sabe
     * (null), se cae a la extensión como último recurso.
     */
    fun publish(context: Context, file: File, isAudio: Boolean? = null): Uri? {
        val isAudio = isAudio ?: (file.extension.lowercase() in AUDIO_EXT)
        val resolver = context.contentResolver
        val collection = if (isAudio)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val relDir = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(file.extension, isAudio))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/FreeTubeDL")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        // Si Android rechaza el registro (almacenamiento lleno, MediaStore
        // deshabilitado…), borramos el temporal igualmente para no dejar basura
        // en la carpeta privada, y devolvemos null para que el llamante avise.
        val uri = resolver.insert(collection, values)
        if (uri == null) { file.delete(); return null }
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        file.delete()
        return uri
    }

    /** Guarda en la galería un estado/foto/vídeo desde un InputStream. */
    fun saveStatus(context: Context, displayName: String, isVideo: Boolean, input: java.io.InputStream): Uri? {
        val resolver = context.contentResolver
        val collection = if (isVideo)
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
        val ext = displayName.substringAfterLast('.', "")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(ext))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/FreeTubeDL")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> input.use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri
    }

    /** Lista lo descargado por la app (carpeta FreeTubeDL en Movies, Music y Pictures). */
    fun listDownloads(context: Context): List<DownloadItem> {
        val items = ArrayList<DownloadItem>()
        queryInto(context, MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), MediaKind.VIDEO, items)
        queryInto(context, MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), MediaKind.AUDIO, items)
        queryInto(context, MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), MediaKind.IMAGE, items)
        // Cada tipo vive en una colección distinta; fusiono y ordeno por fecha
        // para que el historial salga realmente "lo más reciente primero".
        return items.sortedByDescending { it.dateAdded }
    }

    private fun queryInto(context: Context, collection: Uri, kind: MediaKind, out: MutableList<DownloadItem>) {
        val proj = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val sel = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?"
        val args = arrayOf("%FreeTubeDL%")
        val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"

        context.contentResolver.query(collection, proj, sel, args, sort)?.use { c ->
            val idC = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val dateC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val fallbackMime = when (kind) {
                MediaKind.VIDEO -> "video/*"; MediaKind.AUDIO -> "audio/*"; MediaKind.IMAGE -> "image/*"
            }
            while (c.moveToNext()) {
                val id = c.getLong(idC)
                out.add(
                    DownloadItem(
                        uri = ContentUris.withAppendedId(collection, id),
                        name = c.getString(nameC) ?: "(archivo)",
                        size = c.getLong(sizeC),
                        mime = c.getString(mimeC) ?: fallbackMime,
                        kind = kind,
                        dateAdded = c.getLong(dateC)
                    )
                )
            }
        }
    }

    private fun mimeOf(ext: String, isAudio: Boolean = false): String = when (ext.lowercase()) {
        "mp4", "m4v" -> if (isAudio) "audio/mp4" else "video/mp4"
        "webm" -> if (isAudio) "audio/webm" else "video/webm"
        "mkv" -> "video/x-matroska"
        "m4a", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }
}
