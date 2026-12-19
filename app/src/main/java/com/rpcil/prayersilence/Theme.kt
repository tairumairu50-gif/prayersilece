package com.rpcil.prayersilence

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6B4A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBDEBD3),
    onPrimaryContainer = Color(0xFF00210F),
    secondary = Color(0xFF4E6355),
    background = Color(0xFFFBFDF9),
    surface = Color(0xFFFBFDF9),
    surfaceVariant = Color(0xFFDCE5DD)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD9AD),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF005233),
    onPrimaryContainer = Color(0xFFBDEBD3),
    secondary = Color(0xFFB4CCBA),
    background = Color(0xFF101411),
    surface = Color(0xFF101411),
    surfaceVariant = Color(0xFF404943)
)

@Composable
fun PrayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
