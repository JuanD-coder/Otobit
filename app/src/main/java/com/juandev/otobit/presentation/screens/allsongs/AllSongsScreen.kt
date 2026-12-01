package com.juandev.otobit.presentation.screens.allsongs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.rememberAsyncImagePainter
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.ui.theme.OtobitTheme
import kotlin.math.floor

@Preview(showSystemUi = true)
@Composable
fun HomeScreenPrev() {
    OtobitTheme {
        AllSongsScreenContent(
            progress = 50f,
            onProgress = {},
            isSongPlaying = false,
            songList = listOf(
                SongData(0L, "Title One", "Said", "Title One", "", 0, "".toUri(), "".toUri()),
                SongData(0L, "Title two", "Unknown", "Title two", "", 0, "".toUri(), "".toUri()),
            ),
            currentPlayingSong = SongData(
                0L,
                "Title One",
                "Unknown",
                "Title two",
                "",
                0,
                "".toUri(),
                "".toUri()
            ),
            onStart = {},
            onItemClick = {},
            onNext = {}
        )
    }
}

@Composable
fun AllSongsScreen(
    viewModel: AllSongsViewModel = hiltViewModel(),
    onSongClicked: (songId: Long) -> Unit,
    isServiceRunning: Unit
) {

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AllSongsScreenContent(
        progress = uiState.progress,
        onProgress = { viewModel.onUIEvents(UIEventsListSongs.SeekToProgress(it)) },
        isSongPlaying = uiState.isPlaying,
        currentPlayingSong = uiState.currentSelectedSong,
        songList = uiState.songsList,
        onStart = {
            viewModel.onUIEvents(UIEventsListSongs.PlayPause)
        },
        onItemClick = { songId ->
            viewModel.onUIEvents(UIEventsListSongs.SongSelected(songId))
            isServiceRunning

//            if (index >= 0 && index < uiState.songsList.size) {
//                val selectedSong = uiState.songsList[index]
//
//            }

            onSongClicked(songId)
        },
        onNext = {
            viewModel.onUIEvents(UIEventsListSongs.SeekToPrevious)
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AllSongsScreenContent(
    progress: Float,
    onProgress: (Float) -> Unit,
    isSongPlaying: Boolean,
    currentPlayingSong: SongData,
    songList: List<SongData>,
    onStart: () -> Unit,
    onItemClick: (Long) -> Unit,
    onNext: () -> Unit
) {
    Scaffold(
        bottomBar = {
            BottomBarPlayer(
                progress = progress,
                onProgress = onProgress,
                song = currentPlayingSong,
                isSongPlaying = isSongPlaying,
                onStart = onStart,
                onNext = onNext
            )
        }
    ) { paddingValues ->
        LazyColumn(
            contentPadding = paddingValues,
            verticalArrangement = Arrangement.spacedBy((-20).dp)
        ) {
            itemsIndexed(
                items = songList,
                //key = { _, song -> song.id }
            ) { _, song ->
                SongItem(
                    song = song,
                    onItemClick = { onItemClick(song.id) },
                    isSelected = (song.id == currentPlayingSong.id)
                )
            }
        }
    }
}

@Composable
fun SongItem(
    song: SongData,
    onItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp)
            .clickable {
                onItemClick()
            },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp)
        ) {
            Image(
                painter = rememberAsyncImagePainter(
                    model = song.artworkImgUri,
                    error = painterResource(id = R.drawable.ic_music_note)
                ),
                contentDescription = "Album Art",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CardDefaults.shape)
                    .background(colorResource(R.color.colorBackground))

            )
            Spacer(modifier = Modifier.size(8.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    overflow = TextOverflow.Clip,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.size(4.dp))
                Row {
                    Text(
                        text = song.artist + " -",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = timeStampToDuration(song.duration.toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
            Icon(painter = painterResource(id = R.drawable.more_options), contentDescription = "More options")
            Spacer(modifier = Modifier.size(8.dp))
        }

    }
}

@Composable
fun BottomBarPlayer(
    progress: Float,
    onProgress: (Float) -> Unit,
    song: SongData,
    isSongPlaying: Boolean,
    onStart: () -> Unit,
    onNext: () -> Unit
) {
    BottomAppBar(
        content = {
            Column(
                modifier = Modifier.padding(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = song.artworkImgUri,
                            error = painterResource(id = R.drawable.ic_music_note)
                        ),
                        contentDescription = "Album Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CardDefaults.shape)
                            .background(colorResource(R.color.colorBackground))
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    ArtistInfo(
                        song = song,
                        modifier = Modifier.weight(1f),
                    )
                    MediaPlayerController(
                        isSongPlaying = isSongPlaying,
                        onStart = onStart,
                        onNext = onNext
                    )
                    val sliderState = rememberSliderState(trackRange = 0f..100f)
                    SideEffect { sliderState.value = progress }
                    Slider(
                        state = sliderState,
                        onValueChange = { onProgress(it) }
                    )

                }
            }
        }
    )
}

@Composable
fun ArtistInfo(song: SongData, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = song.title,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text(
                text = song.artist,
                fontWeight = FontWeight.Normal,
                style = MaterialTheme.typography.bodySmall,
                overflow = TextOverflow.Clip,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PlayerIconItem(
    modifier: Modifier = Modifier,
    icon: Painter,
    borderStroke: BorderStroke? = null,
    backgroundColor: Color = Color.Transparent,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        border = borderStroke,
        modifier = modifier
            .clip(CircleShape)
            .clickable {
                onClick()
            },
        contentColor = color,
        color = backgroundColor
    ) {
        Box(
            modifier = Modifier.padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = icon,
                contentDescription = null
            )
        }
    }
}

@Composable
fun MediaPlayerController(
    isSongPlaying: Boolean,
    onStart: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(56.dp)
            .padding(4.dp)
    ) {
        PlayerIconItem(
            icon = if (isSongPlaying)
                painterResource(id = R.drawable.ic_pause_circle)
            else
                painterResource(id = R.drawable.ic_play_circle)
        ) {
            onStart()
        }
        Spacer(modifier = Modifier.size(8.dp))
        Icon(
            painter = painterResource(id = R.drawable.skip_next),
            modifier = Modifier.clickable {
                onNext()
            },
            contentDescription = null
        )
    }
}

private fun timeStampToDuration(position: Long): String {
    val totalSecond = floor(position / 1E3).toInt()
    val minutes = totalSecond / 60
    val remainingSeconds = totalSecond - (minutes * 60)
    return if (position < 0)
        "--:--"
    else
        "%d:%02d".format(minutes, remainingSeconds)
}