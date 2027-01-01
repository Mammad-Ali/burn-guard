package com.mammadali.burnguard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

// one see-through layer over the whole screen, for the pixel mask and the still areas
class Veil(private val context: Context, private val wm: WindowManager) {
    private var view: VeilView? = null
    private var area: Area? = null

    val settled get() = view?.moving != true
    val shown get() = view?.shown

    fun show(screen: Area, mask: Mask, step: Int, still: DimMap) {
        val current = view ?: VeilView(context).also {
            wm.addView(it, overlay(screen, "Burn Guard veil"))
            view = it
            area = screen
        }
        if (screen != area) {
            wm.updateViewLayout(current, overlay(screen, "Burn Guard veil"))
            area = screen
        }
        current.setMask(mask, step)
        current.fadeTo(still)
    }

    fun hide() {
        val current = view ?: return
        current.stop()
        wm.removeViewImmediate(current)
        view = null
        area = null
    }
}

private class VeilView(context: Context) : View(context) {
    private var mask = Mask.None
    private var step = 0
    private val maskPaint = Paint().apply { isFilterBitmap = false }

    var shown = DimMap(1, 1)
        private set
    private var target = shown
    private var picture: Bitmap? = null
    private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val whole = RectF()
    private var fade: ValueAnimator? = null
    val moving get() = fade?.isRunning == true

    fun setMask(newMask: Mask, newStep: Int) {
        if (newMask == mask && newStep == step) return
        mask = newMask
        step = newStep
        val tile = Bitmap.createBitmap(Mask.SIZE, Mask.SIZE, Bitmap.Config.ARGB_8888)
        tile.density = Bitmap.DENSITY_NONE
        mask.at(step).forEach { tile.setPixel(it.x, it.y, Color.BLACK) }
        maskPaint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        invalidate()
    }

    fun fadeTo(map: DimMap) {
        if (map.same(target)) return
        fade?.cancel()
        // after a turn of the screen the grid is different, start again from nothing
        val from = if (shown.cols == map.cols && shown.rows == map.rows) shown else DimMap(map.cols, map.rows)
        target = map
        fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (map.isEmpty) 250 else 900
            addUpdateListener { set(from.mix(map, it.animatedValue as Float)) }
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
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        whole.set(0f, 0f, width.toFloat(), height.toFloat())
        picture?.let { canvas.drawBitmap(it, null, whole, picturePaint) }
        if (mask != Mask.None) canvas.drawRect(whole, maskPaint)
    }
}
