package com.mammadali.burnguard

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("guard", Context.MODE_PRIVATE)

    init {
        // the apps people leave open longest start with stronger rules
        if (!store.contains("ready")) store.edit {
            putBoolean("ready", true)
            START_STRONG.forEach { putString(APP + it, Rules(Level.Strong).encode()) }
        }
    }

    var on: Boolean
        get() = store.getBoolean("on", true)
        set(value) = store.edit { putBoolean("on", value) }

    // for every app without rules of its own
    var others: Rules
        get() = Rules.decode(store.getString("others", null)) ?: Rules()
        set(value) = store.edit { putString("others", value.encode()) }

    val custom: Map<String, Rules>
        get() = store.all.keys.filter { it.startsWith(APP) }
            .mapNotNull { key -> Rules.decode(store.getString(key, null))?.let { key.removePrefix(APP) to it } }
            .toMap()

    fun rulesFor(app: String?) = app?.let { Rules.decode(store.getString(APP + it, null)) } ?: others

    fun setRules(app: String, rules: Rules?) = store.edit {
        if (rules == null) remove(APP + app) else putString(APP + app, rules.encode())
    }

    var seenGuide: Boolean
        get() = store.getBoolean("seen_guide", false)
        set(value) = store.edit { putBoolean("seen_guide", value) }

    var checkUpdates: Boolean
        get() = store.getBoolean("check_updates", true)
        set(value) = store.edit { putBoolean("check_updates", value) }

    var checkedAt: Long
        get() = store.getLong("checked_at", 0)
        set(value) = store.edit { putLong("checked_at", value) }

    // the version we already sent a notice about
    var toldVersion: String?
        get() = store.getString("told_version", null)
        set(value) = store.edit { putString("told_version", value) }

    var weeklySummary: Boolean
        get() = store.getBoolean("weekly_summary", false)
        set(value) = store.edit { putBoolean("weekly_summary", value) }

    var summaryDay: String?
        get() = store.getString("summary_day", null)
        set(value) = store.edit { putString("summary_day", value) }

    var wallpaper: Wallpaper
        get() = Wallpaper.entries.find { it.name == store.getString("wallpaper", null) } ?: Wallpaper.Stars
        set(value) = store.edit { putString("wallpaper", value.name) }

    var saver: Saver
        get() = Saver.entries.find { it.name == store.getString("saver", null) } ?: Saver.Wander
        set(value) = store.edit { putString("saver", value.name) }

    var always: Always
        get() = Always.entries.find { it.name == store.getString("always", null) } ?: Always.Thin
        set(value) = store.edit { putString("always", value.name) }

    var alwaysOn: Boolean
        get() = store.getBoolean("always_on", false)
        set(value) = store.edit { putBoolean("always_on", value) }

    var alwaysWhen: AlwaysWhen
        get() = AlwaysWhen.entries.find { it.name == store.getString("always_when", null) } ?: AlwaysWhen.TenMinutes
        set(value) = store.edit { putString("always_when", value.name) }

    // android keeps only a weak reference, so the caller has to hold the listener
    fun listen(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        store.registerOnSharedPreferenceChangeListener(listener)

    fun stopListening(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        store.unregisterOnSharedPreferenceChangeListener(listener)

    private companion object {
        const val APP = "app:"
        val START_STRONG = listOf(
            "com.google.android.youtube",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.instagram.android",
        )
    }
}
