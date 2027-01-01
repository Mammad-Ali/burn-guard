package com.mammadali.burnguard

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

// grey first, marks are easiest to see on it
val testColors = listOf(
    Color(0xFF808080),
    Color.Red,
    Color.Green,
    Color.Blue,
    Color.White,
)

class TestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent { ColorTest(onDone = ::finish) }
    }

    override fun onResume() {
        super.onResume()
        GuardState.testing = true
    }

    override fun onPause() {
        GuardState.testing = false
        super.onPause()
    }
}

@Composable
private fun ColorTest(onDone: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var hint by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(4000)
        hint = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(testColors[index])
            .clickable(remember { MutableInteractionSource() }, indication = null) {
                hint = false
                if (index == testColors.lastIndex) onDone() else index++
            },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(hint, exit = fadeOut()) {
            Text(
                stringResource(R.string.test_hint),
                fontSize = 20.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Black,
                textAlign = TextAlign.Center,
            )
        }
    }
}
