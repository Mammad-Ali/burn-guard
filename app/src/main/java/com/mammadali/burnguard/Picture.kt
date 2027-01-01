package com.mammadali.burnguard

import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.graphics.Bitmap

class Picture(val width: Int, val height: Int, val luma: FloatArray)

// shrinks a screenshot to a quarter and keeps only the brightness. the screenshot itself
// is gone when this returns, it is never saved
fun readPicture(shot: ScreenshotResult): Picture? {
    val full = shot.hardwareBuffer.use {
        Bitmap.wrapHardwareBuffer(it, shot.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
    }
    if (full == null) return null

    // two exact halves, so each point is the mean of one 4x4 tile of the mask
    val half = Bitmap.createScaledBitmap(full, full.width / 2, full.height / 2, true)
    val small = Bitmap.createScaledBitmap(half, half.width / 2, half.height / 2, true)
    val pixels = IntArray(small.width * small.height)
    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
    val picture = Picture(small.width, small.height, FloatArray(pixels.size) {
        val c = pixels[it]
        0.299f * (c shr 16 and 255) + 0.587f * (c shr 8 and 255) + 0.114f * (c and 255)
    })
    listOf(full, half, small).forEach { it.recycle() }
    return picture
}

// takes our own covers out of the picture again
fun Picture.without(mask: Mask, still: DimMap?): FloatArray {
    val open = 1f - mask.share
    return FloatArray(luma.size) { i ->
        val dim = still?.at((i % width + 0.5f) / width, (i / width + 0.5f) / height) ?: 0f
        luma[i] / (open * (1f - dim))
    }
}
