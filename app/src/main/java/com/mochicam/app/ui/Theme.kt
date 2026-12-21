package com.mochicam.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MochiPink = Color(0xFFFF8FB1)
val MochiCream = Color(0xFFFFF3E8)
val MochiInk = Color(0xFF1B1216)

private val MochiColors = darkColorScheme(
    primary = MochiPink,
    onPrimary = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = MochiInk,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2A1D23),
    onSurfaceVariant = Color(0xFFE6D7DD),
)

@Composable
fun MochiCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MochiColors, content = content)
}
