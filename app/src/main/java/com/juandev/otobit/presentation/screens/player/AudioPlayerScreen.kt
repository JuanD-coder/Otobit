package com.juandev.otobit.presentation.screens.player

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.rememberAsyncImagePainter
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.SongData

@Composable
//viewModel: PlayerViewModel = hiltViewModel(),
fun MusicPlayerScreen( song: SongData) {
    val trackProgress = remember { mutableStateOf(137f) } // segundos actuales (02:17)
    val trackDuration = 211f // duración total en segundos (03:31 aprox)

    Column(
        modifier = Modifier
            .fillMaxSize()
            //.background(Color(0xFF0A0A0A))
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Portada
        Box(
            modifier = Modifier
                .padding(top = 24.dp)
                .size(280.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFFB8D8E2))
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = rememberAsyncImagePainter(
                        model = song.artworkUri,
                        error = painterResource(id = R.drawable.ic_music_note)
                    ),
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(200.dp)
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
                    text = "Sad number",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Laura day romance",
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
                        painter = painterResource(id = R.drawable.skip_previous),
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(35.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(id = R.drawable.ic_pause_circle),
                            contentDescription = "Pause",
                            tint = Color.White,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                    Icon(
                        painterResource(id = R.drawable.skip_next),
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(35.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Barra de progreso
                Slider(
                    value = trackProgress.value,
                    onValueChange = { trackProgress.value = it },
                    valueRange = 0f..trackDuration,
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
                        text = formatTime(trackProgress.value.toInt()),
                        color = Color.White,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "-${formatTime((trackDuration - trackProgress.value).toInt())}",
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
            Icon(painterResource(id = R.drawable.favorite_off), contentDescription = null, tint = Color.White)
            Icon(painterResource(id = R.drawable.sleep_score), contentDescription = null, tint = Color.White)
            Icon(painterResource(id = R.drawable.lyrics), contentDescription = null, tint = Color.White)
            Icon(painterResource(id = R.drawable.list_music), contentDescription = null, tint = Color.White)
            Icon(painterResource(id = R.drawable.more_options), contentDescription = null, tint = Color.White)
        }
    }
}

@Composable
fun formatTime(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}

@Preview(
    name = "Music Player Preview",
    showSystemUi = true,
    showBackground = true,
)
@Composable
fun MusicPlayerScreenPreview() {
    MaterialTheme {
        MusicPlayerScreen(SongData("".toUri(), "Title One", "Said", "Title One", "", 0, 0L, "".toUri()))
    }
}

