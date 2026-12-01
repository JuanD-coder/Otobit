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
)

/** Top-right three-dot button with the song options; [extra] adds items (the lyrics view's search and offset). */
@Composable
fun SongMenuButton(actions: SongMenuActions, modifier: Modifier = Modifier, extra: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {}) {
    var expanded by remember { mutableStateOf(false) }
    val dismiss = { expanded = false }
    Box(modifier) {
        ChunkyIconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_chunky_more), contentDescription = "Song options")
        }
        OtobitMenu(expanded = expanded, onDismissRequest = dismiss) {
            OtobitMenuItem("Edit info", { dismiss(); actions.onEditInfo() })
            OtobitMenuItem("Add to playlist", { dismiss(); actions.onAddToPlaylist() })
            actions.onGoToAlbum?.let { OtobitMenuItem("Go to album", { dismiss(); it() }) }
            actions.onGoToArtist?.let { OtobitMenuItem("Go to artist", { dismiss(); it() }) }
            HorizontalDivider()
            MusicPlatform.entries.forEach { platform ->
                OtobitMenuItem("Open in ${platform.label}", { dismiss(); actions.onOpenOnPlatform(platform) })
            }
            actions.onOpenArtistOnPlatform?.let { open ->
                MusicPlatform.entries.forEach { platform ->
                    OtobitMenuItem("Open artist on ${platform.label}", { dismiss(); open(platform) })
                }
            }
            OtobitMenuItem("Song meaning", { dismiss(); actions.onOpenMeaning() })
            extra(dismiss)
        }
    }
}

