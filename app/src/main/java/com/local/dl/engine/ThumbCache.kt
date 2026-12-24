package com.local.dl.engine

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Guarda la **portada real de la fuente** (la miniatura que trae YouTube/IG/etc.)
 * de cada descarga, en la carpeta privada de la app, para que el historial pueda
 * mostrarla sea audio o vídeo — incluso cuando el archivo no tiene fotograma
 * aprovechable (audios) o Coil no sabe leerlo (algunos .webm).
 *
 * La clave es el nombre del archivo publicado (DISPLAY_NAME en MediaStore), que
 * es el mismo que ve el historial, así que guardar y leer casan sin ambigüedad.
 */
object ThumbCache {

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, "thumbs").apply { mkdirs() }

    private fun key(displayName: String): String {
        val base = displayName.substringBeforeLast('.')      // sin extensión
        val digest = MessageDigest.getInstance("SHA-1").digest(base.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Ruta del archivo de portada para [displayName] (exista o no). */
    fun file(ctx: Context, displayName: String): File =
        File(dir(ctx), key(displayName) + ".jpg")

    /**
     * Descarga [thumbUrl] y la guarda como portada de [displayName].
     * Silencioso: si no hay URL o falla la red, el historial usa su reserva.
     */
    fun fetch(ctx: Context, displayName: String, thumbUrl: String?) {
        if (thumbUrl.isNullOrBlank()) return
        val out = file(ctx, displayName)
        if (out.exists() && out.length() > 0) return
        val tmp = File(out.parentFile, out.name + ".tmp")
        try {
            val req = okhttp3.Request.Builder().url(thumbUrl)
                .header("User-Agent", NpDownloader.USER_AGENT).build()
            NewPipeEngine.http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val body = resp.body ?: return
                tmp.outputStream().use { body.byteStream().copyTo(it) }
            }
            if (tmp.length() > 0) { tmp.renameTo(out) } else tmp.delete()
        } catch (_: Exception) {
            tmp.delete()
        }
    }

    /** Borra la portada de [displayName] (al eliminar la descarga). */
    fun remove(ctx: Context, displayName: String) {
        runCatching { file(ctx, displayName).delete() }
    }
}
