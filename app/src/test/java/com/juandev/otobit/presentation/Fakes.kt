package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.PermissionsPreferenceState
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun song(id: Long, title: String = "song $id") = SongData(
    id = id,
    title = title,
    artist = "artist",
    displayName = "$title.mp3",
    data = "/music/$title.mp3",
    duration = 60_000,
    uri = "content://media/external/audio/media/$id",
    artworkImgUri = null,
)

class FakeSongRepository(
    private val mediaStore: List<SongData> = emptyList(),
    private val refreshError: Exception? = null,
) : SongRepository {
    val stored = MutableStateFlow<List<SongData>>(emptyList())
    var refreshCalls = 0

    override fun observeSongs(): Flow<List<SongData>> = stored

    override suspend fun refreshLibrary() {
        refreshCalls++
        refreshError?.let { throw it }
        stored.value = mediaStore
    }

    override suspend fun getSongDataById(songId: Long): SongData? = stored.value.find { it.id == songId }
    override fun observeArtists(): Flow<List<Artist>> = MutableStateFlow(emptyList())
    val albums = MutableStateFlow<List<Album>>(emptyList())
    override fun observeAlbums(): Flow<List<Album>> = albums
    override fun observeSongsByArtist(artist: String): Flow<List<SongData>> = MutableStateFlow(emptyList())
    override fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>> = MutableStateFlow(emptyList())
}

/** Records the commands it receives; tests drive [state] and [positionMs] directly. */
class FakeMusicPlayer : MusicPlayer {
    override val state = MutableStateFlow(PlaybackState())
    override val positionMs = MutableStateFlow(0L)
    val commands = mutableListOf<String>()

    override fun playSongs(songs: List<SongData>, startSongId: Long, shuffle: Boolean?) {
        commands += "playSongs(${songs.map { it.id }}, $startSongId, $shuffle)"
    }
    override fun playPause() { commands += "playPause" }
    override fun seekTo(positionMs: Long) { commands += "seekTo($positionMs)" }
    override fun next() { commands += "next" }
    override fun previous() { commands += "previous" }
    override fun toggleShuffle() { commands += "toggleShuffle" }
    override fun cycleRepeatMode() { commands += "cycleRepeatMode" }
    override fun playQueueItem(index: Int) { commands += "playQueueItem($index)" }
    override fun removeQueueItem(index: Int) { commands += "removeQueueItem($index)" }
    override fun setSleepTimer(minutes: Int?) { commands += "setSleepTimer($minutes)" }
}

class FakeAppSettingsRepository : AppSettingsRepository {
    val theme = MutableStateFlow(ThemeSettings())
    val lastSeed = MutableStateFlow<Int?>(null)
    override fun getLastSeedColor(): Flow<Int?> = lastSeed
    override suspend fun setLastSeedColor(argb: Int) { lastSeed.value = argb }
    override fun getPermissionStatus(): Flow<PermissionsPreferenceState> = MutableStateFlow(PermissionsPreferenceState())
    override suspend fun savePermissionStatus(state: PermissionsPreferenceState) = Unit
    override fun getThemeSettings(): Flow<ThemeSettings> = theme
    override suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) { theme.value = transform(theme.value) }
    val readingMode = MutableStateFlow(ReadingMode.ROMAJI)
    override fun getReadingMode(): Flow<ReadingMode> = readingMode
    override suspend fun setReadingMode(mode: ReadingMode) { readingMode.value = mode }
    val lyricsAnimation = MutableStateFlow(com.juandev.otobit.domain.model.LyricsAnimation.FOCUS)
    override fun getLyricsAnimation(): Flow<com.juandev.otobit.domain.model.LyricsAnimation> = lyricsAnimation
    override suspend fun setLyricsAnimation(animation: com.juandev.otobit.domain.model.LyricsAnimation) { lyricsAnimation.value = animation }
    val profile = MutableStateFlow(UserProfile())
    var failAvatar = false
    override fun getProfile(): Flow<UserProfile> = profile
    override suspend fun setProfileName(name: String) { profile.value = profile.value.copy(name = name.trim()) }
    override suspend fun setAvatarImage(sourceUri: String) {
        if (failAvatar) error("boom")
        profile.value = profile.value.copy(avatarPath = "/profile/avatar.jpg")
    }
    override suspend fun removeAvatar() { profile.value = profile.value.copy(avatarPath = null) }
}

/** In-memory playlists: name -> song ids in order; [library] resolves ids for [observeSongs]. */
class FakePlaylistRepository(private val library: List<SongData> = emptyList()) : PlaylistRepository {
    val playlists = MutableStateFlow<Map<Long, Pair<String, List<Long>>>>(emptyMap())
    /** Last cover set per playlist: (image path, pattern seed). */
    val covers = mutableMapOf<Long, Pair<String?, Int?>>()
    var failCoverImage = false
    private var nextId = 1L

    override fun observePlaylists(): Flow<List<Playlist>> = playlists.map { all ->
        all.map { (id, p) ->
            val cover = covers[id]
            Playlist(id, p.first, p.second.size, cover?.first, cover?.second)
        }
    }
    override fun observeSongs(playlistId: Long): Flow<List<SongData>> = playlists.map { all ->
        all[playlistId]?.second.orEmpty().mapNotNull { id -> library.find { it.id == id } }
    }
    override suspend fun create(name: String): Long = nextId++.also { playlists.value += it to (name to emptyList()) }
    override suspend fun delete(playlistId: Long) { playlists.value -= playlistId }
    override suspend fun rename(playlistId: Long, name: String) {
        val (_, songs) = playlists.value.getValue(playlistId)
        playlists.value += playlistId to (name to songs)
    }
    override suspend fun setCover(playlistId: Long, coverUri: String?, coverPattern: Int?) {
        covers[playlistId] = coverUri to coverPattern
    }
    override suspend fun setCoverImage(playlistId: Long, sourceUri: String) {
        if (failCoverImage) error("boom")
        setCover(playlistId, "/covers/$playlistId.jpg", null)
    }
    override suspend fun reorder(playlistId: Long, songIds: List<Long>) {
        val (name, _) = playlists.value.getValue(playlistId)
        playlists.value += playlistId to (name to songIds)
    }
    override suspend fun addSong(playlistId: Long, songId: Long) {
        val (name, songs) = playlists.value.getValue(playlistId)
        if (songId !in songs) playlists.value += playlistId to (name to songs + songId)
    }
    override suspend fun removeSong(playlistId: Long, songId: Long) {
        val (name, songs) = playlists.value.getValue(playlistId)
        playlists.value += playlistId to (name to songs - songId)
    }
}

/** Favorites are kept in memory; the history lists are plain flows tests can set (limits are ignored). */
class FakeListeningRepository : ListeningRepository {
    val favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    val favorites = MutableStateFlow<List<SongData>>(emptyList())
    val recentlyPlayed = MutableStateFlow<List<SongData>>(emptyList())
    val mostPlayed = MutableStateFlow<List<SongData>>(emptyList())
    val forgotten = MutableStateFlow<List<SongData>>(emptyList())
    val recentlyAdded = MutableStateFlow<List<SongData>>(emptyList())
    override fun observeFavoriteIds(): Flow<Set<Long>> = favoriteIds
    override fun observeFavorites(): Flow<List<SongData>> = favorites
    override suspend fun toggleFavorite(songId: Long) {
        favoriteIds.value = if (songId in favoriteIds.value) favoriteIds.value - songId else favoriteIds.value + songId
    }
    override suspend fun addFavorite(songId: Long) { favoriteIds.value += songId }
    override suspend fun removeFavorite(songId: Long) { favoriteIds.value -= songId }
    override suspend fun recordPlay(songId: Long) = Unit
    override fun observeRecentlyPlayed(limit: Int): Flow<List<SongData>> = recentlyPlayed
    override fun observeMostPlayed(limit: Int): Flow<List<SongData>> = mostPlayed
    override fun observeForgotten(limit: Int): Flow<List<SongData>> = forgotten
    override fun observeRecentlyAdded(limit: Int): Flow<List<SongData>> = recentlyAdded
}
