package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val key: String, val arabicLabel: String) {
    SYSTEM("system", "تلقائي (حسب الجهاز)"),
    LIGHT("light", "فاتح"),
    DARK("dark", "داكن"),
    HIGH_CONTRAST("high_contrast", "تباين عالٍ");

    companion object {
        fun fromKey(raw: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

@Immutable
data class BrandColors(
    val isDark: Boolean,
    val isHighContrast: Boolean,
    val deepSlate: Color,
    val midnightSlate: Color,
    val abyssSlate: Color,
    val gold: Color,
    val softGold: Color,
    val warmAmber: Color,
    val subgradeBlue: Color,
    val gravel1Amber: Color,
    val gravel2Emerald: Color,
    val rejectedCrimson: Color,
    val materialViolet: Color,
    val syncGreen: Color,
    val syncAmber: Color,
    val gpsSkyBlue: Color,
    val heroContainer: Color,
    val onHeroContainer: Color,
    val heroSecondaryText: Color,
    val heroChipBg: Color,
    val topBarContainer: Color,
    val onTopBarContainer: Color,
    val mapCanvasBg: Color,
    val mapGridLine: Color,
    val mapBaseStroke: Color,
    val pureWhite: Color,
    val pureBlack: Color
)

val DarkBrandColors = BrandColors(
    isDark = true,
    isHighContrast = false,
    deepSlate = DeepSlate,
    midnightSlate = MidnightSlate,
    abyssSlate = AbyssSlate,
    gold = ChampagneGold,
    softGold = SoftGold,
    warmAmber = WarmAmber,
    subgradeBlue = SubgradeBlueLight,
    gravel1Amber = Gravel1AmberDark,
    gravel2Emerald = Gravel2EmeraldDark,
    rejectedCrimson = RejectedCrimsonDark,
    materialViolet = MaterialVioletDark,
    syncGreen = SyncGreenDark,
    syncAmber = SyncAmberDark,
    gpsSkyBlue = GpsSkyBlueDark,
    heroContainer = MidnightSlate,
    onHeroContainer = SoftGold,
    heroSecondaryText = DarkMutedInk,
    heroChipBg = SlateSurface,
    topBarContainer = DeepSlate,
    onTopBarContainer = SoftGold,
    mapCanvasBg = AbyssSlate,
    mapGridLine = PureWhite.copy(alpha = 0.06f),
    mapBaseStroke = Color(0xFF94A3B8),
    pureWhite = PureWhite,
    pureBlack = PureBlack
)

val LightBrandColors = BrandColors(
    isDark = false,
    isHighContrast = false,
    deepSlate = DeepSlate,
    midnightSlate = MidnightSlate,
    abyssSlate = AbyssSlate,
    gold = RichBronzeGold,
    softGold = SoftGold,
    warmAmber = DarkAmberInk,
    subgradeBlue = SubgradeBlue,
    gravel1Amber = Gravel1Amber,
    gravel2Emerald = Gravel2Emerald,
    rejectedCrimson = RejectedCrimson,
    materialViolet = MaterialViolet,
    syncGreen = SyncGreen,
    syncAmber = Gravel1Amber,
    gpsSkyBlue = GpsSkyBlue,
    heroContainer = SandstoneSurface,
    onHeroContainer = DeepSlate,
    heroSecondaryText = MutedSlateInk,
    heroChipBg = SandstoneVariant,
    topBarContainer = DeepSlate,
    onTopBarContainer = SoftGold,
    mapCanvasBg = Color(0xFFEFF3F8),
    mapGridLine = SlateInk.copy(alpha = 0.08f),
    mapBaseStroke = Color(0xFF475569),
    pureWhite = PureWhite,
    pureBlack = PureBlack
)

val HighContrastBrandColors = BrandColors(
    isDark = false,
    isHighContrast = true,
    deepSlate = PureBlack,
    midnightSlate = Color(0xFF111827),
    abyssSlate = PureBlack,
    gold = DarkAmberInk,
    softGold = SunGlareGoldContainer,
    warmAmber = DarkAmberInk,
    subgradeBlue = SubgradeBlueHc,
    gravel1Amber = Gravel1AmberHc,
    gravel2Emerald = Gravel2EmeraldHc,
    rejectedCrimson = RejectedCrimsonHc,
    materialViolet = MaterialVioletHc,
    syncGreen = Gravel2EmeraldHc,
    syncAmber = Gravel1AmberHc,
    gpsSkyBlue = SubgradeBlueHc,
    heroContainer = PureWhite,
    onHeroContainer = PureBlack,
    heroSecondaryText = Color(0xFF111827),
    heroChipBg = SunGlareSurfaceVariant,
    topBarContainer = PureWhite,
    onTopBarContainer = PureBlack,
    mapCanvasBg = PureWhite,
    mapGridLine = PureBlack.copy(alpha = 0.14f),
    mapBaseStroke = PureBlack,
    pureWhite = PureWhite,
    pureBlack = PureBlack
)

val LocalBrandColors = staticCompositionLocalOf { LightBrandColors }

val FieldDarkColorScheme: ColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = DeepSlate,
    primaryContainer = MidnightSlate,
    onPrimaryContainer = SoftGold,
    secondary = WarmAmber,
    onSecondary = DeepSlate,
    secondaryContainer = SlateSurface,
    onSecondaryContainer = SoftGold,
    tertiary = Gravel2EmeraldDark,
    onTertiary = Color(0xFF052E16),
    background = DeepSlate,
    onBackground = PureWhite,
    surface = MidnightSlate,
    onSurface = PureWhite,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = DarkMutedInk,
    outline = DarkOutline,
    error = RejectedCrimsonDark,
    onError = Color(0xFF450A0A)
)

val FieldLightColorScheme: ColorScheme = lightColorScheme(
    primary = DeepSlate,
    onPrimary = PureWhite,
    primaryContainer = SunGlareGoldContainer,
    onPrimaryContainer = DeepSlate,
    secondary = RichBronzeGold,
    onSecondary = PureWhite,
    secondaryContainer = SandstoneVariant,
    onSecondaryContainer = DeepSlate,
    tertiary = Gravel2Emerald,
    onTertiary = PureWhite,
    background = WarmAlabaster,
    onBackground = SlateInk,
    surface = SandstoneSurface,
    onSurface = SlateInk,
    surfaceVariant = SandstoneVariant,
    onSurfaceVariant = MutedSlateInk,
    outline = SoftStoneBorder,
    error = RejectedCrimson,
    onError = PureWhite
)

val FieldHighContrastColorScheme: ColorScheme = lightColorScheme(
    primary = PureBlack,
    onPrimary = PureWhite,
    primaryContainer = SunGlareGoldContainer,
    onPrimaryContainer = PureBlack,
    secondary = DarkAmberInk,
    onSecondary = PureWhite,
    secondaryContainer = SunGlareSurfaceVariant,
    onSecondaryContainer = PureBlack,
    tertiary = Gravel2EmeraldHc,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = PureBlack,
    surface = PureWhite,
    onSurface = PureBlack,
    surfaceVariant = SunGlareSurfaceVariant,
    onSurfaceVariant = Color(0xFF111827),
    outline = PureBlack,
    error = RejectedCrimsonHc,
    onError = PureWhite
)

val PlatformShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

fun resolveColorScheme(themeMode: ThemeMode, systemIsDark: Boolean): ColorScheme = when (themeMode) {
    ThemeMode.SYSTEM -> if (systemIsDark) FieldDarkColorScheme else FieldLightColorScheme
    ThemeMode.LIGHT -> FieldLightColorScheme
    ThemeMode.DARK -> FieldDarkColorScheme
    ThemeMode.HIGH_CONTRAST -> FieldHighContrastColorScheme
}

fun resolveBrandColors(themeMode: ThemeMode, systemIsDark: Boolean): BrandColors = when (themeMode) {
    ThemeMode.SYSTEM -> if (systemIsDark) DarkBrandColors else LightBrandColors
    ThemeMode.LIGHT -> LightBrandColors
    ThemeMode.DARK -> DarkBrandColors
    ThemeMode.HIGH_CONTRAST -> HighContrastBrandColors
}

@Composable
fun SiteProgressTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val colorScheme = resolveColorScheme(themeMode, systemIsDark)
    val brandColors = resolveBrandColors(themeMode, systemIsDark)
    CompositionLocalProvider(LocalBrandColors provides brandColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PlatformTypography,
            shapes = PlatformShapes,
            content = content
        )
    }
}

object SiteProgressThemeTokens {
    val colors: BrandColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBrandColors.current
}
