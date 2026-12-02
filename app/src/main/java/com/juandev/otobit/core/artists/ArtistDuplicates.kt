package com.juandev.otobit.core.artists

import java.text.Normalizer
import java.util.Locale

/** One spelling of an artist and how many songs show it. */
data class ArtistVariant(val name: String, val songs: Int)

/**
 * Artist spellings that are very likely one artist. [keep] is the suggested name. Variants that are [isSafe] are a
 * strong match (safe to preselect); the others are only suggestions (one character off, or a credit glued together).
 */
data class DuplicateGroup(val variants: List<ArtistVariant>, val keep: String) {
    val keepKey: String get() = artistDuplicateKey(keep)
    val strong: Boolean get() = variants.all { isSafe(it.name) }
    /** [name] is [keep] spelled another way; a credit ("Ann, Tom") only when its words are the same too, unlike "AnnTom". */
    fun isSafe(name: String): Boolean = artistDuplicateKey(name) == keepKey &&
        (listOf(name, keep).none(COLLAB::containsMatchIn) || artistWords(name) == artistWords(keep))
    /** Stable across recomputation while the group's variants stay the same. */
    val id: String get() = variants.map { it.name }.sorted().joinToString("\u0000")
}

private val COLLAB = Regex("""[,;/&+]|\b(and|feat|ft|featuring|with|vs|x)\b""", RegexOption.IGNORE_CASE)

/**
 * Comparison key of an artist name: NFKC, case, diacritics of Latin letters, whitespace (zero-width and NBSP too),
 * punctuation and symbols are ignored, "&" reads as "and", a leading "the" is dropped. Kana/kanji/hangul only get
 * the normalization (their readings are not guessed). Blank when nothing is left.
 */
fun artistDuplicateKey(name: String): String = artistWords(name).joinToString("")

private fun artistWords(name: String): List<String> {
    val nfd = Normalizer.normalize(Normalizer.normalize(name, Normalizer.Form.NFKC), Normalizer.Form.NFD)
        .lowercase(Locale.ROOT).replace("&", " and ")
    val tokens = mutableListOf<StringBuilder>()
    var open = false
    var prev = ' '
    for (c in nfd) {
        val mark = Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }
        when {
            mark && prev.code < 0x250 -> Unit // an accent on a Latin letter
            c.isLetterOrDigit() || mark -> { if (!open) tokens += StringBuilder(); tokens.last().append(c); open = true; prev = c }
            else -> { open = false; prev = ' ' }
        }
    }
    if (tokens.size > 1 && tokens[0].toString() == "the") tokens.removeAt(0)
    return tokens.map { it.toString() }
}

private fun isLatin(key: String) = key.all { it.code < 0x250 || it.code in 0x1E00..0x1EFF }

/** True when [a] and [b] differ by exactly one inserted, removed or changed character that is not a digit. */
private fun oneLetterApart(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1 || a == b) return false
    val (s, l) = if (a.length <= b.length) a to b else b to a
    var i = 0
    while (i < s.length && s[i] == l[i]) i++
    val skip = if (s.length == l.length) 1 else 0
    if (s.substring(i + skip) != l.substring(i + 1)) return false
    return !l[i].isDigit() && !(skip == 1 && s[i].isDigit())
}

private fun isUnknown(name: String, key: String) = name.isBlank() || key.isEmpty() || key == "unknown"

/** Lower is cleaner: stray spaces, odd characters and all-caps/all-lower spellings cost points. */
private fun messiness(name: String): Int {
    var m = 0
    if (name != name.trim() || "  " in name) m += 2
    m += name.count { !(it.isLetterOrDigit() || it == ' ' || it in "-.'&") }
    val letters = name.filter { it.isLetter() }
    if (letters.length > 1 && (letters == letters.uppercase() || letters == letters.lowercase()) && letters.any { it.isUpperCase() || it.isLowerCase() }) m += 1
    return m
}

/**
 * Groups the artist names of [counts] (name -> songs) that look like one artist. Strong matches: same key. Weak:
 * keys of at least [MIN_WEAK_LENGTH] Latin characters that are one non-digit character apart, never for credits
 * ("A feat. B", "A & B"). Near-linear: the weak pass buckets by deletion neighbourhood instead of comparing all pairs.
 */
fun findArtistDuplicates(counts: Map<String, Int>): List<DuplicateGroup> {
    val names = counts.keys.sorted()
    val keys = names.map { artistDuplicateKey(it) }
    val parent = IntArray(names.size) { it }
    fun find(x: Int): Int { var r = x; while (parent[r] != r) r = parent[r]; var c = x; while (parent[c] != r) { val n = parent[c]; parent[c] = r; c = n }; return r }
    fun union(a: Int, b: Int) { parent[find(a)] = find(b) }

    val live = names.indices.filter { !isUnknown(names[it], keys[it]) }
    val byKey = HashMap<String, Int>()
    for (i in live) byKey.getOrPut(keys[i]) { i }.let { if (it != i) union(it, i) }

    val buckets = HashMap<String, MutableList<Int>>()
    for (i in live) {
        val k = keys[i]
        if (k.length < MIN_WEAK_LENGTH || !isLatin(k) || COLLAB.containsMatchIn(names[i])) continue
        buckets.getOrPut(k) { mutableListOf() }.add(i)
        for (p in k.indices) buckets.getOrPut(k.removeRange(p, p + 1)) { mutableListOf() }.add(i)
    }
    for (members in buckets.values) {
        if (members.size < 2) continue
        for (a in members.indices) for (b in a + 1 until members.size) {
            if (keys[members[a]] != keys[members[b]] && oneLetterApart(keys[members[a]], keys[members[b]])) union(members[a], members[b])
        }
    }

    return live.groupBy { find(it) }.values.filter { it.size > 1 }.map { idx ->
        val variants = idx.map { ArtistVariant(names[it], counts.getValue(names[it])) }
            .sortedWith(compareByDescending<ArtistVariant> { it.songs }.thenBy { messiness(it.name) }.thenBy { it.name })
        DuplicateGroup(variants, variants.first().name)
    }.sortedWith(compareByDescending<DuplicateGroup> { it.variants.sumOf { v -> v.songs } }.thenBy { it.keep })
}

private const val MIN_WEAK_LENGTH = 5
