package com.touchx.fg2.ui
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
private val RedMagicDark = darkColorScheme(
    primary = Color(0xFFE53935),
    secondary = Color(0xFF00E5FF),
    background = Color(0xFF0A0A0F),
    surface = Color(0xFF14141C),
    onPrimary = Color.White,
    onBackground = Color(0xFFE0E0E0),
    onSurface = Color(0xFFB0B0B0)
)
@Composable
fun TouchXTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RedMagicDark, content = content)
}
