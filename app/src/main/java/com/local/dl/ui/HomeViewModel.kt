package com.local.dl.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.dl.engine.DownloadLog
import com.local.dl.engine.Extractor
import com.local.dl.engine.MediaFormat
import com.local.dl.engine.MediaInfo
import com.local.dl.engine.MediaStoreUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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
    var downloading by mutableStateOf(false)

    private var searchJob: Job? = null
    private var downloadJob: Job? = null

    fun search() {
        val u = url.trim()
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

    fun download(fmt: MediaFormat) {
        val current = info ?: return
        if (downloading) { status = "Ya hay una descarga en curso…"; return }
        val appCtx = getApplication<Application>()
        val dir = File(appCtx.getExternalFilesDir(null), "dl").apply { mkdirs() }
        val pid = UUID.randomUUID().toString()
        status = "Descargando…"; progress = 0f; downloading = true
        downloadJob = viewModelScope.launch {
            try {
                val file = Extractor.download(appCtx, current, fmt, dir, null, pid) { p -> progress = p }
                withContext(Dispatchers.IO) {
                    val name = file.name
                    MediaStoreUtil.publish(appCtx, file)
                    DownloadLog.save(appCtx, name, current.webpageUrl)
                    status = "✅ Guardado en Galería: $name"
                }
            } catch (e: Exception) {
                status = "Error: ${e.message?.take(300)}"
            } finally {
                downloading = false
            }
        }
    }
}
