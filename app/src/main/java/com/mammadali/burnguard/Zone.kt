package com.mammadali.burnguard

import kotlin.math.max
import kotlin.math.min

// a part of the screen somebody chose, from 0 to 1. wide means the phone was on its side
data class Zone(
    val left: Float, val top: Float, val right: Float, val bottom: Float, val wide: Boolean = false,
) {
    fun encode() = listOf(left, top, right, bottom, if (wide) 1 else 0).joinToString(",")

    companion object {
        fun decode(text: String): Zone? {
            val n = text.split(",").map { it.toFloatOrNull() ?: return null }
            if (n.size != 5 || n.take(4).any { it !in 0f..1f } || n[0] >= n[2] || n[1] >= n[3]) return null
            return Zone(n[0], n[1], n[2], n[3], n[4] == 1f)
        }
    }
}

fun List<Zone>.encode() = joinToString(";") { it.encode() }

fun decodeZones(text: String) = text.split(";").mapNotNull { Zone.decode(it) }

// how much of each cell lies inside one of the zones
fun coverOf(zones: List<Zone>, cols: Int, rows: Int, wide: Boolean): DimMap {
    val map = DimMap(cols, rows)
    for (zone in zones) {
        if (zone.wide != wide) continue
        for (y in 0 until rows) for (x in 0 until cols) {
            val w = min(zone.right * cols, x + 1f) - max(zone.left * cols, x.toFloat())
            val h = min(zone.bottom * rows, y + 1f) - max(zone.top * rows, y.toFloat())
            if (w > 0 && h > 0) map.cells[y * cols + x] = max(map.cells[y * cols + x], w * h)
        }
    }
    return map
}
