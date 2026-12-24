package com.local.dl.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.dl.DownloadService
import com.local.dl.engine.Extractor
import com.local.dl.engine.MediaFormat
import com.local.dl.engine.MediaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Estado y trabajo de la pantalla de descarga. Al vivir en un ViewModel
 * (con alcance de Activity, no de la pestaña), ni el estado ni la descarga
 * en curso se pierden al cambiar de pestaña o rotar la pantalla.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    var url by mutableStateOf("")
    var info by mutableStateOf<MediaInfo?>(null)
    var loading by mutableStateOf(false)
    var progress by mutableStateOf(0f) // 0..1
    var status by mutableStateOf("")
    var advVideo by mutableStateOf(false)
    var advAudio by mutableStateOf(false)

    private var searchJob: Job? = null

    // Anti-doble-toque: evita que un toque accidental repetido encole 2 veces lo
    // mismo en un instante. Si el usuario insiste pasado el margen, sí se permite.
    private var lastEnqueueKey: String? = null
    private var lastEnqueueAt = 0L
    private fun isAccidentalRepeat(key: String): Boolean {
        val now = System.currentTimeMillis()
        if (key == lastEnqueueKey && now - lastEnqueueAt < 1500L) return true
        lastEnqueueKey = key; lastEnqueueAt = now
        return false
    }

    /** Enlaces detectados en el campo (separados por espacios o saltos de línea). */
    fun links(): List<String> =
        url.split(Regex("\\s+")).map { it.trim() }.filter { it.startsWith("http") }

    /** Vacía el enlace y los resultados: la pantalla vuelve a mostrar el historial. */
    fun clear() {
        searchJob?.cancel()
        url = ""; info = null; status = ""; progress = 0f
        loading = false; advVideo = false; advAudio = false
    }

    fun search() {
        val u = links().firstOrNull() ?: url.trim()
        if (u.isBlank()) return
        loading = true; info = null; status = ""; progress = 0f
        advVideo = false; advAudio = false
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                info = withContext(Dispatchers.IO) { Extractor.getInfo(getApplication(), u) }
            } catch (e: Exception) {
                status = "Error: ${e.message?.take(300)}"
            } finally { loading = false }
        }
    }

    /** Encola la descarga del formato elegido (va al servicio en primer plano). */
    fun download(fmt: MediaFormat) {
        val current = info ?: return
        if (isAccidentalRepeat("${current.webpageUrl}|${fmt.isAudioOnly}|${fmt.height}|${fmt.abr}")) return
        DownloadService.enqueue(
            getApplication(), current.webpageUrl, fmt.isAudioOnly, fmt.height, fmt.abr
        )
        status = if (fmt.isAudioOnly) "🎵 En cola (audio) — mira la notificación"
        else "⬇️ En cola (${fmt.height}p) — mira la notificación"
    }

    /** Encola TODOS los enlaces pegados, como audio o como vídeo (para álbumes). */
    fun downloadAll(audio: Boolean) {
        val ls = links()
        if (ls.isEmpty()) return
        if (isAccidentalRepeat("all|$audio|${ls.size}|${ls.firstOrNull()}")) return
        ls.forEach {
            DownloadService.enqueue(getApplication(), it, audio, if (audio) 0 else 1080, 0)
        }
        status = "📥 ${ls.size} en cola (${if (audio) "audio" else "vídeo"}) — mira la notificación"
    }
}
