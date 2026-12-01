package com.juandev.otobit.core.lyrics

import com.atilika.kuromoji.ipadic.Token
import com.atilika.kuromoji.ipadic.Tokenizer
import com.juandev.otobit.domain.model.ReadingMode
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reading lines for Japanese lyrics. Kuromoji splits each line into words and gives the
 * katakana reading of kanji; the reading is then shown as romaji, hiragana or katakana,
 * one word apart (水色のカーテンの向こうの -> mizuiro no kaaten no mukou no).
 */
@Singleton
class JapaneseReadings @Inject constructor() {

    // Loading the IPADIC dictionary takes a moment: call from a background thread.
    private val tokenizer by lazy { Tokenizer() }

    /** True when the lyrics are Japanese (kana present); Chinese lyrics share kanji but have no kana. */
    fun isJapanese(lines: List<String>): Boolean = lines.any(::containsKana)

    /** Reading of [line] in [mode], or null when there is nothing to add (no Japanese, or same text). */
    fun reading(line: String, mode: ReadingMode): String? {
        if (mode == ReadingMode.OFF || line.none { it.isKanji() || it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' }) return null
        val out = StringBuilder()
        var afterSokuon = false
        tokenizer.tokenize(line).forEach { token ->
            if (token.partOfSpeechLevel1 == SYMBOL) {
                if (token.surface.isBlank()) out.appendSpace() else out.append(token.surface)
                afterSokuon = false
                return@forEach
            }
            var text = token.render(mode)
            // Kuromoji splits 行った into 行っ + た: the っ belongs to the next sound (itta), and
            // auxiliaries (た, ない, ます...) are written together with their verb.
            if (afterSokuon && mode == ReadingMode.ROMAJI && text.firstOrNull()?.let { it !in "aeiou" } == true) {
                text = (if (text.startsWith("ch")) "t" else text.first().toString()) + text
            }
            if (!afterSokuon && token.partOfSpeechLevel1 != AUXILIARY) out.appendSpace()
            out.append(text)
            afterSokuon = token.kana().lastOrNull()?.let { it == 'っ' || it == 'ッ' } == true
        }
        val result = out.toString().trim().replace(Regex(" +"), " ")
        return result.takeIf { it.isNotEmpty() && it != line }
    }

    private fun Token.kana(): String = reading.takeIf { it != "*" && containsKana(it) } ?: surface

    private fun Token.render(mode: ReadingMode): String {
        val kana = kana()
        return when (mode) {
            ReadingMode.ROMAJI -> particleRomaji() ?: kanaToRomaji(kana)
            ReadingMode.HIRAGANA -> katakanaToHiragana(kana)
            ReadingMode.KATAKANA -> hiraganaToKatakana(kana)
            ReadingMode.OFF -> ""
        }
    }

    /** Particles are written by sound: は -> wa, へ -> e, を -> o (also in greetings like こんにちは). */
    private fun Token.particleRomaji(): String? = GREETINGS[surface] ?: if (partOfSpeechLevel1 != PARTICLE) null else when (surface) {
        "は" -> "wa"
        "へ" -> "e"
        "を" -> "o"
        else -> null
    }

    private fun StringBuilder.appendSpace() {
        if (isNotEmpty() && last() != ' ') append(' ')
    }

    private fun Char.isKanji() = this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF' || this == '々'

    private companion object {
        const val SYMBOL = "記号"
        const val PARTICLE = "助詞"
        const val AUXILIARY = "助動詞"
        val GREETINGS = mapOf("こんにちは" to "konnichiwa", "こんばんは" to "konbanwa")
    }
}
