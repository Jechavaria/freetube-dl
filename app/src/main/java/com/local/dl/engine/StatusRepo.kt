package com.local.dl.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import androidx.documentfile.provider.DocumentFile

/**
 * Acceso a los Estados de WhatsApp por SAF (sin permisos peligrosos).
 * El usuario autoriza una vez la carpeta `.Statuses`; guardamos el permiso.
 */
object StatusRepo {

    private const val PREFS = "status"
    private const val KEY = "tree_uri"

    data class StatusItem(val uri: Uri, val name: String, val isVideo: Boolean, val modified: Long)

    fun savedTree(context: Context): Uri? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.let(Uri::parse)

    fun hasAccess(context: Context): Boolean {
        val uri = savedTree(context) ?: return false
        return context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    }

    fun saveTree(context: Context, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, uri.toString()) }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY) }
    }

    /** URI inicial para que el selector abra ya en la carpeta de estados. */
    fun initialTreeUri(): Uri = DocumentsContract.buildDocumentUri(
        "com.android.externalstorage.documents",
        "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
    )

    fun list(context: Context): List<StatusItem> {
        val tree = savedTree(context) ?: return emptyList()
        val dir = DocumentFile.fromTreeUri(context, tree) ?: return emptyList()
        return dir.listFiles().mapNotNull { f ->
            if (!f.isFile) return@mapNotNull null
            val name = f.name ?: return@mapNotNull null
            val lower = name.lowercase()
            val isVideo = lower.endsWith(".mp4")
            val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".webp")
            if ((!isVideo && !isImage) || f.length() <= 0L) return@mapNotNull null
            StatusItem(f.uri, name, isVideo, f.lastModified())
        }.sortedByDescending { it.modified }
    }

    /** Copia el estado a la galería (Pictures/Movies → FreeTubeDL). */
    fun save(context: Context, item: StatusItem): Uri? {
        val input = context.contentResolver.openInputStream(item.uri) ?: return null
        return MediaStoreUtil.saveStatus(context, item.name, item.isVideo, input)
    }
}
