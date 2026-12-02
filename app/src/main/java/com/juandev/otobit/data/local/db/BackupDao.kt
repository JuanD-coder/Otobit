package com.juandev.otobit.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/** Whole tables, for a backup. The songs are not here: they come from the phone. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM songs") suspend fun songs(): List<SongEntity>
    @Query("SELECT * FROM playlists") suspend fun playlists(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_songs ORDER BY playlistId, position") suspend fun playlistSongs(): List<PlaylistSongEntity>
    @Query("SELECT * FROM favorites") suspend fun favorites(): List<FavoriteEntity>
    @Query("SELECT * FROM play_events ORDER BY id") suspend fun plays(): List<PlayEventEntity>
    @Query("SELECT * FROM listening_time") suspend fun listening(): List<ListeningTimeEntity>
    @Query("SELECT * FROM song_metadata_overlay") suspend fun overlays(): List<SongMetadataEntity>
    @Query("SELECT * FROM lyrics WHERE notFound = 0") suspend fun lyrics(): List<LyricsEntity>
    @Query("SELECT * FROM artist_profile") suspend fun artists(): List<ArtistProfileEntity>

    @Query("DELETE FROM playlists") suspend fun clearPlaylists()
    @Query("DELETE FROM playlist_songs") suspend fun clearPlaylistSongs()
    @Query("DELETE FROM favorites") suspend fun clearFavorites()
    @Query("DELETE FROM play_events") suspend fun clearPlays()
    @Query("DELETE FROM listening_time") suspend fun clearListening()
    @Query("DELETE FROM song_metadata_overlay") suspend fun clearOverlays()
    @Query("DELETE FROM lyrics") suspend fun clearLyrics()
    @Query("DELETE FROM artist_profile") suspend fun clearArtists()

    @Insert suspend fun insertPlaylist(playlist: PlaylistEntity): Long
    @Insert suspend fun insertPlaylistSongs(rows: List<PlaylistSongEntity>)
    @Insert suspend fun insertFavorites(rows: List<FavoriteEntity>)
    @Insert suspend fun insertPlays(rows: List<PlayEventEntity>)
    @Query("INSERT INTO listening_time (day, songId, ms) VALUES (:day, :songId, :ms) ON CONFLICT(day, songId) DO UPDATE SET ms = ms + excluded.ms")
    suspend fun addListening(day: Long, songId: Long, ms: Long)
    @Insert suspend fun insertOverlays(rows: List<SongMetadataEntity>)
    @Insert suspend fun insertLyrics(rows: List<LyricsEntity>)
    @Insert suspend fun insertArtists(rows: List<ArtistProfileEntity>)
}
