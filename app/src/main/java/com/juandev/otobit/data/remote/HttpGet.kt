package com.juandev.otobit.data.remote

import com.juandev.otobit.data.files.copyToFileAtomically
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

private fun OkHttpClient.open(url: String, language: String? = null) = newCall(
    Request.Builder().url(url).header("User-Agent", MusicBrainzClient.USER_AGENT)
        .apply { language?.let { header("Accept-Language", it) } }.build()
).execute()

/** Body of a 2xx GET with Otobit's User-Agent. Blocking; failures (including HTTP errors) are [IOException]. */
internal fun OkHttpClient.getString(url: String, language: String? = null): String = open(url, language).use { r ->
    if (!r.isSuccessful) throw IOException("HTTP ${r.code} for ${r.request.url.host}")
    r.body?.string() ?: throw IOException("Empty response")
}

/** Saves a 2xx GET into [target] atomically (a failed download keeps the previous file). Blocking. */
internal fun OkHttpClient.download(url: String, target: File) {
    val r = open(url)
    try {
        val body = r.body
        if (!r.isSuccessful || body == null) throw IOException("HTTP ${r.code} for ${r.request.url.host}")
        body.byteStream().copyToFileAtomically(target)
    } finally {
        r.close()
    }
}
