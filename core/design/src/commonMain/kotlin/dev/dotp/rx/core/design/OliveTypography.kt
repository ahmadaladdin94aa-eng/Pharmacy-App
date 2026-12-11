package dev.dotp.rx.core.design

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.design.resources.Res
import dev.dotp.rx.core.design.resources.ibm_plex_sans_arabic_bold
import dev.dotp.rx.core.design.resources.ibm_plex_sans_arabic_medium
import dev.dotp.rx.core.design.resources.ibm_plex_sans_arabic_regular
import dev.dotp.rx.core.design.resources.ibm_plex_sans_arabic_semibold
import dev.dotp.rx.core.design.resources.plus_jakarta_sans_bold
import dev.dotp.rx.core.design.resources.plus_jakarta_sans_medium
import dev.dotp.rx.core.design.resources.plus_jakarta_sans_regular
import dev.dotp.rx.core.design.resources.plus_jakarta_sans_semibold
import dev.dotp.rx.core.design.resources.spline_sans_mono_medium
import dev.dotp.rx.core.design.resources.spline_sans_mono_regular
import org.jetbrains.compose.resources.Font

enum class AppFontChoice {
    PLEX_ARABIC,
    CAIRO,
    JAKARTA,
    SYSTEM,
}

fun FontPreference.toAppFontChoice(): AppFontChoice = when (this) {
    FontPreference.PLEX_ARABIC -> AppFontChoice.PLEX_ARABIC
    FontPreference.CAIRO -> AppFontChoice.CAIRO
    FontPreference.JAKARTA -> AppFontChoice.JAKARTA
    FontPreference.SYSTEM -> AppFontChoice.SYSTEM
}

@Immutable
data class OliveFontFamilies(
    val ui: FontFamily,
    val mono: FontFamily,
    val isCairoFallback: Boolean,
)

/**
 * Resolves bundled static TTF font families from composeResources.
 *
 * Cairo static TTFs (cairo_regular/medium/semibold/bold.ttf) are currently BLOCKED upstream
 * (only variable font Cairo[slnt,wght].ttf is published), so AppFontChoice.CAIRO falls back
 * cleanly to system SansSerif until static Cairo TTFs are available.
 */
@Composable
fun rememberOliveFontFamilies(choice: AppFontChoice): OliveFontFamilies {
    val monoRegular = Font(Res.font.spline_sans_mono_regular, FontWeight.Normal)
    val monoMedium = Font(Res.font.spline_sans_mono_medium, FontWeight.Medium)
    val monoFamily = remember(monoRegular, monoMedium) {
        FontFamily(monoRegular, monoMedium)
    }

    return when (choice) {
        AppFontChoice.PLEX_ARABIC -> {
            val regular = Font(Res.font.ibm_plex_sans_arabic_regular, FontWeight.Normal)
            val medium = Font(Res.font.ibm_plex_sans_arabic_medium, FontWeight.Medium)
            val semiBold = Font(Res.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold)
            val bold = Font(Res.font.ibm_plex_sans_arabic_bold, FontWeight.Bold)
            remember(regular, medium, semiBold, bold, monoFamily) {
                OliveFontFamilies(
                    ui = FontFamily(regular, medium, semiBold, bold),
                    mono = monoFamily,
                    isCairoFallback = false,
                )
            }
        }

        AppFontChoice.JAKARTA -> {
            val regular = Font(Res.font.plus_jakarta_sans_regular, FontWeight.Normal)
            val medium = Font(Res.font.plus_jakarta_sans_medium, FontWeight.Medium)
            val semiBold = Font(Res.font.plus_jakarta_sans_semibold, FontWeight.SemiBold)
            val bold = Font(Res.font.plus_jakarta_sans_bold, FontWeight.Bold)
            remember(regular, medium, semiBold, bold, monoFamily) {
                OliveFontFamilies(
                    ui = FontFamily(regular, medium, semiBold, bold),
                    mono = monoFamily,
                    isCairoFallback = false,
                )
            }
        }

        AppFontChoice.CAIRO -> {
            remember(monoFamily) {
                OliveFontFamilies(
                    ui = FontFamily.SansSerif,
                    mono = monoFamily,
                    isCairoFallback = true,
                )
            }
        }

        AppFontChoice.SYSTEM -> {
            remember(monoFamily) {
                OliveFontFamilies(
                    ui = FontFamily.SansSerif,
                    mono = FontFamily.Monospace,
                    isCairoFallback = false,
                )
            }
        }
    }
}

private fun OliveTypeSpec.toTextStyle(
    fontFamily: FontFamily,
    fontFeatureSettings: String? = null,
): TextStyle = TextStyle(
    fontFamily = fontFamily,
    fontWeight = fontWeight,
    fontSize = sizeSp.sp,
    lineHeight = lineHeightSp.sp,
    letterSpacing = letterSpacingSp.sp,
    fontFeatureSettings = fontFeatureSettings,
)

/**
 * Builds Material 3 [Typography] mapped directly to [OliveTypeScale] tokens
 * (olive_moss_reference_3_design_system.md lines 103-164).
 */
fun oliveTypography(
    fontFamilies: OliveFontFamilies,
    compactMobileDisplay: Boolean = false,
): Typography {
    val displaySpec = if (compactMobileDisplay) {
        OliveTypeScale.displayLargeMobile
    } else {
        OliveTypeScale.displayLarge
    }
    return Typography(
        displayLarge = displaySpec.toTextStyle(fontFamilies.ui),
        displayMedium = OliveTypeScale.displayLargeMobile.toTextStyle(fontFamilies.ui),
        headlineLarge = OliveTypeScale.headlineLarge.toTextStyle(fontFamilies.ui),
        headlineMedium = OliveTypeScale.headlineMedium.toTextStyle(fontFamilies.ui),
        titleLarge = OliveTypeScale.titleLarge.toTextStyle(fontFamilies.ui),
        titleMedium = OliveTypeScale.titleMedium.toTextStyle(fontFamilies.ui),
        bodyLarge = OliveTypeScale.bodyLarge.toTextStyle(fontFamilies.ui),
        bodyMedium = OliveTypeScale.bodyMedium.toTextStyle(fontFamilies.ui),
        labelLarge = OliveTypeScale.labelLarge.toTextStyle(fontFamilies.ui),
        labelSmall = OliveTypeScale.labelSmall.toTextStyle(
            fontFamily = fontFamilies.mono,
            fontFeatureSettings = "tnum",
        ),
    )
}

/**
 * Tabular numeral helper for EGP amounts, order IDs, and badges (ARCHITECTURE.md line 156).
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
