package com.juandev.otobit.data.backup

import kotlin.math.abs
import com.juandev.otobit.core.playlist.SAME_LENGTH_MS
import com.juandev.otobit.core.playlist.PlaylistEntry
import com.juandev.otobit.core.playlist.lookAlike
import com.juandev.otobit.data.files.MAX_COPY_BYTES
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.FavoriteEntity
import com.juandev.otobit.data.local.db.ListeningTimeEntity
import com.juandev.otobit.data.local.db.LyricsEntity
import com.juandev.otobit.data.local.db.PlayEventEntity
import com.juandev.otobit.data.local.db.PlaylistEntity
import com.juandev.otobit.data.local.db.PlaylistSongEntity
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.BackupException
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

/** A song the backup talks about, with what it takes to find it on another phone. */
@Serializable
data class BackupSong(val id: Long, val path: String, val title: String, val artist: String?, val album: String?, val durationMs: Long)

/**
 * Everything the user made, as it is stored. Images are the path of their file in the app, and the name of their entry
 * in a backup. A field that is added needs a default, so older backups can still be read.
 */
@Serializable
data class Backup(
    val format: Int = FORMAT,
    val createdAt: Long,
    val songs: List<BackupSong> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistSongs: List<PlaylistSongEntity> = emptyList(),
    val favorites: List<FavoriteEntity> = emptyList(),
    val plays: List<PlayEventEntity> = emptyList(),
    val listening: List<ListeningTimeEntity> = emptyList(),
    val overlays: List<SongMetadataEntity> = emptyList(),
    val lyrics: List<LyricsEntity> = emptyList(),
    val artists: List<ArtistProfileEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val avatar: String? = null,
) {
    fun mapImages(to: (String) -> String?) = copy(
        playlists = playlists.map { p -> p.copy(coverUri = p.coverUri?.let(to)) },
        overlays = overlays.map { o -> o.copy(coverPath = o.coverPath?.let(to)) },
        artists = artists.map { a -> a.copy(imagePath = a.imagePath?.let(to)) },
        avatar = avatar?.let(to),
    )

    /** The same data for the songs of another library: [ids] tells which one each song is there. The rest is left out. */
    fun forSongs(ids: Map<Long, Long>) = copy(
        playlistSongs = playlistSongs.mapNotNull { e -> ids[e.songId]?.let { e.copy(songId = it) } }.distinctBy { it.playlistId to it.songId },
        favorites = favorites.mapNotNull { f -> ids[f.songId]?.let { f.copy(songId = it) } }.distinctBy { it.songId },
        plays = plays.mapNotNull { p -> ids[p.songId]?.let { p.copy(id = 0, songId = it) } },
        listening = listening.mapNotNull { l -> ids[l.songId]?.let { l.copy(songId = it) } },
        overlays = overlays.mapNotNull { o -> ids[o.songId]?.let { o.copy(songId = it) } }.distinctBy { it.songId },
        lyrics = lyrics.mapNotNull { l -> ids[l.songId]?.let { l.copy(songId = it) } }.distinctBy { it.songId },
    )

    /** Every song there is something about, also one whose file nobody knew when the backup was made. */
    fun songIds(): Set<Long> = songs.mapTo(HashSet()) { it.id }.apply {
        playlistSongs.mapTo(this) { it.songId }; favorites.mapTo(this) { it.songId }; plays.mapTo(this) { it.songId }
        listening.mapTo(this) { it.songId }; overlays.mapTo(this) { it.songId }; lyrics.mapTo(this) { it.songId }
    }

    /**
     * Which song of [library] each song is. In the library the backup was made of, one that is away (its card is out)
     * keeps its id: what the user made for it waits there, as it does without a restore.
     */
    fun placesIn(library: List<SongData>): Map<Long, Long> {
        val found = findSongs(songs, library)
        val byPath = library.associateBy { it.data }
        // ponytail: ids tell libraries apart well enough; a phone with the same files under the same ids is the same one.
        val sameFiles = songs.mapNotNull { s -> byPath[s.path]?.let { it.id == s.id } }
        if (sameFiles.count { it } * 2 <= sameFiles.size) return found
        // Known by another file than the one that has its id now: that one is another song.
        val others = library.mapTo(HashSet()) { it.id }.apply { retainAll(songs.mapTo(HashSet()) { it.id }) } + found.values
        return found + songIds().filter { it !in found && it !in others }.associateWith { it }
    }

    companion object { const val FORMAT = 1 }
}

private const val DATA = "backup.json"
private const val MAX_DATA_BYTES = 256L * 1024 * 1024
private const val MAX_IMAGES = 50_000
private const val MAX_IMAGE_BYTES = 2L * 1024 * 1024 * 1024
private val IMAGE = Regex("images/(\\d{1,9})")
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Where the image [entry] of a backup is, inside [folder]. */
internal fun imageFile(folder: File, entry: String) = File(folder, entry.substringAfter('/'))

/** A zip with the data first, so it can be looked at without reading the images. */
@OptIn(ExperimentalSerializationApi::class)
internal fun writeBackup(out: OutputStream, backup: Backup) = ZipOutputStream(out).use { zip ->
    val images = LinkedHashMap<String, String>()
    val data = backup.mapImages { path -> if (File(path).isFile) images.getOrPut(path) { "images/${images.size}" } else null }
    zip.putNextEntry(ZipEntry(DATA))
    json.encodeToStream(data, zip)
    zip.closeEntry()
    images.forEach { (path, entry) ->
        zip.putNextEntry(ZipEntry(entry))
        // Replaced by another one meanwhile: an empty entry is no image.
        File(path).takeIf { it.isFile }?.inputStream()?.use { it.copyTo(zip) }
        zip.closeEntry()
    }
}

/** Reads a backup; its images go to [images], or are not looked at without it. Someone else's file: nothing in it is trusted. */
internal fun readBackup(input: InputStream, images: File?): Backup = ZipInputStream(input.buffered()).use { zip ->
    val backup = readData(zip)
    if (backup.format > Backup.FORMAT) throw BackupException("This backup is from a newer Otobit. Update the app first")
    if (images == null) return@use backup
    val found = HashSet<String>()
    var total = 0L
    try {
        while (true) {
            val entry = zip.nextEntry ?: break
            val name = IMAGE.matchEntire(entry.name)?.value ?: continue
            if (!found.add(name) || found.size > MAX_IMAGES) throw BackupException("This backup is damaged")
            val target = imageFile(images, name)
            object : FilterInputStream(zip) { override fun close() = Unit }.copyToFileAtomically(target, MAX_COPY_BYTES)
            total += target.length()
            if (total > MAX_IMAGE_BYTES) throw BackupException("This backup is too big")
        }
    } catch (e: IOException) {
        throw BackupException("This backup is incomplete")
    }
    backup.mapImages { name ->
        if (name !in found) throw BackupException("This backup is incomplete")
        name.takeIf { imageFile(images, it).length() > 0 }
    }
}

@OptIn(ExperimentalSerializationApi::class)
private fun readData(zip: ZipInputStream): Backup = try {
    if (zip.nextEntry?.name != DATA) throw BackupException(NOT_A_BACKUP)
    json.decodeFromStream<Backup>(object : FilterInputStream(zip) {
        private var left = MAX_DATA_BYTES
        private fun count(n: Int) = n.also { left -= it; if (left < 0) throw IOException("Too big") }
        override fun read(): Int = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count(it) }
        override fun close() = Unit
    })
} catch (e: IOException) {
    throw BackupException(NOT_A_BACKUP)
} catch (e: IllegalArgumentException) { // also what the JSON reader throws
    throw BackupException(NOT_A_BACKUP)
} catch (e: OutOfMemoryError) { // a small zip can hold a huge text
    throw BackupException("This backup is too big")
}

private const val NOT_A_BACKUP = "This file isn't a backup of Otobit"

/**
 * Which song of [library] each of [songs] is: the same file, else a file of that name with that title, else one that
 * looks the same. A song is never two others, and the surest match comes first.
 */
internal fun findSongs(songs: List<BackupSong>, library: List<SongData>): Map<Long, Long> {
    val entries = songs.associate { it.id to PlaylistEntry(it.title, it.artist, it.album, it.durationMs, it.path) }
    val byPath = library.associateBy { it.data }
    val byName = library.groupBy { it.data.substringAfterLast('/').lowercase() }
    fun PlaylistEntry.sameLength(song: SongData) = abs((durationMs ?: 0) - song.duration) <= SAME_LENGTH_MS
    val found = LinkedHashMap<Long, Long>()
    val taken = HashSet<Long>()
    fun take(id: Long, song: SongData?) { if (song != null && taken.add(song.id)) found[id] = song.id }
    entries.forEach { (id, entry) -> take(id, byPath[entry.path]?.takeIf(entry::sameLength)) }
    entries.forEach { (id, entry) ->
        // Two albums may both have a "01.mp3" that long: the title tells them apart.
        if (id !in found) take(id, byName[entry.fileName.lowercase()]?.firstOrNull { it.id !in taken && entry.sameLength(it) && it.title.equals(entry.title, ignoreCase = true) })
    }
    entries.forEach { (id, entry) -> if (id !in found) take(id, lookAlike(entry, library.filterNot { it.id in taken })) }
    return found
}
