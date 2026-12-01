package com.juandev.otobit.data.local.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

// v2: album columns on songs.
@Database(
    entities = [SongEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class OtobitDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
}
