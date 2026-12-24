package com.local.dl.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.local.dl.PlayerActivity
import com.local.dl.engine.DownloadItem
import com.local.dl.engine.DownloadLog
import com.local.dl.engine.DownloadProgress
import com.local.dl.engine.MediaFormat
import com.local.dl.engine.MediaKind
import com.local.dl.engine.ThumbCache
import com.local.dl.engine.MediaStoreUtil
import com.local.dl.engine.YtdlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val VIDEO_OUT = listOf("mp4", "mkv", "webm")
private val AUDIO_OUT = listOf("m4a", "mp3", "opus", "aac", "flac", "wav")

private enum class Filter { ALL, VIDEO, MUSIC, PHOTO }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(modifier: Modifier = Modifier, initialUrl: String = "") {
    val vm: HomeViewModel = viewModel()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    // Historial
    var history by remember { mutableStateOf<List<DownloadItem>>(emptyList()) }
    var loadedHistory by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(Filter.ALL) }
    var histStatus by remember { mutableStateOf("") }
    var convertTarget by remember { mutableStateOf<DownloadItem?>(null) }

    // Descargas en curso (estado observable del servicio)
    val tasks by DownloadProgress.tasks.collectAsState()

    fun refresh() {
        scope.launch {
            history = withContext(Dispatchers.IO) { MediaStoreUtil.listDownloads(ctx) }
            loadedHistory = true
        }
    }
    LaunchedEffect(Unit) { refresh() }
    // Cuando una descarga termina (baja el nº de tareas), aparece el archivo nuevo.
    var prevTasks by remember { mutableStateOf(tasks.size) }
    LaunchedEffect(tasks.size) {
        if (tasks.size < prevTasks) refresh()
        prevTasks = tasks.size
    }

    // Enlace compartido desde otra app: lo cargo y busco formatos automáticamente.
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) { vm.url = initialUrl; vm.search() }
    }

    // Historial desplegado mientras NO haya una búsqueda en marcha.
    val expanded = !vm.loading && vm.info == null && vm.links().size <= 1

    Column(
        modifier.padding(horizontal = 16.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = vm.url, onValueChange = { vm.url = it },
            label = { Text("Pega el enlace del vídeo") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (vm.url.isNotBlank()) {
                    IconButton(onClick = { vm.clear() }) {
                        Icon(Icons.Default.Close, "Borrar y ver historial")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = { vm.search() },
            enabled = vm.url.isNotBlank() && !vm.loading, modifier = Modifier.fillMaxWidth()
        ) { Text(if (vm.loading) "Resolviendo…" else "Buscar formatos") }

        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        Crossfade(targetState = expanded, modifier = Modifier.weight(1f), label = "modo") { exp ->
          Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (exp) {
            // ---------- HISTORIAL ----------
            HistoryPills(filter, tasks.size) { filter = it }

            val shown = when (filter) {
                Filter.ALL -> history
                Filter.VIDEO -> history.filter { it.kind == MediaKind.VIDEO }
                Filter.MUSIC -> history.filter { it.kind == MediaKind.AUDIO }
                Filter.PHOTO -> history.filter { it.kind == MediaKind.IMAGE }
            }

            if (loadedHistory && shown.isEmpty() && tasks.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            history.isEmpty() -> "Aún no has descargado nada."
                            filter == Filter.VIDEO -> "No hay vídeos todavía."
                            filter == Filter.MUSIC -> "No hay música todavía."
                            filter == Filter.PHOTO -> "No hay fotos todavía."
                            else -> "Aún no has descargado nada."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tasks, key = { "task-${it.id}" }) { t ->
                        Box(Modifier.animateItem()) { ProgressRow(t) }
                    }
                    items(shown, key = { it.uri.toString() }) { item ->
                      Box(Modifier.animateItem()) {
                        DownloadCard(
                            item = item,
                            onPlay = {
                                if (item.kind == MediaKind.IMAGE) {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(item.uri, item.mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    })
                                } else {
                                    ctx.startActivity(Intent(ctx, PlayerActivity::class.java).setData(item.uri))
                                }
                            },
                            onSend = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = item.mime
                                    putExtra(Intent.EXTRA_STREAM, item.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                ctx.startActivity(Intent.createChooser(send, "Enviar con"))
                            },
                            onDelete = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        runCatching { ctx.contentResolver.delete(item.uri, null, null) }
                                        ThumbCache.remove(ctx, item.name)
                                    }
                                    histStatus = "Borrado: ${item.name}"
                                    refresh()
                                }
                            },
                            onConvert = { convertTarget = item }
                        )
                      }
                    }
                }
            }
            if (histStatus.isNotEmpty()) {
                Text(histStatus, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            // ---------- BÚSQUEDA / FORMATOS ----------
            val multi = vm.links()
            if (multi.size > 1) {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${multi.size} enlaces detectados", fontWeight = FontWeight.Medium)
                        Text("Descargar todos de una vez:", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.downloadAll(true) }, modifier = Modifier.weight(1f)) {
                                Text("Audio")
                            }
                            OutlinedButton(onClick = { vm.downloadAll(false) }, modifier = Modifier.weight(1f)) {
                                Text("Vídeo")
                            }
                        }
                    }
                }
            }

            vm.info?.let { vi ->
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

                if (vi.items != null) {
                    CarouselPicker(vi, Modifier.weight(1f).verticalScroll(rememberScrollState())) { sel ->
                        enqueueCarousel(ctx, vi, sel)
                        Toast.makeText(ctx, "Descargando ${sel.size} elemento(s)…", Toast.LENGTH_SHORT).show()
                    }
                    return@let
                }

                val formats = vi.formats.filter { !it.isStoryboard }
                val videos = formats.filter { it.isVideo }
                val audios = formats.filter { it.isAudioOnly }

                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { SectionHeader("Vídeo", vm.advVideo) { vm.advVideo = !vm.advVideo } }
                    if (vm.advVideo) {
                        item { AdvancedVideoPanel(videos) { f -> vm.download(f) } }
                    } else {
                        items(quickVideos(videos)) { p ->
                            FormatRow(Icons.Default.Movie, p.label, p.detail, p.size) { vm.download(p.fmt) }
                        }
                    }

                    item { SectionHeader("Audio (solo sonido)", vm.advAudio) { vm.advAudio = !vm.advAudio } }
                    if (vm.advAudio) {
                        item { AdvancedAudioPanel(audios) { f -> vm.download(f) } }
                    } else {
                        items(quickAudios(audios)) { p ->
                            FormatRow(Icons.Default.Audiotrack, p.label, p.detail, p.size) { vm.download(p.fmt) }
                        }
                    }
                }
            }

            if (vm.status.isNotEmpty()) {
                HorizontalDivider()
                Text(vm.status, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
            }
          }
        }
    }

    convertTarget?.let { item ->
        ConvertDialog(
            item = item,
            onDismiss = { convertTarget = null },
            onConfirm = { fmt ->
                convertTarget = null
                val src = DownloadLog.urlFor(ctx, item.name)
                if (src == null) {
                    histStatus = "No guardé el enlace original de este archivo; vuelve a descargarlo para convertir."
                } else {
                    histStatus = "Convirtiendo a $fmt…"
                    convert(scope, ctx, src, !item.isVideo, fmt, onDone = { histStatus = it; refresh() })
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryPills(selected: Filter, activeCount: Int, onSelect: (Filter) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected == Filter.ALL, { onSelect(Filter.ALL) }, { Text("Todos") })
        FilterChip(selected == Filter.VIDEO, { onSelect(Filter.VIDEO) }, { Text("Vídeos") })
        FilterChip(selected == Filter.MUSIC, { onSelect(Filter.MUSIC) }, { Text("Música") })
        FilterChip(selected == Filter.PHOTO, { onSelect(Filter.PHOTO) }, { Text("Fotos") })
        if (activeCount > 0) {
            Spacer(Modifier.weight(1f))
            Text("$activeCount en curso", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ProgressRow(task: DownloadProgress.Task) {
    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MediaThumb(kind = if (task.isAudio) MediaKind.AUDIO else MediaKind.VIDEO, uri = null)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Punto "en vivo" que late mientras la descarga está activa.
                    val pulse = rememberInfiniteTransition(label = "pulse")
                    val a by pulse.animateFloat(
                        initialValue = 0.35f, targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                        label = "pulseAlpha"
                    )
                    Box(Modifier.size(8.dp).alpha(a)
                        .background(MaterialTheme.colorScheme.primary, CircleShape))
                    Text(task.title, fontWeight = FontWeight.Medium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                if (task.indeterminate) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator({ task.pct / 100f }, Modifier.fillMaxWidth())
            }
            Text(if (task.indeterminate) "…" else "${task.pct}%",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Miniatura por tipo: vídeo (portada + play), foto (portada) o música
 *  (tarjeta con nota musical, misma huella para que no se vea vacía). */
@Composable
private fun MediaThumb(kind: MediaKind, uri: android.net.Uri?, name: String = "") {
    Box(
        Modifier.size(width = 92.dp, height = 56.dp)
            .clip(RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        val ctx = LocalContext.current
        // Fondo miel SIEMPRE: así ningún elemento queda en blanco aunque la
        // portada/fotograma no cargue (p.ej. vídeos .webm que Coil no sabe leer).
        Surface(color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxSize()) {}
        // Icono de reserva del tipo, por debajo de la miniatura.
        Icon(
            when (kind) {
                MediaKind.AUDIO -> Icons.Default.MusicNote
                MediaKind.IMAGE -> Icons.Default.Image
                MediaKind.VIDEO -> Icons.Default.Movie
            },
            contentDescription = null, modifier = Modifier.size(26.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer
        )
        // Portada preferida: la miniatura real de la fuente que guardamos al
        // descargar (vale para audio y vídeo). Si no está, reserva por tipo:
        // vídeo → fotograma a ~1s (evita el fotograma 0 en negro); foto → la imagen.
        val cover = remember(name) {
            name.takeIf { it.isNotEmpty() }
                ?.let { ThumbCache.file(ctx, it) }
                ?.takeIf { it.exists() && it.length() > 0 }
        }
        val model: Any? = when {
            cover != null -> cover
            kind == MediaKind.VIDEO && uri != null ->
                ImageRequest.Builder(ctx).data(uri).videoFrameMillis(1000)
                    .crossfade(true).build()
            kind == MediaKind.IMAGE && uri != null -> uri
            else -> null   // audio sin portada → se queda la nota musical
        }
        if (model != null) {
            AsyncImage(model = model, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        // Play siempre por encima en vídeos (sobre el fotograma o sobre el fondo).
        if (kind == MediaKind.VIDEO) {
            Icon(Icons.Default.PlayCircle, null, Modifier.size(30.dp),
                tint = Color.White.copy(alpha = 0.92f))
        }
    }
}

@Composable
private fun DownloadCard(
    item: DownloadItem,
    onPlay: () -> Unit, onSend: () -> Unit, onDelete: () -> Unit, onConvert: () -> Unit
) {
    ElevatedCard(onClick = onPlay, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MediaThumb(kind = item.kind, uri = item.uri, name = item.name)
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (item.size > 0) "${item.size / 1_000_000} MB" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OverflowMenu(onSend, onDelete, onConvert)
        }
    }
}

@Composable
private fun OverflowMenu(onSend: () -> Unit, onDelete: () -> Unit, onConvert: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Opciones") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Enviar") }, onClick = { open = false; onSend() })
            DropdownMenuItem(text = { Text("Convertir") }, onClick = { open = false; onConvert() })
            DropdownMenuItem(text = { Text("Borrar") }, onClick = { open = false; onDelete() })
        }
    }
}

@Composable
private fun ConvertDialog(item: DownloadItem, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val options = if (item.isVideo) VIDEO_OUT else AUDIO_OUT
    var sel by remember { mutableStateOf(options.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(sel) }) { Text("Convertir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        title = { Text("Convertir a…") },
        text = {
            Column {
                Text("Se reprocesa desde el enlace original.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                options.forEach { opt ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = sel == opt, onClick = { sel = opt })
                        Text(opt.uppercase())
                    }
                }
            }
        }
    )
}

private fun convert(
    scope: CoroutineScope, ctx: android.content.Context,
    url: String, audioOnly: Boolean, outFormat: String, onDone: (String) -> Unit
) {
    val appCtx = ctx.applicationContext
    val dir = File(appCtx.getExternalFilesDir(null), "dl").apply { mkdirs() }
    val pid = UUID.randomUUID().toString()
    scope.launch {
        try {
            withContext(Dispatchers.IO) {
                YtdlpEngine.download(appCtx, url, dir, null, audioOnly, true, outFormat, pid) { _, _, _ -> }
                val produced = dir.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") }
                    ?.maxByOrNull { it.lastModified() }
                if (produced != null) {
                    val name = produced.name
                    MediaStoreUtil.publish(appCtx, produced, isAudio = audioOnly)
                    DownloadLog.save(appCtx, name, url)
                    onDone("✅ Convertido: $name")
                } else onDone("No se pudo convertir.")
            }
        } catch (e: Exception) {
            onDone("Error al convertir: ${e.message?.take(200)}")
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
