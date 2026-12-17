package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.ConfirmDialog
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SelectableOptionCard
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.formatPiastresForLocale
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.action_close
import dev.dotp.rx.feat.client.resources.addresses_add_cta
import dev.dotp.rx.feat.client.resources.addresses_default_badge
import dev.dotp.rx.feat.client.resources.addresses_delete_cta
import dev.dotp.rx.feat.client.resources.addresses_delete_message
import dev.dotp.rx.feat.client.resources.addresses_delete_title
import dev.dotp.rx.feat.client.resources.addresses_edit_cta
import dev.dotp.rx.feat.client.resources.addresses_edit_title
import dev.dotp.rx.feat.client.resources.addresses_empty_message
import dev.dotp.rx.feat.client.resources.addresses_empty_title
import dev.dotp.rx.feat.client.resources.addresses_error_label
import dev.dotp.rx.feat.client.resources.addresses_error_street
import dev.dotp.rx.feat.client.resources.addresses_error_zone
import dev.dotp.rx.feat.client.resources.addresses_field_apartment
import dev.dotp.rx.feat.client.resources.addresses_field_building
import dev.dotp.rx.feat.client.resources.addresses_field_floor
import dev.dotp.rx.feat.client.resources.addresses_field_label
import dev.dotp.rx.feat.client.resources.addresses_field_landmark
import dev.dotp.rx.feat.client.resources.addresses_field_set_default
import dev.dotp.rx.feat.client.resources.addresses_field_street
import dev.dotp.rx.feat.client.resources.addresses_field_zone
import dev.dotp.rx.feat.client.resources.addresses_new_title
import dev.dotp.rx.feat.client.resources.addresses_save_cta
import dev.dotp.rx.feat.client.resources.addresses_set_default_cta
import dev.dotp.rx.feat.client.resources.addresses_title
import dev.dotp.rx.feat.client.resources.cart_zone_eta
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

enum class AddressValidationError {
    LABEL_REQUIRED,
    STREET_REQUIRED,
    ZONE_REQUIRED,
}

@Immutable
data class AddressEditorState(
    val editingAddressId: String? = null,
    val label: String = "",
    val street: String = "",
    val building: String = "",
    val floor: String = "",
    val apartment: String = "",
    val landmark: String = "",
    val deliveryZoneId: String? = null,
    val isDefault: Boolean = false,
    val validationError: AddressValidationError? = null,
)

@Immutable
data class AddressesUiState(
    val isLoading: Boolean = true,
    val customer: Customer? = null,
    val addresses: List<Address> = emptyList(),
    val zones: List<DeliveryZone> = emptyList(),
    val editor: AddressEditorState? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AddressesViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<AddressEditorState?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val customerAndAddressesFlow = container.activeCustomer.flatMapLatest { customer ->
        val pid = customer?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        if (customer == null || pid == null) {
            flowOf(null to emptyList<Address>())
        } else {
            container.addressRepository
                .observeAddressesForCustomer(pid, customer.id)
                .combine(flowOf(customer)) { addresses, cust -> cust to addresses }
        }
    }

    private val zonesFlow = container.activePharmacy.flatMapLatest { pharmacy ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        if (pid == null) flowOf(emptyList()) else container.deliveryZoneRepository.observeZones(pid)
    }

    val uiState: StateFlow<AddressesUiState> = combine(
        customerAndAddressesFlow,
        zonesFlow,
        _editor,
        _isSaving,
        _errorMessage,
    ) { (customer, addresses), zones, editor, isSaving, errorMsg ->
        AddressesUiState(
            isLoading = false,
            customer = customer,
            addresses = addresses.sortedWith(
                compareByDescending<Address> { it.isDefault }.thenByDescending { it.updatedAt },
            ),
            zones = zones.filter { it.isActive },
            editor = editor,
            isSaving = isSaving,
            errorMessage = errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AddressesUiState(isLoading = true),
    )

    fun startAdd() {
        val currentState = uiState.value
        _errorMessage.value = null
        _editor.value = AddressEditorState(
            deliveryZoneId = currentState.zones.firstOrNull()?.id,
            isDefault = currentState.addresses.isEmpty(),
        )
    }

    fun startEdit(address: Address) {
        _errorMessage.value = null
        _editor.value = AddressEditorState(
            editingAddressId = address.id,
            label = address.label,
            street = address.street,
            building = address.building.orEmpty(),
            floor = address.floor.orEmpty(),
            apartment = address.apartment.orEmpty(),
            landmark = address.landmark.orEmpty(),
            deliveryZoneId = address.deliveryZoneId ?: uiState.value.zones.firstOrNull()?.id,
            isDefault = address.isDefault,
        )
    }

    fun dismissEditor() {
        _editor.value = null
    }

    fun updateEditor(transform: (AddressEditorState) -> AddressEditorState) {
        _editor.update { current ->
            current?.let(transform)?.copy(validationError = null)
        }
    }

    fun saveEditor() {
        val editor = _editor.value ?: return
        val labelTrimmed = editor.label.trim()
        val streetTrimmed = editor.street.trim()
        val validation = when {
            labelTrimmed.isEmpty() -> AddressValidationError.LABEL_REQUIRED
            streetTrimmed.isEmpty() -> AddressValidationError.STREET_REQUIRED
            editor.deliveryZoneId == null -> AddressValidationError.ZONE_REQUIRED
            else -> null
        }
        if (validation != null) {
            _editor.value = editor.copy(validationError = validation)
            return
        }

        val customer = uiState.value.customer ?: container.activeCustomer.value ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            val now = container.timeProvider.now()
            val existingList = container.addressRepository
                .observeAddressesForCustomer(container.pharmacyId, customer.id)
                .first()
            val existingTarget = editor.editingAddressId?.let { id ->
                existingList.firstOrNull { it.id == id }
            }
            val addressId = existingTarget?.id ?: container.generateId()
            val shouldBeDefault = editor.isDefault || existingList.none { it.id != addressId && it.isDefault }

            if (shouldBeDefault) {
                existingList
                    .filter { it.id != addressId && it.isDefault }
                    .forEach { other ->
                        container.addressRepository.upsertAddress(
                            container.pharmacyId,
                            other.copy(isDefault = false, updatedAt = now),
                        )
                    }
            }

            val saved = Address(
                id = addressId,
                pharmacyId = container.pharmacyId,
                customerId = customer.id,
                label = labelTrimmed,
                street = streetTrimmed,
                building = editor.building.trim().ifEmpty { null },
                floor = editor.floor.trim().ifEmpty { null },
                apartment = editor.apartment.trim().ifEmpty { null },
                landmark = editor.landmark.trim().ifEmpty { null },
                deliveryZoneId = editor.deliveryZoneId,
                isDefault = shouldBeDefault,
                createdAt = existingTarget?.createdAt ?: now,
                updatedAt = now,
            )

            when (val res = container.addressRepository.upsertAddress(container.pharmacyId, saved)) {
                is Outcome.Failure -> {
                    _errorMessage.value = res.error.message
                }
                is Outcome.Success -> {
                    if (shouldBeDefault && customer.defaultAddressId != saved.id) {
                        container.customerRepository.upsertCustomer(
                            container.pharmacyId,
                            customer.copy(defaultAddressId = saved.id, updatedAt = now),
                        )
                    }
                    if (shouldBeDefault || container.cartStore.state.value.selectedAddressId == null) {
                        container.cartStore.selectAddress(saved.id)
                    }
                    _editor.value = null
                }
            }
            _isSaving.value = false
        }
    }

    fun setDefault(addressId: String) {
        val customer = uiState.value.customer ?: container.activeCustomer.value ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            val now = container.timeProvider.now()
            val currentList = container.addressRepository
                .observeAddressesForCustomer(container.pharmacyId, customer.id)
                .first()
            val target = currentList.firstOrNull { it.id == addressId }
            if (target != null) {
                currentList
                    .filter { it.id != addressId && it.isDefault }
                    .forEach { other ->
                        container.addressRepository.upsertAddress(
                            container.pharmacyId,
                            other.copy(isDefault = false, updatedAt = now),
                        )
                    }
                container.addressRepository.upsertAddress(
                    container.pharmacyId,
                    target.copy(isDefault = true, updatedAt = now),
                )
                container.customerRepository.upsertCustomer(
                    container.pharmacyId,
                    customer.copy(defaultAddressId = target.id, updatedAt = now),
                )
                container.cartStore.selectAddress(target.id)
            }
            _isSaving.value = false
        }
    }

    fun deleteAddress(addressId: String) {
        val customer = uiState.value.customer ?: container.activeCustomer.value ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null
            when (val res = container.addressRepository.deleteAddress(container.pharmacyId, addressId)) {
                is Outcome.Failure -> {
                    _errorMessage.value = res.error.message
                }
                is Outcome.Success -> {
                    val now = container.timeProvider.now()
                    val remaining = container.addressRepository
                        .observeAddressesForCustomer(container.pharmacyId, customer.id)
                        .first()
                    val nextDefault = remaining.firstOrNull { it.isDefault } ?: remaining.firstOrNull()
                    if (nextDefault != null && !nextDefault.isDefault) {
                        container.addressRepository.upsertAddress(
                            container.pharmacyId,
                            nextDefault.copy(isDefault = true, updatedAt = now),
                        )
                    }
                    container.customerRepository.upsertCustomer(
                        container.pharmacyId,
                        customer.copy(defaultAddressId = nextDefault?.id, updatedAt = now),
                    )
                    if (container.cartStore.state.value.selectedAddressId == addressId) {
                        container.cartStore.selectAddress(nextDefault?.id)
                    }
                }
            }
            _isSaving.value = false
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_4._cart/code.html
@Composable
fun AddressesScreen(
    viewModel: AddressesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language
    var deletingAddressId by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.addresses_title),
                onBack = onBack,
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
            if (!state.errorMessage.isNullOrBlank()) {
                InfoBanner(
                    message = state.errorMessage.orEmpty(),
                    tone = BannerTone.ERROR,
                )
            }

            PrimaryButton(
                text = stringResource(Res.string.addresses_add_cta),
                onClick = viewModel::startAdd,
                enabled = !state.isSaving,
                leadingIcon = OliveIcons.Add,
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.addresses.isEmpty()) {
                EmptyState(
                    title = stringResource(Res.string.addresses_empty_title),
                    message = stringResource(Res.string.addresses_empty_message),
                    icon = OliveIcons.Location,
                    actionLabel = stringResource(Res.string.addresses_add_cta),
                    onAction = viewModel::startAdd,
                    actionEnabled = !state.isSaving,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = OliveSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                ) {
                    items(state.addresses, key = { it.id }) { addr ->
                        val zone = state.zones.firstOrNull { it.id == addr.deliveryZoneId }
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
                                        text = addr.label,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (addr.isDefault) {
                                        Surface(
                                            shape = OliveShapeTokens.full,
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                        ) {
                                            Text(
                                                text = stringResource(Res.string.addresses_default_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(
                                                    horizontal = OliveSpacing.sm,
                                                    vertical = OliveSpacing.xs,
                                                ),
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = addr.street,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )

                                val extraDetails = listOfNotNull(
                                    addr.building,
                                    addr.floor,
                                    addr.apartment,
                                    addr.landmark,
                                ).joinToString(" • ")
                                if (extraDetails.isNotEmpty()) {
                                    Text(
                                        text = extraDetails,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                zone?.let { z ->
                                    val zoneName = if (isArabic) z.nameAr else z.nameEn
                                    val eta = formatDigitsForLocale(z.estimatedMinutes, language)
                                    val fee = formatPiastresForLocale(z.feePiastres, language)
                                    Text(
                                        text = "${stringResource(Res.string.cart_zone_eta, zoneName, eta)} • $fee",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                                ) {
                                    if (!addr.isDefault) {
                                        SecondaryButton(
                                            text = stringResource(Res.string.addresses_set_default_cta),
                                            onClick = { viewModel.setDefault(addr.id) },
                                            enabled = !state.isSaving,
                                        )
                                    }
                                    TextAction(
                                        text = stringResource(Res.string.addresses_edit_cta),
                                        onClick = { viewModel.startEdit(addr) },
                                    )
                                    TextAction(
                                        text = stringResource(Res.string.addresses_delete_cta),
                                        onClick = { deletingAddressId = addr.id },
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.editor?.let { editor ->
        AddressEditorDialog(
            editor = editor,
            zones = state.zones,
            isArabic = isArabic,
            language = language,
            isSaving = state.isSaving,
            onUpdate = viewModel::updateEditor,
            onSave = viewModel::saveEditor,
            onDismiss = viewModel::dismissEditor,
        )
    }

    deletingAddressId?.let { id ->
        ConfirmDialog(
            title = stringResource(Res.string.addresses_delete_title),
            message = stringResource(Res.string.addresses_delete_message),
            confirmLabel = stringResource(Res.string.addresses_delete_cta),
            onConfirm = {
                deletingAddressId = null
                viewModel.deleteAddress(id)
            },
            onDismiss = { deletingAddressId = null },
            destructive = true,
        )
    }
}

@Composable
private fun AddressEditorDialog(
    editor: AddressEditorState,
    zones: List<DeliveryZone>,
    isArabic: Boolean,
    language: String,
    isSaving: Boolean,
    onUpdate: ((AddressEditorState) -> AddressEditorState) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val validationText = when (editor.validationError) {
        AddressValidationError.LABEL_REQUIRED -> stringResource(Res.string.addresses_error_label)
        AddressValidationError.STREET_REQUIRED -> stringResource(Res.string.addresses_error_street)
        AddressValidationError.ZONE_REQUIRED -> stringResource(Res.string.addresses_error_zone)
        null -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = OliveShapeTokens.xl,
        title = {
            Text(
                text = if (editor.editingAddressId == null) {
                    stringResource(Res.string.addresses_new_title)
                } else {
                    stringResource(Res.string.addresses_edit_title)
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
                if (validationText != null) {
                    InfoBanner(
                        message = validationText,
                        tone = BannerTone.ERROR,
                    )
                }

                OutlinedTextField(
                    value = editor.label,
                    onValueChange = { v -> onUpdate { it.copy(label = v) } },
                    singleLine = true,
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.addresses_field_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = editor.street,
                    onValueChange = { v -> onUpdate { it.copy(street = v) } },
                    shape = OliveShapeTokens.md,
                    label = { Text(stringResource(Res.string.addresses_field_street)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    OutlinedTextField(
                        value = editor.building,
                        onValueChange = { v -> onUpdate { it.copy(building = v) } },
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.addresses_field_building)) },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = editor.floor,
                        onValueChange = { v -> onUpdate { it.copy(floor = v) } },
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.addresses_field_floor)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    OutlinedTextField(
                        value = editor.apartment,
                        onValueChange = { v -> onUpdate { it.copy(apartment = v) } },
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.addresses_field_apartment)) },
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = editor.landmark,
                        onValueChange = { v -> onUpdate { it.copy(landmark = v) } },
                        singleLine = true,
                        shape = OliveShapeTokens.md,
                        label = { Text(stringResource(Res.string.addresses_field_landmark)) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(OliveSpacing.xs))
                Text(
                    text = stringResource(Res.string.addresses_field_zone),
                    style = MaterialTheme.typography.titleMedium,
                )
                zones.forEach { zone ->
                    val name = if (isArabic) zone.nameAr else zone.nameEn
                    val fee = formatPiastresForLocale(zone.feePiastres, language)
                    val eta = formatDigitsForLocale(zone.estimatedMinutes, language)
                    SelectableOptionCard(
                        title = name,
                        subtitle = "${stringResource(Res.string.cart_zone_eta, name, eta)} • $fee",
                        selected = editor.deliveryZoneId == zone.id,
                        onClick = { onUpdate { it.copy(deliveryZoneId = zone.id) } },
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                ) {
                    Checkbox(
                        checked = editor.isDefault,
                        onCheckedChange = { checked -> onUpdate { it.copy(isDefault = checked) } },
                    )
                    Text(
                        text = stringResource(Res.string.addresses_field_set_default),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !isSaving,
            ) {
                Text(stringResource(Res.string.addresses_save_cta))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.action_close))
            }
        },
    )
}
