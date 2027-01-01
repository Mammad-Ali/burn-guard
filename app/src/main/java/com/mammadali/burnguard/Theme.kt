package com.mammadali.burnguard

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// the same colors as nova
val Sun = Color(0xFFFFC61A)
val Hi = Color(0xFFF5F6FA)
val Mid = Color(0xB3F5F6FA)
val Low = Color(0x80F5F6FA)
val Glass = Color(0xFF101012)
val GlassLine = Color(0xFF26262A)

@Composable
fun GuardTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Sun,
        onPrimary = Color.Black,
        background = Color.Black,
        surface = Color.Black,
        onBackground = Hi,
        onSurface = Hi,
    ),
    content = content,
)
