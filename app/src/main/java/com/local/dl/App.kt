package com.local.dl

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.local.dl.engine.YtdlpEngine

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        createDownloadChannel()
        // Inicializa el motor y actualiza yt-dlp en segundo plano, sin bloquear nada.
        YtdlpEngine.warmUpdateAsync(this)
    }

    private fun createDownloadChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            DownloadService.CHANNEL, "Descargas", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Progreso de las descargas"; setShowBadge(false) }
        nm.createNotificationChannel(ch)
    }

    // Permite que Coil saque un fotograma de los vídeos para la miniatura.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}
