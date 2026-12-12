package dev.dotp.rx.feat.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveChoiceChip
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.core.model.SubscriptionStatus
import dev.dotp.rx.feat.admin.resources.Res
import dev.dotp.rx.feat.admin.resources.action_save
import dev.dotp.rx.feat.admin.resources.pharmacies_add_cta
import dev.dotp.rx.feat.admin.resources.pharmacies_closed_status
import dev.dotp.rx.feat.admin.resources.pharmacies_empty
import dev.dotp.rx.feat.admin.resources.pharmacies_open_status
import dev.dotp.rx.feat.admin.resources.pharmacies_plan_line
import dev.dotp.rx.feat.admin.resources.pharmacies_search_placeholder
import dev.dotp.rx.feat.admin.resources.pharmacies_title
import dev.dotp.rx.feat.admin.resources.pharmacy_accepting_orders
import dev.dotp.rx.feat.admin.resources.pharmacy_address_label
import dev.dotp.rx.feat.admin.resources.pharmacy_closed_ar_label
import dev.dotp.rx.feat.admin.resources.pharmacy_closed_en_label
import dev.dotp.rx.feat.admin.resources.pharmacy_create_cta
import dev.dotp.rx.feat.admin.resources.pharmacy_create_title
import dev.dotp.rx.feat.admin.resources.pharmacy_detail_title
import dev.dotp.rx.feat.admin.resources.pharmacy_instapay_label
import dev.dotp.rx.feat.admin.resources.pharmacy_manage_sub_cta
import dev.dotp.rx.feat.admin.resources.pharmacy_name_ar_label
import dev.dotp.rx.feat.admin.resources.pharmacy_name_en_label
import dev.dotp.rx.feat.admin.resources.pharmacy_owner_name_label
import dev.dotp.rx.feat.admin.resources.pharmacy_owner_phone_label
import dev.dotp.rx.feat.admin.resources.pharmacy_owner_section
import dev.dotp.rx.feat.admin.resources.pharmacy_phone_label
import dev.dotp.rx.feat.admin.resources.pharmacy_plan_label
import dev.dotp.rx.feat.admin.resources.pharmacy_saved_feedback
import dev.dotp.rx.feat.admin.resources.pharmacy_slug_label
import dev.dotp.rx.feat.admin.resources.pharmacy_zone_ar_label
import dev.dotp.rx.feat.admin.resources.pharmacy_zone_en_label
import dev.dotp.rx.feat.admin.resources.pharmacy_zone_eta_label
import dev.dotp.rx.feat.admin.resources.pharmacy_zone_fee_label
import dev.dotp.rx.feat.admin.resources.pharmacy_zone_section
import dev.dotp.rx.feat.admin.resources.sub_editor_title
import dev.dotp.rx.feat.admin.resources.sub_extend_30_cta
import dev.dotp.rx.feat.admin.resources.sub_extend_days_label
import dev.dotp.rx.feat.admin.resources.sub_manual_payment_section
import dev.dotp.rx.feat.admin.resources.sub_payment_amount_label
import dev.dotp.rx.feat.admin.resources.sub_payment_notes_label
import dev.dotp.rx.feat.admin.resources.sub_payment_ref_label
import dev.dotp.rx.feat.admin.resources.sub_plan_label
import dev.dotp.rx.feat.admin.resources.sub_record_payment_cta
import dev.dotp.rx.feat.admin.resources.sub_save_cta
import dev.dotp.rx.feat.admin.resources.sub_status_label
import dev.dotp.rx.feat.admin.resources.sub_suspend_reason_label
import dev.dotp.rx.feat.admin.resources.sub_valid_until_label
import org.jetbrains.compose.resources.stringResource

// Derived from Olive Moss design system / ProductsScreen pattern
@Composable
fun PharmaciesListScreen(
    viewModel: PharmaciesListViewModel,
    pendingOrdersCount: Int,
    onCreatePharmacy: () -> Unit,
    onOpenPharmacyDetail: (String) -> Unit,
    onNavigateTab: (AdminRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.pharmacies_title)) },
        bottomBar = {
            AdminBottomDock(
                selectedKey = "pharmacies",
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
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
        ) {
            SearchField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = stringResource(Res.string.pharmacies_search_placeholder),
                onClear = { viewModel.onSearchQueryChanged("") },
            )
            PrimaryButton(
                text = stringResource(Res.string.pharmacies_add_cta),
                onClick = onCreatePharmacy,
                leadingIcon = OliveIcons.Add,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.rows.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.pharmacies_title),
                    message = stringResource(Res.string.pharmacies_empty),
                    icon = OliveIcons.Medication,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    items(state.rows, key = { it.pharmacy.id }) { row ->
                        val p = row.pharmacy
                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenPharmacyDetail(p.id) },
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
                                    Text(
                                        text = if (isArabic) p.nameAr else p.nameEn,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "${p.slug} • ${p.phone}",
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    row.subscription?.let { sub ->
                                        Text(
                                            text = stringResource(
                                                Res.string.pharmacies_plan_line,
                                                sub.plan,
                                                subscriptionStatusLabel(sub.status),
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Text(
                                        text = if (p.acceptingOrders) stringResource(Res.string.pharmacies_open_status) else stringResource(Res.string.pharmacies_closed_status),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (p.acceptingOrders) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                                Icon(OliveIcons.ChevronForward, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

// Derived from Olive Moss design system / PharmacySettingsScreen pattern
@Composable
fun CreatePharmacyScreen(
    viewModel: CreatePharmacyViewModel,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CreatePharmacyEvent.Created -> onCreated(event.pharmacyId)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.pharmacy_create_title), onBack = onBack) },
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
            if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(message = state.errorMessage.orEmpty(), tone = BannerTone.ERROR)
            }

            OutlinedTextField(
                value = state.nameAr,
                onValueChange = { v -> viewModel.update { it.copy(nameAr = v) } },
                label = { Text(stringResource(Res.string.pharmacy_name_ar_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.nameEn,
                onValueChange = { v -> viewModel.update { it.copy(nameEn = v) } },
                label = { Text(stringResource(Res.string.pharmacy_name_en_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.slug,
                onValueChange = { v -> viewModel.update { it.copy(slug = v) } },
                label = { Text(stringResource(Res.string.pharmacy_slug_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.phone,
                onValueChange = { v -> viewModel.update { it.copy(phone = v) } },
                label = { Text(stringResource(Res.string.pharmacy_phone_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.addressLine,
                onValueChange = { v -> viewModel.update { it.copy(addressLine = v) } },
                label = { Text(stringResource(Res.string.pharmacy_address_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.instaPayHandle,
                onValueChange = { v -> viewModel.update { it.copy(instaPayHandle = v) } },
                label = { Text(stringResource(Res.string.pharmacy_instapay_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(title = stringResource(Res.string.pharmacy_owner_section))
            OutlinedTextField(
                value = state.ownerName,
                onValueChange = { v -> viewModel.update { it.copy(ownerName = v) } },
                label = { Text(stringResource(Res.string.pharmacy_owner_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.ownerPhone,
                onValueChange = { v -> viewModel.update { it.copy(ownerPhone = v) } },
                label = { Text(stringResource(Res.string.pharmacy_owner_phone_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionHeader(title = stringResource(Res.string.pharmacy_zone_section))
            OutlinedTextField(
                value = state.zoneNameAr,
                onValueChange = { v -> viewModel.update { it.copy(zoneNameAr = v) } },
                label = { Text(stringResource(Res.string.pharmacy_zone_ar_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.zoneNameEn,
                onValueChange = { v -> viewModel.update { it.copy(zoneNameEn = v) } },
                label = { Text(stringResource(Res.string.pharmacy_zone_en_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.zoneFeeEgp,
                onValueChange = { v -> viewModel.update { it.copy(zoneFeeEgp = v) } },
                label = { Text(stringResource(Res.string.pharmacy_zone_fee_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.zoneEtaMinutes,
                onValueChange = { v -> viewModel.update { it.copy(zoneEtaMinutes = v) } },
                label = { Text(stringResource(Res.string.pharmacy_zone_eta_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.plan,
                onValueChange = { v -> viewModel.update { it.copy(plan = v) } },
                label = { Text(stringResource(Res.string.pharmacy_plan_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            PrimaryButton(
                text = stringResource(Res.string.pharmacy_create_cta),
                onClick = viewModel::submit,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// Derived from Olive Moss design system / PharmacySettingsScreen pattern
@Composable
fun PharmacyDetailScreen(
    viewModel: PharmacyDetailViewModel,
    onBack: () -> Unit,
    onOpenSubscriptionEditor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.pharmacy_detail_title), onBack = onBack) },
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
                InfoBanner(message = state.errorMessage.orEmpty(), tone = BannerTone.ERROR)
            }
            if (state.savedFeedback) {
                InfoBanner(message = stringResource(Res.string.pharmacy_saved_feedback), tone = BannerTone.SUCCESS)
            }

            state.subscription?.let { sub ->
                SecondaryButton(
                    text = "${stringResource(Res.string.pharmacy_manage_sub_cta)} (${sub.plan} • ${subscriptionStatusLabel(sub.status)})",
                    onClick = onOpenSubscriptionEditor,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = OliveSpacing.touchMin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(Res.string.pharmacy_accepting_orders), style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = state.acceptingOrders,
                    onCheckedChange = { checked -> viewModel.update { it.copy(acceptingOrders = checked) } },
                )
            }

            if (!state.acceptingOrders) {
                OutlinedTextField(
                    value = state.closedMessageAr,
                    onValueChange = { v -> viewModel.update { it.copy(closedMessageAr = v) } },
                    label = { Text(stringResource(Res.string.pharmacy_closed_ar_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.closedMessageEn,
                    onValueChange = { v -> viewModel.update { it.copy(closedMessageEn = v) } },
                    label = { Text(stringResource(Res.string.pharmacy_closed_en_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = state.nameAr,
                onValueChange = { v -> viewModel.update { it.copy(nameAr = v) } },
                label = { Text(stringResource(Res.string.pharmacy_name_ar_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.nameEn,
                onValueChange = { v -> viewModel.update { it.copy(nameEn = v) } },
                label = { Text(stringResource(Res.string.pharmacy_name_en_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.phone,
                onValueChange = { v -> viewModel.update { it.copy(phone = v) } },
                label = { Text(stringResource(Res.string.pharmacy_phone_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.addressLine,
                onValueChange = { v -> viewModel.update { it.copy(addressLine = v) } },
                label = { Text(stringResource(Res.string.pharmacy_address_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.instaPayHandle,
                onValueChange = { v -> viewModel.update { it.copy(instaPayHandle = v) } },
                label = { Text(stringResource(Res.string.pharmacy_instapay_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            PrimaryButton(
                text = stringResource(Res.string.action_save),
                onClick = viewModel::save,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// Derived from Olive Moss design system / PharmacySettingsScreen pattern
@Composable
fun SubscriptionEditorScreen(
    viewModel: SubscriptionEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()

    Scaffold(
        modifier = modifier.fillMaxSize().safeDrawingPadding(),
        topBar = { OliveTopBar(title = stringResource(Res.string.sub_editor_title), onBack = onBack) },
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
            if (state.pharmacyName.isNotBlank()) {
                Text(state.pharmacyName, style = MaterialTheme.typography.titleMedium)
            }
            if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(message = state.errorMessage.orEmpty(), tone = BannerTone.ERROR)
            }
            if (!state.feedbackMessage.isNullOrBlank()) {
                InfoBanner(message = state.feedbackMessage.orEmpty(), tone = BannerTone.SUCCESS)
            }

            state.subscription?.let { sub ->
                val digits = if (isArabic) DigitSystem.ARABIC_INDIC else DigitSystem.LATIN
                Text(
                    text = stringResource(Res.string.sub_valid_until_label, Fmt.formatDateIso(sub.validUntil, digits)),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = state.plan,
                onValueChange = { v -> viewModel.update { it.copy(plan = v) } },
                label = { Text(stringResource(Res.string.sub_plan_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(Res.string.sub_status_label), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
            ) {
                SubscriptionStatus.entries.forEach { st ->
                    OliveChoiceChip(
                        label = subscriptionStatusLabel(st),
                        selected = state.status == st,
                        onClick = { viewModel.update { it.copy(status = st) } },
                    )
                }
            }

            if (state.status == SubscriptionStatus.SUSPENDED && state.subscription?.status != SubscriptionStatus.SUSPENDED) {
                OutlinedTextField(
                    value = state.reason,
                    onValueChange = { v -> viewModel.update { it.copy(reason = v) } },
                    label = { Text(stringResource(Res.string.sub_suspend_reason_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.extendDaysInput,
                    onValueChange = { v -> viewModel.update { it.copy(extendDaysInput = v) } },
                    label = { Text(stringResource(Res.string.sub_extend_days_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(Res.string.sub_extend_30_cta),
                    onClick = viewModel::add30Days,
                )
            }

            PrimaryButton(
                text = stringResource(Res.string.sub_save_cta),
                onClick = viewModel::saveSubscription,
                loading = state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SectionHeader(title = stringResource(Res.string.sub_manual_payment_section))

            OutlinedTextField(
                value = state.paymentAmountEgp,
                onValueChange = { v -> viewModel.update { it.copy(paymentAmountEgp = v) } },
                label = { Text(stringResource(Res.string.sub_payment_amount_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.paymentReference,
                onValueChange = { v -> viewModel.update { it.copy(paymentReference = v) } },
                label = { Text(stringResource(Res.string.sub_payment_ref_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.paymentNotes,
                onValueChange = { v -> viewModel.update { it.copy(paymentNotes = v) } },
                label = { Text(stringResource(Res.string.sub_payment_notes_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
            SecondaryButton(
                text = stringResource(Res.string.sub_record_payment_cta),
                onClick = viewModel::recordManualPayment,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
