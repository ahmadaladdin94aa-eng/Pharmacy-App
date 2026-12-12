package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class PlatformMetricsTest {

    private val now = Instant.fromEpochSeconds(1_765_500_000L)

    private fun pharmacy(id: String, nameEn: String): Pharmacy = Pharmacy(
        id = id,
        pharmacyId = id,
        slug = id,
        nameAr = nameEn,
        nameEn = nameEn,
        phone = "+201000000000",
        addressLine = "Cairo",
        createdAt = now - 30.days,
        updatedAt = now - 30.days,
    )

    private fun sub(
        id: String,
        pharmacyId: String,
        status: SubscriptionStatus,
        validUntil: Instant,
        graceUntil: Instant? = null,
    ): Subscription = Subscription(
        id = id,
        pharmacyId = pharmacyId,
        plan = "growth",
        pricePiastres = 50_000L,
        status = status,
        validUntil = validUntil,
        graceUntil = graceUntil,
        createdAt = now - 30.days,
        updatedAt = now - 30.days,
    )

    private fun order(
        id: String,
        pharmacyId: String,
        status: OrderStatus,
        paymentStatus: PaymentStatus,
        totalPiastres: Long,
        createdAt: Instant,
        deletedAt: Instant? = null,
    ): Order = Order(
        id = id,
        pharmacyId = pharmacyId,
        customerId = "cust-1",
        status = status,
        paymentStatus = paymentStatus,
        paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
        addressLabelSnapshot = "Home",
        addressStreetSnapshot = "Street 9",
        deliveryFeePiastres = 1500L,
        subtotalPiastres = totalPiastres - 1500L,
        totalPiastres = totalPiastres,
        createdAt = createdAt,
        updatedAt = createdAt,
        deletedAt = deletedAt,
    )

    @Test
    fun computesEffectiveStatusesWindowsConfirmedSalesOnlyAndPerPharmacyRows() {
        val p1 = pharmacy("p1", "Amal")
        val p2 = pharmacy("p2", "Nour")

        // p1 is stored as TRIAL with validUntil 2 days ago -> effectiveStatus is GRACE
        // p2 is stored as ACTIVE with validUntil 10 days ahead -> effectiveStatus is ACTIVE
        val s1 = sub("s1", "p1", SubscriptionStatus.TRIAL, validUntil = now - 2.days)
        val s2 = sub("s2", "p2", SubscriptionStatus.ACTIVE, validUntil = now + 10.days)

        val orders = listOf(
            // p1: delivered & CONFIRMED within 24h (10,000 piastres) -> counts in 24h, 7d, sales
            order("o1", "p1", OrderStatus.DELIVERED, PaymentStatus.CONFIRMED, 10_000L, now - 2.hours),
            // p1: delivered & SUBMITTED (NOT CONFIRMED) within 24h -> counts in orders 24h/7d, NOT in sales
            order("o2", "p1", OrderStatus.DELIVERED, PaymentStatus.SUBMITTED, 50_000L, now - 5.hours),
            // p1: SENT (pending) 3 days ago -> counts in 7d & pending, not 24h, not sales
            order("o3", "p1", OrderStatus.SENT, PaymentStatus.PENDING, 8_000L, now - 3.days),
            // p1: CANCELLED_BY_CUSTOMER 4 days ago -> counts in 7d, not pending, not sales
            order("o4", "p1", OrderStatus.CANCELLED_BY_CUSTOMER, PaymentStatus.PENDING, 30_000L, now - 4.days),
            // p1: soft-deleted order -> ignored completely
            order("o5", "p1", OrderStatus.DELIVERED, PaymentStatus.CONFIRMED, 99_000L, now - 1.hours, deletedAt = now),
            // p2: delivered & CONFIRMED 10 days ago (older than 7d) -> counts in total & sales, not 24h or 7d
            order("o6", "p2", OrderStatus.DELIVERED, PaymentStatus.CONFIRMED, 25_000L, now - 10.days),
            // p2: AWAITING_CUSTOMER exact 24h boundary -> counts in 24h, 7d, pending
            order("o7", "p2", OrderStatus.AWAITING_CUSTOMER, PaymentStatus.PENDING, 12_000L, now - 24.hours),
            // p2: REJECTED 1 minute outside 7d window -> total only
            order("o8", "p2", OrderStatus.REJECTED, PaymentStatus.REJECTED, 7_000L, now - 7.days - 1.minutes),
        )

        val summary = PlatformMetrics.compute(
            pharmacies = listOf(p1, p2),
            subscriptions = listOf(s1, s2),
            orders = orders,
            now = now,
        )

        assertEquals(2, summary.totalPharmacies)
        assertEquals(1, summary.pharmacyCountsByEffectiveStatus[SubscriptionStatus.GRACE])
        assertEquals(1, summary.pharmacyCountsByEffectiveStatus[SubscriptionStatus.ACTIVE])
        assertEquals(0, summary.pharmacyCountsByEffectiveStatus[SubscriptionStatus.TRIAL])
        assertEquals(0, summary.pharmacyCountsByEffectiveStatus[SubscriptionStatus.EXPIRED])
        assertEquals(0, summary.pharmacyCountsByEffectiveStatus[SubscriptionStatus.SUSPENDED])

        assertEquals(7, summary.totalOrders)
        assertEquals(3, summary.ordersLast24h) // o1, o2, o7
        assertEquals(5, summary.ordersLast7d) // o1, o2, o3, o4, o7
        assertEquals(2, summary.pendingOrders) // o3, o7
        assertEquals(2, summary.confirmedDeliveredOrdersCount) // o1, o6
        assertEquals(35_000L, summary.confirmedDeliveredSalesPiastres) // 10_000 + 25_000 only

        val row1 = summary.perPharmacyRows.first { it.pharmacy.id == "p1" }
        assertEquals(SubscriptionStatus.GRACE, row1.effectiveSubscriptionStatus)
        assertEquals(4, row1.totalOrders)
        assertEquals(2, row1.ordersLast24h)
        assertEquals(4, row1.ordersLast7d)
        assertEquals(1, row1.pendingOrders)
        assertEquals(1, row1.confirmedDeliveredOrdersCount)
        assertEquals(10_000L, row1.confirmedDeliveredSalesPiastres)

        val row2 = summary.perPharmacyRows.first { it.pharmacy.id == "p2" }
        assertEquals(SubscriptionStatus.ACTIVE, row2.effectiveSubscriptionStatus)
        assertEquals(3, row2.totalOrders)
        assertEquals(1, row2.ordersLast24h)
        assertEquals(1, row2.ordersLast7d)
        assertEquals(1, row2.pendingOrders)
        assertEquals(1, row2.confirmedDeliveredOrdersCount)
        assertEquals(25_000L, row2.confirmedDeliveredSalesPiastres)
    }
}
