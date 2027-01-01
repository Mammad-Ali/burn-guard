package com.mammadali.burnguard

import kotlin.math.abs
import kotlin.math.ceil

// remembers how long every point of a small picture of the screen has stayed the same
class StillTracker(val width: Int, val height: Int) {
    private val seen = FloatArray(width * height)
    private val since = LongArray(width * height)
    private val changesThen = IntArray(width * height)
    // how often a good part of the screen changed, by a scroll or by a video
    private var changes = 0
    private var empty = true

    fun reset() {
        empty = true
    }

    // settle is for the first picture after our own covers changed. small differences
    // are ours then, not the app's
    fun add(luma: FloatArray, now: Long, settle: Boolean = false) {
        val allowed = if (settle) SETTLE else SAME
        fun moved(i: Int) = empty || abs(luma[i] - seen[i]) > allowed
        if (luma.indices.count { moved(it) } > luma.size * MANY) changes++
        for (i in luma.indices) {
            if (moved(i)) {
                since[i] = now
                seen[i] = luma[i]
                changesThen[i] = changes
            } else if (settle) {
                seen[i] = luma[i]
            }
        }
        empty = false
    }

    // how much of each cell is bright and still, from 0 to 1. with outlived, only what stayed
    // while the rest of the screen changed that many times
    fun stillCells(cols: Int, rows: Int, now: Long, after: Long, outlived: Int = 0): FloatArray {
        val still = IntArray(cols * rows)
        val all = IntArray(cols * rows)
        if (empty) return FloatArray(cols * rows)
        for (y in 0 until height) {
            val row = y * rows / height * cols
            for (x in 0 until width) {
                val cell = row + x * cols / width
                val i = y * width + x
                all[cell]++
                if (seen[i] >= BRIGHT && now - since[i] >= after && changes - changesThen[i] >= outlived) still[cell]++
            }
        }
        return FloatArray(cols * rows) { if (all[it] == 0) 0f else still[it].toFloat() / all[it] }
    }

    private companion object {
        const val SAME = 10f
        const val SETTLE = 32f
        const val BRIGHT = 140f
        const val MANY = 0.08f
    }
}

private const val SOME = 0.05f
private const val FULL = 0.85f
const val PAGE_DIM = 0.7f

// chooses what to dim, from 0 to 1. dimming every still cell looks patchy after a scroll,
// so it goes by things people see as one: an icon, a bar, a page.
// stuck is what stayed while the rest changed, page is everything still, or null while
// somebody is using the app
fun pickStill(stuck: FloatArray, page: FloatArray?, cols: Int, rows: Int): FloatArray {
    val out = FloatArray(stuck.size)
    fun at(x: Int, y: Int) = if (x in 0 until cols && y in 0 until rows) stuck[y * cols + x] else 0f
    fun fillRow(y: Int, dim: Float) = out.fill(dim, y * cols, (y + 1) * cols)
    fun bright(cells: FloatArray, y: Int) = (0 until cols).count { cells[y * cols + it] >= SOME } / cols.toFloat()

    // an icon or a logo: partly still, and not on a plain still background
    for (y in 0 until rows) for (x in 0 until cols) {
        val plainNear = listOf(at(x - 1, y), at(x + 1, y), at(x, y - 1), at(x, y + 1)).any { it >= FULL }
        if (at(x, y) in SOME..FULL && !plainNear) out[y * cols + x] = 1f
    }

    // fixed bars at the edges of the app
    val edge = ceil(rows * 0.12f).toInt()
    for (y in 0 until rows) if ((y < edge || y >= rows - edge) && bright(stuck, y) >= FULL) fillRow(y, 1f)

    if (page != null) {
        // nobody scrolls, so a still page can rest as a whole. small dark gaps belong to it
        val rests = BooleanArray(rows) { bright(page, it) >= 0.6f }
        rests.indices.filter { rests[it] }.zipWithNext()
            .forEach { (a, b) -> if (b - a <= 3) for (y in a..b) rests[y] = true }
        for (y in 0 until rows) if (rests[y]) fillRow(y, PAGE_DIM)
    }
    return out
}
