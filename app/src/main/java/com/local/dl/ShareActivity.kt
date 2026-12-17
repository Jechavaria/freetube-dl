package com.local.dl

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.local.dl.engine.Extractor
import com.local.dl.engine.MediaInfo
import com.local.dl.ui.CarouselPicker
import com.local.dl.ui.Pick
import com.local.dl.ui.enqueueCarousel
import com.local.dl.ui.quickAudios
import com.local.dl.ui.quickVideos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Hoja flotante que aparece al compartir un enlace desde otra app (Instagram,
 * TikTok, YouTube…). Elige calidad, encola en el servicio y se cierra: vuelves
 * a la red social y la descarga sigue en segundo plano con su notificación.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = extractUrl(intent)
        if (url.isNullOrBlank()) { finish(); return }
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colorScheme = colors) {
                ShareSheet(url, onClose = { finish() })
            }
        }
    }

    private fun extractUrl(intent: Intent?): String? {
        val raw = intent?.getStringExtra(Intent.EXTRA_TEXT) ?: intent?.dataString ?: return null
        return Regex("https?://\\S+").find(raw)?.value ?: raw.trim()
    }
}

@Composable
private fun ShareSheet(url: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var info by remember { mutableStateOf<MediaInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(url) {
        try {
            info = withContext(Dispatchers.IO) { Extractor.getInfo(ctx.applicationContext, url) }
        } catch (e: Exception) {
            error = e.message?.take(200) ?: "no se pudo resolver"
        }
    }

    fun enqueue(p: Pick) {
        val vi = info ?: return
        DownloadService.enqueue(ctx, vi.webpageUrl, p.fmt.isAudioOnly, p.fmt.height, p.fmt.abr)
        Toast.makeText(ctx, "En cola — mira la notificación", Toast.LENGTH_SHORT).show()
        onClose()
    }

    Box(Modifier.fillMaxSize()) {
        // Oscurecido que deja ver la app de atrás; tocar fuera cierra.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable { onClose() })

        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            tonalElevation = 3.dp
        ) {
            Column(
                Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.align(Alignment.CenterHorizontally)
                        .padding(bottom = 4.dp).size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
                Text("FreeTube DL", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)

                when {
                    error != null -> {
                        Text("No se pudo resolver el enlace:\n$error",
                            style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Cerrar") }
                    }
                    info == null -> {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 12.dp)) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text("Resolviendo formatos…")
                        }
                    }
                    else -> {
                        val vi = info!!
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val thumb = vi.thumbnail
                            if (!thumb.isNullOrBlank()) {
                                AsyncImage(model = thumb, contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 96.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(8.dp)))
                            }
                            Text(vi.title ?: "(sin título)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium, maxLines = 2,
                                modifier = Modifier.weight(1f))
                        }

                        if (vi.items != null) {
                            CarouselPicker(vi) { sel ->
                                enqueueCarousel(ctx, vi, sel)
                                Toast.makeText(ctx, "Descargando ${sel.size} elemento(s)…",
                                    Toast.LENGTH_SHORT).show()
                                onClose()
                            }
                        } else {
                            val formats = vi.formats.filter { !it.isStoryboard }
                            val vids = quickVideos(formats.filter { it.isVideo })
                            val auds = quickAudios(formats.filter { it.isAudioOnly })

                            if (vids.isNotEmpty()) {
                                Text("Vídeo", style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary)
                                vids.forEach { SheetRow(Icons.Default.Movie, it) { enqueue(it) } }
                            }
                            if (auds.isNotEmpty()) {
                                Text("Audio", style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary)
                                auds.forEach { SheetRow(Icons.Default.Audiotrack, it) { enqueue(it) } }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, p: Pick, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null)
            Column(Modifier.weight(1f)) {
                Text(p.label, fontWeight = FontWeight.Medium)
                if (p.detail.isNotBlank())
                    Text(p.detail, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(p.size, style = MaterialTheme.typography.bodySmall)
        }
    }
}
