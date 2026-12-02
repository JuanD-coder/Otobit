package com.juandev.otobit.presentation.screens.ranking

import com.juandev.otobit.domain.model.hoursLabel
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.core.components.LibraryActionButtons
import com.juandev.otobit.core.components.LocalBottomChromePadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.RankMovement
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.NameWithRomaji
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.appearStaggered
import com.juandev.otobit.presentation.ui.components.bounceClickable
import java.time.YearMonth
import java.time.format.TextStyle as MonthStyle
import java.util.Locale

private fun YearMonth.label(): String = "${month.getDisplayName(MonthStyle.FULL, Locale.ENGLISH)} $year"
private fun YearMonth.shortLabel(): String = month.getDisplayName(MonthStyle.SHORT, Locale.ENGLISH)

fun playsLabel(plays: Int) = if (plays == 1) "1 play" else "$plays plays"

@Composable
fun RankingScreen(onBack: () -> Unit, viewModel: RankingViewModel = hiltViewModel()) {
    val month by viewModel.month.collectAsStateWithLifecycle()
    val canGoNext by viewModel.canGoNext.collectAsStateWithLifecycle()
    val listenedMs by viewModel.listenedMs.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") {
            Box(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
                JapanesePatternBackground(PatternShape.ASANOHA, Modifier.matchParentSize(), alpha = 0.07f)
                Column(Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ChunkyIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        Spacer(Modifier.weight(1f))
                        LibraryActionButtons()
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Top this month", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text(month.label() + if (listenedMs > 0) " · ${hoursLabel(listenedMs)} listened" else "", style = MaterialTheme.typography.titleMedium, color = colors.primary)
                    }
                    Row(Modifier.padding(start = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = viewModel::previousMonth, label = { Text("‹ ${month.minusMonths(1).shortLabel()}") })
                        AssistChip(onClick = viewModel::nextMonth, enabled = canGoNext, label = { Text("${month.plusMonths(1).shortLabel()} ›") })
                    }
                }
            }
        }
        if (entries.isEmpty()) {
            item(key = "empty") {
                StateView(
                    if (canGoNext) "No plays recorded in ${month.label()}" else "Play some songs this month to see your ranking",
                    icon = R.drawable.ic_chunky_trophy,
                )
            }
        } else {
            item(key = "hero-${entries.first().song.id}") {
                HeroCard(entries.first(), Modifier.animateItem().padding(horizontal = 16.dp)) { viewModel.playFrom(entries.first().song.id) }
            }
            item(key = "actions") {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { viewModel.playFrom(entries.first().song.id) }, modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = null, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Play all", style = MaterialTheme.typography.titleMedium)
                    }
                    FilledTonalIconButton(onClick = viewModel::shuffle, modifier = Modifier.size(52.dp)) {
                        Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle", modifier = Modifier.size(24.dp))
                    }
                }
            }
            items(entries.drop(1), key = { it.song.id }) { entry ->
                RankedSongRow(
                    entry,
                    Modifier.animateItem().appearStaggered(entry.rank - 2, "rank-$month-${entry.song.id}").padding(horizontal = 8.dp),
                ) { viewModel.playFrom(entry.song.id) }
            }
        }
    }
}

@Composable
private fun HeroCard(entry: RankedSong, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(colors.primaryContainer).bounceClickable(onClick)) {
        JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.matchParentSize(), alpha = 0.10f, base = colors.primaryContainer)
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(entry.song.artworkImgUri, Modifier.size(136.dp), RoundedCornerShape(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_trophy), contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(20.dp))
                    Text("#1", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                    // A surface pill keeps the tertiary/error arrows readable on the primary container.
                    MovementIndicator(entry.movement, Modifier.clip(CircleShape).background(colors.surface).padding(horizontal = 6.dp, vertical = 1.dp))
                }
                NameWithRomaji(entry.song.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2)
                Text(entry.song.artist, style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playsLabel(entry.plays), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
            }
        }
    }
}

/** One numbered row: big rank, movement, artwork, title (+ romaji), artist and play count. */
@Composable
fun RankedSongRow(entry: RankedSong, modifier: Modifier = Modifier, artworkSize: androidx.compose.ui.unit.Dp = 56.dp, onClick: () -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).bounceClickable(onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                entry.rank.toString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = if (entry.rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            MovementIndicator(entry.movement)
        }
        ArtworkImage(entry.song.artworkImgUri, Modifier.size(artworkSize), RoundedCornerShape(14.dp))
        Column(Modifier.weight(1f)) {
            NameWithRomaji(entry.song.title)
            Text(entry.song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(playsLabel(entry.plays), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Up in tertiary, down in error, a NEW chip, or a dash when the position did not change. */
@Composable
fun MovementIndicator(movement: RankMovement, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val style: TextStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp)
    when (movement) {
        is RankMovement.Up -> Text("▲${movement.places}", style = style, color = colors.tertiary, modifier = modifier)
        is RankMovement.Down -> Text("▼${movement.places}", style = style, color = colors.error, modifier = modifier)
        RankMovement.Same -> Text("–", style = style, color = colors.onSurfaceVariant, modifier = modifier)
        RankMovement.New -> Text(
            "NEW",
            style = style,
            color = colors.onTertiaryContainer,
            modifier = modifier.clip(CircleShape).background(colors.tertiaryContainer).padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}
