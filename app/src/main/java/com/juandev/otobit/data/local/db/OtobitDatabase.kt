package com.juandev.otobit.data.local.db

import androidx.room.AutoMigration
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Database
import androidx.room.RoomDatabase

// v2: album columns on songs. v3: playlists. v4: lyrics cache. v5: dateAddedSec, favorites, play history. v6: playlist cover fields. v7: metadata overlay, artist profile, songs.year/trackNumber. v8: overlay language.
@Database(
    entities = [SongEntity::class, PlaylistEntity::class, PlaylistSongEntity::class, LyricsEntity::class,
        FavoriteEntity::class, PlayEventEntity::class, SongMetadataEntity::class, ArtistProfileEntity::class,
    ],
    version = 8,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8, spec = RefetchArtists::class),
    ],
)
abstract class OtobitDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun listeningDao(): ListeningDao
    abstract fun songMetadataDao(): SongMetadataDao
    abstract fun artistProfileDao(): ArtistProfileDao
}

/** Artists picked by name alone may be someone else's: every profile is looked up again, the old one stays until then. */
class RefetchArtists : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL("UPDATE artist_profile SET updatedAt = 0")
}
