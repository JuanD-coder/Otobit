package com.juandev.otobit.domain.repository

/** Playlist files the user picked. Both throw when the file can't be used. */
interface PlaylistFiles {
    /** The file's name and its text. */
    suspend fun read(uri: String): Pair<String, String>
    suspend fun write(uri: String, text: String)
}
