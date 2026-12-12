package dev.dotp.rx.core.model

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

data class OrderPolicy(
    val answerTimeoutMinutes: Int = 15,
    val customerConfirmTimeoutMinutes: Int = 30,
    val requireInstaPayBeforePrep: Boolean = false,
) {
    init {
        require(answerTimeoutMinutes >= 0) { "answerTimeoutMinutes must be non-negative" }
        require(customerConfirmTimeoutMinutes >= 0) { "customerConfirmTimeoutMinutes must be non-negative" }
    }
}

fun Pharmacy.toOrderPolicy(): OrderPolicy = OrderPolicy(
    answerTimeoutMinutes = answerTimeoutMinutes,
    customerConfirmTimeoutMinutes = customerConfirmTimeoutMinutes,
    requireInstaPayBeforePrep = requireInstaPayBeforePrep,
)

data class TransitionContext(
    val policy: OrderPolicy = OrderPolicy(),
    val paymentMethod: PaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
    val paymentStatus: PaymentStatus = PaymentStatus.PENDING,
    val hasConfirmableItem: Boolean = false,
)

enum class DenyReason {
    TERMINAL_STATE,
    SELF_TRANSITION,
    INVALID_TRANSITION,
    CUSTOMER_CANCEL_TOO_LATE,
    EXPIRED_SYSTEM_ONLY,
    ACTOR_NOT_ALLOWED,
    NO_CONFIRMABLE_ITEMS,
    INSTAPAY_CONFIRMATION_REQUIRED,
    PAYMENT_NOT_CONFIRMED,
}

sealed interface TransitionDecision {
    data object Allowed : TransitionDecision
    data class Denied(val reason: DenyReason) : TransitionDecision
}

enum class ConflictReason {
    STATE_MISMATCH,
    TRANSITION_DENIED,
    INVALID_EVENT_PAYLOAD,
}

data class OrderConflict(
    val event: OrderEvent,
    val reason: ConflictReason,
    val denyReason: DenyReason? = null,
    val message: String,
)

data class OrderProjection(
    val status: OrderStatus?,
    val paymentStatus: PaymentStatus,
    val expiresAt: Instant?,
    val conflicts: List<OrderConflict>,
)

object OrderStateMachine {

    private data class Edge(
        val from: OrderStatus?,
        val to: OrderStatus,
    )

    private val statusAllowedActors: Map<Edge, Set<Actor>> = mapOf(
        Edge(null, OrderStatus.SENT) to setOf(Actor.CUSTOMER),

        Edge(OrderStatus.SENT, OrderStatus.UNDER_REVIEW) to setOf(Actor.STAFF),
        Edge(OrderStatus.SENT, OrderStatus.REJECTED) to setOf(Actor.STAFF),
        Edge(OrderStatus.SENT, OrderStatus.CANCELLED_BY_CUSTOMER) to setOf(Actor.CUSTOMER),
        Edge(OrderStatus.SENT, OrderStatus.EXPIRED) to setOf(Actor.SYSTEM),

        Edge(OrderStatus.UNDER_REVIEW, OrderStatus.AWAITING_CUSTOMER) to setOf(Actor.STAFF),
        Edge(OrderStatus.UNDER_REVIEW, OrderStatus.REJECTED) to setOf(Actor.STAFF),
        Edge(OrderStatus.UNDER_REVIEW, OrderStatus.CANCELLED_BY_CUSTOMER) to setOf(Actor.CUSTOMER),
        Edge(OrderStatus.UNDER_REVIEW, OrderStatus.EXPIRED) to setOf(Actor.SYSTEM),

        Edge(OrderStatus.AWAITING_CUSTOMER, OrderStatus.PREPARING) to setOf(Actor.CUSTOMER),
        Edge(OrderStatus.AWAITING_CUSTOMER, OrderStatus.UNDER_REVIEW) to setOf(Actor.CUSTOMER, Actor.STAFF),
        Edge(OrderStatus.AWAITING_CUSTOMER, OrderStatus.CANCELLED_BY_CUSTOMER) to setOf(Actor.CUSTOMER),
        Edge(OrderStatus.AWAITING_CUSTOMER, OrderStatus.CANCELLED_BY_PHARMACY) to setOf(Actor.STAFF),
        Edge(OrderStatus.AWAITING_CUSTOMER, OrderStatus.EXPIRED) to setOf(Actor.SYSTEM),

        Edge(OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY) to setOf(Actor.STAFF),
        Edge(OrderStatus.PREPARING, OrderStatus.CANCELLED_BY_PHARMACY) to setOf(Actor.STAFF),

        Edge(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED) to setOf(Actor.STAFF),
        Edge(OrderStatus.OUT_FOR_DELIVERY, OrderStatus.CANCELLED_BY_PHARMACY) to setOf(Actor.STAFF),
    )

    private data class PaymentEdge(
        val from: PaymentStatus,
        val to: PaymentStatus,
    )

    private val paymentAllowedActors: Map<PaymentEdge, Set<Actor>> = mapOf(
        PaymentEdge(PaymentStatus.PENDING, PaymentStatus.SUBMITTED) to setOf(Actor.CUSTOMER),
        PaymentEdge(PaymentStatus.PENDING, PaymentStatus.CONFIRMED) to setOf(Actor.STAFF),
        PaymentEdge(PaymentStatus.SUBMITTED, PaymentStatus.CONFIRMED) to setOf(Actor.STAFF),
        PaymentEdge(PaymentStatus.SUBMITTED, PaymentStatus.REJECTED) to setOf(Actor.STAFF),
        PaymentEdge(PaymentStatus.REJECTED, PaymentStatus.SUBMITTED) to setOf(Actor.CUSTOMER),
    )

    fun decide(
        current: OrderStatus?,
        target: OrderStatus,
        actor: Actor,
        context: TransitionContext = TransitionContext(),
    ): TransitionDecision {
        if (current != null && current.isTerminal) {
            return TransitionDecision.Denied(DenyReason.TERMINAL_STATE)
        }
        if (current == target) {
            return TransitionDecision.Denied(DenyReason.SELF_TRANSITION)
        }

        val allowedActors = statusAllowedActors[Edge(current, target)]
        if (allowedActors == null) {
            val reason = when {
                target == OrderStatus.CANCELLED_BY_CUSTOMER &&
                    (current == OrderStatus.PREPARING || current == OrderStatus.OUT_FOR_DELIVERY) -> {
                    DenyReason.CUSTOMER_CANCEL_TOO_LATE
                }
                target == OrderStatus.EXPIRED && actor != Actor.SYSTEM -> {
                    DenyReason.EXPIRED_SYSTEM_ONLY
                }
                else -> DenyReason.INVALID_TRANSITION
            }
            return TransitionDecision.Denied(reason)
        }

        if (actor !in allowedActors) {
            val reason = if (target == OrderStatus.EXPIRED) {
                DenyReason.EXPIRED_SYSTEM_ONLY
            } else {
                DenyReason.ACTOR_NOT_ALLOWED
            }
            return TransitionDecision.Denied(reason)
        }

        if (current == OrderStatus.UNDER_REVIEW &&
            target == OrderStatus.AWAITING_CUSTOMER &&
            !context.hasConfirmableItem
        ) {
            return TransitionDecision.Denied(DenyReason.NO_CONFIRMABLE_ITEMS)
        }

        if (current == OrderStatus.AWAITING_CUSTOMER &&
            target == OrderStatus.PREPARING &&
            context.policy.requireInstaPayBeforePrep &&
            context.paymentMethod == PaymentMethod.INSTAPAY &&
            context.paymentStatus != PaymentStatus.CONFIRMED
        ) {
            return TransitionDecision.Denied(DenyReason.INSTAPAY_CONFIRMATION_REQUIRED)
        }

        if (current == OrderStatus.OUT_FOR_DELIVERY &&
            target == OrderStatus.DELIVERED &&
            context.paymentStatus != PaymentStatus.CONFIRMED
        ) {
            return TransitionDecision.Denied(DenyReason.PAYMENT_NOT_CONFIRMED)
        }

        return TransitionDecision.Allowed
    }

    fun decidePayment(
        current: PaymentStatus,
        target: PaymentStatus,
        actor: Actor,
    ): TransitionDecision {
        if (current == target) {
            return TransitionDecision.Denied(DenyReason.SELF_TRANSITION)
        }
        val allowedActors = paymentAllowedActors[PaymentEdge(current, target)]
            ?: return TransitionDecision.Denied(DenyReason.INVALID_TRANSITION)
        if (actor !in allowedActors) {
            return TransitionDecision.Denied(DenyReason.ACTOR_NOT_ALLOWED)
        }
        return TransitionDecision.Allowed
    }

    /**
     * Calculates the expiration deadline for an order entering a given [status].
     * Note: Changing timeout settings in Pharmacy affects only future state transitions
     * computed via this function, never modifying past order deadlines retroactively.
     */
    fun expiresAtFor(
        status: OrderStatus,
        enteredAt: Instant,
        policy: OrderPolicy,
    ): Instant? = when (status) {
        OrderStatus.SENT,
        OrderStatus.UNDER_REVIEW -> enteredAt + policy.answerTimeoutMinutes.minutes
        OrderStatus.AWAITING_CUSTOMER -> enteredAt + policy.customerConfirmTimeoutMinutes.minutes
        OrderStatus.PREPARING,
        OrderStatus.OUT_FOR_DELIVERY,
        OrderStatus.DELIVERED,
        OrderStatus.REJECTED,
        OrderStatus.CANCELLED_BY_CUSTOMER,
        OrderStatus.CANCELLED_BY_PHARMACY,
        OrderStatus.EXPIRED -> null
    }

    private val eventComparator = Comparator<OrderEvent> { a, b ->
        val seqA = a.serverSeq
        val seqB = b.serverSeq
        val seqCmp = when {
            seqA == null && seqB == null -> 0
            seqA == null -> 1
            seqB == null -> -1
            else -> seqA.compareTo(seqB)
        }
        if (seqCmp != 0) return@Comparator seqCmp
        val timeCmp = a.occurredAt.compareTo(b.occurredAt)
        if (timeCmp != 0) return@Comparator timeCmp
        a.id.compareTo(b.id)
    }

    /**
     * Reduces an order event stream deterministically into an [OrderProjection].
     *
     * @param hasConfirmableItem Required check indicating whether the order currently has at least
     * one item with [ItemAvailability.AVAILABLE] or [ItemAvailability.ALTERNATIVE_PROPOSED].
     * The Phase 3 Postgres/Supabase database must also enforce this guard before accepting
     * `UNDER_REVIEW -> AWAITING_CUSTOMER`.
     */
    fun reduce(
        events: List<OrderEvent>,
        policy: OrderPolicy,
        initialPaymentMethod: PaymentMethod,
        hasConfirmableItem: Boolean,
    ): OrderProjection {
        val ordered = events
            .asSequence()
            .filter { it.deletedAt == null }
            .sortedWith(eventComparator)
            .distinctBy { it.id }
            .toList()

        var currentStatus: OrderStatus? = null
        var currentPaymentStatus = PaymentStatus.PENDING
        var currentExpiresAt: Instant? = null
        val conflicts = mutableListOf<OrderConflict>()

        for (event in ordered) {
            when (event.kind) {
                OrderEventKind.STATUS_CHANGE -> {
                    val target = event.toStatus
                    if (target == null) {
                        conflicts += OrderConflict(
                            event = event,
                            reason = ConflictReason.INVALID_EVENT_PAYLOAD,
                            message = "STATUS_CHANGE event missing toStatus",
                        )
                        continue
                    }
                    if (event.fromStatus != currentStatus) {
                        conflicts += OrderConflict(
                            event = event,
                            reason = ConflictReason.STATE_MISMATCH,
                            message = "Expected fromStatus=$currentStatus but event had ${event.fromStatus}",
                        )
                        continue
                    }
                    val context = TransitionContext(
                        policy = policy,
                        paymentMethod = initialPaymentMethod,
                        paymentStatus = currentPaymentStatus,
                        hasConfirmableItem = hasConfirmableItem,
                    )
                    when (val decision = decide(currentStatus, target, event.actor, context)) {
                        TransitionDecision.Allowed -> {
                            currentStatus = target
                            if (event.serverRecordedAt != null) {
                                currentExpiresAt = expiresAtFor(target, event.serverRecordedAt, policy)
                            }
                        }
                        is TransitionDecision.Denied -> {
                            conflicts += OrderConflict(
                                event = event,
                                reason = ConflictReason.TRANSITION_DENIED,
                                denyReason = decision.reason,
                                message = "Transition $currentStatus -> $target by ${event.actor} denied: ${decision.reason}",
                            )
                        }
                    }
                }

                OrderEventKind.PAYMENT_CHANGE -> {
                    val fromPayment = event.fromPayment
                    val toPayment = event.toPayment
                    if (fromPayment == null || toPayment == null) {
                        conflicts += OrderConflict(
                            event = event,
                            reason = ConflictReason.INVALID_EVENT_PAYLOAD,
                            message = "PAYMENT_CHANGE event missing fromPayment or toPayment",
                        )
                        continue
                    }
                    if (fromPayment != currentPaymentStatus) {
                        conflicts += OrderConflict(
                            event = event,
                            reason = ConflictReason.STATE_MISMATCH,
                            message = "Expected fromPayment=$currentPaymentStatus but event had $fromPayment",
                        )
                        continue
                    }
                    when (val decision = decidePayment(currentPaymentStatus, toPayment, event.actor)) {
                        TransitionDecision.Allowed -> {
                            currentPaymentStatus = toPayment
                        }
                        is TransitionDecision.Denied -> {
                            conflicts += OrderConflict(
                                event = event,
                                reason = ConflictReason.TRANSITION_DENIED,
                                denyReason = decision.reason,
                                message = "Payment transition $currentPaymentStatus -> $toPayment by ${event.actor} denied: ${decision.reason}",
                            )
                        }
                    }
                }
            }
        }

        return OrderProjection(
            status = currentStatus,
            paymentStatus = currentPaymentStatus,
            expiresAt = currentExpiresAt,
            conflicts = conflicts,
        )
    }
}
