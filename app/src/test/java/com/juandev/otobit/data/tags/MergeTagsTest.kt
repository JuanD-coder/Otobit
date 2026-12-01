package com.juandev.otobit.data.tags

import com.juandev.otobit.domain.repository.TagData
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeTagsTest {
    @Test fun sets_given_fields_and_keeps_the_rest() {
        val merged = mergeTags(
            mapOf("TITLE" to arrayOf("old"), "LYRICS" to arrayOf("la la")),
            TagData(title = "new", year = 2021, track = 3, disc = 2, albumArtist = "AA"),
        )
        assertArrayEquals(arrayOf("new"), merged["TITLE"])
        assertArrayEquals(arrayOf("la la"), merged["LYRICS"])
        assertArrayEquals(arrayOf("2021"), merged["DATE"])
        assertArrayEquals(arrayOf("3"), merged["TRACKNUMBER"])
        assertArrayEquals(arrayOf("2"), merged["DISCNUMBER"])
        assertArrayEquals(arrayOf("AA"), merged["ALBUMARTIST"])
        assertEquals(setOf("TITLE", "LYRICS", "DATE", "TRACKNUMBER", "DISCNUMBER", "ALBUMARTIST"), merged.keys)
    }

    @Test fun keeps_an_existing_total_on_track_and_disc() {
        val merged = mergeTags(
            mapOf("TRACKNUMBER" to arrayOf("1/12"), "DISCNUMBER" to arrayOf("1/2")),
            TagData(track = 5, disc = 2),
        )
        assertArrayEquals(arrayOf("5/12"), merged["TRACKNUMBER"])
        assertArrayEquals(arrayOf("2/2"), merged["DISCNUMBER"])
    }

    @Test fun a_bare_existing_number_stays_bare() {
        val merged = mergeTags(mapOf("TRACKNUMBER" to arrayOf("1")), TagData(track = 5))
        assertArrayEquals(arrayOf("5"), merged["TRACKNUMBER"])
    }
}
