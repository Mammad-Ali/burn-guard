package com.mammadali.burnguard

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Sun = Color(0xFFFFC61A)
val Card = Color(0xFF121212)
val Line = Color(0xFF2A2A2A)
val Quiet = Color(0xFFA3A3A3)

@Composable
fun GuardTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Sun,
        onPrimary = Color.Black,
        background = Color.Black,
        surface = Color.Black,
        onBackground = Color.White,
        onSurface = Color.White,
    ),
    content = content,
)
