package com.mammadali.burnguard

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

// seconds for slow animations. 30 steps a second are enough and save battery
@Composable
fun rememberSlowClock(): State<Float> {
    val context = LocalContext.current
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (scale == 0f) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos {
            val passed = (it - last) / 1e9f
            if (passed >= 0.03f) {
                // a slow frame should not make everything jump
                seconds.floatValue += passed.coerceAtMost(0.1f)
                last = it
            }
        }
    }
    return seconds
}

@Composable
fun Stars(modifier: Modifier = Modifier) {
    val clock = rememberSlowClock()
    val field = remember { StarField(190) }
    Canvas(modifier) {
        field.each(clock.value, size.width, size.height) { x, y, r, alpha ->
            drawCircle(Color.White.copy(alpha = alpha), r * 1.dp.toPx(), Offset(x, y))
        }
    }
}
