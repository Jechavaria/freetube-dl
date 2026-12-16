package com.local.dl.engine

/**
 * Modelo neutral de formatos, independiente del motor (NewPipe o yt-dlp).
 * La UI solo conoce esto; cada motor lo rellena a su manera.
 */
data class MediaFormat(
    val formatId: String,       // itag/synthetic (NewPipe) o format_id (yt-dlp)
    val ext: String,            // mp4, m4a, webm, opus…
    val height: Int = 0,        // 0 si es audio
    val width: Int = 0,
    val fps: Int = 0,
    val abr: Int = 0,           // kbps (audio)
    val vcodec: String? = null, // null/"none" = sin vídeo
    val acodec: String? = null, // null/"none" = sin audio
    val size: Long = 0,         // bytes; 0 = desconocido
    val url: String? = null,    // enlace directo (NewPipe); null = usar yt-dlp
    val note: String? = null,
) {
    private fun String?.none() = isNullOrBlank() || this == "none"
    val isVideo get() = !vcodec.none()
    val isAudioOnly get() = vcodec.none() && !acodec.none()
    val hasAudio get() = !acodec.none()
    val isStoryboard get() = ext.equals("mhtml", true) || (vcodec.none() && acodec.none())
}

data class MediaInfo(
    val title: String?,
    val thumbnail: String?,
    val webpageUrl: String,
    val durationSec: Long = 0,
    val formats: List<MediaFormat> = emptyList(),
    val native: Boolean = false,       // true = NewPipe (enlaces directos)
    val mergeAudioUrl: String? = null, // mejor audio para muxear con vídeo-solo
    val mergeAudioExt: String? = null,
)
