package com.mammadali.burnguard

import kotlin.math.abs

// remembers how long every point of a small picture of the screen has stayed the same
class StillTracker(val width: Int, val height: Int) {
    private val seen = FloatArray(width * height)
    private val since = LongArray(width * height)
    private var empty = true

    fun reset() {
        empty = true
    }

    // settle is for the first picture after our own covers changed. small differences
    // are ours then, not the app's
    fun add(luma: FloatArray, now: Long, settle: Boolean = false) {
        val allowed = if (settle) SETTLE else SAME
        for (i in luma.indices) {
            if (empty || abs(luma[i] - seen[i]) > allowed) {
                since[i] = now
                seen[i] = luma[i]
            } else if (settle) {
                seen[i] = luma[i]
            }
        }
        empty = false
    }

    // a cell counts when a small part of it is bright and still, like a white icon over a video
    fun stillCells(cols: Int, rows: Int, now: Long, after: Long): BooleanArray {
        val still = IntArray(cols * rows)
        val all = IntArray(cols * rows)
        if (empty) return BooleanArray(cols * rows)
        for (y in 0 until height) {
            val row = y * rows / height * cols
            for (x in 0 until width) {
                val cell = row + x * cols / width
                val i = y * width + x
                all[cell]++
                if (seen[i] >= BRIGHT && now - since[i] >= after) still[cell]++
            }
        }
        return BooleanArray(cols * rows) { all[it] > 0 && still[it] >= all[it] * ENOUGH }
    }

    private companion object {
        const val SAME = 10f
        const val SETTLE = 32f
        const val BRIGHT = 140f
        const val ENOUGH = 0.05f
    }
}
