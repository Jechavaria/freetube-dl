package com.local.dl.engine

import android.content.Context

/**
 * Extractor propio de Threads (Meta). yt-dlp no soporta Threads: a un cliente
 * anónimo normal Meta le devuelve un cascarón vacío y carga el medio por GraphQL
 * autenticado. Pero a los crawlers reconocidos (facebookexternalhit, etc.) sí les
 * renderiza los metadatos Open Graph del post, con URLs directas de fbcdn.
 *
 * Estrategia: pedir la página como crawler, parsear og:video/og:image y bajar el
 * medio directo (reusa la ruta de imagen/vídeo directo del servicio de descargas).
 *
 * Límite honesto: OG expone el medio principal (post de 1 foto o 1 vídeo = perfecto;
 * de un carrusel baja la primera foto). El carrusel completo exige el GraphQL con
 * sesión, que Meta mantiene cerrado.
 */
object ThreadsEngine {

    // UA de crawler: así Meta server-renderiza las etiquetas Open Graph del post.
    private const val CRAWLER_UA =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"

    fun supports(url: String): Boolean = try {
        val host = java.net.URI(url).host?.lowercase() ?: ""
        host == "threads.net" || host == "threads.com" ||
            host.endsWith(".threads.net") || host.endsWith(".threads.com")
    } catch (e: Exception) {
        false
    }

    fun getInfo(context: Context, url: String): MediaInfo {
        val html = fetchAsCrawler(url)
        // OkHttp sigue redirecciones (los enlaces /share/… acaban en /@user/post/CODE).
        val video = og(html, "og:video:secure_url") ?: og(html, "og:video:url") ?: og(html, "og:video")
        val image = og(html, "og:image")
        val titleRaw = og(html, "og:title") ?: "threads"
        val title = decodeEntities(titleRaw).replace("\n", " ").trim().ifBlank { "threads" }

        val item = when {
            !video.isNullOrBlank() -> CarouselItem(
                index = 1, thumbnail = image, isImage = false, videoUrl = video,
            )
            !image.isNullOrBlank() -> CarouselItem(
                index = 1, thumbnail = image, isImage = true, imageUrl = image,
            )
            else -> throw IllegalStateException(
                "Threads no devolvió medio para este enlace (¿post privado, solo texto o varias fotos?)."
            )
        }
        return MediaInfo(
            title = title, thumbnail = image, webpageUrl = url,
            native = false, items = listOf(item),
        )
    }

    private fun fetchAsCrawler(url: String): String {
        val req = okhttp3.Request.Builder().url(url)
            .header("User-Agent", CRAWLER_UA)
            .header("Accept", "text/html,application/xhtml+xml")
            .build()
        NewPipeEngine.http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("Threads HTTP ${resp.code}")
            return resp.body?.string() ?: throw java.io.IOException("Threads: respuesta vacía")
        }
    }

    /** Extrae el content de <meta property="PROP" content="..."> (orden de atributos indiferente). */
    private fun og(html: String, prop: String): String? {
        val p = Regex.escape(prop)
        // property antes de content
        Regex("""<meta[^>]+property=["']$p["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let { return decodeEntities(it).takeIf { s -> s.isNotBlank() } }
        // content antes de property
        Regex("""<meta[^>]+content=["']([^"']*)["'][^>]+property=["']$p["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)?.let { return decodeEntities(it).takeIf { s -> s.isNotBlank() } }
        return null
    }

    /**
     * Las URLs de fbcdn vienen con los '&' escapados como '&amp;' dentro del meta.
     * Sin desescapar, la firma de la URL se rompe y da 403. Imprescindible.
     */
    private fun decodeEntities(s: String): String {
        if ('&' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '&') {
                val end = s.indexOf(';', i)
                if (end in (i + 1)..(i + 10)) {
                    val ent = s.substring(i + 1, end)
                    val rep: String? = when {
                        ent == "amp" -> "&"
                        ent == "lt" -> "<"
                        ent == "gt" -> ">"
                        ent == "quot" -> "\""
                        ent == "apos" || ent == "#39" -> "'"
                        ent.startsWith("#x") || ent.startsWith("#X") ->
                            ent.substring(2).toIntOrNull(16)?.let { cp -> String(Character.toChars(cp)) }
                        ent.startsWith("#") ->
                            ent.substring(1).toIntOrNull()?.let { cp -> String(Character.toChars(cp)) }
                        else -> null
                    }
                    if (rep != null) { sb.append(rep); i = end + 1; continue }
                }
            }
            sb.append(c); i++
        }
        return sb.toString()
    }
}
