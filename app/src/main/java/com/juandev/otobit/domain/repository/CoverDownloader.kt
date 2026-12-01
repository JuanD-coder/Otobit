package com.juandev.otobit.domain.repository

import java.io.File

/** Downloads a cover image to a temp file the caller owns (and deletes). Throws IOException on any failure. */
fun interface CoverDownloader {
    suspend fun download(url: String): File
}
