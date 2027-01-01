package com.mammadali.burnguard

import android.content.Context
import androidx.core.content.edit
import java.time.LocalDate

// seconds on screen, and the same seconds counted by how much light was saved
data class Saved(val seconds: Float = 0f, val saved: Float = 0f) {
    val percent get() = if (seconds < 1f) 0f else saved / seconds * 100f

    operator fun plus(other: Saved) = Saved(seconds + other.seconds, saved + other.saved)
}

typealias Day = Map<String, Saved>

fun Day.total() = values.fold(Saved()) { a, b -> a + b }

fun Day.encode() = entries.joinToString(";") { (app, s) -> "$app=${s.seconds}:${s.saved}" }

fun decodeDay(text: String?): Day = text.orEmpty().split(";").mapNotNull { part ->
    val (app, numbers) = part.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
    val (seconds, saved) = numbers.split(":").mapNotNull { it.toFloatOrNull() }
        .takeIf { it.size == 2 } ?: return@mapNotNull null
    app to Saved(seconds, saved)
}.toMap()

class Stats(context: Context) {
    private val store = context.getSharedPreferences("light", Context.MODE_PRIVATE)
    private var date = LocalDate.now()
    private var today = decodeDay(store.getString(date.toString(), null)).toMutableMap()

    fun add(app: String, seconds: Float, share: Float) {
        val now = LocalDate.now()
        if (now != date) {
            save()
            date = now
            today = decodeDay(store.getString(now.toString(), null)).toMutableMap()
        }
        today[app] = (today[app] ?: Saved()) + Saved(seconds, seconds * share)
    }

    fun save() = store.edit {
        putString(date.toString(), today.encode())
        val oldest = date.minusDays(13).toString()
        store.all.keys.filter { it < oldest }.forEach { remove(it) }
    }

    companion object {
        // the last seven days, today is the last one
        fun week(context: Context): List<Pair<LocalDate, Day>> {
            val store = context.getSharedPreferences("light", Context.MODE_PRIVATE)
            val today = LocalDate.now()
            return (6L downTo 0L).map { today.minusDays(it) }
                .map { it to decodeDay(store.getString(it.toString(), null)) }
        }
    }
}
