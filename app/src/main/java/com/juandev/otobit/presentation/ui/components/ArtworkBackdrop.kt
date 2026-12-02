package com.juandev.otobit.presentation.ui.components

import com.juandev.otobit.presentation.ui.theme.COLOR_CHANGE_MS
import coil3.toBitmap
import coil3.request.SuccessResult
import coil3.imageLoader
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.Image
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Size
import com.juandev.otobit.domain.model.PlayerBackground

/**
 * Full-size backdrop for the player: blurred artwork, a primaryContainer gradient, or a plain surface.
 * [immersive] (the player) makes the blur the cover's own colors, darkened by a fixed black scrim so white content
 * always reads, and crossfades between songs; wrap the content in [OnArtworkTheme].
 */
@Composable
fun ArtworkBackdrop(background: PlayerBackground, artworkUri: String?, modifier: Modifier = Modifier, immersive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    when {
        background == PlayerBackground.BLUR && immersive -> Box(modifier.fillMaxSize().background(colors.surfaceContainer)) {
            val context = LocalContext.current
            val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            // The next cover is loaded first and only then faded in, over the one on screen: never through an empty frame.
            var shown by remember { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(artworkUri) {
                // Android 11 has no Modifier.blur: a tiny bitmap scaled up with filtering is still blurred art.
                val request = ImageRequest.Builder(context).data(artworkUri).size(if (canBlur) Size(256, 256) else Size(32, 32)).build()
                shown = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
            }
            Crossfade(shown, animationSpec = if (rememberReducedMotion()) snap() else tween(COLOR_CHANGE_MS, easing = FastOutSlowInEasing), label = "backdrop") { bitmap ->
                if (bitmap != null) Image(
                    bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize().then(if (canBlur) Modifier.blur(48.dp) else Modifier),
                )
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(0.4f), Color.Black.copy(0.55f), Color.Black.copy(0.78f)))))
        }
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

private val LocalPlainColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

/** White content over an [immersive][ArtworkBackdrop] blur (also for components that read onSurface themselves). */
@Composable
fun OnArtworkTheme(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) return content()
    val plain = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalPlainColorScheme provides plain, LocalContentColor provides Color.White) {
        MaterialTheme(colorScheme = plain.copy(onSurface = Color.White, onSurfaceVariant = Color.White.copy(alpha = 0.72f), primary = Color.White, onPrimary = Color.Black.copy(alpha = 0.87f)), content = content)
    }
}

/** Menus and dialogs opened from inside [OnArtworkTheme] keep the regular theme: they sit on their own surface. */
@Composable
fun PlainTheme(content: @Composable () -> Unit) {
    val plain = LocalPlainColorScheme.current ?: return content()
    CompositionLocalProvider(LocalContentColor provides plain.onSurface) { MaterialTheme(colorScheme = plain, content = content) }
}
