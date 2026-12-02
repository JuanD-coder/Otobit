package com.juandev.otobit.core.metadata

import com.juandev.otobit.core.lyrics.containsKana
import java.util.Locale

/** Languages the editor offers, as ISO 639-1 codes. */
val SONG_LANGUAGES = listOf("ja", "ko", "zh", "en", "es", "pt", "fr", "it", "de", "ru")

fun containsHan(text: String): Boolean = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HAN }

/** The language the script of [texts] gives away: kana is Japanese, hangul Korean. Kanji alone could be Chinese: null. */
fun languageOf(vararg texts: String?): String? {
    val all = texts.filterNotNull()
    return when {
        all.any(::containsKana) -> "ja"
        all.any { t -> t.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.HANGUL } } -> "ko"
        else -> null
    }
}

/** "ja" from "jpn" (MusicBrainz); null for codes that name no single language ("mul", "zxx"). */
fun languageFromIso3(code: String?): String? =
    code?.let { c -> Locale.getISOLanguages().firstOrNull { Locale(it).isO3Language == c } }

/** "Japanese" for "ja". */
fun languageName(code: String): String = Locale(code).getDisplayLanguage(Locale.ENGLISH).ifBlank { code }

/** The country where the artists of a language come from, when it is only one (ISO 3166). */
fun countryOf(language: String?): String? = when (language) { "ja" -> "JP"; "ko" -> "KR"; else -> null }
