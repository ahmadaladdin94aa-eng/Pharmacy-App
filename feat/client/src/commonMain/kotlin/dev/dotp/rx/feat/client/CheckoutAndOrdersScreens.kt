package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveListRow
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.QuantityStepper
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.addresses_add_cta
import dev.dotp.rx.feat.client.resources.addresses_empty_title
import dev.dotp.rx.feat.client.resources.cart_address_section
import dev.dotp.rx.feat.client.resources.cart_browse_cta
import dev.dotp.rx.feat.client.resources.cart_delivery_fee
import dev.dotp.rx.feat.client.resources.cart_empty_message
import dev.dotp.rx.feat.client.resources.cart_empty_title
import dev.dotp.rx.feat.client.resources.cart_go_to_account_cta
import dev.dotp.rx.feat.client.resources.cart_health_consent_revoked
import dev.dotp.rx.feat.client.resources.cart_items_section
import dev.dotp.rx.feat.client.resources.cart_manage_addresses
import dev.dotp.rx.feat.client.resources.cart_min_order_warning
import dev.dotp.rx.feat.client.resources.cart_no_address
import dev.dotp.rx.feat.client.resources.cart_note_label
import dev.dotp.rx.feat.client.resources.cart_note_placeholder
import dev.dotp.rx.feat.client.resources.cart_open_in_maps_disabled
import dev.dotp.rx.feat.client.resources.cart_payment_cod
import dev.dotp.rx.feat.client.resources.cart_payment_instapay
import dev.dotp.rx.feat.client.resources.cart_payment_section
import dev.dotp.rx.feat.client.resources.cart_rx_attach_cta
import dev.dotp.rx.feat.client.resources.cart_rx_attached
import dev.dotp.rx.feat.client.resources.cart_rx_only_order_label
import dev.dotp.rx.feat.client.resources.cart_rx_remove
import dev.dotp.rx.feat.client.resources.cart_rx_required_banner
import dev.dotp.rx.feat.client.resources.cart_rx_section
import dev.dotp.rx.feat.client.resources.cart_send_order_cta
import dev.dotp.rx.feat.client.resources.cart_subtotal
import dev.dotp.rx.feat.client.resources.cart_summary_section
import dev.dotp.rx.feat.client.resources.cart_switch_unit
import dev.dotp.rx.feat.client.resources.cart_title
import dev.dotp.rx.feat.client.resources.cart_total
import dev.dotp.rx.feat.client.resources.cart_zone_eta
import dev.dotp.rx.feat.client.resources.home_items_count
import dev.dotp.rx.feat.client.resources.orders_active_section
import dev.dotp.rx.feat.client.resources.orders_empty_message
import dev.dotp.rx.feat.client.resources.orders_empty_title
import dev.dotp.rx.feat.client.resources.orders_past_section
import dev.dotp.rx.feat.client.resources.orders_rx_badge
import dev.dotp.rx.feat.client.resources.orders_title
import dev.dotp.rx.feat.client.resources.pharmacy_closed_banner
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_4._cart/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CartScreen(
    viewModel: CartViewModel,
    focusRxUpload: Boolean,
    activeOrdersCount: Int,
    onOpenSearch: () -> Unit,
    onManageAddresses: () -> Unit,
    onOpenAccount: () -> Unit,
    onOrderSubmitted: (String) -> Unit,
    onNavigateTab: (ClientRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    val rxOnlyAr = "طلب مراجعة روشتة"
    val rxOnlyEn = "Prescription review request"

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CartEvent.OrderSubmitted -> onOrderSubmitted(event.orderId)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(title = stringResource(Res.string.cart_title))
        },
        bottomBar = {
            ClientBottomDock(
                selectedKey = "cart",
                activeOrdersCount = activeOrdersCount,
                cartCount = state.items.sumOf { it.line.quantity },
                onNavigateTab = onNavigateTab,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(
                    message = state.errorMessage.orEmpty(),
                    tone = BannerTone.ERROR,
                )
            }

            val currentPharmacy = state.pharmacy
            if (currentPharmacy != null && !currentPharmacy.acceptingOrders) {
                val closedMsg = if (isArabic) {
                    currentPharmacy.closedMessageAr ?: currentPharmacy.closedMessageEn ?: stringResource(Res.string.pharmacy_closed_banner)
                } else {
                    currentPharmacy.closedMessageEn ?: currentPharmacy.closedMessageAr ?: stringResource(Res.string.pharmacy_closed_banner)
                }
                InfoBanner(
                    message = closedMsg,
                    tone = BannerTone.WARNING,
                )
            }

            if (state.isEmpty) {
                EmptyState(
                    title = stringResource(Res.string.cart_empty_title),
                    message = stringResource(Res.string.cart_empty_message),
                    icon = OliveIcons.Cart,
                    actionLabel = stringResource(Res.string.cart_browse_cta),
                    onAction = onOpenSearch,
                )
            }

            if (state.items.isNotEmpty()) {
                SectionHeader(title = stringResource(Res.string.cart_items_section))

                state.items.forEach { display ->
                    val line = display.line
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isArabic) line.nameAr else line.nameEn,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = unitWithPackLabel(line.unitType, line.unitsPerPack),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                PriceText(
                                    piastres = display.lineTotalPiastres,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            if (display.availableUnits.size > 1) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                ) {
                                    display.availableUnits.forEach { unit ->
                                        FilterChip(
                                            selected = unit.id == line.productUnitId,
                                            onClick = { viewModel.switchUnit(line.productUnitId, unit) },
                                            shape = OliveShapeTokens.full,
                                            label = {
                                                Text(
                                                    text = "${stringResource(Res.string.cart_switch_unit)}: ${saleUnitLabel(unit.unitType)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            },
                                            modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            ),
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                QuantityStepper(
                                    quantity = line.quantity,
                                    onDecrement = { viewModel.updateQuantity(line.productUnitId, line.quantity - 1) },
                                    onIncrement = { viewModel.updateQuantity(line.productUnitId, line.quantity + 1) },
                                )
                            }
                        }
                    }
                }
            }

            if (focusRxUpload || state.items.isNotEmpty() || state.attachment != null) {
                SectionHeader(title = stringResource(Res.string.cart_rx_section))

                if (state.rxAttachmentMissing) {
                    InfoBanner(
                        message = stringResource(Res.string.cart_rx_required_banner),
                        tone = BannerTone.WARNING,
                    )
                }

                val attachment = state.attachment
                if (attachment == null) {
                    SecondaryButton(
                        text = stringResource(Res.string.cart_rx_attach_cta),
                        onClick = viewModel::attachPrescription,
                        leadingIcon = OliveIcons.Upload,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Surface(
                        shape = OliveShapeTokens.md,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        Res.string.cart_rx_attached,
                                        attachment.fileName,
                                        attachment.mimeType,
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                if (state.items.isEmpty()) {
                                    Text(
                                        text = stringResource(Res.string.cart_rx_only_order_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                            TextAction(
                                text = stringResource(Res.string.cart_rx_remove),
                                onClick = viewModel::removePrescription,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            if (!state.isEmpty) {
                OutlinedTextField(
                    value = state.customerNote,
                    onValueChange = viewModel::onNoteChanged,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.cart_note_label)) },
                    placeholder = { Text(stringResource(Res.string.cart_note_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                SectionHeader(
                    title = stringResource(Res.string.cart_address_section),
                    actionText = stringResource(Res.string.cart_manage_addresses),
                    onActionClick = onManageAddresses,
                )

                if (state.cartValidationError == CartValidationError.ADDRESS_REQUIRED) {
                    InfoBanner(
                        message = stringResource(Res.string.cart_no_address),
                        tone = BannerTone.ERROR,
                        actionLabel = stringResource(Res.string.addresses_add_cta),
                        onAction = onManageAddresses,
                    )
                }

                if (state.addresses.isEmpty()) {
                    EmptyState(
                        title = stringResource(Res.string.addresses_empty_title),
                        message = stringResource(Res.string.cart_no_address),
                        icon = OliveIcons.Location,
                        actionLabel = stringResource(Res.string.addresses_add_cta),
                        onAction = onManageAddresses,
                    )
                } else {
                    state.addresses.forEach { addr ->
                        val selected = addr.id == state.selectedAddress?.id
                        Surface(
                            onClick = { viewModel.selectAddress(addr.id) },
                            shape = OliveShapeTokens.md,
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = OliveSpacing.touchMin),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(OliveSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { viewModel.selectAddress(addr.id) },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = addr.label,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = addr.street,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    state.selectedZone?.let { zone ->
                        val etaText = formatDigitsForLocale(zone.estimatedMinutes, language)
                        Text(
                            text = stringResource(
                                Res.string.cart_zone_eta,
                                if (isArabic) zone.nameAr else zone.nameEn,
                                etaText,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OliveListRow(
                        title = stringResource(Res.string.cart_open_in_maps_disabled),
                        leadingIcon = OliveIcons.Location,
                        enabled = false,
                        onClick = null,
                    )
                }

                if (state.belowMinOrder) {
                    val minFormatted = formatPiastresForLocale(state.minOrderPiastres, language)
                    InfoBanner(
                        message = stringResource(Res.string.cart_min_order_warning, minFormatted),
                        tone = BannerTone.WARNING,
                    )
                }

                if (state.healthDataConsentRevoked) {
                    InfoBanner(
                        message = stringResource(Res.string.cart_health_consent_revoked),
                        tone = BannerTone.ERROR,
                    )
                    SecondaryButton(
                        text = stringResource(Res.string.cart_go_to_account_cta),
                        onClick = onOpenAccount,
                        leadingIcon = OliveIcons.Account,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                SectionHeader(title = stringResource(Res.string.cart_payment_section))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    FilterChip(
                        selected = state.paymentMethod == PaymentMethod.CASH_ON_DELIVERY,
                        onClick = { viewModel.selectPaymentMethod(PaymentMethod.CASH_ON_DELIVERY) },
                        shape = OliveShapeTokens.full,
                        label = { Text(stringResource(Res.string.cart_payment_cod)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = OliveSpacing.touchMin),
                    )
                    FilterChip(
                        selected = state.paymentMethod == PaymentMethod.INSTAPAY,
                        onClick = { viewModel.selectPaymentMethod(PaymentMethod.INSTAPAY) },
                        shape = OliveShapeTokens.full,
                        label = { Text(stringResource(Res.string.cart_payment_instapay)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = OliveSpacing.touchMin),
                    )
                }

                SectionHeader(title = stringResource(Res.string.cart_summary_section))

                Surface(
                    shape = OliveShapeTokens.lg,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        SummaryPriceRow(
                            label = stringResource(Res.string.cart_subtotal),
                            piastres = state.subtotalPiastres,
                        )
                        SummaryPriceRow(
                            label = stringResource(Res.string.cart_delivery_fee),
                            piastres = state.deliveryFeePiastres,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.cart_total),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            PriceText(
                                piastres = state.totalPiastres,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                PrimaryButton(
                    text = stringResource(Res.string.cart_send_order_cta),
                    onClick = { viewModel.submitOrder(rxOnlyAr to rxOnlyEn) },
                    enabled = state.canSubmitOrder,
                    loading = state.isSubmitting,
                    leadingIcon = OliveIcons.Check,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(modifier = Modifier.height(OliveSpacing.md))
        }
    }
}

@Composable
private fun SummaryPriceRow(
    label: String,
    piastres: Long,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PriceText(
            piastres = piastres,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_6._order_tracking/code.html
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(
    viewModel: OrdersViewModel,
    cartCount: Int,
    onOpenOrderTracking: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onNavigateTab: (ClientRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val language = LocalLocale.current.language
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                viewModel.refresh()
                delay(20_000L)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(title = stringResource(Res.string.orders_title))
        },
        bottomBar = {
            ClientBottomDock(
                selectedKey = "orders",
                activeOrdersCount = state.activeOrders.size,
                cartCount = cartCount,
                onNavigateTab = onNavigateTab,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                state.isLoading -> LoadingState(modifier = Modifier.fillMaxSize())
                state.activeOrders.isEmpty() && state.pastOrders.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(OliveSpacing.pageMargin),
                    ) {
                        EmptyState(
                            title = stringResource(Res.string.orders_empty_title),
                            message = stringResource(Res.string.orders_empty_message),
                            icon = OliveIcons.Orders,
                            actionLabel = stringResource(Res.string.cart_browse_cta),
                            onAction = onOpenSearch,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = OliveSpacing.pageMargin,
                            vertical = OliveSpacing.md,
                        ),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
                        if (state.activeOrders.isNotEmpty()) {
                            item {
                                SectionHeader(title = stringResource(Res.string.orders_active_section))
                            }
                            items(state.activeOrders, key = { it.order.id }) { summary ->
                                OrdersListCard(
                                    summary = summary,
                                    language = language,
                                    onClick = { onOpenOrderTracking(summary.order.id) },
                                )
                            }
                        }

                        if (state.pastOrders.isNotEmpty()) {
                            item {
                                SectionHeader(title = stringResource(Res.string.orders_past_section))
                            }
                            items(state.pastOrders, key = { it.order.id }) { summary ->
                                OrdersListCard(
                                    summary = summary,
                                    language = language,
                                    onClick = { onOpenOrderTracking(summary.order.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrdersListCard(
    summary: OrderSummaryItem,
    language: String,
    onClick: () -> Unit,
) {
    val status = summary.projection.status ?: summary.order.status
    val itemCountStr = formatDigitsForLocale(summary.itemCount, language)

    Surface(
        onClick = onClick,
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchMin),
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
                    text = summary.order.displayReference(),
                    style = MaterialTheme.typography.titleLarge.tabular(),
                )
                OrderStatusChip(status = status)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.home_items_count, itemCountStr),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PriceText(
                    piastres = summary.order.totalPiastres,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (summary.order.hasPrescription) {
                Text(
                    text = stringResource(Res.string.orders_rx_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}
