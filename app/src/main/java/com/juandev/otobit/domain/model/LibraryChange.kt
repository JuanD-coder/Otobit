package com.juandev.otobit.domain.model

/** What reading the phone's music again did to the library. */
data class LibraryChange(val total: Int, val added: Int = 0, val removed: Int = 0)
