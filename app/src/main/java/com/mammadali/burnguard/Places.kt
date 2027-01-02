package com.mammadali.burnguard

import android.content.Context
import androidx.core.content.edit

// scores of the cells where icons and bars were found before. 2 and more means a known place
class Known(private val scores: MutableMap<Int, Int> = mutableMapOf()) {
    val cells get() = scores.filterValues { it >= 2 }.keys

    // found is what was dimmed in this visit. places that are gone are forgotten slowly
    fun learn(found: Set<Int>) {
        for (cell in found) scores[cell] = minOf(5, (scores[cell] ?: 0) + 1)
        for (cell in scores.keys - found) scores[cell] = scores.getValue(cell) - 1
        scores.values.removeAll { it <= 0 }
    }

    fun encode() = scores.entries.joinToString(",") { "${it.key}:${it.value}" }

    companion object {
        fun decode(text: String?) = Known(
            text.orEmpty().split(",").mapNotNull { part ->
                val n = part.split(":").mapNotNull { it.toIntOrNull() }
                if (n.size == 2) n[0] to n[1] else null
            }.toMap().toMutableMap(),
        )
    }
}

// remembers for each app where its fixed icons are, so next time they are dimmed sooner.
// only the places, never what was there
class Places(context: Context) {
    private val store = context.getSharedPreferences("places", Context.MODE_PRIVATE)

    fun load(app: String, cols: Int, rows: Int) = Known.decode(store.getString("$app|$cols|$rows", null))

    fun save(app: String, cols: Int, rows: Int, known: Known) =
        store.edit { putString("$app|$cols|$rows", known.encode()) }

    fun clear() = store.edit { clear() }
}
