package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ServerErrorCode
import dev.dotp.rx.core.data.NoOpOrderChangeSource
import dev.dotp.rx.core.data.OrderChangeEvent
import dev.dotp.rx.core.data.OrderChangeOperation
import dev.dotp.rx.core.data.OrderChangeSource
import dev.dotp.rx.core.data.OrderChangeTable
import dev.dotp.rx.core.data.OrderRepository
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderEvent
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderPolicy
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStateMachine
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Payment
import dev.dotp.rx.core.model.PaymentStatus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order as PostgrestSortOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseOrderRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
    private val orderChangeSource: OrderChangeSource = NoOpOrderChangeSource,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : OrderRepository {

    private val _newOrderInserts = MutableSharedFlow<String>(extraBufferCapacity = 64)
    override val newOrderInserts: Flow<String> = _newOrderInserts.asSharedFlow()

    private val _lastSyncError = MutableStateFlow<AppError?>(null)
    val lastSyncError: StateFlow<AppError?> = _lastSyncError.asStateFlow()

    private val listRefreshSignal = MutableStateFlow(0L)
    private val perOrderRefreshCounts = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val seenInsertedOrderIds = mutableSetOf<String>()
    private val insertMutex = Mutex()

    init {
        scope.launch {
            orderChangeSource.events.collect { event ->
                handleRealtimeEvent(event)
            }
        }
        scope.launch {
            orderChangeSource.pollTicks.collect {
                bumpRefresh()
            }
        }
    }

    suspend fun resetRealtimeTracking() {
        insertMutex.withLock {
            seenInsertedOrderIds.clear()
        }
        _lastSyncError.value = null
    }

    private suspend fun handleRealtimeEvent(event: OrderChangeEvent) {
        if (event.table == OrderChangeTable.ORDERS &&
            event.operation == OrderChangeOperation.INSERT &&
            !event.orderId.isNullOrBlank()
        ) {
            val isNewInsert = insertMutex.withLock {
                seenInsertedOrderIds.add(event.orderId)
            }
            if (isNewInsert) {
                _newOrderInserts.tryEmit(event.orderId)
            }
        }

        val affectedOrderId = event.orderId?.takeIf { it.isNotBlank() }
        if (affectedOrderId != null) {
            perOrderRefreshCounts.update { counts ->
                counts + (affectedOrderId to (counts[affectedOrderId] ?: 0L) + 1L)
            }
        }

        if (event.table == OrderChangeTable.ORDERS || affectedOrderId == null) {
            listRefreshSignal.value = listRefreshSignal.value + 1L
        }
    }

    private fun bumpRefresh() {
        refreshSignal.value = refreshSignal.value + 1L
    }

    private fun listTrigger(): Flow<Long> =
        combine(refreshSignal, listRefreshSignal) { globalTick, listTick -> globalTick + listTick }

    private fun orderTrigger(orderId: String): Flow<Long> =
        combine(
            refreshSignal,
            perOrderRefreshCounts.map { it[orderId] ?: 0L }.distinctUntilChanged(),
        ) { globalTick, targetedTick ->
            globalTick + targetedTick
        }

    override fun observeOrdersForCustomer(pharmacyId: String, customerId: String): Flow<List<Order>> =
        listTrigger().mapLatest {
            try {
                val rows = client.postgrest.from("orders").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("customer_id", customerId)
                    }
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<OrderRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
                _lastSyncError.value = null
                rows
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastSyncError.value = SupabaseErrorMapper.map(t)
                emptyList()
            }
        }.catch { emit(emptyList()) }

    override fun observeOrdersForPharmacy(pharmacyId: String, statusFilter: OrderStatus?): Flow<List<Order>> =
        listTrigger().mapLatest {
            try {
                val rows = client.postgrest.from("orders").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        if (statusFilter != null) {
                            eq("status", statusFilter.code)
                        }
                    }
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<OrderRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
                _lastSyncError.value = null
                rows
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _lastSyncError.value = SupabaseErrorMapper.map(t)
                emptyList()
            }
        }.catch { emit(emptyList()) }

    override fun observeOrder(pharmacyId: String, orderId: String): Flow<Order?> =
        orderTrigger(orderId).mapLatest {
            fetchOrderOrNull(pharmacyId, orderId)
        }.catch { emit(null) }

    override fun observeOrderItems(pharmacyId: String, orderId: String): Flow<List<OrderItem>> =
        orderTrigger(orderId).mapLatest {
            fetchOrderItemsOrEmpty(pharmacyId, orderId)
        }.catch { emit(emptyList()) }

    override fun observeEvents(pharmacyId: String, orderId: String): Flow<List<OrderEvent>> =
        orderTrigger(orderId).mapLatest {
            fetchOrderEventsOrEmpty(pharmacyId, orderId)
        }.catch { emit(emptyList()) }

    override fun observeProjection(pharmacyId: String, orderId: String): Flow<OrderProjection> =
        orderTrigger(orderId).mapLatest {
            val order = fetchOrderOrNull(pharmacyId, orderId)
            val events = fetchOrderEventsOrEmpty(pharmacyId, orderId)
            val items = fetchOrderItemsOrEmpty(pharmacyId, orderId)
            val pharmacy = try {
                client.postgrest.from("pharmacies").select {
                    filter { eq("id", pharmacyId) }
                }.decodeList<PharmacyRow>().firstOrNull()?.toDomain()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            if (order == null || events.isEmpty()) {
                OrderProjection(
                    status = order?.status,
                    paymentStatus = order?.paymentStatus ?: PaymentStatus.PENDING,
                    expiresAt = order?.expiresAt,
                    conflicts = emptyList(),
                )
            } else {
                val policy = pharmacy?.let {
                    OrderPolicy(
                        answerTimeoutMinutes = it.answerTimeoutMinutes,
                        customerConfirmTimeoutMinutes = it.customerConfirmTimeoutMinutes,
                        requireInstaPayBeforePrep = it.requireInstaPayBeforePrep,
                    )
                } ?: OrderPolicy()
                val confirmable = items.any {
                    it.deletedAt == null &&
                        (it.availability.code == "available" || it.availability.code == "alternative_proposed")
                }
                OrderStateMachine.reduce(
                    events = events,
                    policy = policy,
                    initialPaymentMethod = order.paymentMethod,
                    hasConfirmableItem = confirmable,
                )
            }
        }.catch {
            emit(
                OrderProjection(
                    status = null,
                    paymentStatus = PaymentStatus.PENDING,
                    expiresAt = null,
                    conflicts = emptyList(),
                ),
            )
        }

    override fun observePayment(pharmacyId: String, orderId: String): Flow<Payment?> =
        orderTrigger(orderId).mapLatest {
            try {
                client.postgrest.from("payments").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("order_id", orderId)
                    }
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<PaymentRow>()
                    .firstOrNull { it.deletedAt == null }
                    ?.toDomain()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        }.catch { emit(null) }

    override suspend fun getOrder(pharmacyId: String, orderId: String, viewer: ViewerContext): Outcome<Order> {
        return try {
            if (viewer.isPlatformAdmin) {
                val res = client.postgrest.rpc(
                    function = "admin_view_order",
                    parameters = buildJsonObject {
                        put("p_order_id", orderId)
                        put("p_reason", "Platform admin inspection")
                    },
                )
                val order = decodeOrderFromRpcOrFetch(res.data, pharmacyId, orderId)
                    ?: return Outcome.Failure(AppError.NotFound("Order", orderId, ServerErrorCode.ORDER_NOT_FOUND))
                return Outcome.Success(order)
            }
            val order = fetchOrderStrict(pharmacyId, orderId)
                ?: return Outcome.Failure(AppError.NotFound("Order", orderId, ServerErrorCode.ORDER_NOT_FOUND))
            Outcome.Success(order)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun createOrder(
        pharmacyId: String,
        order: Order,
        items: List<OrderItem>,
        actorId: String,
        autoSubmit: Boolean,
    ): Outcome<Order> {
        return try {
            val rpcPayload = buildJsonObject {
                put("p_order_id", order.id)
                put("p_pharmacy_id", pharmacyId)
                put("p_payment_method", order.paymentMethod.code)
                order.deliveryAddressId?.let { put("p_delivery_address_id", it) }
                order.deliveryZoneId?.let { put("p_delivery_zone_id", it) }
                order.customerNote?.takeIf { it.isNotBlank() }?.let { put("p_customer_note", it) }
                put("p_has_prescription", order.hasPrescription)
                put("p_auto_submit", autoSubmit)
                put(
                    "p_items",
                    buildJsonArray {
                        items.forEach { item ->
                            add(
                                buildJsonObject {
                                    put("product_unit_id", item.productUnitId)
                                    put("qty", item.requestedQty)
                                },
                            )
                        }
                    },
                )
            }
            val res = client.postgrest.rpc("create_order", rpcPayload)
            val created = decodeOrderFromRpcOrFetch(res.data, pharmacyId, order.id) ?: order
            bumpRefresh()
            Outcome.Success(created)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun submit(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.SENT,
            note = note,
        )

    override suspend fun startReview(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.UNDER_REVIEW,
            note = note,
        )

    override suspend fun proposeQuote(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        updatedItems: List<OrderItem>,
        deliveryFeePiastres: Long?,
        note: String?,
    ): Outcome<Order> {
        return try {
            for (item in updatedItems) {
                val itemPayload = buildJsonObject {
                    put("p_order_id", orderId)
                    put("p_order_item_id", item.id)
                    put("p_availability", item.availability.code)
                    put("p_unit_price_piastres", item.unitPricePiastres)
                    item.alternativeProductUnitId?.let { put("p_alternative_product_unit_id", it) }
                    item.alternativeQty?.let { put("p_alternative_qty", it) }
                    item.alternativeUnitPricePiastres?.let { put("p_alternative_unit_price_piastres", it) }
                }
                client.postgrest.rpc("staff_set_item", itemPayload)
            }
            transitionOrderRpc(
                pharmacyId = pharmacyId,
                orderId = orderId,
                toStatus = OrderStatus.AWAITING_CUSTOMER,
                deliveryFeePiastres = deliveryFeePiastres,
                note = note,
            )
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun customerConfirm(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        itemDecisions: Map<String, CustomerDecision>,
        note: String?,
    ): Outcome<Order> {
        return try {
            if (itemDecisions.isNotEmpty()) {
                val decisionsPayload = buildJsonObject {
                    put("p_order_id", orderId)
                    put(
                        "p_decisions",
                        buildJsonArray {
                            itemDecisions.forEach { (itemId, decision) ->
                                add(
                                    buildJsonObject {
                                        put("order_item_id", itemId)
                                        put("decision", decision.code)
                                    },
                                )
                            }
                        },
                    )
                }
                client.postgrest.rpc("customer_decide_items", decisionsPayload)
            }
            transitionOrderRpc(
                pharmacyId = pharmacyId,
                orderId = orderId,
                toStatus = OrderStatus.PREPARING,
                note = note,
            )
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun requestRequote(
        pharmacyId: String,
        orderId: String,
        actor: Actor,
        actorId: String,
        note: String?,
    ): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.UNDER_REVIEW,
            note = note,
        )

    override suspend fun startDelivery(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        courierId: String?,
        note: String?,
    ): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.OUT_FOR_DELIVERY,
            courierId = courierId,
            note = note,
        )

    override suspend fun markDelivered(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.DELIVERED,
            note = note,
        )

    override suspend fun cancel(
        pharmacyId: String,
        orderId: String,
        actor: Actor,
        actorId: String,
        note: String?,
    ): Outcome<Order> {
        val target = when (actor) {
            Actor.CUSTOMER -> OrderStatus.CANCELLED_BY_CUSTOMER
            Actor.STAFF -> OrderStatus.CANCELLED_BY_PHARMACY
            Actor.SYSTEM -> return Outcome.Failure(
                AppError.Forbidden("SYSTEM cannot cancel via client RPC", ServerErrorCode.EXPIRED_SYSTEM_ONLY),
            )
        }
        return transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = target,
            note = note,
        )
    }

    override suspend fun reject(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionOrderRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toStatus = OrderStatus.REJECTED,
            note = note,
        )

    override suspend fun submitPayment(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        referenceCode: String?,
        note: String?,
    ): Outcome<Order> =
        transitionPaymentRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toPayment = PaymentStatus.SUBMITTED,
            referenceCode = referenceCode,
            note = note,
        )

    override suspend fun confirmPayment(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionPaymentRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toPayment = PaymentStatus.CONFIRMED,
            note = note,
        )

    override suspend fun rejectPayment(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        transitionPaymentRpc(
            pharmacyId = pharmacyId,
            orderId = orderId,
            toPayment = PaymentStatus.REJECTED,
            note = note,
        )

    private suspend fun transitionOrderRpc(
        pharmacyId: String,
        orderId: String,
        toStatus: OrderStatus,
        courierId: String? = null,
        deliveryFeePiastres: Long? = null,
        note: String? = null,
    ): Outcome<Order> {
        return try {
            val payload = buildJsonObject {
                put("p_order_id", orderId)
                put("p_to_status", toStatus.code)
                courierId?.takeIf { it.isNotBlank() }?.let { put("p_courier_id", it) }
                deliveryFeePiastres?.let { put("p_delivery_fee_piastres", it) }
                note?.takeIf { it.isNotBlank() }?.let { put("p_note", it) }
            }
            val res = client.postgrest.rpc("transition_order", payload)
            val updated = decodeOrderFromRpcOrFetch(res.data, pharmacyId, orderId)
                ?: return Outcome.Failure(AppError.NotFound("Order", orderId, ServerErrorCode.ORDER_NOT_FOUND))
            perOrderRefreshCounts.update { it + (orderId to (it[orderId] ?: 0L) + 1L) }
            bumpRefresh()
            Outcome.Success(updated)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    private suspend fun transitionPaymentRpc(
        pharmacyId: String,
        orderId: String,
        toPayment: PaymentStatus,
        referenceCode: String? = null,
        note: String? = null,
    ): Outcome<Order> {
        return try {
            val payload = buildJsonObject {
                put("p_order_id", orderId)
                put("p_to_payment", toPayment.code)
                referenceCode?.takeIf { it.isNotBlank() }?.let { put("p_reference_code", it) }
                note?.takeIf { it.isNotBlank() }?.let { put("p_note", it) }
            }
            val res = client.postgrest.rpc("transition_payment", payload)
            val updated = decodeOrderFromRpcOrFetch(res.data, pharmacyId, orderId)
                ?: return Outcome.Failure(AppError.NotFound("Order", orderId, ServerErrorCode.ORDER_NOT_FOUND))
            perOrderRefreshCounts.update { it + (orderId to (it[orderId] ?: 0L) + 1L) }
            bumpRefresh()
            Outcome.Success(updated)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    private suspend fun decodeOrderFromRpcOrFetch(rawData: String, pharmacyId: String, fallbackOrderId: String): Order? {
        val trimmed = rawData.trim()
        if (trimmed.isNotEmpty() && trimmed != "null") {
            runCatching {
                SupabaseJson.decodeFromString(OrderRow.serializer(), trimmed).toDomain()
            }.getOrNull()?.let { return it }

            runCatching {
                SupabaseJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(OrderRow.serializer()), trimmed)
                    .firstOrNull()?.toDomain()
            }.getOrNull()?.let { return it }

            val extractedId = runCatching {
                when (val elem = SupabaseJson.parseToJsonElement(trimmed)) {
                    is JsonPrimitive -> elem.contentOrNull
                    is JsonObject -> (elem["order_id"] as? JsonPrimitive)?.contentOrNull
                        ?: (elem["id"] as? JsonPrimitive)?.contentOrNull
                    else -> null
                }
            }.getOrNull()
            if (!extractedId.isNullOrBlank()) {
                return fetchOrderOrNull(pharmacyId, extractedId)
            }
        }
        return fetchOrderOrNull(pharmacyId, fallbackOrderId)
    }

    private suspend fun fetchOrderStrict(pharmacyId: String, orderId: String): Order? =
        client.postgrest.from("orders").select {
            filter {
                eq("pharmacy_id", pharmacyId)
                eq("id", orderId)
            }
        }.decodeList<OrderRow>()
            .firstOrNull { it.deletedAt == null }
            ?.toDomain()

    private suspend fun fetchOrderOrNull(pharmacyId: String, orderId: String): Order? =
        try {
            fetchOrderStrict(pharmacyId, orderId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _lastSyncError.value = SupabaseErrorMapper.map(t)
            null
        }

    private suspend fun fetchOrderItemsOrEmpty(pharmacyId: String, orderId: String): List<OrderItem> =
        try {
            client.postgrest.from("order_items").select {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("order_id", orderId)
                }
            }.decodeList<OrderItemRow>()
                .filter { it.deletedAt == null }
                .map { it.toDomain() }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _lastSyncError.value = SupabaseErrorMapper.map(t)
            emptyList()
        }

    private suspend fun fetchOrderEventsOrEmpty(pharmacyId: String, orderId: String): List<OrderEvent> =
        try {
            client.postgrest.from("order_events").select {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("order_id", orderId)
                }
                order("server_seq", PostgrestSortOrder.ASCENDING)
            }.decodeList<OrderEventRow>()
                .filter { it.deletedAt == null }
                .map { it.toDomain() }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _lastSyncError.value = SupabaseErrorMapper.map(t)
            emptyList()
        }
}
