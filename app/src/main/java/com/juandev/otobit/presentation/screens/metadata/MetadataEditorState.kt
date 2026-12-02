package com.juandev.otobit.presentation.screens.metadata

import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.languageOf
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataField.ALBUM
import com.juandev.otobit.domain.model.MetadataField.ALBUM_ARTIST
import com.juandev.otobit.domain.model.MetadataField.ARTIST
import com.juandev.otobit.domain.model.MetadataField.COVER
import com.juandev.otobit.domain.model.MetadataField.DISC
import com.juandev.otobit.domain.model.MetadataField.GENRE
import com.juandev.otobit.domain.model.MetadataField.LANGUAGE
import com.juandev.otobit.domain.model.MetadataField.TITLE
import com.juandev.otobit.domain.model.MetadataField.TRACK
import com.juandev.otobit.domain.model.MetadataField.YEAR
import com.juandev.otobit.domain.model.MetadataOverlay

/** The editable fields in form order (the cover has its own control). */
val FORM_FIELDS = listOf(TITLE, ARTIST, ALBUM, ALBUM_ARTIST, YEAR, TRACK, DISC, GENRE, LANGUAGE)

private val NUMERIC = setOf(YEAR, TRACK, DISC)

/** Text of every field; numbers stay text while typed. */
data class FormValues(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val track: String = "",
    val disc: String = "",
    val genre: String = "",
    /** ISO 639-1 code. */
    val language: String = "",
) {
    operator fun get(field: MetadataField): String = when (field) {
        TITLE -> title; ARTIST -> artist; ALBUM -> album; ALBUM_ARTIST -> albumArtist
        YEAR -> year; TRACK -> track; DISC -> disc; GENRE -> genre; LANGUAGE -> language; COVER -> ""
    }

    fun with(field: MetadataField, value: String): FormValues = when (field) {
        TITLE -> copy(title = value); ARTIST -> copy(artist = value); ALBUM -> copy(album = value)
        ALBUM_ARTIST -> copy(albumArtist = value); YEAR -> copy(year = value); TRACK -> copy(track = value)
        DISC -> copy(disc = value); GENRE -> copy(genre = value); LANGUAGE -> copy(language = value); COVER -> this
    }
}

/** Where a field's value comes from, for the small indicator next to its label. */
enum class FieldSource { FILE, ONLINE, EDITED }

/**
 * The form with its baseline. [original] is what is saved (effective values), [current] what is typed.
 * [locked] is the working lock set; [savedLocked] the persisted one. [fromOverlay] are fields with a stored override.
 */
data class EditorForm(
    val original: FormValues = FormValues(),
    val current: FormValues = FormValues(),
    val locked: Set<MetadataField> = emptySet(),
    val savedLocked: Set<MetadataField> = emptySet(),
    val fromOverlay: Set<MetadataField> = emptySet(),
) {
    /** Fields typed over the baseline with a usable value: blank text (except an emptied language) and non-positive numbers count as unchanged. */
    val changed: Set<MetadataField> = FORM_FIELDS.filterTo(linkedSetOf()) { f ->
        val text = current[f].trim()
        (text.isNotEmpty() || f == LANGUAGE) && text != original[f].trim() && (f !in NUMERIC || (text.toIntOrNull() ?: 0) > 0)
    }

    val dirty: Boolean get() = changed.isNotEmpty() || locked != savedLocked

    fun source(field: MetadataField): FieldSource = when {
        field in locked -> FieldSource.EDITED
        field in fromOverlay -> FieldSource.ONLINE
        else -> FieldSource.FILE
    }

    /** Typing locks a changed field; putting it back to the saved value releases it again unless it was locked before. */
    fun edit(field: MetadataField, text: String): EditorForm {
        val next = copy(current = current.with(field, if (field in NUMERIC) text.filter(Char::isDigit).take(4) else text))
        val locked = if (field in next.changed && next.current[field].isNotBlank()) locked + field
            else if (field in next.changed) locked - field // an emptied language may be found again
            else if (field !in savedLocked) locked - field else locked
        return next.copy(locked = locked)
    }

    fun toggleLock(field: MetadataField): EditorForm = copy(locked = if (field in locked) locked - field else locked + field)

    /** The manual patch: only the changed fields. */
    fun patch(songId: Long) = MetadataOverlay(
        songId,
        title = if (TITLE in changed) current.title.trim() else null,
        artist = if (ARTIST in changed) current.artist.trim() else null,
        album = if (ALBUM in changed) current.album.trim() else null,
        albumArtist = if (ALBUM_ARTIST in changed) current.albumArtist.trim() else null,
        year = if (YEAR in changed) current.year.toInt() else null,
        trackNumber = if (TRACK in changed) current.track.toInt() else null,
        discNumber = if (DISC in changed) current.disc.toInt() else null,
        genre = if (GENRE in changed) current.genre.trim() else null,
        language = if (LANGUAGE in changed) current.language else null,
    )

    /** What a manual save leaves locked; if [locked] differs, the user toggled a lock by hand. */
    val lockedAfterManualSave: Set<MetadataField> get() = savedLocked + changed.filter { current[it].isNotBlank() }

    /** After a successful save: the typed values become the baseline. */
    fun saved(): EditorForm {
        val clean = FORM_FIELDS.fold(original) { acc, f -> if (f in changed) acc.with(f, current[f].trim()) else acc }
        return copy(original = clean, current = clean, savedLocked = locked, fromOverlay = fromOverlay + changed)
    }

    /** After applying [fields] of [candidate] online: they become the saved values (typed edits to other fields stay). */
    fun applied(candidate: MetadataCandidate, fields: Set<MetadataField>): EditorForm {
        var o = original
        var c = current
        for (f in fields) {
            val v = candidate.valueOf(f) ?: continue
            o = o.with(f, v); c = c.with(f, v)
        }
        return copy(original = o, current = c, fromOverlay = fromOverlay + fields.filter { it != COVER })
    }

    companion object {
        /** A fresh form from the effective values and the stored overlay (null = none). */
        fun of(values: FormValues, overlay: MetadataOverlay?) = EditorForm(
            original = values, current = values,
            locked = overlay?.lockedFields.orEmpty(), savedLocked = overlay?.lockedFields.orEmpty(),
            fromOverlay = overlay.setFields(),
        )
    }
}

private fun MetadataOverlay?.setFields(): Set<MetadataField> = if (this == null) emptySet() else buildSet {
    if (title != null) add(TITLE); if (artist != null) add(ARTIST); if (album != null) add(ALBUM)
    if (albumArtist != null) add(ALBUM_ARTIST); if (year != null) add(YEAR); if (trackNumber != null) add(TRACK)
    if (discNumber != null) add(DISC); if (genre != null) add(GENRE)
    if (language != null) add(LANGUAGE)
}

/** The candidate's value of [field] as form text; null when it has none (the cover is a URL, not text). */
fun MetadataCandidate.valueOf(field: MetadataField): String? = when (field) {
    TITLE -> title; ARTIST -> artist; ALBUM -> album; ALBUM_ARTIST -> albumArtist
    YEAR -> year?.toString(); TRACK -> trackNumber?.toString(); DISC -> discNumber?.toString(); GENRE -> genre
    LANGUAGE -> language ?: languageOf(title, artist, album)
    COVER -> coverUrlLarge ?: coverUrl
}?.takeIf { it.isNotBlank() }

/** One line of the candidate diff: what the field holds now and what the candidate would set. */
data class DiffRow(
    val field: MetadataField,
    val current: String,
    val candidate: String,
    val locked: Boolean,
    /** The cover row of a candidate whose cover does not exist: shown as "No cover", never checked. */
    val unavailable: Boolean = false,
)

const val NO_COVER_LABEL = "No cover"

/** The fields where [candidate] has a value that differs from the form; the cover row is always there when it has one. */
fun candidateDiff(form: EditorForm, candidate: MetadataCandidate): List<DiffRow> =
    (FORM_FIELDS + COVER).mapNotNull { f ->
        val now = form.current[f]
        val value = candidate.valueOf(f)
            ?: return@mapNotNull if (f == COVER && candidate.coverUnavailable) DiffRow(f, now, NO_COVER_LABEL, f in form.locked, unavailable = true) else null
        if (f != COVER && value.trim() == now.trim()) null else DiffRow(f, now, value, f in form.locked)
    }

/** Everything not locked is checked; locked rows cannot be applied (an automatic apply skips them). */
fun defaultChecked(rows: List<DiffRow>): Set<MetadataField> = rows.filterNot { it.locked || it.unavailable }.mapTo(linkedSetOf()) { it.field }

fun toggleChecked(checked: Set<MetadataField>, rows: List<DiffRow>, field: MetadataField): Set<MetadataField> {
    if (rows.firstOrNull { it.field == field }?.let { !it.locked && !it.unavailable } != true) return checked
    return if (field in checked) checked - field else checked + field
}

/** The automatic-apply patch for [fields] of [candidate], with the ids that tie the song to MusicBrainz. */
fun candidatePatch(songId: Long, candidate: MetadataCandidate, fields: Set<MetadataField>) = MetadataOverlay(
    songId,
    title = candidate.title.takeIf { TITLE in fields },
    artist = candidate.artist.takeIf { ARTIST in fields },
    album = candidate.album.takeIf { ALBUM in fields && it.isNotBlank() },
    albumArtist = candidate.albumArtist.takeIf { ALBUM_ARTIST in fields },
    year = candidate.year.takeIf { YEAR in fields },
    trackNumber = candidate.trackNumber.takeIf { TRACK in fields },
    discNumber = candidate.discNumber.takeIf { DISC in fields },
    genre = candidate.genre.takeIf { GENRE in fields },
    language = candidate.valueOf(LANGUAGE).takeIf { LANGUAGE in fields },
    mbRecordingId = candidate.ids.recording,
    mbReleaseId = candidate.ids.release,
    mbArtistId = candidate.ids.artist,
    source = candidate.source,
)

/** The state of the online search panel. */
sealed interface SearchState {
    data object Idle : SearchState
    data object Searching : SearchState
    data class Results(val candidates: List<MetadataCandidate>) : SearchState
    data object NoResults : SearchState
    data object Offline : SearchState
}

/** The Japanese names of the song, looked up from the search sheet. */
sealed interface NamesState {
    data object Idle : NamesState
    data object Searching : NamesState
    data class Found(val names: List<String>) : NamesState
    data object None : NamesState
    data object Offline : NamesState
}

/** Audio recognition in the search sheet: what it is doing, or why it has nothing. Found ends up as search results. */
sealed interface RecognitionState {
    data object Idle : RecognitionState
    /** Fingerprinting the audio and asking AcoustID. */
    data object Listening : RecognitionState
    data object NotFound : RecognitionState
    data object NoKey : RecognitionState
    data object InvalidKey : RecognitionState
    data object Offline : RecognitionState
    data class Failed(val message: String) : RecognitionState
}

/** The cover picker's grid: what is being loaded, found, or why there is nothing. */
sealed interface CoverTiles {
    data object Loading : CoverTiles
    data class Ready(val options: List<com.juandev.otobit.core.metadata.CoverOption>) : CoverTiles
    data object Empty : CoverTiles
    data object Offline : CoverTiles
}

/** The open cover picker. [selected] is the tile being previewed; [wholeAlbum] applies to [albumSongs] songs. */
data class PickerState(
    val tiles: CoverTiles = CoverTiles.Loading,
    val selected: com.juandev.otobit.core.metadata.CoverOption? = null,
    val albumSongs: Int = 1,
    val wholeAlbum: Boolean = false,
    val applying: Boolean = false,
)
