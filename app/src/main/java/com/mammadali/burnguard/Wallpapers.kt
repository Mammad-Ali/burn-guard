package com.mammadali.burnguard

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Wallpaper(val title: Int, val scene: () -> Scene) {
    Stars(R.string.wall_stars, ::StarsScene),
    Orbit(R.string.wall_orbit, ::OrbitScene),
    Waves(R.string.wall_waves, ::WavesScene),
    Comets(R.string.wall_comets, ::CometsScene),
    Ribbon(R.string.wall_ribbon, ::RibbonScene),
}

class StarsScene : Scene() {
    private val field = StarField(170)
    private val gold = StarField(14, seed = 3)

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        stars(c, field, m.seconds * 0.6f, w, h, 0.85f)
        gold.each(m.seconds * 0.45f, w, h) { x, y, r, a ->
            c.drawCircle(x, y, r * 5 * dp, ball(x, y, r * 5 * dp, Color.argb((70 * a).toInt(), 255, 198, 26), Color.TRANSPARENT))
            c.drawCircle(x, y, r * 1.2f * dp, fill(YELLOW, a))
        }
    }
}

// a small sun with planets on tilted rings. all of it drifts, so the sun never stays in one place
class OrbitScene : Scene() {
    private class Planet(val ring: Float, val size: Float, val lap: Float, val start: Float, val color: Int)

    private val field = StarField(70)
    private val planets = listOf(
        Planet(0.30f, 5f, 19f, 0.4f, 0xFFE8E8EC.toInt()),
        Planet(0.50f, 8.5f, 34f, 2.1f, 0xFFD9C48A.toInt()),
        Planet(0.72f, 7f, 55f, 4.4f, 0xFFF5F5F8.toInt()),
        Planet(0.97f, 12f, 88f, 5.6f, 0xFFB9B9C0.toInt()),
    )

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val t = m.seconds
        stars(c, field, t * 0.25f, w, h, 0.55f)
        val cx = w * (0.5f + 0.09f * wave(t, 37f))
        val cy = h * (0.42f + 0.08f * wave(t, 53f, 1f))
        val size = min(w, h) * 0.46f
        val tilt = 0.42f + 0.12f * wave(t, 29f)
        c.save()
        c.translate(cx, cy)
        c.rotate(-20f + 7f * wave(t, 47f))

        for (p in planets) {
            var last = OrbitPoint(0f, p.ring * size, tilt)
            for (i in 1..80) {
                val next = OrbitPoint(i * TURN / 80, p.ring * size, tilt)
                c.drawLine(last.x, last.y, next.x, next.y, line(Color.WHITE, 0.9f, 0.10f + 0.13f * (next.depth + 1) / 2))
                last = next
            }
        }
        val places = planets.map { it to OrbitPoint(it.start + t * TURN / it.lap, it.ring * size, tilt) }
        places.filter { it.second.depth < 0 }.forEach { (p, at) -> planet(c, p, at) }

        val glow = size * 0.62f
        c.drawCircle(0f, 0f, glow, ball(0f, 0f, glow, Color.argb(120, 255, 198, 26), Color.argb(34, 255, 198, 26), Color.TRANSPARENT))
        val sun = 21 * dp * (1f + 0.03f * wave(t, 1.9f))
        c.drawCircle(0f, 0f, sun, ball(-sun * 0.3f, -sun * 0.35f, sun * 1.5f, 0xFFFFF3C4.toInt(), YELLOW, 0xFFC98A00.toInt()))
        places.filter { it.second.depth >= 0 }.forEach { (p, at) -> planet(c, p, at) }
        c.restore()
    }

    private fun planet(c: Canvas, p: Planet, at: OrbitPoint) {
        val r = p.size * dp * at.size
        // the lit side looks at the sun
        val far = kotlin.math.hypot(at.x, at.y).coerceAtLeast(1f)
        val lx = at.x - at.x / far * r * 0.6f
        val ly = at.y - at.y / far * r * 0.6f
        c.drawCircle(at.x, at.y, r, ball(lx, ly, r * 1.7f, p.color, blend(p.color, Color.BLACK, 0.55f), 0xFF0A0A0C.toInt()))
    }
}

// a sea of dots seen from above
class WavesScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val t = m.seconds
        val sway = 0.1f * wave(t, 41f)
        for (row in 0 until 34) {
            // rows come slowly closer, so no dot keeps its place
            val z = 1f - (row + (t * 0.35f).mod(1f)) / 34f
            val k = 1f / (0.28f + z * 1.5f)
            val world = row + kotlin.math.floor(t * 0.35f) * -1f
            for (col in -13..13) {
                val x = col / 13f
                val lift = sin(x * 3.1f + t * 0.6f) * 0.5f + sin(world * 0.42f + x * 1.4f) * 0.5f
                val px = w * (0.5f + sway + x * 0.44f * k)
                val py = h * (0.27f + 0.17f * k) - lift * 20 * dp * k
                if (px < -5 || px > w + 5 || py > h + 5) continue
                val near = (1f - z).coerceIn(0f, 1f)
                val edge = (near * 6f).coerceAtMost(1f) * ((1f - near) * 9f).coerceAtMost(1f)
                c.drawCircle(px, py, 1.05f * dp * k, fill(blend(0xFF8E8E96.toInt(), YELLOW, (lift + 0.25f) * 1.1f), edge * (0.35f + 0.5f * near)))
            }
        }
    }
}

class CometsScene : Scene() {
    private class Comet(random: Random) {
        val lap = 15f + random.nextFloat() * 14f
        val start = random.nextFloat()
        val lane = random.nextFloat()
        val size = 0.6f + random.nextFloat() * 0.9f
        val bend = random.nextFloat() - 0.5f
    }

    private val field = StarField(90)
    private val comets = Random(11).let { r -> List(8) { Comet(r) } }

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        stars(c, field, m.seconds * 0.3f, w, h, 0.6f)
        for (comet in comets) {
            val turn = m.seconds / comet.lap + comet.start
            val p = turn.mod(1f)
            // another lane on every lap
            val lane = (comet.lane + kotlin.math.floor(turn) * 0.37f).mod(1f)
            fun at(q: Float): Pair<Float, Float> {
                val x = -0.35f + 1.9f * q
                val y = lane * 1.25f - 0.35f + 0.62f * q + comet.bend * 0.35f * sin(q * PI.toFloat())
                return x * w to y * h
            }
            var (px, py) = at(p)
            for (i in 1..34) {
                val (nx, ny) = at(p - i * 0.0085f)
                val k = 1f - i / 34f
                c.drawLine(px, py, nx, ny, line(blend(0xFFDADAE0.toInt(), YELLOW, k * 1.3f - 0.2f), 3.4f * comet.size * k, 0.85f * k * k))
                px = nx
                py = ny
            }
            val (x, y) = at(p)
            val r = 15 * dp * comet.size
            c.drawCircle(x, y, r, ball(x, y, r, Color.argb(150, 255, 210, 80), Color.TRANSPARENT))
            c.drawCircle(x, y, 2.5f * dp * comet.size, fill(0xFFFFF6D8.toInt()))
        }
    }
}

// thin threads that twist around each other
class RibbonScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val t = m.seconds * 0.32f
        val lines = 30
        for (i in 0 until lines) {
            val k = i / (lines - 1f) - 0.5f
            path.rewind()
            for (s in 0..44) {
                val x = s / 44f
                val twist = cos(x * 3.3f + t * 0.9f) * 0.75f + 0.25f * sin(x * 6.1f - t * 0.5f)
                val y = 0.48f + 0.17f * sin(x * 3.9f + t) + 0.09f * sin(x * 7.3f - t * 1.3f) + k * 0.36f * twist
                if (s == 0) path.moveTo(-0.05f * w, y * h) else path.lineTo((-0.05f + 1.1f * x) * w, y * h)
            }
            val edge = 1f - kotlin.math.abs(k) * 1.5f
            c.drawPath(path, line(blend(Color.WHITE, YELLOW, 0.5f + k * 1.7f), 1f, 0.14f + 0.42f * edge))
        }
    }
}
