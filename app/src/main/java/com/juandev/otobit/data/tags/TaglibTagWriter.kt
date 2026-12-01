package com.juandev.otobit.data.tags

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.ParcelFileDescriptor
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
import java.io.FileInputStream
import java.io.Closeable
import java.io.IOException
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
}

/**
 * TagLib saves in place, so it cannot guarantee atomicity: the original bytes are copied to [cacheDir] first and put
 * back if the library reports a failure or throws. A backup that could not be put back is never deleted: it moves to
 * [recoveryDir] (`<media id>-<millis>.<ext>`). Likewise, backups left in the cache by a process death mid-save (older
 * than [STALE_MS]) move there on the next write; nothing restores them automatically because their target is unknown.
 */
internal class SafeTagSaver(
    private val ops: FileOps,
    private val cacheDir: File,
    private val recoveryDir: File,
    private val rescan: (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    fun write(uri: String, path: String, data: TagData): TagWriteResult {
        keepStaleBackups()
        val backup = File(cacheDir, "$BACKUP_PREFIX${System.nanoTime()}")
        // Opening for writing is the first step: without a grant it fails here, before anything is copied or changed.
        val session = try {
            ops.open(uri)
        } catch (e: SecurityException) {
            return TagWriteResult.NoAccess
        } catch (e: Exception) {
            return TagWriteResult.Failed(e.message ?: "Couldn't write the file")
        } ?: return TagWriteResult.Failed("Can't open the file for writing")
        var modified = false
        val failure = try {
            session.use { s -> s.backupTo(backup); modified = true; save(s, data) }
        } catch (e: Exception) {
            e.message ?: "Couldn't write the file"
        }
        if (failure == null) { backup.delete(); rescan(path); return TagWriteResult.Ok }
        if (!modified) { backup.delete(); return TagWriteResult.Failed(failure) }
        if (runCatching { ops.restore(uri, backup) }.isSuccess) { backup.delete(); return TagWriteResult.Failed(failure) }
        val kept = moveToRecovery(backup, "${uri.substringAfterLast('/')}-${now()}.${path.substringAfterLast('.', "bak")}")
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

    private fun keepStaleBackups() {
        cacheDir.listFiles { f -> f.name.startsWith(BACKUP_PREFIX) && now() - f.lastModified() > STALE_MS }
            ?.forEach { moveToRecovery(it, "stale-${it.name}-${now()}.bak") }
    }

    private fun moveToRecovery(file: File, name: String): Boolean = runCatching {
        recoveryDir.mkdirs()
        val dest = File(recoveryDir, name)
        if (!file.renameTo(dest)) { file.copyTo(dest, overwrite = true); file.delete() }
    }.isSuccess

    companion object {
        const val BACKUP_PREFIX = "tag-backup-"
        const val STALE_MS = 10 * 60_000L
    }
}

/** Writes tags through the file descriptor Android hands out for the MediaStore URI (needs a write grant). */
class TaglibTagWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : TagWriter {

    private val saver = SafeTagSaver(
        AndroidFileOps(context), context.cacheDir, File(context.filesDir, "tag-recovery"),
        { MediaScannerConnection.scanFile(context, arrayOf(it), null, null) },
    )

    override suspend fun write(uri: String, path: String, data: TagData): TagWriteResult =
        withContext(Dispatchers.IO) { saver.write(uri, path, data) }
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
}

// Each library call takes ownership of (and closes) the descriptor it is given, so every call gets a duplicate.
private class PfdSession(private val pfd: ParcelFileDescriptor) : TagSession {
    override fun backupTo(file: File) {
        FileInputStream(pfd.dup().fileDescriptor).use { src -> file.outputStream().use { out -> src.copyTo(out) } }
        // dup() shares the file offset: put it back at the start for the tag library.
        Os.lseek(pfd.fileDescriptor, 0, OsConstants.SEEK_SET)
    }

    override fun read(withPictures: Boolean) = TagLib.getMetadata(pfd.dup().detachFd(), readPictures = withPictures)
    override fun saveTags(tags: HashMap<String, Array<String>>) = TagLib.savePropertyMap(pfd.dup().detachFd(), tags)
    override fun savePictures(pictures: Array<Picture>) = TagLib.savePictures(pfd.dup().detachFd(), pictures)
    override fun close() = pfd.close()
}
