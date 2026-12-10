package dev.dotp.rx.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Exact hex values from:
 * docs/design/stitch_neighborhood_pharmacy_android_app/olive_moss_reference_3_design_system.md
 * (lines 16-95) and ARCHITECTURE.md section 8 (lines 149-154).
 */
object OliveColorHex {
    // Brand & Semantic Extras (design spec lines 16-21)
    const val BRAND_OLIVE: Long = 0xFF576532L          // line 16
    const val BRAND_CHARCOAL: Long = 0xFF1B1E16L       // line 17
    const val SUCCESS: Long = 0xFF236B36L              // line 18
    const val ON_SUCCESS: Long = 0xFFFFFFFFL           // line 19
    const val SUCCESS_CONTAINER: Long = 0xFFD6F0DCL    // line 20
    const val ON_SUCCESS_CONTAINER: Long = 0xFF092912L // line 21

    // Light Palette (design spec lines 22-58)
    const val LIGHT_PRIMARY: Long = 0xFF576532L                  // line 23
    const val LIGHT_ON_PRIMARY: Long = 0xFFFFFFFFL               // line 24
    const val LIGHT_PRIMARY_CONTAINER: Long = 0xFF6C7C42L        // line 25
    const val LIGHT_ON_PRIMARY_CONTAINER: Long = 0xFFFFFFFFL     // line 26
    const val LIGHT_SECONDARY: Long = 0xFF5B614DL                // line 27
    const val LIGHT_ON_SECONDARY: Long = 0xFFFFFFFFL             // line 28
    const val LIGHT_SECONDARY_CONTAINER: Long = 0xFFE5EBD6L      // line 29
    const val LIGHT_ON_SECONDARY_CONTAINER: Long = 0xFF1B1E16L   // line 30
    const val LIGHT_TERTIARY: Long = 0xFF7A4200L                 // line 31
    const val LIGHT_ON_TERTIARY: Long = 0xFFFFFFFFL              // line 32
    const val LIGHT_TERTIARY_CONTAINER: Long = 0xFFFFE4C6L       // line 33
    const val LIGHT_ON_TERTIARY_CONTAINER: Long = 0xFF2D1600L    // line 34
    const val LIGHT_ERROR: Long = 0xFFBA1A1AL                    // line 35
    const val LIGHT_ON_ERROR: Long = 0xFFFFFFFFL                 // line 36
    const val LIGHT_ERROR_CONTAINER: Long = 0xFFFFDAD6L          // line 37
    const val LIGHT_ON_ERROR_CONTAINER: Long = 0xFF410002L       // line 38
    const val LIGHT_BACKGROUND: Long = 0xFFFFFFFFL               // line 39
    const val LIGHT_ON_BACKGROUND: Long = 0xFF1B1E16L            // line 40
    const val LIGHT_SURFACE: Long = 0xFFFFFFFFL                  // line 41
    const val LIGHT_SURFACE_DIM: Long = 0xFFE0E2DCL              // line 42
    const val LIGHT_SURFACE_BRIGHT: Long = 0xFFFFFFFFL           // line 43
    const val LIGHT_SURFACE_CONTAINER_LOWEST: Long = 0xFFFFFFFFL // line 44
    const val LIGHT_SURFACE_CONTAINER_LOW: Long = 0xFFF3F4F0L    // line 45
    const val LIGHT_SURFACE_CONTAINER: Long = 0xFFECEEE8L        // line 46
    const val LIGHT_SURFACE_CONTAINER_HIGH: Long = 0xFFE4E7DFL   // line 47
    const val LIGHT_SURFACE_CONTAINER_HIGHEST: Long = 0xFFDCE0D6L // line 48
    const val LIGHT_ON_SURFACE: Long = 0xFF1B1E16L               // line 49
    const val LIGHT_SURFACE_VARIANT: Long = 0xFFE3E6DCL          // line 50
    const val LIGHT_ON_SURFACE_VARIANT: Long = 0xFF494D41L       // line 51
    const val LIGHT_OUTLINE: Long = 0xFF707467L                  // line 52
    const val LIGHT_OUTLINE_VARIANT: Long = 0xFFDCE0D6L          // line 53
    const val LIGHT_INVERSE_SURFACE: Long = 0xFF1B1E16L          // line 54
    const val LIGHT_INVERSE_ON_SURFACE: Long = 0xFFF3F4F0L       // line 55
    const val LIGHT_INVERSE_PRIMARY: Long = 0xFFB9C98AL          // line 56
    const val LIGHT_SHADOW: Long = 0xFF000000L                   // line 57
    const val LIGHT_SCRIM: Long = 0xFF000000L                    // line 58

    // Dark Palette (design spec lines 59-95)
    const val DARK_PRIMARY: Long = 0xFFB9C98AL                   // line 60
    const val DARK_ON_PRIMARY: Long = 0xFF283310L                // line 61
    const val DARK_PRIMARY_CONTAINER: Long = 0xFF3F4D1EL         // line 62
    const val DARK_ON_PRIMARY_CONTAINER: Long = 0xFFE5EBD6L      // line 63
    const val DARK_SECONDARY: Long = 0xFFC4C9B3L                 // line 64
    const val DARK_ON_SECONDARY: Long = 0xFF2D3222L              // line 65
    const val DARK_SECONDARY_CONTAINER: Long = 0xFF434937L       // line 66
    const val DARK_ON_SECONDARY_CONTAINER: Long = 0xFFE5EBD6L    // line 67
    const val DARK_TERTIARY: Long = 0xFFFFB873L                  // line 68
    const val DARK_ON_TERTIARY: Long = 0xFF4A2800L               // line 69
    const val DARK_TERTIARY_CONTAINER: Long = 0xFF6D3D00L        // line 70
    const val DARK_ON_TERTIARY_CONTAINER: Long = 0xFFFFE4C6L     // line 71
    const val DARK_ERROR: Long = 0xFFFFB4ABL                     // line 72
    const val DARK_ON_ERROR: Long = 0xFF690005L                  // line 73
    const val DARK_ERROR_CONTAINER: Long = 0xFF93000AL           // line 74
    const val DARK_ON_ERROR_CONTAINER: Long = 0xFFFFDAD6L        // line 75
    const val DARK_BACKGROUND: Long = 0xFF12140FL                // line 76
    const val DARK_ON_BACKGROUND: Long = 0xFFE4E6DFL             // line 77
    const val DARK_SURFACE: Long = 0xFF12140FL                   // line 78
    const val DARK_SURFACE_DIM: Long = 0xFF12140FL               // line 79
    const val DARK_SURFACE_BRIGHT: Long = 0xFF363A2FL            // line 80
    const val DARK_SURFACE_CONTAINER_LOWEST: Long = 0xFF0D0F0BL  // line 81
    const val DARK_SURFACE_CONTAINER_LOW: Long = 0xFF1B1E16L     // line 82
    const val DARK_SURFACE_CONTAINER: Long = 0xFF21251BL         // line 83
    const val DARK_SURFACE_CONTAINER_HIGH: Long = 0xFF2B3024L    // line 84
    const val DARK_SURFACE_CONTAINER_HIGHEST: Long = 0xFF363B2DL // line 85
    const val DARK_ON_SURFACE: Long = 0xFFE4E6DFL                // line 86
    const val DARK_SURFACE_VARIANT: Long = 0xFF494D41L           // line 87
    const val DARK_ON_SURFACE_VARIANT: Long = 0xFFC5C9BCL        // line 88
    const val DARK_OUTLINE: Long = 0xFF8E9285L                   // line 89
    const val DARK_OUTLINE_VARIANT: Long = 0xFF494D41L           // line 90
    const val DARK_INVERSE_SURFACE: Long = 0xFFE4E6DFL           // line 91
    const val DARK_INVERSE_ON_SURFACE: Long = 0xFF1B1E16L        // line 92
    const val DARK_INVERSE_PRIMARY: Long = 0xFF576532L           // line 93
    const val DARK_SHADOW: Long = 0xFF000000L                    // line 94
    const val DARK_SCRIM: Long = 0xFF000000L                     // line 95
}

@Immutable
data class OliveExtendedColors(
    val brandOlive: Color = Color(OliveColorHex.BRAND_OLIVE),
    val brandCharcoal: Color = Color(OliveColorHex.BRAND_CHARCOAL),
    val success: Color = Color(OliveColorHex.SUCCESS),
    val onSuccess: Color = Color(OliveColorHex.ON_SUCCESS),
    val successContainer: Color = Color(OliveColorHex.SUCCESS_CONTAINER),
    val onSuccessContainer: Color = Color(OliveColorHex.ON_SUCCESS_CONTAINER),
    val dockSurface: Color = Color(OliveColorHex.BRAND_CHARCOAL),
    val dockActiveContainer: Color = Color(OliveColorHex.LIGHT_SECONDARY_CONTAINER),
    val dockActiveContent: Color = Color(OliveColorHex.BRAND_CHARCOAL),
    val dockInactiveContent: Color = Color(OliveColorHex.LIGHT_INVERSE_ON_SURFACE),
)

@Immutable
data class OliveBrandOverride(
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val darkPrimary: Color? = null,
    val darkOnPrimary: Color? = null,
    val darkPrimaryContainer: Color? = null,
    val darkOnPrimaryContainer: Color? = null,
)

val OliveLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(OliveColorHex.LIGHT_PRIMARY),
    onPrimary = Color(OliveColorHex.LIGHT_ON_PRIMARY),
    primaryContainer = Color(OliveColorHex.LIGHT_PRIMARY_CONTAINER),
    onPrimaryContainer = Color(OliveColorHex.LIGHT_ON_PRIMARY_CONTAINER),
    inversePrimary = Color(OliveColorHex.LIGHT_INVERSE_PRIMARY),
    secondary = Color(OliveColorHex.LIGHT_SECONDARY),
    onSecondary = Color(OliveColorHex.LIGHT_ON_SECONDARY),
    secondaryContainer = Color(OliveColorHex.LIGHT_SECONDARY_CONTAINER),
    onSecondaryContainer = Color(OliveColorHex.LIGHT_ON_SECONDARY_CONTAINER),
    tertiary = Color(OliveColorHex.LIGHT_TERTIARY),
    onTertiary = Color(OliveColorHex.LIGHT_ON_TERTIARY),
    tertiaryContainer = Color(OliveColorHex.LIGHT_TERTIARY_CONTAINER),
    onTertiaryContainer = Color(OliveColorHex.LIGHT_ON_TERTIARY_CONTAINER),
    background = Color(OliveColorHex.LIGHT_BACKGROUND),
    onBackground = Color(OliveColorHex.LIGHT_ON_BACKGROUND),
    surface = Color(OliveColorHex.LIGHT_SURFACE),
    onSurface = Color(OliveColorHex.LIGHT_ON_SURFACE),
    surfaceVariant = Color(OliveColorHex.LIGHT_SURFACE_VARIANT),
    onSurfaceVariant = Color(OliveColorHex.LIGHT_ON_SURFACE_VARIANT),
    surfaceTint = Color(OliveColorHex.LIGHT_PRIMARY),
    inverseSurface = Color(OliveColorHex.LIGHT_INVERSE_SURFACE),
    inverseOnSurface = Color(OliveColorHex.LIGHT_INVERSE_ON_SURFACE),
    error = Color(OliveColorHex.LIGHT_ERROR),
    onError = Color(OliveColorHex.LIGHT_ON_ERROR),
    errorContainer = Color(OliveColorHex.LIGHT_ERROR_CONTAINER),
    onErrorContainer = Color(OliveColorHex.LIGHT_ON_ERROR_CONTAINER),
    outline = Color(OliveColorHex.LIGHT_OUTLINE),
    outlineVariant = Color(OliveColorHex.LIGHT_OUTLINE_VARIANT),
    scrim = Color(OliveColorHex.LIGHT_SCRIM),
    surfaceBright = Color(OliveColorHex.LIGHT_SURFACE_BRIGHT),
    surfaceContainer = Color(OliveColorHex.LIGHT_SURFACE_CONTAINER),
    surfaceContainerHigh = Color(OliveColorHex.LIGHT_SURFACE_CONTAINER_HIGH),
    surfaceContainerHighest = Color(OliveColorHex.LIGHT_SURFACE_CONTAINER_HIGHEST),
    surfaceContainerLow = Color(OliveColorHex.LIGHT_SURFACE_CONTAINER_LOW),
    surfaceContainerLowest = Color(OliveColorHex.LIGHT_SURFACE_CONTAINER_LOWEST),
    surfaceDim = Color(OliveColorHex.LIGHT_SURFACE_DIM),
)

val OliveDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(OliveColorHex.DARK_PRIMARY),
    onPrimary = Color(OliveColorHex.DARK_ON_PRIMARY),
    primaryContainer = Color(OliveColorHex.DARK_PRIMARY_CONTAINER),
    onPrimaryContainer = Color(OliveColorHex.DARK_ON_PRIMARY_CONTAINER),
    inversePrimary = Color(OliveColorHex.DARK_INVERSE_PRIMARY),
    secondary = Color(OliveColorHex.DARK_SECONDARY),
    onSecondary = Color(OliveColorHex.DARK_ON_SECONDARY),
    secondaryContainer = Color(OliveColorHex.DARK_SECONDARY_CONTAINER),
    onSecondaryContainer = Color(OliveColorHex.DARK_ON_SECONDARY_CONTAINER),
    tertiary = Color(OliveColorHex.DARK_TERTIARY),
    onTertiary = Color(OliveColorHex.DARK_ON_TERTIARY),
    tertiaryContainer = Color(OliveColorHex.DARK_TERTIARY_CONTAINER),
    onTertiaryContainer = Color(OliveColorHex.DARK_ON_TERTIARY_CONTAINER),
    background = Color(OliveColorHex.DARK_BACKGROUND),
    onBackground = Color(OliveColorHex.DARK_ON_BACKGROUND),
    surface = Color(OliveColorHex.DARK_SURFACE),
    onSurface = Color(OliveColorHex.DARK_ON_SURFACE),
    surfaceVariant = Color(OliveColorHex.DARK_SURFACE_VARIANT),
    onSurfaceVariant = Color(OliveColorHex.DARK_ON_SURFACE_VARIANT),
    surfaceTint = Color(OliveColorHex.DARK_PRIMARY),
    inverseSurface = Color(OliveColorHex.DARK_INVERSE_SURFACE),
    inverseOnSurface = Color(OliveColorHex.DARK_INVERSE_ON_SURFACE),
    error = Color(OliveColorHex.DARK_ERROR),
    onError = Color(OliveColorHex.DARK_ON_ERROR),
    errorContainer = Color(OliveColorHex.DARK_ERROR_CONTAINER),
    onErrorContainer = Color(OliveColorHex.DARK_ON_ERROR_CONTAINER),
    outline = Color(OliveColorHex.DARK_OUTLINE),
    outlineVariant = Color(OliveColorHex.DARK_OUTLINE_VARIANT),
    scrim = Color(OliveColorHex.DARK_SCRIM),
    surfaceBright = Color(OliveColorHex.DARK_SURFACE_BRIGHT),
    surfaceContainer = Color(OliveColorHex.DARK_SURFACE_CONTAINER),
    surfaceContainerHigh = Color(OliveColorHex.DARK_SURFACE_CONTAINER_HIGH),
    surfaceContainerHighest = Color(OliveColorHex.DARK_SURFACE_CONTAINER_HIGHEST),
    surfaceContainerLow = Color(OliveColorHex.DARK_SURFACE_CONTAINER_LOW),
    surfaceContainerLowest = Color(OliveColorHex.DARK_SURFACE_CONTAINER_LOWEST),
    surfaceDim = Color(OliveColorHex.DARK_SURFACE_DIM),
)

/**
 * Spacing tokens from olive_moss_reference_3_design_system.md lines 168-179
 * and ARCHITECTURE.md line 157.
 */
object OliveSpacing {
    const val XS_DP: Int = 4            // line 172 (gutter-xs: 4px)
    const val SM_DP: Int = 8            // line 173 (gutter-sm: 8px)
    const val MD_DP: Int = 16           // line 174 (gutter-md: 16px)
    const val LG_DP: Int = 24           // line 175 (gutter-lg: 24px)
    const val XL_DP: Int = 32           // line 176 (gutter-xl: 32px)
    const val SECTION_DP: Int = 24      // line 177 (section: 24px)
    const val PAGE_MARGIN_DP: Int = 20  // line 178 (page-margin: 20px)
    const val TOUCH_MIN_DP: Int = 48    // line 168 (48px-56px touch targets)
    const val TOUCH_LARGE_DP: Int = 56  // line 168 (48px-56px touch targets)

    val xs: Dp = XS_DP.dp
    val sm: Dp = SM_DP.dp
    val md: Dp = MD_DP.dp
    val lg: Dp = LG_DP.dp
    val xl: Dp = XL_DP.dp
    val section: Dp = SECTION_DP.dp
    val pageMargin: Dp = PAGE_MARGIN_DP.dp
    val touchMin: Dp = TOUCH_MIN_DP.dp
    val touchLarge: Dp = TOUCH_LARGE_DP.dp
}

/**
 * Shape tokens from olive_moss_reference_3_design_system.md lines 187-197
 * and ARCHITECTURE.md line 158.
 */
object OliveShapeTokens {
    const val SM_DP: Int = 8        // line 191 (sm: 8px)
    const val MD_DP: Int = 12       // lines 192-193 (DEFAULT/md: 12px)
    const val LG_DP: Int = 16       // line 194 (lg: 16px, medicine cards)
    const val XL_DP: Int = 20       // line 195 (xl: 20px, hero banners)
    const val FULL_DP: Int = 9999   // line 196 (full: 9999px, pills & dock)

    val sm: RoundedCornerShape = RoundedCornerShape(SM_DP.dp)
    val md: RoundedCornerShape = RoundedCornerShape(MD_DP.dp)
    val lg: RoundedCornerShape = RoundedCornerShape(LG_DP.dp)
    val xl: RoundedCornerShape = RoundedCornerShape(XL_DP.dp)
    val full: RoundedCornerShape = RoundedCornerShape(FULL_DP.dp)
}

val OliveShapes: Shapes = Shapes(
    extraSmall = OliveShapeTokens.sm,
    small = OliveShapeTokens.sm,
    medium = OliveShapeTokens.md,
    large = OliveShapeTokens.lg,
    extraLarge = OliveShapeTokens.xl,
)

/**
 * Tonal elevation policy from olive_moss_reference_3_design_system.md line 183:
 * flat 0.dp tonal separation over #FFFFFF / #12140F canvas.
 */
object OliveElevation {
    val flat: Dp = 0.dp
    val dock: Dp = 0.dp
}

/**
 * Motion timing from olive_moss_reference_3_design_system.md lines 204-217.
 */
object OliveMotion {
    const val STATE_CHANGE_MS: Int = 120   // line 206 (ease-out)
    const val SURFACE_ENTER_MS: Int = 200  // line 210 (cubic-bezier(0.2, 0, 0, 1))
    const val SURFACE_EXIT_MS: Int = 150   // line 214 (cubic-bezier(0.3, 0, 1, 1))
}

/**
 * Raw numeric typography scale values from olive_moss_reference_3_design_system.md lines 103-164.
 */
@Immutable
data class OliveTypeSpec(
    val sizeSp: Float,
    val lineHeightSp: Float,
    val letterSpacingSp: Float,
    val weightValue: Int,
) {
    val fontWeight: FontWeight get() = FontWeight(weightValue)
}

object OliveTypeScale {
    val displayLarge = OliveTypeSpec(34f, 42f, -0.5f, 700)       // lines 104-109
    val displayLargeMobile = OliveTypeSpec(26f, 34f, -0.25f, 700) // lines 110-115
    val headlineLarge = OliveTypeSpec(22f, 28f, -0.25f, 700)      // lines 116-121
    val headlineMedium = OliveTypeSpec(19f, 26f, 0f, 700)         // lines 122-127
    val titleLarge = OliveTypeSpec(17f, 24f, 0f, 600)             // lines 128-133
    val titleMedium = OliveTypeSpec(15f, 22f, 0f, 600)            // lines 134-139
    val bodyLarge = OliveTypeSpec(16f, 24f, 0f, 400)              // lines 140-145
    val bodyMedium = OliveTypeSpec(14f, 20f, 0.1f, 400)           // lines 146-151
    val labelLarge = OliveTypeSpec(15f, 20f, 0.1f, 600)           // lines 152-157
    val labelSmall = OliveTypeSpec(12f, 16f, 0.4f, 500)           // lines 158-163
}

val LocalOliveExtendedColors = staticCompositionLocalOf { OliveExtendedColors() }
