package com.mammadali.burnguard

data class Dot(val x: Int, val y: Int)

// which pixels of an 8x8 tile are off, and how the tile moves so that every pixel gets its turn.
// each row has the same number of dots, so no lines show up. red and blue sit on alternate
// pixels of an oled, so half of the dots are on even pixels and half on odd ones. a plain
// checkerboard would turn the whole screen pink or green
enum class Mask(val off: List<Dot>, val moves: Int) {
    None(emptyList(), 1),
    Light(listOf(0, 2, 6, 4, 1, 7, 3, 5).mapIndexed { y, x -> Dot(x, y) }, 8),
    Strong(
        (0..7).flatMap { y ->
            val x = listOf(0, 2, 1, 3)[y % 4]
            listOf(Dot(x, y), Dot(x + 4, y))
        },
        4,
    );

    val share = off.size / 64f

    fun at(step: Int): Set<Dot> = off.map { Dot((it.x + step % moves) % SIZE, it.y) }.toSet()

    companion object {
        const val SIZE = 8
    }
}
