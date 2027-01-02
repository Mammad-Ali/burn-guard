package com.mammadali.burnguard

import kotlin.random.Random

// stars that come slowly closer. used by the app, the wallpaper and the night clock
class StarField(count: Int, seed: Int = 7) {
    private class Star(val x: Float, val y: Float, val z: Float, val size: Float, val glow: Float)

    private val stars = Random(seed).let { random ->
        List(count) {
            Star(
                random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat(),
                0.5f + random.nextFloat(), 0.35f + 0.65f * random.nextFloat(),
            )
        }
    }

    // gives x, y, radius in dp and alpha
    fun each(time: Float, width: Float, height: Float, draw: (Float, Float, Float, Float) -> Unit) {
        for (star in stars) {
            val z = (star.z - time * 0.03f).mod(1f)
            val k = 0.42f / (z + 0.12f)
            val x = width / 2 + star.x * k * width
            val y = height * 0.36f + star.y * k * height
            if (x < 0 || y < 0 || x > width || y > height) continue
            // fades in far away, so no star pops up
            draw(x, y, (0.5f + 1.5f * (1f - z)) * star.size, star.glow * ((1f - z) * 3f).coerceAtMost(1f))
        }
    }
}
