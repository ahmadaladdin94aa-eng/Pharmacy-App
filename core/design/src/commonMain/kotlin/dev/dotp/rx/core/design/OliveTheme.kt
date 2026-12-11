package dev.dotp.rx.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import dev.dotp.rx.core.common.ThemeModePreference

@Composable
fun rememberIsDarkTheme(preference: ThemeModePreference): Boolean = when (preference) {
    ThemeModePreference.SYSTEM -> isSystemInDarkTheme()
    ThemeModePreference.LIGHT -> false
    ThemeModePreference.DARK -> true
}

/**
 * Olive Moss Material 3 theme (ARCHITECTURE.md section 8).
 *
 * Accepts an optional [brandOverride] for white-label pharmacy builds (Phase 6)
 * without requiring domain model dependencies in :core:design.
 */
@Composable
fun OliveMossTheme(
    darkTheme: Boolean = false,
    fontChoice: AppFontChoice = AppFontChoice.PLEX_ARABIC,
    compactMobileDisplay: Boolean = false,
    brandOverride: OliveBrandOverride? = null,
    content: @Composable () -> Unit,
) {
    val baseScheme = if (darkTheme) OliveDarkColorScheme else OliveLightColorScheme
    val colorScheme = remember(baseScheme, darkTheme, brandOverride) {
        applyBrandOverride(baseScheme, darkTheme, brandOverride)
    }

    val extendedColors = remember(darkTheme, brandOverride) {
        val baseExtended = OliveExtendedColors()
        if (brandOverride != null && !darkTheme) {
            baseExtended.copy(brandOlive = brandOverride.lightPrimary)
        } else {
            baseExtended
        }
    }

    val fontFamilies = rememberOliveFontFamilies(fontChoice)
    val typography = remember(fontFamilies, compactMobileDisplay) {
        oliveTypography(fontFamilies, compactMobileDisplay)
    }

    CompositionLocalProvider(LocalOliveExtendedColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = OliveShapes,
            content = content,
        )
    }
}

private fun applyBrandOverride(
    base: ColorScheme,
    darkTheme: Boolean,
    override: OliveBrandOverride?,
): ColorScheme {
    if (override == null) return base
    return if (darkTheme) {
        val primary: Color = override.darkPrimary ?: base.primary
        base.copy(
            primary = primary,
            onPrimary = override.darkOnPrimary ?: base.onPrimary,
            primaryContainer = override.darkPrimaryContainer ?: base.primaryContainer,
            onPrimaryContainer = override.darkOnPrimaryContainer ?: base.onPrimaryContainer,
            surfaceTint = primary,
        )
    } else {
        base.copy(
            primary = override.lightPrimary,
            onPrimary = override.lightOnPrimary,
            primaryContainer = override.lightPrimaryContainer,
            onPrimaryContainer = override.lightOnPrimaryContainer,
            surfaceTint = override.lightPrimary,
        )
    }
}

object OliveTheme {
    val extendedColors: OliveExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalOliveExtendedColors.current
}
