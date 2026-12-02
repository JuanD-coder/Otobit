package com.juandev.otobit.presentation.screens.metadata

import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MbReleaseDetail
import com.juandev.otobit.core.metadata.enrichedWith
import com.juandev.otobit.data.local.db.toEntity
import com.juandev.otobit.data.local.db.toOverlay
import com.juandev.otobit.data.tags.mergeTags
import com.juandev.otobit.domain.model.MetadataField.ARTIST
import com.juandev.otobit.domain.model.MetadataField.LANGUAGE
import com.juandev.otobit.domain.model.MetadataField.TITLE
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.merged
import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.hasNothing
import com.juandev.otobit.domain.repository.tagDataFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The language of a song, from the editor or a search result to the store and the file. */
class SongLanguageTest {
    private val form = EditorForm.of(FormValues(title = "Koi wo Shita nowa", artist = "aiko"), null)

    @Test fun choosingALanguageIsAManualEdit() {
        val f = form.edit(LANGUAGE, "ja")
        assertTrue(f.dirty); assertTrue(LANGUAGE in f.locked)
        assertEquals(MetadataOverlay(1, language = "ja"), f.patch(1))
        assertEquals("ja", f.saved().original.language)
        val stored = null.merged(f.patch(1), manual = true, now = 5)
        assertEquals("ja", stored.toEntity().toOverlay().language)
        assertEquals(setOf(LANGUAGE), stored.lockedFields)
        assertFalse(stored.hasNothing())
    }

    @Test fun anAutomaticLanguageNeverReplacesAChosenOne() {
        val chosen = null.merged(MetadataOverlay(1, language = "ja"), manual = true, now = 1)
        assertEquals("ja", chosen.merged(MetadataOverlay(1, language = "en"), manual = false, now = 2).language)
    }

    @Test fun aResultBringsItsLanguage_orTheOneItsTitleGivesAway() {
        val known = MetadataCandidate("Koi wo Shita nowa", "aiko", language = "ja")
        assertEquals("ja", candidateDiff(form, known).single { it.field == LANGUAGE }.candidate)
        assertEquals("ja", candidatePatch(1, known, setOf(LANGUAGE)).language)
        assertNull(candidatePatch(1, known, setOf(TITLE, ARTIST)).language)
        assertEquals("ja", MetadataCandidate("恋をしたのは", "aiko").valueOf(LANGUAGE))
        assertNull(MetadataCandidate("Creep", "Radiohead").valueOf(LANGUAGE))
    }

    @Test fun musicBrainzTellsTheLanguageOfARelease() {
        val release = MbReleaseDetail("r", null, null, null, null, null, emptyList(), emptyList(), media = emptyList(), language = "jpn")
        assertEquals("ja", MetadataCandidate("Koi", "aiko").enrichedWith(release).language)
        assertEquals("ja", MetadataCandidate("Koi", "aiko", language = "ja").enrichedWith(release.copy(language = "mul")).language)
    }

    @Test fun theFileGetsTheThreeLetterCode() {
        val data = tagDataFrom(MetadataOverlay(1, language = "ja"))!!
        assertEquals("jpn", mergeTags(emptyMap(), data).getValue("LANGUAGE").single())
        assertEquals("eng", mergeTags(mapOf("LANGUAGE" to arrayOf("eng")), TagData(title = "T")).getValue("LANGUAGE").single())
    }

    @Test fun theFieldShowsTheChosenLanguage_elseTheDetectedOne() {
        assertEquals("Korean", languageLabel("ko", "ja")); assertEquals("Japanese (detected)", languageLabel("", "ja")); assertEquals("Not set", languageLabel("", null))
    }

    @Test fun aLanguageCanBeEmptied_andIsNoLongerLocked() {
        val stored = MetadataOverlay(1, title = "T", language = "ja", lockedFields = setOf(MetadataField.TITLE, MetadataField.LANGUAGE))
        val form = EditorForm.of(FormValues(title = "T", language = "ja"), stored).edit(MetadataField.LANGUAGE, "")
        assertTrue(form.dirty)
        assertEquals(setOf(MetadataField.TITLE), form.locked)
        assertTrue(form.locked != form.lockedAfterManualSave) // so the lock itself is saved too
        val saved = stored.merged(form.patch(1), manual = true, now = 1)
        assertNull(saved.language)
        assertEquals("T", saved.title)
        assertFalse(form.saved().dirty)
        // A language never stored and left empty is no change; the other fields still can't be blanked.
        assertFalse(EditorForm.of(FormValues(), null).edit(MetadataField.LANGUAGE, "").dirty)
        assertFalse(EditorForm.of(FormValues(title = "T"), null).edit(MetadataField.TITLE, "").dirty)
        val fresh = (null as MetadataOverlay?).merged(MetadataOverlay(1, language = ""), manual = true, now = 1)
        assertTrue(fresh.lockedFields.isEmpty())
    }
}
