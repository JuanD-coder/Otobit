package com.juandev.otobit.data.local.datastore

import com.juandev.otobit.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class EnumOrDefaultTest {

    @Test
    fun enumOrDefault_readsStoredName_andFallsBackForMissingOrUnknown() {
        assertEquals(ThemeMode.BLACK, enumOrDefault("BLACK", ThemeMode.SYSTEM))
        assertEquals(ThemeMode.SYSTEM, enumOrDefault(null, ThemeMode.SYSTEM))
        assertEquals(ThemeMode.SYSTEM, enumOrDefault("AMOLED", ThemeMode.SYSTEM))
    }
}
