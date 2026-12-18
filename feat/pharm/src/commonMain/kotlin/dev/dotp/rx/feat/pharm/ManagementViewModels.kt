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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryZonesViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<ZoneEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val zonesFlow: Flow<Pair<List<DeliveryZone>, Session?>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)) {
                flowOf(emptyList<DeliveryZone>() to session)
            } else {
                container.deliveryZoneRepository.observeZones(pid).combine(flowOf(session)) { zones, s ->
                    zones to s
                }
            }
        }

    val uiState: StateFlow<DeliveryZonesUiState> = combine(
        zonesFlow,
        _editor,
        _isSaving,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { (zones, session), editor, isSaving, (appErr, err) ->
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)
        DeliveryZonesUiState(
            isLoading = false,
            canManage = canManage,
            zones = zones.sortedBy { it.nameAr },
            editor = editor,
            isSaving = isSaving,
            appError = appErr,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DeliveryZonesUiState(isLoading = true),
    )

    fun startAdd() {
        _appError.value = null
        _error.value = null
        _editor.value = ZoneEditorForm()
    }

    fun startEdit(zone: DeliveryZone) {
        _appError.value = null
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
        _appError.value = null
        _error.value = null
    }

    fun updateEditor(transform: (ZoneEditorForm) -> ZoneEditorForm) {
        _appError.value = null
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun save() {
        val form = _editor.value ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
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
            _appError.value = null
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.zones.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val zone = DeliveryZone(
                id = existing?.id ?: container.generateId(),
                pharmacyId = pid,
                nameAr = nameAr,
                nameEn = nameEn,
                feePiastres = fee,
                minOrderPiastres = minOrder,
                estimatedMinutes = eta,
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.deliveryZoneRepository.upsertZone(pid, zone)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _appError.value = res.error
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CouriersViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<CourierEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val couriersAndStaffFlow: Flow<Triple<List<Courier>, List<StaffUser>, Session?>> =
        container.currentSession.flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)) {
                flowOf(Triple(emptyList(), emptyList(), session))
            } else {
                combine(
                    container.courierRepository.observeCouriers(pid),
                    container.staffRepository.observeStaff(pid),
                ) { couriers, staff -> Triple(couriers, staff, session) }
            }
        }

    val uiState: StateFlow<CouriersUiState> = combine(
        couriersAndStaffFlow,
        _editor,
        _isSaving,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { (couriers, staff, session), editor, isSaving, (appErr, err) ->
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_ZONES_COURIERS)
        CouriersUiState(
            isLoading = false,
            canManage = canManage,
            couriers = couriers.sortedBy { it.fullName },
            staffCandidates = staff.filter { it.isActive }.sortedBy { it.fullName },
            editor = editor,
            isSaving = isSaving,
            appError = appErr,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CouriersUiState(isLoading = true),
    )

    fun startAdd() {
        _appError.value = null
        _error.value = null
        _editor.value = CourierEditorForm()
    }

    fun startEdit(courier: Courier) {
        _appError.value = null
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
        _appError.value = null
        _error.value = null
    }

    fun updateEditor(transform: (CourierEditorForm) -> CourierEditorForm) {
        _appError.value = null
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun save() {
        val form = _editor.value ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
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
            _appError.value = null
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.couriers.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val courier = Courier(
                id = existing?.id ?: container.generateId(),
                pharmacyId = pid,
                staffUserId = form.staffUserId,
                fullName = fullName,
                phone = normalizedPhone,
                vehicleType = form.vehicleType.trim().ifEmpty { null },
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.courierRepository.upsertCourier(pid, courier)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _appError.value = res.error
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StaffManagementViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _editor = MutableStateFlow<StaffEditorForm?>(null)
    private val _isSaving = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val staffFlow: Flow<Pair<List<StaffUser>, Session?>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.MANAGE_STAFF)) {
                flowOf(emptyList<StaffUser>() to session)
            } else {
                container.staffRepository.observeStaff(pid).combine(flowOf(session)) { staff, s ->
                    staff to s
                }
            }
        }

    val uiState: StateFlow<StaffManagementUiState> = combine(
        staffFlow,
        _editor,
        _isSaving,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { (staff, session), editor, isSaving, (appErr, err) ->
        val role = session?.role
        val canManage = role != null && Permissions.allows(role, Permission.MANAGE_STAFF)
        StaffManagementUiState(
            isLoading = false,
            canManage = canManage,
            currentUserId = session?.userId,
            staff = staff.sortedBy { it.role.ordinal },
            editor = editor,
            isSaving = isSaving,
            appError = appErr,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StaffManagementUiState(isLoading = true),
    )

    fun startAdd() {
        _appError.value = null
        _error.value = null
        _editor.value = StaffEditorForm()
    }

    fun startEdit(user: StaffUser) {
        _appError.value = null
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
        _appError.value = null
        _error.value = null
    }

    fun updateEditor(transform: (StaffEditorForm) -> StaffEditorForm) {
        _appError.value = null
        _error.value = null
        _editor.update { current -> current?.let(transform) }
    }

    fun toggleActive(user: StaffUser) {
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSaving.value = true
            _appError.value = null
            _error.value = null
            val updated = user.copy(isActive = !user.isActive)
            when (val res = container.staffRepository.upsertStaff(pid, updated)) {
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _error.value = res.error.message
                }
                is Outcome.Success -> Unit
            }
            _isSaving.value = false
        }
    }

    fun save() {
        val form = _editor.value ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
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
            _appError.value = null
            _error.value = null
            val existing = form.editingId?.let { id ->
                uiState.value.staff.firstOrNull { it.id == id }
            }
            val now = container.timeProvider.now()
            val member = StaffUser(
                id = existing?.id ?: container.generateId(),
                pharmacyId = pid,
                authUserId = existing?.authUserId,
                fullName = fullName,
                phone = normalizedPhone,
                role = form.role,
                isActive = form.isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            when (val res = container.staffRepository.upsertStaff(pid, member)) {
                is Outcome.Failure -> {
                    _isSaving.value = false
                    _appError.value = res.error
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PharmacySettingsViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmacySettingsUiState(isLoading = true))
    val uiState: StateFlow<PharmacySettingsUiState> = _uiState.asStateFlow()

    private var loadedPharmacy: Pharmacy? = null

    init {
        viewModelScope.launch {
            container.currentSession
                .flatMapLatest { session ->
                    val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
                    val role = session?.role
                    if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.EDIT_PHARMACY_SETTINGS)) {
                        flowOf(null to session)
                    } else {
                        container.pharmacyRepository.observePharmacy(pid).combine(flowOf(session)) { pharmacy, s ->
                            pharmacy to s
                        }
                    }
                }
                .collect { (pharmacy, session) ->
                    val role = session?.role
                    val canEdit = role != null && Permissions.allows(role, Permission.EDIT_PHARMACY_SETTINGS)
                    if (pharmacy == null) {
                        loadedPharmacy = null
                        _uiState.update { it.copy(isLoading = false, canEdit = canEdit) }
                    } else if (loadedPharmacy?.id != pharmacy.id) {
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
        _uiState.update { state ->
            transform(state).copy(savedFeedback = false, appError = null, errorMessage = null)
        }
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
            _uiState.update { it.copy(appError = null, errorMessage = "Name, phone, and address are required.") }
            return
        }
        if (answerMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(answerMin)) {
            _uiState.update {
                it.copy(
                    appError = null,
                    errorMessage = "Answer timeout must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES} minutes.",
                )
            }
            return
        }
        if (confirmMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(confirmMin)) {
            _uiState.update {
                it.copy(
                    appError = null,
                    errorMessage = "Customer confirm timeout must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES} minutes.",
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, appError = null, errorMessage = null, savedFeedback = false) }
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
                    _uiState.update {
                        it.copy(isSaving = false, appError = res.error, errorMessage = res.error.message)
                    }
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

@OptIn(ExperimentalCoroutinesApi::class)
class CustomersViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")

    private val customersFlow: Flow<Pair<List<Customer>, Session?>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.VIEW_CUSTOMERS)) {
                flowOf(emptyList<Customer>() to session)
            } else {
                container.customerRepository.observeCustomers(pid).combine(flowOf(session)) { customers, s ->
                    customers to s
                }
            }
        }

    val uiState: StateFlow<CustomersUiState> = combine(
        customersFlow,
        _searchQuery,
    ) { (customers, session), query ->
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
    val canView: Boolean = true,
    val customer: Customer? = null,
    val addresses: List<Address> = emptyList(),
    val orders: List<Order> = emptyList(),
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CustomerDetailViewModel(
    private val customerId: String,
    private val container: PharmContainer,
) : ViewModel() {

    private val _customerOutcome = MutableStateFlow<Customer?>(null)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)
    private val _loaded = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            container.currentSession
                .distinctUntilChanged { a, b ->
                    a?.userId == b?.userId && a?.role == b?.role && a?.pharmacyId == b?.pharmacyId
                }
                .collect { session ->
                    val role = session?.role
                    val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
                    if (role == null || pid.isBlank()) {
                        _customerOutcome.value = null
                        _loaded.value = true
                        return@collect
                    }
                    if (!Permissions.allows(role, Permission.VIEW_CUSTOMERS)) {
                        val forbidden = AppError.Forbidden("Customer access requires pharmacist or owner role")
                        _customerOutcome.value = null
                        _appError.value = forbidden
                        _error.value = forbidden.message
                        _loaded.value = true
                        return@collect
                    }
                    _loaded.value = false
                    _appError.value = null
                    _error.value = null
                    val viewer = container.viewerContextOrNull()
                        ?: ViewerContext(
                            userId = session.userId,
                            role = role,
                            pharmacyId = pid,
                            isPlatformAdmin = session.isPlatformAdmin,
                        )
                    when (val res = container.customerRepository.getCustomer(pid, customerId, viewer)) {
                        is Outcome.Success -> _customerOutcome.value = res.value
                        is Outcome.Failure -> {
                            _appError.value = res.error
                            _error.value = res.error.message
                        }
                    }
                    _loaded.value = true
                }
        }
    }

    private val customerDataFlow: Flow<Triple<List<Address>, List<Order>, Session?>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.VIEW_CUSTOMERS)) {
                flowOf(Triple(emptyList(), emptyList(), session))
            } else {
                combine(
                    container.addressRepository.observeAddressesForCustomer(pid, customerId),
                    container.orderRepository.observeOrdersForCustomer(pid, customerId),
                ) { addresses, orders -> Triple(addresses, orders, session) }
            }
        }

    val uiState: StateFlow<CustomerDetailUiState> = combine(
        _loaded,
        _customerOutcome,
        customerDataFlow,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { loaded, customer, (addresses, orders, session), (appErr, err) ->
        val role = session?.role
        val canView = role != null && Permissions.allows(role, Permission.VIEW_CUSTOMERS)
        CustomerDetailUiState(
            isLoading = !loaded,
            canView = canView,
            customer = customer,
            addresses = addresses,
            orders = orders.sortedByDescending { it.createdAt },
            appError = appErr,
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class AuditLogViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow<AuditAction?>(null)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private val auditFlow: Flow<Pair<List<AuditEntry>, Session?>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.VIEW_AUDIT)) {
                flowOf(emptyList<AuditEntry>() to session)
            } else {
                container.auditRepository.observe(pid).combine(flowOf(session)) { entries, s ->
                    entries to s
                }
            }
        }

    val uiState: StateFlow<AuditLogUiState> = combine(
        auditFlow,
        _selectedFilter,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { (allEntries, session), filter, (appErr, err) ->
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
            appError = appErr,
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
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

class ReportsViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _window = MutableStateFlow(ReportWindow.LAST_7_DAYS)
    private val _summary = MutableStateFlow<PharmacyReportSummary?>(null)
    private val _isLoading = MutableStateFlow(true)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    val uiState: StateFlow<ReportsUiState> = combine(
        container.currentSession,
        _window,
        _summary,
        _isLoading,
        combine(_appError, _error) { appErr, err -> appErr to err },
    ) { session, win, sum, loading, (appErr, err) ->
        val role = session?.role
        val canView = role != null && Permissions.allows(role, Permission.VIEW_REPORTS)
        ReportsUiState(
            isLoading = loading,
            canView = canView,
            window = win,
            summary = sum,
            appError = appErr,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ReportsUiState(isLoading = true),
    )

    init {
        viewModelScope.launch {
            container.currentSession
                .distinctUntilChanged { a, b ->
                    a?.userId == b?.userId && a?.role == b?.role && a?.pharmacyId == b?.pharmacyId
                }
                .collect {
                    refreshInternal()
                }
        }
    }

    fun selectWindow(window: ReportWindow) {
        _window.value = window
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            refreshInternal()
        }
    }

    private suspend fun refreshInternal() {
        val pid = resolvedPharmacyId()
        val session = container.currentSession.value
        val role = session?.role
        if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.VIEW_REPORTS)) {
            _summary.value = null
            _appError.value = null
            _error.value = null
            _isLoading.value = false
            return
        }
        _isLoading.value = true
        _appError.value = null
        _error.value = null
        val viewer = container.viewerContextOrNull()
            ?: ViewerContext(
                userId = session.userId,
                role = role,
                pharmacyId = pid,
                isPlatformAdmin = session.isPlatformAdmin,
            )
        when (val res = container.analyticsRepository.computeReport(pid, _window.value, viewer)) {
            is Outcome.Success -> _summary.value = res.value
            is Outcome.Failure -> {
                _appError.value = res.error
                _error.value = res.error.message
            }
        }
        _isLoading.value = false
    }
}

@Immutable
data class ExportDataUiState(
    val isLoading: Boolean = false,
    val canExport: Boolean = false,
    val previewTitle: String? = null,
    val csvContent: String? = null,
    val savedFileName: String? = null,
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

class ExportDataViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _previewTitle = MutableStateFlow<String?>(null)
    private val _csvContent = MutableStateFlow<String?>(null)
    private val _savedFileName = MutableStateFlow<String?>(null)
    private val _isLoading = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _error = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    val uiState: StateFlow<ExportDataUiState> = combine(
        combine(
            container.currentSession,
            _previewTitle,
            _csvContent,
        ) { session, title, csv -> Triple(session, title, csv) },
        combine(
            _savedFileName,
            _isLoading,
            combine(_appError, _error) { appErr, err -> appErr to err },
        ) { savedName, loading, errPair -> Triple(savedName, loading, errPair) },
    ) { (session, title, csv), (savedName, loading, errPair) ->
        val role = session?.role
        val canExport = role != null && Permissions.allows(role, Permission.EXPORT_DATA)
        ExportDataUiState(
            isLoading = loading,
            canExport = canExport,
            previewTitle = title,
            csvContent = csv,
            savedFileName = savedName,
            appError = errPair.first,
            errorMessage = errPair.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ExportDataUiState(),
    )

    fun exportOrders() {
        runExport("orders.csv") { pid, viewer ->
            container.analyticsRepository.exportOrdersCsv(pid, viewer)
        }
    }

    fun exportProducts() {
        runExport("products.csv") { pid, viewer ->
            container.analyticsRepository.exportProductsCsv(pid, viewer)
        }
    }

    fun saveCsvToFile() {
        val csv = _csvContent.value ?: return
        val suggestedName = _previewTitle.value ?: "export.csv"
        viewModelScope.launch {
            _isLoading.value = true
            _appError.value = null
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
                    _appError.value = res.error
                    _error.value = res.error.message
                }
            }
            _isLoading.value = false
        }
    }

    private fun runExport(title: String, block: suspend (String, ViewerContext) -> Outcome<String>) {
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            _appError.value = null
            _error.value = null
            _savedFileName.value = null
            val viewer = container.viewerContextOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "owner",
                    role = container.currentSession.value?.role ?: StaffRole.OWNER,
                    pharmacyId = pid,
                )
            when (val res = block(pid, viewer)) {
                is Outcome.Success -> {
                    _previewTitle.value = title
                    _csvContent.value = res.value
                }
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _error.value = res.error.message
                }
            }
            _isLoading.value = false
        }
    }
}
