package com.local.dl

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.local.dl.engine.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.local.dl.ui.theme.FreeTubeTheme
import com.local.dl.ui.theme.ThemeMode
import com.local.dl.ui.theme.ThemePrefs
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
    var themeMode by remember { mutableStateOf(ThemePrefs.load(ctx)) }
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    FreeTubeTheme(darkTheme = dark) {
        var tab by remember { mutableIntStateOf(0) }
        LaunchedEffect(sharedUrl) { if (!sharedUrl.isNullOrBlank()) tab = 0 }

        // ----- Actualizaciones por GitHub Releases -----
        val scope = rememberCoroutineScope()
        var update by remember { mutableStateOf<Updater.Release?>(null) }
        var checking by remember { mutableStateOf(false) }
        var dlPct by remember { mutableStateOf<Int?>(null) }   // null = no descargando

        fun runCheck(manual: Boolean) {
            if (checking) return
            checking = true
            scope.launch {
                val rel = withContext(Dispatchers.IO) {
                    Updater.checkNewer(BuildConfig.VERSION_NAME)
                }
                checking = false
                if (rel != null) update = rel
                else if (manual) Toast.makeText(ctx, "Ya tienes la última versión", Toast.LENGTH_SHORT).show()
            }
        }

        // Comprobación automática una vez al día, al abrir.
        LaunchedEffect(Unit) {
            val prefs = ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
            val last = prefs.getLong("lastCheck", 0L)
            val now = System.currentTimeMillis()
            if (now - last > 24 * 60 * 60 * 1000L) {
                prefs.edit().putLong("lastCheck", now).apply()
                runCheck(manual = false)
            }
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val accent = MaterialTheme.colorScheme.primary
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (tab == 0) {
                                Icon(
                                    painterResource(R.drawable.ic_launcher_monochrome),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            // Wordmark con acento: "FreeTube" + "DL" en color de marca.
                            Text(buildAnnotatedString {
                                if (tab == 0) {
                                    append("FreeTube")
                                    withStyle(SpanStyle(
                                        color = accent,
                                        fontWeight = FontWeight.Bold
                                    )) { append(" DL") }
                                } else append("Estados")
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            themeMode = when (themeMode) {
                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.DARK -> ThemeMode.SYSTEM
                            }
                            ThemePrefs.save(ctx, themeMode)
                        }) {
                            // Crossfade al cambiar de modo: el sol/luna/auto se funde.
                            Crossfade(targetState = themeMode, label = "themeIcon") { mode ->
                                Icon(
                                    imageVector = when (mode) {
                                        ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                        ThemeMode.LIGHT -> Icons.Default.LightMode
                                        ThemeMode.DARK -> Icons.Default.DarkMode
                                    },
                                    contentDescription = when (mode) {
                                        ThemeMode.SYSTEM -> "Tema: sistema (toca para claro)"
                                        ThemeMode.LIGHT -> "Tema: claro (toca para oscuro)"
                                        ThemeMode.DARK -> "Tema: oscuro (toca para sistema)"
                                    }
                                )
                            }
                        }
                        // Menú: buscar actualizaciones manualmente.
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Más opciones")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (checking) "Buscando…" else "Buscar actualizaciones") },
                                leadingIcon = { Icon(Icons.Default.SystemUpdate, null) },
                                enabled = !checking,
                                onClick = { menu = false; runCheck(manual = true) }
                            )
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Download, null) },
                        label = { Text("Descargas") }
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.PhotoLibrary, null) },
                        label = { Text("Estados") }
                    )
                }
            }
        ) { pad ->
            Crossfade(targetState = tab, label = "tab") { t ->
                when (t) {
                    0 -> HomeScreen(Modifier.padding(pad), sharedUrl ?: "")
                    else -> StatusScreen(Modifier.padding(pad))
                }
            }
        }

        // ----- Diálogo de actualización -----
        val rel = update
        if (rel != null) {
            val pct = dlPct
            if (pct == null) {
                // Aviso: hay versión nueva. Pregunta si descargar.
                AlertDialog(
                    onDismissRequest = { update = null },
                    icon = { Icon(Icons.Default.SystemUpdate, null) },
                    title = { Text("Actualización disponible") },
                    text = {
                        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                            Text("Versión ${rel.versionName} (tienes la ${BuildConfig.VERSION_NAME}).")
                            if (rel.notes.isNotBlank()) {
                                Spacer(Modifier.size(10.dp))
                                Text(rel.notes, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            dlPct = -1
                            scope.launch {
                                val apk = withContext(Dispatchers.IO) {
                                    Updater.download(ctx, rel) { p -> dlPct = p }
                                }
                                if (apk != null) {
                                    Updater.install(ctx, apk)
                                } else {
                                    Toast.makeText(ctx, "No se pudo descargar la actualización", Toast.LENGTH_LONG).show()
                                }
                                update = null
                                dlPct = null
                            }
                        }) { Text("Descargar e instalar") }
                    },
                    dismissButton = {
                        TextButton(onClick = { update = null }) { Text("Ahora no") }
                    }
                )
            } else {
                // Descargando: diálogo no cancelable con progreso.
                AlertDialog(
                    onDismissRequest = { },
                    title = { Text("Descargando actualización") },
                    text = {
                        Column {
                            if (pct >= 0) {
                                LinearProgressIndicator(
                                    progress = { pct / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("$pct %")
                            } else {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            }
                        }
                    },
                    confirmButton = {}
                )
            }
        }
    }
}
