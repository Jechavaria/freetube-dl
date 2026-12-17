package com.local.dl.engine

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

data class DownloadItem(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mime: String,
    val isVideo: Boolean
)

/**
 * Publica un archivo descargado (en la carpeta privada de la app) a la
 * colección pública correspondiente (Movies / Music) para que aparezca
 * en la Galería. Scoped storage, sin permisos de almacenamiento.
 */
object MediaStoreUtil {

    private val AUDIO_EXT = setOf("m4a", "mp3", "opus", "aac", "ogg", "flac", "wav")

    fun publish(context: Context, file: File): Uri? {
        val isAudio = file.extension.lowercase() in AUDIO_EXT
        val resolver = context.contentResolver
        val collection = if (isAudio)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val relDir = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(file.extension))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/FreeTubeDL")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        file.delete()
        return uri
    }

    /** Guarda en la galería un estado (imagen/vídeo) desde un InputStream. */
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/FreeTubeDL")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(uri)?.use { out -> input.use { it.copyTo(out) } }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }

    /** Lista lo descargado por la app (carpeta FreeTubeDL en Movies y Music). */
    fun listDownloads(context: Context): List<DownloadItem> {
        val items = ArrayList<DownloadItem>()
        queryInto(context, MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), true, items)
        queryInto(context, MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), false, items)
        return items
    }

    private fun queryInto(context: Context, collection: Uri, isVideo: Boolean, out: MutableList<DownloadItem>) {
        val proj = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val (sel, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?" to arrayOf("%FreeTubeDL%")
        else
            MediaStore.MediaColumns.DATA + " LIKE ?" to arrayOf("%/FreeTubeDL/%")
        val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"

        context.contentResolver.query(collection, proj, sel, args, sort)?.use { c ->
            val idC = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val mimeC = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            while (c.moveToNext()) {
                val id = c.getLong(idC)
                out.add(
                    DownloadItem(
                        uri = ContentUris.withAppendedId(collection, id),
                        name = c.getString(nameC) ?: "(archivo)",
                        size = c.getLong(sizeC),
                        mime = c.getString(mimeC) ?: if (isVideo) "video/*" else "audio/*",
                        isVideo = isVideo
                    )
                )
            }
        }
    }

    private fun mimeOf(ext: String): String = when (ext.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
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
