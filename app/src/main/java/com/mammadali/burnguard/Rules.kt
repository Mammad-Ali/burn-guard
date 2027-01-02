package com.mammadali.burnguard

// bar and still are how dark the covers get, 0 is nothing and 1 is black
enum class Level(val bar: Float, val mask: Mask, val still: Float) {
    Off(0f, Mask.None, 0f),
    Light(0.5f, Mask.Light, 0.28f),
    Strong(0.75f, Mask.Strong, 0.5f),
}

// where the pixel mask works: on everything that does not move, in chosen areas, or everywhere
enum class MaskMode { Smart, Area, Everywhere }

enum class StillMode { Auto, Zones, Both }

data class Rules(
    val level: Level = Level.Light,
    val bars: Boolean = true,
    val mask: Boolean = true,
    val still: Boolean = true,
    val pauseFullScreen: Boolean = true,
    val maskMode: MaskMode = MaskMode.Smart,
    val maskZones: List<Zone> = emptyList(),
    val stillMode: StillMode = StillMode.Auto,
    val stillZones: List<Zone> = emptyList(),
    // seconds something has to stay before it is dimmed
    val stillWait: Int = 120,
    // null goes with the level
    val stillDim: Float? = null,
    val restPages: Boolean = true,
) {
    val dim get() = stillDim ?: level.still

    fun encode() = listOf(
        2, level.name, bars, mask, still, pauseFullScreen, maskMode.name, maskZones.encode(),
        stillMode.name, stillZones.encode(), stillWait, stillDim ?: "", restPages,
    ).joinToString("|")

    companion object {
        fun decode(text: String?): Rules? = when {
            text == null -> null
            text.startsWith("2|") -> decodeNew(text.split("|"))
            else -> decodeOld(text.split(","))
        }

        private fun decodeNew(p: List<String>): Rules? {
            if (p.size != 13) return null
            fun flag(i: Int) = p[i].toBooleanStrictOrNull()
            return Rules(
                level = Level.entries.find { it.name == p[1] } ?: return null,
                bars = flag(2) ?: return null,
                mask = flag(3) ?: return null,
                still = flag(4) ?: return null,
                pauseFullScreen = flag(5) ?: return null,
                maskMode = MaskMode.entries.find { it.name == p[6] } ?: return null,
                maskZones = decodeZones(p[7]),
                stillMode = StillMode.entries.find { it.name == p[8] } ?: return null,
                stillZones = decodeZones(p[9]),
                stillWait = p[10].toIntOrNull() ?: return null,
                stillDim = p[11].toFloatOrNull(),
                restPages = flag(12) ?: return null,
            )
        }

        // version 1.0 saved only these five
        private fun decodeOld(p: List<String>): Rules? {
            if (p.size != 5) return null
            val level = Level.entries.find { it.name == p[0] } ?: return null
            val flags = p.drop(1).map { it.toBooleanStrictOrNull() ?: return null }
            return Rules(level, flags[0], flags[1], flags[2], flags[3])
        }
    }
}
