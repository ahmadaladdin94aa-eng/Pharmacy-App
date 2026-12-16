package dev.dotp.rx.feat.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import dev.dotp.rx.core.design.plainTextClipEntry
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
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
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.feat.admin.resources.Res
import dev.dotp.rx.feat.admin.resources.action_cancel
import dev.dotp.rx.feat.admin.resources.action_close
import dev.dotp.rx.feat.admin.resources.action_copy
import dev.dotp.rx.feat.admin.resources.audit_actor_admin
import dev.dotp.rx.feat.admin.resources.audit_empty
import dev.dotp.rx.feat.admin.resources.audit_filter_all
import dev.dotp.rx.feat.admin.resources.audit_target
import dev.dotp.rx.feat.admin.resources.audit_title
import dev.dotp.rx.feat.admin.resources.copied_feedback
import dev.dotp.rx.feat.admin.resources.customers_empty
import dev.dotp.rx.feat.admin.resources.customers_inspect_audit_note
import dev.dotp.rx.feat.admin.resources.customers_inspect_title
import dev.dotp.rx.feat.admin.resources.customers_search_placeholder
import dev.dotp.rx.feat.admin.resources.customers_title
import dev.dotp.rx.feat.admin.resources.order_detail_audited_banner
import dev.dotp.rx.feat.admin.resources.order_detail_items_section
import dev.dotp.rx.feat.admin.resources.order_detail_prescriptions_section
import dev.dotp.rx.feat.admin.resources.order_detail_rx_confirm_cta
import dev.dotp.rx.feat.admin.resources.order_detail_rx_reason_label
import dev.dotp.rx.feat.admin.resources.order_detail_rx_reason_message
import dev.dotp.rx.feat.admin.resources.order_detail_rx_reason_title
import dev.dotp.rx.feat.admin.resources.order_detail_rx_url_banner
import dev.dotp.rx.feat.admin.resources.order_detail_title
import dev.dotp.rx.feat.admin.resources.order_detail_view_rx_cta
import dev.dotp.rx.feat.admin.resources.orders_empty
import dev.dotp.rx.feat.admin.resources.orders_filter_all
import dev.dotp.rx.feat.admin.resources.orders_status_all
import dev.dotp.rx.feat.admin.resources.orders_title
import dev.dotp.rx.feat.admin.resources.whitelabel_app_ar_label
import dev.dotp.rx.feat.admin.resources.whitelabel_app_en_label
import dev.dotp.rx.feat.admin.resources.whitelabel_command_header
import dev.dotp.rx.feat.admin.resources.whitelabel_hex_label
import dev.dotp.rx.feat.admin.resources.whitelabel_intro
import dev.dotp.rx.feat.admin.resources.whitelabel_properties_header
import dev.dotp.rx.feat.admin.resources.whitelabel_slug_label
import dev.dotp.rx.feat.admin.resources.whitelabel_title
import org.jetbrains.compose.resources.stringResource

// Derived from Olive Moss design system / OrdersInboxScreen pattern
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllOrdersScreen(
    viewModel: AllOrdersViewModel,
    pendingOrdersCount: Int,
    onOpenOrderDetail: (pharmacyId: String, orderId: String) -> Unit,
    onNavigateTab: (AdminRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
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
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.orders_title)) },
        bottomBar = {
            AdminBottomDock(
                selectedKey = "orders",
                pendingOrdersCount = pendingOrdersCount,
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
            if (state.isLoading) {
                LoadingState(modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    ) {
                        OliveChoiceChip(
                            label = stringResource(Res.string.orders_filter_all),
                            selected = state.selectedPharmacyId == null,
                            onClick = { viewModel.selectPharmacy(null) },
                        )
                        state.pharmacies.forEach { pharm ->
                            OliveChoiceChip(
                                label = if (isArabic) pharm.nameAr else pharm.nameEn,
                                selected = state.selectedPharmacyId == pharm.id,
                                onClick = { viewModel.selectPharmacy(pharm.id) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    ) {
                        OliveChoiceChip(
                            label = stringResource(Res.string.orders_status_all),
                            selected = state.selectedStatus == null,
                            onClick = { viewModel.selectStatus(null) },
                        )
                        OrderStatus.entries.forEach { st ->
                            OliveChoiceChip(
                                label = st.code,
                                selected = state.selectedStatus == st,
                                onClick = { viewModel.selectStatus(st) },
                            )
                        }
                    }

                    if (state.orders.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            EmptyState(
                                title = stringResource(Res.string.orders_title),
                                message = stringResource(Res.string.orders_empty),
                                icon = OliveIcons.Orders,
                            )
                        }
                    } else {
                        val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            items(state.orders, key = { it.order.id }) { row ->
                                val order = row.order
                                Surface(
                                    shape = OliveShapeTokens.lg,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenOrderDetail(order.pharmacyId, order.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(OliveSpacing.md),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                        ) {
                                            Text(order.displayReference(), style = MaterialTheme.typography.titleMedium.tabular())
                                            row.pharmacy?.let { p ->
                                                Text(
                                                    text = if (isArabic) p.nameAr else p.nameEn,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Text(
                                                text = Fmt.formatDateIso(order.createdAt, digits),
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                        ) {
                                            OrderStatusChip(status = order.status)
                                            PriceText(piastres = order.totalPiastres, style = MaterialTheme.typography.titleSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Derived from Olive Moss design system / OrderReviewScreen pattern
@Composable
fun AdminOrderDetailScreen(
    viewModel: AdminOrderDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.order_detail_title), onBack = onBack) },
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
            InfoBanner(message = stringResource(Res.string.order_detail_audited_banner), tone = BannerTone.INFO)

            if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(message = state.errorMessage.orEmpty(), tone = BannerTone.ERROR)
            }
            state.verifiedPrescriptionUrl?.let { url ->
                InfoBanner(message = stringResource(Res.string.order_detail_rx_url_banner, url), tone = BannerTone.SUCCESS)
            }

            state.order?.let { o ->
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
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(o.displayReference(), style = MaterialTheme.typography.headlineSmall.tabular())
                            OrderStatusChip(status = o.status)
                        }
                        state.pharmacy?.let { p ->
                            Text(if (isArabic) p.nameAr else p.nameEn, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(o.addressStreetSnapshot, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PriceText(piastres = o.totalPiastres, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            SectionHeader(title = stringResource(Res.string.order_detail_items_section))
            state.items.forEach { item ->
                Surface(
                    shape = OliveShapeTokens.md,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(OliveSpacing.md),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${if (isArabic) item.nameAr else item.nameEn} x${item.requestedQty}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        PriceText(piastres = item.unitPricePiastres * item.requestedQty, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            if (state.prescriptions.isNotEmpty()) {
                SectionHeader(title = stringResource(Res.string.order_detail_prescriptions_section))
                state.prescriptions.forEach { rx ->
                    SecondaryButton(
                        text = stringResource(Res.string.order_detail_view_rx_cta),
                        onClick = { viewModel.promptViewPrescription(rx.id) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (state.pendingRxIdForReason != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissRxPrompt,
            title = { Text(stringResource(Res.string.order_detail_rx_reason_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                    Text(stringResource(Res.string.order_detail_rx_reason_message), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = state.rxReasonInput,
                        onValueChange = viewModel::onRxReasonChanged,
                        label = { Text(stringResource(Res.string.order_detail_rx_reason_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = stringResource(Res.string.order_detail_rx_confirm_cta),
                    onClick = viewModel::confirmViewPrescription,
                )
            },
            dismissButton = {
                TextAction(
                    text = stringResource(Res.string.action_cancel),
                    onClick = viewModel::dismissRxPrompt,
                )
            },
        )
    }
}

// Derived from Olive Moss design system / CustomersListScreen pattern
@Composable
fun CrossCustomersScreen(
    viewModel: CrossCustomersViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.customers_title), onBack = onBack) },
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
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            SearchField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = stringResource(Res.string.customers_search_placeholder),
                onClear = { viewModel.onSearchQueryChanged("") },
            )

            if (state.rows.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.customers_title),
                    message = stringResource(Res.string.customers_empty),
                    icon = OliveIcons.Account,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    items(state.rows, key = { it.customer.id }) { row ->
                        val c = row.customer
                        val pharmName = row.pharmacy?.let { if (isArabic) it.nameAr else it.nameEn }.orEmpty()
                        OliveListRow(
                            title = c.fullName,
                            subtitle = "${c.phone} • $pharmName",
                            leadingIcon = OliveIcons.Account,
                            trailing = { Icon(OliveIcons.ChevronForward, contentDescription = null) },
                            onClick = { viewModel.inspectCustomer(c.id) },
                        )
                    }
                }
            }
        }
    }

    state.inspectedCustomer?.let { c ->
        AlertDialog(
            onDismissRequest = viewModel::closeInspection,
            title = { Text(stringResource(Res.string.customers_inspect_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                    InfoBanner(message = stringResource(Res.string.customers_inspect_audit_note), tone = BannerTone.INFO)
                    Text(c.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(c.phone, style = MaterialTheme.typography.bodyMedium.tabular())
                    state.inspectedAddresses.forEach { addr ->
                        Text("${addr.label}: ${addr.street}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextAction(
                    text = stringResource(Res.string.action_close),
                    onClick = viewModel::closeInspection,
                )
            },
        )
    }
}

// Derived from Olive Moss design system / AuditLogScreen pattern
@Composable
fun PlatformAuditScreen(
    viewModel: PlatformAuditViewModel,
    pendingOrdersCount: Int,
    onNavigateTab: (AdminRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.audit_title)) },
        bottomBar = {
            AdminBottomDock(
                selectedKey = "audit",
                pendingOrdersCount = pendingOrdersCount,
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
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            ) {
                OliveChoiceChip(
                    label = stringResource(Res.string.orders_filter_all),
                    selected = state.selectedPharmacyId == null,
                    onClick = { viewModel.selectPharmacy(null) },
                )
                state.pharmacies.forEach { pharm ->
                    OliveChoiceChip(
                        label = if (isArabic) pharm.nameAr else pharm.nameEn,
                        selected = state.selectedPharmacyId == pharm.id,
                        onClick = { viewModel.selectPharmacy(pharm.id) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            ) {
                OliveChoiceChip(
                    label = stringResource(Res.string.audit_filter_all),
                    selected = state.selectedAction == null,
                    onClick = { viewModel.selectAction(null) },
                )
                AuditAction.entries.forEach { act ->
                    OliveChoiceChip(
                        label = act.code,
                        selected = state.selectedAction == act,
                        onClick = { viewModel.selectAction(act) },
                    )
                }
            }

            if (state.entries.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.audit_title),
                    message = stringResource(Res.string.audit_empty),
                    icon = OliveIcons.Info,
                )
            } else {
                val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        Surface(
                            shape = OliveShapeTokens.md,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(entry.action.code, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        Fmt.formatDateIso(entry.createdAt, digits),
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = stringResource(Res.string.audit_target, entry.targetType, entry.targetId),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = entry.actorRole?.code ?: stringResource(Res.string.audit_actor_admin, entry.actorId),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Derived from Olive Moss design system / ExportDataScreen pattern
@Composable
fun WhiteLabelHelperScreen(
    viewModel: WhiteLabelHelperViewModel,
    pendingOrdersCount: Int,
    onNavigateTab: (AdminRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    var copiedFeedback by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.whitelabel_title)) },
        bottomBar = {
            AdminBottomDock(
                selectedKey = "whitelabel",
                pendingOrdersCount = pendingOrdersCount,
                onNavigateTab = onNavigateTab,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            Text(
                text = stringResource(Res.string.whitelabel_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            ) {
                state.pharmacies.forEach { pharm ->
                    OliveChoiceChip(
                        label = if (isArabic) pharm.nameAr else pharm.nameEn,
                        selected = state.slug == pharm.slug,
                        onClick = { viewModel.selectPharmacy(pharm) },
                    )
                }
            }

            OutlinedTextField(
                value = state.slug,
                onValueChange = {
                    copiedFeedback = false
                    viewModel.onSlugChanged(it)
                },
                label = { Text(stringResource(Res.string.whitelabel_slug_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.appNameAr,
                onValueChange = {
                    copiedFeedback = false
                    viewModel.onAppNameArChanged(it)
                },
                label = { Text(stringResource(Res.string.whitelabel_app_ar_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.appNameEn,
                onValueChange = {
                    copiedFeedback = false
                    viewModel.onAppNameEnChanged(it)
                },
                label = { Text(stringResource(Res.string.whitelabel_app_en_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.primaryHex,
                onValueChange = {
                    copiedFeedback = false
                    viewModel.onPrimaryHexChanged(it)
                },
                label = { Text(stringResource(Res.string.whitelabel_hex_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (copiedFeedback) {
                InfoBanner(message = stringResource(Res.string.copied_feedback), tone = BannerTone.SUCCESS)
            }

            SectionHeader(title = stringResource(Res.string.whitelabel_properties_header, state.cleanSlug))
            Surface(
                shape = OliveShapeTokens.md,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.propertiesContent,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(OliveSpacing.md),
                )
            }
            SecondaryButton(
                text = stringResource(Res.string.action_copy),
                onClick = {
                    coroutineScope.launch {
                        clipboard.setClipEntry(plainTextClipEntry(state.propertiesContent))
                        copiedFeedback = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(title = stringResource(Res.string.whitelabel_command_header))
            Surface(
                shape = OliveShapeTokens.md,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.gradleCommand,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.padding(OliveSpacing.md),
                )
            }
            PrimaryButton(
                text = stringResource(Res.string.action_copy),
                onClick = {
                    coroutineScope.launch {
                        clipboard.setClipEntry(plainTextClipEntry(state.gradleCommand))
                        copiedFeedback = true
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
