package com.local.dl.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.local.dl.PlayerActivity
import com.local.dl.engine.StatusRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StatusScreen(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasAccess by remember { mutableStateOf(StatusRepo.hasAccess(ctx)) }
    var items by remember { mutableStateOf<List<StatusRepo.StatusItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<StatusRepo.StatusItem?>(null) }

    fun refresh() {
        scope.launch {
            items = withContext(Dispatchers.IO) { StatusRepo.list(ctx) }
            loaded = true
        }
    }

    fun saveItem(item: StatusRepo.StatusItem) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { StatusRepo.save(ctx, item) != null }
            Toast.makeText(ctx, if (ok) "Guardado en la galería" else "No se pudo guardar",
                Toast.LENGTH_SHORT).show()
        }
    }

    fun shareItem(item: StatusRepo.StatusItem) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (item.isVideo) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, item.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Compartir con"))
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            StatusRepo.saveTree(ctx, uri)
            hasAccess = true
            refresh()
        }
    }

    LaunchedEffect(hasAccess) { if (hasAccess) refresh() }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        if (!hasAccess) {
            GrantAccess { picker.launch(StatusRepo.initialTreeUri()) }
        } else if (loaded && items.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text("No hay estados ahora mismo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text("Ábrelos primero en WhatsApp y vuelve aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { picker.launch(StatusRepo.initialTreeUri()) }) {
                    Text("Cambiar carpeta")
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.uri.toString() }) { item ->
                    StatusCell(
                        item = item,
                        onOpen = {
                            if (item.isVideo)
                                ctx.startActivity(Intent(ctx, PlayerActivity::class.java).setData(item.uri))
                            else viewer = item
                        },
                        onSave = { saveItem(item) },
                        onShare = { shareItem(item) }
                    )
                }
            }
        }
    }

    viewer?.let { item ->
        ImageViewer(
            item = item,
            onDismiss = { viewer = null },
            onSave = { saveItem(item) },
            onShare = { shareItem(item) }
        )
    }
}

@Composable
private fun ImageViewer(
    item: StatusRepo.StatusItem,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val transform = rememberTransformableState { zoom, pan, _ ->
            scale = (scale * zoom).coerceIn(1f, 5f)
            offset = if (scale > 1f) offset + pan else Offset.Zero
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black)
                .clickable(indication = null,
                    interactionSource = remember { MutableInteractionSource() }) { onDismiss() }
        ) {
            AsyncImage(
                model = item.uri, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale, scaleY = scale,
                        translationX = offset.x, translationY = offset.y
                    )
                    .transformable(transform)
            )
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                FilledTonalButton(onClick = onShare) {
                    Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Compartir")
                }
                Spacer(Modifier.width(12.dp))
                FilledTonalButton(onClick = onSave) {
                    Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp)); Text("Guardar")
                }
            }
        }
    }
}

@Composable
private fun GrantAccess(onGrant: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Text("Estados de WhatsApp", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text("Para ver y guardar los estados, dale acceso a la carpeta donde WhatsApp los guarda. " +
            "En el selector que abre, pulsa «Usar esta carpeta» y «Permitir».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onGrant) { Text("Dar acceso a Estados") }
    }
}

@Composable
private fun StatusCell(
    item: StatusRepo.StatusItem,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    ElevatedCard(onClick = onOpen, shape = RoundedCornerShape(12.dp)) {
        Column {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                AsyncImage(model = item.uri, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (item.isVideo) {
                    Icon(Icons.Default.PlayCircle, null, tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(42.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Compartir") }
                IconButton(onClick = onSave) { Icon(Icons.Default.Download, "Guardar") }
            }
        }
    }
}
