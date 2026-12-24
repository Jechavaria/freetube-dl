package com.local.dl.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File

/**
 * Actualizador por GitHub Releases (sin servidor propio): consulta la última
 * release del repo, y si su versión es más nueva que la instalada, ofrece
 * descargar el APK y lanzar el instalador del sistema (como SnapTube).
 *
 * Requiere que el móvil permita "instalar apps de fuentes desconocidas" para
 * FreeTube DL (el sistema lo pide la primera vez; es un permiso por app).
 */
object Updater {

    // Repo público. Si algún día cambia el usuario/repo, se cambia aquí.
    private const val API =
        "https://api.github.com/repos/Jechavaria/freetube-dl/releases/latest"

    data class Release(
        val versionName: String,   // sin la 'v' del tag
        val notes: String,
        val apkUrl: String,
        val apkName: String,
    )

    /** Última release si es MÁS NUEVA que [currentVersionName]; si no, null. */
    fun checkNewer(currentVersionName: String): Release? {
        val rel = fetchLatest() ?: return null
        return if (isNewer(rel.versionName, currentVersionName)) rel else null
    }

    fun fetchLatest(): Release? = try {
        val req = okhttp3.Request.Builder().url(API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "FreeTubeDL")
            .build()
        NewPipeEngine.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val root = JSONObject(resp.body?.string() ?: return null)
            val tag = root.optString("tag_name").trimStart('v', 'V').trim()
            if (tag.isBlank()) return null
            val notes = root.optString("body").trim()
            val assets = root.optJSONArray("assets") ?: return null
            var url: String? = null
            var name = "FreeTubeDL.apk"
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val n = a.optString("name")
                if (n.endsWith(".apk", true)) {
                    url = a.optString("browser_download_url"); name = n; break
                }
            }
            url?.let { Release(tag, notes, it, name) }
        }
    } catch (_: Exception) { null }

    /**
     * Descarga el APK a la caché. Reporta progreso 0..100 (o -1 si no se sabe el
     * tamaño). Devuelve el archivo o null si falla.
     */
    fun download(ctx: Context, rel: Release, onProgress: (Int) -> Unit): File? = try {
        val out = File(ctx.cacheDir, "update.apk")
        if (out.exists()) out.delete()
        val req = okhttp3.Request.Builder().url(rel.apkUrl)
            .header("User-Agent", "FreeTubeDL").build()
        NewPipeEngine.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body ?: return null
            val total = body.contentLength()
            body.byteStream().use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    var n: Int
                    while (input.read(buf).also { n = it } >= 0) {
                        o.write(buf, 0, n)
                        read += n
                        onProgress(if (total > 0) ((read * 100) / total).toInt() else -1)
                    }
                }
            }
        }
        out
    } catch (_: Exception) { null }

    /** Lanza el instalador del sistema para el APK descargado. */
    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    /** semver 0.MINOR.PATCH: ¿[candidate] es mayor que [current]? */
    private fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate)
        val b = parse(current)
        for (i in 0 until 3) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    private fun parse(v: String): IntArray {
        val parts = v.trim().split(".", "-", "+", " ")
        return IntArray(3) { parts.getOrNull(it)?.toIntOrNull() ?: 0 }
    }
}
