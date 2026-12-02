package com.juandev.otobit.data.repository

import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton
import com.juandev.otobit.data.local.MediaRescan
import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.domain.model.albumOrder
import com.juandev.otobit.data.local.ContentResolverHelper
import com.juandev.otobit.data.local.db.SongDao
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.toEntity
import com.juandev.otobit.data.local.db.toOverlay
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.buildAlbums
import com.juandev.otobit.domain.model.buildArtists
import com.juandev.otobit.domain.model.withOverlay
import com.juandev.otobit.domain.repository.SongRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Every read goes through the metadata overlays, so all consumers see overridden fields. Artists and albums
 * are grouped in memory (not in SQL) because the effective names depend on the overlays.
 */
@Singleton
class SongRepositoryImpl(
    private val contentResolverHelper: ContentResolverHelper,
    private val songDao: SongDao,
    private val metadataDao: SongMetadataDao,
    private val rescan: MediaRescan,
    scope: CoroutineScope,
) : SongRepository {

    @Inject
    constructor(contentResolverHelper: ContentResolverHelper, songDao: SongDao, metadataDao: SongMetadataDao, rescan: MediaRescan) :
        this(contentResolverHelper, songDao, metadataDao, rescan, CoroutineScope(SupervisorJob() + Dispatchers.Default))

    /** Read and built once, off the main thread, for every screen that shows it; nothing is kept once nobody looks. */
    private val whileSeen = SharingStarted.WhileSubscribed(replayExpirationMillis = 0)

    /** The songs as shown and what was edited, always of the same moment, so a half-applied edit is never shown. */
    private val library: Flow<Pair<List<SongData>, Map<Long, MetadataOverlay>>> =
        combine(songDao.observeAll(), metadataDao.observeAll().byId()) { songs, o -> songs.map { it.toSongData().withOverlay(o[it.id]) } to o }
            .shareIn(scope, whileSeen, 1)

    private val songs = library.map { (songs, _) -> songs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }) }
        .distinctUntilChanged().shareIn(scope, whileSeen, 1)
    private val artists = library.map { (songs, _) -> buildArtists(songs) }.distinctUntilChanged().shareIn(scope, whileSeen, 1)
    private val albums = library.map { (songs, overlays) -> buildAlbums(songs, overlays) }.distinctUntilChanged().shareIn(scope, whileSeen, 1)

    override fun observeSongs(): Flow<List<SongData>> = songs

    override suspend fun refreshLibrary() = withContext(Dispatchers.IO) {
        songDao.sync(contentResolverHelper.getAudioData().map { it.toEntity() })
    }

    override suspend fun rescan(): LibraryChange {
        rescan.scanAll()
        return refreshLibrary()
    }

    override suspend fun getSongDataById(songId: Long): SongData? =
        songDao.getById(songId)?.toSongData()?.withOverlay(metadataDao.get(songId)?.toOverlay())

    override fun observeArtists(): Flow<List<Artist>> = artists

    override fun observeAlbums(): Flow<List<Album>> = albums

    override fun observeSongsByArtist(artist: String): Flow<List<SongData>> =
        songDao.observeByArtist(artist).withOverlays(metadataDao).map { songs ->
            // The query and the overlays are two flows: until both see an edit, a song that just moved away is dropped here.
            songs.filter { it.artist == artist }.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
        }

    override fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>> =
        songDao.observeByAlbum(albumId).withOverlays(metadataDao).map(::albumOrder)

}
