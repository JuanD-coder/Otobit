package com.juandev.otobit.core.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.ktx.themeColors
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

/** Picks a Material seed color from a song's artwork (Material Color Utilities quantizer + score). */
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
                    it.image.toBitmap().asImageBitmap()
                        .themeColors(fallback = Color.Unspecified)
                        .first()
                        .takeIf { color -> color != Color.Unspecified }
                }
            }.getOrNull()
        }
        cache[artworkUri] = seed
        return seed
    }

    private companion object {
        const val SAMPLE_SIZE_PX = 128
    }
}
