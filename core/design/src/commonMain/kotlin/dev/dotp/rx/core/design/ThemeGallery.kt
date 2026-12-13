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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import dev.dotp.rx.core.design.resources.action_cancel
import dev.dotp.rx.core.design.resources.action_confirm
import dev.dotp.rx.core.design.resources.btn_disabled
import dev.dotp.rx.core.design.resources.btn_filled
import dev.dotp.rx.core.design.resources.btn_outlined
import dev.dotp.rx.core.design.resources.btn_text
import dev.dotp.rx.core.design.resources.card_subtitle
import dev.dotp.rx.core.design.resources.card_title
import dev.dotp.rx.core.design.resources.chip_all
import dev.dotp.rx.core.design.resources.chip_rx
import dev.dotp.rx.core.design.resources.control_dark_mode
import dev.dotp.rx.core.design.resources.control_font_label
import dev.dotp.rx.core.design.resources.control_rtl_layout
import dev.dotp.rx.core.design.resources.dock_account
import dev.dotp.rx.core.design.resources.dock_cart
import dev.dotp.rx.core.design.resources.dock_home
import dev.dotp.rx.core.design.resources.dock_orders
import dev.dotp.rx.core.design.resources.field_placeholder
import dev.dotp.rx.core.design.resources.font_cairo
import dev.dotp.rx.core.design.resources.font_cairo_fallback_note
import dev.dotp.rx.core.design.resources.font_jakarta
import dev.dotp.rx.core.design.resources.font_plex_arabic
import dev.dotp.rx.core.design.resources.font_system
import dev.dotp.rx.core.design.resources.gallery_banner_message
import dev.dotp.rx.core.design.resources.gallery_banner_title
import dev.dotp.rx.core.design.resources.gallery_empty_message
import dev.dotp.rx.core.design.resources.gallery_empty_title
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
import dev.dotp.rx.core.design.resources.section_states
import dev.dotp.rx.core.design.resources.section_text_field
import dev.dotp.rx.core.design.resources.section_typography
import dev.dotp.rx.core.design.resources.section_adaptive_nav
import dev.dotp.rx.core.design.resources.adaptive_preview_compact
import dev.dotp.rx.core.design.resources.adaptive_preview_medium
import dev.dotp.rx.core.design.resources.adaptive_preview_expanded
import dev.dotp.rx.core.design.resources.adaptive_sample_content
import dev.dotp.rx.core.design.resources.status_awaiting_customer
import dev.dotp.rx.core.design.resources.status_preparing
import dev.dotp.rx.core.design.resources.status_sent
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.design.resources.status_under_review
import dev.dotp.rx.core.model.OrderStatus
import org.jetbrains.compose.resources.stringResource

/**
 * Interactive design-system gallery for inspecting Olive Moss tokens,
 * light/dark modes, LTR/RTL direction, Arabic + Latin fonts, and shared UI kit components.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeGallery(modifier: Modifier = Modifier) {
    var darkTheme by remember { mutableStateOf(false) }
    var isRtl by remember { mutableStateOf(false) }
    var fontChoice by remember { mutableStateOf(AppFontChoice.PLEX_ARABIC) }
    var showSampleDialog by remember { mutableStateOf(false) }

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
                topBar = {
                    OliveTopBar(
                        title = stringResource(Res.string.gallery_title),
                        subtitle = stringResource(Res.string.gallery_subtitle),
                    )
                },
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
                    ButtonsSection(onOpenDialog = { showSampleDialog = true })
                    ChipsSection()
                    CardsAndStepperSection()
                    TextFieldSection()
                    StatesAndTimelineSection()
                    FloatingCharcoalDockSection()
                    ShapesSection()
                    SharedPreferencesAndCardsPreviewSection()

                    Spacer(modifier = Modifier.height(OliveSpacing.lg))
                }
            }

            if (showSampleDialog) {
                ConfirmDialog(
                    title = stringResource(Res.string.btn_filled),
                    message = stringResource(Res.string.gallery_banner_message),
                    confirmLabel = stringResource(Res.string.action_confirm),
                    dismissLabel = stringResource(Res.string.action_cancel),
                    onConfirm = { showSampleDialog = false },
                    onDismiss = { showSampleDialog = false },
                )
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
                InfoBanner(
                    message = stringResource(Res.string.font_cairo_fallback_note),
                    tone = BannerTone.WARNING,
                )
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
        SectionHeader(title = stringResource(Res.string.section_colors))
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
        SectionHeader(title = stringResource(Res.string.section_typography))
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
                PriceText(
                    piastres = 14550L,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(Res.string.sample_arabic_price),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonsSection(
    onOpenDialog: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(
            title = stringResource(Res.string.section_buttons),
            actionText = stringResource(Res.string.btn_text),
            onActionClick = onOpenDialog,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            PrimaryButton(
                text = stringResource(Res.string.btn_filled),
                onClick = onOpenDialog,
                leadingIcon = OliveIcons.Check,
            )
            SecondaryButton(
                text = stringResource(Res.string.btn_outlined),
                onClick = {},
                leadingIcon = OliveIcons.Upload,
            )
            TextAction(
                text = stringResource(Res.string.btn_text),
                onClick = onOpenDialog,
            )
            PrimaryButton(
                text = stringResource(Res.string.btn_disabled),
                onClick = {},
                enabled = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsSection() {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_chips))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            OrderStatus.entries.forEach { status ->
                OrderStatusChip(status = status)
            }
        }
    }
}

@Composable
private fun CardsAndStepperSection() {
    var qty by remember { mutableIntStateOf(2) }
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_cards))
        ProductCard(
            nameAr = "أوجمنتين ١ جم",
            nameEn = stringResource(Res.string.card_title),
            strength = "875mg/125mg",
            dosageForm = stringResource(Res.string.card_subtitle),
            pricePiastres = 15400L,
            unitLabel = "Box • 14 tablets",
            requiresPrescription = true,
            quantityInCart = qty,
            onAddToCart = { qty += 1 },
            onDecrementCart = { if (qty > 0) qty -= 1 },
            onClick = {},
        )
    }
}

@Composable
private fun TextFieldSection() {
    var query by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_text_field))
        SearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(Res.string.field_placeholder),
        )
    }
}

@Composable
private fun StatesAndTimelineSection() {
    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_states))
        InfoBanner(
            title = stringResource(Res.string.gallery_banner_title),
            message = stringResource(Res.string.gallery_banner_message),
            tone = BannerTone.INFO,
        )
        Surface(
            shape = OliveShapeTokens.lg,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            VerticalStepperTimeline(
                modifier = Modifier.padding(OliveSpacing.md),
                steps = listOf(
                    TimelineStep(
                        title = stringResource(Res.string.status_sent),
                        subtitle = "RX-0001",
                        timestamp = "10:02",
                        state = TimelineStepState.COMPLETED,
                    ),
                    TimelineStep(
                        title = stringResource(Res.string.status_under_review),
                        subtitle = "Pharmacist checking stock",
                        timestamp = "10:04",
                        state = TimelineStepState.COMPLETED,
                    ),
                    TimelineStep(
                        title = stringResource(Res.string.status_awaiting_customer),
                        subtitle = "1 alternative proposed",
                        timestamp = "10:06",
                        state = TimelineStepState.CURRENT,
                    ),
                    TimelineStep(
                        title = stringResource(Res.string.status_preparing),
                        state = TimelineStepState.UPCOMING,
                    ),
                ),
            )
        }
        EmptyState(
            title = stringResource(Res.string.gallery_empty_title),
            message = stringResource(Res.string.gallery_empty_message),
        )
        ErrorState(
            message = stringResource(Res.string.gallery_banner_message),
            onRetry = {},
        )
        LoadingState()
    }
}

@Composable
private fun FloatingCharcoalDockSection() {
    var activeKey by remember { mutableStateOf("home") }
    val dockItems = listOf(
        DockItem("home", stringResource(Res.string.dock_home), OliveIcons.Home),
        DockItem("orders", stringResource(Res.string.dock_orders), OliveIcons.Orders, badgeCount = 1),
        DockItem("cart", stringResource(Res.string.dock_cart), OliveIcons.Cart, badgeCount = 2),
        DockItem("account", stringResource(Res.string.dock_account), OliveIcons.Account),
    )

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_bottom_bar))
        FloatingDock(
            items = dockItems,
            selectedKey = activeKey,
            onSelect = { activeKey = it },
        )
    }
}

@Composable
private fun AdaptiveNavScaffoldSection() {
    var previewSizeClass by remember { mutableStateOf(WindowSizeClass.EXPANDED) }
    var activeNavKey by remember { mutableStateOf("orders") }

    val navItems = listOf(
        AdaptiveNavItem("orders", stringResource(Res.string.dock_orders), OliveIcons.Orders, badgeCount = 3),
        AdaptiveNavItem("products", stringResource(Res.string.dock_cart), OliveIcons.Medication),
        AdaptiveNavItem("account", stringResource(Res.string.dock_account), OliveIcons.Account),
    )

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        SectionHeader(title = stringResource(Res.string.section_adaptive_nav))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            OliveChoiceChip(
                label = stringResource(Res.string.adaptive_preview_compact),
                selected = previewSizeClass == WindowSizeClass.COMPACT,
                onClick = { previewSizeClass = WindowSizeClass.COMPACT },
            )
            OliveChoiceChip(
                label = stringResource(Res.string.adaptive_preview_medium),
                selected = previewSizeClass == WindowSizeClass.MEDIUM,
                onClick = { previewSizeClass = WindowSizeClass.MEDIUM },
            )
            OliveChoiceChip(
                label = stringResource(Res.string.adaptive_preview_expanded),
                selected = previewSizeClass == WindowSizeClass.EXPANDED,
                onClick = { previewSizeClass = WindowSizeClass.EXPANDED },
            )
        }

        Surface(
            shape = OliveShapeTokens.lg,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
        ) {
            AdaptiveNavScaffold(
                items = navItems,
                selectedKey = activeNavKey,
                onSelect = { activeNavKey = it },
                overrideSizeClass = previewSizeClass,
                header = {
                    Row(
                        modifier = Modifier.padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    ) {
                        Icon(
                            imageVector = OliveIcons.Medication,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "Rx Pharmacy",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                topBar = {
                    OliveTopBar(
                        title = activeNavKey.replaceFirstChar { it.uppercase() },
                        subtitle = "Adaptive preview (${previewSizeClass.name})",
                    )
                },
            ) { sizeClass ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(OliveSpacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.adaptive_sample_content, activeNavKey),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
        SectionHeader(title = stringResource(Res.string.section_shapes))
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

@Composable
private fun SharedPreferencesAndCardsPreviewSection() {
    var previewSettings by remember { mutableStateOf(UserSettings()) }
    var selectedOption by remember { mutableIntStateOf(0) }
    var signedRef by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
        CountdownBadge(text = "14:22", tone = BannerTone.WARNING)
        Row(horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
            OliveChoiceChip(
                label = stringResource(Res.string.chip_all),
                selected = selectedOption == 0,
                onClick = { selectedOption = 0 },
            )
            OliveChoiceChip(
                label = stringResource(Res.string.chip_rx),
                selected = selectedOption == 1,
                onClick = { selectedOption = 1 },
            )
        }
        SelectableOptionCard(
            title = stringResource(Res.string.status_preparing),
            subtitle = stringResource(Res.string.card_subtitle),
            leadingIcon = OliveIcons.Delivery,
            selected = selectedOption == 0,
            onClick = { selectedOption = 0 },
        )
        PrescriptionPlaceholderCard(
            label = "rx_demo_01.jpg",
            canView = true,
            signedReference = signedRef,
            onViewClick = { signedRef = "signed://private/demo/rx_demo_01.jpg" },
        )
        UserPreferencesSection(
            settings = previewSettings,
            onSelectThemeMode = { mode ->
                previewSettings = previewSettings.copy(themeMode = mode)
            },
            onSelectFontPreference = { font ->
                previewSettings = previewSettings.copy(fontPreference = font)
            },
        )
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
