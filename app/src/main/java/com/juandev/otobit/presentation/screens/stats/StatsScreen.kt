package com.juandev.otobit.presentation.screens.stats

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.components.LibraryActionButtons
import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.domain.model.ListeningStats
import com.juandev.otobit.domain.model.StatsRange
import com.juandev.otobit.domain.model.hoursLabel
import com.juandev.otobit.presentation.screens.ranking.playsLabel
import com.juandev.otobit.presentation.screens.settings.Pill
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.NameWithRomaji
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.presentation.ui.components.bounceClickable
import java.text.NumberFormat
import java.util.Locale

@Composable
fun StatsScreen(onBack: () -> Unit, onArtistClick: (String) -> Unit, onAlbumClick: (Long, String) -> Unit, viewModel: StatsViewModel = hiltViewModel()) {
    val range by viewModel.range.collectAsStateWithLifecycle()
    val read by viewModel.stats.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Box(Modifier.fillMaxWidth().background(colors.surfaceContainerLow)) {
                JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.matchParentSize(), alpha = 0.07f)
                Column(Modifier.padding(top = 4.dp, bottom = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChunkyIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        Spacer(Modifier.weight(1f))
                        LibraryActionButtons()
                    }
                    Text(
                        "Your listening", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp), Arrangement.spacedBy(8.dp)) {
                        StatsRange.entries.forEach { Pill(it.label, Modifier.widthIn(min = 72.dp), selected = it == range) { viewModel.show(it) } }
                    }
                }
            }
        }
        val stats = read ?: return@LazyColumn
        if (stats.isEmpty) {
            item(key = "empty") {
                StateView(
                    if (range == StatsRange.ALL) "Nothing listened to yet" else "Nothing listened to in this time",
                    detail = "Play some songs and see here what you listen to", icon = R.drawable.ic_chunky_hours,
                )
            }
            return@LazyColumn
        }
        item(key = "time") { TimeCard(stats, range, Modifier.padding(horizontal = 16.dp)) }
        item(key = "numbers") { Numbers(stats, Modifier.padding(horizontal = 16.dp)) }
        if (stats.topSongs.isNotEmpty()) {
            title("Top songs")
            stats.topSongs.forEachIndexed { i, top ->
                item(key = "song-${top.song.id}") {
                    TopRow(i + 1, top.song.title, top.song.artist, top.song.artworkImgUri, RoundedCornerShape(14.dp), top.ms, top.plays) { viewModel.play(top.song.id) }
                }
            }
        }
        if (stats.topArtists.isNotEmpty()) {
            title("Top artists")
            stats.topArtists.forEachIndexed { i, top ->
                item(key = "artist-${top.name}") {
                    TopRow(i + 1, top.name, playsLabel(top.plays), top.artworkUri, CircleShape, top.ms, top.plays) { onArtistClick(top.name) }
                }
            }
        }
        if (stats.topAlbums.isNotEmpty()) {
            title("Top albums")
            stats.topAlbums.forEachIndexed { i, top ->
                item(key = "album-${top.albumId}") {
                    TopRow(i + 1, top.name, top.subtitle, top.artworkUri, RoundedCornerShape(14.dp), top.ms, top.plays) { top.albumId?.let { onAlbumClick(it, top.name) } }
                }
            }
        }
        if (stats.busiestHour != null) item(key = "hours") { HoursCard(stats, Modifier.padding(horizontal = 16.dp)) }
    }
}

private fun LazyListScope.title(text: String) = item(key = text) {
    Text(
        text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun ChartCard(@DrawableRes icon: Int, label: String, value: String, detail: String, modifier: Modifier, chart: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.surfaceContainer).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(icon), contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        chart()
    }
}

@Composable
private fun TimeCard(stats: ListeningStats, range: StatsRange, modifier: Modifier) {
    var picked by rememberSaveable(range) { mutableIntStateOf(-1) }
    val most = stats.bars.indices.maxByOrNull { stats.bars[it].ms } ?: 0
    val shown = picked.takeIf { it in stats.bars.indices } ?: most
    val bar = stats.bars.getOrNull(shown)
    ChartCard(
        R.drawable.ic_chunky_hours, "Time listened", hoursLabel(stats.totalMs),
        when {
            bar == null || stats.totalMs == 0L -> "Time is counted while a song plays"
            shown == most -> "The most: ${bar.name}, ${hoursLabel(bar.ms)}"
            else -> "${bar.name}: ${hoursLabel(bar.ms)}"
        },
        modifier,
    ) {
        if (stats.totalMs > 0) Bars(
            stats.bars.map { it.ms }, stats.bars.map { it.label }, shown, 20.dp,
            describe = { "${stats.bars[it].name}: ${hoursLabel(stats.bars[it].ms)}" },
        ) { picked = it }
    }
}

@Composable
private fun HoursCard(stats: ListeningStats, modifier: Modifier) {
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val busiest = stats.busiestHour ?: 0
    val shown = picked.takeIf { it in stats.hours.indices } ?: busiest
    ChartCard(
        R.drawable.ic_chunky_timer, "Your hour", hourLabel(busiest),
        if (shown == busiest) "When you play the most: ${playsLabel(stats.hours[shown])}" else "${hourLabel(shown)}: ${playsLabel(stats.hours[shown])}",
        modifier,
    ) {
        Bars(
            stats.hours.map { it.toLong() }, List(24) { if (it % 6 == 0) hourLabel(it) else "" }, shown, 8.dp,
            describe = { "${hourLabel(it)}: ${playsLabel(stats.hours[it])}" },
        ) { picked = it }
    }
}

private fun hourLabel(hour: Int) = "${if (hour % 12 == 0) 12 else hour % 12} ${if (hour < 12) "AM" else "PM"}"

/** One bar per value; a tap or a drag across them picks the nearest one, however thin it is. */
@Composable
private fun Bars(values: List<Long>, labels: List<String>, shown: Int, width: Dp, describe: (Int) -> String, onPick: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val max = values.maxOrNull()?.coerceAtLeast(1) ?: 1
    val pick by rememberUpdatedState(onPick)
    Row(
        Modifier.fillMaxWidth().height(128.dp)
            .pointerInput(values.size) { detectTapGestures { pick(nearest(it.x, size.width, values.size)) } }
            .pointerInput(values.size) { detectHorizontalDragGestures { change, _ -> pick(nearest(change.position.x, size.width, values.size)) } },
    ) {
        values.forEachIndexed { i, value ->
            Column(Modifier.weight(1f).fillMaxHeight().clearAndSetSemantics { contentDescription = describe(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 1.dp), Alignment.BottomCenter) {
                    Box(
                        Modifier.widthIn(max = width).fillMaxWidth().fillMaxHeight((value.toFloat() / max).coerceAtLeast(0.02f))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                when {
                                    i == shown -> colors.primary
                                    value == 0L -> colors.outlineVariant
                                    else -> colors.primary.copy(alpha = 0.45f)
                                },
                            ),
                    )
                }
                // May be wider than a thin bar.
                Text(
                    labels[i], style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                    color = if (i == shown) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp).wrapContentWidth(unbounded = true),
                )
            }
        }
    }
}

private fun nearest(x: Float, width: Int, count: Int) = if (width == 0) 0 else (x * count / width).toInt().coerceIn(0, count - 1)

@Composable
private fun Numbers(stats: ListeningStats, modifier: Modifier) {
    val count = NumberFormat.getIntegerInstance(Locale.ENGLISH)
    val numbers = listOf(
        count.format(stats.plays) to if (stats.plays == 1) "Play" else "Plays",
        count.format(stats.songs) to if (stats.songs == 1) "Song" else "Songs",
        count.format(stats.artists) to if (stats.artists == 1) "Artist" else "Artists",
        hoursLabel(stats.averageMs) to "A day, on average",
        count.format(stats.streak) to if (stats.streak == 1) "Day in a row" else "Days in a row",
    )
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        listOf(numbers.take(3), numbers.drop(3)).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun TopRow(rank: Int, name: String, detail: String, picture: String?, shape: Shape, ms: Long, plays: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).bounceClickable(onClick).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "$rank", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            color = if (rank == 1) colors.primary else colors.onSurface, modifier = Modifier.width(28.dp),
        )
        ArtworkImage(picture, Modifier.size(56.dp), shape)
        Column(Modifier.weight(1f)) {
            NameWithRomaji(name)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Plays from before time was counted have none.
        Text(if (ms > 0) hoursLabel(ms) else playsLabel(plays), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
    }
}
