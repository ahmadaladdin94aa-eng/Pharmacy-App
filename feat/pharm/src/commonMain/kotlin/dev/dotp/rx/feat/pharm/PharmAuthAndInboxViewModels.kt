package dev.dotp.rx.feat.pharm

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.EmailValidator
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.data.OrderInboxSupport
import dev.dotp.rx.core.data.RealtimeConnectionState
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.design.GoogleSignInToken
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.StaffRole
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PharmSignInError {
    INVALID_EMAIL,
    INVALID_EMAIL_CODE,
    INVALID_PHONE,
    INVALID_OTP,
    NOT_REGISTERED_STAFF,
    BACKEND_ERROR,
}

@Immutable
data class PharmSignInUiState(
    val emailInput: String = "",
    val normalizedEmail: String? = null,
    val emailOtpInput: String = "",
    val emailOtpSent: Boolean = false,
    val emailResendCooldownSeconds: Int = 0,
    val phoneInput: String = "",
    val normalizedPhone: String? = null,
    val otpInput: String = "",
    val otpSent: Boolean = false,
    val isLoading: Boolean = false,
    val appError: AppError? = null,
    val error: PharmSignInError? = null,
    val errorDetail: String? = null,
) {
    val canSendEmailCode: Boolean
        get() = !isLoading && EmailValidator.normalize(emailInput) != null &&
            (!emailOtpSent || emailResendCooldownSeconds == 0)

    val canVerifyEmailCode: Boolean
        get() = !isLoading && emailOtpSent && emailOtpInput.trim().length == AuthConstants.EMAIL_OTP_LENGTH

    val canRequestOtp: Boolean
        get() = !isLoading && PhoneValidator.normalizeEgyptianMobile(phoneInput) != null

    val canVerifyOtp: Boolean
        get() = !isLoading && otpSent && otpInput.trim().length == 6
}

sealed interface PharmSignInEvent {
    data object SignedIn : PharmSignInEvent
    data object SignedInUnlinked : PharmSignInEvent
}

class PharmSignInViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmSignInUiState())
    val uiState: StateFlow<PharmSignInUiState> = _uiState.asStateFlow()

    private val _events = Channel<PharmSignInEvent>(Channel.BUFFERED)
    val events: Flow<PharmSignInEvent> = _events.receiveAsFlow()

    private var emailCooldownJob: Job? = null

    fun onEmailChanged(value: String) {
        _uiState.update {
            it.copy(
                emailInput = value,
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun onEmailOtpChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(AuthConstants.EMAIL_OTP_LENGTH)
        _uiState.update {
            it.copy(
                emailOtpInput = filtered,
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun fillDemoEmail(email: String) {
        onEmailChanged(email)
    }

    fun editEmail() {
        emailCooldownJob?.cancel()
        _uiState.update {
            it.copy(
                emailOtpSent = false,
                emailOtpInput = "",
                emailResendCooldownSeconds = 0,
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun sendEmailCode() {
        val normalized = EmailValidator.normalize(_uiState.value.emailInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_EMAIL, appError = null, errorDetail = null) }
            return
        }
        if (_uiState.value.emailOtpSent && _uiState.value.emailResendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, appError = null, error = null, errorDetail = null) }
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
                    startEmailCooldown()
                }
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            appError = res.error,
                            error = PharmSignInError.BACKEND_ERROR,
                            errorDetail = res.error.message,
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
            _uiState.update { it.copy(error = PharmSignInError.INVALID_EMAIL, appError = null, errorDetail = null) }
            return
        }
        val code = state.emailOtpInput.trim()
        if (code.length != AuthConstants.EMAIL_OTP_LENGTH || !code.all { it.isDigit() }) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_EMAIL_CODE, appError = null, errorDetail = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, appError = null, error = null, errorDetail = null) }
            when (val res = container.authRepository.verifyEmailCode(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            appError = res.error,
                            error = PharmSignInError.BACKEND_ERROR,
                            errorDetail = res.error.message,
                        )
                    }
                }
                is Outcome.Success -> handleAuthenticatedEmailOrGoogle(res.value)
            }
        }
    }

    fun signInWithGoogle(tokenOutcome: Outcome<GoogleSignInToken?>) {
        when (tokenOutcome) {
            is Outcome.Failure -> {
                _uiState.update {
                    it.copy(
                        appError = tokenOutcome.error,
                        error = PharmSignInError.BACKEND_ERROR,
                        errorDetail = tokenOutcome.error.message,
                    )
                }
            }
            is Outcome.Success -> {
                val token = tokenOutcome.value ?: return
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, appError = null, error = null, errorDetail = null) }
                    when (val res = container.authRepository.signInWithGoogle(token.idToken, token.rawNonce)) {
                        is Outcome.Failure -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    appError = res.error,
                                    error = PharmSignInError.BACKEND_ERROR,
                                    errorDetail = res.error.message,
                                )
                            }
                        }
                        is Outcome.Success -> handleAuthenticatedEmailOrGoogle(res.value)
                    }
                }
            }
        }
    }

    private suspend fun handleAuthenticatedEmailOrGoogle(initialSession: dev.dotp.rx.core.data.Session) {
        var resolvedRole = initialSession.role
        if (resolvedRole == null) {
            val claim = container.authRepository.claimStaffInvite()
            if (claim is Outcome.Success && claim.value != null) {
                resolvedRole = claim.value?.role ?: container.currentSession.value?.role
            }
        }
        emailCooldownJob?.cancel()
        if (resolvedRole != null) {
            container.refreshData()
            _uiState.update { it.copy(isLoading = false) }
            _events.send(PharmSignInEvent.SignedIn)
        } else {
            // Keep authenticated so user sees "No pharmacy linked" gate and can "Check again".
            _uiState.update { it.copy(isLoading = false) }
            _events.send(PharmSignInEvent.SignedInUnlinked)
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
        _uiState.update {
            it.copy(
                phoneInput = value,
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun onOtpChanged(value: String) {
        val filtered = value.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(
                otpInput = filtered,
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun fillDemoPhone(phone: String) {
        onPhoneChanged(phone)
    }

    fun editPhone() {
        _uiState.update {
            it.copy(
                otpSent = false,
                otpInput = "",
                appError = null,
                error = null,
                errorDetail = null,
            )
        }
    }

    fun requestOtp() {
        val normalized = PhoneValidator.normalizeEgyptianMobile(_uiState.value.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_PHONE, appError = null, errorDetail = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, appError = null, error = null, errorDetail = null) }
            when (val res = container.authRepository.requestOtp(normalized)) {
                is Outcome.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            normalizedPhone = normalized,
                            otpSent = true,
                        )
                    }
                }
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            appError = res.error,
                            error = PharmSignInError.BACKEND_ERROR,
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
            _uiState.update { it.copy(error = PharmSignInError.INVALID_PHONE, appError = null) }
            return
        }
        val code = state.otpInput.trim()
        if (code != DEMO_FIXED_OTP) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_OTP, appError = null, errorDetail = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, appError = null, error = null, errorDetail = null) }
            when (val res = container.authRepository.verifyOtp(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            appError = res.error,
                            error = PharmSignInError.BACKEND_ERROR,
                            errorDetail = res.error.message,
                        )
                    }
                }
                is Outcome.Success -> {
                    val session = res.value
                    if (session.role == null) {
                        container.authRepository.signOut()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = PharmSignInError.NOT_REGISTERED_STAFF,
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isLoading = false) }
                        _events.send(PharmSignInEvent.SignedIn)
                    }
                }
            }
        }
    }

    companion object {
        const val DEMO_FIXED_OTP: String = "123456"
        const val DEMO_OWNER_PHONE: String = DemoSeed.DEMO_OWNER_PHONE
        const val DEMO_PHARMACIST_PHONE: String = "+201000000010"
        const val DEMO_ASSISTANT_PHONE: String = "+201000000011"
        const val DEMO_COURIER_PHONE: String = "+201000000020"
        const val DEMO_OWNER_EMAIL: String = DemoSeed.DEMO_OWNER_EMAIL
        const val DEMO_PHARMACIST_EMAIL: String = DemoSeed.DEMO_PHARMACIST_EMAIL
        const val DEMO_ASSISTANT_EMAIL: String = DemoSeed.DEMO_ASSISTANT_EMAIL
        const val DEMO_COURIER_EMAIL: String = DemoSeed.DEMO_COURIER_EMAIL
    }
}

@Immutable
data class UnlinkedStaffUiState(
    val email: String = "",
    val isChecking: Boolean = false,
    val notLinkedYet: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

sealed interface UnlinkedStaffEvent {
    data object Linked : UnlinkedStaffEvent
    data object SignedOut : UnlinkedStaffEvent
}

class UnlinkedStaffViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _isChecking = MutableStateFlow(false)
    private val _notLinkedYet = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<UnlinkedStaffEvent>(Channel.BUFFERED)
    val events: Flow<UnlinkedStaffEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<UnlinkedStaffUiState> = combine(
        container.currentSession,
        _isChecking,
        _notLinkedYet,
        _appError,
        _errorMessage,
    ) { session, checking, notLinked, appErr, errMsg ->
        UnlinkedStaffUiState(
            email = session?.email.orEmpty(),
            isChecking = checking,
            notLinkedYet = notLinked,
            appError = appErr,
            errorMessage = errMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = UnlinkedStaffUiState(email = container.currentSession.value?.email.orEmpty()),
    )

    fun checkAgain() {
        viewModelScope.launch {
            _isChecking.value = true
            _notLinkedYet.value = false
            _appError.value = null
            _errorMessage.value = null
            when (val res = container.authRepository.claimStaffInvite()) {
                is Outcome.Success -> {
                    val staff = res.value
                    if (staff != null || container.currentSession.value?.role != null) {
                        container.refreshData()
                        _isChecking.value = false
                        _events.send(UnlinkedStaffEvent.Linked)
                    } else {
                        _isChecking.value = false
                        _notLinkedYet.value = true
                    }
                }
                is Outcome.Failure -> {
                    _isChecking.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.authRepository.signOut()
            _events.send(UnlinkedStaffEvent.SignedOut)
        }
    }
}

@Immutable
data class InboxOrderRow(
    val order: Order,
    val projection: OrderProjection,
    val customerFirstName: String?,
    val itemCount: Int,
    val expiresInMinutes: Long?,
    val isExpiredOnClock: Boolean,
)

@Immutable
data class OrdersInboxUiState(
    val isLoading: Boolean = true,
    val pharmacyNameAr: String = "",
    val pharmacyNameEn: String = "",
    val role: StaffRole? = null,
    val selectedTab: InboxTab = InboxTab.NEW,
    val tabCounts: Map<InboxTab, Int> = InboxTab.entries.associateWith { 0 },
    val orders: List<InboxOrderRow> = emptyList(),
    val selectedOrderId: String? = null,
    val isRealtimeOffline: Boolean = false,
    val orderSyncError: AppError? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersInboxViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow<InboxTab?>(null)
    private val _selectedOrderId = MutableStateFlow<String?>(null)
    private val _refreshTick = MutableStateFlow(0L)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private data class InboxControlSnapshot(
        val courierIds: Set<String>,
        val manualTab: InboxTab?,
        val selectedOrderId: String?,
        val connState: RealtimeConnectionState,
        val syncError: AppError?,
    )

    fun selectOrder(orderId: String?) {
        _selectedOrderId.value = orderId
    }

    fun refresh() {
        _refreshTick.value = _refreshTick.value + 1L
        viewModelScope.launch {
            _isRefreshing.value = true
            container.refreshData()
            _isRefreshing.value = false
        }
    }

    private val rawRowsFlow: Flow<List<InboxOrderRow>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            if (session?.role == null || pid.isBlank()) {
                flowOf(emptyList())
            } else {
                container.orderRepository
                    .observeOrdersForPharmacy(pid)
                    .flatMapLatest { orders ->
                        if (orders.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                combine(
                                    orders.map { order ->
                                        combine(
                                            container.orderRepository.observeProjection(pid, order.id),
                                            container.orderRepository.observeOrderItems(pid, order.id),
                                        ) { proj, items ->
                                            Triple(order, proj, items)
                                        }
                                    },
                                ) { it.toList() },
                                container.currentTimeFlow,
                            ) { orderTriples, now ->
                                orderTriples.map { (order, proj, items) ->
                                    val firstName = order.customerNameSnapshot
                                        ?.trim()
                                        ?.substringBefore(' ')
                                        ?.takeIf { it.isNotEmpty() }
                                    val effStatus = proj.status ?: order.status
                                    val expiresAt = proj.expiresAt ?: order.expiresAt
                                    val mins = expiresAt?.let { (it - now).inWholeMinutes }
                                    InboxOrderRow(
                                        order = order.copy(status = effStatus, expiresAt = expiresAt),
                                        projection = proj,
                                        customerFirstName = firstName,
                                        itemCount = items.sumOf { it.requestedQty },
                                        expiresInMinutes = mins?.coerceAtLeast(0L),
                                        isExpiredOnClock = mins != null && mins <= 0L && !effStatus.isTerminal,
                                    )
                                }
                            }
                        }
                    }
            }
        }

    val uiState: StateFlow<OrdersInboxUiState> = combine(
        combine(
            rawRowsFlow,
            container.activePharmacy,
            container.currentSession,
        ) { rows, pharmacy, session -> Triple(rows, pharmacy, session) },
        combine(
            container.activeCourierIds,
            _selectedTab,
            _selectedOrderId,
            _refreshTick,
            container.realtimeConnectionState,
            container.orderSyncError,
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            InboxControlSnapshot(
                courierIds = values[0] as Set<String>,
                manualTab = values[1] as InboxTab?,
                selectedOrderId = values[2] as String?,
                connState = values[4] as RealtimeConnectionState,
                syncError = values[5] as AppError?,
            )
        },
    ) { (rows, pharmacy, session), ctrl ->
        val role = session?.role
        val defaultTab = if (role == StaffRole.COURIER) InboxTab.DELIVERY else InboxTab.NEW
        val tab = ctrl.manualTab ?: defaultTab
        val rawOrders = rows.map { it.order }
        val rowsById = rows.associateBy { it.order.id }
        val filteredOrders = OrderInboxSupport.filterAndSort(
            orders = rawOrders,
            tab = tab,
            actorRole = role,
            actorCourierIds = ctrl.courierIds,
        ).mapNotNull { rowsById[it.id] }

        val counts = OrderInboxSupport.countByTab(
            orders = rawOrders,
            actorRole = role,
            actorCourierIds = ctrl.courierIds,
        )

        OrdersInboxUiState(
            isLoading = false,
            pharmacyNameAr = pharmacy?.nameAr.orEmpty(),
            pharmacyNameEn = pharmacy?.nameEn.orEmpty(),
            role = role,
            selectedTab = tab,
            tabCounts = counts,
            orders = filteredOrders,
            selectedOrderId = ctrl.selectedOrderId,
            isRealtimeOffline = container.backendMode == BackendMode.SUPABASE &&
                role != null &&
                ctrl.connState != RealtimeConnectionState.CONNECTED,
            orderSyncError = ctrl.syncError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OrdersInboxUiState(isLoading = true),
    )

    fun selectTab(tab: InboxTab) {
        _selectedTab.value = tab
    }
}

@Immutable
data class AlertOrderSummary(
    val order: Order,
    val customerFirstName: String?,
    val zoneNameAr: String?,
    val zoneNameEn: String?,
    val itemCount: Int,
    val expiresInMinutes: Long?,
)

@Immutable
data class NewOrderAlertUiState(
    val activeAlert: AlertOrderSummary? = null,
    val pendingSentCount: Int = 0,
    val isMuted: Boolean = false,
    val isSubmitting: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

sealed interface NewOrderAlertEvent {
    data class OpenReview(val orderId: String) : NewOrderAlertEvent
}

/**
 * Coordinates the foreground incoming-order alert across Pharmacy screens:
 * in [BackendMode.SUPABASE], alerts strictly on live realtime `INSERT` events from
 * [dev.dotp.rx.core.data.OrderRepository.newOrderInserts] (never initial load, polling, or updates);
 * in [BackendMode.FAKE], reacts to all unacknowledged `SENT` orders so local simulator tests trigger alerts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NewOrderAlertViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val snoozedUntilMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val acknowledgedOrderIds = MutableStateFlow<Set<String>>(emptySet())
    private val realtimeInsertedOrderIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isMuted = MutableStateFlow(container.alertPlayer.isMuted)
    private val _isSubmitting = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<NewOrderAlertEvent>(Channel.BUFFERED)
    val events: Flow<NewOrderAlertEvent> = _events.receiveAsFlow()

    private var lastSoundEpisodeKey: String? = null

    init {
        if (container.backendMode == BackendMode.SUPABASE) {
            viewModelScope.launch {
                container.orderRepository.newOrderInserts.collect { insertedOrderId ->
                    realtimeInsertedOrderIds.update { it + insertedOrderId }
                }
            }
        }
        viewModelScope.launch {
            var previousSessionKey = sessionKey(container.currentSession.value)
            container.currentSession
                .distinctUntilChanged { a, b -> sessionKey(a) == sessionKey(b) }
                .collect { session ->
                    val currentKey = sessionKey(session)
                    if (currentKey != previousSessionKey) {
                        previousSessionKey = currentKey
                        realtimeInsertedOrderIds.value = emptySet()
                        snoozedUntilMs.value = emptyMap()
                        acknowledgedOrderIds.value = emptySet()
                        _appError.value = null
                        _errorMessage.value = null
                        lastSoundEpisodeKey = null
                    }
                    if (session?.role == null) {
                        container.alertPlayer.stopAlert()
                    }
                }
        }
    }

    private fun sessionKey(session: dev.dotp.rx.core.data.Session?): Triple<String?, StaffRole?, String?> =
        Triple(session?.userId, session?.role, session?.pharmacyId)

    private data class AlertMeta(
        val zones: Map<String, dev.dotp.rx.core.model.DeliveryZone>,
        val snoozed: Map<String, Long>,
        val acked: Set<String>,
        val realtimeIds: Set<String>,
        val nowMs: Long,
    )

    private data class AlertControlState(
        val muted: Boolean,
        val isSubmitting: Boolean,
        val appError: AppError?,
        val errorMessage: String?,
    )

    private val canReviewOrdersFlow: Flow<Pair<dev.dotp.rx.core.data.Session?, String>> = container.currentSession
        .combine(flowOf(Unit)) { session, _ ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId
            session to pid
        }

    private val ordersFlow: Flow<List<Order>> = canReviewOrdersFlow
        .flatMapLatest { (session, pid) ->
            val role = session?.role
            if (role == null || pid.isBlank() || !Permissions.allows(role, Permission.REVIEW_ORDER)) {
                flowOf(emptyList())
            } else {
                container.orderRepository.observeOrdersForPharmacy(pid)
            }
        }

    private val zonesFlow: Flow<List<dev.dotp.rx.core.model.DeliveryZone>> = canReviewOrdersFlow
        .flatMapLatest { (session, pid) ->
            val role = session?.role
            if (role == null || pid.isBlank() || !Permissions.allows(role, Permission.REVIEW_ORDER)) {
                flowOf(emptyList())
            } else {
                container.deliveryZoneRepository.observeZones(pid)
            }
        }

    private val orderItemCountsFlow: Flow<Map<String, Int>> = canReviewOrdersFlow
        .flatMapLatest { (session, pid) ->
            val role = session?.role
            if (role == null || pid.isBlank() || !Permissions.allows(role, Permission.REVIEW_ORDER)) {
                flowOf(emptyMap())
            } else {
                ordersFlow.flatMapLatest { orders ->
                    val sentOrders = orders.filter { it.status == OrderStatus.SENT }
                    if (sentOrders.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        combine(
                            sentOrders.map { order ->
                                container.orderRepository
                                    .observeOrderItems(pid, order.id)
                                    .combine(flowOf(order.id)) { items, oid -> oid to items.sumOf { it.requestedQty } }
                            },
                        ) { it.toMap() }
                    }
                }
            }
        }

    val uiState: StateFlow<NewOrderAlertUiState> = combine(
        combine(
            container.currentSession,
            ordersFlow,
            orderItemCountsFlow,
        ) { session, orders, counts -> Triple(session, orders, counts) },
        combine(
            zonesFlow,
            snoozedUntilMs,
            acknowledgedOrderIds,
            realtimeInsertedOrderIds,
            container.currentTimeFlow,
        ) { zones, snoozed, acked, realtimeIds, now ->
            AlertMeta(
                zones = zones.associateBy { it.id },
                snoozed = snoozed,
                acked = acked,
                realtimeIds = realtimeIds,
                nowMs = now.toEpochMilliseconds(),
            )
        },
        combine(
            _isMuted,
            _isSubmitting,
            _appError,
            _errorMessage,
        ) { muted, submitting, appErr, errMsg ->
            AlertControlState(
                muted = muted,
                isSubmitting = submitting,
                appError = appErr,
                errorMessage = errMsg,
            )
        },
    ) { (session, orders, itemCounts), meta, ctrl ->
        val role = session?.role
        val canHandleSentOrders = role != null && Permissions.allows(role, Permission.REVIEW_ORDER)
        if (!canHandleSentOrders) {
            lastSoundEpisodeKey = null
            container.alertPlayer.stopAlert()
            return@combine NewOrderAlertUiState(isMuted = ctrl.muted)
        }

        val allSent = OrderInboxSupport.sortSentFirstOldestFirst(
            orders.filter { it.status == OrderStatus.SENT },
        )
        val alertCandidates = if (container.backendMode == BackendMode.SUPABASE) {
            allSent.filter { it.id in meta.realtimeIds }
        } else {
            allSent
        }
        val candidate = alertCandidates.firstOrNull { order ->
            val notAcked = order.id !in meta.acked
            val snoozeDeadline = meta.snoozed[order.id] ?: 0L
            notAcked && meta.nowMs >= snoozeDeadline
        }

        if (candidate != null) {
            val episodeKey = "${candidate.id}@${meta.snoozed[candidate.id] ?: 0L}"
            if (lastSoundEpisodeKey != episodeKey) {
                lastSoundEpisodeKey = episodeKey
                if (!ctrl.muted) {
                    container.alertPlayer.playNewOrderAlert()
                }
            }
        } else {
            lastSoundEpisodeKey = null
        }

        val summary = candidate?.let { order ->
            val customerFirstName = order.customerNameSnapshot
                ?.trim()
                ?.substringBefore(' ')
                ?.takeIf { it.isNotEmpty() }
            val zone = order.deliveryZoneId?.let { meta.zones[it] }
            val remainingMin = order.expiresAt?.let {
                ((it.toEpochMilliseconds() - meta.nowMs) / 60_000L).coerceAtLeast(0L)
            }
            AlertOrderSummary(
                order = order,
                customerFirstName = customerFirstName,
                zoneNameAr = zone?.nameAr,
                zoneNameEn = zone?.nameEn,
                itemCount = itemCounts[order.id] ?: 0,
                expiresInMinutes = remainingMin,
            )
        }

        NewOrderAlertUiState(
            activeAlert = summary,
            pendingSentCount = allSent.size,
            isMuted = ctrl.muted,
            isSubmitting = ctrl.isSubmitting,
            appError = ctrl.appError,
            errorMessage = ctrl.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NewOrderAlertUiState(isMuted = container.alertPlayer.isMuted),
    )

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        container.alertPlayer.isMuted = next
        if (next) {
            container.alertPlayer.stopAlert()
        } else if (uiState.value.activeAlert != null) {
            container.alertPlayer.playNewOrderAlert()
        }
    }

    fun dismissForLater(orderId: String) {
        container.alertPlayer.stopAlert()
        lastSoundEpisodeKey = null
        val nextShowAt = container.timeProvider.nowEpochMillis() + RE_ALERT_DELAY_MS
        snoozedUntilMs.update { it + (orderId to nextShowAt) }
    }

    fun acceptOrder(orderId: String) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            container.alertPlayer.stopAlert()
            when (
                val res = container.orderRepository.startReview(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                )
            ) {
                is Outcome.Success -> {
                    acknowledgedOrderIds.update { it + orderId }
                    snoozedUntilMs.update { it - orderId }
                    _isSubmitting.value = false
                    _events.send(NewOrderAlertEvent.OpenReview(orderId))
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun rejectOrder(orderId: String, reason: String?) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            container.alertPlayer.stopAlert()
            when (
                val res = container.orderRepository.reject(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                    note = reason?.trim()?.takeIf { it.isNotEmpty() },
                )
            ) {
                is Outcome.Success -> {
                    acknowledgedOrderIds.update { it + orderId }
                    snoozedUntilMs.update { it - orderId }
                    _isSubmitting.value = false
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    override fun onCleared() {
        container.alertPlayer.stopAlert()
        super.onCleared()
    }

    companion object {
        const val RE_ALERT_DELAY_MS: Long = 60_000L
    }
}
