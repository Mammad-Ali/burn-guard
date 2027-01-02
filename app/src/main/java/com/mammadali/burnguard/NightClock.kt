package com.mammadali.burnguard

import android.app.Activity
import android.os.Bundle
import android.service.dreams.DreamService

private const val FRAME_MS = 50L

// the screen saver of the phone
class NightClockDream : DreamService() {
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        setContentView(SceneView(this, Prefs(this).saver.scene(), FRAME_MS))
    }
}

// the same without waiting for the charger
class NightClockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = SceneView(this, Prefs(this).saver.scene(), FRAME_MS)
        view.contentDescription = getString(R.string.clock_title)
        view.setOnClickListener { finish() }
        setContentView(view)
        window.useWholeScreen()
    }
}
