package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.merged
import com.juandev.otobit.domain.repository.hasNothing
import com.juandev.otobit.domain.repository.withArtistRestored
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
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

    override suspend fun refreshLibrary(): LibraryChange {
        refreshCalls++
        refreshError?.let { throw it }
        stored.value = mediaStore
        return LibraryChange(mediaStore.size)
    }

    var found = LibraryChange(0)
    override suspend fun rescan(): LibraryChange {
        refreshError?.let { throw it }
        return found
    }

    override suspend fun getSongDataById(songId: Long): SongData? = stored.value.find { it.id == songId }
    val artists = MutableStateFlow<List<Artist>>(emptyList())
    override fun observeArtists(): Flow<List<Artist>> = artists
    val albums = MutableStateFlow<List<Album>>(emptyList())
    override fun observeAlbums(): Flow<List<Album>> = albums
    override fun observeSongsByArtist(artist: String): Flow<List<SongData>> = MutableStateFlow(emptyList())
    override fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>> = stored.map { all -> all.filter { it.albumId == albumId } }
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
    override fun getThemeSettings(): Flow<ThemeSettings> = theme
    override suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) { theme.value = transform(theme.value) }
    val layouts = MutableStateFlow(emptyMap<LibrarySection, LibraryLayout>())
    override fun getLibraryLayout(section: LibrarySection): Flow<LibraryLayout> = layouts.map { it[section] ?: LibraryLayout.default(section) }
    override suspend fun setLibraryLayout(section: LibrarySection, layout: LibraryLayout) { layouts.value += section to layout }
    val readingMode = MutableStateFlow(ReadingMode.ROMAJI)
    override fun getReadingMode(): Flow<ReadingMode> = readingMode
    override suspend fun setReadingMode(mode: ReadingMode) { readingMode.value = mode }
    val lyricsAnimation = MutableStateFlow(com.juandev.otobit.domain.model.LyricsAnimation.FOCUS)
    override fun getLyricsAnimation(): Flow<com.juandev.otobit.domain.model.LyricsAnimation> = lyricsAnimation
    override suspend fun setLyricsAnimation(animation: com.juandev.otobit.domain.model.LyricsAnimation) { lyricsAnimation.value = animation }
    val songSort = MutableStateFlow(com.juandev.otobit.domain.model.SongSort())
    override fun getSongSort(): Flow<com.juandev.otobit.domain.model.SongSort> = songSort
    override suspend fun setSongSort(sort: com.juandev.otobit.domain.model.SongSort) { songSort.value = sort }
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
    val monthlyTop = MutableStateFlow<Map<java.time.YearMonth, List<com.juandev.otobit.domain.model.RankedSong>>>(emptyMap())
    override fun observeMonthlyTop(month: java.time.YearMonth): Flow<List<com.juandev.otobit.domain.model.RankedSong>> =
        monthlyTop.map { it[month].orEmpty() }
    override fun observeFavoriteIds(): Flow<Set<Long>> = favoriteIds
    override fun observeFavorites(): Flow<List<SongData>> = favorites
    override suspend fun toggleFavorite(songId: Long) {
        favoriteIds.value = if (songId in favoriteIds.value) favoriteIds.value - songId else favoriteIds.value + songId
    }
    override suspend fun addFavorite(songId: Long) { favoriteIds.value += songId }
    override suspend fun removeFavorite(songId: Long) { favoriteIds.value -= songId }
    override suspend fun recordPlay(songId: Long) = Unit
    val listening = MutableStateFlow<Map<java.time.LocalDate, Long>>(emptyMap())
    override suspend fun addListening(songId: Long, ms: Long) = Unit
    override fun observeListening(): Flow<Map<java.time.LocalDate, Long>> = listening
    val log = MutableStateFlow(com.juandev.otobit.domain.model.ListeningLog())
    val logsAsked = mutableListOf<java.time.LocalDate?>()
    override fun observeLog(from: java.time.LocalDate?): Flow<com.juandev.otobit.domain.model.ListeningLog> { logsAsked += from; return log }
    override fun observeRecentlyPlayed(limit: Int): Flow<List<SongData>> = recentlyPlayed
    override fun observeMostPlayed(limit: Int): Flow<List<SongData>> = mostPlayed
    override fun observeForgotten(limit: Int): Flow<List<SongData>> = forgotten
    override fun observeRecentlyAdded(limit: Int): Flow<List<SongData>> = recentlyAdded
}

/** Overlays in memory; [saves] records every save as (patch, manual), mimicking the real merge rules. */
class FakeMetadataRepository : com.juandev.otobit.domain.repository.MetadataRepository {
    val overlays = MutableStateFlow<Map<Long, com.juandev.otobit.domain.model.MetadataOverlay>>(emptyMap())
    val saves = mutableListOf<Pair<com.juandev.otobit.domain.model.MetadataOverlay, Boolean>>()
    val resets = mutableListOf<Long>()
    val clears = mutableListOf<Long>()
    val covers = mutableListOf<Pair<Long, java.io.File>>()
    var failCover = false

    override fun observeOverlay(songId: Long): Flow<com.juandev.otobit.domain.model.MetadataOverlay?> = overlays.map { it[songId] }
    override suspend fun allOverlays() = overlays.value.values.toList()
    override suspend fun save(patch: com.juandev.otobit.domain.model.MetadataOverlay, manual: Boolean) {
        if (patch.songId in failingSaves) error("disk full")
        saves += patch to manual
        overlays.value += patch.songId to overlays.value[patch.songId].merged(patch, manual, now = 1L)
    }
    /** Song ids whose save throws. */
    val failingSaves = mutableSetOf<Long>()
    /** Song ids whose artist can't be restored. */
    val failingRestores = mutableSetOf<Long>()
    override suspend fun restoreArtist(songId: Long, expected: String, artist: String?, locked: Boolean): Boolean {
        if (songId in failingRestores) error("disk full")
        val next = overlays.value[songId].withArtistRestored(expected, artist, locked, now = 2L) ?: return false
        if (next.hasNothing()) overlays.value -= songId else overlays.value += songId to next
        return true
    }
    override suspend fun reset(songId: Long) { resets += songId; overlays.value -= songId }
    override suspend fun clearCover(songId: Long) {
        clears += songId
        overlays.value[songId]?.let { overlays.value += songId to it.copy(coverPath = null, lockedFields = it.lockedFields - com.juandev.otobit.domain.model.MetadataField.COVER) }
    }
    override suspend fun setLockedFields(songId: Long, locked: Set<com.juandev.otobit.domain.model.MetadataField>) {
        val old = overlays.value[songId] ?: com.juandev.otobit.domain.model.MetadataOverlay(songId)
        overlays.value += songId to old.copy(lockedFields = locked)
    }
    override suspend fun setCoverFromFile(songId: Long, image: java.io.File) {
        if (failCover) error("boom")
        covers += songId to image
        save(com.juandev.otobit.domain.model.MetadataOverlay(songId, coverPath = "/covers/$songId-1.jpg"), manual = true)
    }
}

class FakeMetadataSearchRepository : com.juandev.otobit.domain.repository.MetadataSearchRepository {
    var result: List<com.juandev.otobit.core.metadata.MetadataCandidate> = emptyList()
    var error: Exception? = null
    val queries = mutableListOf<List<Any?>>()
    /** Completed by the test to hold a search in flight. */
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun search(title: String, artist: String?, album: String?, durationMs: Long?): List<com.juandev.otobit.core.metadata.MetadataCandidate> {
        queries += listOf(title, artist, album, durationMs)
        gate?.await()
        error?.let { throw it }
        return result
    }

    var names: List<String> = emptyList()
    var namesError: Exception? = null
    val nameQueries = mutableListOf<List<Any?>>()
    override suspend fun japaneseTitles(title: String, artist: String?, durationMs: Long?): List<String> {
        nameQueries += listOf(title, artist, durationMs)
        gate?.await()
        namesError?.let { throw it }
        return names
    }

    /** Candidates by MusicBrainz recording id (audio recognition); an id in [lookupErrors] fails with that error. */
    var recordings: Map<String, List<com.juandev.otobit.core.metadata.MetadataCandidate>> = emptyMap()
    var lookupErrors: Map<String, Exception> = emptyMap()
    val lookups = mutableListOf<String>()
    override suspend fun recordingCandidates(recordingId: String): List<com.juandev.otobit.core.metadata.MetadataCandidate> {
        lookups += recordingId
        lookupErrors[recordingId]?.let { throw it }
        return recordings[recordingId].orEmpty()
    }

    /** Maps a candidate to its enriched form; the default leaves it as it is. */
    var enrichment: (com.juandev.otobit.core.metadata.MetadataCandidate) -> com.juandev.otobit.core.metadata.MetadataCandidate = { it }
    var enrichError: Exception? = null
    var enrichGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val enriched = mutableListOf<com.juandev.otobit.core.metadata.MetadataCandidate>()
    override suspend fun enrich(candidate: com.juandev.otobit.core.metadata.MetadataCandidate): com.juandev.otobit.core.metadata.MetadataCandidate {
        enriched += candidate
        enrichGate?.await()
        enrichError?.let { throw it }
        return enrichment(candidate)
    }
}

class FakeCoverDownloader : com.juandev.otobit.domain.repository.CoverDownloader {
    val urls = mutableListOf<String>()
    var failUrls = emptySet<String>()
    var failAll = false
    override suspend fun download(url: String): java.io.File {
        urls += url
        if (failAll || url in failUrls) throw java.io.IOException("404")
        return java.io.File.createTempFile("cover", ".img")
    }
}

class FakeCoverCatalog : com.juandev.otobit.domain.repository.CoverCatalog {
    var result: List<com.juandev.otobit.core.metadata.CoverOption> = emptyList()
    var error: Exception? = null
    val calls = mutableListOf<List<Any?>>()
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    override suspend fun options(
        candidates: List<com.juandev.otobit.core.metadata.MetadataCandidate>, title: String, artist: String?, album: String?,
    ): List<com.juandev.otobit.core.metadata.CoverOption> {
        calls += listOf(candidates, title, artist, album)
        gate?.await()
        error?.let { throw it }
        return result
    }
}

class FakeSpotifyCredentials(
    initial: com.juandev.otobit.domain.repository.SpotifyCredentials? = null,
    var result: com.juandev.otobit.domain.repository.SpotifyConnectResult = com.juandev.otobit.domain.repository.SpotifyConnectResult.CONNECTED,
) : com.juandev.otobit.domain.repository.SpotifyCredentialsRepository {
    val stored = kotlinx.coroutines.flow.MutableStateFlow(initial)
    val connectCalls = mutableListOf<com.juandev.otobit.domain.repository.SpotifyCredentials>()
    var invalid = kotlinx.coroutines.flow.MutableStateFlow(false)
    var currentCalls = 0
    override val status = kotlinx.coroutines.flow.combine(stored, invalid) { c, bad ->
        when {
            c == null -> com.juandev.otobit.domain.repository.SpotifyStatus.NOT_CONNECTED
            bad -> com.juandev.otobit.domain.repository.SpotifyStatus.NEEDS_RECONNECT
            else -> com.juandev.otobit.domain.repository.SpotifyStatus.CONNECTED
        }
    }
    override suspend fun markInvalid() { invalid.value = true }
    override suspend fun current(): com.juandev.otobit.domain.repository.SpotifyCredentials? { currentCalls++; return stored.value }
    override suspend fun connect(credentials: com.juandev.otobit.domain.repository.SpotifyCredentials): com.juandev.otobit.domain.repository.SpotifyConnectResult {
        connectCalls += credentials
        if (result == com.juandev.otobit.domain.repository.SpotifyConnectResult.CONNECTED) stored.value = credentials; invalid.value = false
        return result
    }
    override suspend fun disconnect() { stored.value = null }
}

/** A Spotify client over [http]; not connected unless [creds] holds credentials. */
fun fakeSpotifyClient(
    http: okhttp3.OkHttpClient,
    creds: com.juandev.otobit.domain.repository.SpotifyCredentialsRepository = FakeSpotifyCredentials(),
) = com.juandev.otobit.data.remote.SpotifyClient(com.juandev.otobit.data.remote.SpotifyAuth(http), http, creds)

class FakeAudioRecognizer(hasKey: Boolean = false) : com.juandev.otobit.domain.repository.AudioRecognizer {
    override val hasKey = kotlinx.coroutines.flow.MutableStateFlow(hasKey)
    var result: com.juandev.otobit.domain.repository.RecognitionResult = com.juandev.otobit.domain.repository.RecognitionResult.NotFound
    var error: Exception? = null
    /** Completed by the test to hold a recognition in flight. */
    var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val calls = mutableListOf<Pair<String, Long>>()
    var cancelled = false
    override suspend fun setKey(key: String?) { hasKey.value = !key.isNullOrBlank() }
    override suspend fun recognize(uri: String, durationMs: Long): com.juandev.otobit.domain.repository.RecognitionResult {
        calls += uri to durationMs
        try { gate?.await() } catch (e: kotlinx.coroutines.CancellationException) { cancelled = true; throw e }
        error?.let { throw it }
        return result
    }
}
