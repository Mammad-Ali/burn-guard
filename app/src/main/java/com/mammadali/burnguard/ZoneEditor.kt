package com.mammadali.burnguard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

enum class ZoneKind { Mask, Still }

// first a small button over the app, so the user can go to the right page. then the areas
class ZoneEditor(private val context: Context, private val wm: WindowManager) {
    private var view: View? = null
    private val dp = context.resources.displayMetrics.density

    fun open(kind: ZoneKind, zones: List<Zone>, onDone: (List<Zone>) -> Unit) {
        close()
        val row = LinearLayout(context).apply {
            background = pill(0xFF101012.toInt(), 26f, 0xFF3A3A40.toInt())
            setPadding(px(6), px(6), px(6), px(6))
        }
        row.addView(button(context.getString(R.string.zones_start), yellow = true) { edit(kind, zones, onDone) })
        row.addView(button(context.getString(R.string.cancel), yellow = false) { close() })
        put(row, window(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
    }

    fun close() {
        val current = view ?: return
        wm.take(current)
        view = null
        GuardState.testing = false
    }

    private fun edit(kind: ZoneKind, zones: List<Zone>, onDone: (List<Zone>) -> Unit) {
        close()
        // the covers would only be in the way
        GuardState.testing = true
        val bounds = wm.maximumWindowMetrics.bounds
        val wide = bounds.width() > bounds.height()
        val areas = ZoneView(context, kind, zones.filter { it.wide == wide }, wide)
        val bar = LinearLayout(context).apply {
            background = pill(0xFF101012.toInt(), 26f, 0xFF3A3A40.toInt())
            setPadding(px(6), px(6), px(6), px(6))
            addView(button(context.getString(R.string.zones_add), yellow = false) { areas.add() })
            addView(button(context.getString(R.string.zones_delete), yellow = false) { areas.delete() })
            addView(button(context.getString(R.string.zones_done), yellow = true) {
                val kept = zones.filter { it.wide != wide } + areas.zones()
                close()
                onDone(kept)
            })
        }
        val root = FrameLayout(context)
        root.addView(areas)
        val at = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        at.setMargins(0, px(72), 0, px(72))
        root.addView(bar, at)
        // the buttons go out of the way of the chosen area
        areas.onMove = { low ->
            at.gravity = (if (low) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
            bar.layoutParams = at
        }
        areas.start()
        put(root, window(bounds.width(), bounds.height(), Gravity.TOP or Gravity.LEFT))
    }

    private fun put(new: View, params: LayoutParams) {
        if (wm.put(new, params)) view = new else GuardState.testing = false
    }

    private fun window(w: Int, h: Int, at: Int) = overlay(Area(0, 0, 0, 0), "Burn Guard areas").apply {
        width = w
        height = h
        gravity = at
        flags = flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv()
    }

    private fun button(text: String, yellow: Boolean, onClick: () -> Unit) = TextView(context).apply {
        this.text = text
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(if (yellow) Color.BLACK else Color.WHITE)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        background = if (yellow) pill(0xFFFFC61A.toInt(), 20f) else null
        minHeight = px(44)
        setPadding(px(18), 0, px(18), 0)
        setOnClickListener { onClick() }
    }

    private fun pill(color: Int, radius: Float, line: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * dp
        if (line != null) setStroke(px(1), line)
    }

    private fun px(n: Int) = (n * dp).toInt()
}

private class ZoneView(context: Context, private val kind: ZoneKind, start: List<Zone>, private val wide: Boolean) : View(context) {
    private val dp = resources.displayMetrics.density
    private val first = start
    private val areas = mutableListOf<RectF>()
    private var chosen = -1
    private var corner = -1
    private var lastX = 0f
    private var lastY = 0f
    var onMove: (Boolean) -> Unit = {}

    private val shade = Paint().apply { color = Color.argb(120, 0, 0, 0) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    fun start() = post {
        first.forEach { areas += RectF(it.left * width, it.top * height, it.right * width, it.bottom * height) }
        if (areas.isEmpty()) add() else choose(0)
    }

    fun add() {
        if (areas.size >= 6) return
        val w = width * 0.5f
        val h = height * 0.14f
        // each new one a bit lower, so they don't hide each other
        val top = height * (0.3f + 0.08f * areas.size)
        areas += RectF((width - w) / 2, top, (width + w) / 2, top + h)
        choose(areas.lastIndex)
    }

    fun delete() {
        if (chosen !in areas.indices) return
        areas.removeAt(chosen)
        choose(areas.lastIndex)
    }

    fun zones() = areas.map { Zone(it.left / width, it.top / height, it.right / width, it.bottom / height, wide) }

    private fun choose(i: Int) {
        chosen = i
        areas.getOrNull(i)?.let { onMove(it.bottom > height * 0.78f) }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                corner = areas.getOrNull(chosen)?.let { a -> corners(a).indexOfFirst { (cx, cy) -> abs(cx - x) < 30 * dp && abs(cy - y) < 30 * dp } } ?: -1
                if (corner < 0) choose(areas.indexOfLast { it.contains(x, y) })
            }
            MotionEvent.ACTION_MOVE -> areas.getOrNull(chosen)?.let { change(it, x - lastX, y - lastY) }
            MotionEvent.ACTION_UP -> if (chosen >= 0) choose(chosen)
        }
        lastX = x
        lastY = y
        return true
    }

    private fun change(area: RectF, dx: Float, dy: Float) {
        val least = 44 * dp
        when (corner) {
            -1 -> area.offset(dx.coerceIn(-area.left, width - area.right), dy.coerceIn(-area.top, height - area.bottom))
            else -> {
                if (corner % 2 == 0) area.left = (area.left + dx).coerceIn(0f, area.right - least)
                else area.right = (area.right + dx).coerceIn(area.left + least, width.toFloat())
                if (corner < 2) area.top = (area.top + dy).coerceIn(0f, area.bottom - least)
                else area.bottom = (area.bottom + dy).coerceIn(area.top + least, height.toFloat())
            }
        }
        invalidate()
    }

    private fun corners(a: RectF) = listOf(a.left to a.top, a.right to a.top, a.left to a.bottom, a.right to a.bottom)

    override fun onDraw(canvas: Canvas) {
        val layer = canvas.saveLayer(null, null)
        canvas.drawPaint(shade)
        fill.blendMode = android.graphics.BlendMode.CLEAR
        areas.forEach { canvas.drawRoundRect(it, 14 * dp, 14 * dp, fill) }
        fill.blendMode = null
        canvas.restoreToCount(layer)

        areas.forEachIndexed { i, a ->
            val here = i == chosen
            // the same look as the real thing, only easier to see
            if (kind == ZoneKind.Still) {
                fill.color = Color.argb(90, 0, 0, 0)
                canvas.drawRoundRect(a, 14 * dp, 14 * dp, fill)
            } else {
                fill.color = Color.argb(120, 0, 0, 0)
                val gap = 9 * dp
                var y = a.top + gap
                while (y < a.bottom - gap / 2) {
                    var x = a.left + gap + if (((y - a.top) / gap).toInt() % 2 == 0) gap / 2 else 0f
                    while (x < a.right - gap / 2) {
                        canvas.drawCircle(x, y, 1.6f * dp, fill)
                        x += gap
                    }
                    y += gap
                }
            }
            line.color = if (here) 0xFFFFC61A.toInt() else Color.WHITE
            line.strokeWidth = (if (here) 2.5f else 1.5f) * dp
            canvas.drawRoundRect(a, 14 * dp, 14 * dp, line)
            if (here) {
                fill.color = 0xFFFFC61A.toInt()
                corners(a).forEach { (x, y) -> canvas.drawCircle(x, y, 8 * dp, fill) }
            }
        }
    }
}
