package dev.dotp.rx.feat.pharm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.common.DesktopShortcutCommand
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.design.AdaptiveManagementContainer
import dev.dotp.rx.core.design.AdaptiveNavScaffold
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.ConfirmDialog
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveListRow
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OnShortcutCommand
import dev.dotp.rx.core.design.PlatformVerticalScrollbar
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.ProductPlaceholderArt
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.UserPreferencesSection
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.account_management_section
import dev.dotp.rx.feat.pharm.resources.account_pharmacy_section
import dev.dotp.rx.feat.pharm.resources.account_sign_out_cta
import dev.dotp.rx.feat.pharm.resources.account_sign_out_message
import dev.dotp.rx.feat.pharm.resources.account_sign_out_title
import dev.dotp.rx.feat.pharm.resources.account_staff_section
import dev.dotp.rx.feat.pharm.resources.account_subscription_nonblocking
import dev.dotp.rx.feat.pharm.resources.account_subscription_plan
import dev.dotp.rx.feat.pharm.resources.account_subscription_section
import dev.dotp.rx.feat.pharm.resources.account_subscription_valid_until
import dev.dotp.rx.feat.pharm.resources.account_title
import dev.dotp.rx.feat.pharm.resources.action_cancel
import dev.dotp.rx.feat.pharm.resources.action_close
import dev.dotp.rx.feat.pharm.resources.action_save
import dev.dotp.rx.feat.pharm.resources.badge_rx_required
import dev.dotp.rx.feat.pharm.resources.csv_apply_cta
import dev.dotp.rx.feat.pharm.resources.csv_header_hint
import dev.dotp.rx.feat.pharm.resources.csv_import_done
import dev.dotp.rx.feat.pharm.resources.csv_import_title
import dev.dotp.rx.feat.pharm.resources.csv_pick_file_cta
import dev.dotp.rx.feat.pharm.resources.csv_preview_errors
import dev.dotp.rx.feat.pharm.resources.csv_preview_valid
import dev.dotp.rx.feat.pharm.resources.csv_row_error_item
import dev.dotp.rx.feat.pharm.resources.csv_text_label
import dev.dotp.rx.feat.pharm.resources.debug_sim_advance_60s
import dev.dotp.rx.feat.pharm.resources.debug_sim_advance_expiry
import dev.dotp.rx.feat.pharm.resources.debug_sim_cancel
import dev.dotp.rx.feat.pharm.resources.debug_sim_confirm_quote
import dev.dotp.rx.feat.pharm.resources.debug_sim_create_cod
import dev.dotp.rx.feat.pharm.resources.debug_sim_create_cod_rx
import dev.dotp.rx.feat.pharm.resources.debug_sim_create_instapay
import dev.dotp.rx.feat.pharm.resources.debug_sim_last_result
import dev.dotp.rx.feat.pharm.resources.debug_sim_submit_instapay
import dev.dotp.rx.feat.pharm.resources.debug_sim_subtitle
import dev.dotp.rx.feat.pharm.resources.debug_sim_title
import dev.dotp.rx.feat.pharm.resources.mgmt_audit_log
import dev.dotp.rx.feat.pharm.resources.mgmt_couriers
import dev.dotp.rx.feat.pharm.resources.mgmt_customers
import dev.dotp.rx.feat.pharm.resources.mgmt_delivery_zones
import dev.dotp.rx.feat.pharm.resources.mgmt_export_data
import dev.dotp.rx.feat.pharm.resources.mgmt_pharmacy_settings
import dev.dotp.rx.feat.pharm.resources.mgmt_reports
import dev.dotp.rx.feat.pharm.resources.mgmt_staff_roles
import dev.dotp.rx.feat.pharm.resources.products_active_toggle
import dev.dotp.rx.feat.pharm.resources.products_add_cta
import dev.dotp.rx.feat.pharm.resources.products_add_unit_cta
import dev.dotp.rx.feat.pharm.resources.products_csv_cta
import dev.dotp.rx.feat.pharm.resources.products_edit_cta
import dev.dotp.rx.feat.pharm.resources.products_edit_locked
import dev.dotp.rx.feat.pharm.resources.products_editor_edit_title
import dev.dotp.rx.feat.pharm.resources.products_editor_new_title
import dev.dotp.rx.feat.pharm.resources.products_empty_message
import dev.dotp.rx.feat.pharm.resources.products_empty_title
import dev.dotp.rx.feat.pharm.resources.products_field_barcode
import dev.dotp.rx.feat.pharm.resources.products_field_form
import dev.dotp.rx.feat.pharm.resources.products_field_ingredient
import dev.dotp.rx.feat.pharm.resources.products_field_manufacturer
import dev.dotp.rx.feat.pharm.resources.products_field_name_ar
import dev.dotp.rx.feat.pharm.resources.products_field_name_en
import dev.dotp.rx.feat.pharm.resources.products_field_rx
import dev.dotp.rx.feat.pharm.resources.products_field_strength
import dev.dotp.rx.feat.pharm.resources.products_search_placeholder
import dev.dotp.rx.feat.pharm.resources.products_sellable_unit
import dev.dotp.rx.feat.pharm.resources.products_title
import dev.dotp.rx.feat.pharm.resources.products_unit_pack_label
import dev.dotp.rx.feat.pharm.resources.products_unit_price_label
import dev.dotp.rx.feat.pharm.resources.products_unit_sellable_label
import dev.dotp.rx.feat.pharm.resources.products_units_section
import dev.dotp.rx.feat.pharm.resources.products_validation_error
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_6._products/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductsScreen(
    viewModel: ProductsViewModel,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    role: StaffRole?,
    onNavigateTab: (PharmRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    val listState = rememberLazyListState()
    val searchFocusRequester = remember { FocusRequester() }

    OnShortcutCommand(
        command = DesktopShortcutCommand.FOCUS_SEARCH,
        enabled = state.editor == null && !state.csvImport.isOpen,
    ) {
        searchFocusRequester.requestFocus()
    }
    OnShortcutCommand(
        command = DesktopShortcutCommand.NEW_ITEM,
        enabled = state.canEditCatalog && state.editor == null && !state.csvImport.isOpen,
    ) {
        viewModel.startAddProduct()
    }

    AdaptiveNavScaffold(
        items = pharmNavItems(
            newOrdersCount = newOrdersCount,
            dispatchCount = dispatchCount,
            deliveryCount = deliveryCount,
            role = role,
        ),
        selectedKey = "products",
        onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.products_title),
            )
        },
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
    ) { sizeClass ->
        if (state.isLoading) {
            LoadingState()
            return@AdaptiveNavScaffold
        }

        AdaptiveManagementContainer(maxWidth = 720.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            SearchField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = stringResource(Res.string.products_search_placeholder),
                onClear = { viewModel.onSearchQueryChanged("") },
                modifier = Modifier.focusRequester(searchFocusRequester),
            )

            if (!state.canEditCatalog) {
                InfoBanner(
                    message = stringResource(Res.string.products_edit_locked),
                    tone = BannerTone.INFO,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    SecondaryButton(
                        text = stringResource(Res.string.products_add_cta),
                        onClick = viewModel::startAddProduct,
                        leadingIcon = OliveIcons.Add,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = stringResource(Res.string.products_csv_cta),
                        onClick = viewModel::openCsvImport,
                        leadingIcon = OliveIcons.Upload,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            val productsError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
            if (!productsError.isNullOrBlank()) {
                InfoBanner(
                    message = productsError,
                    tone = BannerTone.ERROR,
                )
            }

            if (state.items.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.products_empty_title),
                    message = stringResource(Res.string.products_empty_message),
                    icon = OliveIcons.Medication,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
                    items(state.items, key = { it.product.id }) { item ->
                        val product = item.product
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
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ProductPlaceholderArt(requiresPrescription = product.requiresPrescription)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    ) {
                                        Text(
                                            text = if (isArabic) product.nameAr else product.nameEn,
                                            style = MaterialTheme.typography.titleLarge,
                                        )
                                        Text(
                                            text = if (isArabic) product.nameEn else product.nameAr,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        val meta = listOfNotNull(
                                            product.strength,
                                            product.dosageForm,
                                            product.barcode,
                                        ).joinToString(" • ")
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (product.requiresPrescription) {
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(Res.string.products_active_toggle),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Switch(
                                            checked = product.isActive,
                                            onCheckedChange = {
                                                if (state.canEditCatalog) viewModel.toggleProductActive(product)
                                            },
                                            enabled = state.canEditCatalog,
                                        )
                                    }
                                    if (state.canEditCatalog) {
                                        TextAction(
                                            text = stringResource(Res.string.products_edit_cta),
                                            onClick = { viewModel.startEditProduct(item) },
                                        )
                                    }
                                }

                                if (item.units.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    ) {
                                        item.units.forEach { unit ->
                                            val unitLabel = saleUnitLabel(unit.unitType)
                                            val packStr = formatDigitsForLocale(unit.unitsPerPack, language)
                                            val priceStr = formatPiastresForLocale(unit.pricePiastres, language)
                                            OliveChoiceChip(
                                                label = stringResource(
                                                    Res.string.products_sellable_unit,
                                                    unitLabel,
                                                    packStr,
                                                    priceStr,
                                                ),
                                                selected = unit.isSellable,
                                                enabled = state.canEditCatalog,
                                                onClick = { viewModel.toggleUnitSellable(unit) },
                                            )
                                        }
                                    }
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

    state.editor?.let { draft ->
        ProductEditorDialog(
            draft = draft,
            isSaving = state.isSaving,
            onUpdateDraft = viewModel::updateEditor,
            onAddUnit = viewModel::addUnitDraft,
            onRemoveUnit = viewModel::removeUnitDraft,
            onUpdateUnit = viewModel::updateUnitDraft,
            onSave = viewModel::saveEditor,
            onDismiss = viewModel::dismissEditor,
        )
    }

    if (state.csvImport.isOpen) {
        CsvImportDialog(
            state = state.csvImport,
            language = language,
            onCsvChanged = viewModel::onCsvTextChanged,
            onPickFile = viewModel::pickCsvFile,
            onApply = viewModel::applyCsvImport,
            onDismiss = viewModel::dismissCsvImport,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorDialog(
    draft: ProductEditorDraft,
    isSaving: Boolean,
    onUpdateDraft: ((ProductEditorDraft) -> ProductEditorDraft) -> Unit,
    onAddUnit: () -> Unit,
    onRemoveUnit: (Int) -> Unit,
    onUpdateUnit: (Int, (ProductUnitDraft) -> ProductUnitDraft) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    OnShortcutCommand(DesktopShortcutCommand.CONFIRM_DIALOG, enabled = !isSaving) {
        onSave()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = if (draft.editingProductId == null) {
                    stringResource(Res.string.products_editor_new_title)
                } else {
                    stringResource(Res.string.products_editor_edit_title)
                },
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
                if (draft.showValidationError) {
                    InfoBanner(
                        message = stringResource(Res.string.products_validation_error),
                        tone = BannerTone.ERROR,
                    )
                }

                OutlinedTextField(
                    value = draft.nameAr,
                    onValueChange = { v -> onUpdateDraft { it.copy(nameAr = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_name_ar)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.nameEn,
                    onValueChange = { v -> onUpdateDraft { it.copy(nameEn = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_name_en)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.barcode,
                    onValueChange = { v -> onUpdateDraft { it.copy(barcode = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_barcode)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.strength,
                    onValueChange = { v -> onUpdateDraft { it.copy(strength = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_strength)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.dosageForm,
                    onValueChange = { v -> onUpdateDraft { it.copy(dosageForm = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_form)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.manufacturer,
                    onValueChange = { v -> onUpdateDraft { it.copy(manufacturer = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_manufacturer)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.activeIngredient,
                    onValueChange = { v -> onUpdateDraft { it.copy(activeIngredient = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.products_field_ingredient)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.products_field_rx), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = draft.requiresPrescription,
                        onCheckedChange = { checked -> onUpdateDraft { it.copy(requiresPrescription = checked) } },
                    )
                }

                SectionHeader(
                    title = stringResource(Res.string.products_units_section),
                    actionText = stringResource(Res.string.products_add_unit_cta),
                    onActionClick = onAddUnit,
                )

                draft.units.forEachIndexed { index, unitDraft ->
                    Surface(
                        shape = OliveShapeTokens.md,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                            ) {
                                SaleUnitType.entries.forEach { unitType ->
                                    OliveChoiceChip(
                                        label = saleUnitLabel(unitType),
                                        selected = unitDraft.unitType == unitType,
                                        onClick = {
                                            onUpdateUnit(index) { it.copy(unitType = unitType) }
                                        },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                            ) {
                                OutlinedTextField(
                                    value = unitDraft.unitsPerPackInput,
                                    onValueChange = { v -> onUpdateUnit(index) { it.copy(unitsPerPackInput = v) } },
                                    singleLine = true,
                                    shape = OliveShapeTokens.sm,
                                    label = { Text(stringResource(Res.string.products_unit_pack_label)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = unitDraft.priceEgpInput,
                                    onValueChange = { v -> onUpdateUnit(index) { it.copy(priceEgpInput = v) } },
                                    singleLine = true,
                                    shape = OliveShapeTokens.sm,
                                    label = { Text(stringResource(Res.string.products_unit_price_label)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(stringResource(Res.string.products_unit_sellable_label))
                                    Switch(
                                        checked = unitDraft.isSellable,
                                        onCheckedChange = { c -> onUpdateUnit(index) { it.copy(isSellable = c) } },
                                    )
                                }
                                if (draft.units.size > 1) {
                                    TextAction(
                                        text = stringResource(Res.string.action_cancel),
                                        onClick = { onRemoveUnit(index) },
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !isSaving) {
                Text(stringResource(Res.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
    )
}

@Composable
private fun CsvImportDialog(
    state: CsvImportUiState,
    language: String,
    onCsvChanged: (String) -> Unit,
    onPickFile: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = stringResource(Res.string.csv_import_title),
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
                Text(
                    text = stringResource(Res.string.csv_header_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                SecondaryButton(
                    text = stringResource(Res.string.csv_pick_file_cta),
                    onClick = onPickFile,
                    leadingIcon = OliveIcons.Upload,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = state.rawCsv,
                    onValueChange = onCsvChanged,
                    minLines = 4,
                    maxLines = 8,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.csv_text_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                val csvError = state.appError?.let { localizedAppError(it) } ?: state.errorMessage
                if (!csvError.isNullOrBlank()) {
                    InfoBanner(
                        message = csvError,
                        tone = BannerTone.ERROR,
                    )
                }

                state.parseResult?.let { parsed ->
                    val validStr = formatDigitsForLocale(parsed.validRows.size, language)
                    val errStr = formatDigitsForLocale(parsed.errors.size, language)
                    InfoBanner(
                        title = stringResource(Res.string.csv_preview_valid, validStr),
                        message = stringResource(Res.string.csv_preview_errors, errStr),
                        tone = if (parsed.errors.isEmpty()) BannerTone.SUCCESS else BannerTone.WARNING,
                    )
                    parsed.errors.take(6).forEach { err ->
                        val lineStr = formatDigitsForLocale(err.lineNumber, language)
                        Text(
                            text = stringResource(Res.string.csv_row_error_item, lineStr, err.reason),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                state.applySummary?.let { summary ->
                    val countStr = formatDigitsForLocale(summary.importedCount, language)
                    val msg = summary.failureMessage?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.csv_import_done, countStr)
                    InfoBanner(
                        message = msg,
                        tone = if (summary.failureMessage.isNullOrBlank()) BannerTone.SUCCESS else BannerTone.ERROR,
                    )
                }
            }
        },
        confirmButton = {
            val validCount = state.parseResult?.validRows?.size ?: 0
            val countStr = formatDigitsForLocale(validCount, language)
            TextButton(
                onClick = onApply,
                enabled = validCount > 0 && !state.isApplying,
            ) {
                Text(stringResource(Res.string.csv_apply_cta, countStr))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_close))
            }
        },
    )
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_pharmacist_1._orders/code.html
@Composable
fun PharmAccountScreen(
    viewModel: PharmAccountViewModel,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    onSignedOut: () -> Unit,
    onNavigateTab: (PharmRoute) -> Unit,
    onOpenManagementRoute: (PharmRoute) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    var showSignOutConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                PharmAccountEvent.SignedOut -> onSignedOut()
            }
        }
    }

    AdaptiveNavScaffold(
        items = pharmNavItems(
            newOrdersCount = newOrdersCount,
            dispatchCount = dispatchCount,
            deliveryCount = deliveryCount,
            role = state.role,
        ),
        selectedKey = "account",
        onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
        topBar = {
            OliveTopBar(title = stringResource(Res.string.account_title))
        },
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
    ) { sizeClass ->
        if (state.isLoading) {
            LoadingState()
            return@AdaptiveNavScaffold
        }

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
            state.staffUser?.let { staff ->
                SectionHeader(title = stringResource(Res.string.account_staff_section))
                Surface(
                    shape = OliveShapeTokens.lg,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                    ) {
                        Text(text = staff.fullName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${roleLabel(staff.role)} • ${staff.phone}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            state.pharmacy?.let { pharmacy ->
                SectionHeader(title = stringResource(Res.string.account_pharmacy_section))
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
                            text = if (isArabic) pharmacy.nameAr else pharmacy.nameEn,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = pharmacy.addressLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = pharmacy.phone,
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            state.subscription?.let { sub ->
                val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                val validUntil = Fmt.formatDateIso(sub.validUntil, digits = digits)
                SectionHeader(title = stringResource(Res.string.account_subscription_section))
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
                            text = stringResource(
                                Res.string.account_subscription_plan,
                                sub.plan,
                                subscriptionStatusLabel(sub.status),
                            ),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(Res.string.account_subscription_valid_until, validUntil),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        InfoBanner(
                            message = stringResource(Res.string.account_subscription_nonblocking),
                            tone = BannerTone.INFO,
                        )
                    }
                }
            }

            UserPreferencesSection(
                settings = state.userSettings,
                onSelectThemeMode = viewModel::setThemeMode,
                onSelectFontPreference = viewModel::setFontPreference,
                showLanguageRow = true,
            )

            SectionHeader(title = stringResource(Res.string.account_management_section))
            val activeRole = state.role
            val managementItems = listOf(
                Triple(OliveIcons.Location, stringResource(Res.string.mgmt_delivery_zones), Permission.MANAGE_ZONES_COURIERS to PharmRoute.ManageZones),
                Triple(OliveIcons.Delivery, stringResource(Res.string.mgmt_couriers), Permission.MANAGE_ZONES_COURIERS to PharmRoute.ManageCouriers),
                Triple(OliveIcons.Account, stringResource(Res.string.mgmt_staff_roles), Permission.MANAGE_STAFF to PharmRoute.ManageStaff),
                Triple(OliveIcons.Settings, stringResource(Res.string.mgmt_pharmacy_settings), Permission.EDIT_PHARMACY_SETTINGS to PharmRoute.ManageSettings),
                Triple(OliveIcons.Home, stringResource(Res.string.mgmt_customers), Permission.VIEW_CUSTOMERS to PharmRoute.Customers),
                Triple(OliveIcons.Orders, stringResource(Res.string.mgmt_audit_log), Permission.VIEW_AUDIT to PharmRoute.AuditLog),
                Triple(OliveIcons.Info, stringResource(Res.string.mgmt_reports), Permission.VIEW_REPORTS to PharmRoute.Reports),
                Triple(OliveIcons.Upload, stringResource(Res.string.mgmt_export_data), Permission.EXPORT_DATA to PharmRoute.ExportData),
            )
            Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                managementItems.forEach { (icon, title, permRoute) ->
                    val (permission, route) = permRoute
                    val allowed = activeRole != null && Permissions.allows(activeRole, permission)
                    OliveListRow(
                        title = title,
                        leadingIcon = icon,
                        enabled = allowed,
                        onClick = if (allowed) {
                            { onOpenManagementRoute(route) }
                        } else {
                            null
                        },
                        trailing = {
                            Icon(
                                imageVector = if (allowed) OliveIcons.ChevronForward else OliveIcons.Lock,
                                contentDescription = null,
                                tint = if (allowed) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                            )
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SecondaryButton(
                text = stringResource(Res.string.account_sign_out_cta),
                onClick = { showSignOutConfirm = true },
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

    if (showSignOutConfirm) {
        ConfirmDialog(
            title = stringResource(Res.string.account_sign_out_title),
            message = stringResource(Res.string.account_sign_out_message),
            confirmLabel = stringResource(Res.string.account_sign_out_cta),
            destructive = true,
            onConfirm = {
                showSignOutConfirm = false
                viewModel.signOut()
            },
            onDismiss = { showSignOutConfirm = false },
        )
    }
}

@Composable
internal fun CustomerSimulatorSheet(
    actions: CustomerSimulatorActions,
    allOrders: List<Order>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var lastStatus by remember { mutableStateOf<String?>(null) }

    val awaitingOrder = allOrders.firstOrNull { it.status == OrderStatus.AWAITING_CUSTOMER }
    val instaPaySubmittedCandidate = allOrders.firstOrNull {
        it.paymentMethod == PaymentMethod.INSTAPAY && !it.status.isTerminal
    }
    val cancellableOrder = allOrders.firstOrNull { !it.status.isTerminal }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = stringResource(Res.string.debug_sim_title),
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
                Text(
                    text = stringResource(Res.string.debug_sim_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                lastStatus?.let { msg ->
                    InfoBanner(
                        message = stringResource(Res.string.debug_sim_last_result, msg),
                        tone = BannerTone.INFO,
                    )
                }

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_create_cod),
                    onClick = {
                        scope.launch {
                            lastStatus = when (val res = actions.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false)) {
                                is Outcome.Success -> res.value.displayReference()
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_create_cod_rx),
                    onClick = {
                        scope.launch {
                            lastStatus = when (val res = actions.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, true)) {
                                is Outcome.Success -> res.value.displayReference()
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_create_instapay),
                    onClick = {
                        scope.launch {
                            lastStatus = when (val res = actions.createIncomingDemoOrder(PaymentMethod.INSTAPAY, true)) {
                                is Outcome.Success -> res.value.displayReference()
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_confirm_quote),
                    enabled = awaitingOrder != null,
                    onClick = {
                        val target = awaitingOrder ?: return@SecondaryButton
                        scope.launch {
                            lastStatus = when (val res = actions.customerConfirmQuote(target.id)) {
                                is Outcome.Success -> "${res.value.displayReference()} -> ${res.value.status.code}"
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_submit_instapay),
                    enabled = instaPaySubmittedCandidate != null,
                    onClick = {
                        val target = instaPaySubmittedCandidate ?: return@SecondaryButton
                        scope.launch {
                            lastStatus = when (val res = actions.customerSubmitInstaPay(target.id)) {
                                is Outcome.Success -> "${res.value.displayReference()} -> ${res.value.paymentStatus.code}"
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_cancel),
                    enabled = cancellableOrder != null,
                    onClick = {
                        val target = cancellableOrder ?: return@SecondaryButton
                        scope.launch {
                            lastStatus = when (val res = actions.customerCancelOrder(target.id)) {
                                is Outcome.Success -> "${res.value.displayReference()} -> ${res.value.status.code}"
                                is Outcome.Failure -> res.error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_advance_60s),
                    onClick = {
                        scope.launch {
                            val now = actions.advanceClockSeconds(60)
                            lastStatus = now.toString()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_advance_expiry),
                    onClick = {
                        scope.launch {
                            val expired = actions.advanceTimeAndRunExpiry(35)
                            lastStatus = "Expired ${expired.size} order(s)"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_close))
            }
        },
    )
}
