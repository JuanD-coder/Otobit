package com.juandev.otobit.presentation.screens.home

import com.juandev.otobit.domain.model.SongData
import kotlin.random.Random

/** A suggestion of Home; the first [MOSAIC_SIZE] songs are the covers it shows. */
data class HomeMix(val title: String, val subtitle: String, val songs: List<SongData>)

const val MIX_SIZE = 30
const val MOSAIC_SIZE = 8

/**
 * Up to [MIX_SIZE] songs taken in turns from [pools]. The order of a pool doesn't matter: it depends on [seed] alone, so a
 * play that reorders "most played" doesn't move the covers under the user's finger. Covers not shown yet come first.
 */
fun suggestMix(pools: List<List<SongData>>, seed: Long): List<SongData> {
    val mixed = pools.map { pool -> pool.map { Random(seed * 1_000_003 + it.id).nextInt() to it }.sortedBy { it.first }.map { it.second } }
    val turns = (0 until (mixed.maxOfOrNull { it.size } ?: 0)).flatMap { i -> mixed.mapNotNull { it.getOrNull(i) } }.distinctBy { it.id }
    val covers = HashSet<String>()
    val (fresh, rest) = turns.partition { song -> song.artworkImgUri?.let(covers::add) == true }
    return (fresh + rest).take(MIX_SIZE)
}
