package com.juandev.otobit.presentation.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R

/** The third button of a [HeroHeader]. */
class HeroAction(@DrawableRes val icon: Int, val label: String, val onClick: () -> Unit)

/**
 * The top of a list of songs: [art] from edge to edge, behind the status bar and fading into the page, then the name,
 * [below] it, what the list holds, and the buttons; with [canPlay] false nothing can be played. [front] stays out of the fading.
 * Put it in a screen that draws under the status bar.
 */
@Composable
fun HeroHeader(
    title: String,
    meta: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    action: HeroAction? = null,
    canPlay: Boolean = true,
    below: @Composable () -> Unit = {},
    front: @Composable BoxScope.() -> Unit = {},
    art: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().aspectRatio(HERO_RATIO).clipToBounds()) {
            art()
            // Enough of the page color at the top for the clock to read, and all of it at the bottom.
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(alpha = 0.55f), 0.16f to Color.Transparent, 0.55f to Color.Transparent,
                        0.82f to colors.background.copy(alpha = 0.8f), 1f to colors.background,
                    ),
                ),
            )
            front()
            Text(
                title,
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = colors.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp),
            )
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            RomajiLine(title, MaterialTheme.typography.titleMedium)
            below()
            Text(meta, style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Button(onClick = onPlay, enabled = canPlay, shape = RoundedCornerShape(26.dp), modifier = Modifier.weight(1f).height(HeroButton)) {
                    Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Play all", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                FilledTonalIconButton(onClick = onShuffle, enabled = canPlay, shape = RoundedCornerShape(22.dp), modifier = Modifier.size(HeroButton)) {
                    Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle", modifier = Modifier.size(24.dp))
                }
                if (action != null) OutlinedIconButton(onClick = action.onClick, shape = RoundedCornerShape(22.dp), modifier = Modifier.size(HeroButton)) {
                    Icon(painterResource(action.icon), contentDescription = action.label, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

private val HeroButton = 60.dp
private const val HERO_RATIO = 1.05f

/** Back and [actions] over a [HeroHeader]; the page color and the [title] come in as the header scrolls away. */
@Composable
fun HeroTopBar(title: String, list: LazyListState, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    val away by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > SCROLLED_PX } }
    val shown by animateFloatAsState(if (away) 1f else 0f, rememberEffectsSpec(), label = "heroBar")
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f * shown))
            .statusBarsPadding().height(56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text(
            title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).alpha(shown),
        )
        actions()
    }
}

private const val SCROLLED_PX = 600
