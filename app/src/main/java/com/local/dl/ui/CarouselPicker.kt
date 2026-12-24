package com.local.dl.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.local.dl.DownloadService
import com.local.dl.engine.CarouselItem
import com.local.dl.engine.MediaInfo

/** Rejilla de elementos de un carrusel con casillas para elegir cuáles bajar. */
@Composable
fun CarouselPicker(info: MediaInfo, modifier: Modifier = Modifier, onDownload: (List<CarouselItem>) -> Unit) {
    val items = info.items ?: return
    val selected = remember(items) { mutableStateListOf<Int>().apply { addAll(items.map { it.index }) } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${items.size} elementos · elige cuáles descargar",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

        items.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems.forEach { item ->
                    val isSel = item.index in selected
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                            .then(if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.primary,
                                RoundedCornerShape(10.dp)) else Modifier)
                            .clickable {
                                if (isSel) selected.remove(item.index) else selected.add(item.index)
                            }
                    ) {
                        AsyncImage(model = item.thumbnail, contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Icon(
                            if (isSel) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                            contentDescription = null,
                            tint = if (isSel) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(22.dp)
                        )
                        if (!item.isImage) {
                            Row(Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Movie, null, tint = Color.White,
                                    modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Button(onClick = { onDownload(items.filter { it.index in selected }) },
            enabled = selected.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("Descargar (${selected.size})")
        }
    }
}

/** Encola los elementos elegidos: imágenes directas y vídeos por índice. */
fun enqueueCarousel(context: Context, info: MediaInfo, items: List<CarouselItem>) {
    val base = (info.title ?: "post").replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(60)
    items.forEach { item ->
        when {
            item.isImage && item.imageUrl != null ->
                DownloadService.enqueueImage(context, item.imageUrl, "${base}_${item.index}.jpg")
            // Vídeo con enlace directo (Threads/OG): no pasa por yt-dlp.
            !item.isImage && item.videoUrl != null ->
                DownloadService.enqueueVideoDirect(context, item.videoUrl, "${base}_${item.index}.mp4", info.webpageUrl)
            else ->
                DownloadService.enqueuePlaylistVideo(context, info.webpageUrl, item.index, item.height)
        }
    }
}
