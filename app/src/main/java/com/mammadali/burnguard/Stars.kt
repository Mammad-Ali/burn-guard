package com.mammadali.burnguard

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.random.Random

private class Star(val x: Float, val y: Float, val z: Float, val size: Float, val glow: Float)

// flying slowly through white stars, like nova
@Composable
fun Stars(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val stars = remember {
        val random = Random(7)
        List(230) {
            Star(
                random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat(),
                0.5f + random.nextFloat(), 0.35f + 0.65f * random.nextFloat(),
            )
        }
    }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos {
            time += (it - last) / 1e9f
            last = it
        }
    }

    Canvas(modifier) {
        val middle = Offset(size.width / 2, size.height * 0.36f)
        for (star in stars) {
            val z = (star.z - time * 0.03f).mod(1f)
            val k = 0.42f / (z + 0.12f)
            val at = Offset(middle.x + star.x * k * size.width, middle.y + star.y * k * size.height)
            if (at.x < 0 || at.y < 0 || at.x > size.width || at.y > size.height) continue
            // fades in far away, so no star pops up
            val alpha = star.glow * ((1f - z) * 3f).coerceAtMost(1f)
            drawCircle(Color.White.copy(alpha = alpha), (0.5f + 1.5f * (1f - z)) * star.size * 1.dp.toPx(), at)
        }
    }
}
