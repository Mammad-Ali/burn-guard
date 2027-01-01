package com.mammadali.burnguard

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlin.math.pow

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("guard", Context.MODE_PRIVATE)

    var dimBars: Boolean
        get() = store.getBoolean("dim_bars", true)
        set(value) = store.edit { putBoolean("dim_bars", value) }

    var strength: Float
        get() = store.getFloat("strength", 0.5f)
        set(value) = store.edit { putFloat("strength", value) }

    // android keeps only a weak reference, so the caller has to hold the listener
    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        store.registerOnSharedPreferenceChangeListener(listener)

    fun stopListening(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        store.unregisterOnSharedPreferenceChangeListener(listener)
}

// pixel values are not linear: half the value is only about a fifth of the light
fun lightSaved(dim: Float) = 1f - (1f - dim).pow(2.2f)
