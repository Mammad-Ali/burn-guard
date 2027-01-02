package com.mammadali.burnguard

// cells that touch each other
fun groups(cells: BooleanArray, cols: Int, rows: Int): List<List<Int>> {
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
