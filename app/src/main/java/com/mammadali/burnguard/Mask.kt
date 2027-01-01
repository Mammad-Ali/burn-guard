package com.mammadali.burnguard

data class Dot(val x: Int, val y: Int)

// which pixels of a 4x4 tile are off, and how the tile moves so that every pixel gets its turn.
// red and blue sit on alternate pixels of an oled, so each pattern takes as many
// even pixels as odd ones. a plain checkerboard would turn the whole screen pink or green
enum class Mask(val off: List<Dot>, val moves: List<Dot>) {
    None(emptyList(), listOf(Dot(0, 0))),
    Light(
        listOf(Dot(0, 0), Dot(2, 1)),
        (0..3).flatMap { y -> listOf(Dot(0, y), Dot(1, y)) },
    ),
    Strong(
        listOf(Dot(0, 0), Dot(2, 1), Dot(1, 2), Dot(3, 3)),
        (0..3).map { Dot(it, 0) },
    );

    val share = off.size / 16f

    fun at(step: Int): Set<Dot> {
        val move = moves[step % moves.size]
        return off.map { Dot((it.x + move.x) % SIZE, (it.y + move.y) % SIZE) }.toSet()
    }

    companion object {
        const val SIZE = 4
    }
}
