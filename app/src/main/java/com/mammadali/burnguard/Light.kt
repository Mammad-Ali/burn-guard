package com.mammadali.burnguard

import kotlin.math.pow

// pixel values are not linear: half the value is only about a fifth of the light
fun lightSaved(dim: Float) = 1f - (1f - dim).pow(2.2f)

// the bar cover is darkest at the edge of the screen and runs out a bit past the bar.
// p is 0 at the edge, 1 where the bar ends and FADE_END where the cover ends
const val FADE_END = 1.8f

fun fadeAt(p: Float): Float {
    if (p <= 1f) return 1f - 0.2f * p
    val t = ((p - 1f) / (FADE_END - 1f)).coerceIn(0f, 1f)
    return 0.8f * (1f - t * t * (3f - 2f * t))
}

// a guess at how much of the screen's light the covers take away, as if the picture were even
fun savedShare(screen: Area, bars: List<Area>, barDim: Float, maskShare: Float, still: DimMap?, icons: DimMap? = null): Float {
    val whole = (screen.width.toFloat() * screen.height).coerceAtLeast(1f)
    val inBars = bars.sumOf { bar ->
        val part = bar.width.toFloat() * bar.height / whole
        val mean = (0..10).map { lightSaved(barDim * fadeAt(it / 10f)) }.average()
        part * mean
    }.toFloat()
    val inStill = still?.cells?.map { lightSaved(it) }?.average()?.toFloat() ?: 0f
    val inIcons = icons?.cells?.map { lightSaved(it) }?.average()?.toFloat() ?: 0f
    val left = (1f - inBars - inStill - inIcons).coerceIn(0f, 1f) * (1f - maskShare)
    return 1f - left
}
