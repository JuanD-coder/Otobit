package com.juandev.otobit.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [SongEntity::class], version = 1)
abstract class OtobitDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
}
