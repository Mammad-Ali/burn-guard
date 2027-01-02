package com.mammadali.burnguard

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import kotlin.math.roundToInt

enum class Edge { Top, Bottom, Left, Right }

// a cover that is dark at the edge of the screen and fades into the app. touches go through it
class Strip(private val context: Context, private val wm: WindowManager, private val name: String) {
    private var view: View? = null
    private var area: Area? = null
    private var edge = Edge.Top
    private var dim = 0f

    fun show(bar: Area, newEdge: Edge, newDim: Float, awake: Boolean = false) {
        val newArea = bar.withFade(newEdge)
        // a resized cover is not always drawn again after a turn, so make a new one
        if (area?.width != newArea.width || area?.height != newArea.height) hide()
        val added = view == null
        val current = view ?: View(context).apply { alpha = 0f }
        if (added || newEdge != edge || newDim != dim) current.background = fade(newEdge, newDim)
        if (added) {
            if (!wm.put(current, overlay(newArea, "Burn Guard $name"))) return
            view = current
        } else if (newArea != area) {
            wm.updateViewLayout(current, overlay(newArea, "Burn Guard $name"))
        }
        area = newArea
        edge = newEdge
        dim = newDim
        current.animate().alpha(if (awake) 0f else 1f).setDuration(FADE_MS).start()
    }

    fun hide() {
        val current = view ?: return
        current.animate().cancel()
        wm.take(current)
        view = null
        area = null
    }

    private fun Area.withFade(edge: Edge): Area {
        val extraW = (width * (FADE_END - 1f)).roundToInt()
        val extraH = (height * (FADE_END - 1f)).roundToInt()
        return when (edge) {
            Edge.Top -> copy(bottom = bottom + extraH)
            Edge.Bottom -> copy(top = top - extraH)
            Edge.Left -> copy(right = right + extraW)
            Edge.Right -> copy(left = left - extraW)
        }
    }

    private fun fade(edge: Edge, dim: Float): GradientDrawable {
        val stops = FloatArray(19) { it / 18f }
        val colors = IntArray(stops.size) {
            Color.argb((255 * dim * fadeAt(stops[it] * FADE_END)).roundToInt(), 0, 0, 0)
        }
        return GradientDrawable().apply {
            orientation = when (edge) {
                Edge.Top -> GradientDrawable.Orientation.TOP_BOTTOM
                Edge.Bottom -> GradientDrawable.Orientation.BOTTOM_TOP
                Edge.Left -> GradientDrawable.Orientation.LEFT_RIGHT
                Edge.Right -> GradientDrawable.Orientation.RIGHT_LEFT
            }
            setColors(colors, stops)
        }
    }

    private companion object {
        const val FADE_MS = 350L
    }
}

// android refuses a window when the service was switched off a moment ago
fun WindowManager.put(view: View, params: LayoutParams) = try {
    addView(view, params)
    true
} catch (e: WindowManager.BadTokenException) {
    false
}

fun WindowManager.take(view: View) {
    if (view.isAttachedToWindow || view.parent != null) removeViewImmediate(view)
}

fun overlay(area: Area, name: String) = LayoutParams(
    area.width, area.height, area.left, area.top,
    LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
        LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT,
).apply {
    gravity = Gravity.TOP or Gravity.LEFT
    layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    fitInsetsTypes = 0
    title = name
}
