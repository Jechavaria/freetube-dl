package com.local.dl.engine

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Guarda el enlace de origen de cada archivo descargado (nombre -> URL),
 * para poder "Convertir" (reprocesar desde el origen) más tarde.
 */
object DownloadLog {
    private fun file(context: Context) = File(context.filesDir, "sources.json")

    @Synchronized
    fun save(context: Context, fileName: String, url: String) {
        val f = file(context)
        val json = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrDefault(JSONObject())
        else JSONObject()
        json.put(fileName, url)
        f.writeText(json.toString())
    }

    @Synchronized
    fun urlFor(context: Context, fileName: String): String? {
        val f = file(context)
        if (!f.exists()) return null
        return runCatching { JSONObject(f.readText()).optString(fileName, null) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
    }
}
