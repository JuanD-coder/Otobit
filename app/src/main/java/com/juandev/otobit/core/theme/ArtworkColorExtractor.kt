package com.juandev.otobit.core.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Where the app theme gets a seed color for a song's artwork. */
fun interface ArtworkSeedSource {
    /** Null when there is no artwork or it has no usable color. */
    suspend fun seedColor(artworkUri: String?): Color?
}

/** Picks a seed color from a song's artwork (Material Color Utilities quantizer, area-weighted: see [pickSeed]). */
@Singleton
class ArtworkColorExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) : ArtworkSeedSource {
    private val cache = HashMap<String, Color?>()

    override suspend fun seedColor(artworkUri: String?): Color? {
        if (artworkUri == null) return null
        if (cache.containsKey(artworkUri)) return cache[artworkUri]
        val request = ImageRequest.Builder(context)
            .data(artworkUri)
            .size(SAMPLE_SIZE_PX)
            .allowHardware(false) // pixels must be readable
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult
        // A broken image must never take the app theme down: no seed means the fallback palette.
        val seed = result?.let {
            runCatching {
                withContext(Dispatchers.Default) {
                    val bitmap = it.image.toBitmap()
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    pickSeed(pixels)?.let { argb -> Color(argb) }
                }
            }.getOrNull()
        }
        // A MediaStore album-art URI keeps its address when the file's cover changes, so only files we own are cached.
        if (!artworkUri.startsWith("content:")) cache[artworkUri] = seed
        return seed
    }

    private companion object {
        const val SAMPLE_SIZE_PX = 128
    }
}
