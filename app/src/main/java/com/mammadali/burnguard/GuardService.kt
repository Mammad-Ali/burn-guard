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
            if (intent.action == Intent.ACTION_SCREEN_ON) wake() else {
                sleep()
                alwaysOnDisplay()
            }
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

    private lateinit var watcher: Watcher
    private lateinit var editor: ZoneEditor
    private var still = DimMap(1, 1)
    private var where: DimMap? = null
    private var icons: DimMap? = null
    private var iconsFrom: Pair<DimMap?, Float>? = null
    private var needsLooks = false
    private var overStill = false
    private var looking = false
    private var lookedAt = 0L
    private var touchedAt = 0L
    private var coversChanged = false
    private var drawn: List<Any?>? = null

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        prefs = Prefs(this)
        stats = Stats(this)
        statusStrip = Strip(this, wm, "status strip")
        navStrip = Strip(this, wm, "nav strip")
        veil = Veil(this, wm)
        watcher = Watcher(Places(this))
        editor = ZoneEditor(this, wm)
        prefs.listen(prefsListener)
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        GuardState.running = true
        GuardState.refresh = { refresh() }
        GuardState.chooseZones = ::chooseZones
        GuardState.screenOff = { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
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
            editor.close()
            GuardState.refresh = null
            GuardState.chooseZones = null
            GuardState.screenOff = null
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
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (!watcher.still.isEmpty || watcher.icons != null) lookIn(250)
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
        needsLooks = false
        handler.removeCallbacksAndMessages(null)
        forget()
    }

    private fun onTick() {
        count()
        val now = SystemClock.elapsedRealtime()
        if (now - savedAt >= SAVE_MS) saveStats()
        // an empty layer still costs battery
        if (nothingToShow() && !veil.moving) veil.hide()
        // the pattern moves once a minute
        val newStep = (now / 60_000 % 1000).toInt()
        if (newStep != step) {
            step = newStep
            refresh()
        }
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
            forget()
            app = current
            screen = newScreen
            // give the new page a moment to settle
            handler.removeCallbacks(lookLater)
            handler.postDelayed(lookLater, 1500)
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
        overStill = overApp && rules.still && !bars.shadeOpen
        val smart = mask != Mask.None && rules.maskMode == MaskMode.Smart && !bars.shadeOpen
        val looked = needsLooks
        needsLooks = smart || (overStill && rules.stillMode != StillMode.Zones)
        if (!needsLooks) forget() else if (!looked) lookIn(1500)
        showVeil()
    }

    private val cell get() = minOf(screen.width, screen.height) / 18f
    private val cols get() = (screen.width / cell).roundToInt()
    private val rows get() = (screen.height / cell).roundToInt()
    private val wide get() = screen.width > screen.height

    private fun nothingToShow() = still.isEmpty && icons == null && (mask == Mask.None || where?.isEmpty == true)

    // puts together what was found and what was chosen
    private fun showVeil() {
        if (screen.width == 0) return
        val nothing = DimMap(cols, rows)
        val found = watcher.still.takeIf { overStill && rules.stillMode != StillMode.Zones && it.cells.size == nothing.cells.size }
        val chosen = if (overStill && rules.stillMode != StillMode.Auto) coverOf(rules.stillZones, cols, rows, wide) else nothing
        val dims = (found ?: nothing).with(chosen).times(rules.dim)
        val covered = listOfNotNull(GuardState.covered.status, GuardState.covered.nav)
        for (i in dims.cells.indices) {
            val x = (i % cols + 0.5f) * cell
            val y = (i / cols + 0.5f) * cell
            // the bars have a cover of their own
            if (covered.any { x >= it.left && x < it.right && y >= it.top && y < it.bottom }) dims.cells[i] = 0f
        }
        if (!dims.same(still)) still = dims

        val shape = watcher.icons.takeIf { found != null }
        if (iconsFrom != shape to rules.dim) {
            iconsFrom = shape to rules.dim
            icons = shape?.times(rules.dim)?.also { map ->
                for (i in map.cells.indices) {
                    val x = (i % map.cols + 0.5f) * screen.width / map.cols
                    val y = (i / map.cols + 0.5f) * screen.height / map.rows
                    if (covered.any { x >= it.left && x < it.right && y >= it.top && y < it.bottom }) map.cells[i] = 0f
                }
            }
        }

        val newWhere = when (rules.maskMode) {
            MaskMode.Everywhere -> null
            MaskMode.Area -> coverOf(rules.maskZones, cols, rows, wide)
            MaskMode.Smart -> watcher.where.takeIf { it.cells.size == nothing.cells.size } ?: nothing
        }
        val old = where
        if (newWhere == null || old == null || !newWhere.same(old)) where = newWhere

        val covers = listOf(mask, step, where, still, icons)
        if (covers != drawn) coversChanged = true
        drawn = covers
        if (nothingToShow() && veil.still?.isEmpty != false) veil.hide()
        else veil.show(screen, mask, step, where, still, icons)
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

    private fun forget() {
        handler.removeCallbacks(lookLater)
        watcher.forget()
    }

    // a page that rested as a whole gets bright again at once
    private fun touched() {
        touchedAt = SystemClock.elapsedRealtime()
        if (!watcher.pageRests) return
        count()
        watcher.wakePage()
        showVeil()
    }

    private fun lookIn(ms: Long) {
        val wait = maxOf(ms, lookedAt + 1000 - SystemClock.elapsedRealtime())
        handler.removeCallbacks(lookLater)
        handler.postDelayed(lookLater, wait)
    }

    private fun look() {
        if (!awake || !needsLooks || looking) return
        looking = true
        lookedAt = SystemClock.elapsedRealtime()
        lookIn(watcher.pause(rules))
        val lookedApp = app
        val lookedMask = mask
        val lookedWhere = if (where == null) null else veil.where ?: DimMap(1, 1)
        val lookedStill = veil.still
        val lookedIcons = veil.icons
        val fading = veil.moving
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(screenshot: ScreenshotResult) {
                val picture = readPicture(screenshot)
                val luma = picture?.without(lookedMask, lookedWhere, lookedStill, lookedIcons)
                handler.post {
                    looking = false
                    val name = app
                    if (picture == null || luma == null || !needsLooks || name == null || name != lookedApp) return@post
                    watcher.see(
                        picture.width, picture.height, luma, SystemClock.elapsedRealtime(),
                        settle = coversChanged || fading, name, rules, cols, rows, touchedAt,
                    )
                    coversChanged = false
                    count()
                    showVeil()
                }
            }

            // too soon after the last one, or the app does not allow it
            override fun onFailure(errorCode: Int) {
                handler.post { looking = false }
            }
        })
    }

    private fun chooseZones(kind: ZoneKind, id: String) {
        val start = if (id.isEmpty()) null else packageManager.getLaunchIntentForPackage(id)
        if (start == null) performGlobalAction(GLOBAL_ACTION_HOME)
        else startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val old = if (id.isEmpty()) prefs.others else prefs.rulesFor(id)
        editor.open(kind, if (kind == ZoneKind.Mask) old.maskZones else old.stillZones) { zones ->
            val new = when (kind) {
                ZoneKind.Mask -> old.copy(mask = true, maskMode = MaskMode.Area, maskZones = zones)
                ZoneKind.Still -> old.copy(
                    still = true, stillZones = zones,
                    stillMode = if (old.stillMode == StillMode.Auto) StillMode.Both else old.stillMode,
                )
            }
            if (id.isEmpty()) prefs.others = new else prefs.setRules(id, new)
            GuardState.rulesVersion++
        }
    }

    private fun alwaysOnDisplay() {
        // the power button was pressed on the always-on screen, so it should stay dark
        val justEnded = SystemClock.elapsedRealtime() - GuardState.alwaysEndedAt < 3000
        if (GuardState.alwaysShowing || justEnded) {
            GuardState.closeAlways?.invoke()
            return
        }
        if (!prefs.alwaysOn || !mayStartAlways(this, prefs.alwaysWhen)) return
        handler.postDelayed({
            startActivity(
                Intent(this, AlwaysActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
            )
        }, 400)
    }

    // adds the time since the last call to the app that was on screen
    private fun count() {
        if (!awake) return
        val now = SystemClock.elapsedRealtime()
        val seconds = (now - countedAt) / 1000f
        countedAt = now
        val name = app ?: return
        if (GuardState.covered.shadeOpen || GuardState.testing || screen.width == 0) return
        val covered = listOfNotNull(GuardState.covered.status, GuardState.covered.nav)
        val maskShare = mask.share * (where?.cells?.average()?.toFloat() ?: 1f)
        stats.add(name, seconds, savedShare(screen, covered, barDim, maskShare, still, icons))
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
