package com.mammadali.burnguard

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder

// one live wallpaper that shows the chosen scene
class StarWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Sky()

    private inner class Sky : Engine() {
        private val prefs = Prefs(this@StarWallpaper)
        private var chosen = prefs.wallpaper
        private var scene = chosen.scene()
        private val handler = Handler(Looper.getMainLooper())
        private val next = Runnable { frame() }

        // stops completely when an app is in front
        override fun onVisibilityChanged(visible: Boolean) {
            handler.removeCallbacks(next)
            if (!visible) return
            if (prefs.wallpaper != chosen) {
                chosen = prefs.wallpaper
                scene = chosen.scene()
            }
            frame()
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
                val seconds = SystemClock.elapsedRealtime() % 10_000_000 / 1000f
                scene.show(canvas, canvas.width.toFloat(), canvas.height.toFloat(), momentNow(this@StarWallpaper, seconds))
            } finally {
                surfaceHolder.unlockCanvasAndPost(canvas)
            }
        }
    }
}
