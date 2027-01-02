package com.mammadali.burnguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test
    fun `rules survive saving`() {
        val zones = listOf(Zone(0.1f, 0.2f, 0.5f, 0.35f), Zone(0f, 0f, 1f, 0.25f, wide = true))
        val rules = Rules(
            Level.Strong, bars = true, mask = false, still = true, pauseFullScreen = false,
            maskMode = MaskMode.Area, maskZones = zones, stillMode = StillMode.Both, stillZones = zones.take(1),
            stillWait = 30, stillDim = 0.4f, restPages = false,
        )
        assertEquals(rules, Rules.decode(rules.encode()))
        assertEquals(Rules(), Rules.decode(Rules().encode()))
        assertNull(Rules.decode("Strong,true"))
        assertNull(Rules.decode("2|Strong|true"))
        assertNull(Rules.decode("Huge,true,true,true,true"))
        assertNull(Rules.decode(null))
    }

    @Test
    fun `rules from version 1_0 still work`() {
        assertEquals(Rules(Level.Strong, mask = false), Rules.decode("Strong,true,false,true,true"))
    }

    @Test
    fun `zones cover their cells and only in their direction`() {
        val map = coverOf(listOf(Zone(0f, 0f, 0.5f, 0.25f)), 4, 4, wide = false)
        assertEquals(listOf(0, 1), map.cells.dimmed())
        assertEquals(0.5f, coverOf(listOf(Zone(0f, 0f, 0.125f, 0.25f)), 4, 4, wide = false).cells[0], 0.001f)
        assertTrue(coverOf(listOf(Zone(0f, 0f, 0.5f, 0.25f)), 4, 4, wide = true).isEmpty)
        assertNull(Zone.decode("0.5,0,0.2,1,0"))
        assertNull(Zone.decode("0,0,2,1,0"))
    }

    @Test
    fun `the smart mask leaves a video alone`() {
        // a video on rows 2 to 6 with a quiet corner, one scroll of everything below
        val motion = Motion()
        fun video(i: Int) = i / 10 in 2..6 && !(i % 10 < 2 && i / 10 == 2)
        motion.add(FloatArray(200) { 1f })
        assertFalse(motion.ready)
        motion.add(FloatArray(200) { if (video(it)) 0.8f else 0f })
        motion.add(FloatArray(200) { if (video(it)) 0.8f else 0f })
        assertTrue(motion.ready)
        val map = maskAround(motion.moving(), 10, 20)
        for (i in 0 until 200) assertEquals("cell $i", if (i / 10 in 2..6) 0f else 1f, map.cells[i], 0f)
    }

    @Test
    fun `a video with a quiet side is still one video`() {
        val moving = BooleanArray(200) { it / 10 in 4..8 && it % 10 in listOf(1, 2, 5, 6) }
        val map = maskAround(moving, 10, 20)
        for (i in 0 until 200) assertEquals("cell $i", if (i / 10 in 4..8) 0f else 1f, map.cells[i], 0f)
        // a small picture in picture keeps its size
        val small = maskAround(BooleanArray(200) { it / 10 in 4..6 && it % 10 in 8..9 }, 10, 20)
        assertEquals(6, small.cells.count { it == 0f })
    }

    @Test
    fun `the smart mask covers a still page and ignores small things`() {
        val motion = Motion()
        repeat(3) { motion.add(FloatArray(200) { i -> if (i == 55 || i == 56) 1f else 0f }) }
        assertTrue(maskAround(motion.moving(), 10, 20).cells.all { it == 1f })
    }

    @Test
    fun `one scroll is not motion`() {
        val motion = Motion()
        repeat(2) { motion.add(FloatArray(200)) }
        motion.add(FloatArray(200) { 1f })
        assertTrue(motion.moving().none { it })
    }

    @Test
    fun `known places are learned and forgotten`() {
        val known = Known()
        known.learn(setOf(3, 4))
        assertTrue(known.cells.isEmpty())
        known.learn(setOf(3))
        assertEquals(setOf(3), Known.decode(known.encode()).cells)
        repeat(2) { known.learn(emptySet()) }
        assertTrue(Known.decode(known.encode()).cells.isEmpty())
    }

    @Test
    fun `an icon is dimmed in its own shape`() {
        val tracker = StillTracker(72, 160)
        fun icon(i: Int) = i % 72 in 60..65 && i / 72 in 81..84
        for (n in 0 until 15) tracker.add(
            FloatArray(72 * 160) { if (icon(it)) 255f else if (n % 2 == 0) 60f else 190f }, n * 10_000L,
        )
        val wanted = FloatArray(18 * 40).also { it[20 * 18 + 15] = 0.8f }
        val shape = tracker.shapeOf(wanted, 18, 40, 140_000, 120_000, 3)
        for (i in shape.indices) {
            val edge = i % 72 in 59..66 && i / 72 in 80..85
            assertEquals("point $i", if (icon(i)) 0.8f else if (edge) 0.4f else 0f, shape[i], 0f)
        }
    }

    @Test
    fun `softening is what a stretched picture does`() {
        val soft = DimMap(3, 1, floatArrayOf(0f, 0.8f, 0f)).softened()
        assertEquals(0.1f, soft[0], 0.001f)
        assertEquals(0.6f, soft[1], 0.001f)
        // the same in both directions
        assertEquals(0.5f, DimMap(3, 3, FloatArray(9) { 0.5f }).softened()[4], 0.001f)
    }

    @Test
    fun `white things get darker than grey ones`() {
        fun icon(luma: Float): Float {
            val tracker = StillTracker(72, 160)
            for (n in 0 until 15) tracker.add(
                FloatArray(72 * 160) { if (it % 72 in 60..63 && it / 72 in 80..83) luma else if (n % 2 == 0) 20f else 110f },
                n * 10_000L,
            )
            val bright = tracker.stillCells(18, 40, 140_000, 120_000, 3)
            val steady = tracker.stillCells(18, 40, 140_000, 120_000, 3, onlyBright = false)
            // the cell is full of icon, so let it count as an icon
            return pickStill(bright, FloatArray(steady.size) { steady[it] * 0.7f }, null, 18, 40, tracker.glow(18, 40, 140_000, 120_000)).icons.max()
        }
        assertEquals(1f, icon(255f), 0.01f)
        assertTrue(icon(160f) in 0.55f..0.7f)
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
        return pickStill(bright, steady, page, cols, rows).all.dimmed()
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
        assertTrue(pickStill(FloatArray(200), FloatArray(200), page, 10, 20).let { it.pageRests && it.dims.distinct().size == 1 })
    }

    @Test
    fun `a video above a still page stays bright`() {
        val page = FloatArray(200) { if (it / 10 < 7) 0f else 1f }
        assertEquals((70 until 200).toList(), pickStill(FloatArray(200), FloatArray(200), page, 10, 20).dims.dimmed())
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
        assertEquals(0f, savedShare(screen, emptyList(), 0f, 0f, null), 0.001f)
        assertEquals(0.25f, savedShare(screen, emptyList(), 0f, 0.25f, null), 0.001f)
        val bar = savedShare(screen, listOf(Area(0, 0, 100, 10)), 0.5f, 0f, null)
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
