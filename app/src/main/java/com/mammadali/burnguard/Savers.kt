package com.mammadali.burnguard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val GOLD = Color.rgb(176, 137, 19)
private val GREY = Color.rgb(122, 122, 128)

enum class Saver(val title: Int, val scene: () -> Scene) {
    Wander(R.string.saver_wander, ::WanderScene),
    Hands(R.string.saver_hands, ::HandsScene),
    Digits(R.string.saver_digits, ::DigitsScene),
    Planets(R.string.saver_planets, ::PlanetsScene),
    Dots(R.string.saver_dots, ::DotsScene),
}

class WanderScene : Scene() {
    private val field = StarField(70)

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        stars(c, field, m.seconds * 0.4f, w, h, 0.43f)
        // two slow waves that never line up the same way
        val x = w * 0.5f + (w * 0.5f - 130 * dp) * 0.9f * wave(m.seconds, 41f)
        val y = h * (0.45f + 0.24f * wave(m.seconds, 67f))
        c.drawText(m.time, x, y, words(GOLD, 72f, MEDIUM))
        c.drawText(m.date, x, y + 32 * dp, words(GREY, 16f, MEDIUM))
    }
}

class HandsScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val r = 118 * dp
        val cx = w * 0.5f + (w * 0.5f - r - 14 * dp) * wave(m.seconds, 43f)
        val cy = h * (0.47f + 0.2f * wave(m.seconds, 71f, 1f))
        // the whole face turns a little too, so the marks don't burn in
        c.save()
        c.translate(cx, cy)
        c.rotate(3f * wave(m.seconds, 31f))
        for (i in 0 until 60) {
            val a = i * TURN / 60
            val big = i % 5 == 0
            val inner = if (i % 15 == 0) 0.84f else if (big) 0.89f else 0.955f
            c.drawLine(sin(a) * r * inner, -cos(a) * r * inner, sin(a) * r, -cos(a) * r,
                line(if (i == 0) GOLD else GREY, if (big) 2.4f else 1f, if (big) 0.9f else 0.45f))
        }
        val minute = m.at.minute + m.second / 60f
        val hour = m.at.hour % 12 + minute / 60f
        hand(c, hour / 12f * TURN, r * 0.52f, 7f, Color.rgb(200, 200, 204))
        hand(c, minute / 60f * TURN, r * 0.8f, 4.5f, Color.rgb(200, 200, 204))
        val s = m.second / 60f * TURN
        c.drawLine(-sin(s) * r * 0.16f, cos(s) * r * 0.16f, sin(s) * r * 0.9f, -cos(s) * r * 0.9f, line(GOLD, 1.6f))
        c.drawCircle(0f, 0f, 5.5f * dp, fill(GOLD))
        c.drawCircle(0f, 0f, 2f * dp, fill(Color.BLACK))
        c.restore()
    }

    // a dark middle makes the hand look like it has edges
    private fun hand(c: Canvas, a: Float, length: Float, width: Float, color: Int) {
        val x = sin(a) * length
        val y = -cos(a) * length
        c.drawLine(0f, 0f, x, y, line(color, width))
        c.drawLine(x * 0.25f, y * 0.25f, x * 0.94f, y * 0.94f, line(0xFF26262A.toInt(), width * 0.36f))
    }
}

// big numbers made of light that runs over their edges
class DigitsScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val size = 205f
        val cx = w * 0.5f + (w * 0.5f - 132 * dp) * wave(m.seconds, 39f)
        val cy = h * (0.49f + 0.13f * wave(m.seconds, 61f, 2f))
        val run = (m.seconds * 0.05f).mod(1f) * 2f - 0.5f
        for ((text, y) in listOf(m.hours.padStart(2, '0') to cy - 14 * dp, m.minutes to cy + 158 * dp)) {
            val p = words(Color.WHITE, size, BLACK).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2.2f * dp
                letterSpacing = -0.02f
                val top = cy - 190 * dp
                shader = LinearGradient(
                    cx - 130 * dp, top + 360 * dp * run - 150 * dp, cx + 130 * dp, top + 360 * dp * run + 150 * dp,
                    intArrayOf(0xFF3C3C41.toInt(), GOLD, 0xFFC8C8CE.toInt(), 0xFF3C3C41.toInt()), null, Shader.TileMode.CLAMP,
                )
            }
            path.rewind()
            p.getTextPath(text, 0, text.length, cx, y, path)
            // some numbers are made of overlapping parts, only the outer line should show
            path.op(path, android.graphics.Path.Op.UNION)
            c.drawPath(path, p)
            p.letterSpacing = 0f
        }
        c.drawText(m.date, cx, cy + 198 * dp, words(GREY, 15f, MEDIUM, 0.9f))
    }
}

// the hour, the minute and the second as planets
class PlanetsScene : Scene() {
    private val field = StarField(50)

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        stars(c, field, m.seconds * 0.3f, w, h, 0.4f)
        val cx = w * (0.5f + 0.07f * wave(m.seconds, 37f))
        val cy = h * (0.47f + 0.15f * wave(m.seconds, 59f))
        val size = min(w, h) * 0.41f
        val tilt = 0.95f + 0.22f * wave(m.seconds, 27f)
        val minute = m.at.minute + m.second / 60f
        val parts = listOf(
            Triple(0.5f, (m.at.hour % 12 + minute / 60f) / 12f, 11f),
            Triple(0.75f, minute / 60f, 8f),
            Triple(1f, m.second / 60f, 4f),
        )
        for ((ring, share, big) in parts) {
            val end = share * TURN - TURN / 4
            var last = OrbitPoint(-TURN / 4, ring * size, tilt)
            for (i in 1..90) {
                val a = -TURN / 4 + i * TURN / 90
                val next = OrbitPoint(a, ring * size, tilt)
                val done = a <= end
                c.drawLine(cx + last.x, cy + last.y, cx + next.x, cy + next.y,
                    piece(if (done) GOLD else GREY, if (done) 2.2f else 1f, if (done) 0.35f + 0.5f * i / 90 / share.coerceAtLeast(0.02f) else 0.3f))
                last = next
            }
            val p = OrbitPoint(end, ring * size, tilt)
            val r = big * dp * p.size
            val x = cx + p.x
            val y = cy + p.y
            c.drawCircle(x, y, r, ball(x - r * 0.35f, y - r * 0.4f, r * 1.5f, 0xFFD8D8DC.toInt(), 0xFF77777C.toInt(), 0xFF1A1A1C.toInt()))
        }
        c.drawText(m.time, cx, cy + 9 * dp, words(Color.rgb(205, 205, 210), 27f, MEDIUM))
    }
}

// a board of small lamps with a wave running through it
class DotsScene : Scene() {
    private val font = listOf(
        "01110100011000110001100011000101110", "00100011000010000100001000010001110",
        "01110100010000100010001000100011111", "11111000100010000010000011000101110",
        "00010001100101010010111110001000010", "11111100001111000001000011000101110",
        "00110010001000011110100011000101110", "11111000010001000100010000100001000",
        "01110100011000101110100011000101110", "01110100011000101111000010001001100",
    )

    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val cols = 27
        val rows = 13
        val gap = min(w * 0.86f / cols, 13.5f * dp)
        val left = (w - gap * (cols - 1)) / 2 + (w - gap * cols) * 0.45f * wave(m.seconds, 33f)
        val top = h * (0.44f + 0.22f * wave(m.seconds, 57f, 1f)) - gap * rows / 2
        val text = m.hours.padStart(2, ' ') + m.minutes
        for (y in 0 until rows) for (x in 0 until cols) {
            val on = lamp(text, x - 1, y - 3) || ((x == 13) && (y == 5 || y == 7) && m.second % 2 < 1)
            val wave = sin(x * 0.45f + y * 0.3f - m.seconds * 1.1f)
            val px = left + x * gap
            val py = top + y * gap
            if (on) {
                glow(c, px, py, gap * 1.1f, 0.3f)
                c.drawCircle(px, py, gap * 0.34f, fill(blend(GOLD, 0xFFE9C766.toInt(), 0.5f + 0.5f * wave)))
            } else c.drawCircle(px, py, gap * 0.13f, fill(Color.WHITE, 0.14f + 0.12f * wave))
        }
    }

    private fun lamp(text: String, x: Int, y: Int): Boolean {
        if (y !in 0..6) return false
        for ((i, start) in listOf(0, 6, 14, 20).withIndex()) {
            val digit = text[i].digitToIntOrNull() ?: continue
            if (x - start in 0..4) return font[digit][y * 5 + x - start] == '1'
        }
        return false
    }
}
