package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.LibraryLayout

/** Clickable with the spring press feedback of the chunky kit. */
fun Modifier.bounceClickable(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    this.pressBounce(source).clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick)
}

/** Square artwork with the note placeholder; shared by Home, Albums and Search. */
@Composable
fun ArtworkImage(model: Any?, modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp)) {
    // Artwork fades in when it loads instead of popping.
    val context = LocalPlatformContext.current
    val request = remember(model) { ImageRequest.Builder(context).data(model).crossfade(true).build() }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        error = painterResource(R.drawable.ic_music_note),
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** [vinyl] adds the disc peeking out behind the cover; [compact] is for narrow grids: smaller text, no artist line. */
@Composable
fun AlbumCard(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier, vinyl: Boolean = false, compact: Boolean = false) {
    Column(modifier = modifier.clip(RoundedCornerShape(24.dp)).bounceClickable(onClick).padding(if (compact) 4.dp else 8.dp)) {
        if (vinyl) VinylCover(album.artworkUri, Modifier.fillMaxWidth()) else ArtworkImage(album.artworkUri, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(
            album.title.ifBlank { "Unknown album" },
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!compact) {
            RomajiLine(album.title)
            Text(
                album.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** List layout of an album: a small vinyl cover, the title and the artist. */
@Composable
fun AlbumRow(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier) {
    LibraryRow(onClick, modifier, picture = { VinylCover(album.artworkUri, Modifier.height(56.dp), RoundedCornerShape(12.dp)) }) {
        Text(album.title.ifBlank { "Unknown album" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RomajiLine(album.title)
        Text(album.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Shared list row of the library screens: small [picture], then the text lines in [text]. At least 64dp tall. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    picture: @Composable () -> Unit,
    text: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val clickable = if (onLongClick == null) Modifier.bounceClickable(onClick) else Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).then(clickable).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.heightIn(max = 56.dp), Alignment.Center) { picture() }
        Column(Modifier.padding(start = 12.dp).weight(1f), content = text)
    }
}

/** Title row of a library screen: name, item count and the layout picker. */
@Composable
fun LibraryHeader(
    title: String,
    count: Int,
    layout: LibraryLayout,
    onLayoutChange: (LibraryLayout) -> Unit,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp).weight(1f))
        action()
        LibraryLayoutButton(layout, onLayoutChange)
    }
}

/** Intentional empty state: a tonal rounded box with a hint. */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(24.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
