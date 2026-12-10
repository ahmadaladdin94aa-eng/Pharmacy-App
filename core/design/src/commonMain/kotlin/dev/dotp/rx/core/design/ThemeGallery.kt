package dev.dotp.rx.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.dotp.rx.core.design.resources.Res
import dev.dotp.rx.core.design.resources.btn_disabled
import dev.dotp.rx.core.design.resources.btn_filled
import dev.dotp.rx.core.design.resources.btn_outlined
import dev.dotp.rx.core.design.resources.btn_text
import dev.dotp.rx.core.design.resources.card_price
import dev.dotp.rx.core.design.resources.card_subtitle
import dev.dotp.rx.core.design.resources.card_title
import dev.dotp.rx.core.design.resources.chip_active
import dev.dotp.rx.core.design.resources.chip_all
import dev.dotp.rx.core.design.resources.chip_rx
import dev.dotp.rx.core.design.resources.control_dark_mode
import dev.dotp.rx.core.design.resources.control_font_label
import dev.dotp.rx.core.design.resources.control_rtl_layout
import dev.dotp.rx.core.design.resources.dock_cart
import dev.dotp.rx.core.design.resources.dock_home
import dev.dotp.rx.core.design.resources.dock_orders
import dev.dotp.rx.core.design.resources.field_label
import dev.dotp.rx.core.design.resources.field_placeholder
import dev.dotp.rx.core.design.resources.font_cairo
import dev.dotp.rx.core.design.resources.font_cairo_fallback_note
import dev.dotp.rx.core.design.resources.font_jakarta
import dev.dotp.rx.core.design.resources.font_plex_arabic
import dev.dotp.rx.core.design.resources.font_system
import dev.dotp.rx.core.design.resources.gallery_subtitle
import dev.dotp.rx.core.design.resources.gallery_title
import dev.dotp.rx.core.design.resources.sample_arabic_body
import dev.dotp.rx.core.design.resources.sample_arabic_headline
import dev.dotp.rx.core.design.resources.sample_arabic_price
import dev.dotp.rx.core.design.resources.sample_english_body
import dev.dotp.rx.core.design.resources.sample_english_headline
import dev.dotp.rx.core.design.resources.section_bottom_bar
import dev.dotp.rx.core.design.resources.section_buttons
import dev.dotp.rx.core.design.resources.section_cards
import dev.dotp.rx.core.design.resources.section_chips
import dev.dotp.rx.core.design.resources.section_colors
import dev.dotp.rx.core.design.resources.section_shapes
import dev.dotp.rx.core.design.resources.section_text_field
import dev.dotp.rx.core.design.resources.section_typography
import org.jetbrains.compose.resources.stringResource

/**
 * Interactive design-system gallery for inspecting Olive Moss tokens,
 * light/dark modes, LTR/RTL direction, and Arabic + Latin fonts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeGallery(modifier: Modifier = Modifier) {
    var darkTheme by remember { mutableStateOf(false) }
    var isRtl by remember { mutableStateOf(false) }
    var fontChoice by remember { mutableStateOf(AppFontChoice.PLEX_ARABIC) }

    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    OliveMossTheme(
        darkTheme = darkTheme,
        fontChoice = fontChoice,
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Scaffold(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .safeDrawingPadding(),
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = OliveSpacing.pageMargin,
                            vertical = OliveSpacing.md,
                        ),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.section),
                ) {
                    GalleryHeader(
                        darkTheme = darkTheme,
                        onDarkThemeChange = { darkTheme = it },
                        isRtl = isRtl,
                        onRtlChange = { isRtl = it },
                        fontChoice = fontChoice,
                        onFontChoiceChange = { fontChoice = it },
                    )

                    ColorRolesSection()
                    TypographySection()
                    ButtonsSection()
                    ChipsSection()
                    CardsAndListRowSection()
                    TextFieldSection()
                    FloatingCharcoalDockSection()
                    ShapesSection()

                    Spacer(modifier = Modifier.height(OliveSpacing.lg))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalleryHeader(
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    isRtl: Boolean,
    onRtlChange: (Boolean) -> Unit,
    fontChoice: AppFontChoice,
    onFontChoiceChange: (AppFontChoice) -> Unit,
) {
    Surface(
        shape = OliveShapeTokens.xl,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = OliveElevation.flat,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.gallery_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(Res.string.gallery_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = OliveSpacing.touchMin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.control_dark_mode),
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(
                    checked = darkTheme,
                    onCheckedChange = onDarkThemeChange,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = OliveSpacing.touchMin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.control_rtl_layout),
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(
                    checked = isRtl,
                    onCheckedChange = onRtlChange,
                )
            }

            Text(
                text = stringResource(Res.string.control_font_label),
                style = MaterialTheme.typography.titleMedium,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                FontOptionChip(
                    label = stringResource(Res.string.font_plex_arabic),
                    selected = fontChoice == AppFontChoice.PLEX_ARABIC,
                    onClick = { onFontChoiceChange(AppFontChoice.PLEX_ARABIC) },
                )
                FontOptionChip(
                    label = stringResource(Res.string.font_cairo),
                    selected = fontChoice == AppFontChoice.CAIRO,
                    onClick = { onFontChoiceChange(AppFontChoice.CAIRO) },
                )
                FontOptionChip(
                    label = stringResource(Res.string.font_jakarta),
                    selected = fontChoice == AppFontChoice.JAKARTA,
                    onClick = { onFontChoiceChange(AppFontChoice.JAKARTA) },
                )
                FontOptionChip(
                    label = stringResource(Res.string.font_system),
                    selected = fontChoice == AppFontChoice.SYSTEM,
                    onClick = { onFontChoiceChange(AppFontChoice.SYSTEM) },
                )
            }

            if (fontChoice == AppFontChoice.CAIRO) {
                Surface(
                    shape = OliveShapeTokens.md,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = stringResource(Res.string.font_cairo_fallback_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(OliveSpacing.sm),
                    )
                }
            }
        }
    }
}

@Composable
private fun FontOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = OliveShapeTokens.full,
        label = { Text(text = label, style = MaterialTheme.typography.bodyMedium) },
        modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun ColorRolesSection() {
    val scheme = MaterialTheme.colorScheme
    val ext = OliveTheme.extendedColors
    val swatches = listOf(
        Triple("primary", scheme.primary, scheme.onPrimary),
        Triple("primaryContainer", scheme.primaryContainer, scheme.onPrimaryContainer),
        Triple("secondaryContainer", scheme.secondaryContainer, scheme.onSecondaryContainer),
        Triple("tertiary", scheme.tertiary, scheme.onTertiary),
        Triple("success", ext.success, ext.onSuccess),
        Triple("error", scheme.error, scheme.onError),
        Triple("background", scheme.background, scheme.onBackground),
        Triple("surfaceContainerLow", scheme.surfaceContainerLow, scheme.onSurface),
        Triple("surfaceContainer", scheme.surfaceContainer, scheme.onSurface),
        Triple("inverseSurface", scheme.inverseSurface, scheme.inverseOnSurface),
    )

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_colors))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            swatches.forEach { (name, bg, fg) ->
                Surface(
                    shape = OliveShapeTokens.md,
                    color = bg,
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier.width(136.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(OliveSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
                            color = fg,
                        )
                        Text(
                            text = formatHex(bg),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypographySection() {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_typography))
        Surface(
            shape = OliveShapeTokens.lg,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                Text(
                    text = "displayLarge • 34sp",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.sample_english_headline),
                    style = MaterialTheme.typography.displayLarge,
                )
                Text(
                    text = stringResource(Res.string.sample_arabic_headline),
                    style = MaterialTheme.typography.headlineLarge,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = stringResource(Res.string.sample_arabic_body),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(Res.string.sample_english_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(Res.string.sample_arabic_price),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonsSection() {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_buttons))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Button(
                onClick = {},
                shape = OliveShapeTokens.full,
                contentPadding = PaddingValues(horizontal = OliveSpacing.lg, vertical = OliveSpacing.sm),
                modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
            ) {
                Text(
                    text = stringResource(Res.string.btn_filled),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            OutlinedButton(
                onClick = {},
                shape = OliveShapeTokens.full,
                contentPadding = PaddingValues(horizontal = OliveSpacing.lg, vertical = OliveSpacing.sm),
                modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
            ) {
                Text(
                    text = stringResource(Res.string.btn_outlined),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            TextButton(
                onClick = {},
                shape = OliveShapeTokens.full,
                modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
            ) {
                Text(
                    text = stringResource(Res.string.btn_text),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Button(
                onClick = {},
                enabled = false,
                shape = OliveShapeTokens.full,
                modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
            ) {
                Text(
                    text = stringResource(Res.string.btn_disabled),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsSection() {
    var selectedIndex by remember { mutableIntStateOf(0) }
    val labels = listOf(
        stringResource(Res.string.chip_all),
        stringResource(Res.string.chip_active),
        stringResource(Res.string.chip_rx),
    )

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_chips))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
            labels.forEachIndexed { index, label ->
                FilterChip(
                    selected = selectedIndex == index,
                    onClick = { selectedIndex = index },
                    shape = OliveShapeTokens.full,
                    modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
                    label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CardsAndListRowSection() {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_cards))
        Surface(
            shape = OliveShapeTokens.lg,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = OliveElevation.flat,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(OliveSpacing.md),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(OliveShapeTokens.md)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Rx",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    Text(
                        text = stringResource(Res.string.card_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(Res.string.card_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = OliveShapeTokens.sm,
                    color = OliveTheme.extendedColors.successContainer,
                ) {
                    Text(
                        text = stringResource(Res.string.card_price),
                        style = MaterialTheme.typography.labelSmall,
                        color = OliveTheme.extendedColors.onSuccessContainer,
                        modifier = Modifier.padding(
                            horizontal = OliveSpacing.sm,
                            vertical = OliveSpacing.xs,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextFieldSection() {
    var query by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_text_field))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            shape = OliveShapeTokens.md,
            singleLine = true,
            label = { Text(stringResource(Res.string.field_label)) },
            placeholder = { Text(stringResource(Res.string.field_placeholder)) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = OliveSpacing.touchLarge),
        )
    }
}

@Composable
private fun FloatingCharcoalDockSection() {
    var activeTab by remember { mutableIntStateOf(0) }
    val ext = OliveTheme.extendedColors
    val items = listOf(
        stringResource(Res.string.dock_home),
        stringResource(Res.string.dock_orders),
        stringResource(Res.string.dock_cart),
    )

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_bottom_bar))
        Surface(
            shape = OliveShapeTokens.full,
            color = ext.dockSurface,
            tonalElevation = OliveElevation.dock,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(OliveSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                items.forEachIndexed { index, label ->
                    val selected = activeTab == index
                    Surface(
                        onClick = { activeTab = index },
                        shape = OliveShapeTokens.full,
                        color = if (selected) ext.dockActiveContainer else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = OliveSpacing.touchMin),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = OliveSpacing.sm),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) ext.dockActiveContent else ext.dockInactiveContent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShapesSection() {
    val shapes = listOf(
        "sm 8dp" to OliveShapeTokens.sm,
        "md 12dp" to OliveShapeTokens.md,
        "lg 16dp" to OliveShapeTokens.lg,
        "xl 20dp" to OliveShapeTokens.xl,
        "full 9999dp" to OliveShapeTokens.full,
    )
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeading(stringResource(Res.string.section_shapes))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            shapes.forEach { (label, shape: RoundedCornerShape) ->
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 56.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

private fun formatHex(color: Color): String {
    val argb = ((color.alpha * 255f + 0.5f).toInt() shl 24) or
        ((color.red * 255f + 0.5f).toInt() shl 16) or
        ((color.green * 255f + 0.5f).toInt() shl 8) or
        (color.blue * 255f + 0.5f).toInt()
    val hex = argb.toUInt().toString(16).uppercase().padStart(8, '0')
    return "#${hex.substring(2)}"
}

@Preview
@Composable
private fun ThemeGalleryPreview() {
    ThemeGallery()
}
