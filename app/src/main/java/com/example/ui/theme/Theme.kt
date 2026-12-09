package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CineForgeDarkScheme = darkColorScheme(
    primary = CinemaAmber,
    onPrimary = Color(0xFF140904),
    primaryContainer = Color(0xFF3E1D11),
    onPrimaryContainer = Color(0xFFFFD8C8),
    secondary = CinemaGold,
    onSecondary = Color(0xFF1B1400),
    secondaryContainer = Color(0xFF332606),
    onSecondaryContainer = Color(0xFFFFE59D),
    tertiary = CineTeal,
    onTertiary = Color(0xFF00201D),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioSurfaceBorder,
    outlineVariant = Color(0xFF1F2536),
    error = ErrorRose,
    onError = Color.White
)

private val CineForgeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CineForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CineForgeDarkScheme,
        typography = CineForgeTypography,
        shapes = CineForgeShapes,
        content = content
    )
}
