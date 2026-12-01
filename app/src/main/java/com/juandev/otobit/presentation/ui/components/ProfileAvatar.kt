package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.juandev.otobit.domain.model.UserProfile
import java.io.File

/** The user's avatar in a circle: the picked image, else the name's initial, else the app's "O". */
@Composable
fun ProfileAvatar(profile: UserProfile, size: Dp, modifier: Modifier = Modifier, textSize: TextUnit = 22.sp) {
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        if (profile.avatarPath != null) {
            // A File model keys the image cache by last-modified, so replacing avatar.jpg refreshes it.
            AsyncImage(File(profile.avatarPath), contentDescription = "Avatar", contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(profile.initial, fontSize = textSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}
