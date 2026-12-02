package com.juandev.otobit.domain.repository

/** What a backup holds, to tell the user before it replaces anything. */
data class BackupInfo(val createdAt: Long, val playlists: Int, val favorites: Int, val edited: Int, val plays: Int)

/** The file can't be restored; [message] is for the user. */
class BackupException(message: String) : Exception(message)

/** Everything the user made in Otobit, in one file. Music files and the keys of the services are not part of it. */
interface BackupRepository {
    suspend fun create(uri: String)

    suspend fun inspect(uri: String): BackupInfo

    /** Replaces what Otobit has with the backup, all of it or nothing; how many of its songs aren't in the library. */
    suspend fun restore(uri: String): Int
}
