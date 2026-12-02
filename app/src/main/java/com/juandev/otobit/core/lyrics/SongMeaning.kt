package com.juandev.otobit.core.lyrics

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import java.net.URLEncoder

/** letras.com has no public API: its search page is opened so the user picks the song and reads the meaning. */
fun letrasSearchUrl(artist: String, title: String): String =
    "https://www.letras.com/?q=" + URLEncoder.encode("$artist $title".trim(), Charsets.UTF_8.name())

/** One way of showing the search; [openSongMeaning] tries them in order. */
sealed interface LetrasAttempt {
    /** Custom Tab of an explicit browser: an explicit package skips app-link resolution, so the Letras app cannot take the link. */
    data class BrowserTab(val url: String, val packageName: String) : LetrasAttempt
    /** Custom Tab of whatever handles the link (the Letras app may open instead, without the search). */
    data class AnyTab(val url: String) : LetrasAttempt
}

fun letrasAttempts(browserPackage: String?, artist: String, title: String): List<LetrasAttempt> {
    val url = letrasSearchUrl(artist, title)
    return listOfNotNull(browserPackage?.let { LetrasAttempt.BrowserTab(url, it) }, LetrasAttempt.AnyTab(url))
}

fun openSongMeaning(context: Context, artist: String, title: String) {
    for (attempt in letrasAttempts(CustomTabsClient.getPackageName(context, null), artist, title)) {
        try {
            val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
            if (attempt is LetrasAttempt.BrowserTab) tab.intent.setPackage(attempt.packageName)
            val url = when (attempt) { is LetrasAttempt.BrowserTab -> attempt.url; is LetrasAttempt.AnyTab -> attempt.url }
            tab.launchUrl(context, url.toUri())
            return
        } catch (e: ActivityNotFoundException) {
            // try the next way
        }
    }
}
