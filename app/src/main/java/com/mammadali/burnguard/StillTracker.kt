package com.mammadali.burnguard

import kotlin.math.abs
import kotlin.math.ceil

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

    // how much of each cell is bright and still, from 0 to 1
    fun stillCells(cols: Int, rows: Int, now: Long, after: Long): FloatArray {
        val still = IntArray(cols * rows)
        val all = IntArray(cols * rows)
        if (empty) return FloatArray(cols * rows)
        for (y in 0 until height) {
            val row = y * rows / height * cols
            for (x in 0 until width) {
                val cell = row + x * cols / width
                val i = y * width + x
                all[cell]++
                if (seen[i] >= BRIGHT && now - since[i] >= after) still[cell]++
            }
        }
        return FloatArray(cols * rows) { if (all[it] == 0) 0f else still[it].toFloat() / all[it] }
    }

    private companion object {
        const val SAME = 10f
        const val SETTLE = 32f
        const val BRIGHT = 140f
    }
}

private const val SOME = 0.05f
private const val FULL = 0.85f
const val PAGE_DIM = 0.7f

// chooses what to dim, from 0 to 1. dimming every still cell looks patchy after a scroll,
// so it goes by things people see as one: an icon, a bar, a page
fun pickStill(cells: FloatArray, cols: Int, rows: Int, untouched: Boolean): FloatArray {
    val out = FloatArray(cells.size)
    fun at(x: Int, y: Int) = if (x in 0 until cols && y in 0 until rows) cells[y * cols + x] else 0f
    fun fillRow(y: Int, dim: Float) = out.fill(dim, y * cols, (y + 1) * cols)
    val bright = List(rows) { y -> (0 until cols).count { at(it, y) >= SOME } / cols.toFloat() }

    // an icon or a logo: partly still, and not on a plain still background
    for (y in 0 until rows) for (x in 0 until cols) {
        val plainNear = listOf(at(x - 1, y), at(x + 1, y), at(x, y - 1), at(x, y + 1)).any { it >= FULL }
        if (at(x, y) in SOME..FULL && !plainNear) out[y * cols + x] = 1f
    }

    if (untouched) {
        // nobody scrolls, so a still page can rest as a whole. small dark gaps belong to it
        val page = BooleanArray(rows) { bright[it] >= 0.6f }
        val on = page.indices.filter { page[it] }
        on.zipWithNext().forEach { (a, b) -> if (b - a <= 3) for (y in a..b) page[y] = true }
        for (y in 0 until rows) if (page[y]) fillRow(y, PAGE_DIM)
    } else {
        // somebody is using the app, so only the fixed bars at its edges
        val edge = ceil(rows * 0.12f).toInt()
        for (y in 0 until rows) if ((y < edge || y >= rows - edge) && bright[y] >= FULL) fillRow(y, 1f)
    }
    return out
}
