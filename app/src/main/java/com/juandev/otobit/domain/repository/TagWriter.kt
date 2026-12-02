package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.MetadataOverlay

/** Values to put into a song file's tags; a null field leaves the file's own value alone. [coverPath] is a local image. */
data class TagData(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val genre: String? = null,
    val coverPath: String? = null,
    /** ISO 639-1. */
    val language: String? = null,
)

sealed interface TagWriteResult {
    data object Ok : TagWriteResult
    data class Failed(val reason: String) : TagWriteResult
    /** The system refused the write: no grant yet for this file. Ask once for all such files and try again. */
    data object NoAccess : TagWriteResult
}

/** Writes tags into audio files the app has write access to. */
interface TagWriter {
    /**
     * Writes [data] into the file behind [uri] (a MediaStore URI; [path] is its path, for the media rescan). Never throws.
     * [TagWriteResult.NoAccess] means nothing was touched because the app has no write grant for the file.
     */
    suspend fun write(uri: String, path: String, data: TagData): TagWriteResult

    /** Puts back the original of every file whose write was cut short (the app was killed). Never throws. */
    suspend fun recoverInterrupted()
}

/** What the file needs: the overlay's own fields (the rest already is in the file); null when there is nothing. */
fun tagDataFrom(overlay: MetadataOverlay?): TagData? {
    overlay ?: return null
    val data = TagData(
        overlay.title, overlay.artist, overlay.album, overlay.albumArtist, overlay.year,
        overlay.trackNumber, overlay.discNumber, overlay.genre, overlay.coverPath, overlay.language,
    )
    return data.takeIf { it != TagData() }
}

/** One line for a finished batch of per-song results. */
fun summarize(results: List<Pair<Long, TagWriteResult>>): String {
    val ok = results.count { it.second is TagWriteResult.Ok }
    return when {
        results.isEmpty() -> "Nothing to save"
        ok == results.size -> if (ok == 1) "Saved to the file" else "Saved to $ok files"
        ok == 0 && results.size == 1 -> "Couldn't save to the file"
        ok == 0 -> "Couldn't save to the files"
        else -> "Saved to $ok of ${results.size} files"
    }
}
