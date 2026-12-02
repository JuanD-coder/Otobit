package com.juandev.otobit.domain

import com.juandev.otobit.domain.model.LibraryLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryLayoutTest {
    @Test fun roundTrips() = listOf(LibraryLayout(), LibraryLayout(true, 4), LibraryLayout(false, 3)).forEach { assertEquals(it, LibraryLayout.decode(it.encode())) }

    @Test fun badText_givesTheDefault_andColumnsStayBetweenTwoAndFour() {
        val default = LibraryLayout(columns = 3)
        listOf(null, "", "GRID", "GRID:x", "OTHER:2", "GRID:2:3").forEach { assertEquals(default, LibraryLayout.decode(it, default)) }
        assertEquals(4, LibraryLayout.decode("GRID:9").columns)
        assertEquals(2, LibraryLayout.decode("LIST:1").columns)
    }
}
