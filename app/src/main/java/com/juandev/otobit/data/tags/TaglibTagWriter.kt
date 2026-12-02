package com.juandev.otobit.data.tags

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.TagWriteResult
import com.juandev.otobit.domain.repository.TagWriter
import com.kyant.taglib.Metadata
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.Closeable
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/** The tag-library names of [data]'s fields, merged over the file's existing [existing] tags (lyrics, ReplayGain, ... stay). */
internal fun mergeTags(existing: Map<String, Array<String>>, data: TagData): HashMap<String, Array<String>> {
    val tags = HashMap(existing)
    fun put(key: String, value: String?) { if (value != null) tags[key] = arrayOf(value) }
    // "3/12" in the file stays "5/12": the overlay only knows the number, not the total.
    fun putNumber(key: String, n: Int?) {
        n ?: return
        val total = existing[key]?.firstOrNull()?.substringAfter('/', "")?.trim().orEmpty()
        put(key, if (total.isNotEmpty()) "$n/$total" else n.toString())
    }
    put("TITLE", data.title); put("ARTIST", data.artist); put("ALBUM", data.album); put("ALBUMARTIST", data.albumArtist)
    put("DATE", data.year?.toString()); putNumber("TRACKNUMBER", data.track); putNumber("DISCNUMBER", data.disc)
    put("GENRE", data.genre)
    put("LANGUAGE", data.language?.let { Locale(it).isO3Language }) // tags use three letters: "jpn"
    return tags
}

/** The cover's MIME type from its first bytes (JPEG when unknown). */
internal fun coverMime(b: ByteArray): String {
    fun at(vararg v: Int) = b.size >= v.size && v.indices.all { b[it] == v[it].toByte() }
    return when {
        at(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png"
        b.size >= 12 && at(0x52, 0x49, 0x46, 0x46) && String(b, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> "image/webp"
        else -> "image/jpeg" // FF D8 FF, or anything unrecognised
    }
}

private const val FRONT_COVER = "Front Cover"

/** [existing] pictures with only the front cover replaced by [cover] (added when there was none). */
internal fun withFrontCover(existing: Array<Picture>, cover: Picture): Array<Picture> =
    arrayOf(cover) + existing.filterNot { it.pictureType.equals(FRONT_COVER, ignoreCase = true) }

/** The tag library on one open file. */
internal interface TagEngine {
    fun read(withPictures: Boolean): Metadata?
    fun saveTags(tags: HashMap<String, Array<String>>): Boolean
    fun savePictures(pictures: Array<Picture>): Boolean
}

internal interface TagSession : TagEngine, Closeable {
    /** Copies the file's current bytes to [file]. */
    fun backupTo(file: File)
}

/** What the saver needs from the platform. */
internal interface FileOps {
    /** A session on the file, or null when it can't be opened. @throws SecurityException without a write grant. */
    fun open(uri: String): TagSession?
    /** Puts [backup]'s bytes back into the file. */
    fun restore(uri: String, backup: File)
    /** The file behind [uri] right now. Throws when it can't be found or read. */
    fun stat(uri: String): FileStat
}

/** [modifiedAt] in epoch ms. */
internal data class FileStat(val path: String, val modifiedAt: Long)

/**
 * TagLib saves in place, so it cannot guarantee atomicity: the original bytes are copied to [workDir] first and put
 * back if the library reports a failure or throws. A backup that could not be put back is never deleted: it moves to
 * [recoveryDir] (`<media id>-<millis>.<ext>`).
 *
 * A marker next to the finished backup names its file, and lives exactly while that file may be half-written. A marker
 * left behind means the process died in between: [recoverInterrupted] puts the original back. One save or recovery runs
 * at a time in the whole process, so a backup is never a copy of a file another save is changing.
 */
internal class SafeTagSaver(
    private val ops: FileOps,
    private val workDir: File,
    private val recoveryDir: File,
    private val rescan: (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun write(uri: String, path: String, data: TagData): TagWriteResult = synchronized(lock) {
        recoverInterrupted()
        writeNow(uri, path, data)
    }

    private fun writeNow(uri: String, path: String, data: TagData): TagWriteResult {
        val backup = File(workDir, "$BACKUP_PREFIX${UUID.randomUUID()}")
        // Opening for writing is the first step: without a grant it fails here, before anything is copied or changed.
        val session = try {
            ops.open(uri)
        } catch (e: SecurityException) {
            return TagWriteResult.NoAccess
        } catch (e: Exception) {
            return TagWriteResult.Failed(e.message ?: "Couldn't write the file")
        } ?: return TagWriteResult.Failed("Can't open the file for writing")
        // An earlier original still has to go over this file, and would take these tags with it.
        if (backups().any { target(it)?.first == uri }) {
            session.close()
            return TagWriteResult.Failed("The original of this file still has to be restored")
        }
        var modified = false
        val failure = try {
            session.use { s ->
                workDir.mkdirs()
                s.backupTo(backup)
                writeMarker(backup, uri, path)
                modified = true
                save(s, data)
            }
        } catch (e: Exception) {
            e.message ?: "Couldn't write the file"
        }
        if (failure == null) { discard(backup); rescan(path); return TagWriteResult.Ok }
        if (!modified) { discard(backup); return TagWriteResult.Failed(failure) }
        if (runCatching { ops.restore(uri, backup) }.isSuccess) { discard(backup); return TagWriteResult.Failed(failure) }
        val kept = moveToRecovery(backup, uri, path)
        return TagWriteResult.Failed(
            if (kept) "$failure. The original was kept for recovery" else "$failure. Restoring the original failed",
        )
    }

    /** Null on success, else the message to show. */
    private fun save(e: TagEngine, data: TagData): String? {
        val cover = data.coverPath?.let(::File)?.takeIf { it.isFile }?.readBytes()
        val existing = e.read(withPictures = cover != null) ?: return "This file format can't be edited"
        if (!e.saveTags(mergeTags(existing.propertyMap, data))) return "This file format can't be edited"
        cover ?: return null
        val picture = Picture(cover, "", FRONT_COVER, coverMime(cover))
        return if (e.savePictures(withFrontCover(existing.pictures, picture))) null else "Couldn't save the cover"
    }

    /** Undoes the saves a process death cut short. What can't be undone yet (no grant, disk error) waits for the next call. */
    fun recoverInterrupted() = synchronized(lock) { backups().forEach { runCatching { recover(it) } } }

    private fun backups() = workDir.listFiles { f -> f.name.startsWith(BACKUP_PREFIX) && !f.name.endsWith(MARKER) }.orEmpty()

    /** The (uri, path) of the file [backup] belongs to; null without a marker. */
    private fun target(backup: File): Pair<String, String>? = marker(backup).takeIf { it.isFile }?.readText()
        ?.let { it.substringBefore('\n') to it.substringAfter('\n') }

    private fun recover(backup: File) {
        val marker = marker(backup)
        // No marker: the backup was not finished, so the file was not touched yet (or the save had already ended).
        val (uri, path) = target(backup) ?: return discard(backup)
        val now = ops.stat(uri)
        // Another file took over the id (MediaStore was rebuilt), or somebody edited this one later: not ours to overwrite.
        if (now.path != path || now.modifiedAt > marker.lastModified() + OWN_WRITE_MS) { moveToRecovery(backup, uri, path); return }
        val interruptedAt = marker.lastModified()
        marker.setLastModified(now()) // our own restore must not look like somebody else's change if it is cut too
        try {
            ops.restore(uri, backup)
        } catch (e: Exception) {
            // Refused before it touched anything: a later change of the file is still somebody else's.
            if (runCatching { ops.stat(uri) == now }.getOrDefault(false)) marker.setLastModified(interruptedAt)
            throw e
        }
        discard(backup)
        rescan(path)
    }

    private fun marker(backup: File) = File(backup.path + MARKER)

    /** Written whole or not at all, and only once the backup is complete. */
    private fun writeMarker(backup: File, uri: String, path: String) {
        val temp = File(backup.path + NEW)
        temp.outputStream().use { it.write("$uri\n$path".toByteArray()); it.fd.sync() }
        if (!temp.renameTo(marker(backup))) throw IOException("Couldn't prepare the backup")
    }

    private fun discard(backup: File) {
        marker(backup).delete() // first: a marker alone would be useless, a marked backup would be restored
        backup.delete()
    }

    private fun moveToRecovery(backup: File, uri: String, path: String): Boolean = runCatching {
        recoveryDir.mkdirs()
        val dest = File(recoveryDir, "${uri.substringAfterLast('/')}-${now()}.${path.substringAfterLast('.', "bak")}")
        if (!backup.renameTo(dest)) { backup.copyTo(dest, overwrite = true); backup.delete() }
        marker(backup).delete()
    }.isSuccess

    companion object {
        private const val BACKUP_PREFIX = "tag-backup-"
        private const val MARKER = ".target"
        private const val NEW = ".new" // a marker being written
        /** A change this long after the marker is not the interrupted save's own: somebody else edited the file. */
        private const val OWN_WRITE_MS = 10 * 60_000L
        private val lock = Any()
    }
}

/** Writes tags through the file descriptor Android hands out for the MediaStore URI (needs a write grant). */
class TaglibTagWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : TagWriter {

    private val saver = SafeTagSaver(
        // Not the cache: Android empties it when the disk is full, which is when a save is most likely to fail.
        AndroidFileOps(context), File(context.noBackupFilesDir, "tag-work"), File(context.filesDir, "tag-recovery"),
        { MediaScannerConnection.scanFile(context, arrayOf(it), null, null) },
    )

    override suspend fun write(uri: String, path: String, data: TagData): TagWriteResult =
        withContext(Dispatchers.IO) { saver.write(uri, path, data) }

    override suspend fun recoverInterrupted() = withContext(Dispatchers.IO) { saver.recoverInterrupted() }
}

private class AndroidFileOps(private val context: Context) : FileOps {
    override fun open(uri: String): TagSession? {
        val pfd = context.contentResolver.openFileDescriptor(Uri.parse(uri), "rw") ?: return null
        return PfdSession(pfd)
    }

    override fun restore(uri: String, backup: File) {
        // "rwt" truncates, so a longer, half-written file doesn't keep a tail.
        val out = context.contentResolver.openOutputStream(Uri.parse(uri), "rwt") ?: throw IOException("Can't restore the file")
        out.use { dst -> backup.inputStream().use { it.copyTo(dst) } }
    }

    override fun stat(uri: String): FileStat {
        val parsed = Uri.parse(uri)
        val path = context.contentResolver.query(parsed, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: throw FileNotFoundException(uri)
        val pfd = context.contentResolver.openFileDescriptor(parsed, "r") ?: throw FileNotFoundException(uri)
        return FileStat(path, pfd.use { Os.fstat(it.fileDescriptor).st_mtime * 1000 })
    }
}

// Each library call takes ownership of (and closes) the descriptor it is given, so every call gets a duplicate.
private class PfdSession(private val pfd: ParcelFileDescriptor) : TagSession {
    override fun backupTo(file: File) {
        FileInputStream(pfd.dup().fileDescriptor).use { src -> file.outputStream().use { out -> src.copyTo(out); out.fd.sync() } }
        // dup() shares the file offset: put it back at the start for the tag library.
        Os.lseek(pfd.fileDescriptor, 0, OsConstants.SEEK_SET)
    }

    override fun read(withPictures: Boolean) = TagLib.getMetadata(pfd.dup().detachFd(), readPictures = withPictures)
    override fun saveTags(tags: HashMap<String, Array<String>>) = TagLib.savePropertyMap(pfd.dup().detachFd(), tags)
    override fun savePictures(pictures: Array<Picture>) = TagLib.savePictures(pfd.dup().detachFd(), pictures)
    override fun close() = pfd.close()
}
