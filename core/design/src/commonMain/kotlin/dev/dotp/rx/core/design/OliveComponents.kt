package dev.dotp.rx.core.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.dotp.rx.core.common.CurrencyDisplay
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.design.resources.Res
import dev.dotp.rx.core.design.resources.action_add_to_cart
import dev.dotp.rx.core.design.resources.action_back
import dev.dotp.rx.core.design.resources.action_cancel
import dev.dotp.rx.core.design.resources.action_clear_search
import dev.dotp.rx.core.design.resources.action_decrease_qty
import dev.dotp.rx.core.design.resources.action_increase_qty
import dev.dotp.rx.core.design.resources.action_retry
import dev.dotp.rx.core.design.resources.badge_rx_required
import dev.dotp.rx.core.design.resources.control_font_label
import dev.dotp.rx.core.design.resources.error_default_title
import dev.dotp.rx.core.design.resources.font_cairo
import dev.dotp.rx.core.design.resources.font_cairo_fallback_note
import dev.dotp.rx.core.design.resources.font_jakarta
import dev.dotp.rx.core.design.resources.font_plex_arabic
import dev.dotp.rx.core.design.resources.font_system
import dev.dotp.rx.core.design.resources.loading_default
import dev.dotp.rx.core.design.resources.rx_card_audit_note
import dev.dotp.rx.core.design.resources.rx_card_locked
import dev.dotp.rx.core.design.resources.rx_card_title
import dev.dotp.rx.core.design.resources.rx_card_view
import dev.dotp.rx.core.design.resources.settings_appearance_title
import dev.dotp.rx.core.design.resources.settings_language_label
import dev.dotp.rx.core.design.resources.settings_language_os_note
import dev.dotp.rx.core.design.resources.settings_theme_dark
import dev.dotp.rx.core.design.resources.settings_theme_label
import dev.dotp.rx.core.design.resources.settings_theme_light
import dev.dotp.rx.core.design.resources.settings_theme_system
import dev.dotp.rx.core.design.resources.status_awaiting_customer
import dev.dotp.rx.core.design.resources.status_cancelled_by_customer
import dev.dotp.rx.core.design.resources.status_cancelled_by_pharmacy
import dev.dotp.rx.core.design.resources.status_delivered
import dev.dotp.rx.core.design.resources.status_expired
import dev.dotp.rx.core.design.resources.status_out_for_delivery
import dev.dotp.rx.core.design.resources.status_preparing
import dev.dotp.rx.core.design.resources.status_rejected
import dev.dotp.rx.core.design.resources.status_sent
import dev.dotp.rx.core.design.resources.status_under_review
import dev.dotp.rx.core.model.OrderStatus
import org.jetbrains.compose.resources.stringResource

/**
 * Formats a piastre amount according to [localeLanguage] using [Fmt.formatPiastres].
 * `"ar"` renders Arabic-Indic digits with `"ج.م"`; all other locales render Latin digits with `"EGP"`.
 */
fun formatPiastresForLocale(
    piastres: Long,
    localeLanguage: String,
    showCurrency: Boolean = true,
): String {
    val isArabic = localeLanguage.startsWith("ar", ignoreCase = true)
    val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
    val currency = when {
        !showCurrency -> CurrencyDisplay.NONE
        isArabic -> CurrencyDisplay.ARABIC_EGP
        else -> CurrencyDisplay.EGP
    }
    return Fmt.formatPiastres(piastres = piastres, digits = digits, currency = currency)
}

/**
 * Formats an integer count or timer number into locale-appropriate digits via [Fmt].
 */
fun formatDigitsForLocale(
    value: Int,
    localeLanguage: String,
): String {
    val raw = value.toString()
    return if (localeLanguage.startsWith("ar", ignoreCase = true)) {
        Fmt.toArabicIndicDigits(raw)
    } else {
        raw
    }
}

/**
 * Top bar matching the Olive Moss minimal flat layout with optional mirrored back button,
 * title, optional subtitle, and trailing actions.
 */
@Composable
fun OliveTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = OliveElevation.flat,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = OliveSpacing.touchLarge)
                .padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.sizeIn(
                        minWidth = OliveSpacing.touchMin,
                        minHeight = OliveSpacing.touchMin,
                    ),
                ) {
                    Icon(
                        imageVector = OliveIcons.ArrowBack,
                        contentDescription = stringResource(Res.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(OliveSpacing.xs))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                content = actions,
            )
        }
    }
}

/**
 * High-emphasis 56dp pill CTA button using Olive Moss primary tokens.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = OliveShapeTokens.full,
        contentPadding = PaddingValues(horizontal = OliveSpacing.lg, vertical = OliveSpacing.sm),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = modifier.heightIn(min = OliveSpacing.touchLarge),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(OliveSpacing.sm))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(OliveSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Medium-emphasis 48dp outlined pill button.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = OliveShapeTokens.full,
        contentPadding = PaddingValues(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = OliveSpacing.touchMin),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(OliveSpacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Low-emphasis text button with 48dp minimum touch target height.
 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        shape = OliveShapeTokens.full,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        modifier = modifier.heightIn(min = OliveSpacing.touchMin),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Pill search input field matching Olive Moss search surfaces.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    onClear: (() -> Unit)? = { onValueChange("") },
    enabled: Boolean = true,
    readOnly: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        readOnly = readOnly,
        singleLine = true,
        shape = OliveShapeTokens.full,
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = OliveIcons.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = if (value.isNotEmpty() && onClear != null && !readOnly) {
            {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.sizeIn(
                        minWidth = OliveSpacing.touchMin,
                        minHeight = OliveSpacing.touchMin,
                    ),
                ) {
                    Icon(
                        imageVector = OliveIcons.Close,
                        contentDescription = stringResource(Res.string.action_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchLarge),
    )
}

/**
 * Vector-drawn medicine box and capsule placeholder art (zero network or remote images).
 */
@Composable
fun ProductPlaceholderArt(
    requiresPrescription: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    val bgColor = if (requiresPrescription) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val fgColor = if (requiresPrescription) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val accentColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)

    Box(
        modifier = modifier
            .size(size)
            .clip(OliveShapeTokens.md)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(OliveSpacing.sm)) {
            val w = this.size.width
            val h = this.size.height
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(w * 0.14f, h * 0.24f),
                size = Size(w * 0.72f, h * 0.56f),
                cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            )
            drawRoundRect(
                color = fgColor,
                topLeft = Offset(w * 0.28f, h * 0.12f),
                size = Size(w * 0.44f, h * 0.18f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            )
            val cx = w / 2f
            val cy = h * 0.52f
            val barLong = w * 0.28f
            val barShort = w * 0.09f
            drawRect(
                color = fgColor,
                topLeft = Offset(cx - barLong / 2f, cy - barShort / 2f),
                size = Size(barLong, barShort),
            )
            drawRect(
                color = fgColor,
                topLeft = Offset(cx - barShort / 2f, cy - barLong / 2f),
                size = Size(barShort, barLong),
            )
        }
    }
}

/**
 * Product summary card showing placeholder medicine art, Arabic/English names, strength & form,
 * Rx badge, tabular locale price per unit, and quick add control (48dp+ targets).
 */
@Composable
fun ProductCard(
    nameAr: String,
    nameEn: String,
    strength: String?,
    dosageForm: String?,
    pricePiastres: Long,
    unitLabel: String,
    requiresPrescription: Boolean,
    onAddToCart: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    quantityInCart: Int = 0,
    onDecrementCart: (() -> Unit)? = null,
) {
    val isArabicLocale = LocalLocale.current.language.startsWith("ar", ignoreCase = true)
    val primaryTitle = if (isArabicLocale) nameAr else nameEn
    val secondaryTitle = if (isArabicLocale) nameEn else nameAr
    val metaLine = listOfNotNull(
        strength?.takeIf { it.isNotBlank() },
        dosageForm?.takeIf { it.isNotBlank() },
    ).joinToString(" • ")

    Surface(
        onClick = onClick,
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = OliveElevation.flat,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                verticalAlignment = Alignment.Top,
            ) {
                ProductPlaceholderArt(requiresPrescription = requiresPrescription)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = primaryTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (requiresPrescription) {
                            Surface(
                                shape = OliveShapeTokens.sm,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = stringResource(Res.string.badge_rx_required),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(
                                        horizontal = OliveSpacing.sm,
                                        vertical = OliveSpacing.xs,
                                    ),
                                )
                            }
                        }
                    }

                    Text(
                        text = secondaryTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (metaLine.isNotEmpty()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    PriceText(
                        piastres = pricePiastres,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (quantityInCart > 0 && onDecrementCart != null) {
                    QuantityStepper(
                        quantity = quantityInCart,
                        onDecrement = onDecrementCart,
                        onIncrement = onAddToCart,
                    )
                } else {
                    SecondaryButton(
                        text = stringResource(Res.string.action_add_to_cart),
                        onClick = onAddToCart,
                        leadingIcon = OliveIcons.Add,
                    )
                }
            }
        }
    }
}

/**
 * Quantity stepper control with 48dp minimum touch targets for increment and decrement actions.
 */
@Composable
fun QuantityStepper(
    quantity: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    minQuantity: Int = 0,
    enabled: Boolean = true,
) {
    val language = LocalLocale.current.language
    Surface(
        shape = OliveShapeTokens.full,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = OliveSpacing.touchMin),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
        ) {
            IconButton(
                onClick = onDecrement,
                enabled = enabled && quantity > minQuantity,
                modifier = Modifier.sizeIn(
                    minWidth = OliveSpacing.touchMin,
                    minHeight = OliveSpacing.touchMin,
                ),
            ) {
                Icon(
                    imageVector = OliveIcons.Remove,
                    contentDescription = stringResource(Res.string.action_decrease_qty),
                )
            }
            Text(
                text = formatDigitsForLocale(quantity, language),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = OliveSpacing.xs),
            )
            IconButton(
                onClick = onIncrement,
                enabled = enabled,
                modifier = Modifier.sizeIn(
                    minWidth = OliveSpacing.touchMin,
                    minHeight = OliveSpacing.touchMin,
                ),
            ) {
                Icon(
                    imageVector = OliveIcons.Add,
                    contentDescription = stringResource(Res.string.action_increase_qty),
                )
            }
        }
    }
}

/**
 * Tabular currency text formatted by [Fmt] using the active Compose [LocalLocale].
 */
@Composable
fun PriceText(
    piastres: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    showCurrency: Boolean = true,
    prefix: String = "",
) {
    val language = LocalLocale.current.language
    val formatted = formatPiastresForLocale(
        piastres = piastres,
        localeLanguage = language,
        showCurrency = showCurrency,
    )
    Text(
        text = if (prefix.isEmpty()) formatted else "$prefix$formatted",
        style = style.tabular(),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Semantic chip representing all 10 [OrderStatus] values with both Olive Moss tonal color
 * and an icon + text label so status is never communicated by color alone.
 */
@Composable
fun OrderStatusChip(
    status: OrderStatus,
    modifier: Modifier = Modifier,
) {
    val ext = OliveTheme.extendedColors
    val scheme = MaterialTheme.colorScheme
    val label = orderStatusLabel(status)

    val (container, content, icon) = when (status) {
        OrderStatus.SENT -> Triple(
            scheme.secondaryContainer,
            scheme.onSecondaryContainer,
            OliveIcons.Schedule,
        )
        OrderStatus.UNDER_REVIEW -> Triple(
            scheme.tertiaryContainer,
            scheme.onTertiaryContainer,
            OliveIcons.Search,
        )
        OrderStatus.AWAITING_CUSTOMER -> Triple(
            scheme.tertiaryContainer,
            scheme.onTertiaryContainer,
            OliveIcons.Warning,
        )
        OrderStatus.PREPARING -> Triple(
            scheme.primaryContainer,
            scheme.onPrimaryContainer,
            OliveIcons.Medication,
        )
        OrderStatus.OUT_FOR_DELIVERY -> Triple(
            scheme.primary,
            scheme.onPrimary,
            OliveIcons.Location,
        )
        OrderStatus.DELIVERED -> Triple(
            ext.successContainer,
            ext.onSuccessContainer,
            OliveIcons.CheckCircle,
        )
        OrderStatus.REJECTED,
        OrderStatus.CANCELLED_BY_PHARMACY -> Triple(
            scheme.errorContainer,
            scheme.onErrorContainer,
            OliveIcons.ErrorOutline,
        )
        OrderStatus.CANCELLED_BY_CUSTOMER,
        OrderStatus.EXPIRED -> Triple(
            scheme.surfaceVariant,
            scheme.onSurfaceVariant,
            OliveIcons.Close,
        )
    }

    Surface(
        shape = OliveShapeTokens.full,
        color = container,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Resolves the localized display label for an [OrderStatus].
 */
@Composable
fun orderStatusLabel(status: OrderStatus): String = when (status) {
    OrderStatus.SENT -> stringResource(Res.string.status_sent)
    OrderStatus.UNDER_REVIEW -> stringResource(Res.string.status_under_review)
    OrderStatus.AWAITING_CUSTOMER -> stringResource(Res.string.status_awaiting_customer)
    OrderStatus.PREPARING -> stringResource(Res.string.status_preparing)
    OrderStatus.OUT_FOR_DELIVERY -> stringResource(Res.string.status_out_for_delivery)
    OrderStatus.DELIVERED -> stringResource(Res.string.status_delivered)
    OrderStatus.REJECTED -> stringResource(Res.string.status_rejected)
    OrderStatus.CANCELLED_BY_CUSTOMER -> stringResource(Res.string.status_cancelled_by_customer)
    OrderStatus.CANCELLED_BY_PHARMACY -> stringResource(Res.string.status_cancelled_by_pharmacy)
    OrderStatus.EXPIRED -> stringResource(Res.string.status_expired)
}

/**
 * Section header with title and optional trailing 48dp text action.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (!actionText.isNullOrBlank() && onActionClick != null) {
            TextAction(
                text = actionText,
                onClick = onActionClick,
            )
        }
    }
}

/**
 * Tab definition for [FloatingDock].
 */
data class DockItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val badgeCount: Int = 0,
)

/**
 * Floating dark-charcoal pill bottom navigation dock from the Olive Moss design system.
 */
@Composable
fun FloatingDock(
    items: List<DockItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = OliveTheme.extendedColors
    val language = LocalLocale.current.language

    Surface(
        shape = OliveShapeTokens.full,
        color = ext.dockSurface,
        tonalElevation = OliveElevation.dock,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                val fg = if (selected) ext.dockActiveContent else ext.dockInactiveContent
                Surface(
                    onClick = { onSelect(item.key) },
                    shape = OliveShapeTokens.full,
                    color = if (selected) ext.dockActiveContainer else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = OliveSpacing.touchMin),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.xs),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(OliveSpacing.xs))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.badgeCount > 0) {
                            Spacer(modifier = Modifier.width(OliveSpacing.xs))
                            Surface(
                                shape = OliveShapeTokens.full,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    ext.dockActiveContainer
                                },
                            ) {
                                Text(
                                    text = formatDigitsForLocale(item.badgeCount, language),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        ext.dockActiveContent
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Semantic tone variants for [InfoBanner].
 */
enum class BannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR,
}

/**
 * Inline notification banner with semantic background, leading icon, message, and optional action.
 */
@Composable
fun InfoBanner(
    message: String,
    modifier: Modifier = Modifier,
    tone: BannerTone = BannerTone.INFO,
    title: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val ext = OliveTheme.extendedColors
    val scheme = MaterialTheme.colorScheme
    val (bg, fg, icon) = when (tone) {
        BannerTone.INFO -> Triple(scheme.secondaryContainer, scheme.onSecondaryContainer, OliveIcons.Info)
        BannerTone.SUCCESS -> Triple(ext.successContainer, ext.onSuccessContainer, OliveIcons.CheckCircle)
        BannerTone.WARNING -> Triple(scheme.tertiaryContainer, scheme.onTertiaryContainer, OliveIcons.Warning)
        BannerTone.ERROR -> Triple(scheme.errorContainer, scheme.onErrorContainer, OliveIcons.ErrorOutline)
    }

    Surface(
        shape = OliveShapeTokens.md,
        color = bg,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            ) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = fg,
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg,
                )
                if (!actionLabel.isNullOrBlank() && onAction != null) {
                    TextAction(
                        text = actionLabel,
                        onClick = onAction,
                        color = fg,
                    )
                }
            }
        }
    }
}

/**
 * Empty state container with icon, headline, supportive body, and optional primary/secondary CTA.
 */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = OliveIcons.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionEnabled: Boolean = true,
) {
    Surface(
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(OliveSpacing.xs))
                SecondaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    enabled = actionEnabled,
                )
            }
        }
    }
}

/**
 * Error state card with error icon, message, and optional Retry CTA.
 */
@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Surface(
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Icon(
                imageVector = OliveIcons.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = title ?: stringResource(Res.string.error_default_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(OliveSpacing.xs))
                SecondaryButton(
                    text = stringResource(Res.string.action_retry),
                    onClick = onRetry,
                )
            }
        }
    }
}

/**
 * Centered loading indicator with localized message.
 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(OliveSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = message ?: stringResource(Res.string.loading_default),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Confirmation dialog using Olive Moss surface/shape tokens and 48dp+ action buttons.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String? = null,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextAction(
                text = confirmLabel,
                onClick = onConfirm,
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        },
        dismissButton = {
            TextAction(
                text = dismissLabel ?: stringResource(Res.string.action_cancel),
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

/**
 * Step completion state for [VerticalStepperTimeline].
 */
enum class TimelineStepState {
    COMPLETED,
    CURRENT,
    UPCOMING,
    TERMINAL_ERROR,
}

/**
 * Single milestone row rendered by [VerticalStepperTimeline].
 */
data class TimelineStep(
    val title: String,
    val subtitle: String? = null,
    val timestamp: String? = null,
    val state: TimelineStepState,
)

/**
 * Vertical RTL-safe order timeline showing milestone dots, vertical connector line,
 * localized titles, subtitles, and tabular timestamps.
 */
@Composable
fun VerticalStepperTimeline(
    steps: List<TimelineStep>,
    modifier: Modifier = Modifier,
) {
    val ext = OliveTheme.extendedColors
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
    ) {
        steps.forEachIndexed { index, step ->
            val isLast = index == steps.lastIndex
            val (dotFill, dotBorder, connectorColor) = when (step.state) {
                TimelineStepState.COMPLETED -> Triple(ext.success, ext.success, ext.success)
                TimelineStepState.CURRENT -> Triple(scheme.primary, scheme.primary, scheme.outlineVariant)
                TimelineStepState.UPCOMING -> Triple(scheme.surface, scheme.outlineVariant, scheme.outlineVariant)
                TimelineStepState.TERMINAL_ERROR -> Triple(scheme.error, scheme.error, scheme.outlineVariant)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(24.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(dotFill)
                            .border(2.dp, dotBorder, CircleShape),
                    )
                    if (!isLast) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(36.dp)
                                .background(connectorColor),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = if (isLast) 0.dp else OliveSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (step.state == TimelineStepState.UPCOMING) {
                                scheme.onSurfaceVariant
                            } else {
                                scheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (!step.timestamp.isNullOrBlank()) {
                            Text(
                                text = step.timestamp,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!step.subtitle.isNullOrBlank()) {
                        Text(
                            text = step.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clickable list tile enforcing 48dp minimum touch height and `start`/`end` spacing.
 */
@Composable
fun OliveListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = OliveShapeTokens.md,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchMin)
            .let { base ->
                if (onClick != null && enabled) {
                    base.clickable(role = Role.Button, onClick = onClick)
                } else {
                    base
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

/**
 * Informational expiry countdown or timer badge with clock icon and tabular numerals.
 */
@Composable
fun CountdownBadge(
    text: String,
    modifier: Modifier = Modifier,
    tone: BannerTone = BannerTone.WARNING,
) {
    val ext = OliveTheme.extendedColors
    val scheme = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        BannerTone.INFO -> scheme.secondaryContainer to scheme.onSecondaryContainer
        BannerTone.SUCCESS -> ext.successContainer to ext.onSuccessContainer
        BannerTone.WARNING -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        BannerTone.ERROR -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(
        shape = OliveShapeTokens.full,
        color = bg,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = OliveSpacing.sm, vertical = OliveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
        ) {
            Icon(
                imageVector = OliveIcons.Schedule,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Rounded pill filter/choice chip with 48dp touch target and Olive Moss selection tokens.
 */
@Composable
fun OliveChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = OliveShapeTokens.full,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = modifier.heightIn(min = OliveSpacing.touchMin),
    )
}

/**
 * Selectable option card (48dp+ touch target) with icon, title, subtitle, and check state.
 */
@Composable
fun SelectableOptionCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = OliveShapeTokens.lg,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) scheme.primary else scheme.outlineVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchMin),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (selected) scheme.primary else scheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (selected) scheme.onPrimary else scheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = OliveIcons.CheckCircle,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * Shared appearance/theme/font settings card backed by [UserSettings] for Client & Pharmacy Account screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserPreferencesSection(
    settings: UserSettings,
    onSelectThemeMode: (ThemeModePreference) -> Unit,
    onSelectFontPreference: (FontPreference) -> Unit,
    modifier: Modifier = Modifier,
    showLanguageRow: Boolean = true,
) {
    Surface(
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.settings_appearance_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = stringResource(Res.string.settings_theme_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                OliveChoiceChip(
                    label = stringResource(Res.string.settings_theme_system),
                    selected = settings.themeMode == ThemeModePreference.SYSTEM,
                    onClick = { onSelectThemeMode(ThemeModePreference.SYSTEM) },
                )
                OliveChoiceChip(
                    label = stringResource(Res.string.settings_theme_light),
                    selected = settings.themeMode == ThemeModePreference.LIGHT,
                    onClick = { onSelectThemeMode(ThemeModePreference.LIGHT) },
                )
                OliveChoiceChip(
                    label = stringResource(Res.string.settings_theme_dark),
                    selected = settings.themeMode == ThemeModePreference.DARK,
                    onClick = { onSelectThemeMode(ThemeModePreference.DARK) },
                )
            }

            Text(
                text = stringResource(Res.string.control_font_label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                OliveChoiceChip(
                    label = stringResource(Res.string.font_plex_arabic),
                    selected = settings.fontPreference == FontPreference.PLEX_ARABIC,
                    onClick = { onSelectFontPreference(FontPreference.PLEX_ARABIC) },
                )
                OliveChoiceChip(
                    label = stringResource(Res.string.font_cairo),
                    selected = settings.fontPreference == FontPreference.CAIRO,
                    onClick = { onSelectFontPreference(FontPreference.CAIRO) },
                )
                OliveChoiceChip(
                    label = stringResource(Res.string.font_jakarta),
                    selected = settings.fontPreference == FontPreference.JAKARTA,
                    onClick = { onSelectFontPreference(FontPreference.JAKARTA) },
                )
                OliveChoiceChip(
                    label = stringResource(Res.string.font_system),
                    selected = settings.fontPreference == FontPreference.SYSTEM,
                    onClick = { onSelectFontPreference(FontPreference.SYSTEM) },
                )
            }

            if (settings.fontPreference == FontPreference.CAIRO) {
                InfoBanner(
                    message = stringResource(Res.string.font_cairo_fallback_note),
                    tone = BannerTone.WARNING,
                )
            }

            if (showLanguageRow) {
                OliveListRow(
                    title = stringResource(Res.string.settings_language_label),
                    subtitle = stringResource(Res.string.settings_language_os_note),
                    leadingIcon = OliveIcons.Settings,
                    enabled = false,
                )
            }
        }
    }
}

/**
 * Shared placeholder card for attached prescriptions (zero remote URLs; enforces role lock when denied).
 */
@Composable
fun PrescriptionPlaceholderCard(
    label: String,
    canView: Boolean,
    onViewClick: () -> Unit,
    modifier: Modifier = Modifier,
    signedReference: String? = null,
) {
    Surface(
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(OliveShapeTokens.md)
                        .background(
                            if (canView) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (canView) OliveIcons.Medication else OliveIcons.Lock,
                        contentDescription = null,
                        tint = if (canView) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.rx_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (canView) {
                    SecondaryButton(
                        text = stringResource(Res.string.rx_card_view),
                        onClick = onViewClick,
                    )
                }
            }

            if (!canView) {
                InfoBanner(
                    message = stringResource(Res.string.rx_card_locked),
                    tone = BannerTone.WARNING,
                )
            } else if (!signedReference.isNullOrBlank()) {
                InfoBanner(
                    title = signedReference,
                    message = stringResource(Res.string.rx_card_audit_note),
                    tone = BannerTone.INFO,
                )
            }
        }
    }
}

