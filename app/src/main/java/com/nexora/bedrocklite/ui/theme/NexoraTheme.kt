package com.nexora.bedrocklite.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NeonCyan = Color(0xFF00E5FF)
val NeonPurple = Color(0xFFB388FF)
val Background = Color(0xFF0A0A12)
val CardSurface = Color(0xFF14141F)
val TextPrimary = Color(0xFFE6E6F0)
val TextDim = Color(0xFF8C8CA3)
val WarnAmber = Color(0xFFFFC857)
val BadRed = Color(0xFFFF6B8A)

@Composable
fun NexoraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NeonCyan,
            secondary = NeonPurple,
            background = Background,
            surface = CardSurface,
            onPrimary = Color.Black,
            onBackground = TextPrimary,
            onSurface = TextPrimary,
        ),
        content = content,
    )
}
