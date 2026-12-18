package dev.dotp.rx.feat.pharm

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.SearchText
import dev.dotp.rx.core.data.OrderInboxSupport
import dev.dotp.rx.core.data.ProductCsvParser
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.DenyReason
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.MoneyMath
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderPolicy
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStateMachine
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Payment
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.TransitionContext
import dev.dotp.rx.core.model.TransitionDecision
import dev.dotp.rx.core.model.toOrderPolicy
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

@Immutable
data class ReviewItemEditState(
    val availability: ItemAvailability,
    val unitPriceInput: String,
    val alternativeProductId: String? = null,
    val alternativeProductUnitId: String? = null,
    val alternativeNameAr: String? = null,
    val alternativeNameEn: String? = null,
    val alternativeQty: Int = 1,
    val alternativeUnitPriceInput: String = "",
)

@Immutable
data class ReviewItemDraft(
    val source: OrderItem,
    val availability: ItemAvailability,
    val unitPriceInput: String,
    val parsedUnitPricePiastres: Long?,
    val alternativeProductId: String?,
    val alternativeProductUnitId: String?,
    val alternativeNameAr: String?,
    val alternativeNameEn: String?,
    val alternativeQty: Int,
    val alternativeUnitPriceInput: String,
    val parsedAlternativePricePiastres: Long?,
)

@Immutable
data class CatalogAltOption(
    val product: Product,
    val units: List<ProductUnit>,
)

@Immutable
data class OrderReviewUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val order: Order? = null,
    val projection: OrderProjection? = null,
    val customer: Customer? = null,
    val prescriptions: List<Prescription> = emptyList(),
    val signedRxReferences: Map<String, String> = emptyMap(),
    val items: List<ReviewItemDraft> = emptyList(),
    val deliveryFeeInput: String = "",
    val pharmacistNote: String = "",
    val altSearchQuery: String = "",
    val catalogAlternatives: List<CatalogAltOption> = emptyList(),
    val role: StaffRole? = null,
    val canReview: Boolean = false,
    val canEditPrices: Boolean = false,
    val canViewPrescriptions: Boolean = false,
    val hasConfirmableItem: Boolean = false,
    val hasValidPrices: Boolean = true,
    val subtotalPiastres: Long = 0L,
    val deliveryFeePiastres: Long = 0L,
    val totalPiastres: Long = 0L,
    val expiresInMinutes: Long? = null,
    val isExpiredOnClock: Boolean = false,
    val isSubmitting: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
) {
    val effectiveStatus: OrderStatus?
        get() = projection?.status ?: order?.status

    val canStartReview: Boolean
        get() = !isSubmitting && canReview && effectiveStatus == OrderStatus.SENT

    val canSendQuote: Boolean
        get() = !isSubmitting &&
            canReview &&
            (effectiveStatus == OrderStatus.SENT || effectiveStatus == OrderStatus.UNDER_REVIEW) &&
            hasConfirmableItem &&
            hasValidPrices &&
            items.none {
                it.availability == ItemAvailability.ALTERNATIVE_PROPOSED &&
                    (it.alternativeProductId == null || it.alternativeNameEn == null)
            }

    val canReject: Boolean
        get() = !isSubmitting &&
            canReview &&
            (effectiveStatus == OrderStatus.SENT || effectiveStatus == OrderStatus.UNDER_REVIEW)
}

sealed interface OrderReviewEvent {
    data object QuoteSent : OrderReviewEvent
    data object OrderRejected : OrderReviewEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderReviewViewModel(
    private val orderId: String,
    private val container: PharmContainer,
) : ViewModel() {

    private val _itemEdits = MutableStateFlow<Map<String, ReviewItemEditState>>(emptyMap())
    private val _deliveryFeeInput = MutableStateFlow<String?>(null)
    private val _pharmacistNote = MutableStateFlow("")
    private val _altSearchQuery = MutableStateFlow("")
    private val _signedRxReferences = MutableStateFlow<Map<String, String>>(emptyMap())
    private val _isSubmitting = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<OrderReviewEvent>(Channel.BUFFERED)
    val events: Flow<OrderReviewEvent> = _events.receiveAsFlow()

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val catalogOptionsFlow: Flow<List<CatalogAltOption>> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.REVIEW_ORDER)) {
                flowOf(emptyList())
            } else {
                container.catalogRepository
                    .observeProducts(pid)
                    .flatMapLatest { products ->
                        val active = products.filter { it.isActive }
                        if (active.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                active.map { product ->
                                    container.catalogRepository
                                        .observeProductUnits(pid, product.id)
                                        .map { units ->
                                            CatalogAltOption(
                                                product = product,
                                                units = units.filter { it.isSellable },
                                            )
                                        }
                                },
                            ) { array -> array.filter { it.units.isNotEmpty() } }
                        }
                    }
            }
        }

    private data class OrderMetaStreams(
        val order: Order?,
        val projection: OrderProjection,
        val items: List<OrderItem>,
        val prescriptions: List<Prescription>,
        val customers: List<Customer>,
    )

    private data class DraftEditStreams(
        val edits: Map<String, ReviewItemEditState>,
        val feeOverride: String?,
        val note: String,
        val altQuery: String,
        val signedRx: Map<String, String>,
    )

    private data class ReviewControlStreams(
        val session: dev.dotp.rx.core.data.Session?,
        val now: kotlin.time.Instant,
        val submitting: Boolean,
        val appError: AppError?,
        val errorMessage: String?,
    )

    private val orderMetaFlow = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || !Permissions.allows(role, Permission.REVIEW_ORDER)) {
                flowOf(
                    OrderMetaStreams(
                        order = null,
                        projection = OrderProjection(
                            status = null,
                            paymentStatus = PaymentStatus.PENDING,
                            expiresAt = null,
                            conflicts = emptyList(),
                        ),
                        items = emptyList(),
                        prescriptions = emptyList(),
                        customers = emptyList(),
                    ),
                )
            } else {
                val customersFlow = if (Permissions.allows(role, Permission.VIEW_CUSTOMERS)) {
                    container.customerRepository.observeCustomers(pid)
                } else {
                    flowOf(emptyList())
                }
                val prescriptionsFlow = if (Permissions.allows(role, Permission.VIEW_PRESCRIPTION_IMAGES)) {
                    container.prescriptionRepository.observePrescriptionsForOrder(pid, orderId)
                } else {
                    flowOf(emptyList())
                }
                combine(
                    container.orderRepository.observeOrder(pid, orderId),
                    container.orderRepository.observeProjection(pid, orderId),
                    container.orderRepository.observeOrderItems(pid, orderId),
                    prescriptionsFlow,
                    customersFlow,
                ) { order, projection, items, prescriptions, customers ->
                    OrderMetaStreams(order, projection, items, prescriptions, customers)
                }
            }
        }

    private val editStreamsFlow = combine(
        _itemEdits,
        _deliveryFeeInput,
        _pharmacistNote,
        _altSearchQuery,
        _signedRxReferences,
    ) { edits, feeOverride, note, altQuery, signedRx ->
        DraftEditStreams(edits, feeOverride, note, altQuery, signedRx)
    }

    val uiState: StateFlow<OrderReviewUiState> = combine(
        orderMetaFlow,
        editStreamsFlow,
        catalogOptionsFlow,
        combine(
            container.currentSession,
            container.currentTimeFlow,
            _isSubmitting,
            _appError,
            _errorMessage,
        ) { session, now, submitting, appErr, err ->
            ReviewControlStreams(session, now, submitting, appErr, err)
        },
    ) { meta, draftStreams, catalogOptions, ctrl ->
        val order = meta.order
        val session = ctrl.session
        val now = ctrl.now
        val submitting = ctrl.submitting
        val appError = ctrl.appError
        val errorMsg = ctrl.errorMessage
        if (order == null) {
            return@combine OrderReviewUiState(
                isLoading = false,
                notFound = true,
            )
        }

        val role = session?.role
        val canReview = role != null && Permissions.allows(role, Permission.REVIEW_ORDER)
        val canEditPrices = role != null && Permissions.allows(role, Permission.EDIT_PRICES)
        val canViewRx = role != null && Permissions.allows(role, Permission.VIEW_PRESCRIPTION_IMAGES)

        val drafts = meta.items.map { item ->
            val edit = draftStreams.edits[item.id]
            val avail = edit?.availability ?: item.availability
            val unitInput = edit?.unitPriceInput ?: piastresToEditableEgp(item.unitPricePiastres)
            val parsedUnitPrice = parseNonNegativeOrZeroForRxOnly(unitInput, item.unitPricePiastres)
            val altProductId = edit?.alternativeProductId ?: item.alternativeProductId
            val altUnitId = edit?.alternativeProductUnitId ?: item.alternativeProductUnitId
            val altNameAr = edit?.alternativeNameAr ?: item.alternativeNameAr
            val altNameEn = edit?.alternativeNameEn ?: item.alternativeNameEn
            val altQty = edit?.alternativeQty ?: (item.alternativeQty ?: item.requestedQty)
            val altPriceInput = edit?.alternativeUnitPriceInput
                ?: (item.alternativeUnitPricePiastres?.let(::piastresToEditableEgp).orEmpty())
            val parsedAltPrice = if (avail == ItemAvailability.ALTERNATIVE_PROPOSED && altPriceInput.isNotBlank()) {
                ProductCsvParser.parseEgpToPiastres(altPriceInput)
            } else {
                item.alternativeUnitPricePiastres
            }

            ReviewItemDraft(
                source = item,
                availability = avail,
                unitPriceInput = unitInput,
                parsedUnitPricePiastres = parsedUnitPrice,
                alternativeProductId = altProductId,
                alternativeProductUnitId = altUnitId,
                alternativeNameAr = altNameAr,
                alternativeNameEn = altNameEn,
                alternativeQty = altQty,
                alternativeUnitPriceInput = altPriceInput,
                parsedAlternativePricePiastres = parsedAltPrice,
            )
        }

        val feeInput = draftStreams.feeOverride ?: piastresToEditableEgp(order.deliveryFeePiastres)
        val parsedFee = parseDeliveryFee(feeInput)

        val unitPricesValid = drafts.all { d ->
            when (d.availability) {
                ItemAvailability.AVAILABLE -> d.parsedUnitPricePiastres != null
                ItemAvailability.ALTERNATIVE_PROPOSED ->
                    (d.alternativeUnitPriceInput.isBlank() || d.parsedAlternativePricePiastres != null)
                ItemAvailability.UNAVAILABLE -> true
            }
        }
        val validPrices = unitPricesValid && parsedFee != null

        val candidateItemsForMath = drafts.map { d ->
            val altPrice = d.parsedAlternativePricePiastres ?: d.source.alternativeUnitPricePiastres
            val altQty = d.alternativeQty
            val previewDecision = if (
                d.availability == ItemAvailability.ALTERNATIVE_PROPOSED &&
                d.source.customerDecision != CustomerDecision.DECLINED &&
                altPrice != null
            ) {
                CustomerDecision.ACCEPTED
            } else {
                d.source.customerDecision
            }
            d.source.copy(
                availability = d.availability,
                unitPricePiastres = d.parsedUnitPricePiastres ?: d.source.unitPricePiastres,
                alternativeProductId = d.alternativeProductId,
                alternativeProductUnitId = d.alternativeProductUnitId,
                alternativeNameAr = d.alternativeNameAr,
                alternativeNameEn = d.alternativeNameEn,
                alternativeQty = altQty,
                alternativeUnitPricePiastres = altPrice,
                customerDecision = previewDecision,
            )
        }
        val subtotal = MoneyMath.subtotalPiastres(candidateItemsForMath)
        val feePiastres = parsedFee ?: order.deliveryFeePiastres
        val total = MoneyMath.totalPiastres(subtotal, feePiastres)
        val confirmable = candidateItemsForMath.any {
            it.availability == ItemAvailability.AVAILABLE ||
                it.availability == ItemAvailability.ALTERNATIVE_PROPOSED
        }

        val normalizedQuery = SearchText.normalize(draftStreams.altQuery)
        val filteredCatalog = if (normalizedQuery.isEmpty()) {
            catalogOptions
        } else {
            catalogOptions.filter { opt ->
                SearchText.normalize(opt.product.nameAr).contains(normalizedQuery) ||
                    SearchText.normalize(opt.product.nameEn).contains(normalizedQuery) ||
                    (opt.product.activeIngredient?.let(SearchText::normalize)?.contains(normalizedQuery) == true) ||
                    (opt.product.barcode?.let(SearchText::normalize)?.contains(normalizedQuery) == true)
            }
        }

        val expiresAt = meta.projection.expiresAt ?: order.expiresAt
        val remainingMins = expiresAt?.let { (it - now).inWholeMinutes }
        val status = meta.projection.status ?: order.status

        OrderReviewUiState(
            isLoading = false,
            notFound = false,
            order = order,
            projection = meta.projection,
            customer = meta.customers.firstOrNull { it.id == order.customerId },
            prescriptions = meta.prescriptions,
            signedRxReferences = draftStreams.signedRx,
            items = drafts,
            deliveryFeeInput = feeInput,
            pharmacistNote = draftStreams.note,
            altSearchQuery = draftStreams.altQuery,
            catalogAlternatives = filteredCatalog,
            role = role,
            canReview = canReview,
            canEditPrices = canEditPrices,
            canViewPrescriptions = canViewRx,
            hasConfirmableItem = confirmable,
            hasValidPrices = validPrices,
            subtotalPiastres = subtotal,
            deliveryFeePiastres = feePiastres,
            totalPiastres = total,
            expiresInMinutes = remainingMins?.coerceAtLeast(0L),
            isExpiredOnClock = remainingMins != null && remainingMins <= 0L && !status.isTerminal,
            isSubmitting = submitting,
            appError = appError,
            errorMessage = errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OrderReviewUiState(isLoading = true),
    )

    fun startReview() {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.startReview(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
            _isSubmitting.value = false
        }
    }

    fun viewPrescription(prescriptionId: String) {
        val viewer = container.viewerContextOrNull() ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.prescriptionRepository.getSignedUrl(
                    pharmacyId = pid,
                    prescriptionId = prescriptionId,
                    viewer = viewer,
                    reason = "Pharmacist order review",
                )
            ) {
                is Outcome.Success -> _signedRxReferences.update { it + (prescriptionId to res.value) }
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun setAvailability(orderItemId: String, availability: ItemAvailability) {
        val draft = uiState.value.items.firstOrNull { it.source.id == orderItemId } ?: return
        _appError.value = null
        _errorMessage.value = null
        _itemEdits.update { map ->
            val current = map[orderItemId] ?: ReviewItemEditState(
                availability = draft.availability,
                unitPriceInput = draft.unitPriceInput,
                alternativeProductId = draft.alternativeProductId,
                alternativeProductUnitId = draft.alternativeProductUnitId,
                alternativeNameAr = draft.alternativeNameAr,
                alternativeNameEn = draft.alternativeNameEn,
                alternativeQty = draft.alternativeQty,
                alternativeUnitPriceInput = draft.alternativeUnitPriceInput,
            )
            map + (orderItemId to current.copy(availability = availability))
        }
    }

    fun selectAlternative(orderItemId: String, product: Product, unit: ProductUnit) {
        val draft = uiState.value.items.firstOrNull { it.source.id == orderItemId } ?: return
        _appError.value = null
        _errorMessage.value = null
        _itemEdits.update { map ->
            val current = map[orderItemId] ?: ReviewItemEditState(
                availability = draft.availability,
                unitPriceInput = draft.unitPriceInput,
            )
            map + (
                orderItemId to current.copy(
                    availability = ItemAvailability.ALTERNATIVE_PROPOSED,
                    alternativeProductId = product.id,
                    alternativeProductUnitId = unit.id,
                    alternativeNameAr = product.nameAr,
                    alternativeNameEn = product.nameEn,
                    alternativeQty = draft.source.requestedQty,
                    alternativeUnitPriceInput = piastresToEditableEgp(unit.pricePiastres),
                )
                )
        }
    }

    fun onAltSearchChanged(query: String) {
        _altSearchQuery.value = query
    }

    fun updateUnitPriceInput(orderItemId: String, value: String) {
        val draft = uiState.value.items.firstOrNull { it.source.id == orderItemId } ?: return
        _appError.value = null
        _errorMessage.value = null
        _itemEdits.update { map ->
            val current = map[orderItemId] ?: ReviewItemEditState(
                availability = draft.availability,
                unitPriceInput = draft.unitPriceInput,
                alternativeProductId = draft.alternativeProductId,
                alternativeProductUnitId = draft.alternativeProductUnitId,
                alternativeNameAr = draft.alternativeNameAr,
                alternativeNameEn = draft.alternativeNameEn,
                alternativeQty = draft.alternativeQty,
                alternativeUnitPriceInput = draft.alternativeUnitPriceInput,
            )
            map + (orderItemId to current.copy(unitPriceInput = value))
        }
    }

    fun updateAlternativePriceInput(orderItemId: String, value: String) {
        val draft = uiState.value.items.firstOrNull { it.source.id == orderItemId } ?: return
        _appError.value = null
        _errorMessage.value = null
        _itemEdits.update { map ->
            val current = map[orderItemId] ?: ReviewItemEditState(
                availability = draft.availability,
                unitPriceInput = draft.unitPriceInput,
                alternativeProductId = draft.alternativeProductId,
                alternativeProductUnitId = draft.alternativeProductUnitId,
                alternativeNameAr = draft.alternativeNameAr,
                alternativeNameEn = draft.alternativeNameEn,
                alternativeQty = draft.alternativeQty,
                alternativeUnitPriceInput = draft.alternativeUnitPriceInput,
            )
            map + (orderItemId to current.copy(alternativeUnitPriceInput = value))
        }
    }

    fun updateDeliveryFeeInput(value: String) {
        _appError.value = null
        _errorMessage.value = null
        _deliveryFeeInput.value = value
    }

    fun updatePharmacistNote(value: String) {
        _pharmacistNote.value = value
    }

    fun sendQuote() {
        val state = uiState.value
        val order = state.order ?: return
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank() || !state.canSendQuote) return

        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null

            val statusNow = state.effectiveStatus ?: order.status
            if (statusNow == OrderStatus.SENT) {
                when (
                    val startRes = container.orderRepository.startReview(
                        pharmacyId = pid,
                        orderId = orderId,
                        actorId = actorId,
                    )
                ) {
                    is Outcome.Failure -> {
                        _isSubmitting.value = false
                        _appError.value = startRes.error
                        _errorMessage.value = startRes.error.message
                        return@launch
                    }
                    is Outcome.Success -> Unit
                }
            }

            val updatedItems = state.items.map { draft ->
                val isAlt = draft.availability == ItemAvailability.ALTERNATIVE_PROPOSED
                draft.source.copy(
                    availability = draft.availability,
                    unitPricePiastres = draft.parsedUnitPricePiastres ?: draft.source.unitPricePiastres,
                    alternativeProductId = if (isAlt) draft.alternativeProductId else null,
                    alternativeProductUnitId = if (isAlt) draft.alternativeProductUnitId else null,
                    alternativeNameAr = if (isAlt) draft.alternativeNameAr else null,
                    alternativeNameEn = if (isAlt) draft.alternativeNameEn else null,
                    alternativeQty = if (isAlt) draft.alternativeQty else null,
                    alternativeUnitPricePiastres = if (isAlt) draft.parsedAlternativePricePiastres else null,
                    customerDecision = CustomerDecision.PENDING,
                    updatedAt = container.timeProvider.now(),
                )
            }

            val feeOverride = state.deliveryFeePiastres.takeIf { it != order.deliveryFeePiastres }
            when (
                val res = container.orderRepository.proposeQuote(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                    updatedItems = updatedItems,
                    deliveryFeePiastres = feeOverride,
                    note = state.pharmacistNote.trim().takeIf { it.isNotEmpty() },
                )
            ) {
                is Outcome.Success -> {
                    _isSubmitting.value = false
                    _events.send(OrderReviewEvent.QuoteSent)
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun rejectOrder(reason: String) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.reject(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                    note = reason.trim().takeIf { it.isNotEmpty() },
                )
            ) {
                is Outcome.Success -> {
                    _isSubmitting.value = false
                    _events.send(OrderReviewEvent.OrderRejected)
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    private fun parseNonNegativeOrZeroForRxOnly(raw: String, sourcePrice: Long): Long? {
        if (sourcePrice == 0L && (raw.trim() == "0" || raw.trim() == "0.00" || raw.trim() == "0.0")) {
            return 0L
        }
        return ProductCsvParser.parseEgpToPiastres(raw)
    }

    private fun parseDeliveryFee(raw: String): Long? {
        val normalized = dev.dotp.rx.core.common.Fmt.toAsciiDigits(raw.trim())
        if (normalized == "0" || normalized == "0.0" || normalized == "0.00") return 0L
        return ProductCsvParser.parseEgpToPiastres(normalized)
    }
}

@Immutable
data class DispatchOrderItem(
    val order: Order,
    val customerName: String?,
    val customerPhone: String?,
    val zone: DeliveryZone?,
    val itemCount: Int,
)

@Immutable
data class DispatchUiState(
    val isLoading: Boolean = true,
    val orders: List<DispatchOrderItem> = emptyList(),
    val selectedOrderId: String? = null,
    val couriers: List<Courier> = emptyList(),
    val selectedCourierId: String? = null,
    val canDispatch: Boolean = false,
    val isSubmitting: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
) {
    val selectedOrder: DispatchOrderItem?
        get() = orders.firstOrNull { it.order.id == selectedOrderId } ?: orders.firstOrNull()
}

sealed interface DispatchEvent {
    data class Dispatched(val orderId: String) : DispatchEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class DispatchViewModel(
    initialOrderId: String?,
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedOrderId = MutableStateFlow(initialOrderId)
    private val _selectedCourierId = MutableStateFlow<String?>(null)
    private val _isSubmitting = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<DispatchEvent>(Channel.BUFFERED)
    val events: Flow<DispatchEvent> = _events.receiveAsFlow()

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val dispatchSnapshotFlow: Flow<DispatchSnapshot> = container.currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || role == StaffRole.COURIER) {
                flowOf(DispatchSnapshot(emptyList(), emptyList(), emptyList(), session))
            } else {
                val ordersFlow = container.orderRepository
                    .observeOrdersForPharmacy(pid, OrderStatus.PREPARING)
                    .flatMapLatest { orders ->
                        if (orders.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                orders.sortedBy { it.createdAt }.map { order ->
                                    container.orderRepository
                                        .observeOrderItems(pid, order.id)
                                        .map { items -> order to items.sumOf { it.requestedQty } }
                                },
                            ) { it.toList() }
                        }
                    }
                combine(
                    ordersFlow,
                    container.courierRepository.observeCouriers(pid),
                    container.deliveryZoneRepository.observeZones(pid),
                ) { orderPairs, couriers, zones ->
                    DispatchSnapshot(orderPairs, couriers, zones, session)
                }
            }
        }

    val uiState: StateFlow<DispatchUiState> = combine(
        dispatchSnapshotFlow,
        _selectedOrderId,
        _selectedCourierId,
        _isSubmitting,
        combine(_appError, _errorMessage) { appErr, errMsg -> appErr to errMsg },
    ) { snapshot, selectedOrder, selectedCourier, submitting, (appErr, errorMsg) ->
        val zonesById = snapshot.zones.associateBy { it.id }
        val activeCouriers = snapshot.couriers.filter { it.isActive && it.deletedAt == null }
        val items = snapshot.orderPairs.map { (order, count) ->
            DispatchOrderItem(
                order = order,
                customerName = order.customerNameSnapshot,
                customerPhone = order.customerPhoneSnapshot,
                zone = order.deliveryZoneId?.let { zonesById[it] },
                itemCount = count,
            )
        }
        val effectiveOrderId = items.firstOrNull { it.order.id == selectedOrder }?.order?.id
            ?: items.firstOrNull()?.order?.id
        val effectiveCourierId = activeCouriers.firstOrNull { it.id == selectedCourier }?.id
            ?: activeCouriers.firstOrNull()?.id

        val role = snapshot.session?.role
        val canDispatch = role != null && Permissions.allows(role, Permission.PREPARE_AND_DISPATCH)

        DispatchUiState(
            isLoading = false,
            orders = items,
            selectedOrderId = effectiveOrderId,
            couriers = activeCouriers,
            selectedCourierId = effectiveCourierId,
            canDispatch = canDispatch,
            isSubmitting = submitting,
            appError = appErr,
            errorMessage = errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DispatchUiState(isLoading = true),
    )

    private data class DispatchSnapshot(
        val orderPairs: List<Pair<Order, Int>>,
        val couriers: List<Courier>,
        val zones: List<DeliveryZone>,
        val session: dev.dotp.rx.core.data.Session?,
    )

    fun selectOrder(orderId: String) {
        _appError.value = null
        _errorMessage.value = null
        _selectedOrderId.value = orderId
    }

    fun selectCourier(courierId: String) {
        _appError.value = null
        _errorMessage.value = null
        _selectedCourierId.value = courierId
    }

    fun startDelivery() {
        val state = uiState.value
        val order = state.selectedOrder?.order ?: return
        val courierId = state.selectedCourierId ?: return
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank() || !state.canDispatch || state.isSubmitting) return

        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.startDelivery(
                    pharmacyId = pid,
                    orderId = order.id,
                    actorId = actorId,
                    courierId = courierId,
                )
            ) {
                is Outcome.Success -> {
                    _isSubmitting.value = false
                    _events.send(DispatchEvent.Dispatched(order.id))
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }
}

@Immutable
data class DeliveryOrderEntry(
    val order: Order,
    val projection: OrderProjection,
    val payment: Payment?,
    val customerName: String?,
    val customerPhone: String?,
    val courier: Courier?,
    val canConfirmPayment: Boolean,
    val canMarkDeliveredByRole: Boolean,
    val isDeliveryBlockedByUnconfirmedPayment: Boolean,
) {
    val effectivePaymentStatus: PaymentStatus
        get() = projection.paymentStatus
}

@Immutable
data class DeliveryPaymentUiState(
    val isLoading: Boolean = true,
    val entries: List<DeliveryOrderEntry> = emptyList(),
    val selectedOrderId: String? = null,
    val role: StaffRole? = null,
    val isSubmitting: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
) {
    val selectedEntry: DeliveryOrderEntry?
        get() = entries.firstOrNull { it.order.id == selectedOrderId } ?: entries.firstOrNull()
}

sealed interface DeliveryEvent {
    data class MarkedDelivered(val orderId: String) : DeliveryEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryPaymentViewModel(
    initialOrderId: String?,
    private val container: PharmContainer,
) : ViewModel() {

    private val _selectedOrderId = MutableStateFlow(initialOrderId)
    private val _isSubmitting = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val _events = Channel<DeliveryEvent>(Channel.BUFFERED)
    val events: Flow<DeliveryEvent> = _events.receiveAsFlow()

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val outOrdersAndCouriersFlow: Flow<Pair<List<Triple<Order, OrderProjection, Payment?>>, List<Courier>>> =
        container.currentSession.flatMapLatest { session ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            if (session?.role == null || pid.isBlank()) {
                flowOf(emptyList<Triple<Order, OrderProjection, Payment?>>() to emptyList())
            } else {
                val outFlow = container.orderRepository
                    .observeOrdersForPharmacy(pid, OrderStatus.OUT_FOR_DELIVERY)
                    .flatMapLatest { orders ->
                        if (orders.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                orders.sortedBy { it.createdAt }.map { order ->
                                    combine(
                                        container.orderRepository.observeProjection(pid, order.id),
                                        container.orderRepository.observePayment(pid, order.id),
                                    ) { proj, payment -> Triple(order, proj, payment) }
                                },
                            ) { it.toList() }
                        }
                    }
                combine(
                    outFlow,
                    container.courierRepository.observeCouriers(pid),
                ) { triples, couriers -> triples to couriers }
            }
        }

    val uiState: StateFlow<DeliveryPaymentUiState> = combine(
        combine(
            outOrdersAndCouriersFlow,
            container.activePharmacy,
        ) { (orderTriples, couriers), pharmacy ->
            DeliveryDataSnapshot(orderTriples, couriers, pharmacy)
        },
        combine(
            container.currentSession,
            container.activeCourierIds,
            _selectedOrderId,
            _isSubmitting,
            combine(_appError, _errorMessage) { appErr, errMsg -> appErr to errMsg },
        ) { session, courierIds, selectedOrder, submitting, (appErr, errorMsg) ->
            DeliveryControlSnapshot(session, courierIds, selectedOrder, submitting, appErr, errorMsg)
        },
    ) { data, ctrl ->
        val role = ctrl.session?.role
        val couriersById = data.couriers.associateBy { it.id }
        val policy = data.pharmacy?.toOrderPolicy() ?: OrderPolicy()

        val visibleRaw = OrderInboxSupport.filterForRole(
            orders = data.orderTriples.map { it.first },
            actorRole = role,
            actorCourierIds = ctrl.courierIds,
        ).map { it.id }.toSet()

        val entries = data.orderTriples
            .filter { (order, _, _) -> order.id in visibleRaw }
            .map { (order, proj, payment) ->
                val canConfirmPay = role != null && Permissions.allows(role, Permission.CONFIRM_PAYMENT)
                val canDeliverRole = role != null && Permissions.allowsAssignedDeliveryAction(
                    role = role,
                    orderCourierId = order.courierId,
                    actorCourierIds = ctrl.courierIds,
                    permission = Permission.MARK_DELIVERED,
                )
                val decision = OrderStateMachine.decide(
                    current = proj.status ?: order.status,
                    target = OrderStatus.DELIVERED,
                    actor = Actor.STAFF,
                    context = TransitionContext(
                        policy = policy,
                        paymentMethod = order.paymentMethod,
                        paymentStatus = proj.paymentStatus,
                        hasConfirmableItem = true,
                    ),
                )
                val blockedUnconfirmed = decision is TransitionDecision.Denied &&
                    decision.reason == DenyReason.PAYMENT_NOT_CONFIRMED

                DeliveryOrderEntry(
                    order = order,
                    projection = proj,
                    payment = payment,
                    customerName = order.customerNameSnapshot,
                    customerPhone = order.customerPhoneSnapshot,
                    courier = order.courierId?.let { couriersById[it] },
                    canConfirmPayment = canConfirmPay,
                    canMarkDeliveredByRole = canDeliverRole,
                    isDeliveryBlockedByUnconfirmedPayment = blockedUnconfirmed,
                )
            }

        val effectiveSelected = entries.firstOrNull { it.order.id == ctrl.selectedOrderId }?.order?.id
            ?: entries.firstOrNull()?.order?.id

        DeliveryPaymentUiState(
            isLoading = false,
            entries = entries,
            selectedOrderId = effectiveSelected,
            role = role,
            isSubmitting = ctrl.isSubmitting,
            appError = ctrl.appError,
            errorMessage = ctrl.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DeliveryPaymentUiState(isLoading = true),
    )

    private data class DeliveryDataSnapshot(
        val orderTriples: List<Triple<Order, OrderProjection, Payment?>>,
        val couriers: List<Courier>,
        val pharmacy: dev.dotp.rx.core.model.Pharmacy?,
    )

    private data class DeliveryControlSnapshot(
        val session: dev.dotp.rx.core.data.Session?,
        val courierIds: Set<String>,
        val selectedOrderId: String?,
        val isSubmitting: Boolean,
        val appError: AppError?,
        val errorMessage: String?,
    )

    fun selectOrder(orderId: String) {
        _appError.value = null
        _errorMessage.value = null
        _selectedOrderId.value = orderId
    }

    fun confirmPayment(orderId: String, note: String? = null) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.confirmPayment(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                    note = note,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
            _isSubmitting.value = false
        }
    }

    fun rejectPayment(orderId: String, note: String? = null) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.rejectPayment(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                    note = note,
                )
            ) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
            _isSubmitting.value = false
        }
    }

    fun markDelivered(orderId: String) {
        val actorId = container.currentSession.value?.userId ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _appError.value = null
            _errorMessage.value = null
            when (
                val res = container.orderRepository.markDelivered(
                    pharmacyId = pid,
                    orderId = orderId,
                    actorId = actorId,
                )
            ) {
                is Outcome.Success -> {
                    _isSubmitting.value = false
                    _events.send(DeliveryEvent.MarkedDelivered(orderId))
                }
                is Outcome.Failure -> {
                    _isSubmitting.value = false
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }
}
