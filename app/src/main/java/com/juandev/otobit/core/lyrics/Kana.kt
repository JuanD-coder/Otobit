package com.juandev.otobit.core.lyrics

/** Katakana -> hiragana; anything else (kanji, ー, latin) is kept. */
fun katakanaToHiragana(text: String): String = buildString(text.length) {
    text.forEach { c -> append(if (c in 'ァ'..'ヶ') c - 0x60 else c) }
}

/** Hiragana -> katakana; anything else is kept. */
fun hiraganaToKatakana(text: String): String = buildString(text.length) {
    text.forEach { c -> append(if (c in 'ぁ'..'ゖ') c + 0x60 else c) }
}

fun containsKana(text: String): Boolean = text.any { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' }

private val DIGRAPHS = mapOf(
    "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo", "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
    "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho", "しぇ" to "she", "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo", "じぇ" to "je",
    "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho", "ちぇ" to "che", "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
    "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo", "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
    "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo", "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
    "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo", "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
    // Sounds written with small vowels, mostly in loanwords.
    "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo", "てぃ" to "ti", "でぃ" to "di", "とぅ" to "tu", "どぅ" to "du",
    "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo", "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo", "つぁ" to "tsa",
)

private val MONOGRAPHS = mapOf(
    'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
    'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko", 'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
    'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so", 'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
    'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to", 'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
    'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
    'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho", 'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
    'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
    'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo", 'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
    'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro", 'わ' to "wa", 'ゐ' to "i", 'ゑ' to "e", 'を' to "o", 'ん' to "n",
    'ゔ' to "vu", 'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o", 'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ゎ' to "wa",
)

/**
 * Kana -> Hepburn romaji, as lyric sites write it: long vowels marked with ー repeat the vowel
 * (カーテン -> kaaten), っ doubles the next consonant (っち -> tchi). Non-kana characters are kept.
 */
fun kanaToRomaji(kana: String): String {
    val text = katakanaToHiragana(kana)
    val out = StringBuilder()
    var i = 0
    var doubleNext = false
    while (i < text.length) {
        val c = text[i]
        val syllable = when {
            i + 1 < text.length && DIGRAPHS.containsKey(text.substring(i, i + 2)) -> DIGRAPHS.getValue(text.substring(i, i + 2)).also { i++ }
            c == 'っ' -> { doubleNext = true; i++; continue }
            c == 'ー' -> out.lastOrNull { it in "aeiou" }?.toString().orEmpty()
            else -> MONOGRAPHS[c] ?: c.toString()
        }
        if (doubleNext && syllable.isNotEmpty() && syllable[0] !in "aeiou") {
            out.append(if (syllable.startsWith("ch")) 't' else syllable[0])
        }
        doubleNext = false
        out.append(syllable)
        i++
    }
    return out.toString()
}
