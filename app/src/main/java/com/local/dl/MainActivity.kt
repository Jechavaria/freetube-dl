package com.local.dl

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.local.dl.ui.DownloadsScreen
import com.local.dl.ui.HomeScreen
import com.local.dl.ui.StatusScreen

class MainActivity : ComponentActivity() {
    private val sharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotifications()
        sharedUrl.value = extractSharedUrl(intent)
        setContent { AppRoot(sharedUrl.value) }
    }

    // Enlace compartido con la app ya abierta (singleTask).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUrl(intent)?.let { sharedUrl.value = it }
    }

    private fun requestNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent == null) return null
        val raw = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return null
        // El texto compartido puede traer palabras alrededor: saco el primer enlace.
        return Regex("https?://\\S+").find(raw)?.value ?: raw.trim()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppRoot(sharedUrl: String?) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val colors = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialTheme(colorScheme = colors) {
        var tab by remember { mutableIntStateOf(0) }
        LaunchedEffect(sharedUrl) { if (!sharedUrl.isNullOrBlank()) tab = 0 }
        Scaffold(
            topBar = {
                TopAppBar(title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(when (tab) { 0 -> "FreeTube DL"; 1 -> "Mis descargas"; else -> "Estados" })
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                })
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Download, null) },
                        label = { Text("Descargar") }
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.VideoLibrary, null) },
                        label = { Text("Descargas") }
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.PhotoLibrary, null) },
                        label = { Text("Estados") }
                    )
                }
            }
        ) { pad ->
            when (tab) {
                0 -> HomeScreen(Modifier.padding(pad), sharedUrl ?: "")
                1 -> DownloadsScreen(Modifier.padding(pad))
                else -> StatusScreen(Modifier.padding(pad))
            }
        }
    }
}
