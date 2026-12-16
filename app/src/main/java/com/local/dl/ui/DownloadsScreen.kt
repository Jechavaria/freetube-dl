package com.local.dl.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.local.dl.PlayerActivity
import com.local.dl.engine.DownloadItem
import com.local.dl.engine.DownloadLog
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

@Composable
fun DownloadsScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<DownloadItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var convertTarget by remember { mutableStateOf<DownloadItem?>(null) }

    fun refresh() {
        scope.launch {
            items = withContext(Dispatchers.IO) { MediaStoreUtil.listDownloads(ctx) }
            loaded = true
        }
    }
    LaunchedEffect(Unit) { refresh() }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        if (loaded && items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aún no has descargado nada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.uri.toString() }) { item ->
                    DownloadCard(
                        item = item,
                        onPlay = {
                            ctx.startActivity(Intent(ctx, PlayerActivity::class.java).setData(item.uri))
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
                                }
                                status = "Borrado: ${item.name}"
                                refresh()
                            }
                        },
                        onConvert = { convertTarget = item }
                    )
                }
            }
        }
        if (status.isNotEmpty()) {
            HorizontalDivider()
            Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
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
                    status = "No guardé el enlace original de este archivo; vuelve a descargarlo para convertir."
                } else {
                    status = "Convirtiendo a $fmt…"
                    convert(scope, ctx, src, !item.isVideo, fmt,
                        onDone = { status = it; refresh() })
                }
            }
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadItem,
    onPlay: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
    onConvert: () -> Unit
) {
    ElevatedCard(onClick = onPlay, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(contentAlignment = Alignment.Center) {
                if (item.isVideo) {
                    AsyncImage(
                        model = item.uri, contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 92.dp, height = 52.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Icon(Icons.Default.PlayCircle, null)
                } else {
                    Icon(Icons.Default.Audiotrack, null, Modifier.size(40.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 2)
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
                    MediaStoreUtil.publish(appCtx, produced)
                    DownloadLog.save(appCtx, name, url)
                    onDone("✅ Convertido: $name")
                } else onDone("No se pudo convertir.")
            }
        } catch (e: Exception) {
            onDone("Error al convertir: ${e.message?.take(200)}")
        }
    }
}
