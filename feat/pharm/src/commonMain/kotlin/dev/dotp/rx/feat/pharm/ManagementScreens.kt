package dev.dotp.rx.feat.pharm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import dev.dotp.rx.core.design.plainTextClipEntry
import dev.dotp.rx.core.common.DesktopShortcutCommand
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.design.AdaptiveManagementContainer
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.LocalWindowSizeClass
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveListRow
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.WindowSizeClass
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OnShortcutCommand
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PlatformVerticalScrollbar
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.action_cancel
import dev.dotp.rx.feat.pharm.resources.action_save
import dev.dotp.rx.feat.pharm.resources.audit_empty
import dev.dotp.rx.feat.pharm.resources.audit_filter_all
import dev.dotp.rx.feat.pharm.resources.audit_filter_exports
import dev.dotp.rx.feat.pharm.resources.audit_filter_prescriptions
import dev.dotp.rx.feat.pharm.resources.audit_filter_pricing
import dev.dotp.rx.feat.pharm.resources.audit_filter_views
import dev.dotp.rx.feat.pharm.resources.audit_target
import dev.dotp.rx.feat.pharm.resources.audit_title
import dev.dotp.rx.feat.pharm.resources.couriers_active_toggle
import dev.dotp.rx.feat.pharm.resources.couriers_add_cta
import dev.dotp.rx.feat.pharm.resources.couriers_edit_title
import dev.dotp.rx.feat.pharm.resources.couriers_empty
import dev.dotp.rx.feat.pharm.resources.couriers_name_label
import dev.dotp.rx.feat.pharm.resources.couriers_new_title
import dev.dotp.rx.feat.pharm.resources.couriers_no_staff_link
import dev.dotp.rx.feat.pharm.resources.couriers_phone_label
import dev.dotp.rx.feat.pharm.resources.couriers_staff_link_label
import dev.dotp.rx.feat.pharm.resources.couriers_title
import dev.dotp.rx.feat.pharm.resources.couriers_vehicle_label
import dev.dotp.rx.feat.pharm.resources.customers_addresses
import dev.dotp.rx.feat.pharm.resources.customers_detail_title
import dev.dotp.rx.feat.pharm.resources.customers_empty
import dev.dotp.rx.feat.pharm.resources.customers_no_orders
import dev.dotp.rx.feat.pharm.resources.customers_orders_history
import dev.dotp.rx.feat.pharm.resources.customers_search_placeholder
import dev.dotp.rx.feat.pharm.resources.customers_title
import dev.dotp.rx.feat.pharm.resources.export_copied_feedback
import dev.dotp.rx.feat.pharm.resources.export_copy_cta
import dev.dotp.rx.feat.pharm.resources.export_nonblocking_notice
import dev.dotp.rx.feat.pharm.resources.export_orders_cta
import dev.dotp.rx.feat.pharm.resources.export_preview_placeholder
import dev.dotp.rx.feat.pharm.resources.export_products_cta
import dev.dotp.rx.feat.pharm.resources.export_save_as_cta
import dev.dotp.rx.feat.pharm.resources.export_saved_feedback
import dev.dotp.rx.feat.pharm.resources.export_title
import dev.dotp.rx.feat.pharm.resources.mgmt_permission_denied
import dev.dotp.rx.feat.pharm.resources.reports_delivered_card_title
import dev.dotp.rx.feat.pharm.resources.reports_no_data
import dev.dotp.rx.feat.pharm.resources.reports_response_time_card_title
import dev.dotp.rx.feat.pharm.resources.reports_sales_card_title
import dev.dotp.rx.feat.pharm.resources.reports_status_breakdown_title
import dev.dotp.rx.feat.pharm.resources.reports_title
import dev.dotp.rx.feat.pharm.resources.reports_top_products_title
import dev.dotp.rx.feat.pharm.resources.reports_window_24h
import dev.dotp.rx.feat.pharm.resources.reports_window_30d
import dev.dotp.rx.feat.pharm.resources.reports_window_7d
import dev.dotp.rx.feat.pharm.resources.settings_accepting_orders
import dev.dotp.rx.feat.pharm.resources.settings_address_label
import dev.dotp.rx.feat.pharm.resources.settings_answer_timeout_label
import dev.dotp.rx.feat.pharm.resources.settings_closed_ar_label
import dev.dotp.rx.feat.pharm.resources.settings_closed_en_label
import dev.dotp.rx.feat.pharm.resources.settings_confirm_timeout_label
import dev.dotp.rx.feat.pharm.resources.settings_instapay_label
import dev.dotp.rx.feat.pharm.resources.settings_name_ar_label
import dev.dotp.rx.feat.pharm.resources.settings_name_en_label
import dev.dotp.rx.feat.pharm.resources.settings_phone_label
import dev.dotp.rx.feat.pharm.resources.settings_require_instapay
import dev.dotp.rx.feat.pharm.resources.settings_save_cta
import dev.dotp.rx.feat.pharm.resources.settings_saved_feedback
import dev.dotp.rx.feat.pharm.resources.settings_title
import dev.dotp.rx.feat.pharm.resources.staff_activate_cta
import dev.dotp.rx.feat.pharm.resources.staff_active_status
import dev.dotp.rx.feat.pharm.resources.staff_add_cta
import dev.dotp.rx.feat.pharm.resources.staff_deactivate_cta
import dev.dotp.rx.feat.pharm.resources.staff_edit_title
import dev.dotp.rx.feat.pharm.resources.staff_empty
import dev.dotp.rx.feat.pharm.resources.staff_inactive_status
import dev.dotp.rx.feat.pharm.resources.staff_name_label
import dev.dotp.rx.feat.pharm.resources.staff_new_title
import dev.dotp.rx.feat.pharm.resources.staff_phone_label
import dev.dotp.rx.feat.pharm.resources.staff_role_label
import dev.dotp.rx.feat.pharm.resources.staff_title
import dev.dotp.rx.feat.pharm.resources.table_header_action
import dev.dotp.rx.feat.pharm.resources.table_header_eta
import dev.dotp.rx.feat.pharm.resources.table_header_fee
import dev.dotp.rx.feat.pharm.resources.table_header_name
import dev.dotp.rx.feat.pharm.resources.table_header_orders
import dev.dotp.rx.feat.pharm.resources.table_header_phone
import dev.dotp.rx.feat.pharm.resources.table_header_role
import dev.dotp.rx.feat.pharm.resources.table_header_status
import dev.dotp.rx.feat.pharm.resources.table_header_target
import dev.dotp.rx.feat.pharm.resources.table_header_time
import dev.dotp.rx.feat.pharm.resources.table_header_vehicle
import dev.dotp.rx.feat.pharm.resources.zones_active_toggle
import dev.dotp.rx.feat.pharm.resources.zones_add_cta
import dev.dotp.rx.feat.pharm.resources.zones_edit_title
import dev.dotp.rx.feat.pharm.resources.zones_empty
import dev.dotp.rx.feat.pharm.resources.zones_eta_display
import dev.dotp.rx.feat.pharm.resources.zones_eta_label
import dev.dotp.rx.feat.pharm.resources.zones_fee_display
import dev.dotp.rx.feat.pharm.resources.zones_fee_label
import dev.dotp.rx.feat.pharm.resources.zones_min_order_display
import dev.dotp.rx.feat.pharm.resources.zones_min_order_label
import dev.dotp.rx.feat.pharm.resources.zones_name_ar_label
import dev.dotp.rx.feat.pharm.resources.zones_name_en_label
import dev.dotp.rx.feat.pharm.resources.zones_new_title
import dev.dotp.rx.feat.pharm.resources.zones_title
import org.jetbrains.compose.resources.stringResource

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun DeliveryZonesScreen(
    viewModel: DeliveryZonesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    val listState = rememberLazyListState()

    OnShortcutCommand(
        command = DesktopShortcutCommand.NEW_ITEM,
        enabled = state.canManage && state.editor == null,
    ) {
        viewModel.startAdd()
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.zones_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canManage) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                PrimaryButton(
                    text = stringResource(Res.string.zones_add_cta),
                    onClick = viewModel::startAdd,
                    leadingIcon = OliveIcons.Add,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (LocalWindowSizeClass.current == WindowSizeClass.EXPANDED && state.zones.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = OliveShapeTokens.sm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.table_header_name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.5f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_fee),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_eta),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                    }
                }

            if (state.zones.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.zones_title),
                    message = stringResource(Res.string.zones_empty),
                    icon = OliveIcons.Location,
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                    items(state.zones, key = { it.id }) { zone ->
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.startEdit(zone) },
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
                                    Text(
                                        text = if (isArabic) zone.nameAr else zone.nameEn,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Switch(
                                        checked = zone.isActive,
                                        onCheckedChange = null,
                                    )
                                }
                                Text(
                                    text = if (isArabic) zone.nameEn else zone.nameAr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                                ) {
                                    Text(
                                        text = stringResource(
                                            Res.string.zones_fee_display,
                                            formatPiastresForLocale(zone.feePiastres, language),
                                        ),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                    )
                                    Text(
                                        text = stringResource(
                                            Res.string.zones_min_order_display,
                                            formatPiastresForLocale(zone.minOrderPiastres, language),
                                        ),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                    )
                                    Text(
                                        text = stringResource(
                                            Res.string.zones_eta_display,
                                            formatDigitsForLocale(zone.estimatedMinutes, language),
                                        ),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                    )
                                }
                            }
                        }
                    }
                    }
                    PlatformVerticalScrollbar(
                        listState = listState,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
        }
    }

    state.editor?.let { form ->
        OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG, enabled = !state.isSaving) {
            viewModel.save()
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissEditor,
            title = {
                Text(
                    if (form.editingId == null) stringResource(Res.string.zones_new_title)
                    else stringResource(Res.string.zones_edit_title),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    val zoneError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                    if (!zoneError.isNullOrBlank()) {
                        InfoBanner(message = zoneError, tone = BannerTone.ERROR)
                    }
                    OutlinedTextField(
                        value = form.nameAr,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(nameAr = v) } },
                        label = { Text(stringResource(Res.string.zones_name_ar_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.nameEn,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(nameEn = v) } },
                        label = { Text(stringResource(Res.string.zones_name_en_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.feeEgp,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(feeEgp = v) } },
                        label = { Text(stringResource(Res.string.zones_fee_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.minOrderEgp,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(minOrderEgp = v) } },
                        label = { Text(stringResource(Res.string.zones_min_order_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.etaMinutes,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(etaMinutes = v) } },
                        label = { Text(stringResource(Res.string.zones_eta_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = OliveSpacing.touchMin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(Res.string.zones_active_toggle), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = form.isActive,
                            onCheckedChange = { checked -> viewModel.updateEditor { it.copy(isActive = checked) } },
                        )
                    }
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = stringResource(Res.string.action_save),
                    onClick = viewModel::save,
                    loading = state.isSaving,
                )
            },
            dismissButton = {
                TextAction(
                    text = stringResource(Res.string.action_cancel),
                    onClick = viewModel::dismissEditor,
                )
            },
        )
    }
}

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun CouriersScreen(
    viewModel: CouriersViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    OnShortcutCommand(
        command = DesktopShortcutCommand.NEW_ITEM,
        enabled = state.canManage && state.editor == null,
    ) {
        viewModel.startAdd()
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.couriers_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canManage) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                PrimaryButton(
                    text = stringResource(Res.string.couriers_add_cta),
                    onClick = viewModel::startAdd,
                    leadingIcon = OliveIcons.Add,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (LocalWindowSizeClass.current == WindowSizeClass.EXPANDED && state.couriers.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = OliveShapeTokens.sm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.table_header_name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.5f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_phone),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_vehicle),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                    }
                }

            if (state.couriers.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.couriers_title),
                    message = stringResource(Res.string.couriers_empty),
                    icon = OliveIcons.Delivery,
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        items(state.couriers, key = { it.id }) { courier ->
                            OliveListRow(
                                title = courier.fullName,
                                subtitle = listOfNotNull(courier.phone, courier.vehicleType).joinToString(" • "),
                                leadingIcon = OliveIcons.Delivery,
                                trailing = {
                                    Switch(checked = courier.isActive, onCheckedChange = null)
                                },
                                onClick = { viewModel.startEdit(courier) },
                            )
                        }
                    }
                    PlatformVerticalScrollbar(
                        listState = listState,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
        }
    }

    state.editor?.let { form ->
        OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG, enabled = !state.isSaving) {
            viewModel.save()
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissEditor,
            title = {
                Text(
                    if (form.editingId == null) stringResource(Res.string.couriers_new_title)
                    else stringResource(Res.string.couriers_edit_title),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    val courierError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                    if (!courierError.isNullOrBlank()) {
                        InfoBanner(message = courierError, tone = BannerTone.ERROR)
                    }
                    OutlinedTextField(
                        value = form.fullName,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(fullName = v) } },
                        label = { Text(stringResource(Res.string.couriers_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.phone,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(phone = v) } },
                        label = { Text(stringResource(Res.string.couriers_phone_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.vehicleType,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(vehicleType = v) } },
                        label = { Text(stringResource(Res.string.couriers_vehicle_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(Res.string.couriers_staff_link_label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = OliveSpacing.touchMin)
                            .clickable { viewModel.updateEditor { it.copy(staffUserId = null) } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = form.staffUserId == null,
                            onClick = { viewModel.updateEditor { it.copy(staffUserId = null) } },
                        )
                        Text(
                            text = stringResource(Res.string.couriers_no_staff_link),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    state.staffCandidates.forEach { staffMember ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = OliveSpacing.touchMin)
                                .clickable { viewModel.updateEditor { it.copy(staffUserId = staffMember.id) } },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = form.staffUserId == staffMember.id,
                                onClick = { viewModel.updateEditor { it.copy(staffUserId = staffMember.id) } },
                            )
                            Text(
                                text = "${staffMember.fullName} (${roleLabel(staffMember.role)})",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = OliveSpacing.touchMin),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(Res.string.couriers_active_toggle), style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = form.isActive,
                            onCheckedChange = { checked -> viewModel.updateEditor { it.copy(isActive = checked) } },
                        )
                    }
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = stringResource(Res.string.action_save),
                    onClick = viewModel::save,
                    loading = state.isSaving,
                )
            },
            dismissButton = {
                TextAction(
                    text = stringResource(Res.string.action_cancel),
                    onClick = viewModel::dismissEditor,
                )
            },
        )
    }
}

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun StaffManagementScreen(
    viewModel: StaffManagementViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    OnShortcutCommand(
        command = DesktopShortcutCommand.NEW_ITEM,
        enabled = state.canManage && state.editor == null,
    ) {
        viewModel.startAdd()
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.staff_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canManage) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                val staffError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                if (!staffError.isNullOrBlank()) {
                    InfoBanner(message = staffError, tone = BannerTone.ERROR)
                }

                PrimaryButton(
                    text = stringResource(Res.string.staff_add_cta),
                    onClick = viewModel::startAdd,
                    leadingIcon = OliveIcons.Add,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (LocalWindowSizeClass.current == WindowSizeClass.EXPANDED && state.staff.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = OliveShapeTokens.sm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.table_header_name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.5f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_phone),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_role),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_status),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                    }
                }

            if (state.staff.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.staff_title),
                    message = stringResource(Res.string.staff_empty),
                    icon = OliveIcons.Account,
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                    items(state.staff, key = { it.id }) { member ->
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { viewModel.startEdit(member) },
                        ) {
                            Row(
                                modifier = Modifier.padding(OliveSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                    Text(text = member.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${roleLabel(member.role)} • ${member.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (member.isActive) stringResource(Res.string.staff_active_status) else stringResource(Res.string.staff_inactive_status),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (member.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (member.id != state.currentUserId) {
                                    TextAction(
                                        text = if (member.isActive) stringResource(Res.string.staff_deactivate_cta) else stringResource(Res.string.staff_activate_cta),
                                        onClick = { viewModel.toggleActive(member) },
                                        color = if (member.isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                    }
                    PlatformVerticalScrollbar(
                        listState = listState,
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        }
        }
    }

    state.editor?.let { form ->
        OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG, enabled = !state.isSaving) {
            viewModel.save()
        }
        AlertDialog(
            onDismissRequest = viewModel::dismissEditor,
            title = {
                Text(
                    if (form.editingId == null) stringResource(Res.string.staff_new_title)
                    else stringResource(Res.string.staff_edit_title),
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    val staffDialogError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                    if (!staffDialogError.isNullOrBlank()) {
                        InfoBanner(message = staffDialogError, tone = BannerTone.ERROR)
                    }
                    OutlinedTextField(
                        value = form.fullName,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(fullName = v) } },
                        label = { Text(stringResource(Res.string.staff_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = form.phone,
                        onValueChange = { v -> viewModel.updateEditor { it.copy(phone = v) } },
                        label = { Text(stringResource(Res.string.staff_phone_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(Res.string.staff_role_label), style = MaterialTheme.typography.titleSmall)
                    StaffRole.entries.forEach { roleOption ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = OliveSpacing.touchMin)
                                .clickable { viewModel.updateEditor { it.copy(role = roleOption) } },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = form.role == roleOption,
                                onClick = { viewModel.updateEditor { it.copy(role = roleOption) } },
                            )
                            Text(text = roleLabel(roleOption), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = stringResource(Res.string.action_save),
                    onClick = viewModel::save,
                    loading = state.isSaving,
                )
            },
            dismissButton = {
                TextAction(
                    text = stringResource(Res.string.action_cancel),
                    onClick = viewModel::dismissEditor,
                )
            },
        )
    }
}

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun PharmacySettingsScreen(
    viewModel: PharmacySettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.settings_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canEdit) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            val scrollState = rememberScrollState()
            OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG, enabled = !state.isSaving) {
                viewModel.save()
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
            val settingsError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
            if (!settingsError.isNullOrBlank()) {
                InfoBanner(message = settingsError, tone = BannerTone.ERROR)
            }
            if (state.savedFeedback) {
                InfoBanner(message = stringResource(Res.string.settings_saved_feedback), tone = BannerTone.SUCCESS)
            }

            Surface(
                shape = OliveShapeTokens.lg,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(OliveSpacing.md).heightIn(min = OliveSpacing.touchMin),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.settings_accepting_orders), style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = state.acceptingOrders,
                        onCheckedChange = { checked -> viewModel.updateField { it.copy(acceptingOrders = checked) } },
                    )
                }
            }

            if (!state.acceptingOrders) {
                OutlinedTextField(
                    value = state.closedMessageAr,
                    onValueChange = { v -> viewModel.updateField { it.copy(closedMessageAr = v) } },
                    label = { Text(stringResource(Res.string.settings_closed_ar_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.closedMessageEn,
                    onValueChange = { v -> viewModel.updateField { it.copy(closedMessageEn = v) } },
                    label = { Text(stringResource(Res.string.settings_closed_en_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = state.nameAr,
                onValueChange = { v -> viewModel.updateField { it.copy(nameAr = v) } },
                label = { Text(stringResource(Res.string.settings_name_ar_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.nameEn,
                onValueChange = { v -> viewModel.updateField { it.copy(nameEn = v) } },
                label = { Text(stringResource(Res.string.settings_name_en_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.phone,
                onValueChange = { v -> viewModel.updateField { it.copy(phone = v) } },
                label = { Text(stringResource(Res.string.settings_phone_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.addressLine,
                onValueChange = { v -> viewModel.updateField { it.copy(addressLine = v) } },
                label = { Text(stringResource(Res.string.settings_address_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.instaPayHandle,
                onValueChange = { v -> viewModel.updateField { it.copy(instaPayHandle = v) } },
                label = { Text(stringResource(Res.string.settings_instapay_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = OliveSpacing.touchMin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.settings_require_instapay),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.requireInstaPayBeforePrep,
                    onCheckedChange = { checked -> viewModel.updateField { it.copy(requireInstaPayBeforePrep = checked) } },
                )
            }
            OutlinedTextField(
                value = state.answerTimeoutMinutes,
                onValueChange = { v -> viewModel.updateField { it.copy(answerTimeoutMinutes = v) } },
                label = { Text(stringResource(Res.string.settings_answer_timeout_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.confirmTimeoutMinutes,
                onValueChange = { v -> viewModel.updateField { it.copy(confirmTimeoutMinutes = v) } },
                label = { Text(stringResource(Res.string.settings_confirm_timeout_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            PrimaryButton(
                text = stringResource(Res.string.settings_save_cta),
                onClick = viewModel::save,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
                PlatformVerticalScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}

// Derived from Olive Moss design system / ProductsScreen pattern
@Composable
fun CustomersListScreen(
    viewModel: CustomersViewModel,
    onBack: () -> Unit,
    onOpenCustomerDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }

    OnShortcutCommand(DesktopShortcutCommand.FOCUS_SEARCH, enabled = state.canView) {
        searchFocusRequester.requestFocus()
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.customers_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canView) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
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
                    modifier = Modifier.focusRequester(searchFocusRequester),
                )

                if (LocalWindowSizeClass.current == WindowSizeClass.EXPANDED && state.customers.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = OliveShapeTokens.sm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.table_header_name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.5f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_phone),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_orders),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (state.customers.isEmpty()) {
                    EmptyState(
                        title = stringResource(Res.string.customers_title),
                        message = stringResource(Res.string.customers_empty),
                        icon = OliveIcons.Account,
                    )
                } else {
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            items(state.customers, key = { it.id }) { customer ->
                                OliveListRow(
                                    title = customer.fullName,
                                    subtitle = customer.phone,
                                    leadingIcon = OliveIcons.Account,
                                    trailing = { androidx.compose.material3.Icon(OliveIcons.ChevronForward, contentDescription = null) },
                                    onClick = { onOpenCustomerDetail(customer.id) },
                                )
                            }
                        }
                        PlatformVerticalScrollbar(
                            listState = listState,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

// Derived from Olive Moss design system / OrderReviewScreen pattern
@Composable
fun CustomerDetailScreen(
    viewModel: CustomerDetailViewModel,
    onBack: () -> Unit,
    onOpenOrder: (String, OrderStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.customers_detail_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canView) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            val scrollState = rememberScrollState()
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
                val detailError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                if (!detailError.isNullOrBlank()) {
                    InfoBanner(message = detailError, tone = BannerTone.ERROR)
                }

                state.customer?.let { c ->
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                            Text(text = c.fullName, style = MaterialTheme.typography.headlineSmall)
                            Text(text = c.phone, style = MaterialTheme.typography.bodyLarge.tabular(), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                SectionHeader(title = stringResource(Res.string.customers_addresses))
                state.addresses.forEach { addr ->
                    Surface(
                        shape = OliveShapeTokens.md,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                            Text(addr.label, style = MaterialTheme.typography.titleMedium)
                            Text(addr.street, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                SectionHeader(title = stringResource(Res.string.customers_orders_history))
                if (state.orders.isEmpty()) {
                    Text(stringResource(Res.string.customers_no_orders), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                    state.orders.forEach { order ->
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenOrder(order.id, order.status) },
                        ) {
                            Row(
                                modifier = Modifier.padding(OliveSpacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                    Text(order.displayReference(), style = MaterialTheme.typography.titleMedium.tabular())
                                    Text(
                                        Fmt.formatDateIso(order.createdAt, digits = digits),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                    OrderStatusChip(status = order.status)
                                    PriceText(piastres = order.totalPiastres, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    }
                }
                }
                PlatformVerticalScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}

// Derived from Olive Moss design system / OrdersInboxScreen pattern
@Composable
fun AuditLogScreen(
    viewModel: AuditLogViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val listState = rememberLazyListState()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.audit_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canView) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
            ) {
                val auditError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                if (!auditError.isNullOrBlank()) {
                    InfoBanner(message = auditError, tone = BannerTone.ERROR)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    val filters: List<Pair<AuditAction?, String>> = listOf(
                        null to stringResource(Res.string.audit_filter_all),
                        AuditAction.VIEW_CUSTOMER to stringResource(Res.string.audit_filter_views),
                        AuditAction.VIEW_PRESCRIPTION to stringResource(Res.string.audit_filter_prescriptions),
                        AuditAction.EDIT_ORDER_PRICING to stringResource(Res.string.audit_filter_pricing),
                        AuditAction.EXPORT_DATA to stringResource(Res.string.audit_filter_exports),
                    )
                    filters.forEach { (action, label) ->
                        OliveChoiceChip(
                            label = label,
                            selected = state.selectedFilter == action,
                            onClick = { viewModel.selectFilter(action) },
                        )
                    }
                }

                if (LocalWindowSizeClass.current == WindowSizeClass.EXPANDED && state.entries.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = OliveShapeTokens.sm,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = OliveSpacing.md, vertical = OliveSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.table_header_action),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_target),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1.2f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_role),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(Res.string.table_header_time),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                if (state.entries.isEmpty()) {
                    EmptyState(
                        title = stringResource(Res.string.audit_title),
                        message = stringResource(Res.string.audit_empty),
                        icon = OliveIcons.Orders,
                    )
                } else {
                    val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                    Box(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            items(state.entries, key = { it.id }) { entry ->
                                Surface(
                                    shape = OliveShapeTokens.md,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(entry.action.code, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                Fmt.formatDateIso(entry.createdAt, digits = digits),
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            stringResource(Res.string.audit_target, entry.targetType, entry.targetId),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            "${entry.actorId} (${entry.actorRole?.let { roleLabel(it) } ?: "Admin"})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        PlatformVerticalScrollbar(
                            listState = listState,
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

// Derived from Olive Moss design system / OrdersInboxScreen pattern
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = LocalLocale.current.language

    OnShortcutCommand(DesktopShortcutCommand.REFRESH, enabled = state.canView && !state.isLoading) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.reports_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            LoadingState(modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        if (!state.canView) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            val scrollState = rememberScrollState()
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
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                ) {
                    val windows = listOf(
                        ReportWindow.LAST_24_HOURS to stringResource(Res.string.reports_window_24h),
                        ReportWindow.LAST_7_DAYS to stringResource(Res.string.reports_window_7d),
                        ReportWindow.LAST_30_DAYS to stringResource(Res.string.reports_window_30d),
                    )
                    windows.forEach { (w, label) ->
                        OliveChoiceChip(
                            label = label,
                            selected = state.window == w,
                            onClick = { viewModel.selectWindow(w) },
                        )
                    }
                }

                val reportsError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                if (!reportsError.isNullOrBlank()) {
                    InfoBanner(message = reportsError, tone = BannerTone.ERROR)
                }

                val summary = state.summary
                if (summary == null && reportsError.isNullOrBlank()) {
                    EmptyState(
                        title = stringResource(Res.string.reports_title),
                        message = stringResource(Res.string.reports_no_data),
                        icon = OliveIcons.Info,
                    )
                } else if (summary != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                Text(stringResource(Res.string.reports_sales_card_title), style = MaterialTheme.typography.labelMedium)
                                PriceText(piastres = summary.totalDeliveredSalesPiastres, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                Text(stringResource(Res.string.reports_delivered_card_title), style = MaterialTheme.typography.labelMedium)
                                Text(
                                    formatDigitsForLocale(summary.deliveredOrdersCount, language),
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(OliveSpacing.md),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(Res.string.reports_response_time_card_title), style = MaterialTheme.typography.titleMedium)
                            val respText = summary.averageResponseTimeSeconds?.let { sec ->
                                val min = sec / 60
                                val remSec = sec % 60
                                val raw = "${min}m ${remSec}s"
                                if (language.startsWith("ar", ignoreCase = true)) {
                                    Fmt.toArabicIndicDigits(raw)
                                } else {
                                    raw
                                }
                            } ?: "-"
                            Text(respText, style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    SectionHeader(title = stringResource(Res.string.reports_status_breakdown_title))
                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                            OrderStatus.entries.forEach { st ->
                                val cnt = summary.ordersCountByStatus[st] ?: 0
                                if (cnt > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OrderStatusChip(status = st)
                                        Text(formatDigitsForLocale(cnt, language), style = MaterialTheme.typography.titleMedium.tabular())
                                    }
                                }
                            }
                        }
                    }

                    SectionHeader(title = stringResource(Res.string.reports_top_products_title))
                    if (summary.topProducts.isEmpty()) {
                        Text(stringResource(Res.string.reports_no_data), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val maxQty = summary.topProducts.maxOf { it.quantitySold }.coerceAtLeast(1)
                        val isArabic = isArabicUiLocale()
                        summary.topProducts.forEach { top ->
                            Surface(
                                shape = OliveShapeTokens.md,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(OliveSpacing.md), verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = if (isArabic) top.nameAr else top.nameEn,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = formatDigitsForLocale(top.quantitySold, language),
                                            style = MaterialTheme.typography.titleSmall.tabular(),
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { top.quantitySold.toFloat() / maxQty.toFloat() },
                                        modifier = Modifier.fillMaxWidth().height(6.dp),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                }
                PlatformVerticalScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}

// Derived from Olive Moss design system / PharmAccountScreen pattern
@Composable
fun ExportDataScreen(
    viewModel: ExportDataViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    var copiedNotice by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.export_title),
                onBack = onBack,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (!state.canExport && !state.isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(OliveSpacing.pageMargin)) {
                InfoBanner(message = stringResource(Res.string.mgmt_permission_denied), tone = BannerTone.ERROR)
            }
            return@Scaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            val scrollState = rememberScrollState()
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
                    InfoBanner(message = stringResource(Res.string.export_nonblocking_notice), tone = BannerTone.INFO)

                    val exportError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                    if (!exportError.isNullOrBlank()) {
                        InfoBanner(message = exportError, tone = BannerTone.ERROR)
                    }
                    if (copiedNotice) {
                        InfoBanner(message = stringResource(Res.string.export_copied_feedback), tone = BannerTone.SUCCESS)
                    }
                    state.savedFileName?.let { savedName ->
                        InfoBanner(
                            message = stringResource(Res.string.export_saved_feedback, savedName),
                            tone = BannerTone.SUCCESS,
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                        PrimaryButton(
                            text = stringResource(Res.string.export_orders_cta),
                            onClick = {
                                copiedNotice = false
                                viewModel.exportOrders()
                            },
                            loading = state.isLoading,
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = stringResource(Res.string.export_products_cta),
                            onClick = {
                                copiedNotice = false
                                viewModel.exportProducts()
                            },
                            enabled = !state.isLoading,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    val csv = state.csvContent
                    if (csv != null) {
                        SecondaryButton(
                            text = stringResource(Res.string.export_copy_cta),
                            onClick = {
                                coroutineScope.launch {
                                    clipboard.setClipEntry(plainTextClipEntry(csv))
                                    copiedNotice = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SecondaryButton(
                            text = stringResource(Res.string.export_save_as_cta),
                            onClick = {
                                copiedNotice = false
                                viewModel.saveCsvToFile()
                            },
                            enabled = !state.isLoading,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Surface(
                            shape = OliveShapeTokens.md,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = csv,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(OliveSpacing.md).horizontalScroll(rememberScrollState()),
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.export_preview_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                PlatformVerticalScrollbar(
                    scrollState = scrollState,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}
