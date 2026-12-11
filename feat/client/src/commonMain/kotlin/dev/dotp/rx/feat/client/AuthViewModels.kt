package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.common.Sha256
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
    INVALID_PHONE,
    INVALID_OTP,
    BACKEND_ERROR,
}

@Immutable
data class SignInUiState(
    val phoneInput: String = "",
    val normalizedPhone: String? = null,
    val otpInput: String = "",
    val otpSent: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val isLoading: Boolean = false,
    val error: SignInError? = null,
    val errorDetail: String? = null,
) {
    val canRequestOtp: Boolean
        get() = !isLoading && PhoneValidator.normalizeEgyptianMobile(phoneInput) != null &&
            (!otpSent || resendCooldownSeconds == 0)

    val canVerifyOtp: Boolean
        get() = !isLoading && otpSent && otpInput.trim().length == 6
}

sealed interface SignInEvent {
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

    private var cooldownJob: Job? = null

    fun onPhoneChanged(value: String) {
        _uiState.update {
            it.copy(
                phoneInput = value,
                error = null,
                errorDetail = null,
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
            )
        }
    }

    fun fillDemoCustomerPhone() {
        onPhoneChanged(DEMO_CUSTOMER_PHONE)
    }

    fun editPhone() {
        cooldownJob?.cancel()
        _uiState.update {
            it.copy(
                otpSent = false,
                otpInput = "",
                resendCooldownSeconds = 0,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun requestOtp() {
        val normalized = PhoneValidator.normalizeEgyptianMobile(_uiState.value.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = SignInError.INVALID_PHONE, errorDetail = null) }
            return
        }
        if (_uiState.value.otpSent && _uiState.value.resendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null) }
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
            _uiState.update { it.copy(error = SignInError.INVALID_PHONE) }
            return
        }
        val code = state.otpInput.trim()
        if (code != DEMO_FIXED_OTP) {
            _uiState.update { it.copy(error = SignInError.INVALID_OTP, errorDetail = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null) }
            when (val authOutcome = container.authRepository.verifyOtp(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = SignInError.BACKEND_ERROR,
                            errorDetail = authOutcome.error.message,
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
                            )
                        }
                        return@launch
                    }
                    val customer = (customerOutcome as Outcome.Success).value
                    val grantedTypes = container.consentRepository
                        .observeConsentsForCustomer(container.pharmacyId, customer.id)
                        .first()
                        .filter { it.deletedAt == null }
                        .groupBy { it.consentType }
                        .mapNotNull { (type, records) ->
                            val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
                            if (latest != null && latest.granted && latest.revokedAt == null) type else null
                        }
                        .toSet()

                    cooldownJob?.cancel()
                    _uiState.update { it.copy(isLoading = false) }
                    val hasAllRequiredConsents = ConsentType.entries.all { it in grantedTypes }
                    _events.send(
                        if (hasAllRequiredConsents) SignInEvent.NavigateToHome else SignInEvent.NavigateToConsent,
                    )
                }
            }
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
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
        const val RESEND_COOLDOWN_SECONDS: Int = 60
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
            val session = container.authRepository.session.first()
            val customer = container.activeCustomer.value ?: session?.let { s ->
                container.customerRepository.observeCustomers(container.pharmacyId).first().firstOrNull {
                    it.id == s.userId || it.authUserId == s.userId
                }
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

            _uiState.update { it.copy(isSubmitting = false) }
            _events.send(ConsentEvent.ConsentRecorded)
        }
    }
}
