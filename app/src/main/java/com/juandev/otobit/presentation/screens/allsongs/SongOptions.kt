package com.juandev.otobit.presentation.screens.allsongs

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.RomajiLine
import com.juandev.otobit.presentation.ui.components.bounceClickable

/** One option of a song; a [tile] is one of the big buttons at the top, a [danger] one can't be undone. */
data class SongMenuItem(
    val label: String,
    @DrawableRes val icon: Int = R.drawable.ic_chunky_dots,
    val tile: Boolean = false,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

/** What every song row can do, wherever it is; null where it leads nowhere new (the album screen of that album). */
data class SongRowActions(
    val onToggleFavorite: (Long) -> Unit = {},
    val onOpenAlbum: ((SongData) -> Unit)? = null,
    val onOpenArtist: ((String) -> Unit)? = null,
)

val LocalSongRowActions = staticCompositionLocalOf { SongRowActions() }

/** The options of [song]: what it is, the most used ones as tiles, then the rest of [items]. */
@Composable
fun SongOptionsSheet(song: SongData, items: List<SongMenuItem>, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val actions = LocalSongRowActions.current
    val favorite = song.id in LocalFavoriteIds.current
    fun chosen(action: () -> Unit) { onDismiss(); action() }
    OtobitSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                ArtworkImage(song.artworkImgUri, Modifier.size(64.dp), RoundedCornerShape(18.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RomajiLine(song.title)
                    Text(
                        listOfNotNull(song.artist, song.album.ifBlank { null }, formatDuration(song.duration.toLong())).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Tile(if (favorite) "Starred" else "Star", if (favorite) R.drawable.ic_chunky_favorite else R.drawable.ic_chunky_favorite_outline, Modifier.weight(1f), on = favorite) {
                    actions.onToggleFavorite(song.id)
                }
                items.filter { it.tile }.forEach { item -> Tile(item.label, item.icon, Modifier.weight(1f)) { chosen(item.onClick) } }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.surfaceContainerHigh)) {
                actions.onOpenAlbum?.takeIf { song.albumId != 0L }?.let { open -> OptionRow("Go to album", R.drawable.ic_chunky_album) { chosen { open(song) } } }
                song.knownArtist?.let { artist ->
                    actions.onOpenArtist?.let { open -> OptionRow("Go to artist", R.drawable.ic_chunky_artist) { chosen { open(artist) } } }
                }
                items.filterNot { it.tile }.forEach { item -> OptionRow(item.label, item.icon, item.danger) { chosen(item.onClick) } }
            }
        }
    }
}

@Composable
private fun Tile(label: String, @DrawableRes icon: Int, modifier: Modifier, on: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val content = if (on) colors.onPrimaryContainer else colors.onSurface
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(if (on) colors.primaryContainer else colors.surfaceContainerHigh)
            .bounceClickable(onClick).padding(vertical = 16.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = if (on) content else colors.primary)
        Text(label, style = MaterialTheme.typography.labelLarge, color = content, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun OptionRow(label: String, @DrawableRes icon: Int, danger: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(if (danger) colors.errorContainer else colors.secondaryContainer),
            Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = if (danger) colors.onErrorContainer else colors.onSecondaryContainer, modifier = Modifier.size(20.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = if (danger) colors.error else colors.onSurface, modifier = Modifier.padding(start = 16.dp))
    }
}
