package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OrderExpiryTest {

    @Test
    fun sentAndAwaitingCustomerExpireWhilePreparingNeverExpires() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 303L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val staffId = demo.staff.first().id
        val customerId = demo.customer.id
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }

        fun makeOrder(orderId: String): Pair<Order, OrderItem> {
            val now = time.now()
            val item = OrderItem(
                id = module.server.idGenerator.nextId(),
                pharmacyId = pharmacyId,
                orderId = orderId,
                productId = product.id,
                productUnitId = unit.id,
                requestedQty = 1,
                nameAr = product.nameAr,
                nameEn = product.nameEn,
                unitPricePiastres = unit.pricePiastres,
                availability = ItemAvailability.AVAILABLE,
                createdAt = now,
                updatedAt = now,
            )
            val order = Order(
                id = orderId,
                pharmacyId = pharmacyId,
                customerId = customerId,
                status = OrderStatus.SENT,
                paymentStatus = PaymentStatus.PENDING,
                paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
                addressLabelSnapshot = "Home",
                addressStreetSnapshot = "Maadi",
                deliveryFeePiastres = 1500L,
                subtotalPiastres = 0L,
                totalPiastres = 0L,
                createdAt = now,
                updatedAt = now,
            )
            return order to item
        }

        // Order 1 stays in SENT
        val sentOrderId = module.server.idGenerator.nextId()
        val (sentDraft, sentItem) = makeOrder(sentOrderId)
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, sentDraft, listOf(sentItem), customerId, autoSubmit = true),
        )

        // Order 2 moves to PREPARING
        val prepOrderId = module.server.idGenerator.nextId()
        val (prepDraft, prepItem) = makeOrder(prepOrderId)
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, prepDraft, listOf(prepItem), customerId, autoSubmit = true),
        )
        assertIs<Outcome.Success<Order>>(module.orderRepository.startReview(pharmacyId, prepOrderId, staffId))
        assertIs<Outcome.Success<Order>>(module.orderRepository.proposeQuote(pharmacyId, prepOrderId, staffId, listOf(prepItem)))
        assertIs<Outcome.Success<Order>>(module.orderRepository.customerConfirm(pharmacyId, prepOrderId, customerId))

        // Before 15 minutes, SENT does not expire
        time.advanceBy(14.minutes)
        assertEquals(0, module.server.runExpiryJob().size)

        // At 15 minutes, SENT expires via SYSTEM event; PREPARING stays PREPARING
        time.advanceBy(1.minutes)
        val expiredBatch1 = module.server.runExpiryJob()
        assertEquals(listOf(sentOrderId), expiredBatch1.map { it.id })

        val expiredSent = requireNotNull(module.orderRepository.observeOrder(pharmacyId, sentOrderId).first())
        assertEquals(OrderStatus.EXPIRED, expiredSent.status)
        assertNull(expiredSent.expiresAt)
        val sentLastEvent = module.orderRepository.observeEvents(pharmacyId, sentOrderId).first().last()
        assertEquals(Actor.SYSTEM, sentLastEvent.actor)
        assertEquals(OrderStatus.EXPIRED, sentLastEvent.toStatus)

        // Order 3 moves to AWAITING_CUSTOMER
        val awaitingOrderId = module.server.idGenerator.nextId()
        val (awaitDraft, awaitItem) = makeOrder(awaitingOrderId)
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, awaitDraft, listOf(awaitItem), customerId, autoSubmit = true),
        )
        assertIs<Outcome.Success<Order>>(module.orderRepository.startReview(pharmacyId, awaitingOrderId, staffId))
        assertIs<Outcome.Success<Order>>(module.orderRepository.proposeQuote(pharmacyId, awaitingOrderId, staffId, listOf(awaitItem)))

        // Before 30 minutes customerConfirmTimeout, AWAITING_CUSTOMER does not expire
        time.advanceBy(29.minutes)
        assertEquals(0, module.server.runExpiryJob().size)

        // After 30 minutes, AWAITING_CUSTOMER expires via SYSTEM event
        time.advanceBy(1.minutes)
        val expiredBatch2 = module.server.runExpiryJob()
        assertEquals(listOf(awaitingOrderId), expiredBatch2.map { it.id })
        val expiredAwaiting = requireNotNull(module.orderRepository.observeOrder(pharmacyId, awaitingOrderId).first())
        assertEquals(OrderStatus.EXPIRED, expiredAwaiting.status)
        val awaitingLastEvent = module.orderRepository.observeEvents(pharmacyId, awaitingOrderId).first().last()
        assertEquals(Actor.SYSTEM, awaitingLastEvent.actor)

        // Advance hours/days — PREPARING must never expire
        time.advanceBy(24.hours)
        assertEquals(0, module.server.runExpiryJob().size)
        val stillPreparing = requireNotNull(module.orderRepository.observeOrder(pharmacyId, prepOrderId).first())
        assertEquals(OrderStatus.PREPARING, stillPreparing.status)
    }
}
