package com.mammadali.burnguard

// bar and still are how dark the covers get, 0 is nothing and 1 is black
enum class Level(val bar: Float, val mask: Mask, val still: Float) {
    Off(0f, Mask.None, 0f),
    Light(0.5f, Mask.Light, 0.28f),
    Strong(0.75f, Mask.Strong, 0.5f),
}

data class Rules(
    val level: Level = Level.Light,
    val bars: Boolean = true,
    val mask: Boolean = true,
    val still: Boolean = true,
    val pauseFullScreen: Boolean = true,
) {
    fun encode() = listOf(level.name, bars, mask, still, pauseFullScreen).joinToString(",")

    companion object {
        fun decode(text: String?): Rules? {
            val parts = text?.split(",") ?: return null
            if (parts.size != 5) return null
            val level = Level.entries.find { it.name == parts[0] } ?: return null
            val flags = parts.drop(1).map { it.toBooleanStrictOrNull() ?: return null }
            return Rules(level, flags[0], flags[1], flags[2], flags[3])
        }
    }
}
