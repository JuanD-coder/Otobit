package com.juandev.otobit.presentation.screens.collection

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.external.MusicPlatform
import com.juandev.otobit.domain.model.ArtistAbout
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.RomajiLine
import com.juandev.otobit.presentation.ui.components.artworkEnter
import java.io.File

/** The artist's picture full-bleed, fading into the page color, with the name, stats and Play / Shuffle on top of the fade. */
@Composable
fun ArtistHero(
    imagePath: String,
    name: String,
    stats: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        ArtworkImage(File(imagePath), Modifier.fillMaxWidth().aspectRatio(0.8f).artworkEnter(), RectangleShape)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 0.95f to colors.surface)))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            Text(name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            RomajiLine(name, MaterialTheme.typography.titleMedium)
            Text(stats, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onPlay, modifier = Modifier.height(56.dp).width(160.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Play", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalIconButton(onClick = onShuffle, modifier = Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle", modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

/** The chip to choose the picture, then Spotify / YouTube Music: the artist's own page when its id is known, otherwise a search for the name. */
@Composable
fun ArtistLinks(spotifyUrl: String?, youtubeMusicUrl: String?, hasPicture: Boolean, onPicture: () -> Unit, onOpen: (MusicPlatform, url: String?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            onClick = onPicture,
            label = { Text(if (hasPicture) "Change picture" else "Find a picture") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_chunky_artist), contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        listOf(MusicPlatform.SPOTIFY to spotifyUrl, MusicPlatform.YOUTUBE_MUSIC to youtubeMusicUrl).forEach { (platform, url) ->
            AssistChip(
                onClick = { onOpen(platform, url) },
                label = { Text(if (url != null) platform.label else "Search ${platform.label}") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_chunky_open_external), contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
}

/** The artist's newest release by year: a tappable card with its cover. */
@Composable
fun LatestReleaseCard(entry: AlbumEntry, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(entry.album.artworkUri, Modifier.size(72.dp), RoundedCornerShape(16.dp))
            Column(Modifier.padding(start = 16.dp)) {
                Text("Latest release", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(entry.album.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val tracks = entry.album.songCount
                Text(
                    "${entry.year} · $tracks ${if (tracks == 1) "track" else "tracks"}",
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** Wikipedia intro in 5 lines; "Read more" opens the whole text and the attribution in a sheet. */
@Composable
fun AboutCard(name: String, about: ArtistAbout, expanded: Boolean, onExpand: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
            Text("About", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                about.text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = 5, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, end = 8.dp),
            )
            TextButton(onClick = { onExpand(true) }) { Text("Read more") }
        }
    }
    if (expanded) {
        val uri = LocalUriHandler.current
        OtobitSheet(onDismissRequest = { onExpand(false) }, heightFraction = 0.8f) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(about.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 12.dp))
                TextButton(onClick = { uri.openUri(about.url) }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_open_external), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Wikipedia · CC BY-SA")
                }
            }
        }
    }
}
