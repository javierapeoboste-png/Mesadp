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

private val MesaDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF1F0A4A),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = Color(0xFFFB7185),
    onSecondary = Color(0xFF4C0519),
    secondaryContainer = Color(0xFF881337),
    onSecondaryContainer = Color(0xFFFFE4E6),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = Color(0xFF065F46),
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = MesaDarkBackground,
    onBackground = MesaDarkOnSurface,
    surface = MesaDarkSurface,
    onSurface = MesaDarkOnSurface,
    surfaceVariant = MesaDarkSurfaceVariant,
    onSurfaceVariant = MesaDarkOnSurfaceVariant,
    outline = MesaDarkOutline
)

private val MesaLightColorScheme = lightColorScheme(
    primary = MesaVioletPrimary,
    onPrimary = Color.White,
    primaryContainer = MesaVioletContainer,
    onPrimaryContainer = MesaOnVioletContainer,
    secondary = MesaCoralSecondary,
    onSecondary = Color.White,
    secondaryContainer = MesaCoralSoft,
    onSecondaryContainer = MesaOnCoralSoft,
    tertiary = MesaEmeraldTertiary,
    onTertiary = Color.White,
    tertiaryContainer = MesaEmeraldSoft,
    onTertiaryContainer = MesaOnEmeraldSoft,
    background = MesaLightBackground,
    onBackground = MesaLightOnSurface,
    surface = MesaLightSurface,
    onSurface = MesaLightOnSurface,
    surfaceVariant = MesaLightSurfaceVariant,
    onSurfaceVariant = MesaLightOnSurfaceVariant,
    outline = MesaLightOutline
)

val MesaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MesaGoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MesaDarkColorScheme else MesaLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MesaShapes,
        content = content
    )
}
