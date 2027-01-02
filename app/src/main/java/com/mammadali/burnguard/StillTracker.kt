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
    private val movedNow = BooleanArray(width * height)

    fun reset() {
        empty = true
    }

    // settle is for the first picture after our own covers changed. small differences
    // are ours then, not the app's
    fun add(luma: FloatArray, now: Long, settle: Boolean = false) {
        val allowed = if (settle) SETTLE else SAME
        for (i in luma.indices) movedNow[i] = empty || abs(luma[i] - seen[i]) > allowed
        if (movedNow.count { it } > luma.size * MANY) changes++
        for (i in luma.indices) {
            if (movedNow[i]) {
                since[i] = now
                seen[i] = luma[i]
                changesThen[i] = changes
            } else if (settle) {
                seen[i] = luma[i]
            }
        }
        empty = false
    }

    private inline fun cells(cols: Int, rows: Int, value: (Int) -> Float): FloatArray {
        val sum = FloatArray(cols * rows)
        val all = IntArray(cols * rows)
        for (y in 0 until height) {
            val row = y * rows / height * cols
            for (x in 0 until width) {
                val cell = row + x * cols / width
                all[cell]++
                sum[cell] += value(y * width + x)
            }
        }
        return FloatArray(cols * rows) { if (all[it] == 0) 0f else sum[it] / all[it] }
    }

    // how much of each cell changed in the last picture
    fun movedCells(cols: Int, rows: Int) = cells(cols, rows) { if (movedNow[it]) 1f else 0f }

    // how bright the still bright points of each cell are, from 0 at the limit to 1 for white
    fun glow(cols: Int, rows: Int, now: Long, after: Long): FloatArray {
        fun counts(i: Int) = seen[i] >= BRIGHT && now - since[i] >= after
        val share = cells(cols, rows) { if (counts(it)) 1f else 0f }
        val light = cells(cols, rows) { if (counts(it)) (seen[it] - BRIGHT) / (255f - BRIGHT) else 0f }
        return FloatArray(share.size) { if (share[it] == 0f) 0f else (light[it] / share[it]).coerceIn(0f, 1f) }
    }

    // how much of each cell is still, from 0 to 1. with outlived, only what stayed while the
    // rest of the screen changed that many times
    fun stillCells(
        cols: Int, rows: Int, now: Long, after: Long, outlived: Int = 0, onlyBright: Boolean = true,
    ): FloatArray {
        if (empty) return FloatArray(cols * rows)
        return cells(cols, rows) { i ->
            val counts = (!onlyBright || seen[i] >= BRIGHT) && now - since[i] >= after &&
                changes - changesThen[i] >= outlived
            if (counts) 1f else 0f
        }
    }

    // the still bright points of the wanted cells and the cells next to them, as a picture.
    // one point wider than the icon, so its soft edge is covered too
    fun shapeOf(wanted: FloatArray, cols: Int, rows: Int, now: Long, after: Long, outlived: Int): FloatArray {
        val out = FloatArray(width * height)
        val near = FloatArray(wanted.size) { i ->
            var most = 0f
            for (dy in -1..1) for (dx in -1..1) {
                val x = i % cols + dx
                val y = i / cols + dy
                if (x in 0 until cols && y in 0 until rows) most = maxOf(most, wanted[y * cols + x])
            }
            most
        }
        for (y in 0 until height) for (x in 0 until width) {
            val dim = near[y * rows / height * cols + x * cols / width]
            val i = y * width + x
            if (dim == 0f || seen[i] < BRIGHT || now - since[i] < after || changes - changesThen[i] < outlived) continue
            for (py in maxOf(0, y - 1)..minOf(height - 1, y + 1)) for (px in maxOf(0, x - 1)..minOf(width - 1, x + 1)) {
                // half as dark next to the icon, for a soft edge
                val here = if (px == x && py == y) dim else dim / 2
                out[py * width + px] = maxOf(out[py * width + px], here)
            }
        }
        return out
    }

    private companion object {
        const val SAME = 10f
        const val SETTLE = 32f
        const val BRIGHT = 140f
        const val MANY = 0.08f
    }
}

private const val SOME = 0.05f
private const val PAGE_DIM = 0.7f

// dims are whole rows, icons are cells with something small in them
class Pick(val dims: FloatArray, val icons: FloatArray, val pageRests: Boolean) {
    val all get() = FloatArray(dims.size) { maxOf(dims[it], icons[it]) }
}

// chooses what to dim, from 0 to 1. dimming every still cell looks patchy, because the white
// between moving words is still too. so it goes by things people see as one: an icon, a bar, a page.
// bright and steady are what outlived the changes, steady counts dark points too.
// page is everything still, or null while somebody is using the app. white things get darker
// than grey ones, glow says how bright they are
fun pickStill(
    bright: FloatArray, steady: FloatArray, page: FloatArray?, cols: Int, rows: Int,
    glow: FloatArray = FloatArray(bright.size) { 1f },
): Pick {
    val out = FloatArray(bright.size)
    val icons = FloatArray(bright.size)
    fun row(cells: FloatArray, y: Int) = cells.copyOfRange(y * cols, (y + 1) * cols)

    // an icon or a logo is small and lies on something that moves. when still points are
    // all over the screen, it is a page with text
    if (bright.count { it >= SOME } <= bright.size / 4) {
        val candidate = BooleanArray(bright.size) { bright[it] >= SOME && steady[it] <= 0.75f }
        for (group in groups(candidate, cols, rows)) {
            val w = group.maxOf { it % cols } - group.minOf { it % cols } + 1
            val h = group.maxOf { it / cols } - group.minOf { it / cols } + 1
            if (w <= 4 && h <= 4) {
                val dim = dimFor(group.map { glow[it] }.average())
                group.forEach { icons[it] = dim }
            }
        }
    }

    // a fixed bar at the edge of the app never changes over its whole width. a bright bar is
    // dimmed as one, on a dark bar only the icons
    val edge = ceil(rows * 0.12f).toInt()
    for (y in 0 until rows) {
        if ((y in edge until rows - edge) || row(steady, y).average() < 0.97) continue
        val whole = row(bright, y).average() >= 0.3
        val dim = dimFor((y * cols until (y + 1) * cols).filter { bright[it] >= SOME }.map { glow[it] }.average())
        for (i in y * cols until (y + 1) * cols) {
            if (whole) out[i] = dim else if (bright[i] >= SOME) icons[i] = dim
        }
    }

    var pageRests = false
    if (page != null) {
        // nobody scrolls, so a still page can rest as a whole. small dark gaps belong to it
        val rests = BooleanArray(rows) { y -> row(page, y).count { it >= SOME } >= cols * 0.6f }
        rests.indices.filter { rests[it] }.zipWithNext()
            .forEach { (a, b) -> if (b - a <= 3) for (y in a..b) rests[y] = true }
        for (y in 0 until rows) if (rests[y]) {
            out.fill(PAGE_DIM, y * cols, (y + 1) * cols)
            icons.fill(0f, y * cols, (y + 1) * cols)
        }
        pageRests = rests.any { it }
    }
    return Pick(out, icons, pageRests)
}

fun dimFor(glow: Double) = if (glow.isNaN()) 0f else (0.55 + 0.45 * glow).toFloat()
