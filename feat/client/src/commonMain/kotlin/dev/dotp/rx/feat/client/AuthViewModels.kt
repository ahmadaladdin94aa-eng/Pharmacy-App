package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.EmailValidator
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.common.Sha256
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.design.GoogleSignInToken
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.ConsentType
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SignInError {
    INVALID_EMAIL,
    INVALID_EMAIL_CODE,
    INVALID_PHONE,
    INVALID_OTP,
    GOOGLE_FAILED,
    BACKEND_ERROR,
}

@Immutable
data class SignInUiState(
    val emailInput: String = "",
    val normalizedEmail: String? = null,
    val emailOtpInput: String = "",
    val emailOtpSent: Boolean = false,
    val emailResendCooldownSeconds: Int = 0,
    val phoneInput: String = "",
    val normalizedPhone: String? = null,
    val otpInput: String = "",
    val otpSent: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val isLoading: Boolean = false,
    val error: SignInError? = null,
    val errorDetail: String? = null,
    val appError: AppError? = null,
) {
    val canSendEmailCode: Boolean
        get() = !isLoading && EmailValidator.normalize(emailInput) != null &&
            (!emailOtpSent || emailResendCooldownSeconds == 0)

    val canVerifyEmailCode: Boolean
        get() = !isLoading && emailOtpSent && emailOtpInput.trim().length == AuthConstants.EMAIL_OTP_LENGTH

    val canRequestOtp: Boolean
        get() = !isLoading && PhoneValidator.normalizeEgyptianMobile(phoneInput) != null &&
            (!otpSent || resendCooldownSeconds == 0)

    val canVerifyOtp: Boolean
        get() = !isLoading && otpSent && otpInput.trim().length == 6
}

sealed interface SignInEvent {
    data object NavigateToOnboarding : SignInEvent
    data object NavigateToConsent : SignInEvent
    data object NavigateToHome : SignInEvent
}

class SignInViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SignInUiState())
    val uiState: StateFlow<SignInUiState> = _uiState.asStateFlow()

    private val _events = Channel<SignInEvent>(Channel.BUFFERED)
    val events: Flow<SignInEvent> = _events.receiveAsFlow()

    private var phoneCooldownJob: Job? = null
    private var emailCooldownJob: Job? = null

    fun onEmailChanged(value: String) {
        _uiState.update {
            it.copy(
                emailInput = value,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun onEmailOtpChanged(value: String) {
        val filtered = value.filter { ch -> ch.isDigit() }.take(AuthConstants.EMAIL_OTP_LENGTH)
        _uiState.update {
            it.copy(
                emailOtpInput = filtered,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun fillDemoEmail() {
        onEmailChanged(DemoSeed.DEMO_CUSTOMER_EMAIL)
    }

    fun editEmail() {
        emailCooldownJob?.cancel()
        _uiState.update {
            it.copy(
                emailOtpSent = false,
                emailOtpInput = "",
                emailResendCooldownSeconds = 0,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun sendEmailCode() {
        val normalized = EmailValidator.normalize(_uiState.value.emailInput)
        if (normalized == null) {
            _uiState.update {
                it.copy(error = SignInError.INVALID_EMAIL, errorDetail = null, appError = null)
            }
            return
        }
        if (_uiState.value.emailOtpSent && _uiState.value.emailResendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null, appError = null) }
            when (val res = container.authRepository.sendEmailCode(normalized)) {
                is Outcome.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            normalizedEmail = normalized,
                            emailOtpSent = true,
                            emailResendCooldownSeconds = AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS,
                        )
                    }
                    startEmailResendCooldown()
                }
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = SignInError.BACKEND_ERROR,
                            errorDetail = res.error.message,
                            appError = res.error,
                        )
                    }
                }
            }
        }
    }

    fun verifyEmailCode() {
        val state = _uiState.value
        val normalized = state.normalizedEmail ?: EmailValidator.normalize(state.emailInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = SignInError.INVALID_EMAIL, errorDetail = null, appError = null) }
            return
        }
        val code = state.emailOtpInput.trim()
        if (code.length != AuthConstants.EMAIL_OTP_LENGTH || !code.all { it.isDigit() }) {
            _uiState.update { it.copy(error = SignInError.INVALID_EMAIL_CODE, errorDetail = null, appError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null, appError = null) }
            when (val authOutcome = container.authRepository.verifyEmailCode(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = SignInError.BACKEND_ERROR,
                            errorDetail = authOutcome.error.message,
                            appError = authOutcome.error,
                        )
                    }
                }
                is Outcome.Success -> {
                    container.refreshData()
                    when (val customerOutcome = container.loadCustomerForSession()) {
                        is Outcome.Failure -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    error = SignInError.BACKEND_ERROR,
                                    errorDetail = customerOutcome.error.message,
                                    appError = customerOutcome.error,
                                )
                            }
                        }
                        is Outcome.Success -> {
                            val customer = customerOutcome.value
                            if (customer != null) {
                                container.setActiveCustomer(customer)
                            }
                            emailCooldownJob?.cancel()
                            phoneCooldownJob?.cancel()
                            if (customer == null || customer.phone.isBlank()) {
                                _uiState.update { it.copy(isLoading = false) }
                                _events.send(SignInEvent.NavigateToOnboarding)
                            } else {
                                val hasAllRequiredConsents = checkAllConsentsGranted(container.pharmacyId, customer.id)
                                _uiState.update { it.copy(isLoading = false) }
                                _events.send(
                                    if (hasAllRequiredConsents) SignInEvent.NavigateToHome else SignInEvent.NavigateToConsent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun signInWithGoogle(result: Outcome<GoogleSignInToken?>) {
        when (result) {
            is Outcome.Failure -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = SignInError.BACKEND_ERROR,
                        errorDetail = result.error.message,
                        appError = result.error,
                    )
                }
            }
            is Outcome.Success -> {
                val token = result.value
                if (token == null) {
                    _uiState.update {
                        it.copy(isLoading = false, error = SignInError.GOOGLE_FAILED, errorDetail = null, appError = null)
                    }
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null, appError = null) }
                    when (val authOutcome = container.authRepository.signInWithGoogle(token.idToken, token.rawNonce)) {
                        is Outcome.Failure -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    error = SignInError.BACKEND_ERROR,
                                    errorDetail = authOutcome.error.message,
                                    appError = authOutcome.error,
                                )
                            }
                        }
                        is Outcome.Success -> {
                            container.refreshData()
                            when (val customerOutcome = container.loadCustomerForSession()) {
                                is Outcome.Failure -> {
                                    _uiState.update {
                                        it.copy(
                                            isLoading = false,
                                            error = SignInError.BACKEND_ERROR,
                                            errorDetail = customerOutcome.error.message,
                                            appError = customerOutcome.error,
                                        )
                                    }
                                }
                                is Outcome.Success -> {
                                    val customer = customerOutcome.value
                                    if (customer != null) {
                                        container.setActiveCustomer(customer)
                                    }
                                    emailCooldownJob?.cancel()
                                    phoneCooldownJob?.cancel()
                                    if (customer == null || customer.phone.isBlank()) {
                                        _uiState.update { it.copy(isLoading = false) }
                                        _events.send(SignInEvent.NavigateToOnboarding)
                                    } else {
                                        val hasAllRequiredConsents = checkAllConsentsGranted(container.pharmacyId, customer.id)
                                        _uiState.update { it.copy(isLoading = false) }
                                        _events.send(
                                            if (hasAllRequiredConsents) SignInEvent.NavigateToHome else SignInEvent.NavigateToConsent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun onPhoneChanged(value: String) {
        _uiState.update {
            it.copy(
                phoneInput = value,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun onOtpChanged(value: String) {
        val filtered = value.filter { ch -> ch.isDigit() }.take(6)
        _uiState.update {
            it.copy(
                otpInput = filtered,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun fillDemoCustomerPhone() {
        onPhoneChanged(DEMO_CUSTOMER_PHONE)
    }

    fun editPhone() {
        phoneCooldownJob?.cancel()
        _uiState.update {
            it.copy(
                otpSent = false,
                otpInput = "",
                resendCooldownSeconds = 0,
                error = null,
                errorDetail = null,
                appError = null,
            )
        }
    }

    fun requestOtp() {
        val normalized = PhoneValidator.normalizeEgyptianMobile(_uiState.value.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = SignInError.INVALID_PHONE, errorDetail = null, appError = null) }
            return
        }
        if (_uiState.value.otpSent && _uiState.value.resendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null, appError = null) }
            when (val res = container.authRepository.requestOtp(normalized)) {
                is Outcome.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            normalizedPhone = normalized,
                            otpSent = true,
                            resendCooldownSeconds = RESEND_COOLDOWN_SECONDS,
                        )
                    }
                    startResendCooldown()
                }
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = SignInError.BACKEND_ERROR,
                            errorDetail = res.error.message,
                            appError = res.error,
                        )
                    }
                }
            }
        }
    }

    fun verifyOtp() {
        val state = _uiState.value
        val normalized = state.normalizedPhone ?: PhoneValidator.normalizeEgyptianMobile(state.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = SignInError.INVALID_PHONE, appError = null) }
            return
        }
        val code = state.otpInput.trim()
        if (code != DEMO_FIXED_OTP) {
            _uiState.update { it.copy(error = SignInError.INVALID_OTP, errorDetail = null, appError = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null, appError = null) }
            when (val authOutcome = container.authRepository.verifyOtp(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = SignInError.BACKEND_ERROR,
                            errorDetail = authOutcome.error.message,
                            appError = authOutcome.error,
                        )
                    }
                }
                is Outcome.Success -> {
                    val customerOutcome = container.ensureCustomerForSession(normalized)
                    if (customerOutcome is Outcome.Failure) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = SignInError.BACKEND_ERROR,
                                errorDetail = customerOutcome.error.message,
                                appError = customerOutcome.error,
                            )
                        }
                        return@launch
                    }
                    val customer = (customerOutcome as Outcome.Success).value
                    container.setActiveCustomer(customer)
                    val hasAllRequiredConsents = checkAllConsentsGranted(container.pharmacyId, customer.id)

                    phoneCooldownJob?.cancel()
                    emailCooldownJob?.cancel()
                    _uiState.update { it.copy(isLoading = false) }
                    _events.send(
                        if (hasAllRequiredConsents) SignInEvent.NavigateToHome else SignInEvent.NavigateToConsent,
                    )
                }
            }
        }
    }

    private suspend fun checkAllConsentsGranted(pharmacyId: String, customerId: String): Boolean {
        if (pharmacyId.isBlank()) return false
        val grantedTypes = container.consentRepository
            .observeConsentsForCustomer(pharmacyId, customerId)
            .first()
            .filter { it.deletedAt == null }
            .groupBy { it.consentType }
            .mapNotNull { (type, records) ->
                val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
                if (latest != null && latest.granted && latest.revokedAt == null) type else null
            }
            .toSet()
        return ConsentType.entries.all { it in grantedTypes }
    }

    private fun startEmailResendCooldown() {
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

    private fun startResendCooldown() {
        phoneCooldownJob?.cancel()
        phoneCooldownJob = viewModelScope.launch {
            while (_uiState.value.resendCooldownSeconds > 0) {
                delay(1_000L)
                _uiState.update {
                    val next = (it.resendCooldownSeconds - 1).coerceAtLeast(0)
                    it.copy(resendCooldownSeconds = next)
                }
            }
        }
    }

    companion object {
        const val DEMO_FIXED_OTP: String = "123456"
        const val DEMO_CUSTOMER_PHONE: String = "+201000000099"
        const val RESEND_COOLDOWN_SECONDS: Int = AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS
    }
}

enum class CustomerOnboardingError {
    NAME_REQUIRED,
    INVALID_PHONE,
    BACKEND_ERROR,
}

@Immutable
data class CustomerOnboardingUiState(
    val fullNameInput: String = "",
    val phoneInput: String = "",
    val isSubmitting: Boolean = false,
    val error: CustomerOnboardingError? = null,
    val errorDetail: String? = null,
    val appError: AppError? = null,
    val profileLoadError: AppError? = null,
) {
    val canSubmit: Boolean
        get() = !isSubmitting &&
            fullNameInput.trim().isNotEmpty() &&
            PhoneValidator.normalizeEgyptianMobile(phoneInput) != null
}

sealed interface CustomerOnboardingEvent {
    data object NavigateToConsent : CustomerOnboardingEvent
    data object NavigateToHome : CustomerOnboardingEvent
    data object SignedOut : CustomerOnboardingEvent
}

class CustomerOnboardingViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CustomerOnboardingUiState(
            fullNameInput = container.activeCustomer.value?.fullName.orEmpty(),
            phoneInput = container.activeCustomer.value?.phone.orEmpty(),
        ),
    )
    val uiState: StateFlow<CustomerOnboardingUiState> = _uiState.asStateFlow()

    private val _events = Channel<CustomerOnboardingEvent>(Channel.BUFFERED)
    val events: Flow<CustomerOnboardingEvent> = _events.receiveAsFlow()

    init {
        loadExistingProfile()
    }

    fun loadExistingProfile() {
        viewModelScope.launch {
            _uiState.update { it.copy(profileLoadError = null) }
            when (val res = container.loadCustomerForSession()) {
                is Outcome.Failure -> {
                    _uiState.update { it.copy(profileLoadError = res.error) }
                }
                is Outcome.Success -> {
                    val existing = res.value
                    if (existing != null) {
                        container.setActiveCustomer(existing)
                        if (existing.phone.isNotBlank()) {
                            val pid = container.pharmacyId
                            val grantedTypes = if (pid.isNotBlank()) {
                                container.consentRepository
                                    .observeConsentsForCustomer(pid, existing.id)
                                    .first()
                                    .filter { it.deletedAt == null }
                                    .groupBy { it.consentType }
                                    .mapNotNull { (type, records) ->
                                        val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
                                        if (latest != null && latest.granted && latest.revokedAt == null) type else null
                                    }
                                    .toSet()
                            } else emptySet()
                            val hasAllConsents = ConsentType.entries.all { it in grantedTypes }
                            _events.send(
                                if (hasAllConsents) CustomerOnboardingEvent.NavigateToHome else CustomerOnboardingEvent.NavigateToConsent,
                            )
                        } else {
                            _uiState.update { state ->
                                state.copy(
                                    fullNameInput = state.fullNameInput.ifBlank { existing.fullName },
                                    phoneInput = state.phoneInput.ifBlank { existing.phone },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun onFullNameChanged(value: String) {
        _uiState.update {
            it.copy(fullNameInput = value, error = null, errorDetail = null, appError = null)
        }
    }

    fun onPhoneChanged(value: String) {
        _uiState.update {
            it.copy(phoneInput = value, error = null, errorDetail = null, appError = null)
        }
    }

    fun saveProfile() {
        val state = _uiState.value
        val cleanName = state.fullNameInput.trim()
        if (cleanName.isEmpty()) {
            _uiState.update {
                it.copy(error = CustomerOnboardingError.NAME_REQUIRED, errorDetail = null, appError = null)
            }
            return
        }
        val normalizedPhone = PhoneValidator.normalizeEgyptianMobile(state.phoneInput)
        if (normalizedPhone == null) {
            _uiState.update {
                it.copy(error = CustomerOnboardingError.INVALID_PHONE, errorDetail = null, appError = null)
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, errorDetail = null, appError = null) }
            when (val res = container.ensureCustomerForSession(normalizedPhone, cleanName)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = CustomerOnboardingError.BACKEND_ERROR,
                            errorDetail = res.error.message,
                            appError = res.error,
                        )
                    }
                }
                is Outcome.Success -> {
                    val customer = res.value
                    container.setActiveCustomer(customer)
                    val pid = container.pharmacyId
                    val grantedTypes = if (pid.isBlank()) {
                        emptySet()
                    } else {
                        container.consentRepository
                            .observeConsentsForCustomer(pid, customer.id)
                            .first()
                            .filter { it.deletedAt == null }
                            .groupBy { it.consentType }
                            .mapNotNull { (type, records) ->
                                val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
                                if (latest != null && latest.granted && latest.revokedAt == null) type else null
                            }
                            .toSet()
                    }
                    _uiState.update { it.copy(isSubmitting = false) }
                    val hasAllConsents = ConsentType.entries.all { it in grantedTypes }
                    _events.send(
                        if (hasAllConsents) {
                            CustomerOnboardingEvent.NavigateToHome
                        } else {
                            CustomerOnboardingEvent.NavigateToConsent
                        },
                    )
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.cartStore.clear()
            container.authRepository.signOut()
            _events.send(CustomerOnboardingEvent.SignedOut)
        }
    }
}

enum class ConsentError {
    MUST_ACCEPT_ALL,
    BACKEND_ERROR,
}

@Immutable
data class ConsentUiState(
    val termsAccepted: Boolean = false,
    val privacyAccepted: Boolean = false,
    val healthDataAccepted: Boolean = false,
    val readingType: ConsentType? = null,
    val policyVersion: String = POLICY_VERSION,
    val isSubmitting: Boolean = false,
    val error: ConsentError? = null,
    val errorDetail: String? = null,
) {
    val allAccepted: Boolean
        get() = termsAccepted && privacyAccepted && healthDataAccepted

    companion object {
        const val POLICY_VERSION: String = "0.1-template"
    }
}

sealed interface ConsentEvent {
    data object ConsentRecorded : ConsentEvent
}

class ConsentViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConsentUiState())
    val uiState: StateFlow<ConsentUiState> = _uiState.asStateFlow()

    private val _events = Channel<ConsentEvent>(Channel.BUFFERED)
    val events: Flow<ConsentEvent> = _events.receiveAsFlow()

    fun setAccepted(type: ConsentType, accepted: Boolean) {
        _uiState.update { state ->
            val updated = when (type) {
                ConsentType.TERMS -> state.copy(termsAccepted = accepted)
                ConsentType.PRIVACY -> state.copy(privacyAccepted = accepted)
                ConsentType.HEALTH_DATA -> state.copy(healthDataAccepted = accepted)
            }
            updated.copy(error = null, errorDetail = null)
        }
    }

    fun openPolicySheet(type: ConsentType) {
        _uiState.update { it.copy(readingType = type) }
    }

    fun closePolicySheet() {
        _uiState.update { it.copy(readingType = null) }
    }

    fun submitConsents(
        localeCode: String,
        policyTexts: Map<ConsentType, String>,
    ) {
        val state = _uiState.value
        if (!state.allAccepted) {
            _uiState.update { it.copy(error = ConsentError.MUST_ACCEPT_ALL) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, errorDetail = null) }
            val customer = container.activeCustomer.value ?: when (val loadRes = container.loadCustomerForSession()) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            error = ConsentError.BACKEND_ERROR,
                            errorDetail = loadRes.error.message,
                        )
                    }
                    return@launch
                }
                is Outcome.Success -> loadRes.value
            }
            if (customer == null) {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        error = ConsentError.BACKEND_ERROR,
                        errorDetail = "Customer profile not loaded",
                    )
                }
                return@launch
            }
            container.setActiveCustomer(customer)
            val now = container.timeProvider.now()
            val normalizedLocale = if (localeCode.startsWith("ar", ignoreCase = true)) "ar" else "en"

            for (type in ConsentType.entries) {
                val text = policyTexts[type].orEmpty()
                val consent = Consent(
                    id = container.generateId(),
                    pharmacyId = container.pharmacyId,
                    customerId = customer.id,
                    consentType = type,
                    policyVersion = state.policyVersion,
                    textHash = Sha256.hex(text),
                    locale = normalizedLocale,
                    granted = true,
                    grantedAt = now,
                    createdAt = now,
                    updatedAt = now,
                )
                when (val res = container.consentRepository.recordConsent(container.pharmacyId, consent)) {
                    is Outcome.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                error = ConsentError.BACKEND_ERROR,
                                errorDetail = res.error.message,
                            )
                        }
                        return@launch
                    }
                    is Outcome.Success -> Unit
                }
            }

            container.setActiveCustomer(customer)
            _uiState.update { it.copy(isSubmitting = false) }
            _events.send(ConsentEvent.ConsentRecorded)
        }
    }
}
