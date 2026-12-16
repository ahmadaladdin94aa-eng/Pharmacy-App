package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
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
import dev.dotp.rx.core.model.OrderEventKind
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderPolicy
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStateMachine
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Payment
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.PushToken
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.TransitionContext
import dev.dotp.rx.core.model.TransitionDecision
import dev.dotp.rx.core.model.toOrderPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random
import kotlin.time.Instant

/**
 * Deterministic in-memory server coordinator for :core:data fakes.
 *
 * Assigns per-pharmacy sequential order numbers on first sync, monotonic [OrderEvent.serverSeq],
 * and server-derived [OrderEvent.serverRecordedAt] from the injected [TimeProvider], and runs
 * [runExpiryJob] to emit SYSTEM EXPIRED events.
 */
class FakeServer(
    val timeProvider: TimeProvider,
    seed: Long = 20261210L,
) {
    val random: Random = Random(seed)
    val idGenerator: UuidV7Generator = UuidV7Generator(timeProvider = timeProvider, random = random)
    val mutex: Mutex = Mutex()

    internal val sessionFlow = MutableStateFlow<Session?>(null)
    internal val pharmaciesFlow = MutableStateFlow<Map<String, Pharmacy>>(emptyMap())
    internal val staffFlow = MutableStateFlow<Map<String, StaffUser>>(emptyMap())
    internal val customersFlow = MutableStateFlow<Map<String, Customer>>(emptyMap())
    internal val addressesFlow = MutableStateFlow<Map<String, Address>>(emptyMap())
    internal val productsFlow = MutableStateFlow<Map<String, Product>>(emptyMap())
    internal val productUnitsFlow = MutableStateFlow<Map<String, ProductUnit>>(emptyMap())
    internal val zonesFlow = MutableStateFlow<Map<String, DeliveryZone>>(emptyMap())
    internal val couriersFlow = MutableStateFlow<Map<String, Courier>>(emptyMap())
    internal val ordersFlow = MutableStateFlow<Map<String, Order>>(emptyMap())
    internal val orderItemsFlow = MutableStateFlow<Map<String, List<OrderItem>>>(emptyMap())
    internal val orderEventsFlow = MutableStateFlow<Map<String, List<OrderEvent>>>(emptyMap())
    internal val orderProjectionsFlow = MutableStateFlow<Map<String, OrderProjection>>(emptyMap())
    internal val paymentsFlow = MutableStateFlow<Map<String, Payment>>(emptyMap())
    internal val prescriptionsFlow = MutableStateFlow<Map<String, Prescription>>(emptyMap())
    internal val auditEntriesFlow = MutableStateFlow<List<AuditEntry>>(emptyList())
    internal val consentsFlow = MutableStateFlow<Map<String, Consent>>(emptyMap())
    internal val subscriptionsFlow = MutableStateFlow<Map<String, Subscription>>(emptyMap())
    internal val pushTokensFlow = MutableStateFlow<Map<String, PushToken>>(emptyMap())

    private val orderNumberCounters = mutableMapOf<String, Int>()
    private var nextServerSeq: Long = 1L

    /** Test-only hook invoked inside createPharmacy after writing the Pharmacy and before writing owner/zone/subscription. */
    var afterCreatePharmacyBeforeChildrenHook: (() -> Unit)? = null

    internal fun nextSeq(): Long = nextServerSeq++

    internal fun nextOrderNumber(pharmacyId: String): String {
        val next = (orderNumberCounters[pharmacyId] ?: 0) + 1
        orderNumberCounters[pharmacyId] = next
        return "RX-${next.toString().padStart(4, '0')}"
    }

    internal fun policyFor(pharmacyId: String): OrderPolicy =
        pharmaciesFlow.value[pharmacyId]?.toOrderPolicy() ?: OrderPolicy()

    internal fun hasConfirmableItem(items: List<OrderItem>): Boolean =
        items.any {
            it.deletedAt == null &&
                (it.availability == ItemAvailability.AVAILABLE ||
                    it.availability == ItemAvailability.ALTERNATIVE_PROPOSED)
        }

    internal fun checkTenant(scopedPharmacyId: String?, requestedPharmacyId: String): AppError.Forbidden? {
        if (scopedPharmacyId != null && scopedPharmacyId != requestedPharmacyId) {
            return AppError.Forbidden("Repository scoped to $scopedPharmacyId cannot access $requestedPharmacyId")
        }
        return null
    }

    internal fun checkViewer(
        pharmacyId: String,
        viewer: ViewerContext,
    ): AppError.Forbidden? {
        if (!viewer.isPlatformAdmin && viewer.pharmacyId != pharmacyId) {
            return AppError.Forbidden("Viewer ${viewer.userId} cannot access tenant $pharmacyId")
        }
        return null
    }

    internal fun resolveStaffRole(pharmacyId: String, actorId: String): StaffRole? {
        val staffUser = staffFlow.value[actorId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null && it.isActive }
        if (staffUser != null) return staffUser.role

        val courierMatch = couriersFlow.value[actorId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null && it.isActive }
        if (courierMatch != null) return StaffRole.COURIER

        val currentSession = sessionFlow.value
        if (currentSession != null &&
            currentSession.userId == actorId &&
            (currentSession.pharmacyId == null || currentSession.pharmacyId == pharmacyId)
        ) {
            return currentSession.role
        }
        return null
    }

    internal fun actorCourierIds(pharmacyId: String, actorId: String): Set<String> =
        buildSet {
            couriersFlow.value.values
                .filter {
                    it.pharmacyId == pharmacyId &&
                        it.deletedAt == null &&
                        (it.id == actorId || it.staffUserId == actorId)
                }
                .forEach { add(it.id) }
            add(actorId)
        }

    internal fun enforceStaffPermission(
        pharmacyId: String,
        actorId: String,
        permission: Permission,
        orderCourierId: String? = null,
    ): AppError.Forbidden? {
        val role = resolveStaffRole(pharmacyId, actorId)
            ?: return AppError.Forbidden("Actor $actorId has no active staff role in pharmacy $pharmacyId")
        val allowed = Permissions.allowsAssignedDeliveryAction(
            role = role,
            orderCourierId = orderCourierId,
            actorCourierIds = actorCourierIds(pharmacyId, actorId),
            permission = permission,
        )
        return if (allowed) {
            null
        } else {
            AppError.Forbidden("Role ${role.code} lacks permission ${permission.code}")
        }
    }

    internal fun enforceCatalogEditPermission(pharmacyId: String): AppError.Forbidden? =
        enforceSessionPermission(pharmacyId, Permission.EDIT_PRODUCTS)

    internal fun enforceSessionPermission(pharmacyId: String, permission: Permission): AppError.Forbidden? {
        val session = sessionFlow.value ?: return null
        if (session.isPlatformAdmin) return null
        if (session.pharmacyId != null && session.pharmacyId != pharmacyId) {
            return AppError.Forbidden("Session pharmacy ${session.pharmacyId} cannot perform action for $pharmacyId")
        }
        val role = session.role ?: return null
        return if (Permissions.allows(role, permission)) {
            null
        } else {
            AppError.Forbidden("Role ${role.code} lacks permission ${permission.code}")
        }
    }

    internal fun isHealthDataConsentRevoked(pharmacyId: String, customerId: String): Boolean {
        val latest = consentsFlow.value.values
            .filter {
                it.pharmacyId == pharmacyId &&
                    it.customerId == customerId &&
                    it.deletedAt == null &&
                    it.consentType == ConsentType.HEALTH_DATA
            }
            .withIndex()
            .maxWithOrNull(compareBy<IndexedValue<Consent>>({ it.value.grantedAt }, { it.value.createdAt }, { it.index }))
            ?.value
            ?: return false
        return !latest.granted || latest.revokedAt != null
    }

    internal suspend fun createOrderInternal(
        scopedPharmacyId: String?,
        pharmacyId: String,
        order: Order,
        items: List<OrderItem>,
        actorId: String,
        autoSubmit: Boolean,
    ): Outcome<Order> = mutex.withLock {
        checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (order.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Order pharmacyId mismatch"))
        }
        if (items.any { it.pharmacyId != pharmacyId || it.orderId != order.id }) {
            return@withLock Outcome.Failure(AppError.Validation("items", "OrderItem tenant or orderId mismatch"))
        }
        if (isHealthDataConsentRevoked(pharmacyId, order.customerId)) {
            return@withLock Outcome.Failure(
                AppError.Forbidden("Health data consent was revoked; re-grant consent in Account to place orders."),
            )
        }
        val currentPharmacy = pharmaciesFlow.value[pharmacyId]?.takeIf { it.deletedAt == null }
        if (currentPharmacy != null && !currentPharmacy.acceptingOrders) {
            val message = currentPharmacy.closedMessageAr
                ?: currentPharmacy.closedMessageEn
                ?: "Pharmacy is not accepting orders at this time."
            return@withLock Outcome.Failure(AppError.Forbidden(message))
        }

        val now = timeProvider.now()
        val subtotal = MoneyMath.subtotalPiastres(items)
        val total = MoneyMath.totalPiastres(subtotal, order.deliveryFeePiastres)
        val customer = customersFlow.value[order.customerId]?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
        val storedOrder = order.copy(
            customerNameSnapshot = order.customerNameSnapshot ?: customer?.fullName,
            customerPhoneSnapshot = order.customerPhoneSnapshot ?: customer?.phone,
            orderNumber = null,
            subtotalPiastres = subtotal,
            totalPiastres = total,
            createdAt = now,
            updatedAt = now,
        )
        ordersFlow.value = ordersFlow.value + (storedOrder.id to storedOrder)
        orderItemsFlow.value = orderItemsFlow.value + (storedOrder.id to items)
        orderEventsFlow.value = orderEventsFlow.value + (storedOrder.id to emptyList())
        orderProjectionsFlow.value = orderProjectionsFlow.value + (
            storedOrder.id to OrderProjection(
                status = null,
                paymentStatus = PaymentStatus.PENDING,
                expiresAt = null,
                conflicts = emptyList(),
            )
            )

        if (!autoSubmit) {
            return@withLock Outcome.Success(storedOrder)
        }

        applyStatusEventLocked(
            pharmacyId = pharmacyId,
            orderId = storedOrder.id,
            target = OrderStatus.SENT,
            actor = Actor.CUSTOMER,
            actorId = actorId,
            note = null,
        )
    }

    internal suspend fun runStatusCommand(
        scopedPharmacyId: String?,
        pharmacyId: String,
        orderId: String,
        target: OrderStatus,
        actor: Actor,
        actorId: String,
        note: String? = null,
        updatedItems: List<OrderItem>? = null,
        itemDecisions: Map<String, CustomerDecision>? = null,
        deliveryFeePiastres: Long? = null,
        courierId: String? = null,
    ): Outcome<Order> = mutex.withLock {
        checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        applyStatusEventLocked(
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = target,
            actor = actor,
            actorId = actorId,
            note = note,
            updatedItems = updatedItems,
            itemDecisions = itemDecisions,
            deliveryFeePiastres = deliveryFeePiastres,
            courierId = courierId,
        )
    }

    internal suspend fun runPaymentCommand(
        scopedPharmacyId: String?,
        pharmacyId: String,
        orderId: String,
        target: PaymentStatus,
        actor: Actor,
        actorId: String,
        referenceCode: String? = null,
        note: String? = null,
    ): Outcome<Order> = mutex.withLock {
        checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        val order = ordersFlow.value[orderId]
            ?: return@withLock Outcome.Failure(AppError.NotFound("Order", orderId))
        if (order.pharmacyId != pharmacyId || order.deletedAt != null) {
            return@withLock Outcome.Failure(AppError.NotFound("Order", orderId))
        }

        if (actor == Actor.STAFF) {
            enforceStaffPermission(
                pharmacyId = pharmacyId,
                actorId = actorId,
                permission = Permission.CONFIRM_PAYMENT,
            )?.let { return@withLock Outcome.Failure(it) }
        }

        val items = orderItemsFlow.value[orderId].orEmpty()
        val policy = policyFor(pharmacyId)
        val confirmable = hasConfirmableItem(items)
        val events = orderEventsFlow.value[orderId].orEmpty()
        val currentProjection = OrderStateMachine.reduce(
            events = events,
            policy = policy,
            initialPaymentMethod = order.paymentMethod,
            hasConfirmableItem = confirmable,
        )

        val decision = OrderStateMachine.decidePayment(currentProjection.paymentStatus, target, actor)
        if (decision is TransitionDecision.Denied) {
            return@withLock Outcome.Failure(
                AppError.Conflict("Payment transition ${currentProjection.paymentStatus} -> $target denied: ${decision.reason}"),
            )
        }

        val now = timeProvider.now()
        val event = OrderEvent(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            orderId = orderId,
            kind = OrderEventKind.PAYMENT_CHANGE,
            actor = actor,
            actorId = actorId,
            fromPayment = currentProjection.paymentStatus,
            toPayment = target,
            occurredAt = now,
            serverSeq = nextSeq(),
            serverRecordedAt = now,
            note = note,
            createdAt = now,
            updatedAt = now,
        )

        val newEvents = events + event
        val nextProjection = OrderStateMachine.reduce(
            events = newEvents,
            policy = policy,
            initialPaymentMethod = order.paymentMethod,
            hasConfirmableItem = confirmable,
        )

        val assignedOrderNumber = order.orderNumber ?: nextOrderNumber(pharmacyId)
        val updatedOrder = order.copy(
            orderNumber = assignedOrderNumber,
            status = nextProjection.status ?: order.status,
            paymentStatus = nextProjection.paymentStatus,
            expiresAt = nextProjection.expiresAt,
            updatedAt = now,
        )
        ordersFlow.value = ordersFlow.value + (orderId to updatedOrder)
        orderEventsFlow.value = orderEventsFlow.value + (orderId to newEvents)
        orderProjectionsFlow.value = orderProjectionsFlow.value + (orderId to nextProjection)

        val existingPayment = paymentsFlow.value.values.firstOrNull { it.orderId == orderId && it.pharmacyId == pharmacyId }
        val paymentRecord = if (existingPayment != null) {
            existingPayment.copy(
                status = nextProjection.paymentStatus,
                referenceCode = referenceCode ?: existingPayment.referenceCode,
                confirmedByStaffId = if (nextProjection.paymentStatus == PaymentStatus.CONFIRMED) actorId else existingPayment.confirmedByStaffId,
                confirmedAt = if (nextProjection.paymentStatus == PaymentStatus.CONFIRMED) now else existingPayment.confirmedAt,
                updatedAt = now,
            )
        } else {
            Payment(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                orderId = orderId,
                method = order.paymentMethod,
                status = nextProjection.paymentStatus,
                amountPiastres = updatedOrder.totalPiastres,
                referenceCode = referenceCode,
                confirmedByStaffId = if (nextProjection.paymentStatus == PaymentStatus.CONFIRMED) actorId else null,
                confirmedAt = if (nextProjection.paymentStatus == PaymentStatus.CONFIRMED) now else null,
                createdAt = now,
                updatedAt = now,
            )
        }
        paymentsFlow.value = paymentsFlow.value + (paymentRecord.id to paymentRecord)

        Outcome.Success(updatedOrder)
    }

    private fun applyStatusEventLocked(
        pharmacyId: String,
        orderId: String,
        target: OrderStatus,
        actor: Actor,
        actorId: String,
        note: String?,
        updatedItems: List<OrderItem>? = null,
        itemDecisions: Map<String, CustomerDecision>? = null,
        deliveryFeePiastres: Long? = null,
        courierId: String? = null,
    ): Outcome<Order> {
        val order = ordersFlow.value[orderId]
            ?: return Outcome.Failure(AppError.NotFound("Order", orderId))
        if (order.pharmacyId != pharmacyId || order.deletedAt != null) {
            return Outcome.Failure(AppError.NotFound("Order", orderId))
        }

        val existingItems = orderItemsFlow.value[orderId].orEmpty()
        val candidateItems = when {
            updatedItems != null -> {
                if (updatedItems.any { it.pharmacyId != pharmacyId || it.orderId != orderId }) {
                    return Outcome.Failure(AppError.Validation("items", "OrderItem tenant or orderId mismatch"))
                }
                updatedItems
            }
            itemDecisions != null && itemDecisions.isNotEmpty() -> {
                existingItems.map { item ->
                    val decision = itemDecisions[item.id]
                    if (decision != null) item.copy(customerDecision = decision) else item
                }
            }
            else -> existingItems
        }

        val priceDiffEntries = if (actor == Actor.STAFF && target == OrderStatus.AWAITING_CUSTOMER) {
            detectPriceChanges(
                pharmacyId = pharmacyId,
                order = order,
                existingItems = existingItems,
                candidateItems = candidateItems,
                deliveryFeePiastres = deliveryFeePiastres,
            )
        } else {
            emptyList()
        }

        if (actor == Actor.STAFF) {
            val requiredPermission = when (target) {
                OrderStatus.UNDER_REVIEW,
                OrderStatus.AWAITING_CUSTOMER,
                OrderStatus.REJECTED,
                OrderStatus.CANCELLED_BY_PHARMACY -> Permission.REVIEW_ORDER
                OrderStatus.OUT_FOR_DELIVERY -> Permission.PREPARE_AND_DISPATCH
                OrderStatus.DELIVERED -> Permission.MARK_DELIVERED
                else -> Permission.REVIEW_ORDER
            }
            enforceStaffPermission(
                pharmacyId = pharmacyId,
                actorId = actorId,
                permission = requiredPermission,
                orderCourierId = courierId ?: order.courierId,
            )?.let { return Outcome.Failure(it) }

            if (priceDiffEntries.isNotEmpty()) {
                enforceStaffPermission(
                    pharmacyId = pharmacyId,
                    actorId = actorId,
                    permission = Permission.EDIT_PRICES,
                )?.let { return Outcome.Failure(it) }
            }
        }

        val policy = policyFor(pharmacyId)
        val events = orderEventsFlow.value[orderId].orEmpty()
        val existingConfirmable = hasConfirmableItem(existingItems)
        val currentProjection = OrderStateMachine.reduce(
            events = events,
            policy = policy,
            initialPaymentMethod = order.paymentMethod,
            hasConfirmableItem = existingConfirmable,
        )

        val candidateConfirmable = hasConfirmableItem(candidateItems)
        val context = TransitionContext(
            policy = policy,
            paymentMethod = order.paymentMethod,
            paymentStatus = currentProjection.paymentStatus,
            hasConfirmableItem = candidateConfirmable,
        )

        val decision = OrderStateMachine.decide(
            current = currentProjection.status,
            target = target,
            actor = actor,
            context = context,
        )
        if (decision is TransitionDecision.Denied) {
            return Outcome.Failure(
                AppError.Conflict("Transition ${currentProjection.status} -> $target by $actor denied: ${decision.reason}"),
            )
        }

        val now = timeProvider.now()
        val event = OrderEvent(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            orderId = orderId,
            kind = OrderEventKind.STATUS_CHANGE,
            actor = actor,
            actorId = actorId,
            fromStatus = currentProjection.status,
            toStatus = target,
            occurredAt = now,
            serverSeq = nextSeq(),
            serverRecordedAt = now,
            note = note,
            createdAt = now,
            updatedAt = now,
        )

        val newEvents = events + event
        val nextProjection = OrderStateMachine.reduce(
            events = newEvents,
            policy = policy,
            initialPaymentMethod = order.paymentMethod,
            hasConfirmableItem = candidateConfirmable,
        )

        val finalFee = deliveryFeePiastres ?: order.deliveryFeePiastres
        val finalSubtotal = MoneyMath.subtotalPiastres(candidateItems)
        val finalTotal = MoneyMath.totalPiastres(finalSubtotal, finalFee)
        val assignedOrderNumber = order.orderNumber ?: nextOrderNumber(pharmacyId)

        val updatedOrder = order.copy(
            orderNumber = assignedOrderNumber,
            status = nextProjection.status ?: order.status,
            paymentStatus = nextProjection.paymentStatus,
            expiresAt = nextProjection.expiresAt,
            courierId = courierId ?: order.courierId,
            deliveryFeePiastres = finalFee,
            subtotalPiastres = finalSubtotal,
            totalPiastres = finalTotal,
            updatedAt = now,
        )

        ordersFlow.value = ordersFlow.value + (orderId to updatedOrder)
        orderItemsFlow.value = orderItemsFlow.value + (orderId to candidateItems)
        orderEventsFlow.value = orderEventsFlow.value + (orderId to newEvents)
        orderProjectionsFlow.value = orderProjectionsFlow.value + (orderId to nextProjection)

        if (actor == Actor.STAFF && priceDiffEntries.isNotEmpty()) {
            val staffRole = resolveStaffRole(pharmacyId, actorId)
            auditEntriesFlow.value = auditEntriesFlow.value + AuditEntry(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                actorId = actorId,
                actorRole = staffRole,
                action = AuditAction.EDIT_ORDER_PRICING,
                targetType = "order",
                targetId = orderId,
                metadata = mapOf("changes" to priceDiffEntries),
                createdAt = now,
            )
        }

        return Outcome.Success(updatedOrder)
    }

    private fun detectPriceChanges(
        pharmacyId: String,
        order: Order,
        existingItems: List<OrderItem>,
        candidateItems: List<OrderItem>,
        deliveryFeePiastres: Long?,
    ): List<Map<String, Any?>> {
        val changes = mutableListOf<Map<String, Any?>>()
        if (deliveryFeePiastres != null && deliveryFeePiastres != order.deliveryFeePiastres) {
            changes += mapOf(
                "field" to "deliveryFeePiastres",
                "old" to order.deliveryFeePiastres,
                "new" to deliveryFeePiastres,
            )
        }
        val oldById = existingItems.associateBy { it.id }
        candidateItems.forEach { updated ->
            val old = oldById[updated.id]
            if (old != null && updated.unitPricePiastres != old.unitPricePiastres) {
                changes += mapOf(
                    "field" to "itemUnitPrice",
                    "itemId" to updated.id,
                    "old" to old.unitPricePiastres,
                    "new" to updated.unitPricePiastres,
                )
            }
            if (updated.availability == ItemAvailability.ALTERNATIVE_PROPOSED && updated.alternativeUnitPricePiastres != null) {
                val catalogAltPrice = updated.alternativeProductUnitId?.let { unitId ->
                    productUnitsFlow.value[unitId]
                        ?.takeIf { it.pharmacyId == pharmacyId }
                        ?.pricePiastres
                }
                val baselinePrice = old?.alternativeUnitPricePiastres ?: catalogAltPrice
                if (baselinePrice != null && updated.alternativeUnitPricePiastres != baselinePrice) {
                    changes += mapOf(
                        "field" to "alternativeUnitPrice",
                        "itemId" to updated.id,
                        "old" to baselinePrice,
                        "new" to updated.alternativeUnitPricePiastres,
                    )
                }
            }
        }
        return changes
    }

    /**
     * Appends SYSTEM [OrderStatus.EXPIRED] events for orders whose server [Order.expiresAt]
     * is at or before [now]. The ONLY way orders expire.
     */
    suspend fun runExpiryJob(now: Instant = timeProvider.now()): List<Order> = mutex.withLock {
        val expiredOrders = mutableListOf<Order>()
        val currentOrders = ordersFlow.value.values.toList()
        for (order in currentOrders) {
            if (order.deletedAt != null || order.status.isTerminal) continue
            val expiresAt = order.expiresAt ?: continue
            if (expiresAt > now) continue

            val items = orderItemsFlow.value[order.id].orEmpty()
            val policy = policyFor(order.pharmacyId)
            val confirmable = hasConfirmableItem(items)
            val events = orderEventsFlow.value[order.id].orEmpty()
            val projection = OrderStateMachine.reduce(
                events = events,
                policy = policy,
                initialPaymentMethod = order.paymentMethod,
                hasConfirmableItem = confirmable,
            )
            val currentStatus = projection.status ?: continue
            val decision = OrderStateMachine.decide(
                current = currentStatus,
                target = OrderStatus.EXPIRED,
                actor = Actor.SYSTEM,
                context = TransitionContext(
                    policy = policy,
                    paymentMethod = order.paymentMethod,
                    paymentStatus = projection.paymentStatus,
                    hasConfirmableItem = confirmable,
                ),
            )
            if (decision !is TransitionDecision.Allowed) continue

            val expiryEvent = OrderEvent(
                id = idGenerator.nextId(),
                pharmacyId = order.pharmacyId,
                orderId = order.id,
                kind = OrderEventKind.STATUS_CHANGE,
                actor = Actor.SYSTEM,
                actorId = null,
                fromStatus = currentStatus,
                toStatus = OrderStatus.EXPIRED,
                occurredAt = now,
                serverSeq = nextSeq(),
                serverRecordedAt = now,
                note = "Expired by server job",
                createdAt = now,
                updatedAt = now,
            )
            val updatedEvents = events + expiryEvent
            val nextProjection = OrderStateMachine.reduce(
                events = updatedEvents,
                policy = policy,
                initialPaymentMethod = order.paymentMethod,
                hasConfirmableItem = confirmable,
            )
            val updatedOrder = order.copy(
                status = nextProjection.status ?: OrderStatus.EXPIRED,
                paymentStatus = nextProjection.paymentStatus,
                expiresAt = nextProjection.expiresAt,
                updatedAt = now,
            )
            ordersFlow.value = ordersFlow.value + (order.id to updatedOrder)
            orderEventsFlow.value = orderEventsFlow.value + (order.id to updatedEvents)
            orderProjectionsFlow.value = orderProjectionsFlow.value + (order.id to nextProjection)
            expiredOrders += updatedOrder
        }
        expiredOrders
    }

    internal suspend fun appendAuditLocked(entry: AuditEntry) {
        auditEntriesFlow.value = auditEntriesFlow.value + entry
    }

    internal fun buildAuditEntry(
        pharmacyId: String,
        viewer: ViewerContext,
        action: AuditAction,
        targetType: String,
        targetId: String,
        metadata: Map<String, Any?>? = null,
    ): AuditEntry = AuditEntry(
        id = idGenerator.nextId(),
        pharmacyId = pharmacyId,
        actorId = viewer.userId,
        actorRole = viewer.role,
        action = action,
        targetType = targetType,
        targetId = targetId,
        metadata = metadata,
        createdAt = timeProvider.now(),
    )
}
