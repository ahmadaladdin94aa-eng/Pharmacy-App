package dev.dotp.rx.core.design

import kotlin.test.Test
import kotlin.test.assertEquals

class OliveTokensTest {

    @Test
    fun lightPaletteMatchesSpec() {
        assertEquals(0xFF576532L, OliveColorHex.BRAND_OLIVE)
        assertEquals(0xFF1B1E16L, OliveColorHex.BRAND_CHARCOAL)
        assertEquals(0xFF236B36L, OliveColorHex.SUCCESS)
        assertEquals(0xFFD6F0DCL, OliveColorHex.SUCCESS_CONTAINER)
        assertEquals(0xFF576532L, OliveColorHex.LIGHT_PRIMARY)
        assertEquals(0xFF6C7C42L, OliveColorHex.LIGHT_PRIMARY_CONTAINER)
        assertEquals(0xFFE5EBD6L, OliveColorHex.LIGHT_SECONDARY_CONTAINER)
        assertEquals(0xFF7A4200L, OliveColorHex.LIGHT_TERTIARY)
        assertEquals(0xFFBA1A1AL, OliveColorHex.LIGHT_ERROR)
        assertEquals(0xFFFFFFFFL, OliveColorHex.LIGHT_BACKGROUND)
        assertEquals(0xFFF3F4F0L, OliveColorHex.LIGHT_SURFACE_CONTAINER_LOW)
        assertEquals(0xFFECEEE8L, OliveColorHex.LIGHT_SURFACE_CONTAINER)
        assertEquals(0xFF1B1E16L, OliveColorHex.LIGHT_ON_SURFACE)
        assertEquals(0xFF707467L, OliveColorHex.LIGHT_OUTLINE)
    }

    @Test
    fun darkPaletteMatchesSpec() {
        assertEquals(0xFFB9C98AL, OliveColorHex.DARK_PRIMARY)
        assertEquals(0xFF283310L, OliveColorHex.DARK_ON_PRIMARY)
        assertEquals(0xFF3F4D1EL, OliveColorHex.DARK_PRIMARY_CONTAINER)
        assertEquals(0xFFE5EBD6L, OliveColorHex.DARK_ON_PRIMARY_CONTAINER)
        assertEquals(0xFF12140FL, OliveColorHex.DARK_BACKGROUND)
        assertEquals(0xFF1B1E16L, OliveColorHex.DARK_SURFACE_CONTAINER_LOW)
        assertEquals(0xFF21251BL, OliveColorHex.DARK_SURFACE_CONTAINER)
        assertEquals(0xFFE4E6DFL, OliveColorHex.DARK_ON_SURFACE)
        assertEquals(0xFF8E9285L, OliveColorHex.DARK_OUTLINE)
    }

    @Test
    fun spacingAndShapeTokensMatchSpec() {
        assertEquals(4, OliveSpacing.XS_DP)
        assertEquals(8, OliveSpacing.SM_DP)
        assertEquals(16, OliveSpacing.MD_DP)
        assertEquals(24, OliveSpacing.LG_DP)
        assertEquals(32, OliveSpacing.XL_DP)
        assertEquals(20, OliveSpacing.PAGE_MARGIN_DP)
        assertEquals(48, OliveSpacing.TOUCH_MIN_DP)
        assertEquals(56, OliveSpacing.TOUCH_LARGE_DP)

        assertEquals(8, OliveShapeTokens.SM_DP)
        assertEquals(12, OliveShapeTokens.MD_DP)
        assertEquals(16, OliveShapeTokens.LG_DP)
        assertEquals(20, OliveShapeTokens.XL_DP)
        assertEquals(9999, OliveShapeTokens.FULL_DP)
    }

    @Test
    fun typographyScaleMatchesSpec() {
        assertEquals(34f, OliveTypeScale.displayLarge.sizeSp)
        assertEquals(42f, OliveTypeScale.displayLarge.lineHeightSp)
        assertEquals(700, OliveTypeScale.displayLarge.weightValue)

        assertEquals(26f, OliveTypeScale.displayLargeMobile.sizeSp)
        assertEquals(22f, OliveTypeScale.headlineLarge.sizeSp)
        assertEquals(17f, OliveTypeScale.titleLarge.sizeSp)
        assertEquals(600, OliveTypeScale.titleLarge.weightValue)
        assertEquals(16f, OliveTypeScale.bodyLarge.sizeSp)
        assertEquals(14f, OliveTypeScale.bodyMedium.sizeSp)
        assertEquals(15f, OliveTypeScale.labelLarge.sizeSp)
        assertEquals(12f, OliveTypeScale.labelSmall.sizeSp)
        assertEquals(500, OliveTypeScale.labelSmall.weightValue)
    }
}
