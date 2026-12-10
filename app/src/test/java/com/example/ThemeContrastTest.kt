package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.domain.model.BrandConstants
import com.example.ui.theme.FieldDarkColorScheme
import com.example.ui.theme.FieldHighContrastColorScheme
import com.example.ui.theme.FieldLightColorScheme
import com.example.ui.theme.HighContrastBrandColors
import com.example.ui.theme.DarkBrandColors
import com.example.ui.theme.LightBrandColors
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveBrandColors
import com.example.ui.theme.resolveColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ThemeContrastTest {

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun light_scheme_meets_wcag_aa_contrast() {
        val s = FieldLightColorScheme
        assertTrue("onBackground on background >= 4.5", contrastRatio(s.onBackground, s.background) >= 4.5)
        assertTrue("onSurface on surface >= 4.5", contrastRatio(s.onSurface, s.surface) >= 4.5)
        assertTrue("onSurfaceVariant on surface >= 4.5", contrastRatio(s.onSurfaceVariant, s.surface) >= 4.5)
        assertTrue("onPrimary on primary >= 4.5", contrastRatio(s.onPrimary, s.primary) >= 4.5)
        assertTrue("onSecondary on secondary >= 4.5", contrastRatio(s.onSecondary, s.secondary) >= 4.5)
        assertTrue("onError on error >= 4.5", contrastRatio(s.onError, s.error) >= 4.5)
        assertTrue("error on surface >= 4.5", contrastRatio(s.error, s.surface) >= 4.5)
        assertTrue("subgradeBlue on surface >= 4.5", contrastRatio(LightBrandColors.subgradeBlue, s.surface) >= 4.5)
        assertTrue("gravel1Amber on surface >= 4.5", contrastRatio(LightBrandColors.gravel1Amber, s.surface) >= 4.5)
        assertTrue("gravel2Emerald on surface >= 4.5", contrastRatio(LightBrandColors.gravel2Emerald, s.surface) >= 4.5)
    }

    @Test
    fun dark_scheme_meets_wcag_aa_contrast() {
        val s = FieldDarkColorScheme
        assertTrue("onBackground on background >= 4.5", contrastRatio(s.onBackground, s.background) >= 4.5)
        assertTrue("onSurface on surface >= 4.5", contrastRatio(s.onSurface, s.surface) >= 4.5)
        assertTrue("onSurfaceVariant on surface >= 4.5", contrastRatio(s.onSurfaceVariant, s.surface) >= 4.5)
        assertTrue("onPrimary on primary >= 4.5", contrastRatio(s.onPrimary, s.primary) >= 4.5)
        assertTrue("onSecondary on secondary >= 4.5", contrastRatio(s.onSecondary, s.secondary) >= 4.5)
        assertTrue("onError on error >= 4.5", contrastRatio(s.onError, s.error) >= 4.5)
        assertTrue("error on surface >= 4.5", contrastRatio(s.error, s.surface) >= 4.5)
        assertTrue("subgradeBlue on surface >= 4.5", contrastRatio(DarkBrandColors.subgradeBlue, s.surface) >= 4.5)
        assertTrue("gravel1Amber on surface >= 4.5", contrastRatio(DarkBrandColors.gravel1Amber, s.surface) >= 4.5)
        assertTrue("gravel2Emerald on surface >= 4.5", contrastRatio(DarkBrandColors.gravel2Emerald, s.surface) >= 4.5)
    }

    @Test
    fun high_contrast_scheme_meets_wcag_aaa_contrast() {
        val s = FieldHighContrastColorScheme
        val hc = HighContrastBrandColors
        assertTrue("onBackground on background >= 7.0", contrastRatio(s.onBackground, s.background) >= 7.0)
        assertTrue("onSurface on surface >= 7.0", contrastRatio(s.onSurface, s.surface) >= 7.0)
        assertTrue("onSurfaceVariant on surface >= 7.0", contrastRatio(s.onSurfaceVariant, s.surface) >= 7.0)
        assertTrue("onPrimary on primary >= 7.0", contrastRatio(s.onPrimary, s.primary) >= 7.0)
        assertTrue("onSecondary on secondary >= 7.0", contrastRatio(s.onSecondary, s.secondary) >= 7.0)
        assertTrue("onError on error >= 7.0", contrastRatio(s.onError, s.error) >= 7.0)
        assertTrue("hc subgradeBlue on white >= 7.0", contrastRatio(hc.subgradeBlue, s.surface) >= 7.0)
        assertTrue("hc gravel1Amber on white >= 7.0", contrastRatio(hc.gravel1Amber, s.surface) >= 7.0)
        assertTrue("hc gravel2Emerald on white >= 7.0", contrastRatio(hc.gravel2Emerald, s.surface) >= 7.0)
        assertTrue("hc rejectedCrimson on white >= 7.0", contrastRatio(hc.rejectedCrimson, s.surface) >= 7.0)
    }

    @Test
    fun theme_mode_resolution_and_brand_constants_exact() {
        assertEquals(FieldDarkColorScheme, resolveColorScheme(ThemeMode.SYSTEM, systemIsDark = true))
        assertEquals(FieldLightColorScheme, resolveColorScheme(ThemeMode.SYSTEM, systemIsDark = false))
        assertEquals(FieldHighContrastColorScheme, resolveColorScheme(ThemeMode.HIGH_CONTRAST, systemIsDark = true))
        assertTrue(resolveBrandColors(ThemeMode.HIGH_CONTRAST, systemIsDark = false).isHighContrast)

        assertEquals("الريف المصري", BrandConstants.APP_TITLE)
        assertEquals("شركة تنمية الريف المصري الجديد", BrandConstants.CLIENT_SUBTITLE)
        assertEquals("OFFICE OF PROF. DR. HASSAN MAHDY", BrandConstants.OFFICE_ENGLISH)
        assertEquals("ENG. AMR HUSSEIN EISSA", BrandConstants.ENGINEER_ENGLISH)
        assertEquals("01032258579", BrandConstants.CONTACT_PHONE)
    }
}
