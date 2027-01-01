package com.mammadali.burnguard

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.service.dreams.DreamService
import android.text.format.DateFormat
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import java.util.Date
import kotlin.math.sin

// a dim clock that wanders, so no pixel shows it for long
class NightClockView(context: Context) : View(context) {
    private val field = StarField(70)
    private val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val dp = resources.displayMetrics.density
        val time = SystemClock.elapsedRealtime() % 100_000_000 / 1000f
        field.each(time * 0.4f, width.toFloat(), height.toFloat()) { x, y, r, alpha ->
            star.alpha = (alpha * 110).toInt()
            canvas.drawCircle(x, y, r * dp, star)
        }

        // two slow waves that never line up the same way
        val x = width * (0.5f + 0.17f * sin(time / 41f))
        val y = height * (0.45f + 0.24f * sin(time / 67f))
        val now = Date()
        text.textSize = 64 * dp
        text.color = Color.rgb(170, 132, 18)
        canvas.drawText(DateFormat.getTimeFormat(context).format(now), x, y, text)
        text.textSize = 15 * dp
        text.color = Color.rgb(112, 112, 116)
        canvas.drawText(DateFormat.format("EEEE, d MMMM", now).toString(), x, y + 30 * dp, text)
        postInvalidateDelayed(66)
    }
}

class NightClockDream : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(NightClockView(this))
    }
}

// the same clock without waiting for the charger
class NightClockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = NightClockView(this)
        view.contentDescription = getString(R.string.clock_title)
        view.setOnClickListener { finish() }
        setContentView(view)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }
}
