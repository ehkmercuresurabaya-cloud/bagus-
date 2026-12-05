package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DarkNavyPrimary,
    onPrimary = Color(0xFF061E31),
    primaryContainer = DarkNavyContainer,
    onPrimaryContainer = Color(0xFFD6E4F0),
    secondary = DarkBrassSecondary,
    onSecondary = Color(0xFF2B1C00),
    secondaryContainer = DarkBrassContainer,
    onSecondaryContainer = Color(0xFFF6E8CB),
    tertiary = DarkTealTertiary,
    onTertiary = Color(0xFF002924),
    tertiaryContainer = DarkTealContainer,
    onTertiaryContainer = Color(0xFFCDEEE9),
    background = DarkBackground,
    onBackground = Color(0xFFEBE8E0),
    surface = DarkSurface,
    onSurface = Color(0xFFEBE8E0),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB5BFC9),
    outline = Color(0xFF3E4B57),
    error = Color(0xFFFF897D),
    onError = Color(0xFF4C0E0A)
)

private val LightColorScheme = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = Color.White,
    primaryContainer = NavyPrimaryContainer,
    onPrimaryContainer = OnNavyPrimaryContainer,
    secondary = BrassSecondary,
    onSecondary = Color.White,
    secondaryContainer = BrassSecondaryContainer,
    onSecondaryContainer = OnBrassSecondaryContainer,
    tertiary = TealTertiary,
    onTertiary = Color.White,
    tertiaryContainer = TealTertiaryContainer,
    onTertiaryContainer = OnTealTertiaryContainer,
    background = WarmBackground,
    onBackground = TextPrimary,
    surface = CrispSurface,
    onSurface = TextPrimary,
    surfaceVariant = LimestoneVariant,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = PriorityUrgentFg,
    onError = Color.White,
    errorContainer = PriorityUrgentBg,
    onErrorContainer = PriorityUrgentFg
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BagusDefectHotelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
