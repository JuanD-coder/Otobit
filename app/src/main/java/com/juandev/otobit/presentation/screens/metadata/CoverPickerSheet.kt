package com.juandev.otobit.presentation.screens.metadata

import com.juandev.otobit.presentation.ui.components.StateKind
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.juandev.otobit.R
import com.juandev.otobit.core.metadata.CoverOption
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.PatternCover
import com.juandev.otobit.presentation.ui.components.bounceClickable
import com.juandev.otobit.presentation.ui.components.rememberEffectsSpec
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion

private fun badge(source: String) = if (source == "caa") "MusicBrainz" else sourceLabel(source)

/** "Choose a cover": online covers for this song plus the gallery; tapping one previews it large with Apply / Cancel. */
@Composable
fun CoverPickerSheet(
    picker: PickerState,
    hasOverride: Boolean,
    onDismiss: () -> Unit,
    onGallery: () -> Unit,
    onUseFile: () -> Unit,
    onPreview: (CoverOption?) -> Unit,
    onWholeAlbum: (Boolean) -> Unit,
    onApply: () -> Unit,
    onRetry: () -> Unit,
) {
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.92f) {
        Crossfade(picker.selected, animationSpec = rememberEffectsSpec(), label = "coverPickerPanel", modifier = Modifier.weight(1f, fill = false)) { selected ->
            if (selected == null) {
                Grid(picker, hasOverride, onGallery, onUseFile, onPreview, onWholeAlbum, onRetry)
            } else {
                Preview(selected, picker, onPreview, onWholeAlbum, onApply)
            }
        }
    }
}

@Composable
private fun Grid(
    picker: PickerState,
    hasOverride: Boolean,
    onGallery: () -> Unit,
    onUseFile: () -> Unit,
    onPreview: (CoverOption) -> Unit,
    onWholeAlbum: (Boolean) -> Unit,
    onRetry: () -> Unit,
) {
    // Covers that fail to load disappear from the grid instead of leaving a broken tile.
    var failed by remember { mutableStateOf(emptySet<String>()) }
    val options = (picker.tiles as? CoverTiles.Ready)?.options.orEmpty().filter { it.url !in failed }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Choose a cover", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
        }
        if (picker.albumSongs > 1) item(span = { GridItemSpan(maxLineSpan) }) { AlbumToggle(picker, onWholeAlbum) }
        item { ActionTile(R.drawable.ic_chunky_albums, "From gallery", onGallery) }
        if (hasOverride) item { ActionTile(R.drawable.ic_chunky_songs, "Use file cover", onUseFile) }
        when (picker.tiles) {
            CoverTiles.Loading -> items(6) { PlaceholderTile() }
            is CoverTiles.Ready -> items(options, key = { it.fullUrl }) { option ->
                CoverTile(option, onClick = { onPreview(option) }, onFailed = { failed = failed + option.url })
            }
            CoverTiles.Empty -> item(span = { GridItemSpan(maxLineSpan) }) { EmptyHint("No online covers found for this song. You can still pick one from your gallery.", icon = R.drawable.ic_chunky_albums) }
            CoverTiles.Offline -> item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyHint("Couldn't reach the cover services. Check your connection.", kind = StateKind.OFFLINE)
                    FilledTonalButton(onClick = onRetry, modifier = Modifier.padding(top = 12.dp)) { Text("Retry") }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.navigationBarsPadding().height(8.dp)) }
    }
}

@Composable
private fun AlbumToggle(picker: PickerState, onWholeAlbum: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerHigh)
            .bounceClickable { onWholeAlbum(!picker.wholeAlbum) }.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Apply to the whole album", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("${picker.albumSongs} songs get the same cover", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = picker.wholeAlbum, onCheckedChange = onWholeAlbum)
    }
}

@Composable
private fun ActionTile(icon: Int, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(colors.secondaryContainer).bounceClickable(onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = colors.onSecondaryContainer, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onSecondaryContainer, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun PlaceholderTile() {
    val reduced = rememberReducedMotion()
    val pulse by rememberInfiniteTransition(label = "pickerPulse").animateFloat(
        0.45f, 0.9f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse), label = "pickerPulseAlpha",
    )
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .graphicsLayer { alpha = if (reduced) 0.7f else pulse },
    )
}

@Composable
private fun CoverTile(option: CoverOption, onClick: () -> Unit, onFailed: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val reduced = rememberReducedMotion()
    val request = remember(option.url, reduced) { ImageRequest.Builder(context).data(option.url).crossfade(!reduced).build() }
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.aspectRatio(1f).clip(shape).bounceClickable(onClick)) {
        SubcomposeAsyncImage(
            model = request, contentDescription = "Cover from ${badge(option.source)}: ${option.title}", contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
            loading = { PatternCover(option.title.hashCode(), Modifier.matchParentSize(), shape) },
            onError = { onFailed() },
        )
        Chip(badge(option.source), Modifier.align(Alignment.TopStart).padding(6.dp), colors.tertiaryContainer, colors.onTertiaryContainer)
        option.sizePx?.let { Chip("$it px", Modifier.align(Alignment.BottomStart).padding(6.dp), colors.surfaceContainerHighest, colors.onSurface) }
    }
}

@Composable
private fun Chip(text: String, modifier: Modifier, bg: Color, fg: Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, overflow = TextOverflow.Clip,
        modifier = modifier.clip(CircleShape).background(bg.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun Preview(option: CoverOption, picker: PickerState, onPreview: (CoverOption?) -> Unit, onWholeAlbum: (Boolean) -> Unit, onApply: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    BackHandler(enabled = !picker.applying) { onPreview(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).bounceClickable { onPreview(null) }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to covers")
            }
            Column(Modifier.padding(start = 8.dp)) {
                Text(option.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(if (option.source == "caa") "MusicBrainz · Cover Art Archive" else sourceLabel(option.source), option.sizePx?.let { "$it px" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
        }
        val context = LocalContext.current
        val shape = RoundedCornerShape(28.dp)
        val request = remember(option.fullUrl) { ImageRequest.Builder(context).data(option.fullUrl).crossfade(true).build() }
        SubcomposeAsyncImage(
            model = request, contentDescription = "Preview of the cover", contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape),
            loading = { PatternCover(option.title.hashCode(), Modifier.matchParentSize(), shape) },
            // The large size can be missing; the thumbnail is what the grid already showed.
            error = { AsyncImage(option.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) },
        )
        if (picker.albumSongs > 1) AlbumToggle(picker, onWholeAlbum)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(onClick = { onPreview(null) }, enabled = !picker.applying, modifier = Modifier.weight(1f)) { Text("Cancel") }
            Button(onClick = onApply, enabled = !picker.applying, modifier = Modifier.weight(1f)) { Text(if (picker.applying) "Applying…" else "Apply") }
        }
        Spacer(Modifier.navigationBarsPadding().height(8.dp))
    }
}
