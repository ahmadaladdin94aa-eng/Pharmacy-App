package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import dev.dotp.rx.core.design.ConfirmDialog
import dev.dotp.rx.core.design.ErrorState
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
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.TimelineStep
import dev.dotp.rx.core.design.TimelineStepState
import dev.dotp.rx.core.design.UserPreferencesSection
import dev.dotp.rx.core.design.VerticalStepperTimeline
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.orderStatusLabel
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.OrderEvent
import dev.dotp.rx.core.model.OrderEventKind
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.account_consent_meta
import dev.dotp.rx.feat.client.resources.account_consent_regrant_cta
import dev.dotp.rx.feat.client.resources.account_consent_revoke_cta
import dev.dotp.rx.feat.client.resources.account_consent_revoke_message
import dev.dotp.rx.feat.client.resources.account_consent_revoke_title
import dev.dotp.rx.feat.client.resources.account_consent_status_granted
import dev.dotp.rx.feat.client.resources.account_consent_status_missing
import dev.dotp.rx.feat.client.resources.account_consent_status_revoked
import dev.dotp.rx.feat.client.resources.account_consents_section
import dev.dotp.rx.feat.client.resources.account_customer_section
import dev.dotp.rx.feat.client.resources.account_manage_addresses
import dev.dotp.rx.feat.client.resources.account_settings_section
import dev.dotp.rx.feat.client.resources.account_sign_out_cta
import dev.dotp.rx.feat.client.resources.account_sign_out_message
import dev.dotp.rx.feat.client.resources.account_sign_out_title
import dev.dotp.rx.feat.client.resources.account_title
import dev.dotp.rx.feat.client.resources.cart_delivery_fee
import dev.dotp.rx.feat.client.resources.cart_subtotal
import dev.dotp.rx.feat.client.resources.cart_total
import dev.dotp.rx.feat.client.resources.tracking_accept_alt
import dev.dotp.rx.feat.client.resources.tracking_alt_details
import dev.dotp.rx.feat.client.resources.tracking_cancel_dialog_message
import dev.dotp.rx.feat.client.resources.tracking_cancel_dialog_title
import dev.dotp.rx.feat.client.resources.tracking_cancel_order_cta
import dev.dotp.rx.feat.client.resources.tracking_confirm_quote_cta
import dev.dotp.rx.feat.client.resources.tracking_conflicts_warning
import dev.dotp.rx.feat.client.resources.tracking_countdown_info
import dev.dotp.rx.feat.client.resources.tracking_courier_section
import dev.dotp.rx.feat.client.resources.tracking_courier_vehicle
import dev.dotp.rx.feat.client.resources.tracking_decision_accepted
import dev.dotp.rx.feat.client.resources.tracking_decision_declined
import dev.dotp.rx.feat.client.resources.tracking_decision_pending
import dev.dotp.rx.feat.client.resources.tracking_decline_alt
import dev.dotp.rx.feat.client.resources.tracking_event_actor_customer
import dev.dotp.rx.feat.client.resources.tracking_event_actor_staff
import dev.dotp.rx.feat.client.resources.tracking_event_actor_system
import dev.dotp.rx.feat.client.resources.tracking_expired_info
import dev.dotp.rx.feat.client.resources.tracking_instapay_amount
import dev.dotp.rx.feat.client.resources.tracking_instapay_handle
import dev.dotp.rx.feat.client.resources.tracking_instapay_ref_label
import dev.dotp.rx.feat.client.resources.tracking_instapay_ref_placeholder
import dev.dotp.rx.feat.client.resources.tracking_instapay_section
import dev.dotp.rx.feat.client.resources.tracking_item_alternative
import dev.dotp.rx.feat.client.resources.tracking_item_available
import dev.dotp.rx.feat.client.resources.tracking_item_unavailable
import dev.dotp.rx.feat.client.resources.tracking_items_section
import dev.dotp.rx.feat.client.resources.tracking_not_found
import dev.dotp.rx.feat.client.resources.tracking_payment_status_label
import dev.dotp.rx.feat.client.resources.tracking_prescriptions_section
import dev.dotp.rx.feat.client.resources.tracking_quote_banner
import dev.dotp.rx.feat.client.resources.tracking_request_requote_cta
import dev.dotp.rx.feat.client.resources.tracking_requote_dialog_message
import dev.dotp.rx.feat.client.resources.tracking_requote_dialog_title
import dev.dotp.rx.feat.client.resources.tracking_submit_payment_cta
import dev.dotp.rx.feat.client.resources.tracking_timeline_section
import dev.dotp.rx.feat.client.resources.tracking_title
import org.jetbrains.compose.resources.stringResource

// Source design:
// - docs/design/stitch_neighborhood_pharmacy_android_app/olive_6._order_tracking/code.html
// - docs/design/stitch_neighborhood_pharmacy_android_app/olive_5._pharmacist_reply/code.html
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderTrackingScreen(
    viewModel: OrderTrackingViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCancelDialog by remember { mutableStateOf(false) }
    var showRequoteDialog by remember { mutableStateOf(false) }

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
            val titleRef = state.order?.displayReference().orEmpty()
            OliveTopBar(
                title = if (titleRef.isNotEmpty()) {
                    stringResource(Res.string.tracking_title, titleRef)
                } else {
                    stringResource(Res.string.tracking_timeline_section)
                },
                onBack = onBack,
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
                state.notFound || state.order == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(OliveSpacing.pageMargin),
                    ) {
                        ErrorState(
                            message = stringResource(Res.string.tracking_not_found),
                            onRetry = onBack,
                        )
                    }
                }
                else -> {
                    val order = state.order!!
                    val status = state.effectiveStatus ?: order.status
                    val timelineSteps = buildTimelineSteps(status = status, events = state.events)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = order.displayReference(),
                            style = MaterialTheme.typography.headlineLarge.tabular(),
                        )
                        OrderStatusChip(status = status)
                    }

                    if (!state.actionError.isNullOrBlank()) {
                        InfoBanner(
                            message = state.actionError.orEmpty(),
                            tone = BannerTone.ERROR,
                        )
                    }

                    val conflictsCount = state.projection?.conflicts?.size ?: 0
                    if (conflictsCount > 0) {
                        val countStr = formatDigitsForLocale(conflictsCount, language)
                        InfoBanner(
                            message = stringResource(Res.string.tracking_conflicts_warning, countStr),
                            tone = BannerTone.WARNING,
                        )
                    }

                    if (state.isExpiredOnClientClock) {
                        InfoBanner(
                            message = stringResource(Res.string.tracking_expired_info),
                            tone = BannerTone.WARNING,
                        )
                    } else if (state.expiresInMinutes != null && !status.isTerminal) {
                        val minStr = formatDigitsForLocale(state.expiresInMinutes!!.toInt(), language)
                        InfoBanner(
                            message = stringResource(Res.string.tracking_countdown_info, minStr),
                            tone = BannerTone.INFO,
                        )
                    }

                    if (status == OrderStatus.AWAITING_CUSTOMER) {
                        InfoBanner(
                            message = stringResource(Res.string.tracking_quote_banner),
                            tone = BannerTone.INFO,
                        )
                    }

                    SectionHeader(title = stringResource(Res.string.tracking_items_section))

                    state.items.forEach { item ->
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

                                val availText = when (item.availability) {
                                    ItemAvailability.AVAILABLE -> stringResource(Res.string.tracking_item_available)
                                    ItemAvailability.UNAVAILABLE -> stringResource(Res.string.tracking_item_unavailable)
                                    ItemAvailability.ALTERNATIVE_PROPOSED -> stringResource(Res.string.tracking_item_alternative)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = availText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (item.availability) {
                                            ItemAvailability.AVAILABLE -> MaterialTheme.colorScheme.primary
                                            ItemAvailability.UNAVAILABLE -> MaterialTheme.colorScheme.error
                                            ItemAvailability.ALTERNATIVE_PROPOSED -> MaterialTheme.colorScheme.tertiary
                                        },
                                    )
                                    PriceText(
                                        piastres = item.unitPricePiastres * item.requestedQty,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }

                                if (item.availability == ItemAvailability.ALTERNATIVE_PROPOSED) {
                                    val altName = if (isArabic) {
                                        item.alternativeNameAr ?: item.nameAr
                                    } else {
                                        item.alternativeNameEn ?: item.nameEn
                                    }
                                    val altQtyStr = formatDigitsForLocale(item.alternativeQty ?: item.requestedQty, language)
                                    Text(
                                        text = stringResource(Res.string.tracking_alt_details, altName, altQtyStr),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    item.alternativeUnitPricePiastres?.let { altPrice ->
                                        PriceText(
                                            piastres = altPrice * (item.alternativeQty ?: item.requestedQty),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }

                                    val currentDecision = state.itemDecisions[item.id] ?: item.customerDecision
                                    if (status == OrderStatus.AWAITING_CUSTOMER) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                                        ) {
                                            FilterChip(
                                                selected = currentDecision == CustomerDecision.ACCEPTED,
                                                onClick = {
                                                    viewModel.setAlternativeDecision(item.id, CustomerDecision.ACCEPTED)
                                                },
                                                shape = OliveShapeTokens.full,
                                                label = { Text(stringResource(Res.string.tracking_accept_alt)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = OliveSpacing.touchMin),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                ),
                                            )
                                            FilterChip(
                                                selected = currentDecision == CustomerDecision.DECLINED,
                                                onClick = {
                                                    viewModel.setAlternativeDecision(item.id, CustomerDecision.DECLINED)
                                                },
                                                shape = OliveShapeTokens.full,
                                                label = { Text(stringResource(Res.string.tracking_decline_alt)) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = OliveSpacing.touchMin),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                                ),
                                            )
                                        }
                                    } else {
                                        val decisionText = when (currentDecision) {
                                            CustomerDecision.ACCEPTED -> stringResource(Res.string.tracking_decision_accepted)
                                            CustomerDecision.DECLINED -> stringResource(Res.string.tracking_decision_declined)
                                            CustomerDecision.PENDING -> stringResource(Res.string.tracking_decision_pending)
                                        }
                                        Text(
                                            text = decisionText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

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
                                Text(stringResource(Res.string.cart_subtotal), style = MaterialTheme.typography.bodyMedium)
                                PriceText(piastres = order.subtotalPiastres, style = MaterialTheme.typography.titleMedium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(Res.string.cart_delivery_fee), style = MaterialTheme.typography.bodyMedium)
                                PriceText(piastres = order.deliveryFeePiastres, style = MaterialTheme.typography.titleMedium)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stringResource(Res.string.cart_total), style = MaterialTheme.typography.titleLarge)
                                PriceText(
                                    piastres = order.totalPiastres,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (status == OrderStatus.AWAITING_CUSTOMER) {
                        PrimaryButton(
                            text = stringResource(Res.string.tracking_confirm_quote_cta),
                            onClick = viewModel::confirmQuote,
                            enabled = state.canConfirmQuote,
                            loading = state.isSubmitting,
                            leadingIcon = OliveIcons.Check,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SecondaryButton(
                            text = stringResource(Res.string.tracking_request_requote_cta),
                            onClick = { showRequoteDialog = true },
                            enabled = state.canRequestRequote,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (order.paymentMethod == PaymentMethod.INSTAPAY) {
                        SectionHeader(title = stringResource(Res.string.tracking_instapay_section))
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                            ) {
                                state.pharmacy?.instaPayHandle?.let { handle ->
                                    Text(
                                        text = stringResource(Res.string.tracking_instapay_handle, handle),
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.tracking_instapay_amount),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    PriceText(
                                        piastres = order.totalPiastres,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        Res.string.tracking_payment_status_label,
                                        paymentStatusLabel(state.effectivePaymentStatus),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state.canSubmitInstaPay) {
                                    OutlinedTextField(
                                        value = state.instaPayReferenceInput,
                                        onValueChange = viewModel::onInstaPayRefChanged,
                                        singleLine = true,
                                        shape = OliveShapeTokens.md,
                                        label = { Text(stringResource(Res.string.tracking_instapay_ref_label)) },
                                        placeholder = { Text(stringResource(Res.string.tracking_instapay_ref_placeholder)) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    PrimaryButton(
                                        text = stringResource(Res.string.tracking_submit_payment_cta),
                                        onClick = viewModel::submitInstaPayPayment,
                                        enabled = state.instaPayReferenceInput.isNotBlank() && !state.isSubmitting,
                                        loading = state.isSubmitting,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }

                    state.courier?.takeIf { status == OrderStatus.OUT_FOR_DELIVERY }?.let { courier ->
                        SectionHeader(title = stringResource(Res.string.tracking_courier_section))
                        OliveListRow(
                            title = courier.fullName,
                            subtitle = listOfNotNull(
                                courier.phone,
                                courier.vehicleType?.let { stringResource(Res.string.tracking_courier_vehicle, it) },
                            ).joinToString(" • "),
                            leadingIcon = OliveIcons.Phone,
                        )
                    }

                    if (state.prescriptions.isNotEmpty()) {
                        SectionHeader(title = stringResource(Res.string.tracking_prescriptions_section))
                        state.prescriptions.forEach { rx ->
                            OliveListRow(
                                title = rx.storagePath.substringAfterLast('/'),
                                subtitle = rx.mimeType,
                                leadingIcon = OliveIcons.Upload,
                            )
                        }
                    }

                    SectionHeader(title = stringResource(Res.string.tracking_timeline_section))
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        VerticalStepperTimeline(
                            steps = timelineSteps,
                            modifier = Modifier.padding(OliveSpacing.md),
                        )
                    }

                    if (state.canCancel) {
                        TextAction(
                            text = stringResource(Res.string.tracking_cancel_order_cta),
                            onClick = { showCancelDialog = true },
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(OliveSpacing.lg))
                    }
                }
            }
        }
    }

    if (showCancelDialog) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_cancel_dialog_title),
            message = stringResource(Res.string.tracking_cancel_dialog_message),
            confirmLabel = stringResource(Res.string.tracking_cancel_order_cta),
            onConfirm = {
                showCancelDialog = false
                viewModel.cancelOrder()
            },
            onDismiss = { showCancelDialog = false },
            destructive = true,
        )
    }

    if (showRequoteDialog) {
        ConfirmDialog(
            title = stringResource(Res.string.tracking_requote_dialog_title),
            message = stringResource(Res.string.tracking_requote_dialog_message),
            confirmLabel = stringResource(Res.string.tracking_request_requote_cta),
            onConfirm = {
                showRequoteDialog = false
                viewModel.requestRequote()
            },
            onDismiss = { showRequoteDialog = false },
        )
    }
}

@Composable
private fun buildTimelineSteps(
    status: OrderStatus,
    events: List<OrderEvent>,
): List<TimelineStep> {
    val happyPath = listOf(
        OrderStatus.SENT,
        OrderStatus.UNDER_REVIEW,
        OrderStatus.AWAITING_CUSTOMER,
        OrderStatus.PREPARING,
        OrderStatus.OUT_FOR_DELIVERY,
        OrderStatus.DELIVERED,
    )

    val eventByStatus = events
        .filter { it.kind == OrderEventKind.STATUS_CHANGE && it.toStatus != null }
        .associateBy { it.toStatus!! }

    val customerActor = stringResource(Res.string.tracking_event_actor_customer)
    val staffActor = stringResource(Res.string.tracking_event_actor_staff)
    val systemActor = stringResource(Res.string.tracking_event_actor_system)

    fun actorLabel(actor: Actor): String = when (actor) {
        Actor.CUSTOMER -> customerActor
        Actor.STAFF -> staffActor
        Actor.SYSTEM -> systemActor
    }

    val isTerminalFailure = status == OrderStatus.REJECTED ||
        status == OrderStatus.CANCELLED_BY_CUSTOMER ||
        status == OrderStatus.CANCELLED_BY_PHARMACY ||
        status == OrderStatus.EXPIRED

    val reachedStatuses = eventByStatus.keys
    val currentHappyIdx = happyPath.indexOf(status)

    val baseSteps = happyPath.mapIndexedNotNull { idx, milestone ->
        val recordedEvent = eventByStatus[milestone]
        if (isTerminalFailure && recordedEvent == null) {
            return@mapIndexedNotNull null
        }
        val stepState = when {
            status == milestone && milestone == OrderStatus.DELIVERED -> TimelineStepState.COMPLETED
            status == milestone -> TimelineStepState.CURRENT
            milestone in reachedStatuses || (currentHappyIdx >= 0 && idx < currentHappyIdx) ->
                TimelineStepState.COMPLETED
            else -> TimelineStepState.UPCOMING
        }
        TimelineStep(
            title = orderStatusLabel(milestone),
            subtitle = recordedEvent?.let { ev ->
                listOfNotNull(actorLabel(ev.actor), ev.note).joinToString(" • ")
            },
            timestamp = recordedEvent?.serverSeq?.let { "#$it" },
            state = stepState,
        )
    }

    return if (isTerminalFailure) {
        val terminalEvent = eventByStatus[status]
        baseSteps + TimelineStep(
            title = orderStatusLabel(status),
            subtitle = terminalEvent?.let { ev ->
                listOfNotNull(actorLabel(ev.actor), ev.note).joinToString(" • ")
            },
            timestamp = terminalEvent?.serverSeq?.let { "#$it" },
            state = TimelineStepState.TERMINAL_ERROR,
        )
    } else {
        baseSteps
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_2._home/code.html
@Composable
fun AccountScreen(
    viewModel: AccountViewModel,
    activeOrdersCount: Int,
    cartCount: Int,
    onManageAddresses: () -> Unit,
    onSignedOut: () -> Unit,
    onNavigateTab: (ClientRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val localeLanguage = LocalLocale.current.language
    val policyTexts = consentBodyMap()
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var revokingConsentType by remember { mutableStateOf<ConsentType?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AccountEvent.SignedOut -> onSignedOut()
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(title = stringResource(Res.string.account_title))
        },
        bottomBar = {
            ClientBottomDock(
                selectedKey = "account",
                activeOrdersCount = activeOrdersCount,
                cartCount = cartCount,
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

            SectionHeader(title = stringResource(Res.string.account_customer_section))

            state.customer?.let { customer ->
                OliveListRow(
                    title = customer.fullName,
                    subtitle = customer.phone,
                    leadingIcon = OliveIcons.Account,
                )
            }

            state.pharmacy?.let { pharmacy ->
                OliveListRow(
                    title = if (isArabic) pharmacy.nameAr else pharmacy.nameEn,
                    subtitle = pharmacy.addressLine,
                    leadingIcon = OliveIcons.Medication,
                )
            }

            SectionHeader(title = stringResource(Res.string.account_settings_section))
            OliveListRow(
                title = stringResource(Res.string.account_manage_addresses),
                leadingIcon = OliveIcons.Location,
                trailing = {
                    androidx.compose.material3.Icon(
                        imageVector = OliveIcons.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                onClick = onManageAddresses,
            )

            UserPreferencesSection(
                settings = state.userSettings,
                onSelectThemeMode = viewModel::setThemeMode,
                onSelectFontPreference = viewModel::setFontPreference,
                showLanguageRow = true,
            )

            SectionHeader(title = stringResource(Res.string.account_consents_section))
            ConsentType.entries.forEach { consentType ->
                val latest = state.latestConsents[consentType]
                val isGranted = latest != null && latest.granted && latest.revokedAt == null
                val statusLabel = when {
                    latest == null -> stringResource(Res.string.account_consent_status_missing)
                    isGranted -> stringResource(Res.string.account_consent_status_granted)
                    else -> stringResource(Res.string.account_consent_status_revoked)
                }
                val metaLine = latest?.let {
                    stringResource(
                        Res.string.account_consent_meta,
                        it.policyVersion,
                        it.locale,
                        it.textHash.take(12),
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
                                text = consentTitleFor(consentType),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = OliveShapeTokens.full,
                                color = if (isGranted) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isGranted) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                    modifier = Modifier.padding(
                                        horizontal = OliveSpacing.sm,
                                        vertical = OliveSpacing.xs,
                                    ),
                                )
                            }
                        }
                        if (metaLine != null) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isGranted) {
                            TextAction(
                                text = stringResource(Res.string.account_consent_revoke_cta),
                                onClick = { revokingConsentType = consentType },
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            SecondaryButton(
                                text = stringResource(Res.string.account_consent_regrant_cta),
                                onClick = {
                                    viewModel.grantConsent(
                                        type = consentType,
                                        localeCode = localeLanguage,
                                        policyText = policyTexts[consentType].orEmpty(),
                                    )
                                },
                                enabled = !state.isSavingConsent,
                                leadingIcon = OliveIcons.Check,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(OliveSpacing.sm))

            SecondaryButton(
                text = stringResource(Res.string.account_sign_out_cta),
                onClick = { showSignOutConfirm = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    revokingConsentType?.let { targetType ->
        ConfirmDialog(
            title = stringResource(
                Res.string.account_consent_revoke_title,
                consentTitleFor(targetType),
            ),
            message = stringResource(Res.string.account_consent_revoke_message),
            confirmLabel = stringResource(Res.string.account_consent_revoke_cta),
            onConfirm = {
                revokingConsentType = null
                viewModel.revokeConsent(
                    type = targetType,
                    localeCode = localeLanguage,
                    policyText = policyTexts[targetType].orEmpty(),
                )
            },
            onDismiss = { revokingConsentType = null },
            destructive = true,
        )
    }

    if (showSignOutConfirm) {
        ConfirmDialog(
            title = stringResource(Res.string.account_sign_out_title),
            message = stringResource(Res.string.account_sign_out_message),
            confirmLabel = stringResource(Res.string.account_sign_out_cta),
            onConfirm = {
                showSignOutConfirm = false
                viewModel.signOut()
            },
            onDismiss = { showSignOutConfirm = false },
            destructive = true,
        )
    }
}
