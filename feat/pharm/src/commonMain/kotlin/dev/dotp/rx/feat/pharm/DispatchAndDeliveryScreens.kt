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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.design.AdaptiveManagementContainer
import dev.dotp.rx.core.design.AdaptiveNavScaffold
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveListRow
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PlatformVerticalScrollbar
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.SelectableOptionCard
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.customer_first_name_fallback
import dev.dotp.rx.feat.pharm.resources.delivery_blocked_unconfirmed
import dev.dotp.rx.feat.pharm.resources.delivery_confirm_cash_cta
import dev.dotp.rx.feat.pharm.resources.delivery_courier_only_label
import dev.dotp.rx.feat.pharm.resources.delivery_empty_message
import dev.dotp.rx.feat.pharm.resources.delivery_empty_title
import dev.dotp.rx.feat.pharm.resources.delivery_instapay_no_ref
import dev.dotp.rx.feat.pharm.resources.delivery_instapay_ref
import dev.dotp.rx.feat.pharm.resources.delivery_mark_delivered_cta
import dev.dotp.rx.feat.pharm.resources.delivery_method_cod
import dev.dotp.rx.feat.pharm.resources.delivery_method_instapay
import dev.dotp.rx.feat.pharm.resources.delivery_payment_role_locked
import dev.dotp.rx.feat.pharm.resources.delivery_payment_status
import dev.dotp.rx.feat.pharm.resources.delivery_reject_instapay_cta
import dev.dotp.rx.feat.pharm.resources.delivery_title
import dev.dotp.rx.feat.pharm.resources.delivery_verify_instapay_cta
import dev.dotp.rx.feat.pharm.resources.dispatch_address_section
import dev.dotp.rx.feat.pharm.resources.dispatch_empty_message
import dev.dotp.rx.feat.pharm.resources.dispatch_empty_title
import dev.dotp.rx.feat.pharm.resources.dispatch_no_couriers
import dev.dotp.rx.feat.pharm.resources.dispatch_open_in_maps_disabled
import dev.dotp.rx.feat.pharm.resources.dispatch_pick_courier_section
import dev.dotp.rx.feat.pharm.resources.dispatch_role_restricted
import dev.dotp.rx.feat.pharm.resources.dispatch_start_delivery_cta
import dev.dotp.rx.feat.pharm.resources.dispatch_title
import dev.dotp.rx.feat.pharm.resources.dispatch_zone_label
import dev.dotp.rx.feat.pharm.resources.items_count_label
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_4._dispatch/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DispatchScreen(
    viewModel: DispatchViewModel,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    role: StaffRole?,
    onBack: (() -> Unit)?,
    onDispatched: (String) -> Unit,
    onNavigateTab: (PharmRoute) -> Unit,
    modifier: Modifier = Modifier,
    showNavigation: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DispatchEvent.Dispatched -> onDispatched(event.orderId)
            }
        }
    }

    val body: @Composable () -> Unit = {
        if (state.isLoading) {
            LoadingState()
        } else if (state.orders.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(OliveSpacing.pageMargin),
            ) {
                EmptyState(
                    title = stringResource(Res.string.dispatch_empty_title),
                    message = stringResource(Res.string.dispatch_empty_message),
                    icon = OliveIcons.Inventory,
                )
            }
        } else {
            val selected = state.selectedOrder ?: state.orders.first()
            val order = selected.order
            val customerFirstName = selected.customerName
                ?.trim()
                ?.substringBefore(' ')
                ?.takeIf { it.isNotEmpty() }
                ?: stringResource(Res.string.customer_first_name_fallback)
            val itemCountStr = formatDigitsForLocale(selected.itemCount, language)

            AdaptiveManagementContainer(maxWidth = 720.dp) {
                val scrollState = rememberScrollState()
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                state.orders.forEach { entry ->
                    OliveChoiceChip(
                        label = entry.order.displayReference(),
                        selected = entry.order.id == selected.order.id,
                        onClick = { viewModel.selectOrder(entry.order.id) },
                    )
                }
            }

            val dispatchError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
            if (!dispatchError.isNullOrBlank()) {
                InfoBanner(
                    message = dispatchError,
                    tone = BannerTone.ERROR,
                )
            }

            if (!state.canDispatch) {
                InfoBanner(
                    message = stringResource(Res.string.dispatch_role_restricted),
                    tone = BannerTone.WARNING,
                )
            }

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
                            text = order.displayReference(),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                        )
                        OrderStatusChip(status = OrderStatus.PREPARING)
                    }
                    Text(
                        text = "$customerFirstName • ${stringResource(Res.string.items_count_label, itemCountStr)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (order.paymentMethod == PaymentMethod.CASH_ON_DELIVERY) {
                                stringResource(Res.string.delivery_method_cod)
                            } else {
                                stringResource(Res.string.delivery_method_instapay)
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        PriceText(
                            piastres = order.totalPiastres,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            SectionHeader(title = stringResource(Res.string.dispatch_address_section))

            Surface(
                shape = OliveShapeTokens.lg,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(OliveSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    Text(
                        text = order.addressLabelSnapshot,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = order.addressStreetSnapshot,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    order.addressDetailsSnapshot?.takeIf { it.isNotBlank() }?.let { details ->
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    selected.customerPhone?.let { phone ->
                        Text(
                            text = phone,
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    selected.zone?.let { zone ->
                        val zoneName = if (isArabic) zone.nameAr else zone.nameEn
                        val feeStr = formatPiastresForLocale(zone.feePiastres, language)
                        Text(
                            text = stringResource(Res.string.dispatch_zone_label, zoneName, feeStr),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            OliveListRow(
                title = stringResource(Res.string.dispatch_open_in_maps_disabled),
                leadingIcon = OliveIcons.Location,
                enabled = false,
            )

            SectionHeader(title = stringResource(Res.string.dispatch_pick_courier_section))

            if (state.couriers.isEmpty()) {
                InfoBanner(
                    message = stringResource(Res.string.dispatch_no_couriers),
                    tone = BannerTone.WARNING,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                    state.couriers.forEach { courier ->
                        SelectableOptionCard(
                            title = courier.fullName,
                            subtitle = listOfNotNull(
                                courier.phone,
                                courier.vehicleType,
                            ).joinToString(" • "),
                            leadingIcon = OliveIcons.Delivery,
                            selected = state.selectedCourierId == courier.id,
                            enabled = state.canDispatch && !state.isSubmitting,
                            onClick = { viewModel.selectCourier(courier.id) },
                        )
                    }
                }
            }

            PrimaryButton(
                text = stringResource(Res.string.dispatch_start_delivery_cta),
                onClick = viewModel::startDelivery,
                enabled = state.canDispatch && state.selectedCourierId != null && !state.isSubmitting,
                loading = state.isSubmitting,
                leadingIcon = OliveIcons.Delivery,
                modifier = Modifier.fillMaxWidth(),
            )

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

    if (showNavigation) {
        AdaptiveNavScaffold(
            items = pharmNavItems(
                newOrdersCount = newOrdersCount,
                dispatchCount = dispatchCount,
                deliveryCount = deliveryCount,
                role = role,
            ),
            selectedKey = "dispatch",
            onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
            topBar = {
                OliveTopBar(
                    title = stringResource(Res.string.dispatch_title),
                    onBack = onBack,
                )
            },
            modifier = modifier.fillMaxSize().safeDrawingPadding(),
        ) {
            body()
        }
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                OliveTopBar(
                    title = stringResource(Res.string.dispatch_title),
                    onBack = onBack,
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                body()
            }
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_5._delivery_payment/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeliveryPaymentScreen(
    viewModel: DeliveryPaymentViewModel,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    onBack: (() -> Unit)?,
    onMarkedDelivered: (String) -> Unit,
    onNavigateTab: (PharmRoute) -> Unit,
    modifier: Modifier = Modifier,
    showNavigation: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isCourier = state.role == StaffRole.COURIER

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DeliveryEvent.MarkedDelivered -> onMarkedDelivered(event.orderId)
            }
        }
    }

    val body: @Composable () -> Unit = {
        if (state.isLoading) {
            LoadingState()
        } else if (state.entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(OliveSpacing.pageMargin),
            ) {
                EmptyState(
                    title = stringResource(Res.string.delivery_empty_title),
                    message = stringResource(Res.string.delivery_empty_message),
                    icon = OliveIcons.Delivery,
                )
            }
        } else {
            val entry = state.selectedEntry ?: state.entries.first()
            val order = entry.order
            val payStatus = entry.effectivePaymentStatus
            val customerFirstName = entry.customerName
                ?.trim()
                ?.substringBefore(' ')
                ?.takeIf { it.isNotEmpty() }
                ?: stringResource(Res.string.customer_first_name_fallback)

            AdaptiveManagementContainer(maxWidth = 720.dp) {
                val scrollState = rememberScrollState()
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
            ) {
                state.entries.forEach { item ->
                    OliveChoiceChip(
                        label = item.order.displayReference(),
                        selected = item.order.id == entry.order.id,
                        onClick = { viewModel.selectOrder(item.order.id) },
                    )
                }
            }

            val deliveryError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
            if (!deliveryError.isNullOrBlank()) {
                InfoBanner(
                    message = deliveryError,
                    tone = BannerTone.ERROR,
                )
            }

            Surface(
                shape = OliveShapeTokens.xl,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(OliveSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = order.displayReference(),
                            style = MaterialTheme.typography.titleLarge.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        OrderStatusChip(status = entry.projection.status ?: order.status)
                    }

                    PriceText(
                        piastres = order.totalPiastres,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )

                    Text(
                        text = listOfNotNull(
                            customerFirstName,
                            order.addressStreetSnapshot,
                            entry.courier?.fullName,
                            if (isCourier) stringResource(Res.string.delivery_courier_only_label) else null,
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Surface(
                shape = OliveShapeTokens.lg,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(OliveSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    Text(
                        text = if (order.paymentMethod == PaymentMethod.CASH_ON_DELIVERY) {
                            stringResource(Res.string.delivery_method_cod)
                        } else {
                            stringResource(Res.string.delivery_method_instapay)
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(
                            Res.string.delivery_payment_status,
                            paymentStatusLabel(payStatus),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (payStatus == PaymentStatus.CONFIRMED) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        },
                    )

                    if (order.paymentMethod == PaymentMethod.INSTAPAY) {
                        val ref = entry.payment?.referenceCode
                        Text(
                            text = if (!ref.isNullOrBlank()) {
                                stringResource(Res.string.delivery_instapay_ref, ref)
                            } else {
                                stringResource(Res.string.delivery_instapay_no_ref)
                            },
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (!entry.canConfirmPayment) {
                        InfoBanner(
                            message = stringResource(Res.string.delivery_payment_role_locked),
                            tone = BannerTone.INFO,
                        )
                    } else if (payStatus != PaymentStatus.CONFIRMED) {
                        if (order.paymentMethod == PaymentMethod.CASH_ON_DELIVERY) {
                            SecondaryButton(
                                text = stringResource(Res.string.delivery_confirm_cash_cta),
                                onClick = { viewModel.confirmPayment(order.id) },
                                enabled = !state.isSubmitting,
                                leadingIcon = OliveIcons.Payments,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            SecondaryButton(
                                text = stringResource(Res.string.delivery_verify_instapay_cta),
                                onClick = { viewModel.confirmPayment(order.id) },
                                enabled = !state.isSubmitting,
                                leadingIcon = OliveIcons.CheckCircle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            TextAction(
                                text = stringResource(Res.string.delivery_reject_instapay_cta),
                                onClick = { viewModel.rejectPayment(order.id) },
                                enabled = !state.isSubmitting,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (entry.isDeliveryBlockedByUnconfirmedPayment) {
                InfoBanner(
                    message = stringResource(Res.string.delivery_blocked_unconfirmed),
                    tone = BannerTone.WARNING,
                )
            }

            PrimaryButton(
                text = stringResource(Res.string.delivery_mark_delivered_cta),
                onClick = { viewModel.markDelivered(order.id) },
                enabled = entry.canMarkDeliveredByRole &&
                    !entry.isDeliveryBlockedByUnconfirmedPayment &&
                    !state.isSubmitting,
                loading = state.isSubmitting,
                leadingIcon = OliveIcons.CheckCircle,
                modifier = Modifier.fillMaxWidth(),
            )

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

    if (showNavigation) {
        AdaptiveNavScaffold(
            items = pharmNavItems(
                newOrdersCount = newOrdersCount,
                dispatchCount = dispatchCount,
                deliveryCount = deliveryCount,
                role = state.role,
            ),
            selectedKey = "delivery",
            onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
            topBar = {
                OliveTopBar(
                    title = stringResource(Res.string.delivery_title),
                    onBack = onBack,
                )
            },
            modifier = modifier.fillMaxSize().safeDrawingPadding(),
        ) {
            body()
        }
    } else {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                OliveTopBar(
                    title = stringResource(Res.string.delivery_title),
                    onBack = onBack,
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                body()
            }
        }
    }
}
