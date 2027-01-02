package com.mammadali.burnguard

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import kotlin.math.abs

enum class AlwaysWhen(val title: Int) {
    TenMinutes(R.string.when_ten),
    Charging(R.string.when_charging),
    Always(R.string.when_always),
}

// percent and if the phone is charging
private fun battery(context: Context): Pair<Int, Boolean> {
    val now = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100 to false
    val percent = now.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) * 100 / now.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return percent to (now.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
}

fun mayStartAlways(context: Context, whenOn: AlwaysWhen): Boolean {
    val (percent, charging) = battery(context)
    if (context.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return false
    return charging || (whenOn != AlwaysWhen.Charging && percent > 15)
}

fun Window.useWholeScreen() {
    addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    attributes = attributes.apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
    setDecorFitsSystemWindows(false)
    insetsController?.apply {
        systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsets.Type.systemBars())
    }
}

// a very dim clock over the lock screen. android keeps the real low-power mode for the phone
// maker, so this one only lights few pixels and turns itself off when nobody can see it
class AlwaysActivity : Activity(), SensorEventListener {
    private val handler = Handler(Looper.getMainLooper())
    private val off = Runnable { turnOff() }
    private val check = object : Runnable {
        override fun run() {
            if (!mayStartAlways(this@AlwaysActivity, prefs.alwaysWhen)) turnOff()
            handler.postDelayed(this, 30_000)
        }
    }
    private lateinit var prefs: Prefs
    private var seen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        prefs = Prefs(this)
        val view = SceneView(this, prefs.always.scene(), 60_000)
        view.contentDescription = getString(R.string.always_title)
        setContentView(view)
        window.useWholeScreen()
        window.attributes = window.attributes.apply { screenBrightness = 0.02f }

        val taps = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                finish()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                Toast.makeText(this@AlwaysActivity, R.string.always_hint, Toast.LENGTH_SHORT).show()
                return true
            }

            override fun onFling(from: MotionEvent?, to: MotionEvent, vx: Float, vy: Float): Boolean {
                if (vy < -600 * resources.displayMetrics.density && -vy > abs(vx)) finish()
                return true
            }

            override fun onDown(e: MotionEvent) = true
        })
        view.setOnTouchListener { v: View, e: MotionEvent ->
            if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
            taps.onTouchEvent(e)
        }
    }

    override fun onStart() {
        super.onStart()
        GuardState.alwaysShowing = true
        GuardState.closeAlways = { finish() }
        GuardState.testing = true
        if (prefs.alwaysWhen == AlwaysWhen.TenMinutes) handler.postDelayed(off, 10 * 60_000L)
        handler.postDelayed(check, 30_000)
        val sensors = getSystemService(SensorManager::class.java)
        sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) seen = true
    }

    override fun onStop() {
        handler.removeCallbacksAndMessages(null)
        getSystemService(SensorManager::class.java).unregisterListener(this)
        GuardState.alwaysShowing = false
        GuardState.closeAlways = null
        GuardState.testing = false
        // started with a dark screen, it is stopped once before anybody sees it
        if (seen) {
            GuardState.alwaysEndedAt = SystemClock.elapsedRealtime()
            finish()
        }
        super.onStop()
    }

    // in a pocket or face down
    override fun onSensorChanged(event: SensorEvent) {
        handler.removeCallbacks(pocket)
        if (event.values[0] < minOf(event.sensor.maximumRange, 5f)) handler.postDelayed(pocket, 2000)
    }

    private val pocket = Runnable { turnOff() }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun turnOff() {
        GuardState.screenOff?.invoke() ?: finish()
    }
}
