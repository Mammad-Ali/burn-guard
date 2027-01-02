package com.mammadali.burnguard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.View
import java.time.LocalDateTime
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

const val TURN = 2 * PI.toFloat()
const val YELLOW = 0xFFFFC61A.toInt()

// what a scene needs to know about now
class Moment(val seconds: Float, val at: LocalDateTime, val is24: Boolean, val date: String, val battery: Int) {
    val minuteOfDay = at.hour * 60 + at.minute
    val hours: String = (if (is24) at.hour else (at.hour + 11) % 12 + 1).toString().let { if (is24) it.padStart(2, '0') else it }
    val minutes = at.minute.toString().padStart(2, '0')
    val time = "$hours:$minutes"
    val second = at.second + at.nano / 1e9f
}

// these three change rarely, no need to ask for every frame
private var slow = Triple(true, "", 100)
private var slowAt = -60_000L

fun momentNow(context: Context, seconds: Float): Moment {
    val now = SystemClock.elapsedRealtime()
    if (now - slowAt > 15_000) {
        slowAt = now
        val battery = context.getSystemService(BatteryManager::class.java)
        slow = Triple(
            DateFormat.is24HourFormat(context), DateFormat.format("EEEE, d MMMM", Date()).toString(),
            battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100),
        )
    }
    return Moment(seconds, LocalDateTime.now(), slow.first, slow.second, slow.third)
}

// one picture that moves. it draws on pure black and fits any size, so the same code makes
// the wallpaper, the screen saver, the always-on screen and the small previews
abstract class Scene {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    protected val path = Path()
    private val spot = RectF()
    protected var dp = 1f

    fun show(canvas: Canvas, w: Float, h: Float, m: Moment) {
        canvas.drawColor(Color.BLACK)
        dp = min(w, h) / 400f
        draw(canvas, w, h, m)
    }

    protected abstract fun draw(c: Canvas, w: Float, h: Float, m: Moment)

    protected fun fill(color: Int, alpha: Float = 1f): Paint = paint.apply {
        shader = null
        style = Paint.Style.FILL
        this.color = color
        this.alpha = (Color.alpha(color) * alpha.coerceIn(0f, 1f)).toInt()
    }

    protected fun line(color: Int, width: Float, alpha: Float = 1f): Paint = fill(color, alpha).apply {
        style = Paint.Style.STROKE
        strokeWidth = width * dp
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    protected fun words(color: Int, size: Float, face: Typeface, alpha: Float = 1f): Paint = fill(color, alpha).apply {
        textAlign = Paint.Align.CENTER
        typeface = face
        textSize = size * dp
    }

    protected fun ball(x: Float, y: Float, r: Float, vararg colors: Int): Paint = fill(Color.WHITE).apply {
        shader = RadialGradient(x, y, r.coerceAtLeast(0.1f), colors, null, Shader.TileMode.CLAMP)
    }

    // a ready picture of a soft yellow light, much cheaper than a new gradient for every spot
    protected fun glow(c: Canvas, x: Float, y: Float, r: Float, alpha: Float) {
        spot.set(x - r, y - r, x + r, y + r)
        c.drawBitmap(LIGHT_SPOT, null, spot, fill(Color.WHITE, alpha))
    }

    // for lines made of many pieces, round ends would overlap
    protected fun piece(color: Int, width: Float, alpha: Float): Paint =
        line(color, width, alpha).apply { strokeCap = Paint.Cap.BUTT }

    protected fun stars(c: Canvas, field: StarField, time: Float, w: Float, h: Float, alpha: Float) =
        field.each(time, w, h) { x, y, r, a -> c.drawCircle(x, y, r * dp, fill(Color.WHITE, a * alpha)) }

    protected fun wave(time: Float, slow: Float, shift: Float = 0f) = sin(time / slow + shift)
}

private val LIGHT_SPOT: Bitmap by lazy {
    Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(
            48f, 48f, 48f, intArrayOf(0xFFFFCF45.toInt(), 0x66FFC61A, 0x1AFFC61A, 0x00FFC61A), floatArrayOf(0f, 0.3f, 0.65f, 1f),
            Shader.TileMode.CLAMP,
        )
        Canvas(it).drawCircle(48f, 48f, 48f, p)
    }
}

fun blend(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun mix(x: Int, y: Int) = (x + (y - x) * k).toInt()
    return Color.rgb(mix(Color.red(a), Color.red(b)), mix(Color.green(a), Color.green(b)), mix(Color.blue(a), Color.blue(b)))
}

val THIN: Typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
val BLACK: Typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)

// a point on a tilted circle. depth goes from -1 behind to 1 in front
class OrbitPoint(angle: Float, radius: Float, tilt: Float) {
    val depth = sin(angle)
    private val near = 1f + 0.16f * depth * cos(tilt)
    val x = cos(angle) * radius * near
    val y = sin(angle) * radius * sin(tilt) * near
    val size = near
}

// shows a scene and keeps it moving
class SceneView(context: Context, private val scene: Scene, private val frameMs: Long) : View(context) {
    private val start = System.nanoTime()

    override fun onDraw(canvas: Canvas) {
        val m = momentNow(context, (System.nanoTime() - start) / 1e9f + 100f)
        scene.show(canvas, width.toFloat(), height.toFloat(), m)
        // once a minute means right when the minute changes
        postInvalidateDelayed(if (frameMs < 60_000) frameMs else 60_050 - (m.second * 1000).toLong())
    }
}
