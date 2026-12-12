package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PharmacySettingsAndReportsTest {

    @Test
    fun timeoutBoundsAreValidBetween1And240() {
        assertTrue(PharmacySettingsBounds.isValidTimeoutMinutes(1))
        assertTrue(PharmacySettingsBounds.isValidTimeoutMinutes(15))
        assertTrue(PharmacySettingsBounds.isValidTimeoutMinutes(240))

        assertFalse(PharmacySettingsBounds.isValidTimeoutMinutes(0))
        assertFalse(PharmacySettingsBounds.isValidTimeoutMinutes(-1))
        assertFalse(PharmacySettingsBounds.isValidTimeoutMinutes(241))
        assertFalse(PharmacySettingsBounds.isValidTimeoutMinutes(1000))
    }

    @Test
    fun expiresAtForUsesPolicyWithoutRetroactiveChanges() {
        val now = Instant.parse("2026-12-11T12:00:00Z")
        val policy15 = OrderPolicy(answerTimeoutMinutes = 15, customerConfirmTimeoutMinutes = 30)
        val policy60 = OrderPolicy(answerTimeoutMinutes = 60, customerConfirmTimeoutMinutes = 120)

        val expiresSent15 = OrderStateMachine.expiresAtFor(OrderStatus.SENT, now, policy15)
        assertEquals(now + 15.minutes, expiresSent15)

        val expiresSent60 = OrderStateMachine.expiresAtFor(OrderStatus.SENT, now, policy60)
        assertEquals(now + 60.minutes, expiresSent60)

        val expiresAwaiting15 = OrderStateMachine.expiresAtFor(OrderStatus.AWAITING_CUSTOMER, now, policy15)
        assertEquals(now + 30.minutes, expiresAwaiting15)

        val expiresAwaiting60 = OrderStateMachine.expiresAtFor(OrderStatus.AWAITING_CUSTOMER, now, policy60)
        assertEquals(now + 120.minutes, expiresAwaiting60)

        // Terminal or preparing states have no expiry
        assertNull(OrderStateMachine.expiresAtFor(OrderStatus.PREPARING, now, policy15))
        assertNull(OrderStateMachine.expiresAtFor(OrderStatus.DELIVERED, now, policy15))
    }

    @Test
    fun pharmacyReportsCalculatesDeliveredSalesAndAverageResponseTime() {
        val now = Instant.parse("2026-12-11T12:00:00Z")
        val t0 = now - 2.hours
        val t1 = now - 1.hours
        val t2 = now - 30.minutes

        val pharmacyId = "pharmacy-1"
        val deliveredOrder = Order(
            id = "order-del-1",
            pharmacyId = pharmacyId,
            customerId = "cust-1",
            status = OrderStatus.DELIVERED,
            paymentStatus = PaymentStatus.CONFIRMED,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryFeePiastres = 2000L,
            subtotalPiastres = 15000L,
            totalPiastres = 17000L,
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "Street 1",
            createdAt = t0,
            updatedAt = t2,
        )

        val cancelledOrder = Order(
            id = "order-can-1",
            pharmacyId = pharmacyId,
            customerId = "cust-2",
            status = OrderStatus.CANCELLED_BY_CUSTOMER,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryFeePiastres = 2000L,
            subtotalPiastres = 5000L,
            totalPiastres = 7000L,
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "Street 2",
            createdAt = t0,
            updatedAt = t1,
        )

        val events = listOf(
            OrderEvent(
                id = "ev-1",
                pharmacyId = pharmacyId,
                orderId = "order-del-1",
                kind = OrderEventKind.STATUS_CHANGE,
                actor = Actor.CUSTOMER,
                fromStatus = null,
                toStatus = OrderStatus.SENT,
                occurredAt = t0,
                createdAt = t0,
                updatedAt = t0,
            ),
            OrderEvent(
                id = "ev-2",
                pharmacyId = pharmacyId,
                orderId = "order-del-1",
                kind = OrderEventKind.STATUS_CHANGE,
                actor = Actor.STAFF,
                fromStatus = OrderStatus.SENT,
                toStatus = OrderStatus.UNDER_REVIEW,
                occurredAt = t0 + 120.seconds, // 2 minutes response time
                createdAt = t0 + 120.seconds,
                updatedAt = t0 + 120.seconds,
            ),
            OrderEvent(
                id = "ev-3",
                pharmacyId = pharmacyId,
                orderId = "order-del-1",
                kind = OrderEventKind.STATUS_CHANGE,
                actor = Actor.STAFF,
                fromStatus = OrderStatus.OUT_FOR_DELIVERY,
                toStatus = OrderStatus.DELIVERED,
                occurredAt = t2,
                createdAt = t2,
                updatedAt = t2,
            ),
        )

        val items = mapOf(
            "order-del-1" to listOf(
                OrderItem(
                    id = "item-1",
                    pharmacyId = pharmacyId,
                    orderId = "order-del-1",
                    productId = "prod-panadol",
                    productUnitId = "unit-1",
                    requestedQty = 3,
                    nameAr = "بنادول إكسترا",
                    nameEn = "Panadol Extra",
                    unitPricePiastres = 5000L,
                    availability = ItemAvailability.AVAILABLE,
                    createdAt = t0,
                    updatedAt = t0,
                ),
            ),
        )

        val report = PharmacyReports.compute(
            orders = listOf(deliveredOrder, cancelledOrder),
            orderItems = items,
            events = events,
            window = ReportWindow.LAST_24_HOURS,
            now = now,
        )

        assertEquals(17000L, report.totalDeliveredSalesPiastres)
        assertEquals(1, report.deliveredOrdersCount)
        assertEquals(1, report.ordersCountByStatus[OrderStatus.DELIVERED])
        assertEquals(1, report.ordersCountByStatus[OrderStatus.CANCELLED_BY_CUSTOMER])
        assertEquals(120L, report.averageResponseTimeSeconds)

        assertEquals(1, report.topProducts.size)
        val top = report.topProducts.first()
        assertEquals("prod-panadol", top.productId)
        assertEquals(3, top.quantitySold)
        assertEquals(15000L, top.totalSalesPiastres)
    }
}
