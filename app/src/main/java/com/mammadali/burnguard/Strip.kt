package com.mammadali.burnguard

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

// one black see-through cover. touches go straight through it
class Strip(private val context: Context, private val wm: WindowManager, private val name: String) {
    private var view: View? = null
    private var area: Area? = null
    private var dim = 0f

    fun show(newArea: Area, newDim: Float) {
        val current = view
        if (current == null) {
            val added = View(context).apply {
                setBackgroundColor(Color.BLACK)
                alpha = 0f
            }
            wm.addView(added, params(newArea))
            view = added
        } else if (newArea != area) {
            wm.updateViewLayout(current, params(newArea))
        }
        area = newArea

        if (current == null || newDim != dim) {
            dim = newDim
            view?.animate()?.alpha(newDim)?.setDuration(FADE_MS)?.start()
        }
    }

    fun hide() {
        val current = view ?: return
        current.animate().cancel()
        wm.removeViewImmediate(current)
        view = null
        area = null
    }

    private fun params(b: Area) = LayoutParams(
        b.width, b.height, b.left, b.top,
        LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        title = "Burn Guard $name"
    }

    private companion object {
        const val FADE_MS = 350L
    }
}
