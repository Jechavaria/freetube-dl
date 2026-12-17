package com.local.dl.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.local.dl.engine.MediaFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(modifier: Modifier = Modifier, initialUrl: String = "") {
    val vm: HomeViewModel = viewModel()
    val ctx = LocalContext.current

    // Enlace compartido desde otra app: lo cargo y busco formatos automáticamente.
    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            vm.url = initialUrl
            vm.search()
        }
    }

    Column(
        modifier.padding(horizontal = 16.dp).fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = vm.url, onValueChange = { vm.url = it },
            label = { Text("Pega el enlace del vídeo") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = { vm.search() },
            enabled = vm.url.isNotBlank() && !vm.loading, modifier = Modifier.fillMaxWidth()
        ) { Text(if (vm.loading) "Resolviendo…" else "Buscar formatos") }

        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())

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
            AnimatedVisibility(vm.progress > 0f) {
                LinearProgressIndicator({ vm.progress }, Modifier.fillMaxWidth())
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
