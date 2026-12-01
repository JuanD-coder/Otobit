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

/** Picks a Material seed color from a song's artwork (Material Color Utilities quantizer + score). */
@Singleton
class ArtworkColorExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cache = HashMap<String, Color?>()

    /** Null when there is no artwork or it has no usable color. */
    suspend fun seedColor(artworkUri: String?): Color? {
        if (artworkUri == null) return null
        cache[artworkUri]?.let { return it }
        val request = ImageRequest.Builder(context)
            .data(artworkUri)
            .size(SAMPLE_SIZE_PX)
            .allowHardware(false) // pixels must be readable
            .build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        val seed = withContext(Dispatchers.Default) {
            result.image.toBitmap().asImageBitmap()
                .themeColors(fallback = Color.Unspecified)
                .first()
                .takeIf { it != Color.Unspecified }
        }
        cache[artworkUri] = seed
        return seed
    }

    private companion object {
        const val SAMPLE_SIZE_PX = 128
    }
}
