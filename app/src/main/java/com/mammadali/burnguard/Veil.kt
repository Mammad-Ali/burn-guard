package com.mammadali.burnguard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import kotlin.math.roundToInt

// one see-through layer over the whole screen, for the pixel mask and the still areas
class Veil(private val context: Context, private val wm: WindowManager) {
    private var view: VeilView? = null
    private var area: Area? = null

    val moving get() = view?.moving == true
    val still get() = view?.still?.shown
    val where get() = view?.where?.shown

    // where is null when the mask works everywhere
    fun show(screen: Area, mask: Mask, step: Int, where: DimMap?, still: DimMap) {
        if (screen != area) hide()
        val current = view ?: VeilView(context).also {
            wm.addView(it, overlay(screen, "Burn Guard veil"))
            view = it
            area = screen
        }
        current.setMask(mask, step, where == null)
        if (where != null) current.where.fadeTo(where)
        current.still.fadeTo(still)
    }

    fun hide() {
        val current = view ?: return
        current.still.stop()
        current.where.stop()
        wm.removeViewImmediate(current)
        view = null
        area = null
    }
}

// a map that changes slowly to darker, so nobody notices, and quickly to brighter
private class FadingMap(private val onChange: () -> Unit) {
    var shown = DimMap(1, 1)
        private set
    private var target = shown
    private var fade: ValueAnimator? = null
    var picture: Bitmap? = null
        private set
    val moving get() = fade?.isRunning == true

    fun fadeTo(map: DimMap) {
        if (map.same(target)) return
        fade?.cancel()
        // after a turn of the screen the grid is different, start again from nothing
        val from = if (shown.cols == map.cols && shown.rows == map.rows) shown else DimMap(map.cols, map.rows)
        target = map
        val long = map.cells.indices.any { map.cells[it] > from.cells[it] }
        fade = ValueAnimator.ofFloat(0f, if (long) DARKER_MS else BRIGHTER_MS).apply {
            duration = (if (long) DARKER_MS else BRIGHTER_MS).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                val ms = it.animatedValue as Float
                set(DimMap(map.cols, map.rows, FloatArray(map.cells.size) { i ->
                    val a = from.cells[i]
                    val b = map.cells[i]
                    a + (b - a) * (ms / if (b > a) DARKER_MS else BRIGHTER_MS).coerceAtMost(1f)
                }))
            }
            start()
        }
    }

    fun stop() {
        fade?.cancel()
    }

    private fun set(map: DimMap) {
        shown = map
        picture = if (map.isEmpty) null else Bitmap.createBitmap(
            IntArray(map.cells.size) { Color.argb((map.cells[it] * 255).roundToInt(), 0, 0, 0) },
            map.cols, map.rows, Bitmap.Config.ARGB_8888,
        )
        onChange()
    }

    private companion object {
        const val DARKER_MS = 3500f
        const val BRIGHTER_MS = 300f
    }
}

private class VeilView(context: Context) : View(context) {
    private var mask = Mask.None
    private var step = 0
    private var everywhere = true
    private val maskPaint = Paint().apply { isFilterBitmap = false }
    private val whole = RectF()
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val cut = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.DST_IN }

    val still = FadingMap { invalidate() }
    val where = FadingMap { invalidate() }
    val moving get() = still.moving || where.moving

    fun setMask(newMask: Mask, newStep: Int, newEverywhere: Boolean) {
        if (newMask == mask && newStep == step && newEverywhere == everywhere) return
        mask = newMask
        step = newStep
        everywhere = newEverywhere
        val tile = Bitmap.createBitmap(Mask.SIZE, Mask.SIZE, Bitmap.Config.ARGB_8888)
        tile.density = Bitmap.DENSITY_NONE
        mask.at(step).forEach { tile.setPixel(it.x, it.y, Color.BLACK) }
        maskPaint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        whole.set(0f, 0f, width.toFloat(), height.toFloat())
        still.picture?.let { canvas.drawBitmap(it, null, whole, smooth) }
        if (mask == Mask.None) return
        if (everywhere) return canvas.drawRect(whole, maskPaint)
        // the pattern, cut to the places where it works, with soft edges
        val places = where.picture ?: return
        val layer = canvas.saveLayer(whole, null)
        canvas.drawRect(whole, maskPaint)
        canvas.drawBitmap(places, null, whole, cut)
        canvas.restoreToCount(layer)
    }
}
