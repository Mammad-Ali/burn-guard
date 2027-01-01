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

    @Test
    fun `a white icon over a moving video is still`() {
        val tracker = StillTracker(40, 40)
        fun frame(video: Float) = FloatArray(1600) { i ->
            val x = i % 40
            val y = i / 40
            if (x in 31..34 && y in 31..34) 250f else video
        }
        for (i in 0..12) tracker.add(frame(if (i % 2 == 0) 60f else 220f), i * 10_000L)
        val cells = tracker.stillCells(4, 4, 120_000, 120_000)
        assertTrue(cells[15])
        assertEquals(1, cells.count { it })
    }

    @Test
    fun `dark or changed places are left alone`() {
        val tracker = StillTracker(10, 10)
        tracker.add(FloatArray(100) { 40f }, 0)
        tracker.add(FloatArray(100) { 40f }, 200_000)
        assertTrue(tracker.stillCells(2, 2, 200_000, 120_000).none { it })

        tracker.add(FloatArray(100) { 200f }, 210_000)
        tracker.add(FloatArray(100) { 200f }, 400_000)
        assertTrue(tracker.stillCells(2, 2, 400_000, 120_000).all { it })
        tracker.add(FloatArray(100) { 230f }, 410_000)
        assertTrue(tracker.stillCells(2, 2, 410_000, 120_000).none { it })
    }

    @Test
    fun `our own cover does not count as a change`() {
        val tracker = StillTracker(10, 10)
        tracker.add(FloatArray(100) { 200f }, 0)
        tracker.add(FloatArray(100) { 218f }, 130_000, settle = true)
        assertTrue(tracker.stillCells(1, 1, 130_000, 120_000)[0])
        tracker.add(FloatArray(100) { 216f }, 140_000)
        assertTrue(tracker.stillCells(1, 1, 140_000, 120_000)[0])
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
