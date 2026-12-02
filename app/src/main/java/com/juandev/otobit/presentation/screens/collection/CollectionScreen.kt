package com.juandev.otobit.presentation.screens.collection

import com.juandev.otobit.domain.model.collageArtworks
import com.juandev.otobit.presentation.ui.components.PlaylistCover
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.core.components.LibraryActionButtons
import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.juandev.otobit.core.external.openArtistOnPlatform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.juandev.otobit.R
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.presentation.screens.allsongs.SongItem
import com.juandev.otobit.presentation.screens.allsongs.SongListActions
import com.juandev.otobit.presentation.screens.allsongs.rememberSongListState
import com.juandev.otobit.presentation.screens.allsongs.songListBottomPadding
import com.juandev.otobit.presentation.ui.components.AlbumCard
import com.juandev.otobit.presentation.ui.components.ArtworkBackdrop
import com.juandev.otobit.presentation.ui.components.ArtworkImage
import com.juandev.otobit.presentation.ui.components.artworkEnter

private val AUTO_KINDS = setOf(
    SongCollection.RECENT, SongCollection.FAVORITES, SongCollection.MOST_PLAYED,
    SongCollection.FORGOTTEN, SongCollection.RECENT_ADDED,
)

private fun autoKindIcon(kind: String): Int = when (kind) {
    SongCollection.FAVORITES -> R.drawable.ic_chunky_favorite
    SongCollection.MOST_PLAYED -> R.drawable.ic_chunky_top
    SongCollection.FORGOTTEN -> R.drawable.ic_chunky_sleep
    SongCollection.RECENT_ADDED -> R.drawable.ic_chunky_playlists
    else -> R.drawable.ic_chunky_history
}

/**
 * Oto-style detail for albums, artists and the automatic collections: a blurred-artwork header, big hero,
 * Play + Shuffle, then the tracks. [onAlbumClick] / [onArtistClick] stay no-ops until the caller wires navigation.
 */
@Composable
fun CollectionScreen(
    onBack: () -> Unit,
    onAlbumClick: (Album) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onEditInfo: (songId: Long) -> Unit = {},
    viewModel: CollectionViewModel = hiltViewModel(),
) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val photoSearch by viewModel.photoSearch.collectAsStateWithLifecycle()
    val discography by viewModel.discography.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val currentSongId by viewModel.currentSongId.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val list = rememberSongListState()
    val listState = rememberLazyListState()
    // 0 at rest, 1 once the header has mostly scrolled away.
    val barProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / 500f).coerceIn(0f, 1f)
        }
    }
    val kind = viewModel.kind
    val isArtist = kind == SongCollection.ARTIST
    val isAlbum = kind == SongCollection.ALBUM

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = songListBottomPadding(list))) {
            item(key = "header") {
                val artistImage = profile?.imagePath?.takeIf { isArtist }
                if (artistImage != null) {
                    ArtistHero(
                        imagePath = artistImage,
                        name = viewModel.title,
                        stats = artistMeta(songs),
                        onPlay = { songs.firstOrNull()?.let { viewModel.play(it.id) } },
                        onShuffle = viewModel::shuffle,
                    )
                } else {
                    CollectionHeader(
                        kind = kind,
                        title = viewModel.title,
                        artist = if (isAlbum) songs.firstOrNull()?.knownArtist else null,
                        artworkUri = songs.firstOrNull()?.artworkImgUri,
                        collage = collageArtworks(songs.map { it.artworkImgUri }),
                        meta = when {
                            isArtist -> artistMeta(songs)
                            isAlbum -> albumMeta(songs)
                            else -> collectionMeta(songs)
                        },
                        onArtistClick = onArtistClick,
                        onPlay = { songs.firstOrNull()?.let { viewModel.play(it.id) } },
                        onShuffle = viewModel::shuffle,
                    )
                }
            }
            if (isArtist) {
                item(key = "links") {
                    ArtistLinks(profile?.spotifyUrl, profile?.youtubeMusicUrl, profile?.imagePath != null, { viewModel.searchPhotos() }) { platform, url ->
                        openArtistOnPlatform(context, platform, viewModel.title, url)
                    }
                }
                discography.latest?.let { latest ->
                    item(key = "latest") { LatestReleaseCard(latest, onClick = { onAlbumClick(latest.album) }) }
                }
                if (discography.albums.isNotEmpty()) {
                    item(key = "albums-title") { SectionTitle("Albums") }
                    item(key = "albums-row") { AlbumRow(discography.albums, onAlbumClick) }
                }
                if (discography.singles.isNotEmpty()) {
                    item(key = "singles-title") { SectionTitle("Singles & EPs") }
                    item(key = "singles-row") { AlbumRow(discography.singles, onAlbumClick) }
                }
                profile?.about?.let { about ->
                    item(key = "about") { AboutCard(viewModel.title, about, aboutOpen) { aboutOpen = it } }
                }
                if (songs.isNotEmpty()) item(key = "songs-title") { SectionTitle("Songs") }
            }
            if (songs.isEmpty()) item(key = "empty") { StateView(viewModel.emptyMessage, Modifier.animateItem(), icon = R.drawable.ic_chunky_songs) }
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                SongItem(
                    song = song,
                    onItemClick = { viewModel.play(song.id) },
                    modifier = Modifier.animateItem(),
                    isSelected = song.id == currentSongId,
                    isPlaying = isPlaying,
                    trackNumber = if (isAlbum) index + 1 else null,
                    menuItems = list.menuFor(song, onEditInfo, if (viewModel.isPlaylist) viewModel::removeFromPlaylist else null),
                    list = list,
                )
            }
        }
        photoSearch?.let { ArtistPhotoSheet(it, viewModel::searchPhotos, viewModel::usePhoto, viewModel::closePhotoSearch) }
        CompactBar(title = viewModel.title, progress = barProgress, onBack = onBack)
        SongListActions(
            list, songs, onPlay = viewModel::playOnly,
            onRemove = if (viewModel.isPlaylist) { ids -> ids.forEach(viewModel::removeFromPlaylist) } else null,
        )
    }
}

@Composable
private fun AlbumRow(entries: List<AlbumEntry>, onAlbumClick: (Album) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(entries, key = { it.album.id }) { entry ->
            AlbumCard(entry.album, onClick = { onAlbumClick(entry.album) }, modifier = Modifier.animateItem().width(150.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** Back button always; a translucent surface with the title fades in as the header scrolls away. */
@Composable
private fun CompactBar(title: String, progress: Float, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(56.dp)) {
        Box(
            Modifier.fillMaxSize().alpha(progress)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f)),
        )
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp).alpha(progress),
            )
            LibraryActionButtons()
        }
    }
}

@Composable
private fun CollectionHeader(
    kind: String,
    title: String,
    artist: String?,
    artworkUri: String?,
    collage: List<String>,
    meta: String,
    onArtistClick: (String) -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isAuto = kind in AUTO_KINDS
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        if (isAuto) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface))))
        } else {
            ArtworkBackdrop(PlayerBackground.BLUR, artworkUri, Modifier.matchParentSize())
        }
        // Fade into the list below.
        Box(
            Modifier.matchParentSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to colors.surface)),
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 64.dp, bottom = 16.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                isAuto -> Box(
                    Modifier.artworkEnter().size(200.dp).shadow(16.dp, RoundedCornerShape(24.dp))
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(colors.primary, colors.tertiary))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (collage.isEmpty()) {
                        Icon(painterResource(autoKindIcon(kind)), contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(96.dp))
                    } else {
                        PlaylistCover(null, null, collage, fallbackSeed = 0, modifier = Modifier.fillMaxSize())
                        Icon(
                            painterResource(autoKindIcon(kind)), contentDescription = null, tint = colors.onPrimaryContainer,
                            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).size(44.dp).background(colors.primaryContainer, CircleShape).padding(10.dp),
                        )
                    }
                }
                kind == SongCollection.ARTIST -> ArtworkImage(
                    artworkUri,
                    Modifier.artworkEnter().size(180.dp).shadow(16.dp, CircleShape, clip = false),
                    CircleShape,
                )
                else -> ArtworkImage(
                    artworkUri,
                    Modifier.artworkEnter().size(220.dp).shadow(16.dp, RoundedCornerShape(24.dp), clip = false),
                    RoundedCornerShape(24.dp),
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 20.dp),
            )
            RomajiLine(title, MaterialTheme.typography.titleMedium, TextAlign.Center)
            if (artist != null) {
                Text(
                    artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).clickable { onArtistClick(artist) }.padding(horizontal = 8.dp, vertical = 2.dp),
                )
                RomajiLine(artist, textAlign = TextAlign.Center)
            }
            Text(
                meta,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (kind == SongCollection.ALBUM) {
                // Centered: round Shuffle beside a big round Play (an album has no single "favorite" or "edit" to offer).
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                ) {
                    FilledTonalIconButton(onClick = onShuffle, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle", modifier = Modifier.size(24.dp))
                    }
                    FilledIconButton(onClick = onPlay, modifier = Modifier.size(80.dp)) {
                        Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = "Play", modifier = Modifier.size(36.dp))
                    }
                }
                return@Column
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            ) {
                Button(onClick = onPlay, modifier = Modifier.weight(1f).height(56.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_play), contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Play", style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalIconButton(onClick = onShuffle, modifier = Modifier.size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_chunky_shuffle), contentDescription = "Shuffle", modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
