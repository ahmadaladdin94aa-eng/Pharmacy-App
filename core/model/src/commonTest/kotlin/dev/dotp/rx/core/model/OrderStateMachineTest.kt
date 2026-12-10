package dev.dotp.rx.core.model

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OrderStateMachineTest {

    private val t0 = Instant.parse("2026-12-10T10:00:00Z")
    private val defaultPolicy = OrderPolicy(
        answerTimeoutMinutes = 15,
        customerConfirmTimeoutMinutes = 30,
        requireInstaPayBeforePrep = false,
    )

    private fun expectedDecision(
        from: OrderStatus?,
        to: OrderStatus,
        actor: Actor,
    ): TransitionDecision {
        if (from != null && from.isTerminal) {
            return TransitionDecision.Denied(DenyReason.TERMINAL_STATE)
        }
        if (from == to) {
            return TransitionDecision.Denied(DenyReason.SELF_TRANSITION)
        }
        val allowed = when (from to to) {
            (null to OrderStatus.SENT) -> setOf(Actor.CUSTOMER)
            (OrderStatus.SENT to OrderStatus.UNDER_REVIEW) -> setOf(Actor.STAFF)
            (OrderStatus.SENT to OrderStatus.REJECTED) -> setOf(Actor.STAFF)
            (OrderStatus.SENT to OrderStatus.CANCELLED_BY_CUSTOMER) -> setOf(Actor.CUSTOMER)
            (OrderStatus.SENT to OrderStatus.EXPIRED) -> setOf(Actor.SYSTEM)

            (OrderStatus.UNDER_REVIEW to OrderStatus.AWAITING_CUSTOMER) -> setOf(Actor.STAFF)
            (OrderStatus.UNDER_REVIEW to OrderStatus.REJECTED) -> setOf(Actor.STAFF)
            (OrderStatus.UNDER_REVIEW to OrderStatus.CANCELLED_BY_CUSTOMER) -> setOf(Actor.CUSTOMER)
            (OrderStatus.UNDER_REVIEW to OrderStatus.EXPIRED) -> setOf(Actor.SYSTEM)

            (OrderStatus.AWAITING_CUSTOMER to OrderStatus.PREPARING) -> setOf(Actor.CUSTOMER)
            (OrderStatus.AWAITING_CUSTOMER to OrderStatus.UNDER_REVIEW) -> setOf(Actor.CUSTOMER, Actor.STAFF)
            (OrderStatus.AWAITING_CUSTOMER to OrderStatus.CANCELLED_BY_CUSTOMER) -> setOf(Actor.CUSTOMER)
            (OrderStatus.AWAITING_CUSTOMER to OrderStatus.CANCELLED_BY_PHARMACY) -> setOf(Actor.STAFF)
            (OrderStatus.AWAITING_CUSTOMER to OrderStatus.EXPIRED) -> setOf(Actor.SYSTEM)

            (OrderStatus.PREPARING to OrderStatus.OUT_FOR_DELIVERY) -> setOf(Actor.STAFF)
            (OrderStatus.PREPARING to OrderStatus.CANCELLED_BY_PHARMACY) -> setOf(Actor.STAFF)

            (OrderStatus.OUT_FOR_DELIVERY to OrderStatus.DELIVERED) -> setOf(Actor.STAFF)
            (OrderStatus.OUT_FOR_DELIVERY to OrderStatus.CANCELLED_BY_PHARMACY) -> setOf(Actor.STAFF)

            else -> null
        }

        if (allowed == null) {
            val reason = when {
                to == OrderStatus.CANCELLED_BY_CUSTOMER &&
                    (from == OrderStatus.PREPARING || from == OrderStatus.OUT_FOR_DELIVERY) -> {
                    DenyReason.CUSTOMER_CANCEL_TOO_LATE
                }
                to == OrderStatus.EXPIRED && actor != Actor.SYSTEM -> {
                    DenyReason.EXPIRED_SYSTEM_ONLY
                }
                else -> DenyReason.INVALID_TRANSITION
            }
            return TransitionDecision.Denied(reason)
        }

        if (actor !in allowed) {
            val reason = if (to == OrderStatus.EXPIRED) {
                DenyReason.EXPIRED_SYSTEM_ONLY
            } else {
                DenyReason.ACTOR_NOT_ALLOWED
            }
            return TransitionDecision.Denied(reason)
        }

        return TransitionDecision.Allowed
    }

    @Test
    fun exhaustiveStatusTransitionMatrixMatchesSpec() {
        val fromStates: List<OrderStatus?> = listOf(null) + OrderStatus.entries
        val satisfiedContext = TransitionContext(
            policy = defaultPolicy,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            paymentStatus = PaymentStatus.CONFIRMED,
            hasConfirmableItem = true,
        )

        var checkedCount = 0
        for (from in fromStates) {
            for (to in OrderStatus.entries) {
                for (actor in Actor.entries) {
                    val actual = OrderStateMachine.decide(from, to, actor, satisfiedContext)
                    val expected = expectedDecision(from, to, actor)
                    assertEquals(expected, actual, "Mismatch for ($from -> $to, actor=$actor)")
                    checkedCount++
                }
            }
        }
        assertEquals(11 * 10 * 3, checkedCount)
    }

    @Test
    fun exhaustivePaymentTransitionMatrixMatchesSpec() {
        val allowed = setOf(
            Triple(PaymentStatus.PENDING, PaymentStatus.SUBMITTED, Actor.CUSTOMER),
            Triple(PaymentStatus.PENDING, PaymentStatus.CONFIRMED, Actor.STAFF),
            Triple(PaymentStatus.SUBMITTED, PaymentStatus.CONFIRMED, Actor.STAFF),
            Triple(PaymentStatus.SUBMITTED, PaymentStatus.REJECTED, Actor.STAFF),
            Triple(PaymentStatus.REJECTED, PaymentStatus.SUBMITTED, Actor.CUSTOMER),
        )
        val validEdges = allowed.map { it.first to it.second }.toSet()

        for (from in PaymentStatus.entries) {
            for (to in PaymentStatus.entries) {
                for (actor in Actor.entries) {
                    val actual = OrderStateMachine.decidePayment(from, to, actor)
                    val expected = when {
                        from == to -> TransitionDecision.Denied(DenyReason.SELF_TRANSITION)
                        Triple(from, to, actor) in allowed -> TransitionDecision.Allowed
                        (from to to) in validEdges -> TransitionDecision.Denied(DenyReason.ACTOR_NOT_ALLOWED)
                        else -> TransitionDecision.Denied(DenyReason.INVALID_TRANSITION)
                    }
                    assertEquals(expected, actual, "Payment mismatch ($from -> $to, actor=$actor)")
                }
            }
        }
    }

    @Test
    fun instaPayPrepGuardMatrix() {
        for (requireInstaPay in listOf(false, true)) {
            for (method in PaymentMethod.entries) {
                for (paymentStatus in PaymentStatus.entries) {
                    val ctx = TransitionContext(
                        policy = defaultPolicy.copy(requireInstaPayBeforePrep = requireInstaPay),
                        paymentMethod = method,
                        paymentStatus = paymentStatus,
                        hasConfirmableItem = true,
                    )
                    val actual = OrderStateMachine.decide(
                        current = OrderStatus.AWAITING_CUSTOMER,
                        target = OrderStatus.PREPARING,
                        actor = Actor.CUSTOMER,
                        context = ctx,
                    )
                    val shouldDeny = requireInstaPay &&
                        method == PaymentMethod.INSTAPAY &&
                        paymentStatus != PaymentStatus.CONFIRMED
                    val expected = if (shouldDeny) {
                        TransitionDecision.Denied(DenyReason.INSTAPAY_CONFIRMATION_REQUIRED)
                    } else {
                        TransitionDecision.Allowed
                    }
                    assertEquals(
                        expected,
                        actual,
                        "Guard mismatch require=$requireInstaPay method=$method payment=$paymentStatus",
                    )
                }
            }
        }
    }

    @Test
    fun deliveredRequiresConfirmedPayment() {
        for (paymentStatus in PaymentStatus.entries) {
            val actual = OrderStateMachine.decide(
                current = OrderStatus.OUT_FOR_DELIVERY,
                target = OrderStatus.DELIVERED,
                actor = Actor.STAFF,
                context = TransitionContext(paymentStatus = paymentStatus),
            )
            val expected = if (paymentStatus == PaymentStatus.CONFIRMED) {
                TransitionDecision.Allowed
            } else {
                TransitionDecision.Denied(DenyReason.PAYMENT_NOT_CONFIRMED)
            }
            assertEquals(expected, actual)
        }
    }

    @Test
    fun awaitingCustomerRequiresConfirmableItem() {
        val denied = OrderStateMachine.decide(
            current = OrderStatus.UNDER_REVIEW,
            target = OrderStatus.AWAITING_CUSTOMER,
            actor = Actor.STAFF,
            context = TransitionContext(hasConfirmableItem = false),
        )
        assertEquals(TransitionDecision.Denied(DenyReason.NO_CONFIRMABLE_ITEMS), denied)

        val allowed = OrderStateMachine.decide(
            current = OrderStatus.UNDER_REVIEW,
            target = OrderStatus.AWAITING_CUSTOMER,
            actor = Actor.STAFF,
            context = TransitionContext(hasConfirmableItem = true),
        )
        assertEquals(TransitionDecision.Allowed, allowed)
    }

    @Test
    fun expiredSystemOnlyAndTerminalStatesRejectAll() {
        val nonTerminals = OrderStatus.entries.filterNot { it.isTerminal }
        for (status in nonTerminals) {
            assertEquals(
                TransitionDecision.Denied(DenyReason.EXPIRED_SYSTEM_ONLY),
                OrderStateMachine.decide(status, OrderStatus.EXPIRED, Actor.CUSTOMER),
            )
            assertEquals(
                TransitionDecision.Denied(DenyReason.EXPIRED_SYSTEM_ONLY),
                OrderStateMachine.decide(status, OrderStatus.EXPIRED, Actor.STAFF),
            )
        }

        val terminals = OrderStatus.entries.filter { it.isTerminal }
        assertEquals(5, terminals.size)
        for (terminal in terminals) {
            for (target in OrderStatus.entries) {
                for (actor in Actor.entries) {
                    assertEquals(
                        TransitionDecision.Denied(DenyReason.TERMINAL_STATE),
                        OrderStateMachine.decide(terminal, target, actor),
                    )
                }
            }
        }
    }

    @Test
    fun expiresAtForEveryOrderStatus() {
        val policy = OrderPolicy(answerTimeoutMinutes = 12, customerConfirmTimeoutMinutes = 45)
        for (status in OrderStatus.entries) {
            val actual = OrderStateMachine.expiresAtFor(status, t0, policy)
            when (status) {
                OrderStatus.SENT,
                OrderStatus.UNDER_REVIEW -> assertEquals(t0 + 12.minutes, actual)
                OrderStatus.AWAITING_CUSTOMER -> assertEquals(t0 + 45.minutes, actual)
                OrderStatus.PREPARING,
                OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.DELIVERED,
                OrderStatus.REJECTED,
                OrderStatus.CANCELLED_BY_CUSTOMER,
                OrderStatus.CANCELLED_BY_PHARMACY,
                OrderStatus.EXPIRED -> assertNull(actual)
            }
        }
    }

    @Test
    fun reducerDeterminismAcrossHundredShuffles() {
        val events = listOf(
            statusEvent("e1", Actor.CUSTOMER, null, OrderStatus.SENT, 0, serverSeq = 1L, serverRecordedMinute = 0),
            statusEvent("e2", Actor.STAFF, OrderStatus.SENT, OrderStatus.UNDER_REVIEW, 2, serverSeq = 2L, serverRecordedMinute = 2),
            statusEvent("e3", Actor.STAFF, OrderStatus.UNDER_REVIEW, OrderStatus.AWAITING_CUSTOMER, 5, serverSeq = 3L, serverRecordedMinute = 5),
            paymentEvent("e4", Actor.CUSTOMER, PaymentStatus.PENDING, PaymentStatus.SUBMITTED, 6, serverSeq = 4L, serverRecordedMinute = 6),
            paymentEvent("e5", Actor.STAFF, PaymentStatus.SUBMITTED, PaymentStatus.CONFIRMED, 8, serverSeq = 5L, serverRecordedMinute = 8),
            statusEvent("e6", Actor.CUSTOMER, OrderStatus.AWAITING_CUSTOMER, OrderStatus.UNDER_REVIEW, 9, serverSeq = null, serverRecordedMinute = null),
            statusEvent("e7", Actor.CUSTOMER, OrderStatus.SENT, OrderStatus.CANCELLED_BY_CUSTOMER, 3, serverSeq = null, serverRecordedMinute = null),
        )
        val policy = defaultPolicy.copy(requireInstaPayBeforePrep = true)
        val baseline = OrderStateMachine.reduce(
            events = events,
            policy = policy,
            initialPaymentMethod = PaymentMethod.INSTAPAY,
            hasConfirmableItem = true,
        )
        assertEquals(OrderStatus.UNDER_REVIEW, baseline.status)
        assertEquals(PaymentStatus.CONFIRMED, baseline.paymentStatus)
        // e6 is unsynced (serverRecordedAt == null), so expiresAt stays at e3's serverRecordedAt (+5m) + 30m confirm timeout.
        assertEquals(t0 + 5.minutes + 30.minutes, baseline.expiresAt)
        assertEquals(1, baseline.conflicts.size)
        assertEquals("e7", baseline.conflicts.single().event.id)
        assertEquals(ConflictReason.STATE_MISMATCH, baseline.conflicts.single().reason)

        val rng = Random(20261210)
        repeat(100) { iteration ->
            val shuffled = events.shuffled(rng)
            val projection = OrderStateMachine.reduce(
                events = shuffled,
                policy = policy,
                initialPaymentMethod = PaymentMethod.INSTAPAY,
                hasConfirmableItem = true,
            )
            assertEquals(baseline, projection, "Determinism failed on shuffle #$iteration")
        }
    }

    @Test
    fun reducerOrderingNullsLastAndDuplicateIdsIdempotent() {
        val offlineEarly = statusEvent("b-id", Actor.CUSTOMER, OrderStatus.SENT, OrderStatus.CANCELLED_BY_CUSTOMER, 4, serverSeq = null, serverRecordedMinute = null)
        val offlineLater = statusEvent("a-id", Actor.STAFF, OrderStatus.SENT, OrderStatus.UNDER_REVIEW, 4, serverSeq = null, serverRecordedMinute = null)
        val createEvent = statusEvent("e0", Actor.CUSTOMER, null, OrderStatus.SENT, 0, serverSeq = 1L, serverRecordedMinute = 0)

        // Before serverSeq arrives, both offline events have serverSeq == null; tied occurredAt=4 breaks by id ("a-id" < "b-id").
        val offlineOnly = OrderStateMachine.reduce(
            events = listOf(offlineEarly, offlineLater, createEvent, offlineEarly, createEvent),
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = true,
        )
        assertEquals(OrderStatus.UNDER_REVIEW, offlineOnly.status)
        assertEquals(t0 + 15.minutes, offlineOnly.expiresAt)
        assertEquals(1, offlineOnly.conflicts.size)
        assertEquals("b-id", offlineOnly.conflicts.single().event.id)
        assertEquals(ConflictReason.STATE_MISMATCH, offlineOnly.conflicts.single().reason)

        // Once offlineEarly gets serverSeq = 2 and serverRecordedAt, order flips cleanly and clears expiresAt.
        val withServerSeq = OrderStateMachine.reduce(
            events = listOf(
                offlineEarly.copy(serverSeq = 2L, serverRecordedAt = t0 + 4.minutes),
                offlineLater,
                createEvent,
            ),
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = true,
        )
        assertEquals(OrderStatus.CANCELLED_BY_CUSTOMER, withServerSeq.status)
        assertNull(withServerSeq.expiresAt)
        assertEquals(1, withServerSeq.conflicts.size)
        assertEquals("a-id", withServerSeq.conflicts.single().event.id)
        assertTrue(withServerSeq.conflicts.single().reason == ConflictReason.STATE_MISMATCH)
    }

    @Test
    fun clientClockSkewDoesNotAffectServerExpiresAt() {
        val serverNow = t0 + 10.minutes
        val skewedPast = statusEvent("e-past", Actor.CUSTOMER, null, OrderStatus.SENT, minuteOffset = -7200, serverSeq = 1L, serverRecordedMinute = 10)
        val skewedFuture = statusEvent("e-future", Actor.CUSTOMER, null, OrderStatus.SENT, minuteOffset = 43200, serverSeq = 1L, serverRecordedMinute = 10)

        val projPast = OrderStateMachine.reduce(
            events = listOf(skewedPast),
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = true,
        )
        val projFuture = OrderStateMachine.reduce(
            events = listOf(skewedFuture),
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = true,
        )

        assertEquals(serverNow + 15.minutes, projPast.expiresAt)
        assertEquals(projPast.expiresAt, projFuture.expiresAt)
    }

    @Test
    fun unsyncedEventLeavesExpiresAtUnchanged() {
        val sentSynced = statusEvent("e1", Actor.CUSTOMER, null, OrderStatus.SENT, 0, serverSeq = 1L, serverRecordedMinute = 1)
        val reviewUnsynced = statusEvent("e2", Actor.STAFF, OrderStatus.SENT, OrderStatus.UNDER_REVIEW, 200, serverSeq = null, serverRecordedMinute = null)

        val projection = OrderStateMachine.reduce(
            events = listOf(sentSynced, reviewUnsynced),
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = true,
        )

        assertEquals(OrderStatus.UNDER_REVIEW, projection.status)
        assertEquals(t0 + 1.minutes + 15.minutes, projection.expiresAt)
    }

    @Test
    fun reducerDeniesProposalWithoutConfirmableItems() {
        val events = listOf(
            statusEvent("e1", Actor.CUSTOMER, null, OrderStatus.SENT, 0, serverSeq = 1L, serverRecordedMinute = 0),
            statusEvent("e2", Actor.STAFF, OrderStatus.SENT, OrderStatus.UNDER_REVIEW, 2, serverSeq = 2L, serverRecordedMinute = 2),
            statusEvent("e3", Actor.STAFF, OrderStatus.UNDER_REVIEW, OrderStatus.AWAITING_CUSTOMER, 4, serverSeq = 3L, serverRecordedMinute = 4),
        )

        val projection = OrderStateMachine.reduce(
            events = events,
            policy = defaultPolicy,
            initialPaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            hasConfirmableItem = false,
        )

        assertEquals(OrderStatus.UNDER_REVIEW, projection.status)
        assertEquals(1, projection.conflicts.size)
        val conflict = projection.conflicts.single()
        assertEquals("e3", conflict.event.id)
        assertEquals(ConflictReason.TRANSITION_DENIED, conflict.reason)
        assertEquals(DenyReason.NO_CONFIRMABLE_ITEMS, conflict.denyReason)
    }

    private fun statusEvent(
        id: String,
        actor: Actor,
        from: OrderStatus?,
        to: OrderStatus,
        minuteOffset: Int,
        serverSeq: Long?,
        serverRecordedMinute: Int?,
    ): OrderEvent {
        val ts = t0 + minuteOffset.minutes
        return OrderEvent(
            id = id,
            pharmacyId = "pharm-1",
            orderId = "order-1",
            kind = OrderEventKind.STATUS_CHANGE,
            actor = actor,
            fromStatus = from,
            toStatus = to,
            occurredAt = ts,
            serverSeq = serverSeq,
            serverRecordedAt = serverRecordedMinute?.let { t0 + it.minutes },
            createdAt = ts,
            updatedAt = ts,
        )
    }

    private fun paymentEvent(
        id: String,
        actor: Actor,
        from: PaymentStatus,
        to: PaymentStatus,
        minuteOffset: Int,
        serverSeq: Long?,
        serverRecordedMinute: Int?,
    ): OrderEvent {
        val ts = t0 + minuteOffset.minutes
        return OrderEvent(
            id = id,
            pharmacyId = "pharm-1",
            orderId = "order-1",
            kind = OrderEventKind.PAYMENT_CHANGE,
            actor = actor,
            fromPayment = from,
            toPayment = to,
            occurredAt = ts,
            serverSeq = serverSeq,
            serverRecordedAt = serverRecordedMinute?.let { t0 + it.minutes },
            createdAt = ts,
            updatedAt = ts,
        )
    }
}
