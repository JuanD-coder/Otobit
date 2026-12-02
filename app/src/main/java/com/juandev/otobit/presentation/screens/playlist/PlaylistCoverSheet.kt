package com.juandev.otobit.presentation.screens.playlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.PatternCover
import com.juandev.otobit.presentation.ui.components.bounceClickable
import kotlin.random.Random

/** Distinct seeds for the pattern previews (they are list keys); shuffling draws a fresh set. */
fun previewSeeds(random: Random = Random): List<Int> =
    generateSequence { random.nextInt(1, 100_000) }.distinct().take(6).toList()

@Composable
fun ChangeCoverSheet(
    onDismiss: () -> Unit,
    onImage: (String) -> Unit,
    onPattern: (Int) -> Unit,
    onCollage: () -> Unit,
) {
    var seeds by rememberSaveable { mutableStateOf(previewSeeds()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onImage(uri.toString())
        onDismiss()
    }
    OtobitSheet(onDismissRequest = onDismiss) {
        Text("Change cover", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        CoverOption(R.drawable.ic_chunky_albums, "Choose image") {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        CoverOption(R.drawable.ic_chunky_playlists, "Use collage") { onCollage(); onDismiss() }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp),
        ) {
            Text("Generate pattern", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { seeds = previewSeeds() }) {
                Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle patterns")
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
            modifier = Modifier.padding(bottom = 24.dp),
        ) {
            items(seeds, key = { it }) { seed ->
                PatternCover(
                    seed,
                    Modifier.size(96.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).bounceClickable { onPattern(seed); onDismiss() },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CoverOption(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null)
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp))
    }
}
