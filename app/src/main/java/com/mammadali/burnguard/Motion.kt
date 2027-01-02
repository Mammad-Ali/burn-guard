package com.mammadali.burnguard

import kotlin.math.max
import kotlin.math.min

// finds what keeps moving, like a video. one scroll is not enough
class Motion {
    private val past = ArrayDeque<BooleanArray>()

    // before that nobody knows what moves
    val ready get() = past.size >= 3

    fun reset() = past.clear()

    // moved is how much of each cell changed since the last picture
    fun add(moved: FloatArray) {
        if (past.isNotEmpty() && past.last().size != moved.size) past.clear()
        past.addLast(BooleanArray(moved.size) { moved[it] >= 0.12f })
        if (past.size > 3) past.removeFirst()
    }

    fun moving(): BooleanArray {
        val size = past.lastOrNull()?.size ?: 0
        return BooleanArray(size) { i -> past.count { it[i] } >= 2 }
    }
}

// 1 where the mask works. a moving part is cut out as a clean rectangle with a little room
// around it, a video with a quiet corner should not get a piece of mask in it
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
        if (group.count { moving[it] } < 4) continue
        val left = max(0, group.minOf { it % cols })
        val right = min(cols - 1, group.maxOf { it % cols })
        for (y in group.minOf { it / cols }..group.maxOf { it / cols }) map.cells.fill(0f, y * cols + left, y * cols + right + 1)
    }
    return map
}
