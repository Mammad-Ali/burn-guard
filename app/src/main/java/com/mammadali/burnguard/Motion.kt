package com.mammadali.burnguard

// finds what keeps moving, like a video. one scroll is not enough
class Motion {
    private val past = ArrayDeque<BooleanArray>()

    // before that nobody knows what moves
    val ready get() = past.size >= 3

    fun reset() = past.clear()

    // moved is how much of each cell changed since the last picture
    fun add(moved: FloatArray) {
        if (past.isNotEmpty() && past.last().size != moved.size) past.clear()
        past.addLast(BooleanArray(moved.size) { moved[it] >= 0.3f })
        if (past.size > 5) past.removeFirst()
    }

    fun moving(): BooleanArray {
        val size = past.lastOrNull()?.size ?: 0
        return BooleanArray(size) { i -> past.count { it[i] } >= 2 }
    }
}

// 1 where the mask works. a moving part is cut out as a clean rectangle, a video with a
// quiet corner should not get a piece of mask in it
fun maskAround(moving: BooleanArray, cols: Int, rows: Int): DimMap {
    val map = DimMap(cols, rows, FloatArray(cols * rows) { 1f })
    // parts of one video can look apart, so join what is one cell away
    val near = BooleanArray(moving.size) { i ->
        val x = i % cols
        val y = i / cols
        (-1..1).any { dy ->
            (-1..1).any { dx -> x + dx in 0 until cols && y + dy in 0 until rows && moving[(y + dy) * cols + x + dx] }
        }
    }
    for (group in groups(near, cols, rows)) {
        // a blinking cursor or a small timer is not worth a hole
        val parts = group.filter { moving[it] }
        if (parts.size < 4) continue
        val left = parts.minOf { it % cols }
        val right = parts.maxOf { it % cols }
        for (y in parts.minOf { it / cols }..parts.maxOf { it / cols }) map.cells.fill(0f, y * cols + left, y * cols + right + 1)
    }
    // a dark or quiet side of a video looks still for a while. when a third of a row moves,
    // the video most likely has the whole width
    for (y in 0 until rows) {
        val row = y * cols until (y + 1) * cols
        if (row.count { map.cells[it] == 0f } >= cols / 3f) row.forEach { map.cells[it] = 0f }
    }
    return map
}
