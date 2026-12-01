package com.juandev.otobit.data.remote

import android.content.Context
import com.juandev.otobit.domain.repository.CoverDownloader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject

class OkHttpCoverDownloader @Inject constructor(
    private val http: OkHttpClient,
    @ApplicationContext private val context: Context,
) : CoverDownloader {

    override suspend fun download(url: String): File = withContext(Dispatchers.IO) {
        val target = File.createTempFile("cover", ".img", context.cacheDir)
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful || body == null) throw IOException("Cover download failed: ${response.code}")
                body.byteStream().use { src -> target.outputStream().use { src.copyTo(it) } }
            }
            target
        } catch (e: Exception) {
            target.delete()
            throw if (e is IOException) e else IOException(e)
        }
    }
}
