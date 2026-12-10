package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OrderLifecycleTest {

    @Test
    fun fullOrderLifecycleHappyPathAndIllegalTransitionRejection() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 20261210L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val staffId = demo.staff.first().id
        val customerId = demo.customer.id
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }

        val orderId = module.server.idGenerator.nextId()
        val itemId = module.server.idGenerator.nextId()
        val draftItem = OrderItem(
            id = itemId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            productId = product.id,
            productUnitId = unit.id,
            requestedQty = 2,
            nameAr = product.nameAr,
            nameEn = product.nameEn,
            unitPricePiastres = unit.pricePiastres,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        val draftOrder = Order(
            id = orderId,
            pharmacyId = pharmacyId,
            customerId = customerId,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryAddressId = demo.address.id,
            addressLabelSnapshot = demo.address.label,
            addressStreetSnapshot = demo.address.street,
            deliveryZoneId = demo.zones.first().id,
            deliveryFeePiastres = demo.zones.first().feePiastres,
            subtotalPiastres = 0L,
            totalPiastres = 0L,
            createdAt = time.now(),
            updatedAt = time.now(),
        )

        val created = assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, draftOrder, listOf(draftItem), customerId, autoSubmit = true),
        ).value
        assertEquals(OrderStatus.SENT, created.status)
        assertEquals("RX-0001", created.orderNumber)

        time.advanceBy(1.minutes)
        val reviewing = assertIs<Outcome.Success<Order>>(
            module.orderRepository.startReview(pharmacyId, orderId, staffId),
        ).value
        assertEquals(OrderStatus.UNDER_REVIEW, reviewing.status)

        time.advanceBy(1.minutes)
        val quotedItem = draftItem.copy(availability = ItemAvailability.AVAILABLE)
        val awaiting = assertIs<Outcome.Success<Order>>(
            module.orderRepository.proposeQuote(pharmacyId, orderId, staffId, listOf(quotedItem)),
        ).value
        assertEquals(OrderStatus.AWAITING_CUSTOMER, awaiting.status)

        time.advanceBy(1.minutes)
        val preparing = assertIs<Outcome.Success<Order>>(
            module.orderRepository.customerConfirm(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = customerId,
                itemDecisions = mapOf(itemId to CustomerDecision.ACCEPTED),
            ),
        ).value
        assertEquals(OrderStatus.PREPARING, preparing.status)

        // Illegal command: customer cannot cancel after PREPARING, and no event may be appended
        val eventCountBeforeIllegalCancel = module.orderRepository.observeEvents(pharmacyId, orderId).first().size
        val illegalCancel = module.orderRepository.cancel(pharmacyId, orderId, Actor.CUSTOMER, customerId)
        assertIs<AppError.Conflict>(assertIs<Outcome.Failure>(illegalCancel).error)
        assertEquals(
            eventCountBeforeIllegalCancel,
            module.orderRepository.observeEvents(pharmacyId, orderId).first().size,
        )

        time.advanceBy(2.minutes)
        val outForDelivery = assertIs<Outcome.Success<Order>>(
            module.orderRepository.startDelivery(pharmacyId, orderId, staffId, courierId = demo.courier.id),
        ).value
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, outForDelivery.status)
        assertEquals(demo.courier.id, outForDelivery.courierId)

        // Illegal command: cannot mark DELIVERED while payment is still PENDING; no event appended
        val eventCountBeforeIllegalDeliver = module.orderRepository.observeEvents(pharmacyId, orderId).first().size
        val illegalDeliver = module.orderRepository.markDelivered(pharmacyId, orderId, staffId)
        assertIs<AppError.Conflict>(assertIs<Outcome.Failure>(illegalDeliver).error)
        assertEquals(
            eventCountBeforeIllegalDeliver,
            module.orderRepository.observeEvents(pharmacyId, orderId).first().size,
        )

        time.advanceBy(3.minutes)
        val paid = assertIs<Outcome.Success<Order>>(
            module.orderRepository.confirmPayment(pharmacyId, orderId, staffId),
        ).value
        assertEquals(PaymentStatus.CONFIRMED, paid.paymentStatus)

        time.advanceBy(1.minutes)
        val delivered = assertIs<Outcome.Success<Order>>(
            module.orderRepository.markDelivered(pharmacyId, orderId, staffId),
        ).value
        assertEquals(OrderStatus.DELIVERED, delivered.status)
        assertEquals(PaymentStatus.CONFIRMED, delivered.paymentStatus)
        assertNull(delivered.expiresAt)

        val finalProjection = module.orderRepository.observeProjection(pharmacyId, orderId).first()
        assertEquals(delivered.status, finalProjection.status)
        assertEquals(delivered.paymentStatus, finalProjection.paymentStatus)
        assertEquals(delivered.expiresAt, finalProjection.expiresAt)
        assertTrue(finalProjection.conflicts.isEmpty())
    }

    @Test
    fun simultaneousCommandsLeaveConsistentProjection() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 999L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val staffId = demo.staff.first().id
        val customerId = demo.customer.id
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }

        val orderId = module.server.idGenerator.nextId()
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
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        val order = Order(
            id = orderId,
            pharmacyId = pharmacyId,
            customerId = customerId,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "Street",
            deliveryFeePiastres = 1500L,
            subtotalPiastres = 0L,
            totalPiastres = 0L,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, order, listOf(item), customerId, autoSubmit = true),
        )

        // Race staff reject vs staff startReview from SENT
        val results = coroutineScope {
            val rejectJob = async { module.orderRepository.reject(pharmacyId, orderId, staffId, note = "Out of stock") }
            val reviewJob = async { module.orderRepository.startReview(pharmacyId, orderId, staffId) }
            listOf(rejectJob.await(), reviewJob.await())
        }

        // Exactly one must succeed and the other must fail cleanly (or reject happens after review -> terminal REJECTED)
        val finalOrder = requireNotNull(module.orderRepository.observeOrder(pharmacyId, orderId).first())
        val finalProjection = module.orderRepository.observeProjection(pharmacyId, orderId).first()
        val events = module.orderRepository.observeEvents(pharmacyId, orderId).first()

        assertEquals(finalOrder.status, finalProjection.status)
        assertEquals(finalOrder.paymentStatus, finalProjection.paymentStatus)
        assertEquals(finalOrder.expiresAt, finalProjection.expiresAt)
        assertTrue(finalProjection.conflicts.isEmpty())
        assertTrue(results.any { it is Outcome.Success })
        // serverSeq strictly increasing across recorded events
        assertEquals(events.mapNotNull { it.serverSeq }.sorted(), events.mapNotNull { it.serverSeq })
    }
}
