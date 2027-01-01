package com.mammadali.burnguard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class GuardService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var stats: Stats
    private lateinit var statusStrip: Strip
    private lateinit var navStrip: Strip
    private lateinit var veil: Veil

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val refreshLater = Runnable { refresh() }
    private val lookLater = Runnable { look() }
    private val tick = object : Runnable {
        override fun run() {
            onTick()
            handler.postDelayed(this, TICK_MS)
        }
    }
    private val prefsListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            refresh()
            if (key == "on") GuardWidget.draw(this)
        }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON) wake() else sleep()
        }
    }

    private var awake = false
    private var app: String? = null
    private var appWindow = -1
    private var rules = Rules()
    private var screen = Area(0, 0, 0, 0)
    private var navAwakeUntil = 0L

    // what the last refresh decided, for the light count
    private var barDim = 0f
    private var mask = Mask.None
    private var step = 0
    private var countedAt = 0L
    private var savedAt = 0L
    private var checking = false

    private var tracker: StillTracker? = null
    private var still = DimMap(1, 1)
    private var lookForStill = false
    private var looking = false
    private var lookedAt = 0L
    private var touchedAt = 0L
    private var pageRests = false
    private var coversChanged = false
    private var drawn: Triple<Mask, Int, DimMap>? = null

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        prefs = Prefs(this)
        stats = Stats(this)
        statusStrip = Strip(this, wm, "status strip")
        navStrip = Strip(this, wm, "nav strip")
        veil = Veil(this, wm)
        prefs.listen(prefsListener)
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        GuardState.running = true
        GuardState.refresh = { refresh() }
        GuardWidget.draw(this)
        if (getSystemService(PowerManager::class.java).isInteractive) wake()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (GuardState.running) {
            sleep()
            unregisterReceiver(screenReceiver)
            prefs.stopListening(prefsListener)
            statusStrip.hide()
            navStrip.hide()
            veil.hide()
            worker.shutdown()
            GuardState.running = false
            GuardState.refresh = null
            GuardState.covered = Bars()
            GuardWidget.draw(this)
        }
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (awake) refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!awake) return
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "${AccessibilityEvent.eventTypeToString(event.eventType)} ${event.packageName}")
        // our own covers send window events too
        val ours = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event.packageName == packageName
        if (event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED && !ours) touched()
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // back, home or recents. the launcher draws them on some phones, so match the window
                val pressed = windows.find { it.id == event.windowId } ?: return
                if (pressed.isSystem() && pressed.area() == GuardState.covered.nav) wakeNav()
            }
            // what was still has probably moved, look again soon
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (!still.isEmpty) lookSoon()
            else -> refresh()
        }
    }

    private fun wake() {
        if (awake) return
        awake = true
        looking = false
        checking = false
        countedAt = SystemClock.elapsedRealtime()
        refresh()
        handler.postDelayed(tick, TICK_MS)
    }

    private fun sleep() {
        if (!awake) return
        count()
        saveStats()
        awake = false
        handler.removeCallbacksAndMessages(null)
        forgetStill()
    }

    private fun onTick() {
        count()
        val now = SystemClock.elapsedRealtime()
        if (now - savedAt >= SAVE_MS) saveStats()
        // an empty layer still costs battery
        if (mask == Mask.None && still.isEmpty && veil.settled) veil.hide()
        // the pattern moves once a minute
        val newStep = (now / 60_000 % 1000).toInt()
        if (newStep != step) {
            step = newStep
            refresh()
        }
        if (lookForStill && now - lookedAt >= prefs.stillAfter / 6) look()
    }

    private fun wakeNav() {
        navAwakeUntil = SystemClock.uptimeMillis() + AWAKE_MS
        refresh()
        handler.removeCallbacks(refreshLater)
        handler.postDelayed(refreshLater, AWAKE_MS + 50)
    }

    private fun refresh() {
        if (!awake) return
        count()

        val bars = visibleBars()
        val current = currentApp()
        val newScreen = wm.maximumWindowMetrics.bounds.toArea()
        if (current != app || newScreen != screen) {
            app = current
            screen = newScreen
            forgetStill()
        }

        rules = prefs.rulesFor(app)
        val active = prefs.on && !GuardState.testing && rules.level != Level.Off
        val fullScreen = !bars.shadeOpen && bars.status == null
        val overApp = active && !(rules.pauseFullScreen && fullScreen)

        barDim = if (active && rules.bars) rules.level.bar else 0f
        val navAwake = SystemClock.uptimeMillis() < navAwakeUntil
        val status = bars.status.takeIf { barDim > 0f }
        val nav = bars.nav.takeIf { barDim > 0f }
        if (status != null) statusStrip.show(status, Edge.Top, barDim) else statusStrip.hide()
        if (nav != null) navStrip.show(nav, edgeOf(nav), barDim, navAwake) else navStrip.hide()
        GuardState.covered = Bars(status, nav, bars.shadeOpen)

        mask = if (overApp && rules.mask) rules.level.mask else Mask.None
        lookForStill = overApp && rules.still && !bars.shadeOpen
        if (!lookForStill) forgetStill()
        showVeil()
    }

    private fun showVeil() {
        val covers = Triple(mask, step, still)
        if (covers != drawn) coversChanged = true
        drawn = covers
        if (mask == Mask.None && still.isEmpty && veil.shown?.isEmpty != false) veil.hide()
        else veil.show(screen, mask, step, still)
    }

    private fun edgeOf(nav: Area) = when {
        nav.width > nav.height -> Edge.Bottom
        nav.left <= screen.left -> Edge.Left
        else -> Edge.Right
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

    private fun currentApp(): String? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val top = apps.find { it.isActive } ?: apps.firstOrNull() ?: return app
        if (top.id == appWindow) return app
        val name = top.root?.packageName?.toString()
        if (name == null) {
            // the window is too new, ask again in a moment
            handler.removeCallbacks(refreshLater)
            handler.postDelayed(refreshLater, 400)
            return app
        }
        appWindow = top.id
        return name
    }

    private fun forgetStill() {
        tracker?.reset()
        handler.removeCallbacks(lookLater)
        pageRests = false
        if (still.isEmpty) return
        still = DimMap(still.cols, still.rows)
        showVeil()
    }

    // a page that rested as a whole gets bright again at once
    private fun touched() {
        touchedAt = SystemClock.elapsedRealtime()
        if (!pageRests) return
        pageRests = false
        count()
        still = DimMap(still.cols, still.rows)
        showVeil()
    }

    private fun lookSoon() {
        val wait = maxOf(250L, lookedAt + 1000 - SystemClock.elapsedRealtime())
        handler.removeCallbacks(lookLater)
        handler.postDelayed(lookLater, wait)
    }

    private fun look() {
        if (!awake || !lookForStill || looking) return
        if (!veil.settled) return lookSoon()
        looking = true
        lookedAt = SystemClock.elapsedRealtime()
        val lookedApp = app
        val lookedMask = mask
        val lookedStill = veil.shown
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val picture = readPicture(screenshot)
                val luma = picture?.without(lookedMask, lookedStill)
                handler.post {
                    looking = false
                    if (picture != null && luma != null && lookForStill && app == lookedApp) {
                        update(picture.width, picture.height, luma)
                    }
                }
            }

            // too soon after the last one, or the app does not allow it
            override fun onFailure(errorCode: Int) {
                handler.post { looking = false }
            }
        })
    }

    private fun update(width: Int, height: Int, luma: FloatArray) {
        val now = SystemClock.elapsedRealtime()
        val points = tracker?.takeIf { it.width == width && it.height == height }
            ?: StillTracker(width, height).also { tracker = it }
        points.add(luma, now, settle = coversChanged)
        coversChanged = false

        val cell = minOf(screen.width, screen.height) / 18f
        val cols = (screen.width / cell).roundToInt()
        val rows = (screen.height / cell).roundToInt()
        val after = prefs.stillAfter
        val bright = points.stillCells(cols, rows, now, after, outlived = 3)
        val steady = points.stillCells(cols, rows, now, after, outlived = 3, onlyBright = false)
        val page = if (now - touchedAt >= after) points.stillCells(cols, rows, now, after) else null
        val picked = pickStill(bright, steady, page, cols, rows)
        pageRests = picked.any { it == PAGE_DIM }
        val dims = FloatArray(picked.size) { i ->
            val x = (i % cols + 0.5f) * cell
            val y = (i / cols + 0.5f) * cell
            if (underBar(x, y)) 0f else picked[i] * rules.level.still
        }
        val map = DimMap(cols, rows, dims)
        if (map.same(still)) return
        count()
        still = map
        showVeil()
    }

    private fun underBar(x: Float, y: Float): Boolean {
        val covered = GuardState.covered
        return listOfNotNull(covered.status, covered.nav).any {
            x >= it.left && x < it.right && y >= it.top && y < it.bottom
        }
    }

    // adds the time since the last call to the app that was on screen
    private fun count() {
        if (!awake) return
        val now = SystemClock.elapsedRealtime()
        val seconds = (now - countedAt) / 1000f
        countedAt = now
        val name = app ?: return
        if (GuardState.covered.shadeOpen || screen.width == 0) return
        val covered = listOfNotNull(GuardState.covered.status, GuardState.covered.nav)
        stats.add(name, seconds, savedShare(screen, covered, barDim, mask, still))
    }

    private fun saveStats() {
        savedAt = SystemClock.elapsedRealtime()
        stats.save()
        GuardState.statsVersion++
        GuardWidget.draw(this)
        Notices.weekly(this, prefs)
        if (checkIsDue(prefs) && !checking) {
            checking = true
            worker.execute {
                Updater.check(this)
                handler.post {
                    checking = false
                    Notices.update(this, prefs)
                }
            }
        }
    }

    private fun AccessibilityWindowInfo.isSystem() = type == AccessibilityWindowInfo.TYPE_SYSTEM

    private fun AccessibilityWindowInfo.area() = Rect().also { getBoundsInScreen(it) }.toArea()

    private fun Rect.toArea() = Area(left, top, right, bottom)

    private companion object {
        const val TAG = "BurnGuard"
        const val AWAKE_MS = 3000L
        const val TICK_MS = 5000L
        const val SAVE_MS = 30_000L
    }
}
