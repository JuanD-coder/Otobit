package com.juandev.otobit.presentation.screens.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.ReadingMode
import java.util.Locale

/** The lyrics area of the player; replaces the artwork while lyrics are shown. */
@Composable
fun LyricsPane(
    state: LyricsUiState,
    onLineClick: (LyricLine) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onRetry: () -> Unit,
    onSearch: (String) -> Unit,
    onChoose: (LyricsCandidate) -> Unit,
    onCloseSearch: () -> Unit,
    onCycleReadingMode: () -> Unit,
    onOpenMeaning: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (val status = state.status) {
                LyricsStatus.Idle, LyricsStatus.Loading -> CircularProgressIndicator()
                LyricsStatus.NotFound -> Message("No lyrics found", "Search") { searching = true }
                LyricsStatus.Offline -> Message("Couldn't reach LRCLIB", "Retry", onRetry)
                is LyricsStatus.Ready ->
                    if (status.lyrics.isSynced) SyncedLyrics(status.lyrics, state.activeIndex, onLineClick, state.readings)
                    else PlainLyrics(linesOf(status.lyrics), state.readings)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            val ready = state.status as? LyricsStatus.Ready
            if (ready?.lyrics?.isSynced == true) {
                TextButton(onClick = { onAdjustOffset(-OFFSET_STEP_MS) }) { Text("−0.5s") }
                Text(formatOffset(ready.lyrics.offsetMs), style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = { onAdjustOffset(OFFSET_STEP_MS) }) { Text("+0.5s") }
            }
            Box(Modifier.weight(1f))
            if (state.isJapanese) TextButton(onClick = onCycleReadingMode) { Text(state.readingMode.label) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.more_options), contentDescription = "Lyrics options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Search lyrics") }, onClick = { menuOpen = false; searching = true })
                    DropdownMenuItem(text = { Text("Meaning on letras.com") }, onClick = { menuOpen = false; onOpenMeaning() })
                }
            }
        }
    }

    if (searching) {
        LyricsSearchDialog(
            initialQuery = state.searchQuery,
            results = state.candidates,
            failed = state.searchFailed,
            onSearch = onSearch,
            onChoose = { onChoose(it); searching = false },
            onDismiss = { onCloseSearch(); searching = false },
        )
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    activeIndex: Int,
    onLineClick: (LyricLine) -> Unit,
    readings: List<String?>,
) {
    val listState = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topPadding = maxHeight / 3
        // Keep the sung line a third down the pane, unless the user is scrolling by hand.
        LaunchedEffect(activeIndex) {
            if (activeIndex >= 0 && !listState.isScrollInProgress) listState.animateScrollToItem(activeIndex)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = topPadding, bottom = maxHeight - topPadding),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(lyrics.synced) { index, line ->
                LyricLineItem(line, active = index == activeIndex, secondary = readings.getOrNull(index), onClick = { onLineClick(line) })
            }
        }
    }
}

@Composable
private fun LyricLineItem(line: LyricLine, active: Boolean, secondary: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color by animateColorAsState(if (active) colors.primary else colors.onSurface.copy(alpha = 0.35f), label = "lyricColor")
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Text(
            text = line.text.ifBlank { "♪" },
            style = if (active) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        if (!secondary.isNullOrBlank()) {
            Text(secondary, style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

@Composable
private fun PlainLyrics(lines: List<String>, readings: List<String?>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEachIndexed { index, line ->
            Column {
                Text(line, style = MaterialTheme.typography.titleMedium)
                readings.getOrNull(index)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, action: String, onAction: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun LyricsSearchDialog(
    initialQuery: String,
    results: List<LyricsCandidate>?,
    failed: Boolean,
    onSearch: (String) -> Unit,
    onChoose: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search lyrics") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { onSearch(query) }, enabled = query.isNotBlank()) { Text("Search") }
                when {
                    failed -> Text("Couldn't reach LRCLIB. Try again.", color = MaterialTheme.colorScheme.error)
                    results == null -> Unit
                    results.isEmpty() -> Text("No results", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyColumn(Modifier.fillMaxWidth()) {
                        items(results, key = { it.id }) { result ->
                            Column(Modifier.fillMaxWidth().clickable { onChoose(result) }.padding(vertical = 8.dp)) {
                                Text(result.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${result.artist} · ${formatDuration((result.durationSec * 1000).toLong())} · " +
                                        if (result.syncedLrc != null) "synced" else "plain",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private const val OFFSET_STEP_MS = 500L

private fun formatOffset(offsetMs: Long) = String.format(Locale.ROOT, "%+.1fs", offsetMs / 1000.0)

private val ReadingMode.label
    get() = when (this) {
        ReadingMode.ROMAJI -> "Romaji"
        ReadingMode.HIRAGANA -> "ひらがな"
        ReadingMode.KATAKANA -> "カタカナ"
        ReadingMode.OFF -> "Reading off"
    }
