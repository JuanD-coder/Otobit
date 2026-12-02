package com.juandev.otobit.presentation.screens.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.juandev.otobit.R
import com.juandev.otobit.core.external.MusicPlatform
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import com.juandev.otobit.presentation.ui.components.OtobitMenu
import com.juandev.otobit.presentation.ui.components.OtobitMenuItem
import com.juandev.otobit.presentation.ui.components.PlainTheme

/** What the song menu does; [onGoToAlbum] / [onGoToArtist] are null when the song has no such tag. */
class SongMenuActions(
    val onEditInfo: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onGoToAlbum: (() -> Unit)?,
    val onGoToArtist: (() -> Unit)?,
    val onOpenOnPlatform: (MusicPlatform) -> Unit,
    val onOpenMeaning: () -> Unit,
    /** Opens the artist's own page (its profile link when known, else a search); null when the song has no artist. */
    val onOpenArtistOnPlatform: ((MusicPlatform) -> Unit)? = null,
    val onDelete: (() -> Unit)? = null,
)

/** Top-right three-dot button with the song options; [extra] adds items (the lyrics view's search and offset). */
@Composable
fun SongMenuButton(actions: SongMenuActions, modifier: Modifier = Modifier, extra: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {}) {
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { expanded = false }
    Box(modifier) {
        ChunkyIconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_chunky_dots), contentDescription = "Song options")
        }
        PlainTheme {
        OtobitMenu(expanded = expanded, onDismissRequest = dismiss) {
            OtobitMenuItem("Edit info", { dismiss(); actions.onEditInfo() }, painterResource(R.drawable.ic_chunky_edit))
            OtobitMenuItem("Add to playlist", { dismiss(); actions.onAddToPlaylist() }, painterResource(R.drawable.ic_chunky_playlists))
            actions.onGoToAlbum?.let { OtobitMenuItem("Go to album", { dismiss(); it() }, painterResource(R.drawable.ic_chunky_album)) }
            actions.onGoToArtist?.let { OtobitMenuItem("Go to artist", { dismiss(); it() }, painterResource(R.drawable.ic_chunky_artist)) }
            actions.onOpenArtistOnPlatform?.let { open ->
                HorizontalDivider()
                MusicPlatform.entries.forEach { platform ->
                    OtobitMenuItem("Open artist on ${platform.label}", { dismiss(); open(platform) }, painterResource(platform.iconRes()))
                }
            }
            extra(dismiss)
            actions.onDelete?.let {
                HorizontalDivider()
                OtobitMenuItem("Delete from device", { dismiss(); it() }, painterResource(R.drawable.ic_chunky_trash))
            }
        }
        }
    }
}


internal fun MusicPlatform.iconRes() = when (this) {
    MusicPlatform.SPOTIFY -> R.drawable.ic_chunky_spotify
    MusicPlatform.YOUTUBE_MUSIC -> R.drawable.ic_chunky_youtube_music
}
