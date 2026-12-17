package com.local.dl.ui

import com.local.dl.engine.MediaFormat

/** Opción rápida de descarga (mismo criterio en la app y en la hoja de compartir). */
data class Pick(val label: String, val detail: String, val size: String, val fmt: MediaFormat)

fun Long.mb() = if (this > 0) "${this / 1_000_000} MB" else "≈"

private fun <T> pick3(list: List<T>): List<T> {
    if (list.size <= 3) return list
    return listOf(list.first(), list[list.size / 2], list.last())
}

fun quickVideos(videos: List<MediaFormat>): List<Pick> {
    val byHeight = videos.filter { it.height > 0 }
        .groupBy { it.height }
        .map { (_, g) ->
            g.firstOrNull { it.ext.equals("mp4", true) && it.hasAudio }
                ?: g.firstOrNull { it.ext.equals("mp4", true) }
                ?: g.first()
        }
        .sortedBy { it.height }
    val pruned = byHeight.filter { it.height >= 360 }
    val base = if (pruned.size >= 3) pruned else byHeight
    val tiers = pick3(base)
    val names = when (tiers.size) {
        3 -> listOf("Calidad baja", "Calidad media", "Calidad máxima")
        2 -> listOf("Calidad baja", "Calidad máxima")
        else -> listOf("Calidad máxima")
    }
    return tiers.mapIndexed { i, f ->
        val fast = if (f.hasAudio) " · rápido" else ""
        Pick(names[i], "${f.height}p · MP4$fast", f.size.mb(), f)
    }
}

fun quickAudios(audios: List<MediaFormat>): List<Pick> {
    val byAbr = audios.sortedBy { it.abr }
    val tiers = pick3(byAbr)
    val names = when (tiers.size) {
        3 -> listOf("Audio ligero", "Audio normal", "Audio alta calidad")
        2 -> listOf("Audio ligero", "Audio alta calidad")
        else -> listOf("Audio")
    }
    return tiers.mapIndexed { i, f ->
        val kbps = if (f.abr > 0) "${f.abr} kbps" else (f.note ?: "")
        Pick(names[i], listOf(kbps, f.ext.uppercase()).filter { it.isNotBlank() }.joinToString(" · "),
            f.size.mb(), f)
    }
}
