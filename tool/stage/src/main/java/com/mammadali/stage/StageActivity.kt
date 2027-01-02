package com.mammadali.stage

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.view.View

class StageActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(StageView(this, intent.getStringExtra("show") == "shorts"))
    }
}

// shorts is a video over the whole screen with three white icons and a white bar.
// otherwise a white page with text and a video at the top
private class StageView(context: Context, private val shorts: Boolean) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val frame = (SystemClock.uptimeMillis() / 300).toInt()
        canvas.drawColor(Color.WHITE)
        val top = if (shorts) 0f else h * 0.1f
        val bottom = if (shorts) h * 0.9f else h * 0.38f
        val rows = if (shorts) 16 else 6
        for (y in 0 until rows) for (x in 0 until 9) {
            val light = 45 + ((x * 73 + y * 151 + frame * 97) * 2654435761L ushr 7 and 127).toInt()
            paint.color = Color.rgb(light, light, (light * 1.2f).toInt())
            canvas.drawRect(w * x / 9, top + (bottom - top) * y / rows, w * (x + 1) / 9, top + (bottom - top) * (y + 1) / rows, paint)
        }
        if (shorts) {
            paint.color = Color.WHITE
            for (i in 0..2) canvas.drawCircle(w * 0.9f, h * (0.5f + 0.09f * i), w * 0.035f, paint)
            paint.color = Color.DKGRAY
            for (i in 0..4) canvas.drawCircle(w * (0.1f + 0.2f * i), h * 0.93f, w * 0.025f, paint)
        } else {
            paint.color = Color.DKGRAY
            for (i in 0..12) canvas.drawRect(w * 0.06f, h * (0.43f + 0.036f * i), w * (0.5f + 0.13f * (i % 4)), h * (0.439f + 0.036f * i), paint)
        }
        postInvalidateDelayed(100)
    }
}
