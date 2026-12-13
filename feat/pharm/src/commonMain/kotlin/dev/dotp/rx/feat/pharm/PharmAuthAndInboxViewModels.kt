package dev.dotp.rx.feat.pharm

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.data.OrderInboxSupport
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.StaffRole
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PharmSignInError {
    INVALID_PHONE,
    INVALID_OTP,
    NOT_REGISTERED_STAFF,
    BACKEND_ERROR,
}

@Immutable
data class PharmSignInUiState(
    val phoneInput: String = "",
    val normalizedPhone: String? = null,
    val otpInput: String = "",
    val otpSent: Boolean = false,
    val isLoading: Boolean = false,
    val error: PharmSignInError? = null,
    val errorDetail: String? = null,
) {
    val canRequestOtp: Boolean
        get() = !isLoading && PhoneValidator.normalizeEgyptianMobile(phoneInput) != null

    val canVerifyOtp: Boolean
        get() = !isLoading && otpSent && otpInput.trim().length == 6
}

sealed interface PharmSignInEvent {
    data object SignedIn : PharmSignInEvent
}

class PharmSignInViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmSignInUiState())
    val uiState: StateFlow<PharmSignInUiState> = _uiState.asStateFlow()

    private val _events = Channel<PharmSignInEvent>(Channel.BUFFERED)
    val events: Flow<PharmSignInEvent> = _events.receiveAsFlow()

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
        val filtered = value.filter { it.isDigit() }.take(6)
        _uiState.update {
            it.copy(
                otpInput = filtered,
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
                error = null,
                errorDetail = null,
            )
        }
    }

    fun requestOtp() {
        val normalized = PhoneValidator.normalizeEgyptianMobile(_uiState.value.phoneInput)
        if (normalized == null) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_PHONE, errorDetail = null) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null) }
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
            _uiState.update { it.copy(error = PharmSignInError.INVALID_PHONE) }
            return
        }
        val code = state.otpInput.trim()
        if (code != DEMO_FIXED_OTP) {
            _uiState.update { it.copy(error = PharmSignInError.INVALID_OTP, errorDetail = null) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorDetail = null) }
            when (val res = container.authRepository.verifyOtp(normalized, code)) {
                is Outcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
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
        const val DEMO_OWNER_PHONE: String = "+201000000002"
        const val DEMO_PHARMACIST_PHONE: String = "+201000000010"
        const val DEMO_ASSISTANT_PHONE: String = "+201000000011"
        const val DEMO_COURIER_PHONE: String = "+201000000020"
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
)

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersInboxViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow<InboxTab?>(null)
    private val _selectedOrderId = MutableStateFlow<String?>(null)
    private val _refreshTick = MutableStateFlow(0L)

    fun selectOrder(orderId: String?) {
        _selectedOrderId.value = orderId
    }

    fun refresh() {
        _refreshTick.value = _refreshTick.value + 1L
    }

    private val rawRowsFlow: Flow<List<InboxOrderRow>> = container.orderRepository
        .observeOrdersForPharmacy(container.pharmacyId)
        .flatMapLatest { orders ->
            if (orders.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    combine(
                        orders.map { order ->
                            combine(
                                container.orderRepository.observeProjection(container.pharmacyId, order.id),
                                container.orderRepository.observeOrderItems(container.pharmacyId, order.id),
                            ) { proj, items ->
                                Triple(order, proj, items)
                            }
                        },
                    ) { it.toList() },
                    container.customerRepository.observeCustomers(container.pharmacyId),
                    container.currentTimeFlow,
                ) { orderTriples, customers, now ->
                    val customersById = customers.associateBy { it.id }
                    orderTriples.map { (order, proj, items) ->
                        val firstName = customersById[order.customerId]
                            ?.fullName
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
        ) { courierIds, manualTab, selectedId, _ -> Triple(courierIds, manualTab, selectedId) },
    ) { (rows, pharmacy, session), (courierIds, manualTab, selectedId) ->
        val role = session?.role
        val defaultTab = if (role == StaffRole.COURIER) InboxTab.DELIVERY else InboxTab.NEW
        val tab = manualTab ?: defaultTab
        val rawOrders = rows.map { it.order }
        val rowsById = rows.associateBy { it.order.id }
        val filteredOrders = OrderInboxSupport.filterAndSort(
            orders = rawOrders,
            tab = tab,
            actorRole = role,
            actorCourierIds = courierIds,
        ).mapNotNull { rowsById[it.id] }

        val counts = OrderInboxSupport.countByTab(
            orders = rawOrders,
            actorRole = role,
            actorCourierIds = courierIds,
        )

        OrdersInboxUiState(
            isLoading = false,
            pharmacyNameAr = pharmacy?.nameAr.orEmpty(),
            pharmacyNameEn = pharmacy?.nameEn.orEmpty(),
            role = role,
            selectedTab = tab,
            tabCounts = counts,
            orders = filteredOrders,
            selectedOrderId = selectedId,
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
    val errorMessage: String? = null,
)

sealed interface NewOrderAlertEvent {
    data class OpenReview(val orderId: String) : NewOrderAlertEvent
}

/**
 * Coordinates the foreground incoming-order alert across Pharmacy screens:
 * triggers [AlertPlayer.playNewOrderAlert] on unacknowledged `SENT` orders and
 * automatically re-shows every 60 seconds of fake clock time after "Later" until handled.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NewOrderAlertViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val snoozedUntilMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val acknowledgedOrderIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isMuted = MutableStateFlow(container.alertPlayer.isMuted)
    private val _isSubmitting = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<NewOrderAlertEvent>(Channel.BUFFERED)
    val events: Flow<NewOrderAlertEvent> = _events.receiveAsFlow()

    private var lastSoundEpisodeKey: String? = null

    private data class AlertMeta(
        val zones: Map<String, dev.dotp.rx.core.model.DeliveryZone>,
        val customers: Map<String, Customer>,
        val snoozed: Map<String, Long>,
        val acked: Set<String>,
        val nowMs: Long,
    )

    private val orderItemCountsFlow: Flow<Map<String, Int>> = container.orderRepository
        .observeOrdersForPharmacy(container.pharmacyId)
        .flatMapLatest { orders ->
            val sentOrders = orders.filter { it.status == OrderStatus.SENT }
            if (sentOrders.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(
                    sentOrders.map { order ->
                        container.orderRepository
                            .observeOrderItems(container.pharmacyId, order.id)
                            .combine(flowOf(order.id)) { items, oid -> oid to items.sumOf { it.requestedQty } }
                    },
                ) { it.toMap() }
            }
        }

    val uiState: StateFlow<NewOrderAlertUiState> = combine(
        combine(
            container.currentSession,
            container.orderRepository.observeOrdersForPharmacy(container.pharmacyId),
            orderItemCountsFlow,
        ) { session, orders, counts -> Triple(session, orders, counts) },
        combine(
            container.deliveryZoneRepository.observeZones(container.pharmacyId),
            container.customerRepository.observeCustomers(container.pharmacyId),
            snoozedUntilMs,
            acknowledgedOrderIds,
            container.currentTimeFlow,
        ) { zones, customers, snoozed, acked, now ->
            AlertMeta(
                zones = zones.associateBy { it.id },
                customers = customers.associateBy { it.id },
                snoozed = snoozed,
                acked = acked,
                nowMs = now.toEpochMilliseconds(),
            )
        },
        _isMuted,
        _isSubmitting,
        _errorMessage,
    ) { (session, orders, itemCounts), meta, muted, isSubmitting, errorMsg ->
        val role = session?.role
        val canHandleSentOrders = role != null && Permissions.allows(role, Permission.REVIEW_ORDER)
        if (!canHandleSentOrders) {
            lastSoundEpisodeKey = null
            container.alertPlayer.stopAlert()
            return@combine NewOrderAlertUiState(isMuted = muted)
        }

        val sentSorted = OrderInboxSupport.sortSentFirstOldestFirst(
            orders.filter { it.status == OrderStatus.SENT },
        )
        val candidate = sentSorted.firstOrNull { order ->
            val notAcked = order.id !in meta.acked
            val snoozeDeadline = meta.snoozed[order.id] ?: 0L
            notAcked && meta.nowMs >= snoozeDeadline
        }

        if (candidate != null) {
            val episodeKey = "${candidate.id}@${meta.snoozed[candidate.id] ?: 0L}"
            if (lastSoundEpisodeKey != episodeKey) {
                lastSoundEpisodeKey = episodeKey
                if (!muted) {
                    container.alertPlayer.playNewOrderAlert()
                }
            }
        } else {
            lastSoundEpisodeKey = null
        }

        val summary = candidate?.let { order ->
            val customerFirstName = meta.customers[order.customerId]
                ?.fullName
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
            pendingSentCount = sentSorted.size,
            isMuted = muted,
            isSubmitting = isSubmitting,
            errorMessage = errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NewOrderAlertUiState(isMuted = container.alertPlayer.isMuted),
    )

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
        viewModelScope.launch {
            _isSubmitting.value = true
            _errorMessage.value = null
            container.alertPlayer.stopAlert()
            when (
                val res = container.orderRepository.startReview(
                    pharmacyId = container.pharmacyId,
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
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun rejectOrder(orderId: String, reason: String?) {
        val actorId = container.currentSession.value?.userId ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            _errorMessage.value = null
            container.alertPlayer.stopAlert()
            when (
                val res = container.orderRepository.reject(
                    pharmacyId = container.pharmacyId,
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
