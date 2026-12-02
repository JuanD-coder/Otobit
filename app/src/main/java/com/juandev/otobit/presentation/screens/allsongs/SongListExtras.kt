package com.juandev.otobit.presentation.screens.allsongs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.core.components.ChromeContentGap
import com.juandev.otobit.core.components.FloatingSideMargin
import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.SongSortBy
import com.juandev.otobit.presentation.ui.components.NowPlayingBars
import com.juandev.otobit.presentation.ui.components.OtobitSheet
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import kotlinx.coroutines.launch

/** Where the playing song is, seen from the rows on screen. */
internal enum class PlayingPlace { ABOVE, BELOW, VISIBLE, NOWHERE }

internal fun playingPlace(row: Int?, firstVisible: Int, lastVisible: Int): PlayingPlace = when {
    row == null || lastVisible < firstVisible -> PlayingPlace.NOWHERE
    row < firstVisible -> PlayingPlace.ABOVE
    row > lastVisible -> PlayingPlace.BELOW
    else -> PlayingPlace.VISIBLE
}

/** A small pill, there only while the playing song ([row]) is out of sight; it scrolls the list to it. */
@Composable
fun NowPlayingButton(rows: LazyListState, row: Int?, isPlaying: Boolean, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val target by rememberUpdatedState(row)
    val place by remember(rows) {
        derivedStateOf {
            val visible = rows.layoutInfo.visibleItemsInfo
            playingPlace(target, visible.firstOrNull()?.index ?: 0, visible.lastOrNull()?.index ?: -1)
        }
    }
    AnimatedVisibility(
        visible = place == PlayingPlace.ABOVE || place == PlayingPlace.BELOW,
        enter = fadeIn() + scaleIn(initialScale = 0.8f),
        exit = fadeOut() + scaleOut(targetScale = 0.8f),
        modifier = modifier.padding(end = FloatingSideMargin, bottom = LocalBottomChromePadding.current + ChromeContentGap),
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(
            onClick = {
                val to = target ?: return@Surface
                // The row lands a third of the way down, not glued to the top.
                val offset = -rows.layoutInfo.viewportSize.height / 3
                scope.launch { if (reduced) rows.scrollToItem(to, offset) else rows.animateScrollToItem(to, offset) }
            },
            shape = CircleShape,
            color = colors.secondaryContainer.copy(alpha = 0.94f),
            contentColor = colors.onSecondaryContainer,
            shadowElevation = 4.dp,
            modifier = Modifier.semantics { contentDescription = "Go to the playing song" },
        ) {
            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                NowPlayingBars(animate = isPlaying, color = colors.onSecondaryContainer)
                Icon(painterResource(R.drawable.ic_chunky_locate), contentDescription = null)
            }
        }
    }
}

@Composable
fun SongSortSheet(sort: SongSort, onChoose: (SongSortBy) -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OtobitSheet(onDismissRequest = onDismiss) {
        Text("Sort by", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        SongSortBy.entries.forEach { by ->
            val selected = by == sort.by
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 2.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .selectable(selected, role = Role.RadioButton) { onChoose(by) }
                    .semantics { if (selected) contentDescription = by.label + if (sort.descending) ", descending" else ", ascending" }
                    .padding(horizontal = 16.dp)
                    .heightIn(min = 56.dp),
            ) {
                Text(by.label, style = MaterialTheme.typography.titleMedium, color = if (selected) colors.primary else colors.onSurface)
                Spacer(Modifier.weight(1f))
                if (selected) Text(if (sort.descending) "↓" else "↑", style = MaterialTheme.typography.titleLarge, color = colors.primary)
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
