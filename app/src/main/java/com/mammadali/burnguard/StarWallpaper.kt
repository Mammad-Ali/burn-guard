package com.mammadali.burnguard

import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

class StarWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Sky()

    private inner class Sky : Engine() {
        private val field = StarField(150)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val handler = Handler(Looper.getMainLooper())
        private val next = Runnable { frame() }

        // stops completely when an app is in front
        override fun onVisibilityChanged(visible: Boolean) {
            handler.removeCallbacks(next)
            if (visible) frame()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = draw()

        override fun onDestroy() {
            handler.removeCallbacks(next)
            super.onDestroy()
        }

        private fun frame() {
            draw()
            handler.postDelayed(next, 50)
        }

        private fun draw() {
            val canvas = surfaceHolder.lockHardwareCanvas() ?: return
            try {
                canvas.drawColor(Color.BLACK)
                val dp = resources.displayMetrics.density
                val time = SystemClock.elapsedRealtime() % 10_000_000 / 1000f * 0.6f
                field.each(time, canvas.width.toFloat(), canvas.height.toFloat()) { x, y, r, alpha ->
                    paint.alpha = (alpha * 210).toInt()
                    canvas.drawCircle(x, y, r * dp, paint)
                }
            } finally {
                surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
