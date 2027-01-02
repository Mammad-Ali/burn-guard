package com.mammadali.burnguard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val PALE = Color.rgb(226, 226, 230)
private val SOFT = Color.rgb(150, 150, 156)

// few lit pixels, drawn once a minute, every minute in another place
enum class Always(val title: Int, val scene: () -> Scene) {
    Thin(R.string.always_thin, ::ThinScene),
    Hands(R.string.always_hands, ::ThinHandsScene),
    Tower(R.string.always_tower, ::TowerScene),
    Ring(R.string.always_ring, ::RingScene),
    Moon(R.string.always_moon, ::MoonScene),
}

// room is how much space the picture needs to each side
private fun Moment.placeX(w: Float, room: Float) = w / 2 + (w / 2 - room).coerceAtLeast(0f) * sin(minuteOfDay * 1.7f)
private fun Moment.placeY(h: Float) = h * (0.42f + 0.17f * sin(minuteOfDay * 2.3f + 1f))

class ThinScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val x = m.placeX(w, 125 * dp)
        val y = m.placeY(h)
        c.drawText(m.time, x, y, words(PALE, 84f, THIN))
        c.drawText(m.date, x, y + 34 * dp, words(SOFT, 16f, LIGHT))
        c.drawText("${m.battery}%", x, y + 60 * dp, words(YELLOW, 14f, LIGHT, 0.8f))
    }
}

class ThinHandsScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val r = 96 * dp
        val x = m.placeX(w, r + 12 * dp)
        val y = m.placeY(h)
        for (i in 0 until 12) {
            val a = i * TURN / 12
            c.drawCircle(x + sin(a) * r, y - cos(a) * r, (if (i % 3 == 0) 2.4f else 1.2f) * dp, fill(if (i == 0) YELLOW else SOFT))
        }
        val hour = (m.at.hour % 12 + m.at.minute / 60f) / 12f * TURN
        val minute = m.at.minute / 60f * TURN
        c.drawLine(x, y, x + sin(hour) * r * 0.5f, y - cos(hour) * r * 0.5f, line(PALE, 3f))
        c.drawLine(x, y, x + sin(minute) * r * 0.78f, y - cos(minute) * r * 0.78f, line(PALE, 1.6f))
        c.drawCircle(x, y, 3.4f * dp, fill(YELLOW))
        c.drawText(m.date, x, y + r + 38 * dp, words(SOFT, 15f, LIGHT))
    }
}

class TowerScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val x = m.placeX(w, 96 * dp)
        val y = m.placeY(h)
        c.drawText(m.hours.padStart(2, '0'), x, y, words(PALE, 138f, THIN))
        c.drawText(m.minutes, x, y + 112 * dp, words(YELLOW, 138f, THIN, 0.9f))
        c.drawText(m.date, x, y + 150 * dp, words(SOFT, 14f, LIGHT))
    }
}

// the ring is the battery
class RingScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val r = 104 * dp
        val x = m.placeX(w, r + 12 * dp)
        val y = m.placeY(h)
        val box = RectF(x - r, y - r, x + r, y + r)
        // starts somewhere else every minute
        val start = m.minuteOfDay * 47f % 360f
        c.drawArc(box, start, 360f, false, line(SOFT, 1f, 0.35f))
        c.drawArc(box, start, 3.6f * m.battery, false, line(YELLOW, 2.6f))
        c.drawText(m.time, x, y + 12 * dp, words(PALE, 54f, LIGHT))
        c.drawText("${m.battery}%", x, y + 42 * dp, words(SOFT, 14f, LIGHT))
    }
}

// 0 is a new moon, 0.5 a full one
fun moonPhase(at: LocalDateTime): Float {
    val days = Duration.between(LocalDateTime.of(2000, 1, 6, 18, 14), at).toMinutes() / 1440.0
    return (days / 29.530588).mod(1.0).toFloat()
}

// the moon as it looks tonight
class MoonScene : Scene() {
    override fun draw(c: Canvas, w: Float, h: Float, m: Moment) {
        val r = 42 * dp
        val x = m.placeX(w, 118 * dp)
        val y = m.placeY(h)
        val phase = moonPhase(m.at)
        c.save()
        c.translate(x, y - 96 * dp)
        c.drawCircle(0f, 0f, r, line(SOFT, 0.8f, 0.4f))
        // the left side is lit in the second half of the month
        if (phase > 0.5f) c.scale(-1f, 1f)
        val k = cos(phase * TURN)
        path.rewind()
        path.arcTo(RectF(-r, -r, r, r), -90f, 180f, true)
        path.arcTo(RectF(-r * abs(k), -r, r * abs(k), r), 90f, if (k > 0) -180f else 180f)
        path.close()
        c.drawPath(path, ball(r * 0.3f, -r * 0.3f, r * 1.6f, 0xFFF3E3AE.toInt(), 0xFFB9A25C.toInt()))
        c.restore()
        c.drawText(m.time, x, y + 24 * dp, words(PALE, 76f, THIN))
        c.drawText(m.date, x, y + 56 * dp, words(SOFT, 15f, LIGHT))
    }
}
