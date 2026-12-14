package com.ffrecorder.crimson.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DarkCarbonBg = Color(0xFF0A0A0D)
val CrimsonCard = Color(0xFF141113)
val CrimsonCardBorder = Color(0xFF3E121A)
val FFRedAccent = Color(0xFFFF1E38)
val FFRedGlow = Color(0x4DFF1E38)
val PureWhiteText = Color(0xFFF5F5F7)
val MutedGrayText = Color(0xFF9A9AA3)
val EmeraldSafe = Color(0xFF1ED760)
val AmberWarn = Color(0xFFFFB020)

private val CrimsonDarkColorScheme = darkColorScheme(
    primary = FFRedAccent,
    secondary = FFRedAccent,
    background = DarkCarbonBg,
    surface = CrimsonCard,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = PureWhiteText,
    onSurface = PureWhiteText,
    outline = CrimsonCardBorder
)

@Composable
fun BlackRedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CrimsonDarkColorScheme,
        content = content
    )
}
