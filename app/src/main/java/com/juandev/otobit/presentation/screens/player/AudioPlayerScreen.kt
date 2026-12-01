package com.juandev.otobit.presentation.screens.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.rememberAsyncImagePainter
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.SongData
import kotlin.math.floor

@Composable
fun AudioPlayerScreen(
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiStatePlayer.collectAsStateWithLifecycle()

    MusicPlayerScreenContent(
        progress = uiState.progress,
        onProgress = { viewModel.onUIEvents(UIEventsPlayer.SeekToProgress(it)) },
        isSongPlaying = uiState.isPlaying,
        currentPlayingSong = uiState.currentSelectedSong,
        onStart = { viewModel.onUIEvents(UIEventsPlayer.PlayPause) },
        onPrevious = { viewModel.onUIEvents(UIEventsPlayer.SeekToPrevious)  },
        onNext = { viewModel.onUIEvents(UIEventsPlayer.SeekToNext) }
    )
}

@Composable
fun MusicPlayerScreenContent(
    progress: Float,
    onProgress: (Float) -> Unit,
    isSongPlaying: Boolean,
    currentPlayingSong: SongData,
    onStart: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4A4E69).copy(alpha = 0.8f),
                        Color(0xFF22223B).copy(alpha = 0.9f),
                        Color(0xFF000000).copy(alpha = 1f)
                    )
                )
            )
    ) {
        Image(
            painter = rememberAsyncImagePainter(
                model = currentPlayingSong.artworkImgUri,
                error = painterResource(id = R.drawable.ic_music_note)
            ),
            contentDescription = "Album Art Background",
            contentScale = ContentScale.Crop, // Ajusta para llenar el espacio disponible
            modifier = Modifier
                .fillMaxSize()
                .blur(radius = 18.dp) // Aumenta el desenfoque
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(horizontal = 24.dp, vertical = 20.dp) ,
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Portada
            Box(
                modifier = Modifier
                    .padding(top = 28.dp)
                    .size(280.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFB8D8E2))
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(
                            model = currentPlayingSong.artworkImgUri,
                            error = painterResource(id = R.drawable.ic_music_note)
                        ),
                        contentDescription = "Album Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Título y artista
                    Text(
                        text = currentPlayingSong.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = currentPlayingSong.artist,
                        fontSize = 14.sp,
                        color = Color.LightGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    // Controles de música
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.skip_next),
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier
                                .size(35.dp)
                                .clickable {
                                    onPrevious()
                                },
                        )
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isSongPlaying)
                                    painterResource(id = R.drawable.ic_pause_circle)
                                else
                                    painterResource(id = R.drawable.ic_play_circle),
                                contentDescription = "Pause",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clickable {
                                        onStart()
                                    }
                            )
                        }
                        Icon(
                            painterResource(id = R.drawable.skip_next),
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier
                                .size(35.dp)
                                .clickable {
                                    onNext()
                                }
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Barra de progreso
                    val sliderState = rememberSliderState(trackRange = 0f..100f)
                    SideEffect { sliderState.value = progress }
                    Slider(
                        state = sliderState,
                        onValueChange = { onProgress(it) },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.Gray
                        ),
                    )

                    // Tiempos
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = timeStampToDuration(currentPlayingSong.duration.toLong()),
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Text(
                            text = timeStampToDuration(progress.toLong()),
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Info de MP3
            Text(
                text = "MP3 • 128 kb/s • 44.1 kHz",
                fontSize = 12.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(16.dp)) // Eliminamos este Spacer o ajustamos su altura

            // Íconos inferiores
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(25.dp, Alignment.CenterHorizontally),
            ) {
                Icon(painterResource(id = R.drawable.favorite_on), contentDescription = null, tint = Color.White)
                Icon(painterResource(id = R.drawable.sleep_score), contentDescription = null, tint = Color.White)
                Icon(painterResource(id = R.drawable.list_music), contentDescription = null, tint = Color.White)
                Icon(painterResource(id = R.drawable.list_music), contentDescription = null, tint = Color.White)
                Icon(painterResource(id = R.drawable.more_options), contentDescription = null, tint = Color.White)
            }
        }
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




