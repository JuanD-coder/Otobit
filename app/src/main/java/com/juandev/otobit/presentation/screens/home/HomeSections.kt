package com.juandev.otobit.presentation.screens.home

import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.juandev.otobit.domain.model.RankMovement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.ListeningSummary
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.hoursLabel
import com.juandev.otobit.presentation.screens.ranking.MovementIndicator
import com.juandev.otobit.presentation.screens.ranking.playsLabel
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.bounceClickable
import java.time.format.TextStyle as DayStyle
import java.util.Locale

private val MosaicGap = 10.dp

/** "Suggestions" and its refresh button, then one mosaic of covers per mix. */
@Composable
internal fun Suggestions(mixes: List<HomeMix>, onRefresh: () -> Unit, onPlay: (HomeMix, SongData) -> Unit, modifier: Modifier = Modifier) {
    val pager = rememberPagerState { mixes.size }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Suggestions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            ChunkyIconButton(onClick = onRefresh) { Icon(painterResource(R.drawable.ic_chunky_refresh), contentDescription = "Refresh suggestions", tint = MaterialTheme.colorScheme.primary) }
        }
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp) { page ->
            val mix = mixes[page]
            Mosaic(mix, mirrored = page % 2 == 1) { onPlay(mix, it) }
        }
        if (mixes.size > 1) Row(Modifier.fillMaxWidth().padding(top = 10.dp).clearAndSetSemantics {}, Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            mixes.indices.forEach { i ->
                val on = i == pager.currentPage
                Box(Modifier.size(width = if (on) 20.dp else 8.dp, height = 8.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
            }
        }
    }
}

/** Five columns: a title tile and a big cover of 2x2 with two small covers between them, over a row of five. */
@Composable
private fun Mosaic(mix: HomeMix, mirrored: Boolean, onPlay: (SongData) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val unit = (maxWidth - MosaicGap * 4) / 5
        val big = unit * 2 + MosaicGap
        // A short mix repeats its covers rather than leaving holes.
        fun song(i: Int) = mix.songs[i % mix.songs.size]
        val title: @Composable () -> Unit = { MixTile(mix, Modifier.size(big)) { onPlay(mix.songs.first()) } }
        val cover: @Composable () -> Unit = { MosaicCover(song(0), big, onPlay) }
        Column(verticalArrangement = Arrangement.spacedBy(MosaicGap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(MosaicGap)) {
                if (mirrored) cover() else title()
                Column(verticalArrangement = Arrangement.spacedBy(MosaicGap)) {
                    MosaicCover(song(1), unit, onPlay)
                    MosaicCover(song(2), unit, onPlay)
                }
                if (mirrored) title() else cover()
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MosaicGap)) {
                for (i in 3 until MOSAIC_SIZE) MosaicCover(song(i), unit, onPlay)
            }
        }
    }
}

@Composable
private fun MixTile(mix: HomeMix, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(28.dp)).background(colors.primaryContainer).bounceClickable(onClick)) {
        JapanesePatternBackground(if (mix.title.hashCode() % 2 == 0) PatternShape.SEIGAIHA else PatternShape.ASANOHA, Modifier.matchParentSize(), alpha = 0.10f, base = colors.primaryContainer)
        Column(Modifier.matchParentSize().padding(16.dp)) {
            Text(mix.subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onPrimaryContainer.copy(alpha = 0.8f), maxLines = 1)
            Text(mix.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(CircleShape).background(colors.onPrimaryContainer), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = "Play ${mix.title}", tint = colors.primaryContainer, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun MosaicCover(song: SongData, size: Dp, onPlay: (SongData) -> Unit) {
    val shape = RoundedCornerShape(if (size > 100.dp) 28.dp else 18.dp)
    Box(Modifier.size(size).clip(shape).bounceClickable { onPlay(song) }.semantics { contentDescription = "Play ${song.title}" }) {
        ArtworkImage(song.artworkImgUri, Modifier.matchParentSize(), shape)
    }
}

/** The month's ranking side by side, each cover standing on a huge outlined number. */
@Composable
internal fun TopRow(entries: List<RankedSong>, onPlay: (RankedSong) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(entries, key = { it.song.id }) { entry ->
            Column(Modifier.animateItem().width(176.dp).clip(RoundedCornerShape(24.dp)).bounceClickable { onPlay(entry) }) {
                Box(Modifier.fillMaxWidth().height(132.dp)) {
                    BigNumber(entry.rank, Modifier.align(Alignment.BottomStart))
                    ArtworkImage(entry.song.artworkImgUri, Modifier.align(Alignment.TopEnd).size(124.dp), RoundedCornerShape(24.dp))
                    // "NEW" comes with its own background.
                    val badge = if (entry.movement == RankMovement.New) Modifier else Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(horizontal = 8.dp, vertical = 2.dp)
                    MovementIndicator(entry.movement, Modifier.align(Alignment.TopEnd).padding(8.dp).then(badge))
                }
                Column(Modifier.padding(start = 52.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                    Text(entry.song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${entry.song.artist} · ${playsLabel(entry.plays)}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The rank, drawn by its real outline: whatever font the phone uses, its foot rests on the bottom edge and is never cut. */
@Composable
private fun BigNumber(rank: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val fill = colors.surfaceContainerHighest.toArgb()
    val line = colors.primary.toArgb()
    Spacer(
        modifier.size(BigNumberWidth, BigNumberHeight).semantics { contentDescription = rank.toString() }.drawWithCache {
            val text = rank.toString()
            val stroke = 3.dp.toPx()
            val bounds = android.graphics.Rect()
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 900, false)
                strokeWidth = stroke
                strokeJoin = android.graphics.Paint.Join.ROUND
                textSize = size.height
            }
            paint.getTextBounds(text, 0, text.length, bounds)
            paint.textSize = size.height * minOf((size.height - stroke) / bounds.height(), (size.width - stroke) / bounds.width())
            paint.getTextBounds(text, 0, text.length, bounds)
            onDrawBehind {
                drawIntoCanvas { canvas ->
                    val x = stroke / 2 - bounds.left
                    val y = size.height - stroke / 2 - bounds.bottom
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.color = fill
                    canvas.nativeCanvas.drawText(text, x, y, paint)
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.color = line
                    canvas.nativeCanvas.drawText(text, x, y, paint)
                }
            }
        },
    )
}

private val BigNumberWidth = 96.dp
private val BigNumberHeight = 112.dp

/** Time listened: today big, the last seven days as bars (a tap shows one day), then week, month and total. */
@Composable
internal fun ListeningCard(summary: ListeningSummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val today = summary.week.lastIndex
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val shown = picked.takeIf { it in summary.week.indices } ?: today
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.surfaceContainer).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_hours), contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Text(
                        if (shown == today) "Listened today" else "Listened on ${summary.week[shown].first.dayOfWeek.getDisplayName(DayStyle.FULL, Locale.ENGLISH)}",
                        style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                    )
                }
                Text(hoursLabel(summary.week.getOrNull(shown)?.second ?: 0), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            FilledTonalButton(onClick = onOpen) { Text("Statistics") }
        }
        val max = summary.week.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        Row(Modifier.fillMaxWidth().height(96.dp), Arrangement.spacedBy(8.dp)) {
            summary.week.forEachIndexed { i, (day, ms) ->
                val name = day.dayOfWeek.getDisplayName(DayStyle.FULL, Locale.ENGLISH)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).bounceClickable { picked = i }
                        .clearAndSetSemantics { contentDescription = "$name: ${hoursLabel(ms)}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth(), Alignment.BottomCenter) {
                        Box(
                            Modifier.width(20.dp).fillMaxHeight((ms.toFloat() / max).coerceAtLeast(0.04f))
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(if (i == shown) colors.primary else colors.primary.copy(alpha = 0.35f)),
                        )
                    }
                    Text(
                        day.dayOfWeek.getDisplayName(DayStyle.NARROW, Locale.ENGLISH), style = MaterialTheme.typography.labelMedium,
                        color = if (i == shown) colors.onSurface else colors.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            listOf("7 days" to summary.weekMs, "This month" to summary.monthMs, "Total" to summary.totalMs).forEach { (label, ms) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(hoursLabel(ms), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}
