package com.local.dl

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.local.dl.engine.DownloadLog
import com.local.dl.engine.Extractor
import com.local.dl.engine.MediaFormat
import com.local.dl.engine.MediaInfo
import com.local.dl.engine.MediaStoreUtil
import com.local.dl.engine.NewPipeEngine
import com.local.dl.engine.NpDownloader
import com.local.dl.engine.YtdlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Servicio en primer plano que descarga en cola, hasta 2 a la vez, con una
 * notificación de progreso por descarga (visible con la pantalla bloqueada).
 * Re-extrae cada enlace en el momento → URLs frescas (evita 403 por caducidad).
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sem = Semaphore(2)         // hasta 2 descargas simultáneas
    private val active = AtomicInteger(0)  // tareas en curso + en espera
    private val seq = AtomicInteger(1)     // ids de notificación por tarea (1 = resumen)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat(buildSummary())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EX_URL)
        val imageUrl = intent?.getStringExtra(EX_IMAGE_URL)
        if (url.isNullOrBlank() && imageUrl.isNullOrBlank()) {
            if (active.get() == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        val audio = intent!!.getBooleanExtra(EX_AUDIO, false)
        val height = intent.getIntExtra(EX_HEIGHT, 0)
        val abr = intent.getIntExtra(EX_ABR, 0)
        val plItem = intent.getIntExtra(EX_PLITEM, 0)
        val name = intent.getStringExtra(EX_NAME)
        val notifId = seq.incrementAndGet()
        active.incrementAndGet()
        updateSummary()
        scope.launch {
            try {
                sem.withPermit {
                    when {
                        imageUrl != null -> processImage(imageUrl, name ?: "imagen.jpg", notifId)
                        plItem > 0 -> processPlaylistVideo(url!!, plItem, height, notifId)
                        else -> process(url!!, audio, height, abr, notifId)
                    }
                }
            } catch (e: Exception) {
                notifyDone(notifId, "Error", e.message?.take(140) ?: "falló la descarga", false)
            } finally {
                if (active.decrementAndGet() == 0) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else updateSummary()
            }
        }
        return START_NOT_STICKY
    }

    private fun processImage(imageUrl: String, name: String, notifId: Int) {
        notify(notifId, buildProgress("Descargando foto…", name, 0, true))
        val req = okhttp3.Request.Builder().url(imageUrl)
            .header("User-Agent", NpDownloader.USER_AGENT).build()
        NewPipeEngine.http.newCall(req).execute().use { resp ->
            val body = resp.body ?: throw java.io.IOException("respuesta vacía")
            MediaStoreUtil.saveStatus(this, name, false, body.byteStream())
        }
        notifyDone(notifId, name, "✅ Foto guardada", true)
    }

    private fun processPlaylistVideo(url: String, item: Int, height: Int, notifId: Int) {
        notify(notifId, buildProgress("Descargando…", "FreeTube DL", 0, true))
        val dir = File(getExternalFilesDir(null), "dl").apply { mkdirs() }
        YtdlpEngine.downloadPlaylistItem(this, url, item, height, dir, UUID.randomUUID().toString()) { p, _, _ ->
            val pct = p.toInt().coerceIn(0, 100)
            notify(notifId, buildProgress("Descargando $pct%", "FreeTube DL", pct, pct <= 0))
        }
        val file = dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".tmp") }
            ?.maxByOrNull { it.lastModified() } ?: throw java.io.IOException("no se encontró el archivo")
        MediaStoreUtil.publish(this, file)
        DownloadLog.save(this, file.name, url)
        notifyDone(notifId, file.name, "✅ Guardado: ${file.name}", true)
    }

    private suspend fun process(url: String, audio: Boolean, height: Int, abr: Int, notifId: Int) {
        notify(notifId, buildProgress("Resolviendo…", "FreeTube DL", 0, true))
        val info = Extractor.getInfo(this, url)
        val title = info.title ?: "descarga"
        val fmt = (if (audio) pickAudio(info, abr) else pickVideo(info, height))
            ?: throw IllegalStateException("sin formato para $title")
        val merging = fmt.isVideo && !fmt.hasAudio

        val dir = File(getExternalFilesDir(null), "dl").apply { mkdirs() }
        val file = Extractor.download(this, info, fmt, dir, null, UUID.randomUUID().toString()) { p ->
            val pct = (p * 100).toInt().coerceIn(0, 100)
            val processing = merging && p >= 0.9f
            notify(notifId, buildProgress(if (processing) "Procesando…" else "Descargando $pct%",
                title, pct, processing))
        }
        MediaStoreUtil.publish(this, file)
        DownloadLog.save(this, file.name, url)
        notifyDone(notifId, title, "✅ Guardado: ${file.name}", true)
    }

    /* ----- selección de formato desde la extracción fresca ----- */

    private fun pickVideo(info: MediaInfo, height: Int): MediaFormat? {
        val byHeight = info.formats.filter { it.isVideo && !it.isStoryboard && it.height > 0 }
            .groupBy { it.height }
            .map { (_, g) ->
                g.firstOrNull { it.ext.equals("mp4", true) && it.hasAudio }
                    ?: g.firstOrNull { it.ext.equals("mp4", true) } ?: g.first()
            }
            .sortedBy { it.height }
        if (byHeight.isEmpty()) return null
        return byHeight.firstOrNull { it.height == height }
            ?: byHeight.lastOrNull { it.height <= height }
            ?: byHeight.last()
    }

    private fun pickAudio(info: MediaInfo, abr: Int): MediaFormat? {
        val audios = info.formats.filter { it.isAudioOnly }.sortedBy { it.abr }
        if (audios.isEmpty()) return null
        return if (abr > 0) audios.minByOrNull { kotlin.math.abs(it.abr - abr) }
        else audios.maxByOrNull { it.abr }
    }

    /* ----- notificaciones ----- */

    private fun openAppIntent(): PendingIntent {
        val i = packageManager.getLaunchIntentForPackage(packageName)
        return PendingIntent.getActivity(
            this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildSummary(): Notification {
        val n = active.get()
        val text = when {
            n <= 0 -> "Preparando…"
            n == 1 -> "1 descarga en curso"
            else -> "$n descargas en curso"
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("FreeTube DL")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .build()
    }

    private fun updateSummary() = notify(FG_ID, buildSummary())

    private fun buildProgress(text: String, title: String, pct: Int, indeterminate: Boolean): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, indeterminate)
            .setContentIntent(openAppIntent())
            .build()

    private fun startForegroundCompat(n: Notification) {
        ServiceCompat.startForeground(
            this, FG_ID, n,
            if (android.os.Build.VERSION.SDK_INT >= 29)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        )
    }

    private fun notify(id: Int, n: Notification) {
        if (NotificationManagerCompat.from(this).areNotificationsEnabled())
            NotificationManagerCompat.from(this).notify(id, n)
    }

    private fun notifyDone(id: Int, title: String, text: String, ok: Boolean) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        notify(id, n)
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    companion object {
        const val CHANNEL = "downloads"
        private const val FG_ID = 1
        private const val EX_URL = "url"
        private const val EX_AUDIO = "audio"
        private const val EX_HEIGHT = "height"
        private const val EX_ABR = "abr"
        private const val EX_PLITEM = "plitem"
        private const val EX_IMAGE_URL = "imageUrl"
        private const val EX_NAME = "name"

        fun enqueue(context: Context, url: String, audio: Boolean, height: Int, abr: Int) {
            val i = Intent(context, DownloadService::class.java)
                .putExtra(EX_URL, url)
                .putExtra(EX_AUDIO, audio)
                .putExtra(EX_HEIGHT, height)
                .putExtra(EX_ABR, abr)
            ContextCompat.startForegroundService(context, i)
        }

        /** Imagen suelta (foto de carrusel) por enlace directo. */
        fun enqueueImage(context: Context, imageUrl: String, name: String) {
            val i = Intent(context, DownloadService::class.java)
                .putExtra(EX_IMAGE_URL, imageUrl)
                .putExtra(EX_NAME, name)
            ContextCompat.startForegroundService(context, i)
        }

        /** Vídeo concreto de un carrusel, por índice (1-based). */
        fun enqueuePlaylistVideo(context: Context, url: String, item: Int, height: Int) {
            val i = Intent(context, DownloadService::class.java)
                .putExtra(EX_URL, url)
                .putExtra(EX_PLITEM, item)
                .putExtra(EX_HEIGHT, height)
            ContextCompat.startForegroundService(context, i)
        }
    }
}
