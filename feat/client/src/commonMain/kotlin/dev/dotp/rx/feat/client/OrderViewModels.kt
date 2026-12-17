package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.Sha256
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.MoneyMath
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderEvent
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.ProductUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@Immutable
data class CartItemDisplay(
    val line: CartLineItem,
    val availableUnits: List<ProductUnit>,
    val lineTotalPiastres: Long,
)

enum class CartValidationError {
    ADDRESS_REQUIRED,
}

@Immutable
data class CartUiState(
    val isLoading: Boolean = true,
    val items: List<CartItemDisplay> = emptyList(),
    val customerNote: String = "",
    val attachment: PrescriptionAttachment? = null,
    val addresses: List<Address> = emptyList(),
    val selectedAddress: Address? = null,
    val selectedZone: DeliveryZone? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
    val subtotalPiastres: Long = 0L,
    val deliveryFeePiastres: Long = 0L,
    val totalPiastres: Long = 0L,
    val hasRxItems: Boolean = false,
    val rxAttachmentMissing: Boolean = false,
    val belowMinOrder: Boolean = false,
    val minOrderPiastres: Long = 0L,
    val healthDataConsentRevoked: Boolean = false,
    val pharmacy: Pharmacy? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val cartValidationError: CartValidationError? = null,
) {
    val isEmpty: Boolean
        get() = items.isEmpty() && attachment == null

    val canSubmitOrder: Boolean
        get() = !isSubmitting &&
            !isEmpty &&
            selectedAddress != null &&
            !rxAttachmentMissing &&
            !belowMinOrder &&
            !healthDataConsentRevoked &&
            (pharmacy?.acceptingOrders != false)
}

sealed interface CartEvent {
    data class OrderSubmitted(val orderId: String) : CartEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class CartViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _isSubmitting = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _cartValidationError = MutableStateFlow<CartValidationError?>(null)

    private val _events = Channel<CartEvent>(Channel.BUFFERED)
    val events: Flow<CartEvent> = _events.receiveAsFlow()

    private val resolvedPharmacyIdFlow: Flow<String?> = container.activePharmacy
        .map { pharmacy -> pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null } }

    private val addressesFlow: Flow<List<Address>> = combine(
        resolvedPharmacyIdFlow,
        container.activeCustomer,
    ) { pid, customer -> pid to customer }.flatMapLatest { (pid, customer) ->
        if (pid == null || customer == null) {
            flowOf(emptyList())
        } else {
            container.addressRepository.observeAddressesForCustomer(pid, customer.id)
        }
    }

    private val consentsFlow: Flow<List<Consent>> = combine(
        resolvedPharmacyIdFlow,
        container.activeCustomer,
    ) { pid, customer -> pid to customer }.flatMapLatest { (pid, customer) ->
        if (pid == null || customer == null) {
            flowOf(emptyList())
        } else {
            container.consentRepository.observeConsentsForCustomer(pid, customer.id)
        }
    }

    private val zonesFlow: Flow<List<DeliveryZone>> = resolvedPharmacyIdFlow.flatMapLatest { pid ->
        if (pid == null) flowOf(emptyList()) else container.deliveryZoneRepository.observeZones(pid)
    }

    private val unitsByProductFlow: Flow<Map<String, List<ProductUnit>>> = combine(
        resolvedPharmacyIdFlow,
        container.cartStore.state,
    ) { pid, cart -> pid to cart }
        .flatMapLatest { (pid, cart) ->
            val productIds = cart.items.map { it.productId }.distinct()
            if (pid == null || productIds.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(
                    productIds.map { productId ->
                        container.catalogRepository
                            .observeProductUnits(pid, productId)
                            .map { units -> productId to units.filter { it.isSellable } }
                    },
                ) { pairs -> pairs.toMap() }
            }
        }

    val uiState: StateFlow<CartUiState> = combine(
        combine(
            combine(
                container.cartStore.state,
                unitsByProductFlow,
                addressesFlow,
                zonesFlow,
                consentsFlow,
            ) { cart, unitsMap, addresses, zones, consents ->
                CartSnapshotInputs(cart, unitsMap, addresses, zones, consents, null)
            },
            container.activePharmacy,
        ) { inputsWithoutPharmacy, pharmacy ->
            inputsWithoutPharmacy.copy(pharmacy = pharmacy)
        },
        combine(
            _isSubmitting,
            _errorMessage,
            _cartValidationError,
        ) { submitting, errorMsg, validationErr ->
            Triple(submitting, errorMsg, validationErr)
        },
    ) { inputs, (isSubmitting, errorMsg, validationErr) ->
        val cart = inputs.cart
        val addresses = inputs.addresses
        val selectedAddress = addresses.firstOrNull { it.id == cart.selectedAddressId }
            ?: addresses.firstOrNull { it.isDefault }
            ?: addresses.firstOrNull()
        val selectedZone = selectedAddress?.deliveryZoneId?.let { zoneId ->
            inputs.zones.firstOrNull { it.id == zoneId && it.isActive }
        } ?: inputs.zones.firstOrNull { it.isActive }

        val displays = cart.items.map { line ->
            val lineTotal = MoneyMath.checkedMultiply(line.unitPricePiastres, line.quantity.toLong())
            CartItemDisplay(
                line = line,
                availableUnits = inputs.unitsMap[line.productId].orEmpty(),
                lineTotalPiastres = lineTotal,
            )
        }
        var subtotal = 0L
        for (d in displays) {
            subtotal = MoneyMath.checkedAdd(subtotal, d.lineTotalPiastres)
        }
        val fee = selectedZone?.feePiastres ?: 0L
        val total = MoneyMath.totalPiastres(subtotal, fee)
        val minOrder = selectedZone?.minOrderPiastres ?: 0L
        val belowMin = cart.items.isNotEmpty() && minOrder > 0L && subtotal < minOrder
        val hasRx = cart.hasRxItems
        val rxMissing = hasRx && cart.attachment == null
        val latestHealth = latestConsentMap(inputs.consents)[ConsentType.HEALTH_DATA]
        val healthRevoked = latestHealth != null && (!latestHealth.granted || latestHealth.revokedAt != null)

        CartUiState(
            isLoading = false,
            items = displays,
            customerNote = cart.customerNote,
            attachment = cart.attachment,
            addresses = addresses,
            selectedAddress = selectedAddress,
            selectedZone = selectedZone,
            paymentMethod = cart.selectedPaymentMethod,
            subtotalPiastres = subtotal,
            deliveryFeePiastres = fee,
            totalPiastres = total,
            hasRxItems = hasRx,
            rxAttachmentMissing = rxMissing,
            belowMinOrder = belowMin,
            minOrderPiastres = minOrder,
            healthDataConsentRevoked = healthRevoked,
            pharmacy = inputs.pharmacy,
            isSubmitting = isSubmitting,
            errorMessage = errorMsg,
            cartValidationError = if (selectedAddress != null && validationErr == CartValidationError.ADDRESS_REQUIRED) {
                null
            } else {
                validationErr
            },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CartUiState(isLoading = true),
    )

    private data class CartSnapshotInputs(
        val cart: CartState,
        val unitsMap: Map<String, List<ProductUnit>>,
        val addresses: List<Address>,
        val zones: List<DeliveryZone>,
        val consents: List<Consent>,
        val pharmacy: Pharmacy?,
    )

    fun updateQuantity(productUnitId: String, newQuantity: Int) {
        _errorMessage.value = null
        _cartValidationError.value = null
        container.cartStore.updateQuantity(productUnitId, newQuantity)
    }

    fun switchUnit(oldProductUnitId: String, newUnit: ProductUnit) {
        _errorMessage.value = null
        _cartValidationError.value = null
        container.cartStore.switchUnit(oldProductUnitId, newUnit)
    }

    fun onNoteChanged(note: String) {
        container.cartStore.setNote(note)
    }

    fun selectAddress(addressId: String) {
        _errorMessage.value = null
        _cartValidationError.value = null
        container.cartStore.selectAddress(addressId)
    }

    fun selectPaymentMethod(method: PaymentMethod) {
        _errorMessage.value = null
        _cartValidationError.value = null
        container.cartStore.selectPaymentMethod(method)
    }

    fun attachPrescription() {
        viewModelScope.launch {
            _errorMessage.value = null
            _cartValidationError.value = null
            when (val res = container.prescriptionPicker.pickPrescription()) {
                is Outcome.Success -> container.cartStore.setAttachment(res.value)
                is Outcome.Failure -> _errorMessage.value = res.error.message
            }
        }
    }

    fun removePrescription() {
        container.cartStore.setAttachment(null)
    }

    fun submitOrder(rxOnlyFallbackName: Pair<String, String>? = null) {
        val state = uiState.value
        if (!state.isEmpty && state.selectedAddress == null) {
            _cartValidationError.value = CartValidationError.ADDRESS_REQUIRED
            return
        }
        if (!state.canSubmitOrder) return
        val customer = container.activeCustomer.value ?: return
        val address = state.selectedAddress ?: return

        viewModelScope.launch {
            _isSubmitting.value = true
            _errorMessage.value = null
            val now = container.timeProvider.now()
            val orderId = container.generateId()
            val attachment = state.attachment

            val orderItems = if (state.items.isNotEmpty()) {
                state.items.map { display ->
                    val line = display.line
                    OrderItem(
                        id = container.generateId(),
                        pharmacyId = container.pharmacyId,
                        orderId = orderId,
                        productId = line.productId,
                        productUnitId = line.productUnitId,
                        requestedQty = line.quantity,
                        nameAr = line.nameAr,
                        nameEn = line.nameEn,
                        unitPricePiastres = line.unitPricePiastres,
                        availability = ItemAvailability.AVAILABLE,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
            } else {
                // Prescription-only submission uses customer note + uploaded Rx without catalog SKU yet.
                val (arLabel, enLabel) = rxOnlyFallbackName
                    ?: ("طلب مراجعة روشتة" to "Prescription review request")
                listOf(
                    OrderItem(
                        id = container.generateId(),
                        pharmacyId = container.pharmacyId,
                        orderId = orderId,
                        productId = "rx-only",
                        productUnitId = "rx-only",
                        requestedQty = 1,
                        nameAr = arLabel,
                        nameEn = enLabel,
                        unitPricePiastres = 0L,
                        availability = ItemAvailability.AVAILABLE,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }

            val addressDetails = listOfNotNull(
                address.building?.let { "Bldg $it" },
                address.floor?.let { "Floor $it" },
                address.apartment?.let { "Apt $it" },
                address.landmark,
            ).joinToString(", ").takeIf { it.isNotBlank() }

            val order = Order(
                id = orderId,
                pharmacyId = container.pharmacyId,
                customerId = customer.id,
                customerNameSnapshot = customer.fullName,
                customerPhoneSnapshot = customer.phone,
                orderNumber = null,
                status = OrderStatus.SENT,
                paymentStatus = PaymentStatus.PENDING,
                paymentMethod = state.paymentMethod,
                deliveryAddressId = address.id,
                addressLabelSnapshot = address.label,
                addressStreetSnapshot = address.street,
                addressDetailsSnapshot = addressDetails,
                deliveryZoneId = state.selectedZone?.id ?: address.deliveryZoneId,
                deliveryFeePiastres = state.deliveryFeePiastres,
                subtotalPiastres = state.subtotalPiastres,
                totalPiastres = state.totalPiastres,
                customerNote = state.customerNote.trim().takeIf { it.isNotEmpty() },
                hasPrescription = attachment != null || state.hasRxItems,
                createdAt = now,
                updatedAt = now,
            )

            when (
                val createOutcome = container.orderRepository.createOrder(
                    pharmacyId = container.pharmacyId,
                    order = order,
                    items = orderItems,
                    actorId = customer.id,
                    autoSubmit = true,
                )
            ) {
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _errorMessage.value = createOutcome.error.message
                    return@launch
                }
                is Outcome.Success -> {
                    if (attachment != null) {
                        val uploadOutcome = container.prescriptionRepository.upload(
                            pharmacyId = container.pharmacyId,
                            orderId = orderId,
                            customerId = customer.id,
                            fileName = attachment.fileName,
                            mimeType = attachment.mimeType,
                            bytes = attachment.bytes,
                            retainUntil = now + 365.days,
                            notes = state.customerNote.trim().takeIf { it.isNotEmpty() },
                        )
                        if (uploadOutcome is Outcome.Failure) {
                            _isSubmitting.value = false
                            _errorMessage.value = uploadOutcome.error.message
                            return@launch
                        }
                    }
                    container.cartStore.clear()
                    _isSubmitting.value = false
                    _events.send(CartEvent.OrderSubmitted(orderId))
                }
            }
        }
    }
}

@Immutable
data class OrdersUiState(
    val isLoading: Boolean = true,
    val activeOrders: List<OrderSummaryItem> = emptyList(),
    val pastOrders: List<OrderSummaryItem> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            container.refreshData()
            _isRefreshing.value = false
        }
    }

    val uiState: StateFlow<OrdersUiState> = combine(
        container.activePharmacy,
        container.activeCustomer,
    ) { pharmacy, customer ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        pid to customer
    }.flatMapLatest { (pid, customer) ->
        if (pid == null || customer == null) {
            flowOf(OrdersUiState(isLoading = false))
        } else {
            container.orderRepository.observeOrdersForCustomer(pid, customer.id)
                .flatMapLatest { orders ->
                    if (orders.isEmpty()) {
                        flowOf(OrdersUiState(isLoading = false))
                    } else {
                        combine(
                            orders.sortedByDescending { it.createdAt }.map { order ->
                                combine(
                                    container.orderRepository.observeProjection(pid, order.id),
                                    container.orderRepository.observeOrderItems(pid, order.id),
                                ) { projection, items ->
                                    OrderSummaryItem(
                                        order = order,
                                        projection = projection,
                                        itemCount = items.sumOf { it.requestedQty },
                                    )
                                }
                            },
                        ) { array ->
                            val list = array.toList()
                            OrdersUiState(
                                isLoading = false,
                                activeOrders = list.filter {
                                    val st = it.projection.status ?: it.order.status
                                    !st.isTerminal
                                },
                                pastOrders = list.filter {
                                    val st = it.projection.status ?: it.order.status
                                    st.isTerminal
                                },
                            )
                        }
                    }
                }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OrdersUiState(isLoading = true),
    )
}

@Immutable
data class OrderTrackingUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val order: Order? = null,
    val projection: OrderProjection? = null,
    val items: List<OrderItem> = emptyList(),
    val events: List<OrderEvent> = emptyList(),
    val prescriptions: List<Prescription> = emptyList(),
    val courier: Courier? = null,
    val pharmacy: Pharmacy? = null,
    val itemDecisions: Map<String, CustomerDecision> = emptyMap(),
    val instaPayReferenceInput: String = "",
    val expiresInMinutes: Long? = null,
    val isExpiredOnClientClock: Boolean = false,
    val isSubmitting: Boolean = false,
    val actionError: String? = null,
) {
    val effectiveStatus: OrderStatus?
        get() = projection?.status ?: order?.status

    val effectivePaymentStatus: PaymentStatus
        get() = projection?.paymentStatus ?: order?.paymentStatus ?: PaymentStatus.PENDING

    val canConfirmQuote: Boolean
        get() = !isSubmitting && effectiveStatus == OrderStatus.AWAITING_CUSTOMER &&
            items.any {
                it.availability == ItemAvailability.AVAILABLE ||
                    (it.availability == ItemAvailability.ALTERNATIVE_PROPOSED &&
                        (itemDecisions[it.id] ?: it.customerDecision) != CustomerDecision.DECLINED)
            }

    val canRequestRequote: Boolean
        get() = !isSubmitting && effectiveStatus == OrderStatus.AWAITING_CUSTOMER

    val canCancel: Boolean
        get() = !isSubmitting && effectiveStatus in setOf(
            OrderStatus.SENT,
            OrderStatus.UNDER_REVIEW,
            OrderStatus.AWAITING_CUSTOMER,
        )

    val canSubmitInstaPay: Boolean
        get() = !isSubmitting &&
            order?.paymentMethod == PaymentMethod.INSTAPAY &&
            (effectivePaymentStatus == PaymentStatus.PENDING || effectivePaymentStatus == PaymentStatus.REJECTED) &&
            effectiveStatus != null &&
            !effectiveStatus!!.isTerminal
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderTrackingViewModel(
    private val orderId: String,
    private val container: ClientContainer,
) : ViewModel() {

    private val _decisions = MutableStateFlow<Map<String, CustomerDecision>>(emptyMap())
    private val _instaPayRef = MutableStateFlow("")
    private val _isSubmitting = MutableStateFlow(false)
    private val _actionError = MutableStateFlow<String?>(null)
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            container.refreshData()
            _isRefreshing.value = false
        }
    }

    private val resolvedPharmacyIdFlow: Flow<String?> = container.activePharmacy
        .map { pharmacy -> pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null } }

    private val coreStreamsFlow = resolvedPharmacyIdFlow.flatMapLatest { pid ->
        if (pid == null) {
            flowOf(
                OrderCoreBundle(
                    order = null,
                    items = emptyList(),
                    events = emptyList(),
                    projection = OrderProjection(
                        status = null,
                        paymentStatus = PaymentStatus.PENDING,
                        expiresAt = null,
                        conflicts = emptyList(),
                    ),
                    prescriptions = emptyList(),
                ),
            )
        } else {
            combine(
                container.orderRepository.observeOrder(pid, orderId),
                container.orderRepository.observeOrderItems(pid, orderId),
                container.orderRepository.observeEvents(pid, orderId),
                container.orderRepository.observeProjection(pid, orderId),
                container.prescriptionRepository.observePrescriptionsForOrder(pid, orderId),
            ) { order, items, events, projection, prescriptions ->
                OrderCoreBundle(order, items, events, projection, prescriptions)
            }
        }
    }

    private val couriersFlow: Flow<List<Courier>> = resolvedPharmacyIdFlow.flatMapLatest { pid ->
        if (pid == null) flowOf(emptyList()) else container.courierRepository.observeCouriers(pid)
    }

    private val metaStreamsFlow = combine(
        couriersFlow,
        container.activePharmacy,
        container.currentTimeFlow,
        _decisions,
        _instaPayRef,
    ) { couriers, pharmacy, now, decisions, refInput ->
        TrackingMetaBundle(couriers, pharmacy, now, decisions, refInput)
    }

    val uiState: StateFlow<OrderTrackingUiState> = combine(
        coreStreamsFlow,
        metaStreamsFlow,
        _isSubmitting,
        _actionError,
    ) { core, meta, isSubmitting, error ->
        val order = core.order
        if (order == null) {
            OrderTrackingUiState(
                isLoading = false,
                notFound = true,
            )
        } else {
            val expiresAt = core.projection.expiresAt ?: order.expiresAt
            val remainingMinutes = expiresAt?.let { (it - meta.now).inWholeMinutes }
            val expiredOnClock = remainingMinutes != null && remainingMinutes <= 0L &&
                !(core.projection.status ?: order.status).isTerminal
            val courier = order.courierId?.let { cid ->
                meta.couriers.firstOrNull { it.id == cid }
            }
            val mergedDecisions = core.items
                .filter { it.availability == ItemAvailability.ALTERNATIVE_PROPOSED }
                .associate { item ->
                    item.id to (meta.decisions[item.id] ?: item.customerDecision)
                }

            OrderTrackingUiState(
                isLoading = false,
                notFound = false,
                order = order,
                projection = core.projection,
                items = core.items,
                events = core.events,
                prescriptions = core.prescriptions,
                courier = courier,
                pharmacy = meta.pharmacy,
                itemDecisions = mergedDecisions,
                instaPayReferenceInput = meta.instaPayRefInput,
                expiresInMinutes = remainingMinutes?.coerceAtLeast(0L),
                isExpiredOnClientClock = expiredOnClock,
                isSubmitting = isSubmitting,
                actionError = error,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OrderTrackingUiState(isLoading = true),
    )

    private data class OrderCoreBundle(
        val order: Order?,
        val items: List<OrderItem>,
        val events: List<OrderEvent>,
        val projection: OrderProjection,
        val prescriptions: List<Prescription>,
    )

    private data class TrackingMetaBundle(
        val couriers: List<Courier>,
        val pharmacy: Pharmacy?,
        val now: Instant,
        val decisions: Map<String, CustomerDecision>,
        val instaPayRefInput: String,
    )

    fun setAlternativeDecision(orderItemId: String, decision: CustomerDecision) {
        _actionError.value = null
        _decisions.update { it + (orderItemId to decision) }
    }

    fun onInstaPayRefChanged(value: String) {
        _actionError.value = null
        _instaPayRef.value = value
    }

    fun confirmQuote() {
        val state = uiState.value
        val actorId = container.activeCustomer.value?.id ?: state.order?.customerId ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            val decisionsToSend = state.items
                .filter { it.availability == ItemAvailability.ALTERNATIVE_PROPOSED }
                .associate { item ->
                    val chosen = state.itemDecisions[item.id] ?: CustomerDecision.ACCEPTED
                    item.id to chosen
                }
            when (
                val res = container.orderRepository.customerConfirm(
                    pharmacyId = container.pharmacyId,
                    orderId = orderId,
                    actorId = actorId,
                    itemDecisions = decisionsToSend,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> _actionError.value = res.error.message
            }
            _isSubmitting.value = false
        }
    }

    fun requestRequote(note: String? = null) {
        val actorId = container.activeCustomer.value?.id ?: uiState.value.order?.customerId ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            when (
                val res = container.orderRepository.requestRequote(
                    pharmacyId = container.pharmacyId,
                    orderId = orderId,
                    actor = Actor.CUSTOMER,
                    actorId = actorId,
                    note = note,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> _actionError.value = res.error.message
            }
            _isSubmitting.value = false
        }
    }

    fun cancelOrder(note: String? = null) {
        val actorId = container.activeCustomer.value?.id ?: uiState.value.order?.customerId ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            when (
                val res = container.orderRepository.cancel(
                    pharmacyId = container.pharmacyId,
                    orderId = orderId,
                    actor = Actor.CUSTOMER,
                    actorId = actorId,
                    note = note,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> _actionError.value = res.error.message
            }
            _isSubmitting.value = false
        }
    }

    fun submitInstaPayPayment() {
        val ref = _instaPayRef.value.trim()
        if (ref.isEmpty()) {
            _actionError.value = "Reference code is required"
            return
        }
        val actorId = container.activeCustomer.value?.id ?: uiState.value.order?.customerId ?: return
        viewModelScope.launch {
            _isSubmitting.value = true
            _actionError.value = null
            when (
                val res = container.orderRepository.submitPayment(
                    pharmacyId = container.pharmacyId,
                    orderId = orderId,
                    actorId = actorId,
                    referenceCode = ref,
                )
            ) {
                is Outcome.Success -> _instaPayRef.value = ""
                is Outcome.Failure -> _actionError.value = res.error.message
            }
            _isSubmitting.value = false
        }
    }
}

@Immutable
data class AccountUiState(
    val isLoading: Boolean = true,
    val customer: Customer? = null,
    val pharmacy: Pharmacy? = null,
    val consents: List<Consent> = emptyList(),
    val latestConsents: Map<ConsentType, Consent?> = emptyMap(),
    val userSettings: UserSettings = UserSettings(),
    val isSavingConsent: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface AccountEvent {
    data object SignedOut : AccountEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val _isSavingConsent = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _events = Channel<AccountEvent>(Channel.BUFFERED)
    val events: Flow<AccountEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<AccountUiState> = combine(
        container.activeCustomer.flatMapLatest { customer ->
            val pid = customer?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
            if (customer == null || pid == null) {
                flowOf(Triple<Customer?, Pharmacy?, List<Consent>>(customer, null, emptyList()))
            } else {
                combine(
                    container.activePharmacy,
                    container.consentRepository.observeConsentsForCustomer(pid, customer.id),
                ) { pharmacy, consents ->
                    Triple(customer, pharmacy, consents)
                }
            }
        },
        container.userSettingsStore.settings,
        _isSavingConsent,
        _errorMessage,
    ) { (customer, pharmacy, consents), userSettings, isSaving, errorMsg ->
        if (customer == null) {
            AccountUiState(
                isLoading = false,
                userSettings = userSettings,
                isSavingConsent = isSaving,
                errorMessage = errorMsg,
            )
        } else {
            val rawActive = consents.filter { it.deletedAt == null }
            val activeHistory = rawActive
                .withIndex()
                .sortedWith(
                    compareByDescending<IndexedValue<Consent>> { it.value.grantedAt }
                        .thenByDescending { it.value.createdAt }
                        .thenByDescending { it.index },
                )
                .map { it.value }
            AccountUiState(
                isLoading = false,
                customer = customer,
                pharmacy = pharmacy,
                consents = activeHistory,
                latestConsents = latestConsentMap(rawActive),
                userSettings = userSettings,
                isSavingConsent = isSaving,
                errorMessage = errorMsg,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AccountUiState(isLoading = true),
    )

    fun setThemeMode(mode: ThemeModePreference) {
        viewModelScope.launch {
            container.userSettingsStore.setThemeMode(mode)
        }
    }

    fun setFontPreference(font: FontPreference) {
        viewModelScope.launch {
            container.userSettingsStore.setFontPreference(font)
        }
    }

    fun revokeConsent(
        type: ConsentType,
        localeCode: String,
        policyText: String,
    ) {
        appendConsentRecord(
            type = type,
            granted = false,
            localeCode = localeCode,
            policyText = policyText,
        )
    }

    fun grantConsent(
        type: ConsentType,
        localeCode: String,
        policyText: String,
    ) {
        appendConsentRecord(
            type = type,
            granted = true,
            localeCode = localeCode,
            policyText = policyText,
        )
    }

    private fun appendConsentRecord(
        type: ConsentType,
        granted: Boolean,
        localeCode: String,
        policyText: String,
    ) {
        val customer = uiState.value.customer ?: container.activeCustomer.value ?: return
        viewModelScope.launch {
            _isSavingConsent.value = true
            _errorMessage.value = null
            val now = container.timeProvider.now()
            val normalizedLocale = if (localeCode.startsWith("ar", ignoreCase = true)) "ar" else "en"
            val row = Consent(
                id = container.generateId(),
                pharmacyId = container.pharmacyId,
                customerId = customer.id,
                consentType = type,
                policyVersion = ConsentUiState.POLICY_VERSION,
                textHash = Sha256.hex(policyText),
                locale = normalizedLocale,
                granted = granted,
                grantedAt = now,
                revokedAt = if (granted) null else now,
                createdAt = now,
                updatedAt = now,
            )
            when (val res = container.consentRepository.recordConsent(container.pharmacyId, row)) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> _errorMessage.value = res.error.message
            }
            _isSavingConsent.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.cartStore.clear()
            container.authRepository.signOut()
            _events.send(AccountEvent.SignedOut)
        }
    }
}

internal fun latestConsentMap(consents: List<Consent>): Map<ConsentType, Consent?> {
    val active = consents.filter { it.deletedAt == null }
    return ConsentType.entries.associateWith { type ->
        active.filter { it.consentType == type }
            .withIndex()
            .maxWithOrNull(compareBy<IndexedValue<Consent>>({ it.value.grantedAt }, { it.value.createdAt }, { it.index }))
            ?.value
    }
}
