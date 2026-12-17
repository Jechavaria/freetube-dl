package com.local.dl.engine

import android.content.Context
import android.util.Log
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Envoltura fina sobre yt-dlp. Toda la lógica de extracción/descifrado
 * (base.js, InnerTube, PoToken, reglas por sitio) la mantiene yt-dlp.
 */
object YtdlpEngine {

    @Volatile private var inited = false

    // Caché de la última extracción, para no volver a extraer al descargar (B).
    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedInfoFile: File? = null

    private val jackson = ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    /** Inicializa yt-dlp + ffmpeg una sola vez. Idempotente. Fuera del hilo UI. */
    @Synchronized
    fun ensureInit(context: Context) {
        if (inited) return
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
        inited = true
    }

    /* ---------------- Actualización inteligente (A) ----------------
     * En segundo plano, sin bloquear al usuario:
     *  - La primera vez (yt-dlp bundleado es viejo) actualiza sí o sí.
     *  - Después, como mucho UNA comprobación cada 24 h, y solo descarga
     *    si la versión de GitHub es distinta a la instalada.
     */
    fun warmUpdateAsync(context: Context) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ensureInit(appCtx)
                val prefs = appCtx.getSharedPreferences("engine", Context.MODE_PRIVATE)
                val marker = File(appCtx.filesDir, ".ytdlp_updated")
                val firstTime = !marker.exists()
                val now = System.currentTimeMillis()
                val last = prefs.getLong("last_update_check", 0L)
                val oneDay = 24L * 60 * 60 * 1000
                // Como mucho una comprobación cada 24 h (salvo la primera vez).
                if (!firstTime && now - last < oneDay) return@launch

                val installed = runCatching { YoutubeDL.getInstance().version(appCtx) }.getOrNull()
                val latest = fetchLatestTag()

                // Si no pudimos preguntar (sin red / GitHub caído) y no es la primera
                // vez: NO gastamos el cupo del día, reintentamos en la próxima apertura.
                if (latest == null && !firstTime) return@launch

                if (firstTime || latest != installed) {
                    YoutubeDL.getInstance().updateYoutubeDL(appCtx, YoutubeDL.UpdateChannel.NIGHTLY)
                    marker.createNewFile()
                    Log.i("YtdlpEngine", "yt-dlp actualizado: $installed -> $latest")
                }
                // Comprobación concluyente -> ahora sí marcamos la fecha.
                prefs.edit().putLong("last_update_check", now).apply()
            } catch (e: Throwable) {
                Log.w("YtdlpEngine", "comprobación de update falló (seguimos)", e)
            }
        }
    }

    private fun fetchLatestTag(): String? = try {
        val conn = (URL("https://api.github.com/repos/yt-dlp/yt-dlp-nightly-builds/releases/latest")
            .openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000; readTimeout = 5000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "FreeTubeDL")
        }
        conn.inputStream.bufferedReader().use { it.readText() }
            .let { Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
    } catch (e: Exception) {
        null
    }

    /** Fuerza la actualización de yt-dlp (acción manual). */
    fun updateNow(context: Context) {
        ensureInit(context)
        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
        File(context.filesDir, ".ytdlp_updated").createNewFile()
    }

    // Clientes de InnerTube que hoy NO exigen PoToken y evitan el 403/SABR.
    // 'tv' se descarta: YouTube le aplica DRM (yt-dlp#12563). web_safari + android_vr
    // dan formatos limpios sin token. Se usa igual en extracción y descarga.
    private const val YT_CLIENTS = "youtube:player_client=web_safari,android_vr"

    private fun YoutubeDLRequest.applyCommon() {
        addOption("--no-playlist")
        addOption("--no-update")
        addOption("--extractor-args", YT_CLIENTS) // ignorado en sitios no-YouTube
    }

    /**
     * Resuelve metadatos y formatos sin descargar, y CACHEA el info-json
     * para que la descarga posterior no tenga que volver a extraer (B).
     */
    fun getInfo(context: Context, url: String): VideoInfo {
        ensureInit(context)
        val req = YoutubeDLRequest(url)
        req.applyCommon()
        req.addOption("-J") // --dump-single-json, sin descargar
        return try {
            val json = YoutubeDL.getInstance().execute(req).out
            val info = jackson.readValue(json, VideoInfo::class.java)
            val f = File(context.cacheDir, "last.info.json").apply { writeText(json) }
            cachedUrl = url; cachedInfoFile = f
            info
        } catch (e: Exception) {
            // Si el parseo propio falla, caemos a la ruta estándar de la librería.
            cachedUrl = null; cachedInfoFile = null
            YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply { applyCommon() })
        }
    }

    /**
     * Motor de reserva (IG/TikTok/FB…). Parsea el JSON de yt-dlp a mano para
     * soportar carruseles (posts con varias fotos/vídeos) y posts de solo fotos.
     * No usa --no-playlist (queremos las entradas) y añade reintentos (Errno 103).
     */
    fun getInfoNeutral(context: Context, url: String): MediaInfo {
        ensureInit(context)
        val req = YoutubeDLRequest(url)
        req.addOption("-J")
        req.addOption("--no-update")
        req.addOption("--retries", "5")
        req.addOption("--extractor-retries", "3")
        req.addOption("--socket-timeout", "20")
        val json = YoutubeDL.getInstance().execute(req).out
        val root = jackson.readTree(json)
        val title = root.path("title").asText(null) ?: "descarga"
        val thumb = root.path("thumbnail").asText(null) ?: bestThumb(root)

        // Carrusel: yt-dlp lo entrega como playlist con "entries".
        val entries = root.path("entries")
        if (entries.isArray && entries.size() > 0) {
            val items = entries.mapIndexed { i, e -> entryToItem(e, i + 1) }
            return MediaInfo(
                title = title, thumbnail = thumb ?: items.firstOrNull()?.thumbnail,
                webpageUrl = url, items = items, native = false,
            )
        }

        val fmts = parseFormats(root)
        if (fmts.any { it.isVideo || it.isAudioOnly }) {
            return MediaInfo(
                title = title, thumbnail = thumb, webpageUrl = url,
                durationSec = root.path("duration").asLong(0), formats = fmts, native = false,
            )
        }
        // Post de una sola foto.
        val img = root.path("url").asText(null) ?: root.path("display_url").asText(null) ?: thumb
        return MediaInfo(
            title = title, thumbnail = thumb ?: img, webpageUrl = url, native = false,
            items = listOf(CarouselItem(1, thumb ?: img, isImage = true, imageUrl = img)),
        )
    }

    private fun entryToItem(e: com.fasterxml.jackson.databind.JsonNode, index: Int): CarouselItem {
        val fmts = parseFormats(e)
        val videos = fmts.filter { it.isVideo }
        val thumb = e.path("thumbnail").asText(null) ?: bestThumb(e)
        return if (videos.isNotEmpty()) {
            CarouselItem(index, thumb, isImage = false, height = videos.maxOf { it.height })
        } else {
            val img = e.path("url").asText(null) ?: e.path("display_url").asText(null) ?: bestThumb(e)
            CarouselItem(index, thumb ?: img, isImage = true, imageUrl = img)
        }
    }

    private fun parseFormats(node: com.fasterxml.jackson.databind.JsonNode): List<MediaFormat> {
        val arr = node.path("formats")
        if (!arr.isArray) return emptyList()
        return arr.mapNotNull { f ->
            MediaFormat(
                formatId = f.path("format_id").asText(""),
                ext = f.path("ext").asText(""),
                height = f.path("height").asInt(0),
                width = f.path("width").asInt(0),
                fps = f.path("fps").asInt(0),
                abr = f.path("abr").asInt(0),
                vcodec = f.path("vcodec").asText(null),
                acodec = f.path("acodec").asText(null),
                size = maxOf(f.path("filesize").asLong(0), f.path("filesize_approx").asLong(0)),
                url = null, // fuerza la descarga por yt-dlp
                note = f.path("format_note").asText(null),
            )
        }
    }

    private fun bestThumb(node: com.fasterxml.jackson.databind.JsonNode): String? {
        val t = node.path("thumbnails")
        return if (t.isArray && t.size() > 0) t.last().path("url").asText(null) else null
    }

    /** Descarga un elemento concreto de un carrusel (vídeo) por su índice. */
    fun downloadPlaylistItem(
        context: Context, url: String, item: Int, height: Int, destDir: File,
        processId: String, onProgress: (Float, Long, String) -> Unit,
    ): YoutubeDLResponse {
        ensureInit(context)
        val req = YoutubeDLRequest(url)
        req.addOption("--no-update")
        req.addOption("--retries", "5")
        req.addOption("--extractor-retries", "3")
        req.addOption("--socket-timeout", "20")
        req.addOption("--playlist-items", item.toString())
        val sel = if (height > 0)
            "bestvideo[height<=$height]+bestaudio/best[height<=$height]/best"
        else "bestvideo+bestaudio/best"
        req.addOption("-f", sel)
        req.addOption("--merge-output-format", "mp4")
        req.addOption("-o", File(destDir, "%(title).150s.%(ext)s").absolutePath)
        req.addOption("--no-mtime")
        return YoutubeDL.getInstance().execute(req, processId) { p, e, l -> onProgress(p, e, l) }
    }

    /**
     * [formatId] null = mejor vídeo+audio. [audioOnly] = extraer solo audio (m4a).
     * [mergeAudio] = el vídeo elegido NO trae audio -> añadir el mejor audio y
     * mezclar (ffmpeg). Progresivo ([mergeAudio]=false) evita el merge y va más rápido.
     * Si hay info-json cacheado de esta misma URL, se reutiliza (no re-extrae).
     */
    fun download(
        context: Context,
        url: String,
        destDir: File,
        formatId: String?,
        audioOnly: Boolean,
        mergeAudio: Boolean,
        outFormat: String?,   // vídeo: contenedor (mp4/mkv/webm); audio: formato (m4a/mp3/opus/…)
        processId: String,
        onProgress: (Float, Long, String) -> Unit
    ): YoutubeDLResponse {
        ensureInit(context)

        // Construye la petición. useCache=true reutiliza el info-json (rápido);
        // en el reintento la ponemos a false para re-extraer URLs frescas.
        fun run(useCache: Boolean): YoutubeDLResponse {
            val cache = cachedInfoFile
            val canCache = useCache && url == cachedUrl && cache != null && cache.exists()
            val req = if (canCache) YoutubeDLRequest(emptyList()) else YoutubeDLRequest(url)
            req.applyCommon()
            if (canCache) req.addOption("--load-info-json", cache!!.absolutePath)

            req.addOption("-o", File(destDir, "%(title).200s.%(ext)s").absolutePath)
            req.addOption("--no-mtime")
            req.addOption("--concurrent-fragments", "4")

            when {
                audioOnly -> {
                    if (formatId != null) req.addOption("-f", formatId)
                    req.addOption("-x")
                    req.addOption("--audio-format", outFormat ?: "m4a")
                }
                formatId == null -> {
                    req.addOption("-f", "bestvideo+bestaudio/best")
                    req.addOption("--merge-output-format", outFormat ?: "mp4")
                }
                mergeAudio -> {
                    req.addOption("-f", "$formatId+bestaudio/$formatId")
                    req.addOption("--merge-output-format", outFormat ?: "mp4")
                }
                else -> {
                    // Progresivo: ya trae audio. Si piden otro contenedor, remux (rápido, sin recodificar).
                    req.addOption("-f", formatId!!)
                    if (outFormat != null) req.addOption("--remux-video", outFormat)
                }
            }

            return YoutubeDL.getInstance().execute(req, processId) { progress, etaInSeconds, line ->
                onProgress(progress, etaInSeconds, line)
            }
        }

        return try {
            run(useCache = true)
        } catch (e: Exception) {
            val msg = e.message ?: ""
            // 403: las URLs del info-json cacheado caducaron o vienen throttladas.
            // Tiramos la caché y re-extraemos en fresco una vez.
            if (msg.contains("403") || msg.contains("Forbidden", ignoreCase = true)) {
                Log.w("YtdlpEngine", "403 al bajar; re-extraigo en fresco")
                cachedUrl = null; cachedInfoFile = null
                run(useCache = false)
            } else throw e
        }
    }
}
