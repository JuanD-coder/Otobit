package com.juandev.otobit.presentation.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.presentation.screens.player.LyricLineItem
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.OnArtworkTheme
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import com.juandev.otobit.presentation.ui.components.toShape
import kotlinx.coroutines.delay

/**
 * The player and the library in small, with the settings as they are now. The colors come from the theme, which the
 * settings change at once, so only the background and the shapes have to be passed on.
 */
@Composable
internal fun AppearancePreview(settings: ThemeSettings, song: QueueItem?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(272.dp).clearAndSetSemantics { contentDescription = "Preview of the player and the library with these settings" },
        Arrangement.spacedBy(12.dp),
    ) {
        Phone(Modifier.weight(1f)) {
            ArtworkBackdrop(settings.playerBackground, song?.artworkUri, immersive = true)
            OnArtworkTheme(enabled = settings.playerBackground == PlayerBackground.BLUR) { PlayerMock(song) }
        }
        Phone(Modifier.weight(1f)) { LibraryMock(settings, song) }
    }
}

@Composable
private fun Phone(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.fillMaxSize().clip(shape).background(colors.surface).border(2.dp, colors.outlineVariant, shape), content = content)
}

@Composable
private fun PlayerMock(song: QueueItem?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArtworkImage(song?.artworkUri, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(18.dp))
        Text(song?.title ?: "Song title", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Bar(colors.onSurface.copy(alpha = 0.25f), 1f, 4.dp) { Bar(colors.primary, 0.45f, 4.dp) }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            listOf(R.drawable.ic_chunky_skip_previous to 1f, R.drawable.ic_chunky_play to 1.6f, R.drawable.ic_chunky_skip_next to 1f).forEach { (icon, weight) ->
                val main = weight > 1f
                Box(Modifier.weight(weight).height(38.dp).clip(RoundedCornerShape(14.dp)).background(if (main) colors.primary else colors.onSurface.copy(alpha = 0.12f)), Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null, tint = if (main) colors.onPrimary else colors.onSurface, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun LibraryMock(settings: ThemeSettings, song: QueueItem?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerHigh).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            listOf(colors.primaryContainer to colors.onPrimaryContainer, colors.secondaryContainer to colors.onSecondaryContainer, colors.tertiaryContainer to colors.onTertiaryContainer).forEach { (back, ink) ->
                Box(Modifier.weight(1f).aspectRatio(1f).clip(settings.artistShape.toShape()).background(back), Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_chunky_artist), contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                }
            }
        }
        repeat(2) { i ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i == 0) colors.primaryContainer else Color.Transparent).padding(5.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                if (i == 0) ArtworkImage(song?.artworkUri, Modifier.size(26.dp), RoundedCornerShape(8.dp))
                else Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceContainerHighest))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Bar(if (i == 0) colors.onPrimaryContainer else colors.onSurface, 0.8f, 5.dp)
                    Bar((if (i == 0) colors.onPrimaryContainer else colors.onSurfaceVariant).copy(alpha = 0.5f), 0.5f, 4.dp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainer).padding(4.dp), Arrangement.SpaceBetween) {
            listOf(R.drawable.ic_chunky_home, R.drawable.ic_chunky_songs, R.drawable.ic_chunky_albums_outline, R.drawable.ic_chunky_playlists_outline).forEachIndexed { i, icon ->
                Box(Modifier.width(34.dp).height(26.dp).clip(CircleShape).background(if (i == 0) colors.primaryContainer else Color.Transparent), Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null, tint = if (i == 0) colors.onPrimaryContainer else colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** A line of text or a progress bar, drawn as a rounded bar. */
@Composable
private fun Bar(color: Color, fraction: Float, height: Dp, content: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth(fraction).height(height).clip(CircleShape).background(color), content = content)
}

private const val LINE_MS = 3_000L

/** Line, then its readings. */
private val SampleLyrics = listOf(
    listOf("夜の雨が降る", "yoru no ame ga furu", "よるのあめがふる", "ヨルノアメガフル"),
    listOf("君の歌を聴く", "kimi no uta wo kiku", "きみのうたをきく", "キミノウタヲキク"),
    listOf("また朝が来る", "mata asa ga kuru", "またあさがくる", "マタアサガクル"),
)

/** Three lines of lyrics drawn by the lyrics screen itself, sung again and again. */
@Composable
internal fun LyricsPreview(reading: ReadingMode, animation: LyricsAnimation, song: QueueItem?, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    var active by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    if (!reduced) LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            position = (position + 500) % (LINE_MS * SampleLyrics.size)
            active = (position / LINE_MS).toInt()
        }
    }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).clearAndSetSemantics { contentDescription = "Preview of the lyrics with these settings" }) {
        ArtworkBackdrop(PlayerBackground.BLUR, song?.artworkUri, Modifier.matchParentSize(), immersive = true)
        OnArtworkTheme(enabled = true) {
            Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(8.dp)) {
                SampleLyrics.forEachIndexed { i, texts ->
                    LyricLineItem(
                        line = remember(i) { LyricLine(i * LINE_MS, texts[0]) },
                        distance = kotlin.math.abs(i - active),
                        secondary = when (reading) {
                            ReadingMode.ROMAJI -> texts[1]
                            ReadingMode.HIRAGANA -> texts[2]
                            ReadingMode.KATAKANA -> texts[3]
                            ReadingMode.OFF -> null
                        },
                        animation = animation,
                        nextTimeMs = (i + 1) * LINE_MS,
                        positionMs = position,
                        isPlaying = !reduced,
                        reduceMotion = reduced,
                        onClick = {},
                    )
                }
            }
        }
    }
}
