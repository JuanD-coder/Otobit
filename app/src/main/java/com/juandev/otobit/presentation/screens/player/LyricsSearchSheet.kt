package com.juandev.otobit.presentation.screens.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.lyrics.parseLrc
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.RomajiLine
import com.juandev.otobit.presentation.ui.components.SearchingView
import com.juandev.otobit.presentation.ui.components.StateKind
import kotlin.math.abs
import kotlin.math.roundToInt

/** "Same length", "3 s longer", "12 s shorter": the length of a result next to the song's. */
internal fun lengthDifference(resultSec: Double, songMs: Long): String {
    val diff = (resultSec - songMs / 1000.0).roundToInt()
    return when {
        songMs <= 0 -> formatDuration((resultSec * 1000).toLong())
        abs(diff) <= 1 -> "Same length"
        diff > 0 -> "$diff s longer"
        else -> "${-diff} s shorter"
    }
}

/** The first lines of a result, to tell whether it is the song before using it. */
internal fun lyricsPreview(candidate: LyricsCandidate): List<String> =
    (candidate.syncedLrc?.let { lrc -> parseLrc(lrc).map { it.text } } ?: candidate.plain.orEmpty().lines())
        .map { it.trim() }.filter { it.isNotEmpty() }.take(PREVIEW_LINES)

private const val PREVIEW_LINES = 6

/** Lyrics picked by hand. It searches by itself when it opens; a tap on a result shows its first lines. */
@Composable
internal fun LyricsSearchSheet(
    title: String,
    artist: String,
    durationMs: Long,
    results: List<LyricsCandidate>?,
    failed: Boolean,
    searching: Boolean,
    onSearch: (title: String, artist: String) -> Unit,
    onChoose: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    var wantedTitle by rememberSaveable { mutableStateOf(title) }
    var wantedArtist by rememberSaveable { mutableStateOf(artist) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    val focus = LocalFocusManager.current
    fun search() { focus.clearFocus(); open = null; onSearch(wantedTitle, wantedArtist) }
    LaunchedEffect(Unit) { if (results == null) onSearch(title, artist) }
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.9f) {
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Search lyrics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Field(wantedTitle, { wantedTitle = it }, "Title", R.drawable.ic_chunky_songs, ImeAction.Next) {}
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(wantedArtist, { wantedArtist = it }, "Artist (optional)", R.drawable.ic_chunky_artist, ImeAction.Search, Modifier.weight(1f), ::search)
                        // As tall as the field's box; the label of the field takes the 8 dp over it.
                        FilledTonalIconButton(
                            onClick = ::search, enabled = wantedTitle.isNotBlank() && !searching, shape = FieldShape,
                            modifier = Modifier.padding(top = 8.dp).size(56.dp),
                        ) { Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = "Search") }
                    }
                }
            }
            when {
                searching -> item(key = "searching") { SearchingView("Searching lyrics") }
                failed -> item(key = "failed") { EmptyHint("Couldn't reach LRCLIB. Try again.", kind = StateKind.OFFLINE) }
                results == null -> Unit
                results.isEmpty() -> item(key = "none") { EmptyHint("No lyrics with those words. Try without the artist, or with the name in its original language.", icon = R.drawable.ic_chunky_lyrics) }
                else -> itemsIndexed(results, key = { _, it -> it.id }) { index, result ->
                    ResultCard(
                        result, durationMs,
                        best = index == 0 && result.score >= GOOD_SCORE,
                        open = open == result.id,
                        onClick = { open = if (open == result.id) null else result.id },
                        onUse = { onChoose(result) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

private const val GOOD_SCORE = 70.0
private val FieldShape = RoundedCornerShape(20.dp)

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, @DrawableRes icon: Int, action: ImeAction, modifier: Modifier = Modifier, onSearch: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        label = { Text(label) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        shape = FieldShape,
        keyboardOptions = KeyboardOptions(imeAction = action),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun ResultCard(result: LyricsCandidate, durationMs: Long, best: Boolean, open: Boolean, onClick: () -> Unit, onUse: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val content = if (best) colors.onPrimaryContainer else colors.onSurface
    val quiet = if (best) colors.onPrimaryContainer else colors.onSurfaceVariant
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (best) colors.primaryContainer else colors.surfaceContainerHigh)
            .clickable(onClickLabel = if (open) "Hide the first lines" else "Show the first lines", onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            if (best) Text("Best match", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = content)
            Text(result.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RomajiLine(result.title, color = quiet)
            Text(
                listOf(result.artist, result.album).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.heightIn(min = 28.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (result.syncedLrc != null) Tag("Synced", colors.tertiaryContainer, colors.onTertiaryContainer)
            else Tag("Text only", colors.surfaceContainerHighest, colors.onSurfaceVariant)
            Tag(lengthDifference(result.durationSec, durationMs), colors.surfaceContainerHighest, colors.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(lyricsPreview(result).joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = content)
                Button(onClick = onUse, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_check), contentDescription = null, modifier = Modifier.size(20.dp))
                    Box(Modifier.width(8.dp))
                    Text("Use these lyrics", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Tag(text: String, container: Color, content: Color) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = content, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(container).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}
