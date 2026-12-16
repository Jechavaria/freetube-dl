package com.local.dl

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.local.dl.engine.YtdlpEngine

class App : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        // Inicializa el motor y actualiza yt-dlp en segundo plano, sin bloquear nada.
        YtdlpEngine.warmUpdateAsync(this)
    }

    // Permite que Coil saque un fotograma de los vídeos para la miniatura.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}
