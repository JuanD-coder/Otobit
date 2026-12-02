package com.juandev.otobit.presentation.screens.collection

import androidx.compose.runtime.CompositionLocalProvider
import com.juandev.otobit.presentation.screens.allsongs.LocalSongRowActions
import java.io.File
import com.juandev.otobit.domain.model.trackLabels
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.graphics.RectangleShape
import com.juandev.otobit.presentation.ui.components.CompactDisc
import com.juandev.otobit.presentation.ui.components.bleedIntoSystemBars
import com.juandev.otobit.presentation.ui.components.HeroTopBar
import com.juandev.otobit.presentation.ui.components.HeroAction
import com.juandev.otobit.presentation.ui.components.HeroHeader
import com.juandev.otobit.domain.model.collageArtworks
import com.juandev.otobit.presentation.ui.components.PlaylistCover
import com.juandev.otobit.presentation.ui.components.StateView
import com.juandev.otobit.core.components.LibraryActionButtons
import com.juandev.otobit.presentation.ui.components.RomajiLine
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import com.juandev.otobit.core.external.openArtistOnPlatform
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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

private fun autoKindIcon(kind: String): Int = when (kind) {
    SongCollection.FAVORITES -> R.drawable.ic_chunky_favorite
    SongCollection.MOST_PLAYED -> R.drawable.ic_chunky_top
    SongCollection.FORGOTTEN -> R.drawable.ic_chunky_sleep
    SongCollection.RECENT_ADDED -> R.drawable.ic_chunky_playlists
    else -> R.drawable.ic_chunky_history
}

/**
 * Detail of an album, an artist or an automatic collection: its picture from edge to edge, the buttons, then the songs. [onAlbumClick] / [onArtistClick] stay no-ops until the caller wires navigation.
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
    val kind = viewModel.kind
    val isArtist = kind == SongCollection.ARTIST
    val isAlbum = kind == SongCollection.ALBUM

    val colors = MaterialTheme.colorScheme
    val numbers = remember(songs) { trackLabels(songs) }

    // Where a song could take to this same screen it offers nothing.
    val rowActions = LocalSongRowActions.current.let { if (isAlbum) it.copy(onOpenAlbum = null) else if (isArtist) it.copy(onOpenArtist = null) else it }
    CompositionLocalProvider(LocalSongRowActions provides rowActions) {
    Box(Modifier.fillMaxSize().bleedIntoSystemBars(bottomToo = false)) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = songListBottomPadding(list))) {
            item(key = "header") {
                val art = songs.firstOrNull()?.artworkImgUri
                HeroHeader(
                    title = viewModel.title,
                    meta = when {
                        isArtist -> artistMeta(songs)
                        isAlbum -> albumMeta(songs)
                        else -> collectionMeta(songs)
                    },
                    onPlay = { songs.firstOrNull()?.let { viewModel.play(it.id) } },
                    onShuffle = viewModel::shuffle,
                    canPlay = songs.isNotEmpty(),
                    action = HeroAction(R.drawable.ic_chunky_add, "Add all to a playlist") { list.adding = songs.map { it.id } }.takeIf { songs.isNotEmpty() },
                    below = { if (isAlbum) songs.firstOrNull()?.knownArtist?.let { ArtistName(it) { onArtistClick(it) } } },
                    front = {
                        if (isAlbum) AlbumObject(art, spinning = isPlaying && songs.any { it.id == currentSongId })
                        else if (!isArtist) Icon(
                            painterResource(autoKindIcon(kind)), contentDescription = null, tint = colors.onPrimaryContainer,
                            modifier = Modifier.align(Alignment.Center).size(72.dp).background(colors.primaryContainer, CircleShape).padding(18.dp),
                        )
                    },
                ) {
                    when {
                        isArtist -> ArtworkImage(profile?.imagePath?.let(::File) ?: art, Modifier.fillMaxSize().artworkEnter(), RectangleShape)
                        isAlbum -> ArtworkBackdrop(PlayerBackground.BLUR, art, Modifier.matchParentSize())
                        else -> PlaylistCover(null, null, collageArtworks(songs.map { it.artworkImgUri }), fallbackSeed = kind.hashCode(), modifier = Modifier.fillMaxSize(), shape = RectangleShape, pitch = 0.445f)
                    }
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
                // The songs of an album are one sheet, like the back of its case.
                val sheet = if (isAlbum) Modifier.padding(horizontal = 8.dp).background(colors.surfaceContainer, groupShape(index, songs.size)).padding(vertical = 4.dp) else Modifier
                SongItem(
                    song = song,
                    onItemClick = { viewModel.play(song.id) },
                    modifier = Modifier.animateItem().then(sheet),
                    isSelected = song.id == currentSongId,
                    isPlaying = isPlaying,
                    trackNumber = if (isAlbum) numbers.getOrNull(index) else null,
                    menuItems = list.menuFor(song, onEditInfo, if (viewModel.isPlaylist) viewModel::removeFromPlaylist else null),
                    list = list,
                )
            }
        }
        photoSearch?.let { ArtistPhotoSheet(it, viewModel::searchPhotos, viewModel::usePhoto, viewModel::closePhotoSearch) }
        HeroTopBar(viewModel.title, listState, onBack) { LibraryActionButtons() }
        SongListActions(
            list, songs, onPlay = viewModel::playOnly,
            onRemove = if (viewModel.isPlaylist) { ids -> ids.forEach(viewModel::removeFromPlaylist) } else null,
        )
    }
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

/** The album as an object: its cover with the disc coming out of it. */
@Composable
private fun BoxScope.AlbumObject(artworkUri: String?, spinning: Boolean) {
    BoxWithConstraints(Modifier.matchParentSize().statusBarsPadding().padding(top = 48.dp), Alignment.TopCenter) {
        val side = minOf(maxWidth * 0.58f, maxHeight * 0.74f)
        Box(Modifier.artworkEnter().width(side * 1.36f).height(side)) {
            CompactDisc(spinning, Modifier.align(Alignment.CenterEnd).size(side * 0.94f))
            ArtworkImage(artworkUri, Modifier.size(side).shadow(18.dp, RoundedCornerShape(28.dp)), RoundedCornerShape(28.dp))
        }
    }
}

@Composable
private fun ArtistName(artist: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Go to artist", onClick = onClick).padding(vertical = 4.dp)) {
        Text(artist, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RomajiLine(artist)
    }
}

private fun groupShape(index: Int, count: Int): RoundedCornerShape {
    val top = if (index == 0) 28.dp else 0.dp
    val bottom = if (index == count - 1) 28.dp else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}
