package com.juandev.otobit.core.lyrics

import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import java.net.URLEncoder

/** letras.com has no public API: its search page is opened so the user picks the song and reads the meaning. */
fun letrasSearchUrl(artist: String, title: String): String =
    "https://www.letras.com/?q=" + URLEncoder.encode("$artist $title".trim(), Charsets.UTF_8.name())

fun openSongMeaning(context: Context, artist: String, title: String) {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, letrasSearchUrl(artist, title).toUri())
}
