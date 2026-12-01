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
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import javax.inject.Inject

/** The tag-library names of [data]'s fields, merged over the file's existing [existing] tags (lyrics, ReplayGain, ... stay). */
internal fun mergeTags(existing: Map<String, Array<String>>, data: TagData): HashMap<String, Array<String>> {
    val tags = HashMap(existing)
    fun put(key: String, value: String?) { if (value != null) tags[key] = arrayOf(value) }
    put("TITLE", data.title); put("ARTIST", data.artist); put("ALBUM", data.album); put("ALBUMARTIST", data.albumArtist)
    put("DATE", data.year?.toString()); put("TRACKNUMBER", data.track?.toString()); put("DISCNUMBER", data.disc?.toString())
    put("GENRE", data.genre)
    return tags
}

/**
 * Writes tags through the file descriptor Android hands out for the MediaStore URI (needs a write grant: a
 * `MediaStore.createWriteRequest` result, or the "Media management apps" switch).
 *
 * TagLib saves in place, so it cannot guarantee atomicity: the original bytes are copied to the cache first and put
 * back if the library reports a failure or throws. (A process death in the middle of a save is not covered.)
 */
class TaglibTagWriter @Inject constructor(
    @ApplicationContext private val context: Context,
) : TagWriter {

    override suspend fun write(uri: String, path: String, data: TagData): TagWriteResult = withContext(Dispatchers.IO) {
        val target = Uri.parse(uri)
        val backup = File(context.cacheDir, "tag-backup-${System.nanoTime()}")
        var modified = false
        try {
            // Opening for writing is the first step: without a grant it fails here, before anything is copied or changed.
            val pfd = try {
                context.contentResolver.openFileDescriptor(target, "rw")
            } catch (e: SecurityException) {
                return@withContext TagWriteResult.NoAccess
            } ?: return@withContext TagWriteResult.Failed("Can't open the file for writing")
            pfd.use {
                FileInputStream(it.dup().fileDescriptor).use { src -> backup.outputStream().use { out -> src.copyTo(out) } }
                // dup() shares the file offset: put it back at the start for the tag library.
                Os.lseek(it.fileDescriptor, 0, OsConstants.SEEK_SET)
                modified = true
                if (save(it, data)) {
                    MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                    TagWriteResult.Ok
                } else {
                    restore(target, backup)
                    TagWriteResult.Failed("This file format can't be edited")
                }
            }
        } catch (e: Exception) {
            if (modified) runCatching { restore(target, backup) }
            TagWriteResult.Failed(e.message ?: "Couldn't write the file")
        } finally {
            backup.delete()
        }
    }

    private fun save(pfd: ParcelFileDescriptor, data: TagData): Boolean {
        // Each library call takes ownership of (and closes) the descriptor it is given, so every call gets a duplicate.
        val existing = TagLib.getMetadata(pfd.dup().detachFd(), readPictures = false) ?: return false
        if (!TagLib.savePropertyMap(pfd.dup().detachFd(), mergeTags(existing.propertyMap, data))) return false
        val cover = data.coverPath?.let(::File)?.takeIf { it.isFile }?.readBytes() ?: return true
        return TagLib.savePictures(pfd.dup().detachFd(), arrayOf(Picture(cover, "", "Front Cover", "image/jpeg")))
    }

    private fun restore(target: Uri, backup: File) {
        // "rwt" truncates, so a longer, half-written file doesn't keep a tail.
        val out = context.contentResolver.openOutputStream(target, "rwt") ?: throw IOException("Can't restore the file")
        out.use { dst -> backup.inputStream().use { it.copyTo(dst) } }
    }
}
