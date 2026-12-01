package com.juandev.otobit.domain

import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.TagWriteResult
import com.juandev.otobit.domain.repository.summarize
import com.juandev.otobit.domain.repository.tagDataFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagWriteTest {
    @Test fun only_the_overlays_own_fields_are_written() {
        val data = tagDataFrom(MetadataOverlay(1, title = "T", year = 2020, discNumber = 2, coverPath = "/c/1.jpg"))
        assertEquals(TagData(title = "T", year = 2020, disc = 2, coverPath = "/c/1.jpg"), data)
    }

    @Test fun an_overlay_with_nothing_to_write_is_skipped() {
        assertNull(tagDataFrom(MetadataOverlay(1, mbRecordingId = "rec")))
        assertNull(tagDataFrom(null))
    }

    @Test fun all_fields_map() {
        val o = MetadataOverlay(1, title = "a", artist = "b", album = "c", albumArtist = "d", year = 1, trackNumber = 2, discNumber = 3, genre = "g")
        assertEquals(TagData("a", "b", "c", "d", 1, 2, 3, "g", null), tagDataFrom(o))
    }

    @Test fun summary_counts_and_words() {
        assertEquals("Saved to the file", summarize(listOf(1L to TagWriteResult.Ok)))
        assertEquals("Saved to 2 files", summarize(listOf(1L to TagWriteResult.Ok, 2L to TagWriteResult.Ok)))
        assertEquals("Saved to 1 of 3 files", summarize(listOf(1L to TagWriteResult.Ok, 2L to TagWriteResult.Failed("x"), 3L to TagWriteResult.Failed("y"))))
        assertEquals("Couldn't save to the file", summarize(listOf(1L to TagWriteResult.Failed("x"))))
        assertEquals("Nothing to save", summarize(emptyList()))
    }
}
