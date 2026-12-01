package com.juandev.otobit.presentation.screens.home

import com.juandev.otobit.core.components.LocalBottomChromePadding
import com.juandev.otobit.presentation.ui.components.RomajiLine
import com.juandev.otobit.presentation.ui.components.JapanesePatternBackground
import com.juandev.otobit.presentation.ui.components.PatternShape
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.presentation.screens.ranking.RankedSongRow
import com.juandev.otobit.presentation.ui.components.AlbumCard
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.EmptyHint
import com.juandev.otobit.presentation.ui.components.ProfileAvatar
import com.juandev.otobit.presentation.ui.components.appearStaggered
import com.juandev.otobit.presentation.ui.components.bounceClickable

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onAlbumClick: (Album) -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenCollection: (kind: String, title: String) -> Unit,
    onOpenMonthlyTop: () -> Unit,
    searchPillModifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val forgotten by viewModel.forgotten.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val monthlyTop by viewModel.monthlyTop.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = LocalBottomChromePadding.current),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        staged(0) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .then(searchPillModifier)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .bounceClickable(onOpenSearch)
                        .padding(horizontal = 18.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Search", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                }
                ChunkyIconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
            }
        }
        staged(1) { WelcomeBanner(viewModel.greeting, profile, onOpenSettings, (recentlyPlayed + recentlyAdded).mapNotNull { it.artworkImgUri }.distinct().take(4)) }
        staged(2) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                QuickAction("History", R.drawable.ic_chunky_history, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer) {
                    onOpenCollection(SongCollection.RECENT, "History")
                }
                QuickAction("Starred", R.drawable.ic_chunky_favorite, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) {
                    onOpenCollection(SongCollection.FAVORITES, "Starred songs")
                }
                QuickAction("Top played", R.drawable.ic_chunky_top, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer) {
                    onOpenCollection(SongCollection.MOST_PLAYED, "Most played")
                }
                QuickAction("Shuffle", R.drawable.ic_chunky_shuffle, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, viewModel::shuffleAll)
            }
        }
        staged(3) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    MixCard(
                        title = "Rediscover", subtitle = "FROM YOUR PAST", artworks = forgotten.mapNotNull { it.artworkImgUri }.distinct().take(4),
                        container = MaterialTheme.colorScheme.secondaryContainer, content = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) { onOpenCollection(SongCollection.FORGOTTEN, "Rediscover") }
                }
                item {
                    MixCard(
                        title = viewModel.mixTitle, subtitle = "FOR THIS HOUR", artworks = recentlyAdded.mapNotNull { it.artworkImgUri }.distinct().take(4),
                        container = MaterialTheme.colorScheme.tertiaryContainer, content = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = viewModel::playMix,
                    )
                }
            }
        }
        staged(10) { SectionHeader("Top this month", onOpenMonthlyTop) }
        staged(11) {
            if (monthlyTop.isEmpty()) EmptyHint("Play some songs this month to see your ranking", Modifier.padding(horizontal = 16.dp))
            else Column(Modifier.padding(horizontal = 8.dp)) {
                monthlyTop.forEach { entry ->
                    RankedSongRow(entry, artworkSize = 48.dp) { viewModel.playFrom(monthlyTop.map { it.song }, entry.song.id) }
                }
            }
        }
        staged(4) { SectionHeader("Listen again") { onOpenCollection(SongCollection.RECENT, "History") } }
        staged(5) {
            if (recentlyPlayed.isEmpty()) EmptyHint("Play some songs to see them here.", Modifier.padding(horizontal = 16.dp))
            else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recentlyPlayed, key = { it.id }) { song ->
                    Column(Modifier.animateItem().width(140.dp).clip(RoundedCornerShape(20.dp)).bounceClickable { viewModel.playFrom(recentlyPlayed, song.id) }.padding(bottom = 8.dp)) {
                        ArtworkImage(song.artworkImgUri, Modifier.size(140.dp))
                        Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp))
                        RomajiLine(song.title, modifier = Modifier.padding(horizontal = 6.dp))
                        Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        }
        staged(6) { SectionHeader("Recently added") { onOpenCollection(SongCollection.RECENT_ADDED, "Recently added") } }
        staged(7) {
            if (recentlyAdded.isEmpty()) EmptyHint("New songs on your device show up here.", Modifier.padding(horizontal = 16.dp))
            else LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                modifier = Modifier.height(136.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(recentlyAdded, key = { it.id }) { song -> SongTile(song, Modifier.animateItem()) { viewModel.playFrom(recentlyAdded, song.id) } }
            }
        }
        staged(8) { SectionHeader("Albums for you", onOpenAlbums) }
        staged(9) {
            if (albums.isEmpty()) EmptyHint("Albums from your music appear here.", Modifier.padding(horizontal = 16.dp))
            else LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                items(albums, key = { it.id }) { album -> AlbumCard(album, { onAlbumClick(album) }, Modifier.animateItem().width(160.dp)) }
            }
        }
    }
}

/** A Home section whose first appearance fades and slides up, [index] x 40 ms after the screen opens. */
private fun LazyListScope.staged(index: Int, content: @Composable () -> Unit) {
    item { Box(Modifier.appearStaggered(index, "home$index")) { content() } }
}

@Composable
private fun WelcomeBanner(greeting: String, profile: UserProfile, onAvatarClick: () -> Unit, artworks: List<String>) {
    Box(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.fillMaxSize()) {
            artworks.forEach { ArtworkImage(it, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp)) }
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)))))
        JapanesePatternBackground(PatternShape.SEIGAIHA, Modifier.fillMaxSize(), alpha = 0.10f, base = MaterialTheme.colorScheme.primaryContainer)
        Row(Modifier.fillMaxSize().padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(profile.welcomeTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            ProfileAvatar(profile, 56.dp, Modifier.bounceClickable(onAvatarClick))
        }
    }
}

@Composable
private fun QuickAction(label: String, @DrawableRes icon: Int, container: Color, content: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp).clip(RoundedCornerShape(20.dp)).bounceClickable(onClick).padding(vertical = 4.dp)) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(container), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

private fun mixPattern(title: String) = listOf(PatternShape.ASANOHA, PatternShape.KIKKO, PatternShape.SHIPPO, PatternShape.UROKO)[title.hashCode().mod(4)]

@Composable
private fun MixCard(title: String, subtitle: String, artworks: List<String>, container: Color, content: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(280.dp)
            .height(168.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(container)
            .bounceClickable(onClick),
    ) {
        Row(Modifier.fillMaxSize()) { artworks.forEach { ArtworkImage(it, Modifier.weight(1f).fillMaxSize(), RoundedCornerShape(0.dp)) } }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(container.copy(alpha = 0.35f), container))))
        JapanesePatternBackground(mixPattern(title), Modifier.fillMaxSize(), alpha = 0.08f, base = container)
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.8f))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionHeader(title: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp).clip(RoundedCornerShape(12.dp)).bounceClickable(onClick).padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("  →", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SongTile(song: SongData, modifier: Modifier, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.width(280.dp).clip(RoundedCornerShape(16.dp)).bounceClickable(onClick),
    ) {
        ArtworkImage(song.artworkImgUri, Modifier.size(64.dp), RoundedCornerShape(14.dp))
        Column {
            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RomajiLine(song.title)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
