package com.juandev.otobit.data.repository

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
class SongRepositoryImpl @Inject constructor(
    private val contentResolverHelper: ContentResolverHelper,
    private val songDao: SongDao,
    private val metadataDao: SongMetadataDao,
) : SongRepository {

    private val overlays: Flow<Map<Long, MetadataOverlay>> = metadataDao.observeAll().byId()

    private fun effective(): Flow<List<SongData>> = songDao.observeAll().withOverlays(metadataDao)

    override fun observeSongs(): Flow<List<SongData>> =
        effective().map { songs -> songs.sortedBy { it.title.lowercase() } }

    override suspend fun refreshLibrary() = withContext(Dispatchers.IO) {
        songDao.sync(contentResolverHelper.getAudioData().map { it.toEntity() })
    }

    override suspend fun getSongDataById(songId: Long): SongData? =
        songDao.getById(songId)?.toSongData()?.withOverlay(metadataDao.get(songId)?.toOverlay())

    override fun observeArtists(): Flow<List<Artist>> = effective().map(::buildArtists)

    override fun observeAlbums(): Flow<List<Album>> =
        // One overlay snapshot for both the songs and the titles, so a half-applied edit is never shown.
        combine(songDao.observeAll(), overlays) { songs, o -> buildAlbums(songs.map { it.toSongData().withOverlay(o[it.id]) }, o) }

    override fun observeSongsByArtist(artist: String): Flow<List<SongData>> =
        songDao.observeByArtist(artist).withOverlays(metadataDao).map { songs ->
            // The query and the overlays are two flows: until both see an edit, a song that just moved away is dropped here.
            songs.filter { it.artist == artist }.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
        }

    override fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>> =
        songDao.observeByAlbum(albumId).withOverlays(metadataDao).map(::albumOrder)

}
