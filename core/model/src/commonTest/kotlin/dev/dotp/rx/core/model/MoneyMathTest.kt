package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class MoneyMathTest {

    private val t0 = Instant.parse("2026-12-10T10:00:00Z")

    @Test
    fun lineTotalAndSubtotalHandleAvailabilityAndAlternatives() {
        val availableItem = sampleItem(
            id = "i1",
            qty = 2,
            price = 7500L,
            availability = ItemAvailability.AVAILABLE,
        )
        val unavailableItem = sampleItem(
            id = "i2",
            qty = 3,
            price = 5000L,
            availability = ItemAvailability.UNAVAILABLE,
        )
        val acceptedAlternative = sampleItem(
            id = "i3",
            qty = 1,
            price = 9000L,
            availability = ItemAvailability.ALTERNATIVE_PROPOSED,
            altQty = 2,
            altPrice = 4200L,
            decision = CustomerDecision.ACCEPTED,
        )
        val declinedAlternative = sampleItem(
            id = "i4",
            qty = 1,
            price = 9000L,
            availability = ItemAvailability.ALTERNATIVE_PROPOSED,
            altQty = 1,
            altPrice = 8000L,
            decision = CustomerDecision.DECLINED,
        )
        val pendingAlternative = sampleItem(
            id = "i5",
            qty = 1,
            price = 6000L,
            availability = ItemAvailability.ALTERNATIVE_PROPOSED,
            altQty = 1,
            altPrice = 5500L,
            decision = CustomerDecision.PENDING,
        )

        assertEquals(15000L, MoneyMath.lineTotalPiastres(availableItem))
        assertEquals(0L, MoneyMath.lineTotalPiastres(unavailableItem))
        assertEquals(8400L, MoneyMath.lineTotalPiastres(acceptedAlternative))
        assertEquals(0L, MoneyMath.lineTotalPiastres(declinedAlternative))
        assertEquals(0L, MoneyMath.lineTotalPiastres(pendingAlternative))

        val items = listOf(
            availableItem,
            unavailableItem,
            acceptedAlternative,
            declinedAlternative,
            pendingAlternative,
        )
        val subtotal = MoneyMath.subtotalPiastres(items)
        assertEquals(23400L, subtotal)
        assertEquals(25400L, MoneyMath.totalPiastres(subtotal, 2000L))
        assertEquals(25400L, MoneyMath.totalPiastres(items, 2000L))
    }

    @Test
    fun zeroItemsProducesZeroSubtotal() {
        assertEquals(0L, MoneyMath.subtotalPiastres(emptyList()))
        assertEquals(1500L, MoneyMath.totalPiastres(emptyList(), 1500L))
    }

    @Test
    fun overflowThrowsArithmeticException() {
        assertFailsWith<ArithmeticException> {
            MoneyMath.checkedMultiply(Long.MAX_VALUE, 2L)
        }
        assertFailsWith<ArithmeticException> {
            MoneyMath.checkedMultiply(Long.MIN_VALUE, -1L)
        }
        assertFailsWith<ArithmeticException> {
            MoneyMath.checkedAdd(Long.MAX_VALUE, 1L)
        }
        assertFailsWith<ArithmeticException> {
            val hugeItem = sampleItem(id = "huge", qty = 2, price = Long.MAX_VALUE)
            MoneyMath.lineTotalPiastres(hugeItem)
        }
        assertFailsWith<ArithmeticException> {
            MoneyMath.totalPiastres(Long.MAX_VALUE, 100L)
        }
    }

    private fun sampleItem(
        id: String,
        qty: Int,
        price: Long,
        availability: ItemAvailability = ItemAvailability.AVAILABLE,
        altQty: Int? = null,
        altPrice: Long? = null,
        decision: CustomerDecision = CustomerDecision.PENDING,
    ): OrderItem = OrderItem(
        id = id,
        pharmacyId = "pharm-1",
        orderId = "order-1",
        productId = "prod-$id",
        productUnitId = "unit-$id",
        requestedQty = qty,
        nameAr = "دواء",
        nameEn = "Medicine",
        unitPricePiastres = price,
        availability = availability,
        alternativeQty = altQty,
        alternativeUnitPricePiastres = altPrice,
        customerDecision = decision,
        createdAt = t0,
        updatedAt = t0,
    )
}
