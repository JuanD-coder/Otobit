package com.juandev.otobit.presentation.screens.metadata

import com.juandev.otobit.core.metadata.containsHan
import com.juandev.otobit.core.lyrics.containsKana
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import com.juandev.otobit.presentation.ui.components.SearchingView
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.presentation.ui.components.StateKind
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.juandev.otobit.R
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.languageName
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.PatternCover
import com.juandev.otobit.presentation.ui.components.appearStaggered
import com.juandev.otobit.presentation.ui.components.bounceClickable
import com.juandev.otobit.presentation.ui.components.rememberEffectsSpec
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import kotlin.math.abs

private enum class Panel { IDLE, SEARCHING, RESULTS, EMPTY, OFFLINE, DIFF, LISTENING, RECOGNITION }

private fun EditorUiState.panel() = when {
    selected != null -> Panel.DIFF
    recognition == RecognitionState.Listening -> Panel.LISTENING
    recognition != RecognitionState.Idle -> Panel.RECOGNITION
    else -> when (search) {
        SearchState.Idle -> Panel.IDLE
        SearchState.Searching -> Panel.SEARCHING
        is SearchState.Results -> Panel.RESULTS
        SearchState.NoResults -> Panel.EMPTY
        SearchState.Offline -> Panel.OFFLINE
    }
}

@Composable
fun MetadataSearchSheet(
    state: EditorUiState,
    artistImage: String?,
    onDismiss: () -> Unit,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (MetadataCandidate?) -> Unit,
    onToggle: (MetadataField) -> Unit,
    onApply: (all: Boolean) -> Unit,
    onFindNames: () -> Unit,
    onSearchAs: (String) -> Unit,
    onRecognize: () -> Unit,
    onCancelRecognition: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    OtobitSheet(onDismissRequest = onDismiss, heightFraction = 0.92f) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Text("Find metadata", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
            QueryField(state.query, onQuery, onSearch)
            val listening = state.recognition == RecognitionState.Listening
            if (state.selected == null && !listening) {
                val none = state.search is SearchState.NoResults
                val weakOnly = (state.search as? SearchState.Results)?.candidates?.none { it.score >= MatchScorer.DEFAULT_THRESHOLD } == true
                val prominent = none || weakOnly
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    val padding = PaddingValues(horizontal = 12.dp)
                    val japanese = containsKana(state.query) || containsHan(state.query)
                    if (!japanese) HelpButton(prominent, onFindNames, modifier, padding, state.names != NamesState.Searching) { Text(JAPANESE_NAME_LABEL, maxLines = 1) }
                    HelpButton(prominent, onRecognize, modifier, padding) { Text(RECOGNIZE_LABEL, maxLines = 1) }
                }
                Names(state, onSearchAs, onFindNames)
            }
            Spacer(Modifier.height(12.dp))
            val reduced = rememberReducedMotion()
            AnimatedContent(
                targetState = state.panel(),
                transitionSpec = {
                    if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else if (targetState == Panel.DIFF) (slideInHorizontally { it / 8 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 8 } + fadeOut())
                    else if (initialState == Panel.DIFF) (slideInHorizontally { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally { it / 8 } + fadeOut())
                    else fadeIn(tween(220)) togetherWith fadeOut(tween(120))
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "searchPanel",
            ) { panel ->
                when (panel) {
                    Panel.IDLE -> StateView("Find this song's info", detail = "Title, artist, album, year and cover, from several services.", kind = StateKind.SEARCH)
                    Panel.SEARCHING -> ShimmerList()
                    Panel.RESULTS -> Results(state, artistImage, onSelect)
                    Panel.EMPTY -> StateView("No matches", detail = "Try a shorter title or fix the spelling above, then search again, or recognize the song by its audio.")
                    Panel.LISTENING -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                        SearchingView(LISTENING_LABEL)
                        TextButton(onClick = onCancelRecognition) { Text("Cancel") }
                    }
                    Panel.RECOGNITION -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                        EmptyHint(recognitionMessage(state.recognition), kind = if (state.recognition == RecognitionState.NotFound) StateKind.EMPTY else StateKind.ERROR)
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.recognition == RecognitionState.NoKey || state.recognition == RecognitionState.InvalidKey) {
                                onOpenSettings?.let { FilledTonalButton(onClick = it) { Text("Open Settings") } }
                            } else if (state.recognition != RecognitionState.NotFound) {
                                FilledTonalButton(onClick = onRecognize) { Text("Retry") }
                            }
                            TextButton(onClick = onCancelRecognition) { Text("Back to search") }
                        }
                    }
                    Panel.OFFLINE -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                        StateView("Couldn't reach the services", detail = "Check your connection.", kind = StateKind.OFFLINE, actionLabel = "Retry", onAction = onSearch)
                    }
                    Panel.DIFF -> DiffPanel(state, artistImage, onSelect, onToggle, onApply)
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}

const val RECOGNIZE_LABEL = "Recognize by audio"
const val JAPANESE_NAME_LABEL = "Japanese name"
const val LISTENING_LABEL = "Listening to the song…"
const val WEAK_MATCH_LABEL = "Weak match"

/** What each recognition outcome that found nothing tells the user. */
fun recognitionMessage(state: RecognitionState): String = when (state) {
    RecognitionState.NotFound -> "Couldn't recognize this song. Try searching by title or artist."
    RecognitionState.NoKey -> "Audio recognition needs a free AcoustID key. Add it in Settings, under Audio recognition."
    RecognitionState.InvalidKey -> "AcoustID rejected your key. Check it in Settings, under Audio recognition."
    RecognitionState.Offline -> "Couldn't reach the recognition service. Check your connection."
    is RecognitionState.Failed -> "Recognition failed: ${state.message}"
    else -> ""
}

@Composable
private fun HelpButton(prominent: Boolean, onClick: () -> Unit, modifier: Modifier, padding: PaddingValues, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    if (prominent) Button(onClick, modifier, enabled = enabled, contentPadding = padding, content = content)
    else FilledTonalButton(onClick, modifier, enabled = enabled, contentPadding = padding, content = content)

/** The song's Japanese names as chips; the chosen one is searched, and the title they came from leads back. */
@Composable
private fun Names(state: EditorUiState, onSearchAs: (String) -> Unit, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    when (val names = state.names) {
        NamesState.Idle -> Unit
        NamesState.Searching -> Row(Modifier.padding(top = 12.dp, start = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Text("Looking for its Japanese name", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        NamesState.None -> Text("No Japanese name found for this song.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
        NamesState.Offline -> Row(Modifier.padding(top = 4.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Couldn't reach the services.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            TextButton(onClick = onRetry) { Text("Retry") }
        }
        is NamesState.Found -> Column(Modifier.padding(top = 10.dp)) {
            Text("Search by this name", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (names.names + state.namedTitle).forEach { name ->
                    FilterChip(
                        selected = name == state.query, onClick = { onSearchAs(name) }, shape = CircleShape,
                        label = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueryField(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerHighest).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Song title", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            BasicTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            )
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(colors.primary).bounceClickable(onSearch),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = "Search", tint = colors.onPrimary) }
    }
}

@Composable
private fun Results(state: EditorUiState, artistImage: String?, onSelect: (MetadataCandidate) -> Unit) {
    val candidates = (state.search as? SearchState.Results)?.candidates.orEmpty()
    LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(candidates, key = { i, c -> "${c.ids.recording ?: c.title}-${c.album}-$i" }) { index, c ->
            CandidateCard(
                c, best = isBestMatch(candidates, c), songDurationMs = state.song?.duration?.toLong(),
                artistImage = artistImage.takeIf { sameArtist(c.artist, state.form.current.artist) },
                onClick = { onSelect(c) },
                modifier = Modifier.animateItem().appearStaggered(index, "cand-${c.ids.recording}-$index-${c.album}"),
            )
        }
    }
}

private fun sameArtist(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

@Composable
private fun CandidateCard(
    c: MetadataCandidate,
    best: Boolean,
    songDurationMs: Long?,
    artistImage: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val content = if (best) colors.onPrimaryContainer else colors.onSurface
    Row(
        modifier.fillMaxWidth().clip(shape)
            .background(if (best) colors.primaryContainer else colors.surfaceContainerHigh)
            .then(if (best) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .bounceClickable(onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp)) {
            CandidateCover(c.coverUrl, c.title, Modifier.fillMaxSize(), RoundedCornerShape(16.dp))
            ArtistAvatar(c.artist, artistImage, 26.dp, Modifier.align(Alignment.BottomEnd).border(2.dp, if (best) colors.primaryContainer else colors.surfaceContainerHigh, CircleShape))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (best) Text("Best match", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = content)
            Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(c.artist, style = MaterialTheme.typography.bodyMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(c.album.takeIf { it.isNotBlank() }, c.year?.toString()).joinToString(" · ").ifEmpty { "Single" },
                style = MaterialTheme.typography.bodySmall, color = if (best) content else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                Chip("${c.score.toInt()}%", if (c.score >= com.juandev.otobit.core.metadata.MatchScorer.DEFAULT_THRESHOLD) colors.primary else colors.surfaceContainerHighest, if (c.score >= com.juandev.otobit.core.metadata.MatchScorer.DEFAULT_THRESHOLD) colors.onPrimary else colors.onSurfaceVariant)
                if (MatchScorer.isWeak(c)) Chip(WEAK_MATCH_LABEL, colors.errorContainer, colors.onErrorContainer)
                if (c.coverUnavailable) Chip(NO_COVER_LABEL, colors.surfaceContainerHighest, colors.onSurfaceVariant)
                durationDelta(songDurationMs, c.durationMs)?.let { Chip(it, colors.secondaryContainer, colors.onSecondaryContainer) }
                Chip(sourceLabel(c.source), colors.tertiaryContainer, colors.onTertiaryContainer)
            }
        }
    }
}

/** "±3 s" between the file and the candidate; null when either length is unknown. */
fun durationDelta(fileMs: Long?, candidateMs: Long?): String? {
    if (fileMs == null || candidateMs == null || fileMs <= 0 || candidateMs <= 0) return null
    return "±${abs(fileMs - candidateMs) / 1000} s"
}

fun sourceLabel(source: String) = when (source) { "musicbrainz" -> "MusicBrainz"; "itunes" -> "iTunes"; else -> source.replaceFirstChar(Char::uppercase) }

@Composable
private fun Chip(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Candidate thumbnail: fades in; a pattern cover while loading and when the image is missing (404). */
@Composable
private fun CandidateCover(url: String?, seedText: String, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    val context = LocalContext.current
    val request = androidx.compose.runtime.remember(url) { ImageRequest.Builder(context).data(url).crossfade(true).build() }
    Box(modifier.clip(shape)) {
        if (url == null) {
            PatternCover(seedText.hashCode(), Modifier.fillMaxSize(), shape)
        } else {
            SubcomposeAsyncImage(
                model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                loading = { PatternCover(seedText.hashCode(), Modifier.fillMaxSize(), shape) },
                error = { PatternCover(seedText.hashCode(), Modifier.fillMaxSize(), shape) },
            )
        }
    }
}

@Composable
private fun ShimmerList() {
    val colors = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "shimmerX",
    )
    val phase = if (reduced) 0.5f else x
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerHigh).padding(10.dp)
                    .drawWithContent {
                        drawContent()
                        val w = size.width
                        val start = -w * 0.4f + (w * 1.8f) * phase
                        drawRect(Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, colors.surfaceContainerHighest.copy(alpha = 0.7f), androidx.compose.ui.graphics.Color.Transparent), androidx.compose.ui.geometry.Offset(start, 0f), androidx.compose.ui.geometry.Offset(start + w * 0.4f, size.height)))
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(colors.surfaceContainerHighest))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(160.dp).height(14.dp).clip(CircleShape).background(colors.surfaceContainerHighest))
                    Box(Modifier.width(110.dp).height(12.dp).clip(CircleShape).background(colors.surfaceContainerHighest))
                    Box(Modifier.width(70.dp).height(12.dp).clip(CircleShape).background(colors.surfaceContainerHighest))
                }
            }
        }
    }
}

@Composable
private fun DiffPanel(
    state: EditorUiState,
    artistImage: String?,
    onSelect: (MetadataCandidate?) -> Unit,
    onToggle: (MetadataField) -> Unit,
    onApply: (all: Boolean) -> Unit,
) {
    val c = state.selected ?: return
    val colors = MaterialTheme.colorScheme
    val rows = state.diff
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).bounceClickable { onSelect(null) }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to results")
            }
            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                Text(c.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${c.artist} · ${sourceLabel(c.source)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ArtistAvatar(c.artist, artistImage.takeIf { sameArtist(c.artist, state.form.current.artist) }, 40.dp)
        }
        Spacer(Modifier.height(8.dp))
        if (state.enriching) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(ENRICHING_LABEL, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
            }
        } else if (state.enrichFailed) {
            Text(ENRICH_FAILED_NOTE, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        } else releaseSummary(c)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        }
        if (rows.isEmpty() && !state.enriching) {
            EmptyHint("Nothing to change: this song already matches.")
        } else {
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(rows, key = { _, r -> r.field.name }) { index, row ->
                    DiffRowItem(row, row.field in state.checked, state.cover, previewCover = c.coverUrl ?: row.candidate, onToggle = { onToggle(row.field) }, modifier = Modifier.animateItem().appearStaggered(index, "diff-${row.field}-${c.ids.recording}"))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { onApply(true) }, enabled = !state.applying, modifier = Modifier.weight(1f)) { Text("Apply all") }
                Button(onClick = { onApply(false) }, enabled = !state.applying && state.checked.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Text(if (state.applying) "Applying…" else "Apply ${state.checked.size}")
                }
            }
        }
    }
}

const val ENRICHING_LABEL = "Getting full details…"
const val ENRICH_FAILED_NOTE = "Couldn't get the full details; showing the basic match."

/** Display-only facts the overlay has no column for: "Album · Label · Disc 1 of 2 · Track 8 of 8". Null when there are none. */
fun releaseSummary(c: MetadataCandidate): String? = listOfNotNull(
    c.releaseType, c.label,
    c.discNumber?.let { d -> c.totalDiscs?.takeIf { it > 1 }?.let { "Disc $d of $it" } },
    c.trackNumber?.let { t -> c.totalTracks?.let { "Track $t of $it" } },
).joinToString(" · ").ifEmpty { null }

private fun fieldLabel(f: MetadataField) = when (f) {
    MetadataField.TITLE -> "Title"; MetadataField.ARTIST -> "Artist"; MetadataField.ALBUM -> "Album"
    MetadataField.ALBUM_ARTIST -> "Album artist"; MetadataField.YEAR -> "Year"; MetadataField.TRACK -> "Track"
    MetadataField.DISC -> "Disc"; MetadataField.GENRE -> "Genre"; MetadataField.COVER -> "Cover"
    MetadataField.LANGUAGE -> "Language"
}

@Composable
private fun DiffRowItem(row: DiffRow, checked: Boolean, currentCover: String?, previewCover: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    fun shown(value: String) = if (row.field == MetadataField.LANGUAGE) languageName(value) else value
    val box by animateColorAsState(if (checked) colors.primary else colors.surfaceContainerHighest, label = "diffCheck")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHigh)
            .graphicsLayer { alpha = if (row.locked || row.unavailable) 0.6f else 1f }
            .then(if (row.locked || row.unavailable) Modifier else Modifier.bounceClickable(onToggle)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(9.dp)).background(box), contentAlignment = Alignment.Center) {
            if (row.locked) Icon(painterResource(R.drawable.ic_chunky_lock), contentDescription = "Locked", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
            else if (checked) Icon(Icons.Default.Check, contentDescription = "Selected", tint = colors.onPrimary, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(fieldLabel(row.field) + if (row.locked) " · locked" else "", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            if (row.field == MetadataField.COVER) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    ArtworkImage(currentCover, Modifier.size(44.dp), RoundedCornerShape(10.dp))
                    Text("  →  ", style = MaterialTheme.typography.titleMedium, color = colors.primary)
                    if (row.unavailable) Text(NO_COVER_LABEL, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                    else CandidateCover(previewCover, row.candidate, Modifier.size(44.dp), RoundedCornerShape(10.dp))
                }
            } else {
                if (row.current.isNotBlank()) Text(shown(row.current), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textDecoration = TextDecoration.LineThrough, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(shown(row.candidate), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
