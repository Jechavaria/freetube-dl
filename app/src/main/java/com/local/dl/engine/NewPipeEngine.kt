package com.local.dl.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.schabi.newpipe.extractor.MediaFormat as NpFormat

/**
 * Motor nativo (NewPipeExtractor). Extracción instantánea en Java —sin arrancar
 * Python— y con enlaces directos. Descarga por HTTP y, para vídeo-solo, muxea
 * vídeo+audio a MP4 con Media3 Transformer (sin ffmpeg, sin transcodear AVC/AAC).
 *
 * Nativo = AVC(mp4)+AAC: rápido y compatible. Para el resto (otros sitios,
 * conversiones raras) queda yt-dlp de reserva vía [Extractor].
 */
object NewPipeEngine {

    @Volatile private var inited = false

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true).followSslRedirects(true)
            .build()
    }

    @Synchronized private fun ensureInit() {
        if (inited) return
        NewPipe.init(NpDownloader(http))
        inited = true
    }

    fun supports(url: String): Boolean = try {
        ensureInit(); NewPipe.getServiceByUrl(url) != null
    } catch (e: Exception) { false }

    /** Extrae metadatos + formatos. Lanza si el sitio no está soportado. */
    fun getInfo(url: String): MediaInfo {
        ensureInit()
        val si = StreamInfo.getInfo(url)
        val dur = si.duration
        val thumb = si.thumbnails.maxByOrNull { it.height }?.url
        val fmts = ArrayList<MediaFormat>()
        var idx = 0

        fun sizeOf(itagLen: Long, bitrateKbps: Int): Long =
            if (itagLen > 0) itagLen
            else if (dur > 0 && bitrateKbps > 0) dur * bitrateKbps * 1000L / 8 else 0L

        // Progresivo (ya trae audio) — preferimos los mp4 (AVC).
        for (v in si.videoStreams) {
            if (v.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !v.isUrl) continue
            val il = runCatching { v.itagItem }.getOrNull()
            fmts += MediaFormat(
                formatId = "p${idx++}", ext = v.format?.suffix ?: "mp4",
                height = if (v.height > 0) v.height else parseRes(v.resolution),
                width = v.width, fps = v.fps,
                vcodec = v.codec ?: "avc", acodec = "aac",
                size = sizeOf(il?.contentLength ?: 0L, v.bitrate / 1000),
                url = v.content, note = v.resolution,
            )
        }
        // Vídeo-solo: solo MP4 (AVC) para muxear a mp4 sin transcodear.
        for (v in si.videoOnlyStreams) {
            if (v.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !v.isUrl) continue
            if (v.format != NpFormat.MPEG_4) continue
            val il = runCatching { v.itagItem }.getOrNull()
            fmts += MediaFormat(
                formatId = "vo${idx++}", ext = "mp4",
                height = if (v.height > 0) v.height else parseRes(v.resolution),
                width = v.width, fps = v.fps,
                vcodec = v.codec ?: "avc", acodec = "none",
                size = sizeOf(il?.contentLength ?: 0L, v.bitrate / 1000),
                url = v.content, note = v.resolution,
            )
        }
        // Audio. Prefiere la pista ORIGINAL del vídeo: YouTube ahora incluye
        // doblajes automáticos (DUBBED) a otros idiomas y, sin esto, una descarga
        // podía salir con el audio en otro idioma. Respaldo: si no hay ninguna
        // marcada como original (vídeo raro o mal etiquetado) usamos todas, para
        // no quedarnos sin audio (evita "sin formato" y que falle el merge).
        val usableAudios = si.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
        val audioPool = usableAudios.filter { isOriginalTrack(it) }.ifEmpty { usableAudios }
        for (a in audioPool) {
            val abr = if (a.averageBitrate > 0) a.averageBitrate else a.bitrate / 1000
            val il = runCatching { a.itagItem }.getOrNull()
            fmts += MediaFormat(
                formatId = "a${idx++}", ext = a.format?.suffix ?: "m4a",
                abr = abr, vcodec = "none", acodec = a.codec ?: "aac",
                size = sizeOf(il?.contentLength ?: 0L, abr),
                url = a.content, note = "${abr}k",
            )
        }

        // Mejor audio m4a (AAC) para el merge a mp4 (del mismo pool original-preferente).
        val bestA = audioPool
            .sortedWith(
                compareByDescending<AudioStream> { it.format == NpFormat.M4A }
                    .thenByDescending { if (it.averageBitrate > 0) it.averageBitrate else it.bitrate }
            ).firstOrNull()

        return MediaInfo(
            title = si.name, thumbnail = thumb, webpageUrl = url, durationSec = dur,
            formats = fmts, native = true,
            mergeAudioUrl = bestA?.content, mergeAudioExt = bestA?.format?.suffix ?: "m4a",
        )
    }

    /** Descarga nativa. Devuelve el fichero producido (sin publicar aún). */
    suspend fun download(
        context: Context, info: MediaInfo, fmt: MediaFormat, destDir: File,
        onProgress: (Float) -> Unit,
    ): File {
        val base = sanitize(info.title ?: "video")
        return when {
            fmt.isAudioOnly -> {
                val out = unique(destDir, base, fmt.ext.ifBlank { "m4a" })
                httpGet(fmt.url!!, out) { onProgress(it) }
                out
            }
            fmt.isVideo && fmt.hasAudio -> {
                val out = unique(destDir, base, fmt.ext.ifBlank { "mp4" })
                httpGet(fmt.url!!, out) { onProgress(it) }
                out
            }
            else -> { // vídeo-solo -> bajar vídeo + audio y muxear
                val audioUrl = info.mergeAudioUrl
                    ?: throw IOException("no hay pista de audio para mezclar")
                // Sufijo único: dos descargas con el MISMO título a la vez no se pisan.
                val tag = System.nanoTime()
                val vTmp = File(destDir, "$base.$tag.v.tmp")
                val aTmp = File(destDir, "$base.$tag.a.tmp")
                try {
                    httpGet(fmt.url!!, vTmp) { onProgress(it * 0.6f) }
                    httpGet(audioUrl, aTmp) { onProgress(0.6f + it * 0.3f) }
                    val out = unique(destDir, base, "mp4")
                    onProgress(0.92f)
                    mux(context, vTmp, aTmp, out)
                    onProgress(1f)
                    out
                } finally {
                    vTmp.delete(); aTmp.delete()
                }
            }
        }
    }

    /* ---------------- helpers ---------------- */

    private fun parseRes(res: String?): Int =
        res?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0

    /** La pista original del vídeo (no un doblaje). Null = vídeo con un solo
     *  audio: se acepta como original. */
    private fun isOriginalTrack(a: AudioStream): Boolean {
        val t = runCatching { a.audioTrackType }.getOrNull()
        return t == null || t == AudioTrackType.ORIGINAL
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120).ifBlank { "video" }

    private fun unique(dir: File, base: String, ext: String): File {
        var f = File(dir, "$base.$ext")
        var n = 1
        while (f.exists()) { f = File(dir, "$base ($n).$ext"); n++ }
        return f
    }

    private fun httpGet(url: String, out: File, onProgress: (Float) -> Unit) {
        val req = okhttp3.Request.Builder().url(url)
            .header("User-Agent", NpDownloader.USER_AGENT).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} al descargar")
            val body = resp.body ?: throw IOException("respuesta vacía")
            val total = body.contentLength()
            body.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(1 shl 16)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        output.write(buf, 0, n); read += n
                        if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    // Media3 marca UnstableApi con @RequiresOptIn de AndroidX, así que el opt-in
    // debe ser androidx.annotation.OptIn (el de Kotlin "no tiene efecto" aquí).
    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun mux(context: Context, video: File, audio: File, out: File) =
        withContext(Dispatchers.Main) {
            if (out.exists()) out.delete()
            suspendCancellableCoroutine<Unit> { cont ->
                val vItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(video)))
                    .setRemoveAudio(true).build()
                val aItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(audio)))
                    .setRemoveVideo(true).build()
                val comp = Composition.Builder(
                    EditedMediaItemSequence(vItem),
                    EditedMediaItemSequence(aItem),
                ).build()
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(c: Composition, r: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                    }).build()
                cont.invokeOnCancellation { runCatching { transformer.cancel() } }
                transformer.start(comp, out.absolutePath)
            }
        }
}
