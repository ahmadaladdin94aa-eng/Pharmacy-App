package dev.dotp.rx.feat.pharm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.common.DesktopShortcutCommand
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.CountdownBadge
import dev.dotp.rx.core.design.ErrorState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OnShortcutCommand
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PlatformVerticalScrollbar
import dev.dotp.rx.core.design.PrescriptionPlaceholderCard
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.SelectableOptionCard
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.action_close
import dev.dotp.rx.feat.pharm.resources.customer_first_name_fallback
import dev.dotp.rx.feat.pharm.resources.expired_clock_label
import dev.dotp.rx.feat.pharm.resources.expires_in_min
import dev.dotp.rx.feat.pharm.resources.review_alt_pick_cta
import dev.dotp.rx.feat.pharm.resources.review_alt_picker_title
import dev.dotp.rx.feat.pharm.resources.review_alt_search_placeholder
import dev.dotp.rx.feat.pharm.resources.review_alt_selected
import dev.dotp.rx.feat.pharm.resources.review_alt_unit_price_label
import dev.dotp.rx.feat.pharm.resources.review_avail_alternative
import dev.dotp.rx.feat.pharm.resources.review_avail_available
import dev.dotp.rx.feat.pharm.resources.review_avail_unavailable
import dev.dotp.rx.feat.pharm.resources.review_customer_note_title
import dev.dotp.rx.feat.pharm.resources.review_delivery_fee_label
import dev.dotp.rx.feat.pharm.resources.review_invalid_price_error
import dev.dotp.rx.feat.pharm.resources.review_items_section
import dev.dotp.rx.feat.pharm.resources.review_no_confirmable_banner
import dev.dotp.rx.feat.pharm.resources.review_not_found
import dev.dotp.rx.feat.pharm.resources.review_pharmacist_note_label
import dev.dotp.rx.feat.pharm.resources.review_prescriptions_section
import dev.dotp.rx.feat.pharm.resources.review_price_locked_note
import dev.dotp.rx.feat.pharm.resources.review_reject_cta
import dev.dotp.rx.feat.pharm.resources.review_send_quote_cta
import dev.dotp.rx.feat.pharm.resources.review_start_review_cta
import dev.dotp.rx.feat.pharm.resources.review_summary_fee
import dev.dotp.rx.feat.pharm.resources.review_summary_subtotal
import dev.dotp.rx.feat.pharm.resources.review_summary_total
import dev.dotp.rx.feat.pharm.resources.review_title
import dev.dotp.rx.feat.pharm.resources.review_unit_price_label
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_3._order_review/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderReviewScreen(
    viewModel: OrderReviewViewModel,
    onBack: () -> Unit,
    onQuoteSent: () -> Unit,
    onOrderRejected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    var pickingAltForItemId by remember { mutableStateOf<String?>(null) }
    var showRejectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                OrderReviewEvent.QuoteSent -> onQuoteSent()
                OrderReviewEvent.OrderRejected -> onOrderRejected()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            val ref = state.order?.displayReference().orEmpty()
            OliveTopBar(
                title = if (ref.isNotEmpty()) {
                    stringResource(Res.string.review_title, ref)
                } else {
                    stringResource(Res.string.review_items_section)
                },
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
            state.isLoading -> LoadingState(modifier = Modifier.padding(innerPadding))
            state.notFound || state.order == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(OliveSpacing.pageMargin),
                ) {
                    ErrorState(
                        message = stringResource(Res.string.review_not_found),
                        onRetry = onBack,
                    )
                }
            }
            else -> {
                val order = state.order!!
                val status = state.effectiveStatus ?: order.status
                val isEditable = state.canReview &&
                    (status == OrderStatus.SENT || status == OrderStatus.UNDER_REVIEW)
                val customerFirstName = (state.customer?.fullName ?: order.customerNameSnapshot)
                    ?.trim()
                    ?.substringBefore(' ')
                    ?.takeIf { it.isNotEmpty() }
                    ?: stringResource(Res.string.customer_first_name_fallback)
                val customerPhone = state.customer?.phone ?: order.customerPhoneSnapshot.orEmpty()

                val scrollState = rememberScrollState()
                OnShortcutCommand(
                    command = DesktopShortcutCommand.CONFIRM_DIALOG,
                    enabled = isEditable && state.canSendQuote && !state.isSubmitting && !showRejectDialog && pickingAltForItemId == null,
                ) {
                    viewModel.sendQuote()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                            Text(
                                text = listOfNotNull(
                                    customerFirstName,
                                    customerPhone.takeIf { it.isNotBlank() },
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = listOfNotNull(order.addressLabelSnapshot, order.addressStreetSnapshot)
                                    .joinToString(" — "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OrderStatusChip(status = status)
                    }

                    if (!status.isTerminal) {
                        if (state.isExpiredOnClock) {
                            CountdownBadge(
                                text = stringResource(Res.string.expired_clock_label),
                                tone = BannerTone.ERROR,
                            )
                        } else if (state.expiresInMinutes != null) {
                            val minStr = formatDigitsForLocale(state.expiresInMinutes!!.toInt(), language)
                            CountdownBadge(
                                text = stringResource(Res.string.expires_in_min, minStr),
                                tone = BannerTone.WARNING,
                            )
                        }
                    }

                    val errorText = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                    if (!errorText.isNullOrBlank()) {
                        InfoBanner(
                            message = errorText,
                            tone = BannerTone.ERROR,
                        )
                    }

                    if (state.canStartReview) {
                        SecondaryButton(
                            text = stringResource(Res.string.review_start_review_cta),
                            onClick = viewModel::startReview,
                            enabled = !state.isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    order.customerNote?.takeIf { it.isNotBlank() }?.let { note ->
                        InfoBanner(
                            title = stringResource(Res.string.review_customer_note_title),
                            message = note,
                            tone = BannerTone.INFO,
                        )
                    }

                    if (state.prescriptions.isNotEmpty()) {
                        SectionHeader(title = stringResource(Res.string.review_prescriptions_section))
                        state.prescriptions.forEach { rx ->
                            PrescriptionPlaceholderCard(
                                label = "${rx.storagePath.substringAfterLast('/')} (${rx.mimeType})",
                                canView = state.canViewPrescriptions,
                                signedReference = state.signedRxReferences[rx.id],
                                onViewClick = { viewModel.viewPrescription(rx.id) },
                            )
                        }
                    }

                    if (!state.canEditPrices) {
                        InfoBanner(
                            message = stringResource(Res.string.review_price_locked_note),
                            tone = BannerTone.WARNING,
                        )
                    }

                    SectionHeader(title = stringResource(Res.string.review_items_section))

                    state.items.forEach { draft ->
                        val item = draft.source
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isArabic) item.nameAr else item.nameEn,
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.weight(1f),
                                    )
                                    val qtyStr = formatDigitsForLocale(item.requestedQty, language)
                                    Text(
                                        text = "× $qtyStr",
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                ) {
                                    OliveChoiceChip(
                                        label = stringResource(Res.string.review_avail_available),
                                        selected = draft.availability == ItemAvailability.AVAILABLE,
                                        enabled = isEditable,
                                        onClick = { viewModel.setAvailability(item.id, ItemAvailability.AVAILABLE) },
                                    )
                                    OliveChoiceChip(
                                        label = stringResource(Res.string.review_avail_unavailable),
                                        selected = draft.availability == ItemAvailability.UNAVAILABLE,
                                        enabled = isEditable,
                                        onClick = { viewModel.setAvailability(item.id, ItemAvailability.UNAVAILABLE) },
                                    )
                                    OliveChoiceChip(
                                        label = stringResource(Res.string.review_avail_alternative),
                                        selected = draft.availability == ItemAvailability.ALTERNATIVE_PROPOSED,
                                        enabled = isEditable,
                                        onClick = {
                                            viewModel.setAvailability(item.id, ItemAvailability.ALTERNATIVE_PROPOSED)
                                            if (draft.alternativeProductId == null) {
                                                pickingAltForItemId = item.id
                                            }
                                        },
                                    )
                                }

                                if (draft.availability == ItemAvailability.AVAILABLE) {
                                    OutlinedTextField(
                                        value = draft.unitPriceInput,
                                        onValueChange = { viewModel.updateUnitPriceInput(item.id, it) },
                                        enabled = isEditable && state.canEditPrices,
                                        singleLine = true,
                                        shape = OliveShapeTokens.md,
                                        label = { Text(stringResource(Res.string.review_unit_price_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                if (draft.availability == ItemAvailability.ALTERNATIVE_PROPOSED) {
                                    val altName = if (isArabic) {
                                        draft.alternativeNameAr ?: draft.alternativeNameEn
                                    } else {
                                        draft.alternativeNameEn ?: draft.alternativeNameAr
                                    }
                                    if (!altName.isNullOrBlank()) {
                                        val altQty = formatDigitsForLocale(draft.alternativeQty, language)
                                        val altPriceFormatted = formatPiastresForLocale(
                                            draft.parsedAlternativePricePiastres ?: 0L,
                                            language,
                                        )
                                        Text(
                                            text = stringResource(
                                                Res.string.review_alt_selected,
                                                altName,
                                                altQty,
                                                altPriceFormatted,
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                    if (isEditable) {
                                        SecondaryButton(
                                            text = stringResource(Res.string.review_alt_pick_cta),
                                            onClick = { pickingAltForItemId = item.id },
                                            leadingIcon = OliveIcons.Swap,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    OutlinedTextField(
                                        value = draft.alternativeUnitPriceInput,
                                        onValueChange = { viewModel.updateAlternativePriceInput(item.id, it) },
                                        enabled = isEditable && state.canEditPrices,
                                        singleLine = true,
                                        shape = OliveShapeTokens.md,
                                        label = { Text(stringResource(Res.string.review_alt_unit_price_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.deliveryFeeInput,
                        onValueChange = viewModel::updateDeliveryFeeInput,
                        enabled = isEditable && state.canEditPrices,
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.review_delivery_fee_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = state.pharmacistNote,
                        onValueChange = viewModel::updatePharmacistNote,
                        enabled = isEditable,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.review_pharmacist_note_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(Res.string.review_summary_subtotal), style = MaterialTheme.typography.bodyMedium)
                                PriceText(piastres = state.subtotalPiastres, style = MaterialTheme.typography.titleMedium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(Res.string.review_summary_fee), style = MaterialTheme.typography.bodyMedium)
                                PriceText(piastres = state.deliveryFeePiastres, style = MaterialTheme.typography.titleMedium)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(Res.string.review_summary_total), style = MaterialTheme.typography.titleLarge)
                                PriceText(
                                    piastres = state.totalPiastres,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (isEditable && !state.hasConfirmableItem) {
                        InfoBanner(
                            message = stringResource(Res.string.review_no_confirmable_banner),
                            tone = BannerTone.ERROR,
                        )
                    } else if (isEditable && !state.hasValidPrices) {
                        InfoBanner(
                            message = stringResource(Res.string.review_invalid_price_error),
                            tone = BannerTone.ERROR,
                        )
                    }

                    if (isEditable) {
                        PrimaryButton(
                            text = stringResource(Res.string.review_send_quote_cta),
                            onClick = viewModel::sendQuote,
                            enabled = state.canSendQuote,
                            loading = state.isSubmitting,
                            leadingIcon = OliveIcons.Check,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TextAction(
                            text = stringResource(Res.string.review_reject_cta),
                            onClick = { showRejectDialog = true },
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(OliveSpacing.md))
                    }
                    PlatformVerticalScrollbar(
                        scrollState = scrollState,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
    }

    pickingAltForItemId?.let { targetItemId ->
        AlternativeCatalogPickerDialog(
            query = state.altSearchQuery,
            options = state.catalogAlternatives,
            isArabic = isArabic,
            language = language,
            onQueryChange = viewModel::onAltSearchChanged,
            onSelect = { product, unit ->
                viewModel.selectAlternative(targetItemId, product, unit)
                pickingAltForItemId = null
            },
            onDismiss = { pickingAltForItemId = null },
        )
    }

    if (showRejectDialog) {
        RejectOrderDialog(
            onConfirm = { reason ->
                showRejectDialog = false
                viewModel.rejectOrder(reason)
            },
            onDismiss = { showRejectDialog = false },
        )
    }
}

@Composable
private fun AlternativeCatalogPickerDialog(
    query: String,
    options: List<CatalogAltOption>,
    isArabic: Boolean,
    language: String,
    onQueryChange: (String) -> Unit,
    onSelect: (dev.dotp.rx.core.model.Product, dev.dotp.rx.core.model.ProductUnit) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = stringResource(Res.string.review_alt_picker_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                SearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(Res.string.review_alt_search_placeholder),
                    onClear = { onQueryChange("") },
                )
                options.take(12).forEach { opt ->
                    val name = if (isArabic) opt.product.nameAr else opt.product.nameEn
                    opt.units.forEach { unit ->
                        val unitStr = saleUnitLabel(unit.unitType)
                        val priceStr = formatPiastresForLocale(unit.pricePiastres, language)
                        SelectableOptionCard(
                            title = name,
                            subtitle = "$unitStr • $priceStr",
                            selected = false,
                            onClick = { onSelect(opt.product, unit) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_close))
            }
        },
    )
}
