package com.juandev.otobit.presentation.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.juandev.otobit.domain.model.PlayerBackground

/** Full-size backdrop for the player: blurred artwork, a primaryContainer gradient, or a plain surface. */
@Composable
fun ArtworkBackdrop(background: PlayerBackground, artworkUri: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    when {
        background == PlayerBackground.BLUR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> Box(modifier.fillMaxSize()) {
            AsyncImage(
                model = artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(80.dp),
            )
            Box(Modifier.fillMaxSize().background(colors.surface.copy(alpha = 0.45f)))
        }
        background == PlayerBackground.PLAIN -> Box(modifier.fillMaxSize().background(colors.surface))
        // Gradient, and Blur on Android 11 where blur is not available.
        else -> Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface))))
    }
}
