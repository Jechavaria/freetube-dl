package com.local.dl.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.local.dl.engine.DownloadLog
import com.local.dl.engine.Extractor
import com.local.dl.engine.MediaFormat
import com.local.dl.engine.MediaInfo
import com.local.dl.engine.MediaStoreUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/* ---------- utilidades de formato ---------- */
private fun Long.mb() = if (this > 0) "${this / 1_000_000} MB" else "≈"

private data class Pick(val label: String, val detail: String, val size: String, val fmt: MediaFormat)

private fun <T> pick3(list: List<T>): List<T> {
    if (list.size <= 3) return list
    return listOf(list.first(), list[list.size / 2], list.last())
}

private fun quickVideos(videos: List<MediaFormat>): List<Pick> {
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

private fun quickAudios(audios: List<MediaFormat>): List<Pick> {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(modifier: Modifier = Modifier, initialUrl: String = "") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf(initialUrl) }
    var info by remember { mutableStateOf<MediaInfo?>(null) }
    var loading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) } // 0..1
    var status by remember { mutableStateOf("") }
    var advVideo by remember { mutableStateOf(false) }
    var advAudio by remember { mutableStateOf(false) }

    fun go(fmt: MediaFormat) {
        val current = info ?: return
        download(scope, ctx, current, fmt, { status = it }, { progress = it })
    }

    Column(
        modifier.padding(horizontal = 16.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = url, onValueChange = { url = it },
            label = { Text("Pega el enlace del vídeo") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = {
                loading = true; info = null; status = ""; progress = 0f
                advVideo = false; advAudio = false
                val appCtx = ctx.applicationContext
                scope.launch {
                    try {
                        info = withContext(Dispatchers.IO) { Extractor.getInfo(appCtx, url.trim()) }
                    } catch (e: Exception) {
                        status = "Error: ${e.message?.take(300)}"
                    } finally { loading = false }
                }
            },
            enabled = url.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth()
        ) { Text(if (loading) "Resolviendo…" else "Buscar formatos") }

        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        info?.let { vi ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val thumb = vi.thumbnail
                if (!thumb.isNullOrBlank()) {
                    AsyncImage(model = thumb, contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 112.dp, height = 63.dp)
                            .clip(RoundedCornerShape(10.dp)))
                }
                Text(vi.title ?: "(sin título)", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }

            val formats = vi.formats.filter { !it.isStoryboard }
            val videos = formats.filter { it.isVideo }
            val audios = formats.filter { it.isAudioOnly }

            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { SectionHeader("Vídeo", advVideo) { advVideo = !advVideo } }
                if (advVideo) {
                    item { AdvancedVideoPanel(videos) { f -> go(f) } }
                } else {
                    items(quickVideos(videos)) { p ->
                        FormatRow(Icons.Default.Movie, p.label, p.detail, p.size) { go(p.fmt) }
                    }
                }

                item { SectionHeader("Audio (solo sonido)", advAudio) { advAudio = !advAudio } }
                if (advAudio) {
                    item { AdvancedAudioPanel(audios) { f -> go(f) } }
                } else {
                    items(quickAudios(audios)) { p ->
                        FormatRow(Icons.Default.Audiotrack, p.label, p.detail, p.size) { go(p.fmt) }
                    }
                }
            }
        }

        if (status.isNotEmpty()) {
            HorizontalDivider()
            Text(status, style = MaterialTheme.typography.bodySmall)
            AnimatedVisibility(progress > 0f) {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String, active: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        FilledIconToggleButton(checked = active, onCheckedChange = { onToggle() },
            modifier = Modifier.size(34.dp)) {
            Icon(Icons.Default.Tune, contentDescription = "Más opciones")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvancedVideoPanel(videos: List<MediaFormat>, onDownload: (MediaFormat) -> Unit) {
    // Una entrada por resolución (preferimos mp4 con audio).
    val byHeight = videos.filter { it.height > 0 }
        .groupBy { it.height }
        .map { (_, g) ->
            g.firstOrNull { it.ext.equals("mp4", true) && it.hasAudio }
                ?: g.firstOrNull { it.ext.equals("mp4", true) } ?: g.first()
        }
        .sortedByDescending { it.height }
    var sel by remember(videos) { mutableStateOf(byHeight.firstOrNull()?.height ?: 0) }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Dropdown("Resolución", byHeight.map { "${it.height}p" }, "${sel}p") {
                sel = it.removeSuffix("p").toIntOrNull() ?: sel
            }
            Button(onClick = {
                byHeight.firstOrNull { it.height == sel }?.let(onDownload)
            }, modifier = Modifier.fillMaxWidth()) { Text("Descargar MP4") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvancedAudioPanel(audios: List<MediaFormat>, onDownload: (MediaFormat) -> Unit) {
    val byAbr = audios.filter { it.abr > 0 }.sortedByDescending { it.abr }
        .ifEmpty { audios }
    var sel by remember(audios) { mutableStateOf(byAbr.firstOrNull()?.abr ?: 0) }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Dropdown("Calidad (kbps)", byAbr.map { "${it.abr} kbps" },
                if (sel > 0) "$sel kbps" else "—") { sel = it.removeSuffix(" kbps").toIntOrNull() ?: sel }
            Button(onClick = {
                (byAbr.firstOrNull { it.abr == sel } ?: byAbr.firstOrNull())?.let(onDownload)
            }, modifier = Modifier.fillMaxWidth()) { Text("Descargar audio") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dropdown(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected, onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(opt) }, onClick = { onSelect(opt); expanded = false })
            }
        }
    }
}

@Composable
private fun FormatRow(icon: ImageVector, title: String, subtitle: String, size: String, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null)
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                if (subtitle.isNotBlank())
                    Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(size, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun download(
    scope: CoroutineScope, ctx: android.content.Context,
    info: MediaInfo, fmt: MediaFormat,
    onStatus: (String) -> Unit, onProgress: (Float) -> Unit
) {
    val appCtx = ctx.applicationContext
    val dir = File(appCtx.getExternalFilesDir(null), "dl").apply { mkdirs() }
    val pid = UUID.randomUUID().toString()
    onStatus("Descargando…"); onProgress(0f)
    scope.launch {
        try {
            val file = Extractor.download(appCtx, info, fmt, dir, null, pid) { p -> onProgress(p) }
            withContext(Dispatchers.IO) {
                val name = file.name
                MediaStoreUtil.publish(appCtx, file)
                DownloadLog.save(appCtx, name, info.webpageUrl)
                onStatus("✅ Guardado en Galería: $name")
            }
        } catch (e: Exception) {
            onStatus("Error: ${e.message?.take(300)}")
        }
    }
}
