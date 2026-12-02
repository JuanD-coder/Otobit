package com.juandev.otobit.presentation

import com.juandev.otobit.presentation.ui.components.collageTiles
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TiltedCollageTest {
    @Test fun tiles_coverTheWholeFrame_whateverItsShape() {
        for ((w, h) in listOf(1080f to 1000f, 300f to 300f, 400f to 1200f)) {
            val tiles = collageTiles(w, h, pitch = 160f, arts = 5)
            for (x in 0..10) for (y in 0..10) {
                val near = tiles.minOf { hypot(it.x - w * x / 10, it.y - h * y / 10) }
                assertTrue("$w x $h at $x,$y: $near", near <= 160f * sqrt(0.5f) + 0.5f)
            }
        }
    }

    @Test fun theFirstSongIsInTheMiddle() {
        val middle = collageTiles(500f, 500f, 200f, arts = 4).minBy { hypot(it.x - 250f, it.y - 250f) }
        assertEquals(0, middle.art)
        assertEquals(250f, middle.x, 0.01f)
    }

    @Test fun twoTilesSideBySide_areNeverTheSameSong() {
        for (arts in 2..9) {
            val tiles = collageTiles(900f, 900f, 180f, arts)
            assertEquals((0 until arts).toSet(), tiles.map { it.art }.toSet())
            for (a in tiles) for (b in tiles) if (abs(hypot(a.x - b.x, a.y - b.y) - 180f) < 1f) assertTrue("$arts", a.art != b.art)
        }
    }

    @Test fun nothingToDraw_givesNoTiles() {
        assertTrue(collageTiles(100f, 100f, 50f, arts = 0).isEmpty())
        assertTrue(collageTiles(0f, 100f, 0f, arts = 3).isEmpty())
        assertTrue(collageTiles(300f, 300f, 120f, arts = 1).all { it.art == 0 })
    }
}
