package com.mammadali.burnguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test
    fun `rules survive saving`() {
        val rules = Rules(Level.Strong, bars = true, mask = false, still = true, pauseFullScreen = false)
        assertEquals(rules, Rules.decode(rules.encode()))
        assertNull(Rules.decode("Strong,true"))
        assertNull(Rules.decode("Huge,true,true,true,true"))
        assertNull(Rules.decode(null))
    }

    @Test
    fun `every pixel rests equally`() {
        for (mask in listOf(Mask.Light, Mask.Strong)) {
            val times = (0 until mask.moves).flatMap { mask.at(it) }.groupingBy { it }.eachCount()
            assertEquals("$mask", 64, times.size)
            assertTrue("$mask", times.values.all { it == 1 })
        }
    }

    @Test
    fun `the mask never tints the screen`() {
        for (mask in listOf(Mask.Light, Mask.Strong)) for (step in 0 until mask.moves) {
            val dots = mask.at(step)
            assertEquals("$mask $step", dots.size / 2, dots.count { (it.x + it.y) % 2 == 0 })
        }
    }

    @Test
    fun `the mask has no lines and no clumps`() {
        for (mask in listOf(Mask.Light, Mask.Strong)) for (step in 0 until mask.moves) {
            val dots = mask.at(step)
            assertEquals(1, dots.groupBy { it.y }.values.map { it.size }.distinct().size)
            assertEquals(1, dots.groupBy { it.x }.values.map { it.size }.distinct().size)
            // every 4x4 block loses the same light, the screen reader counts on it
            val blocks = dots.groupBy { it.x / 4 to it.y / 4 }.values.map { it.size }
            assertEquals(listOf(dots.size / 4), blocks.distinct())
            assertEquals(4, blocks.size)
        }
    }

    // shows frames every ten seconds and returns what gets dimmed
    private fun dimmed(cols: Int, rows: Int, touched: Boolean, frames: Int = 15, frame: (Int, Int, Int) -> Float): List<Int> {
        val w = cols * 4
        val h = rows * 4
        val tracker = StillTracker(w, h)
        for (n in 0 until frames) tracker.add(FloatArray(w * h) { frame(n, it % w, it / w) }, n * 10_000L)
        val now = (frames - 1) * 10_000L
        val bright = tracker.stillCells(cols, rows, now, 120_000, 3)
        val steady = tracker.stillCells(cols, rows, now, 120_000, 3, onlyBright = false)
        val page = if (touched) null else tracker.stillCells(cols, rows, now, 120_000)
        return pickStill(bright, steady, page, cols, rows).dimmed()
    }

    // like a settings page: words on white that move with every scroll
    private fun text(n: Int, x: Int, y: Int) = if (x in 10..38 && (y + n * 5) % 13 < 4 && (x * 7 + (y + n * 5) / 13) % 3 > 0) 20f else 240f

    @Test
    fun `a white icon over a moving video is dimmed`() {
        for (touched in listOf(true, false)) {
            val cells = dimmed(18, 40, touched) { n, x, y ->
                if (x in 62..65 && y in 82..85) 250f else if (n % 2 == 0) 60f else 220f
            }
            assertEquals(setOf(15, 16), cells.map { it % 18 }.toSet())
            assertEquals(setOf(20, 21), cells.map { it / 18 }.toSet())
        }
    }

    @Test
    fun `a page with text in use is left alone`() {
        assertEquals(emptyList<Int>(), dimmed(18, 40, touched = true) { n, x, y -> text(n, x, y) })
    }

    @Test
    fun `one scroll does not make smudges`() {
        assertEquals(emptyList<Int>(), dimmed(18, 40, touched = true) { n, x, y -> text(if (n < 14) 0 else 1, x, y) })
    }

    @Test
    fun `a fixed bar is dimmed while the page moves`() {
        // white bar with dark icons on the two lowest rows
        val cells = dimmed(18, 40, touched = true) { n, x, y ->
            if (y >= 152) (if (x % 18 in 7..10 && y in 154..157) 30f else 245f) else text(n, x, y)
        }
        assertEquals((38 * 18 until 40 * 18).toList(), cells)
    }

    @Test
    fun `on a dark bar only the icons are dimmed`() {
        val cells = dimmed(18, 40, touched = true) { n, x, y ->
            if (y >= 152) (if (x in 8..11 && y in 152..155) 240f else 10f) else if (n % 2 == 0) 60f else 220f
        }
        assertEquals(listOf(38 * 18 + 2), cells)
    }

    @Test
    fun `dark or changed places are left alone`() {
        val tracker = StillTracker(10, 10)
        tracker.add(FloatArray(100) { 40f }, 0)
        tracker.add(FloatArray(100) { 40f }, 200_000)
        assertTrue(tracker.stillCells(2, 2, 200_000, 120_000).none { it > 0f })

        tracker.add(FloatArray(100) { 200f }, 210_000)
        tracker.add(FloatArray(100) { 200f }, 400_000)
        assertTrue(tracker.stillCells(2, 2, 400_000, 120_000).all { it == 1f })
        tracker.add(FloatArray(100) { 230f }, 410_000)
        assertTrue(tracker.stillCells(2, 2, 410_000, 120_000).none { it > 0f })
    }

    private fun FloatArray.dimmed() = indices.filter { this[it] > 0f }

    @Test
    fun `a page nobody touches rests evenly`() {
        // a dark picture on rows 4 and 5 still belongs to the page
        val page = FloatArray(200) { if (it / 10 in 4..5) 0f else 1f }
        assertTrue(pickStill(FloatArray(200), FloatArray(200), page, 10, 20).all { it == PAGE_DIM })
    }

    @Test
    fun `a video above a still page stays bright`() {
        val page = FloatArray(200) { if (it / 10 < 7) 0f else 1f }
        assertEquals((70 until 200).toList(), pickStill(FloatArray(200), FloatArray(200), page, 10, 20).dimmed())
    }

    @Test
    fun `our own cover does not count as a change`() {
        val tracker = StillTracker(10, 10)
        tracker.add(FloatArray(100) { 200f }, 0)
        tracker.add(FloatArray(100) { 218f }, 130_000, settle = true)
        assertTrue(tracker.stillCells(1, 1, 130_000, 120_000)[0] == 1f)
        tracker.add(FloatArray(100) { 216f }, 140_000)
        assertTrue(tracker.stillCells(1, 1, 140_000, 120_000)[0] == 1f)
    }

    @Test
    fun `the dim map is smooth between cells`() {
        val map = DimMap(2, 1, floatArrayOf(0f, 1f))
        assertEquals(0f, map.at(0f, 0.5f), 0.001f)
        assertEquals(0.5f, map.at(0.5f, 0.5f), 0.001f)
        assertEquals(1f, map.at(1f, 0.5f), 0.001f)
        assertEquals(0.5f, DimMap(2, 1).mix(map, 0.5f).cells[1], 0.001f)
    }

    @Test
    fun `the fade starts dark and ends at nothing`() {
        assertEquals(1f, fadeAt(0f), 0.001f)
        assertEquals(0.8f, fadeAt(1f), 0.001f)
        assertEquals(0f, fadeAt(FADE_END), 0.001f)
        val steps = (0..18).map { fadeAt(it / 10f) }
        assertEquals(steps.sortedDescending(), steps)
    }

    @Test
    fun `saved light adds up`() {
        val screen = Area(0, 0, 100, 200)
        assertEquals(0f, savedShare(screen, emptyList(), 0f, Mask.None, null), 0.001f)
        assertEquals(0.25f, savedShare(screen, emptyList(), 0f, Mask.Strong, null), 0.001f)
        val bar = savedShare(screen, listOf(Area(0, 0, 100, 10)), 0.5f, Mask.None, null)
        assertTrue(bar in 0.03f..0.05f)
    }

    @Test
    fun `days survive saving`() {
        val day = mapOf("com.a" to Saved(60f, 15f), "com.b" to Saved(40f, 0f))
        assertEquals(day, decodeDay(day.encode()))
        assertEquals(15f, day.total().percent, 0.001f)
        assertTrue(decodeDay(null).isEmpty())
        assertFalse(decodeDay("com.a=1:1;broken").containsKey("broken"))
    }
}
