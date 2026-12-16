package dev.dotp.rx.feat.admin

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.EmailValidator
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.common.SearchText
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.design.GoogleSignInToken
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.PharmacySettingsBounds
import dev.dotp.rx.core.model.PlatformMetrics
import dev.dotp.rx.core.model.PlatformMetricsSummary
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.days

@Immutable
data class AdminSignInUiState(
    val emailInput: String = "",
    val normalizedEmail: String? = null,
    val emailOtpInput: String = "",
    val emailOtpSent: Boolean = false,
    val emailResendCooldownSeconds: Int = 0,
    val phoneInput: String = "",
    val otpInput: String = "",
    val otpSent: Boolean = false,
    val isSubmitting: Boolean = false,
    val isNonAdminRejected: Boolean = false,
    val errorMessage: String? = null,
    val appError: AppError? = null,
) {
    val canSendEmailCode: Boolean
        get() = !isSubmitting && EmailValidator.normalize(emailInput) != null &&
            (!emailOtpSent || emailResendCooldownSeconds == 0)

    val canVerifyEmailCode: Boolean
        get() = !isSubmitting && emailOtpSent && emailOtpInput.trim().length == AuthConstants.EMAIL_OTP_LENGTH
}

sealed interface AdminSignInEvent {
    data object SignedIn : AdminSignInEvent
}

class AdminSignInViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminSignInUiState())
    val uiState: StateFlow<AdminSignInUiState> = _uiState.asStateFlow()

    private val _events = Channel<AdminSignInEvent>(Channel.BUFFERED)
    val events: Flow<AdminSignInEvent> = _events.receiveAsFlow()

    private var emailCooldownJob: Job? = null

    fun onEmailChanged(value: String) {
        _uiState.update {
            it.copy(emailInput = value, errorMessage = null, appError = null, isNonAdminRejected = false)
        }
    }

    fun onEmailOtpChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(AuthConstants.EMAIL_OTP_LENGTH)
        _uiState.update {
            it.copy(emailOtpInput = filtered, errorMessage = null, appError = null, isNonAdminRejected = false)
        }
    }

    fun fillDemoAdminEmail() {
        _uiState.update {
            it.copy(
                emailInput = PLATFORM_ADMIN_EMAIL,
                emailOtpInput = "",
                emailOtpSent = false,
                emailResendCooldownSeconds = 0,
                errorMessage = null,
                appError = null,
                isNonAdminRejected = false,
            )
        }
    }

    fun editEmail() {
        emailCooldownJob?.cancel()
        _uiState.update {
            it.copy(
                emailOtpSent = false,
                emailOtpInput = "",
                emailResendCooldownSeconds = 0,
                errorMessage = null,
                appError = null,
                isNonAdminRejected = false,
            )
        }
    }

    fun sendEmailCode() {
        val normalized = EmailValidator.normalize(_uiState.value.emailInput)
        if (normalized == null) {
            _uiState.update {
                it.copy(errorMessage = "Enter a valid email address.", appError = null, isNonAdminRejected = false)
            }
            return
        }
        if (_uiState.value.emailOtpSent && _uiState.value.emailResendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, appError = null, isNonAdminRejected = false) }
            when (val res = container.authRepository.sendEmailCode(normalized)) {
                is Outcome.Success -> {
                    _uiState.update {
                        it.copy(
                            normalizedEmail = normalized,
                            emailOtpSent = true,
                            emailResendCooldownSeconds = AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS,
                            isSubmitting = false,
                        )
                    }
                    startEmailCooldown()
                }
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = res.error.message,
                            appError = res.error,
                        )
                    }
                }
            }
        }
    }

    fun verifyEmailCode() {
        val current = _uiState.value
        val normalized = current.normalizedEmail ?: EmailValidator.normalize(current.emailInput)
        if (normalized == null) {
            _uiState.update { it.copy(errorMessage = "Enter a valid email address.", appError = null) }
            return
        }
        val code = Fmt.toAsciiDigits(current.emailOtpInput.trim())
        if (code.length != AuthConstants.EMAIL_OTP_LENGTH || !code.all { it.isDigit() }) {
            _uiState.update { it.copy(errorMessage = "Enter the 6-digit verification code.", appError = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, appError = null, isNonAdminRejected = false) }
            when (val res = container.authRepository.verifyEmailCode(normalized, code)) {
                is Outcome.Success -> {
                    if (!res.value.isPlatformAdmin) {
                        container.authRepository.signOut()
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isNonAdminRejected = true,
                            )
                        }
                    } else {
                        emailCooldownJob?.cancel()
                        container.refreshData()
                        _uiState.update { it.copy(isSubmitting = false) }
                        _events.send(AdminSignInEvent.SignedIn)
                    }
                }
                is Outcome.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.error.message, appError = res.error)
                }
            }
        }
    }

    fun signInWithGoogle(result: Outcome<GoogleSignInToken?>) {
        when (result) {
            is Outcome.Failure -> {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = result.error.message,
                        appError = result.error,
                        isNonAdminRejected = false,
                    )
                }
            }
            is Outcome.Success -> {
                val token = result.value
                if (token == null) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = "Google Sign-In did not complete. Please try again.",
                            appError = null,
                            isNonAdminRejected = false,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(isSubmitting = true, errorMessage = null, appError = null, isNonAdminRejected = false)
                    }
                    when (val res = container.authRepository.signInWithGoogle(token.idToken, token.rawNonce)) {
                        is Outcome.Success -> {
                            if (!res.value.isPlatformAdmin) {
                                container.authRepository.signOut()
                                _uiState.update {
                                    it.copy(
                                        isSubmitting = false,
                                        isNonAdminRejected = true,
                                    )
                                }
                            } else {
                                emailCooldownJob?.cancel()
                                container.refreshData()
                                _uiState.update { it.copy(isSubmitting = false) }
                                _events.send(AdminSignInEvent.SignedIn)
                            }
                        }
                        is Outcome.Failure -> _uiState.update {
                            it.copy(isSubmitting = false, errorMessage = res.error.message, appError = res.error)
                        }
                    }
                }
            }
        }
    }

    private fun startEmailCooldown() {
        emailCooldownJob?.cancel()
        emailCooldownJob = viewModelScope.launch {
            while (_uiState.value.emailResendCooldownSeconds > 0) {
                delay(1_000L)
                _uiState.update {
                    val next = (it.emailResendCooldownSeconds - 1).coerceAtLeast(0)
                    it.copy(emailResendCooldownSeconds = next)
                }
            }
        }
    }

    fun onPhoneChanged(value: String) {
        _uiState.update { it.copy(phoneInput = value, errorMessage = null, appError = null, isNonAdminRejected = false) }
    }

    fun onOtpChanged(value: String) {
        _uiState.update { it.copy(otpInput = value, errorMessage = null, appError = null, isNonAdminRejected = false) }
    }

    fun fillDemoAdminPhone() {
        _uiState.update {
            it.copy(
                phoneInput = PLATFORM_ADMIN_PHONE,
                otpInput = DEMO_OTP,
                otpSent = false,
                errorMessage = null,
                appError = null,
                isNonAdminRejected = false,
            )
        }
    }

    fun sendOtp() {
        val normalized = PhoneValidator.normalizeEgyptianMobile(_uiState.value.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(errorMessage = "Enter a valid Egyptian mobile number (+20...).", appError = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, appError = null, isNonAdminRejected = false) }
            when (val res = container.authRepository.requestOtp(normalized)) {
                is Outcome.Success -> _uiState.update {
                    it.copy(phoneInput = normalized, otpSent = true, isSubmitting = false)
                }
                is Outcome.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.error.message, appError = res.error)
                }
            }
        }
    }

    fun verifyOtp() {
        val current = _uiState.value
        val normalized = PhoneValidator.normalizeEgyptianMobile(current.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(errorMessage = "Enter a valid Egyptian mobile number.", appError = null) }
            return
        }
        val code = Fmt.toAsciiDigits(current.otpInput.trim())
        if (code.length < 4) {
            _uiState.update { it.copy(errorMessage = "Enter the 6-digit OTP code.", appError = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null, appError = null, isNonAdminRejected = false) }
            when (val res = container.authRepository.verifyOtp(normalized, code)) {
                is Outcome.Success -> {
                    if (!res.value.isPlatformAdmin) {
                        container.authRepository.signOut()
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isNonAdminRejected = true,
                            )
                        }
                    } else {
                        emailCooldownJob?.cancel()
                        container.refreshData()
                        _uiState.update { it.copy(isSubmitting = false) }
                        _events.send(AdminSignInEvent.SignedIn)
                    }
                }
                is Outcome.Failure -> _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = res.error.message, appError = res.error)
                }
            }
        }
    }

    companion object {
        const val PLATFORM_ADMIN_PHONE: String = DemoSeed.PLATFORM_ADMIN_PHONE
        const val PLATFORM_ADMIN_EMAIL: String = DemoSeed.PLATFORM_ADMIN_EMAIL
        const val DEMO_OTP: String = "123456"
    }
}

@Immutable
data class AdminDashboardUiState(
    val isLoading: Boolean = true,
    val metrics: PlatformMetricsSummary = PlatformMetricsSummary(
        totalPharmacies = 0,
        pharmacyCountsByEffectiveStatus = SubscriptionStatus.entries.associateWith { 0 },
        totalOrders = 0,
        ordersLast24h = 0,
        ordersLast7d = 0,
        pendingOrders = 0,
        confirmedDeliveredOrdersCount = 0,
        confirmedDeliveredSalesPiastres = 0L,
        perPharmacyRows = emptyList(),
    ),
    val userSettings: UserSettings = UserSettings(),
) {
    val totalPharmacies: Int get() = metrics.totalPharmacies
    val activeSubscriptions: Int get() = metrics.pharmacyCountsByEffectiveStatus[SubscriptionStatus.ACTIVE] ?: 0
    val totalOrders: Int get() = metrics.totalOrders
    val pendingOrders: Int get() = metrics.pendingOrders
}

sealed interface AdminDashboardEvent {
    data object SignedOut : AdminDashboardEvent
}

class AdminDashboardViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _events = Channel<AdminDashboardEvent>(Channel.BUFFERED)
    val events: Flow<AdminDashboardEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<AdminDashboardUiState> = combine(
        container.platformRepository.observeAllPharmacies(),
        container.platformRepository.observeAllSubscriptions(),
        container.platformRepository.observeOrdersAcrossPharmacies(),
        container.userSettingsStore.settings,
    ) { pharmacies, subs, orders, settings ->
        val summary = PlatformMetrics.compute(
            pharmacies = pharmacies,
            subscriptions = subs,
            orders = orders,
            now = container.timeProvider.now(),
        )
        AdminDashboardUiState(
            isLoading = false,
            metrics = summary,
            userSettings = settings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AdminDashboardUiState(isLoading = true),
    )

    fun setThemeMode(mode: ThemeModePreference) {
        viewModelScope.launch { container.userSettingsStore.setThemeMode(mode) }
    }

    fun setFontPreference(font: FontPreference) {
        viewModelScope.launch { container.userSettingsStore.setFontPreference(font) }
    }

    fun signOut() {
        viewModelScope.launch {
            container.authRepository.signOut()
            _events.send(AdminDashboardEvent.SignedOut)
        }
    }
}

@Immutable
data class PharmacyRowItem(
    val pharmacy: Pharmacy,
    val subscription: Subscription?,
)

@Immutable
data class PharmaciesListUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val rows: List<PharmacyRowItem> = emptyList(),
)

class PharmaciesListViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")

    val uiState: StateFlow<PharmaciesListUiState> = combine(
        container.platformRepository.observeAllPharmacies(),
        container.platformRepository.observeAllSubscriptions(),
        _searchQuery,
    ) { pharmacies, subs, query ->
        val subByPharmacy = subs.associateBy { it.pharmacyId }
        val norm = SearchText.normalize(query)
        val filtered = if (norm.isEmpty()) {
            pharmacies
        } else {
            pharmacies.filter {
                SearchText.normalize(it.nameAr).contains(norm) ||
                    SearchText.normalize(it.nameEn).contains(norm) ||
                    SearchText.normalize(it.slug).contains(norm) ||
                    SearchText.normalize(it.phone).contains(norm)
            }
        }
        PharmaciesListUiState(
            isLoading = false,
            searchQuery = query,
            rows = filtered.map { PharmacyRowItem(it, subByPharmacy[it.id]) },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PharmaciesListUiState(isLoading = true),
    )

    fun onSearchQueryChanged(q: String) {
        _searchQuery.value = q
    }
}

@Immutable
data class CreatePharmacyUiState(
    val nameAr: String = "",
    val nameEn: String = "",
    val slug: String = "",
    val phone: String = "",
    val addressLine: String = "",
    val instaPayHandle: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val zoneNameAr: String = "المنطقة الرئيسية",
    val zoneNameEn: String = "Main Zone",
    val zoneFeeEgp: String = "20.00",
    val zoneEtaMinutes: String = "30",
    val plan: String = "starter-egp",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface CreatePharmacyEvent {
    data class Created(val pharmacyId: String) : CreatePharmacyEvent
}

class CreatePharmacyViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreatePharmacyUiState())
    val uiState: StateFlow<CreatePharmacyUiState> = _uiState.asStateFlow()

    private val _events = Channel<CreatePharmacyEvent>(Channel.BUFFERED)
    val events: Flow<CreatePharmacyEvent> = _events.receiveAsFlow()

    fun update(transform: (CreatePharmacyUiState) -> CreatePharmacyUiState) {
        _uiState.update { transform(it).copy(errorMessage = null) }
    }

    fun submit() {
        val current = _uiState.value
        val nameAr = current.nameAr.trim()
        val nameEn = current.nameEn.trim()
        val slug = current.slug.trim().lowercase().replace(" ", "-")
        val pharmacyPhone = current.phone.trim()
        val addressLine = current.addressLine.trim()
        val ownerName = current.ownerName.trim()
        val ownerPhone = PhoneValidator.normalizeEgyptianMobile(current.ownerPhone)
        val zoneAr = current.zoneNameAr.trim()
        val zoneEn = current.zoneNameEn.trim()
        val fee = parseAdminEgpToPiastres(current.zoneFeeEgp, allowZero = true)
        val eta = Fmt.toAsciiDigits(current.zoneEtaMinutes.trim()).toIntOrNull()
        val plan = current.plan.trim().ifEmpty { "starter-egp" }

        if (nameAr.isBlank() || nameEn.isBlank() || slug.isBlank() || pharmacyPhone.isBlank() || addressLine.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Pharmacy Arabic/English names, slug, phone, and address are required.") }
            return
        }
        if (ownerName.isBlank() || ownerPhone == null) {
            _uiState.update { it.copy(errorMessage = "Valid initial owner name and Egyptian mobile phone are required.") }
            return
        }
        if (zoneAr.isBlank() || zoneEn.isBlank() || fee == null || eta == null || eta <= 0) {
            _uiState.update { it.copy(errorMessage = "Valid default zone names, delivery fee, and positive ETA are required.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val now = container.timeProvider.now()
            val pharmacyId = container.generateId()
            val pharmacy = Pharmacy(
                id = pharmacyId,
                pharmacyId = pharmacyId,
                slug = slug,
                nameAr = nameAr,
                nameEn = nameEn,
                phone = pharmacyPhone,
                addressLine = addressLine,
                instaPayHandle = current.instaPayHandle.trim().ifEmpty { null },
                createdAt = now,
                updatedAt = now,
            )
            val owner = StaffUser(
                id = container.generateId(),
                pharmacyId = pharmacyId,
                fullName = ownerName,
                phone = ownerPhone,
                role = StaffRole.OWNER,
                isActive = true,
                createdAt = now,
                updatedAt = now,
            )
            val zone = DeliveryZone(
                id = container.generateId(),
                pharmacyId = pharmacyId,
                nameAr = zoneAr,
                nameEn = zoneEn,
                feePiastres = fee,
                minOrderPiastres = 0L,
                estimatedMinutes = eta,
                isActive = true,
                createdAt = now,
                updatedAt = now,
            )
            val subscription = Subscription(
                id = container.generateId(),
                pharmacyId = pharmacyId,
                plan = plan,
                pricePiastres = 50_000L,
                status = SubscriptionStatus.TRIAL,
                validUntil = now + 30.days,
                createdAt = now,
                updatedAt = now,
            )
            when (val res = container.platformRepository.createPharmacy(pharmacy, owner, zone, subscription)) {
                is Outcome.Failure -> _uiState.update { it.copy(isSaving = false, errorMessage = res.error.message) }
                is Outcome.Success -> {
                    _uiState.update { it.copy(isSaving = false) }
                    _events.send(CreatePharmacyEvent.Created(res.value.id))
                }
            }
        }
    }
}

@Immutable
data class PharmacyDetailUiState(
    val isLoading: Boolean = true,
    val slug: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val phone: String = "",
    val addressLine: String = "",
    val instaPayHandle: String = "",
    val acceptingOrders: Boolean = true,
    val closedMessageAr: String = "",
    val closedMessageEn: String = "",
    val answerTimeoutMinutes: String = "15",
    val confirmTimeoutMinutes: String = "30",
    val subscription: Subscription? = null,
    val isSaving: Boolean = false,
    val savedFeedback: Boolean = false,
    val errorMessage: String? = null,
)

class PharmacyDetailViewModel(
    private val pharmacyId: String,
    private val container: AdminContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmacyDetailUiState(isLoading = true))
    val uiState: StateFlow<PharmacyDetailUiState> = _uiState.asStateFlow()

    private var loadedPharmacy: Pharmacy? = null

    init {
        viewModelScope.launch {
            combine(
                container.pharmacyRepository.observePharmacy(pharmacyId),
                container.subscriptionRepository.observeSubscription(pharmacyId),
            ) { pharmacy, sub -> pharmacy to sub }
                .collect { (pharmacy, sub) ->
                    if (pharmacy != null && loadedPharmacy == null) {
                        loadedPharmacy = pharmacy
                        _uiState.value = PharmacyDetailUiState(
                            isLoading = false,
                            slug = pharmacy.slug,
                            nameAr = pharmacy.nameAr,
                            nameEn = pharmacy.nameEn,
                            phone = pharmacy.phone,
                            addressLine = pharmacy.addressLine,
                            instaPayHandle = pharmacy.instaPayHandle.orEmpty(),
                            acceptingOrders = pharmacy.acceptingOrders,
                            closedMessageAr = pharmacy.closedMessageAr.orEmpty(),
                            closedMessageEn = pharmacy.closedMessageEn.orEmpty(),
                            answerTimeoutMinutes = pharmacy.answerTimeoutMinutes.toString(),
                            confirmTimeoutMinutes = pharmacy.customerConfirmTimeoutMinutes.toString(),
                            subscription = sub,
                        )
                    } else {
                        _uiState.update { it.copy(isLoading = false, subscription = sub) }
                    }
                }
        }
    }

    fun update(transform: (PharmacyDetailUiState) -> PharmacyDetailUiState) {
        _uiState.update { transform(it).copy(savedFeedback = false, errorMessage = null) }
    }

    fun save() {
        val current = _uiState.value
        val base = loadedPharmacy ?: return
        val nameAr = current.nameAr.trim()
        val nameEn = current.nameEn.trim()
        val phone = current.phone.trim()
        val address = current.addressLine.trim()
        val answerMin = Fmt.toAsciiDigits(current.answerTimeoutMinutes.trim()).toIntOrNull()
        val confirmMin = Fmt.toAsciiDigits(current.confirmTimeoutMinutes.trim()).toIntOrNull()

        if (nameAr.isBlank() || nameEn.isBlank() || phone.isBlank() || address.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Name, phone, and address are required.") }
            return
        }
        if (answerMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(answerMin) ||
            confirmMin == null || !PharmacySettingsBounds.isValidTimeoutMinutes(confirmMin)
        ) {
            _uiState.update {
                it.copy(
                    errorMessage = "Timeouts must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES} minutes.",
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
                addressLine = address,
                instaPayHandle = current.instaPayHandle.trim().ifEmpty { null },
                acceptingOrders = current.acceptingOrders,
                closedMessageAr = current.closedMessageAr.trim().ifEmpty { null },
                closedMessageEn = current.closedMessageEn.trim().ifEmpty { null },
                answerTimeoutMinutes = answerMin,
                customerConfirmTimeoutMinutes = confirmMin,
            )
            when (val res = container.platformRepository.updatePharmacy(updated)) {
                is Outcome.Failure -> _uiState.update { it.copy(isSaving = false, errorMessage = res.error.message) }
                is Outcome.Success -> {
                    loadedPharmacy = res.value
                    _uiState.update { it.copy(isSaving = false, savedFeedback = true) }
                }
            }
        }
    }
}

@Immutable
data class SubscriptionEditorUiState(
    val isLoading: Boolean = true,
    val pharmacyName: String = "",
    val subscription: Subscription? = null,
    val plan: String = "",
    val status: SubscriptionStatus = SubscriptionStatus.TRIAL,
    val reason: String = "",
    val extendDaysInput: String = "0",
    val paymentAmountEgp: String = "500.00",
    val paymentReference: String = "",
    val paymentNotes: String = "",
    val isSaving: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
)

class SubscriptionEditorViewModel(
    private val pharmacyId: String,
    private val container: AdminContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionEditorUiState(isLoading = true))
    val uiState: StateFlow<SubscriptionEditorUiState> = _uiState.asStateFlow()

    private var loadedSub: Subscription? = null

    init {
        viewModelScope.launch {
            combine(
                container.pharmacyRepository.observePharmacy(pharmacyId),
                container.subscriptionRepository.observeSubscription(pharmacyId),
            ) { pharm, sub -> pharm to sub }
                .collect { (pharm, sub) ->
                    val label = pharm?.let { "${it.nameAr} • ${it.nameEn}" }.orEmpty()
                    if (sub != null && loadedSub == null) {
                        loadedSub = sub
                        _uiState.value = SubscriptionEditorUiState(
                            isLoading = false,
                            pharmacyName = label,
                            subscription = sub,
                            plan = sub.plan,
                            status = sub.status,
                        )
                    } else {
                        loadedSub = sub ?: loadedSub
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                pharmacyName = label,
                                subscription = sub,
                                status = sub?.status ?: it.status,
                            )
                        }
                    }
                }
        }
    }

    fun update(transform: (SubscriptionEditorUiState) -> SubscriptionEditorUiState) {
        _uiState.update { transform(it).copy(feedbackMessage = null, errorMessage = null) }
    }

    fun add30Days() {
        val current = Fmt.toAsciiDigits(_uiState.value.extendDaysInput.trim()).toIntOrNull() ?: 0
        _uiState.update { it.copy(extendDaysInput = (current + 30).toString(), feedbackMessage = null, errorMessage = null) }
    }

    fun saveSubscription() {
        val current = _uiState.value
        val base = loadedSub ?: return
        val plan = current.plan.trim().ifEmpty { base.plan }
        val extendDays = Fmt.toAsciiDigits(current.extendDaysInput.trim()).toIntOrNull() ?: 0
        val newValidUntil = base.validUntil + extendDays.days

        val viewer = container.adminViewerOrNull() ?: ViewerContext(
            userId = container.currentSession.value?.userId ?: "anonymous",
            role = container.currentSession.value?.role,
            pharmacyId = container.currentSession.value?.pharmacyId,
            isPlatformAdmin = false,
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, feedbackMessage = null) }
            val updated = base.copy(
                plan = plan,
                status = current.status,
                validUntil = newValidUntil,
            )
            when (
                val res = container.platformRepository.setSubscription(
                    pharmacyId = pharmacyId,
                    subscription = updated,
                    viewer = viewer,
                    reason = current.reason.trim().ifEmpty { null },
                )
            ) {
                is Outcome.Failure -> _uiState.update { it.copy(isSaving = false, errorMessage = res.error.message) }
                is Outcome.Success -> {
                    loadedSub = res.value
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            subscription = res.value,
                            reason = "",
                            extendDaysInput = "0",
                            feedbackMessage = "Subscription saved.",
                        )
                    }
                }
            }
        }
    }

    fun recordManualPayment() {
        val current = _uiState.value
        val amount = parseAdminEgpToPiastres(current.paymentAmountEgp, allowZero = false)
        val ref = current.paymentReference.trim()
        if (amount == null || amount <= 0L) {
            _uiState.update { it.copy(errorMessage = "Enter a valid positive payment amount in EGP.") }
            return
        }
        if (ref.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Transfer or receipt reference is required.") }
            return
        }

        val viewer = container.adminViewerOrNull() ?: ViewerContext(
            userId = container.currentSession.value?.userId ?: "anonymous",
            role = container.currentSession.value?.role,
            pharmacyId = container.currentSession.value?.pharmacyId,
            isPlatformAdmin = false,
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, feedbackMessage = null) }
            when (
                val res = container.platformRepository.recordManualPayment(
                    pharmacyId = pharmacyId,
                    amountPiastres = amount,
                    reference = ref,
                    viewer = viewer,
                    notes = current.paymentNotes.trim().ifEmpty { null },
                )
            ) {
                is Outcome.Failure -> _uiState.update { it.copy(isSaving = false, errorMessage = res.error.message) }
                is Outcome.Success -> _uiState.update {
                    it.copy(
                        isSaving = false,
                        paymentReference = "",
                        paymentNotes = "",
                        feedbackMessage = "Manual payment recorded and subscription activated.",
                    )
                }
            }
        }
    }
}

@Immutable
data class AllOrdersRow(
    val order: Order,
    val pharmacy: Pharmacy?,
)

@Immutable
data class AllOrdersUiState(
    val isLoading: Boolean = true,
    val pharmacies: List<Pharmacy> = emptyList(),
    val selectedPharmacyId: String? = null,
    val selectedStatus: OrderStatus? = null,
    val orders: List<AllOrdersRow> = emptyList(),
)

class AllOrdersViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _selectedPharmacyId = MutableStateFlow<String?>(null)
    private val _selectedStatus = MutableStateFlow<OrderStatus?>(null)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            container.refreshData()
            _isRefreshing.value = false
        }
    }

    val uiState: StateFlow<AllOrdersUiState> = combine(
        container.platformRepository.observeAllPharmacies(),
        container.platformRepository.observeOrdersAcrossPharmacies(),
        _selectedPharmacyId,
        _selectedStatus,
    ) { pharmacies, orders, pharmacyFilter, statusFilter ->
        val pharmById = pharmacies.associateBy { it.id }
        val filtered = orders.filter { o ->
            (pharmacyFilter == null || o.pharmacyId == pharmacyFilter) &&
                (statusFilter == null || o.status == statusFilter)
        }
        AllOrdersUiState(
            isLoading = false,
            pharmacies = pharmacies,
            selectedPharmacyId = pharmacyFilter,
            selectedStatus = statusFilter,
            orders = filtered.map { AllOrdersRow(it, pharmById[it.pharmacyId]) },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AllOrdersUiState(isLoading = true),
    )

    fun selectPharmacy(pharmacyId: String?) {
        _selectedPharmacyId.value = pharmacyId
    }

    fun selectStatus(status: OrderStatus?) {
        _selectedStatus.value = status
    }
}

@Immutable
data class AdminOrderDetailUiState(
    val isLoading: Boolean = true,
    val order: Order? = null,
    val pharmacy: Pharmacy? = null,
    val items: List<OrderItem> = emptyList(),
    val prescriptions: List<Prescription> = emptyList(),
    val verifiedPrescriptionUrl: String? = null,
    val pendingRxIdForReason: String? = null,
    val rxReasonInput: String = "",
    val errorMessage: String? = null,
)

class AdminOrderDetailViewModel(
    private val pharmacyId: String,
    private val orderId: String,
    private val container: AdminContainer,
) : ViewModel() {

    private val _loaded = MutableStateFlow(false)
    private val _auditedOrder = MutableStateFlow<Order?>(null)
    private val _verifiedUrl = MutableStateFlow<String?>(null)
    private val _pendingRxId = MutableStateFlow<String?>(null)
    private val _reasonInput = MutableStateFlow("")
    private val _error = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val viewer = container.adminViewerOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "platform-admin",
                    role = null,
                    pharmacyId = null,
                    isPlatformAdmin = true,
                )
            when (val res = container.orderRepository.getOrder(pharmacyId, orderId, viewer)) {
                is Outcome.Success -> _auditedOrder.value = res.value
                is Outcome.Failure -> _error.value = res.error.message
            }
            _loaded.value = true
        }
    }

    val uiState: StateFlow<AdminOrderDetailUiState> = combine(
        _loaded,
        _auditedOrder,
        container.pharmacyRepository.observePharmacy(pharmacyId),
        container.orderRepository.observeOrderItems(pharmacyId, orderId),
        container.prescriptionRepository.observePrescriptionsForOrder(pharmacyId, orderId),
        _verifiedUrl,
        _pendingRxId,
        _reasonInput,
        _error,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        AdminOrderDetailUiState(
            isLoading = !(values[0] as Boolean),
            order = values[1] as Order?,
            pharmacy = values[2] as Pharmacy?,
            items = values[3] as List<OrderItem>,
            prescriptions = values[4] as List<Prescription>,
            verifiedPrescriptionUrl = values[5] as String?,
            pendingRxIdForReason = values[6] as String?,
            rxReasonInput = values[7] as String,
            errorMessage = values[8] as String?,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AdminOrderDetailUiState(isLoading = true),
    )

    fun promptViewPrescription(rxId: String) {
        _error.value = null
        _reasonInput.value = ""
        _pendingRxId.value = rxId
    }

    fun onRxReasonChanged(text: String) {
        _reasonInput.value = text
    }

    fun dismissRxPrompt() {
        _pendingRxId.value = null
        _reasonInput.value = ""
    }

    fun confirmViewPrescription() {
        val rxId = _pendingRxId.value ?: return
        val reason = _reasonInput.value.trim()
        viewModelScope.launch {
            val viewer = container.adminViewerOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "platform-admin",
                    role = null,
                    pharmacyId = null,
                    isPlatformAdmin = true,
                )
            when (val res = container.prescriptionRepository.getSignedUrl(pharmacyId, rxId, viewer, reason)) {
                is Outcome.Success -> {
                    _verifiedUrl.value = res.value
                    _pendingRxId.value = null
                    _error.value = null
                }
                is Outcome.Failure -> _error.value = res.error.message
            }
        }
    }
}

@Immutable
data class CrossCustomerRow(
    val customer: Customer,
    val pharmacy: Pharmacy?,
)

@Immutable
data class CrossCustomersUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val rows: List<CrossCustomerRow> = emptyList(),
    val inspectedCustomer: Customer? = null,
    val inspectedAddresses: List<Address> = emptyList(),
    val inspectedOrders: List<Order> = emptyList(),
    val errorMessage: String? = null,
)

class CrossCustomersViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _inspectedCustomer = MutableStateFlow<Customer?>(null)
    private val _inspectedAddresses = MutableStateFlow<List<Address>>(emptyList())
    private val _inspectedOrders = MutableStateFlow<List<Order>>(emptyList())
    private val _error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<CrossCustomersUiState> = combine(
        container.platformRepository.observeAllCustomers(),
        container.platformRepository.observeAllPharmacies(),
        _searchQuery,
        _inspectedCustomer,
        _inspectedAddresses,
        _inspectedOrders,
        _error,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val customers = values[0] as List<Customer>
        @Suppress("UNCHECKED_CAST")
        val pharmacies = values[1] as List<Pharmacy>
        val query = values[2] as String
        val inspected = values[3] as Customer?
        @Suppress("UNCHECKED_CAST")
        val addrs = values[4] as List<Address>
        @Suppress("UNCHECKED_CAST")
        val orders = values[5] as List<Order>
        val err = values[6] as String?

        val pharmMap = pharmacies.associateBy { it.id }
        val norm = SearchText.normalize(query)
        val filtered = if (norm.isEmpty()) {
            customers
        } else {
            customers.filter {
                SearchText.normalize(it.fullName).contains(norm) ||
                    SearchText.normalize(it.phone).contains(norm)
            }
        }
        CrossCustomersUiState(
            isLoading = false,
            searchQuery = query,
            rows = filtered.map { CrossCustomerRow(it, pharmMap[it.pharmacyId]) },
            inspectedCustomer = inspected,
            inspectedAddresses = addrs,
            inspectedOrders = orders,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CrossCustomersUiState(isLoading = true),
    )

    fun onSearchQueryChanged(q: String) {
        _searchQuery.value = q
    }

    fun inspectCustomer(customerId: String) {
        viewModelScope.launch {
            val viewer = container.adminViewerOrNull()
                ?: ViewerContext(
                    userId = container.currentSession.value?.userId ?: "platform-admin",
                    role = null,
                    pharmacyId = null,
                    isPlatformAdmin = true,
                )
            when (val res = container.platformRepository.getCustomerAcrossPharmacies(customerId, viewer)) {
                is Outcome.Success -> {
                    val cust = res.value
                    _inspectedCustomer.value = cust
                    _inspectedAddresses.value = container.addressRepository
                        .observeAddressesForCustomer(cust.pharmacyId, cust.id)
                        .first()
                    _inspectedOrders.value = container.orderRepository
                        .observeOrdersForCustomer(cust.pharmacyId, cust.id)
                        .first()
                        .sortedByDescending { it.createdAt }
                    _error.value = null
                }
                is Outcome.Failure -> _error.value = res.error.message
            }
        }
    }

    fun closeInspection() {
        _inspectedCustomer.value = null
    }
}

@Immutable
data class PlatformAuditUiState(
    val isLoading: Boolean = true,
    val pharmacies: List<Pharmacy> = emptyList(),
    val selectedPharmacyId: String? = null,
    val selectedAction: AuditAction? = null,
    val entries: List<AuditEntry> = emptyList(),
)

class PlatformAuditViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _selectedPharmacyId = MutableStateFlow<String?>(null)
    private val _selectedAction = MutableStateFlow<AuditAction?>(null)

    val uiState: StateFlow<PlatformAuditUiState> = combine(
        container.platformRepository.observePlatformAudit(),
        container.platformRepository.observeAllPharmacies(),
        _selectedPharmacyId,
        _selectedAction,
    ) { entries, pharmacies, pharmId, action ->
        val filtered = entries.filter { e ->
            (pharmId == null || e.pharmacyId == pharmId) &&
                (action == null || e.action == action)
        }
        PlatformAuditUiState(
            isLoading = false,
            pharmacies = pharmacies,
            selectedPharmacyId = pharmId,
            selectedAction = action,
            entries = filtered,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PlatformAuditUiState(isLoading = true),
    )

    fun selectPharmacy(pharmacyId: String?) {
        _selectedPharmacyId.value = pharmacyId
    }

    fun selectAction(action: AuditAction?) {
        _selectedAction.value = action
    }
}

@Immutable
data class WhiteLabelHelperUiState(
    val pharmacies: List<Pharmacy> = emptyList(),
    val slug: String = "demo",
    val appNameAr: String = "Rx العميل",
    val appNameEn: String = "Rx Client",
    val primaryHex: String = "#576532",
) {
    val cleanSlug: String
        get() = slug.trim().lowercase().replace(Regex("[^a-z0-9-]"), "-").trim('-').ifEmpty { "demo" }

    val propertiesContent: String
        get() {
            val suffix = if (cleanSlug == "demo") "" else ".${cleanSlug.replace("-", "")}"
            return buildString {
                appendLine("# White-label brand configuration for $cleanSlug")
                appendLine("slug=$cleanSlug")
                appendLine("appNameAr=${appNameAr.trim().ifEmpty { "صيدليتي" }}")
                appendLine("appNameEn=${appNameEn.trim().ifEmpty { "My Pharmacy" }}")
                appendLine("applicationIdSuffix=$suffix")
                append("primaryHex=${primaryHex.trim().ifEmpty { "#576532" }}")
            }
        }

    val gradleCommand: String
        get() = "./gradlew :app:client:assembleDebug -PbrandSlug=$cleanSlug"
}

class WhiteLabelHelperViewModel(
    private val container: AdminContainer,
) : ViewModel() {

    private val _slug = MutableStateFlow("demo")
    private val _appNameAr = MutableStateFlow("Rx العميل")
    private val _appNameEn = MutableStateFlow("Rx Client")
    private val _primaryHex = MutableStateFlow("#576532")

    val uiState: StateFlow<WhiteLabelHelperUiState> = combine(
        container.platformRepository.observeAllPharmacies(),
        _slug,
        _appNameAr,
        _appNameEn,
        _primaryHex,
    ) { pharmacies, slug, nameAr, nameEn, hex ->
        WhiteLabelHelperUiState(
            pharmacies = pharmacies,
            slug = slug,
            appNameAr = nameAr,
            appNameEn = nameEn,
            primaryHex = hex,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WhiteLabelHelperUiState(),
    )

    fun selectPharmacy(pharmacy: Pharmacy) {
        _slug.value = pharmacy.slug
        _appNameAr.value = pharmacy.nameAr
        _appNameEn.value = pharmacy.nameEn
    }

    fun onSlugChanged(value: String) {
        _slug.value = value
    }

    fun onAppNameArChanged(value: String) {
        _appNameAr.value = value
    }

    fun onAppNameEnChanged(value: String) {
        _appNameEn.value = value
    }

    fun onPrimaryHexChanged(value: String) {
        _primaryHex.value = value
    }
}
