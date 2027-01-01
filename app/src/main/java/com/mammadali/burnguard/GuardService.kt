package com.mammadali.burnguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

class GuardService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var statusStrip: Strip
    private lateinit var navStrip: Strip

    private val handler = Handler(Looper.getMainLooper())
    private val refreshLater = Runnable { refresh() }
    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
    private var navAwakeUntil = 0L

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        prefs = Prefs(this)
        statusStrip = Strip(this, wm, "status strip")
        navStrip = Strip(this, wm, "nav strip")
        prefs.listen(prefsListener)
        GuardState.running = true
        refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // back, home or recents. the launcher draws them on some phones, so match the window
            val pressed = windows.find { it.id == event.windowId } ?: return
            if (pressed.isSystem() && pressed.area() == GuardState.covered.nav) wakeNav()
            return
        }
        refresh()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (GuardState.running) refresh()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (GuardState.running) {
            handler.removeCallbacks(refreshLater)
            prefs.stopListening(prefsListener)
            statusStrip.hide()
            navStrip.hide()
            GuardState.running = false
            GuardState.covered = Bars()
        }
        return super.onUnbind(intent)
    }

    private fun wakeNav() {
        navAwakeUntil = SystemClock.uptimeMillis() + AWAKE_MS
        refresh()
        handler.removeCallbacks(refreshLater)
        handler.postDelayed(refreshLater, AWAKE_MS + 50)
    }

    private fun refresh() {
        val bars = if (prefs.dimBars) visibleBars() else Bars()
        val dim = prefs.strength
        val navAwake = SystemClock.uptimeMillis() < navAwakeUntil

        bars.status?.let { statusStrip.show(it, dim) } ?: statusStrip.hide()
        bars.nav?.let { navStrip.show(it, if (navAwake) 0f else dim) } ?: navStrip.hide()
        GuardState.covered = bars
    }

    private fun visibleBars(): Bars {
        val metrics = wm.maximumWindowMetrics
        val insets = metrics.windowInsets
        val system = windows
            .filter { it.isSystem() }
            .map { SystemWindow(it.area(), it.isFocused) }
        return findBars(
            screen = metrics.bounds.toArea(),
            windows = system,
            statusHeight = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top,
            navHeight = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom,
        )
    }

    private fun AccessibilityWindowInfo.isSystem() = type == AccessibilityWindowInfo.TYPE_SYSTEM

    private fun AccessibilityWindowInfo.area() = Rect().also { getBoundsInScreen(it) }.toArea()

    private fun Rect.toArea() = Area(left, top, right, bottom)

    private companion object {
        const val AWAKE_MS = 3000L
    }
}
