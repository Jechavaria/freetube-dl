package com.local.dl.engine

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/** Downloader de NewPipe respaldado por OkHttp (solo para las llamadas de extracción). */
class NpDownloader(private val client: OkHttpClient) : Downloader() {

    override fun execute(request: Request): Response {
        val url = request.url()
        val body = request.dataToSend()?.toRequestBody(null, 0, request.dataToSend()!!.size)

        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(url)
            .header("User-Agent", USER_AGENT)

        for ((name, values) in request.headers()) {
            if (values.size > 1) {
                builder.removeHeader(name)
                for (v in values) builder.addHeader(name, v)
            } else if (values.size == 1) {
                builder.header(name, values[0])
            }
        }

        val resp = client.newCall(builder.build()).execute()
        if (resp.code == 429) {
            resp.close()
            throw ReCaptchaException("reCaptcha Challenge requested", url)
        }
        val responseBody = resp.body?.string()
        val latestUrl = resp.request.url.toString()
        return Response(resp.code, resp.message, resp.headers.toMultimap(), responseBody, latestUrl)
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
