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

private val FieldDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = DeepSlate,
    primaryContainer = MidnightSlate,
    onPrimaryContainer = SoftGold,
    secondary = WarmAmber,
    onSecondary = DeepSlate,
    secondaryContainer = SlateSurface,
    onSecondaryContainer = SoftGold,
    tertiary = Gravel2Emerald,
    onTertiary = Color.White,
    background = DeepSlate,
    onBackground = WarmAlabaster,
    surface = MidnightSlate,
    onSurface = WarmAlabaster,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    error = RejectedCrimson
)

private val FieldLightColorScheme = lightColorScheme(
    primary = DeepSlate,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = DeepSlate,
    secondary = ChampagneGold,
    onSecondary = DeepSlate,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = DeepSlate,
    tertiary = Gravel2Emerald,
    onTertiary = Color.White,
    background = WarmAlabaster,
    onBackground = SlateInk,
    surface = SandstoneSurface,
    onSurface = SlateInk,
    surfaceVariant = Color(0xFFF1EDE4),
    onSurfaceVariant = MutedSlateInk,
    outline = SoftStoneBorder,
    error = RejectedCrimson
)

val PlatformShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun SiteProgressTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FieldDarkColorScheme else FieldLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PlatformTypography,
        shapes = PlatformShapes,
        content = content
    )
}
