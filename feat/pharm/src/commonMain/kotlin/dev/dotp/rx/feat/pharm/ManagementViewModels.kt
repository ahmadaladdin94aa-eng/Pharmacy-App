package dev.dotp.rx.feat.pharm

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.common.SearchText
import dev.dotp.rx.core.data.ProductCsvParser
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.PharmacyReportSummary
import dev.dotp.rx.core.model.PharmacySettingsBounds
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private fun parseNonNegativeEgpToPiastres(raw: String): Long? {
    val cleaned = Fmt.toAsciiDigits(raw.trim()).replace(" ", "")
    if (cleaned.isEmpty()) return 0L
    if (cleaned == "0" || cleaned == "0.0" || cleaned == "0.00" || cleaned == "0,00") return 0L
    return ProductCsvParser.parseEgpToPiastres(cleaned)
}

@Immutable
data class ZoneEditorForm(
    val editingId: String? = null,
    val nameAr: String = "",
    val nameEn: String = "",
    val feeEgp: String = "15.00",
    val minOrderEgp: String = "0.00",
    val etaMinutes: String = "30",
    val isActive: Boolean = true,
)

@Immutable
data class DeliveryZonesUiState(
    val isLoading: Boolean = true,
    val canManage: Boolean = false,
    val zones: List<DeliveryZone> = emptyList(),
    val editor: ZoneEditorForm? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

class DeliveryZonesViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<ZoneEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DeliveryZonesUiState> = combine(
        container.deliveryZoneRepository.observeZones(container.pharmacyId),
        container.currentSession,
        _editor,
        _isSaving,
        _error,
    ) { zones, session, editor, isSaving, err ->
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)
        DeliveryZonesUiState(
            isLoading = false,
            canManage = canManage,
            zones = zones.sortedBy { it.nameAr },
            editor = editor,
            isSaving = isSaving,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DeliveryZonesUiState(isLoading = true),
    )

    fun startAdd() {
        _error.value = null
        _editor.value = ZoneEditorForm()
    }

    fun startEdit(zone: DeliveryZone) {
        _error.value = null
        _editor.value = ZoneEditorForm(
            editingId = zone.id,
            nameAr = zone.nameAr,
            nameEn = zone.nameEn,
            feeEgp = piastresToEditableEgp(zone.feePiastres),
            minOrderEgp = piastresToEditableEgp(zone.minOrderPiastres),
            etaMinutes = zone.estimatedMinutes.toString(),
            isActive = zone.isActive,
        )
    }

    fun dismissEditor() {
        _editor.value = null
        _error.value = null
    }

    fun updateEditor(transform: (ZoneEditorForm) -> ZoneEditorForm) {
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun save() {
        val form = _editor.value ?: return
        val nameAr = form.nameAr.trim()
        val nameEn = form.nameEn.trim()
        val fee = parseNonNegativeEgpToPiastres(form.feeEgp)
        val minOrder = parseNonNegativeEgpToPiastres(form.minOrderEgp)
        val eta = Fmt.toAsciiDigits(form.etaMinutes.trim()).toIntOrNull()

        if (nameAr.isBlank() || nameEn.isBlank()) {
            _error.value = "Zone names (Arabic and English) are required."
            return
        }
        if (fee == null) {
            _error.value = "Invalid delivery fee amount."
            return
        }
        if (minOrder == null) {
            _error.value = "Invalid minimum order amount."
            return
        }
        if (eta == null || eta <= 0) {
            _error.value = "Estimated time must be a positive number of minutes."
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.zones.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val zone = DeliveryZone(
                id = existing?.id ?: container.generateId(),
                pharmacyId = container.pharmacyId,
                nameAr = nameAr,
                nameEn = nameEn,
                feePiastres = fee,
                minOrderPiastres = minOrder,
                estimatedMinutes = eta,
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.deliveryZoneRepository.upsertZone(container.pharmacyId, zone)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _error.value = res.error.message
                }
                is Outcome.Success -> {
                    _isSaving.value = false
                    _editor.value = null
                }
            }
        }
    }
}

@Immutable
data class CourierEditorForm(
    val editingId: String? = null,
    val fullName: String = "",
    val phone: String = "",
    val vehicleType: String = "Motorcycle",
    val staffUserId: String? = null,
    val isActive: Boolean = true,
)

@Immutable
data class CouriersUiState(
    val isLoading: Boolean = true,
    val canManage: Boolean = false,
    val couriers: List<Courier> = emptyList(),
    val staffCandidates: List<StaffUser> = emptyList(),
    val editor: CourierEditorForm? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

class CouriersViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<CourierEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<CouriersUiState> = combine(
        container.courierRepository.observeCouriers(container.pharmacyId),
        container.staffRepository.observeStaff(container.pharmacyId),
        container.currentSession,
        _editor,
        _isSaving,
        _error,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val couriers = values[0] as List<Courier>
        @Suppress("UNCHECKED_CAST")
        val staff = values[1] as List<StaffUser>
        val session = values[2] as Session?
        val editor = values[3] as CourierEditorForm?
        val isSaving = values[4] as Boolean
        val err = values[5] as String?
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)
        CouriersUiState(
            isLoading = false,
            canManage = canManage,
            couriers = couriers.sortedBy { it.fullName },
            staffCandidates = staff.filter { it.isActive }.sortedBy { it.fullName },
            editor = editor,
            isSaving = isSaving,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CouriersUiState(isLoading = true),
    )

    fun startAdd() {
        _error.value = null
        _editor.value = CourierEditorForm()
    }

    fun startEdit(courier: Courier) {
        _error.value = null
        _editor.value = CourierEditorForm(
            editingId = courier.id,
            fullName = courier.fullName,
            phone = courier.phone,
            vehicleType = courier.vehicleType.orEmpty(),
            staffUserId = courier.staffUserId,
            isActive = courier.isActive,
        )
    }

    fun dismissEditor() {
        _editor.value = null
        _error.value = null
    }

    fun updateEditor(transform: (CourierEditorForm) -> CourierEditorForm) {
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun save() {
        val form = _editor.value ?: return
        val fullName = form.fullName.trim()
        val normalizedPhone = PhoneValidator.normalizeEgyptianMobile(form.phone)
        if (fullName.isBlank()) {
            _error.value = "Courier name is required."
            return
        }
        if (normalizedPhone == null) {
            _error.value = "Enter a valid Egyptian mobile number."
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.couriers.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val courier = Courier(
                id = existing?.id ?: container.generateId(),
                pharmacyId = container.pharmacyId,
                staffUserId = form.staffUserId,
                fullName = fullName,
                phone = normalizedPhone,
                vehicleType = form.vehicleType.trim().ifEmpty { null },
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.courierRepository.upsertCourier(container.pharmacyId, courier)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _error.value = res.error.message
                }
                is Outcome.Success -> {
                    _isSaving.value = false
                    _editor.value = null
                }
            }
        }
    }
}

@Immutable
data class StaffEditorForm(
    val editingId: String? = null,
    val fullName: String = "",
    val phone: String = "",
    val role: StaffRole = StaffRole.PHARMACIST,
    val isActive: Boolean = true,
)

@Immutable
data class StaffManagementUiState(
    val isLoading: Boolean = true,
    val canManage: Boolean = false,
    val currentUserId: String? = null,
    val staff: List<StaffUser> = emptyList(),
    val editor: StaffEditorForm? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

class StaffManagementViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<StaffEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<StaffManagementUiState> = combine(
        container.staffRepository.observeStaff(container.pharmacyId),
        container.currentSession,
        _editor,
        _isSaving,
        _error,
    ) { staff, session, editor, isSaving, err ->
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_STAFF)
        StaffManagementUiState(
            isLoading = false,
            canManage = canManage,
            currentUserId = session?.userId,
            staff = staff.sortedBy { it.role.ordinal },
            editor = editor,
            isSaving = isSaving,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StaffManagementUiState(isLoading = true),
    )

    fun startAdd() {
        _error.value = null
        _editor.value = StaffEditorForm()
    }

    fun startEdit(user: StaffUser) {
        _error.value = null
        _editor.value = StaffEditorForm(
            editingId = user.id,
            fullName = user.fullName,
            phone = user.phone,
            role = user.role,
            isActive = user.isActive,
        )
    }

    fun dismissEditor() {
        _editor.value = null
        _error.value = null
    }

    fun updateEditor(transform: (StaffEditorForm) -> StaffEditorForm) {
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun toggleActive(user: StaffUser) {
        viewModelScope.launch {
            _isSaving.value = true
            _error.value = null
            val updated = user.copy(isActive = !user.isActive)
            when (val res = container.staffRepository.upsertStaff(container.pharmacyId, updated)) {
                is Outcome.Failure -> _error.value = res.error.message
                is Outcome.Success -> Unit
            }
            _isSaving.value = false
        }
    }

    fun save() {
        val form = _editor.value ?: return
        val fullName = form.fullName.trim()
        val normalizedPhone = PhoneValidator.normalizeEgyptianMobile(form.phone)
        if (fullName.isBlank()) {
            _error.value = "Full name is required."
            return
        }
        if (normalizedPhone == null) {
            _error.value = "Enter a valid Egyptian mobile number."
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.staff.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val member = StaffUser(
                id = existing?.id ?: container.generateId(),
                pharmacyId = container.pharmacyId,
                authUserId = existing?.authUserId,
                fullName = fullName,
                phone = normalizedPhone,
                role = form.role,
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.staffRepository.upsertStaff(container.pharmacyId, member)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _error.value = res.error.message
                }
                is Outcome.Success -> {
                    _isSaving.value = false
                    _editor.value = null
                }
            }
        }
    }
}

@Immutable
data class PharmacySettingsUiState(
    val isLoading: Boolean = true,
    val canEdit: Boolean = false,
    val nameAr: String = "",
    val nameEn: String = "",
    val phone: String = "",
    val addressLine: String = "",
    val instaPayHandle: String = "",
    val requireInstaPayBeforePrep: Boolean = false,
    val acceptingOrders: Boolean = true,
    val closedMessageAr: String = "",
    val closedMessageEn: String = "",
    val answerTimeoutMinutes: String = "15",
    val confirmTimeoutMinutes: String = "30",
    val isSaving: Boolean = false,
    val savedFeedback: Boolean = false,
    val errorMessage: String? = null,
)

class PharmacySettingsViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmacySettingsUiState(isLoading = true))
    val uiState: StateFlow<PharmacySettingsUiState> = _uiState.asStateFlow()

    private var loadedPharmacy: Pharmacy? = null

    init {
        viewModelScope.launch {
            combine(
                container.pharmacyRepository.observePharmacy(container.pharmacyId),
                container.currentSession,
            ) { pharmacy, session ->
                pharmacy to session
            }.collect { (pharmacy, session) ->
                val role = session?.role
                val canEdit = role != null && Permissions.allows(role, Permission.EDIT_PHARMACY_SETTINGS)
                if (pharmacy != null && loadedPharmacy == null) {
                    loadedPharmacy = pharmacy
                    _uiState.value = PharmacySettingsUiState(
                        isLoading = false,
                        canEdit = canEdit,
                        nameAr = pharmacy.nameAr,
                        nameEn = pharmacy.nameEn,
                        phone = pharmacy.phone,
                        addressLine = pharmacy.addressLine,
                        instaPayHandle = pharmacy.instaPayHandle.orEmpty(),
                        requireInstaPayBeforePrep = pharmacy.requireInstaPayBeforePrep,
                        acceptingOrders = pharmacy.acceptingOrders,
                        closedMessageAr = pharmacy.closedMessageAr.orEmpty(),
                        closedMessageEn = pharmacy.closedMessageEn.orEmpty(),
                        answerTimeoutMinutes = pharmacy.answerTimeoutMinutes.toString(),
                        confirmTimeoutMinutes = pharmacy.customerConfirmTimeoutMinutes.toString(),
                    )
                } else {
                    _uiState.update { it.copy(isLoading = false, canEdit = canEdit) }
                }
            }
        }
    }

    fun updateField(transform: (PharmacySettingsUiState) -> PharmacySettingsUiState) {
        _uiState.update { state -> transform(state).copy(savedFeedback = false, errorMessage = null) }
    }

    fun save() {
        val current = _uiState.value
        val base = loadedPharmacy ?: return
        val nameAr = current.nameAr.trim()
        val nameEn = current.nameEn.trim()
        val phone = current.phone.trim()
        val addressLine = current.addressLine.trim()
        val answerMin = Fmt.toAsciiDigits(current.answerTimeoutMinutes.trim()).toIntOrNull()
        val confirmMin = Fmt.toAsciiDigits(current.confirmTimeoutMinutes.trim()).toIntOrNull()

        if (nameAr.isBlank() || nameEn.isBlank() || phone.isBlank() || addressLine.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Name, phone, and address are required.") }
            return
        }
        if (answerMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(answerMin)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Answer timeout must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES} minutes.",
                )
            }
            return
        }
        if (confirmMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(confirmMin)) {
            _uiState.update {
                it.copy(
                    errorMessage = "Customer confirm timeout must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES} minutes.",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, savedFeedback = false) }
            val updated = base.copy(
                nameAr = nameAr,
                nameEn = nameEn,
                phone = phone,
                addressLine = addressLine,
                instaPayHandle = current.instaPayHandle.trim().ifEmpty { null },
                requireInstaPayBeforePrep = current.requireInstaPayBeforePrep,
                acceptingOrders = current.acceptingOrders,
                closedMessageAr = current.closedMessageAr.trim().ifEmpty { null },
                closedMessageEn = current.closedMessageEn.trim().ifEmpty { null },
                answerTimeoutMinutes = answerMin,
                customerConfirmTimeoutMinutes = confirmMin,
            )
            when (val res = container.pharmacyRepository.upsertPharmacy(updated)) {
                is Outcome.Failure -> {
                    _uiState.update { it.copy(isSaving = false, errorMessage = res.error.message) }
                }
                is Outcome.Success -> {
                    loadedPharmacy = res.value
                    _uiState.update { it.copy(isSaving = false, savedFeedback = true) }
                }
            }
        }
    }
}

@Immutable
data class CustomersUiState(
    val isLoading: Boolean = true,
    val canView: Boolean = false,
    val searchQuery: String = "",
    val customers: List<Customer> = emptyList(),
)

class CustomersViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")

    val uiState: StateFlow<CustomersUiState> = combine(
        container.customerRepository.observeCustomers(container.pharmacyId),
        container.currentSession,
        _searchQuery,
    ) { customers, session, query ->
        val role = session?.role
        val canView = role != null && Permissions.allows(role, Permission.VIEW_CUSTOMERS)
        val norm = SearchText.normalize(query)
        val filtered = if (norm.isEmpty()) {
            customers
        } else {
            customers.filter {
                SearchText.normalize(it.fullName).contains(norm) ||
                    SearchText.normalize(it.phone).contains(norm)
            }
        }
        CustomersUiState(
            isLoading = false,
            canView = canView,
            searchQuery = query,
            customers = filtered.sortedBy { it.fullName },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CustomersUiState(isLoading = true),
    )

    fun onSearchQueryChanged(q: String) {
        _searchQuery.value = q
    }
}

@Immutable
data class CustomerDetailUiState(
    val isLoading: Boolean = true,
    val customer: Customer? = null,
    val addresses: List<Address> = emptyList(),
    val orders: List<Order> = emptyList(),
    val errorMessage: String? = null,
)

class CustomerDetailViewModel(
    private val customerId: String,
    private val container: PharmContainer,
) : ViewModel() {

    private val _customerOutcome = MutableStateFlow<Customer?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _loaded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val viewer = container.viewerContextOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "staff",
                    role = container.currentSession.value?.role ?: StaffRole.PHARMACIST,
                    pharmacyId = container.pharmacyId,
                )
            when (val res = container.customerRepository.getCustomer(container.pharmacyId, customerId, viewer)) {
                is Outcome.Success -> _customerOutcome.value = res.value
                is Outcome.Failure -> _error.value = res.error.message
            }
            _loaded.value = true
        }
    }

    val uiState: StateFlow<CustomerDetailUiState> = combine(
        _loaded,
        _customerOutcome,
        container.addressRepository.observeAddressesForCustomer(container.pharmacyId, customerId),
        container.orderRepository.observeOrdersForCustomer(container.pharmacyId, customerId),
        _error,
    ) { loaded, customer, addresses, orders, err ->
        CustomerDetailUiState(
            isLoading = !loaded,
            customer = customer,
            addresses = addresses,
            orders = orders.sortedByDescending { it.createdAt },
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CustomerDetailUiState(isLoading = true),
    )
}

@Immutable
data class AuditLogUiState(
    val isLoading: Boolean = true,
    val canView: Boolean = false,
    val selectedFilter: AuditAction? = null,
    val entries: List<AuditEntry> = emptyList(),
    val errorMessage: String? = null,
)

class AuditLogViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow<AuditAction?>(null)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AuditLogUiState> = combine(
        container.auditRepository.observe(container.pharmacyId),
        container.currentSession,
        _selectedFilter,
        _error,
    ) { allEntries, session, filter, err ->
        val role = session?.role
        val canView = role != null && Permissions.allows(role, Permission.VIEW_AUDIT)
        val filtered = if (!canView) {
            emptyList()
        } else {
            allEntries
                .filter { filter == null || it.action == filter }
                .sortedByDescending { it.createdAt }
        }
        AuditLogUiState(
            isLoading = false,
            canView = canView,
            selectedFilter = filter,
            entries = filtered,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AuditLogUiState(isLoading = true),
    )

    fun selectFilter(action: AuditAction?) {
        _selectedFilter.value = action
    }
}

@Immutable
data class ReportsUiState(
    val isLoading: Boolean = true,
    val canView: Boolean = false,
    val window: ReportWindow = ReportWindow.LAST_7_DAYS,
    val summary: PharmacyReportSummary? = null,
    val errorMessage: String? = null,
)

class ReportsViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _window = MutableStateFlow(ReportWindow.LAST_7_DAYS)
    private val _summary = MutableStateFlow<PharmacyReportSummary?>(null)
    private val _isLoading = MutableStateFlow(true)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ReportsUiState> = combine(
        container.currentSession,
        _window,
        _summary,
        _isLoading,
        _error,
    ) { session, win, sum, loading, err ->
        val role = session?.role
        val canView = role != null && Permissions.allows(role, Permission.VIEW_REPORTS)
        ReportsUiState(
            isLoading = loading,
            canView = canView,
            window = win,
            summary = sum,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ReportsUiState(isLoading = true),
    )

    init {
        refresh()
    }

    fun selectWindow(window: ReportWindow) {
        _window.value = window
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            val viewer = container.viewerContextOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "staff",
                    role = container.currentSession.value?.role ?: StaffRole.PHARMACIST,
                    pharmacyId = container.pharmacyId,
                )
            when (val res = container.analyticsRepository.computeReport(container.pharmacyId, _window.value, viewer)) {
                is Outcome.Success -> _summary.value = res.value
                is Outcome.Failure -> {
                    if (res.error !is AppError.Forbidden) {
                        _error.value = res.error.message
                    }
                }
            }
            _isLoading.value = false
        }
    }
}

@Immutable
data class ExportDataUiState(
    val isLoading: Boolean = false,
    val canExport: Boolean = false,
    val previewTitle: String? = null,
    val csvContent: String? = null,
    val savedFileName: String? = null,
    val errorMessage: String? = null,
)

class ExportDataViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _previewTitle = MutableStateFlow<String?>(null)
    private val _csvContent = MutableStateFlow<String?>(null)
    private val _savedFileName = MutableStateFlow<String?>(null)
    private val _isLoading = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ExportDataUiState> = combine(
        combine(
            container.currentSession,
            _previewTitle,
            _csvContent,
        ) { session, title, csv -> Triple(session, title, csv) },
        combine(
            _savedFileName,
            _isLoading,
            _error,
        ) { savedName, loading, err -> Triple(savedName, loading, err) },
    ) { (session, title, csv), (savedName, loading, err) ->
        val role = session?.role
        val canExport = role != null && Permissions.allows(role, Permission.EXPORT_DATA)
        ExportDataUiState(
            isLoading = loading,
            canExport = canExport,
            previewTitle = title,
            csvContent = csv,
            savedFileName = savedName,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ExportDataUiState(),
    )

    fun exportOrders() {
        runExport("orders.csv") { viewer ->
            container.analyticsRepository.exportOrdersCsv(container.pharmacyId, viewer)
        }
    }

    fun exportProducts() {
        runExport("products.csv") { viewer ->
            container.analyticsRepository.exportProductsCsv(container.pharmacyId, viewer)
        }
    }

    fun saveCsvToFile() {
        val csv = _csvContent.value ?: return
        val suggestedName = _previewTitle.value ?: "export.csv"
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _savedFileName.value = null
            when (
                val res = container.filePicker.saveFile(
                    suggestedFileName = suggestedName,
                    mimeType = "text/csv",
                    bytes = csv.encodeToByteArray(),
                )
            ) {
                is Outcome.Success -> {
                    if (res.value) {
                        _savedFileName.value = suggestedName
                    }
                }
                is Outcome.Failure -> {
                    _error.value = res.error.message
                }
            }
            _isLoading.value = false
        }
    }

    private fun runExport(title: String, block: suspend (ViewerContext) -> Outcome<String>) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _savedFileName.value = null
            val viewer = container.viewerContextOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "owner",
                    role = container.currentSession.value?.role ?: StaffRole.OWNER,
                    pharmacyId = container.pharmacyId,
                )
            when (val res = block(viewer)) {
                is Outcome.Success -> {
                    _previewTitle.value = title
                    _csvContent.value = res.value
                }
                is Outcome.Failure -> _error.value = res.error.message
            }
            _isLoading.value = false
        }
    }
}
