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

    // how much of each cell is still, from 0 to 1. with outlived, only what stayed while the
    // rest of the screen changed that many times
    fun stillCells(
        cols: Int, rows: Int, now: Long, after: Long, outlived: Int = 0, onlyBright: Boolean = true,
    ): FloatArray {
        val still = IntArray(cols * rows)
        val all = IntArray(cols * rows)
        if (empty) return FloatArray(cols * rows)
        for (y in 0 until height) {
            val row = y * rows / height * cols
            for (x in 0 until width) {
                val cell = row + x * cols / width
                val i = y * width + x
                all[cell]++
                if (onlyBright && seen[i] < BRIGHT) continue
                if (now - since[i] >= after && changes - changesThen[i] >= outlived) still[cell]++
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
const val PAGE_DIM = 0.7f

// chooses what to dim, from 0 to 1. dimming every still cell looks patchy, because the white
// between moving words is still too. so it goes by things people see as one: an icon, a bar, a page.
// bright and steady are what outlived the changes, steady counts dark points too.
// page is everything still, or null while somebody is using the app
fun pickStill(bright: FloatArray, steady: FloatArray, page: FloatArray?, cols: Int, rows: Int): FloatArray {
    val out = FloatArray(bright.size)
    fun row(cells: FloatArray, y: Int) = cells.copyOfRange(y * cols, (y + 1) * cols)

    // an icon or a logo is small and lies on something that moves. when still points are
    // all over the screen, it is a page with text
    if (bright.count { it >= SOME } <= bright.size / 4) {
        val candidate = BooleanArray(bright.size) { bright[it] >= SOME && steady[it] <= 0.75f }
        for (group in groups(candidate, cols, rows)) {
            val w = group.maxOf { it % cols } - group.minOf { it % cols } + 1
            val h = group.maxOf { it / cols } - group.minOf { it / cols } + 1
            if (w <= 4 && h <= 4) group.forEach { out[it] = 1f }
        }
    }

    // a fixed bar at the edge of the app never changes over its whole width. a bright bar is
    // dimmed as one, on a dark bar only the icons
    val edge = ceil(rows * 0.12f).toInt()
    for (y in 0 until rows) {
        if ((y in edge until rows - edge) || row(steady, y).average() < 0.97) continue
        val whole = row(bright, y).average() >= 0.3
        for (i in y * cols until (y + 1) * cols) if (whole || bright[i] >= SOME) out[i] = 1f
    }

    if (page != null) {
        // nobody scrolls, so a still page can rest as a whole. small dark gaps belong to it
        val rests = BooleanArray(rows) { y -> row(page, y).count { it >= SOME } >= cols * 0.6f }
        rests.indices.filter { rests[it] }.zipWithNext()
            .forEach { (a, b) -> if (b - a <= 3) for (y in a..b) rests[y] = true }
        for (y in 0 until rows) if (rests[y]) out.fill(PAGE_DIM, y * cols, (y + 1) * cols)
    }
    return out
}

// cells that touch each other
private fun groups(cells: BooleanArray, cols: Int, rows: Int): List<List<Int>> {
    val left = cells.copyOf()
    return cells.indices.mapNotNull { start ->
        if (!left[start]) return@mapNotNull null
        val group = mutableListOf(start)
        left[start] = false
        var next = 0
        while (next < group.size) {
            val x = group[next] % cols
            val y = group[next] / cols
            next++
            for ((nx, ny) in listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1)) {
                if (nx !in 0 until cols || ny !in 0 until rows || !left[ny * cols + nx]) continue
                left[ny * cols + nx] = false
                group += ny * cols + nx
            }
        }
        group
    }
}
