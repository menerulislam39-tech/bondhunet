package com.bondhunet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Brand colours — match the design from the reference screenshots:
// near-black screens, violet accent for Home/Messenger, green for Live Map,
// big red for SOS.
val PurplePrimary = Color(0xFF7C4DFF)
val PurpleDark = Color(0xFF5E35B1)
val PurpleLight = Color(0xFFB39DDB)
val GreenAccent = Color(0xFF00C853)
val GreenDark = Color(0xFF009624)
val SosRed = Color(0xFFE53935)
val SosRedDark = Color(0xFFB71C1C)

val DarkBackground = Color(0xFF0B0F14)
val DarkSurface = Color(0xFF151B24)
val DarkSurfaceVariant = Color(0xFF1E2632)
val DarkOnBackground = Color(0xFFEDEFF3)
val DarkOnSurface = Color(0xFFC7CDD6)
val DarkMuted = Color(0xFF8A94A3)

val LightBackground = Color(0xFFF6F7F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECEEF1)
val LightOnBackground = Color(0xFF14181D)
val LightOnSurface = Color(0xFF3A424D)
val LightMuted = Color(0xFF6B7684)

private val DarkColors = darkColorScheme(
    primary = PurplePrimary,
    secondary = GreenAccent,
    tertiary = PurpleLight,
    error = SosRed,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceVariant = DarkSurfaceVariant,
    onBackground = DarkOnBackground,
    onSurface = DarkOnSurface,
    onPrimary = Color.White,
    onSecondary = Color.Black,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = PurpleDark,
    secondary = GreenDark,
    tertiary = PurplePrimary,
    error = SosRedDark,
    background = LightBackground,
    surface = LightSurface,
    surfaceVariant = LightSurfaceVariant,
    onBackground = LightOnBackground,
    onSurface = LightOnSurface,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onError = Color.White
)

/**
 * Theme modes: "system" (default), "dark", "light".
 * Dark is the default look from the reference design.
 */
@Composable
fun BondhuNetTheme(
    themeMode: String = "system",
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
