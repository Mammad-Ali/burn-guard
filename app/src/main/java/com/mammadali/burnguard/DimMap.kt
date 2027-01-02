package com.mammadali.burnguard

import kotlin.math.floor

// how dark each cell of the screen is. drawn stretched and blurred between cells
class DimMap(val cols: Int, val rows: Int, val cells: FloatArray = FloatArray(cols * rows)) {
    val isEmpty get() = cells.all { it == 0f }

    // x and y go from 0 to 1. the same smoothing as the gpu does when it stretches the map
    fun at(x: Float, y: Float): Float {
        val fx = x * cols - 0.5f
        val fy = y * rows - 0.5f
        val x0 = floor(fx).toInt()
        val y0 = floor(fy).toInt()
        val tx = fx - x0
        val ty = fy - y0
        val top = cell(x0, y0) * (1 - tx) + cell(x0 + 1, y0) * tx
        val bottom = cell(x0, y0 + 1) * (1 - tx) + cell(x0 + 1, y0 + 1) * tx
        return top * (1 - ty) + bottom * ty
    }

    private fun cell(x: Int, y: Int) = cells[y.coerceIn(0, rows - 1) * cols + x.coerceIn(0, cols - 1)]

    fun mix(to: DimMap, t: Float) =
        DimMap(cols, rows, FloatArray(cells.size) { cells[it] + (to.cells[it] - cells[it]) * t })

    // the darker one of both
    fun with(other: DimMap) = when {
        other.isEmpty || other.cells.size != cells.size -> this
        else -> DimMap(cols, rows, FloatArray(cells.size) { maxOf(cells[it], other.cells[it]) })
    }

    fun times(by: Float) = DimMap(cols, rows, FloatArray(cells.size) { cells[it] * by })

    // the mean of each cell after the gpu has stretched the map, neighbours run into it a bit
    fun softened(): FloatArray {
        val across = FloatArray(cells.size) { i ->
            val x = i % cols
            val y = i / cols
            0.75f * cells[i] + 0.125f * (cell(x - 1, y) + cell(x + 1, y))
        }
        return FloatArray(cells.size) { i ->
            val x = i % cols
            val y = i / cols
            val up = across[(y - 1).coerceAtLeast(0) * cols + x]
            val down = across[(y + 1).coerceAtMost(rows - 1) * cols + x]
            0.75f * across[i] + 0.125f * (up + down)
        }
    }

    fun same(other: DimMap) =
        cols == other.cols && rows == other.rows && cells.contentEquals(other.cells)
}
