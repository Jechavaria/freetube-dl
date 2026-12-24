package com.local.dl.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Punto único de entrada para la UI. Decide el motor:
 *  - NewPipe (nativo, rápido) para sitios soportados.
 *  - yt-dlp de reserva para el resto o si NewPipe falla.
 */
object Extractor {

    fun getInfo(context: Context, url: String): MediaInfo {
        // Threads: yt-dlp no lo soporta -> extractor propio (OG vía crawler-UA).
        if (ThreadsEngine.supports(url)) return ThreadsEngine.getInfo(context, url)
        return try {
            if (NewPipeEngine.supports(url)) NewPipeEngine.getInfo(url)
            else YtdlpEngine.getInfoNeutral(context, url)
        } catch (e: Exception) {
            // NewPipe no pudo (sitio raro, cambio de YouTube…) -> yt-dlp universal.
            YtdlpEngine.getInfoNeutral(context, url)
        }
    }

    /** Descarga y devuelve el fichero producido (aún sin publicar). */
    suspend fun download(
        context: Context, info: MediaInfo, fmt: MediaFormat, destDir: File,
        outFormat: String?, processId: String, onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (info.native && fmt.url != null) {
            NewPipeEngine.download(context, info, fmt, destDir, onProgress) // muxea en Main si hace falta
        } else {
            val audioOnly = fmt.isAudioOnly
            val mergeAudio = fmt.isVideo && !fmt.hasAudio
            YtdlpEngine.download(
                context, info.webpageUrl, destDir,
                fmt.formatId.ifBlank { null }, audioOnly, mergeAudio, outFormat, processId,
            ) { p, _, _ -> onProgress(p / 100f) }
            destDir.listFiles()
                ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".tmp") }
                ?.maxByOrNull { it.lastModified() }
                ?: throw IllegalStateException("no se encontró el archivo descargado")
        }
    }
}
