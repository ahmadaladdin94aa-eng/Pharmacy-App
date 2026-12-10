package dev.dotp.rx.core.model

/**
 * Pure overflow-safe Long piastre arithmetic in commonMain.
 * Note: java.lang.Math.multiplyExact/addExact is JVM-only and unavailable in Kotlin commonMain.
 */
object MoneyMath {

    fun checkedMultiply(a: Long, b: Long): Long {
        if (a == 0L || b == 0L) return 0L
        if (a > 0L) {
            if (b > 0L) {
                if (a > Long.MAX_VALUE / b) {
                    throw ArithmeticException("Long multiplication overflow: $a * $b")
                }
            } else {
                if (b < Long.MIN_VALUE / a) {
                    throw ArithmeticException("Long multiplication overflow: $a * $b")
                }
            }
        } else {
            if (b > 0L) {
                if (a < Long.MIN_VALUE / b) {
                    throw ArithmeticException("Long multiplication overflow: $a * $b")
                }
            } else {
                if (a < Long.MAX_VALUE / b) {
                    throw ArithmeticException("Long multiplication overflow: $a * $b")
                }
            }
        }
        return a * b
    }

    fun checkedAdd(a: Long, b: Long): Long {
        if (b > 0L && a > Long.MAX_VALUE - b) {
            throw ArithmeticException("Long addition overflow: $a + $b")
        }
        if (b < 0L && a < Long.MIN_VALUE - b) {
            throw ArithmeticException("Long addition overflow: $a + $b")
        }
        return a + b
    }

    fun lineTotalPiastres(item: OrderItem): Long {
        require(item.requestedQty >= 0) { "requestedQty must be non-negative" }
        require(item.unitPricePiastres >= 0L) { "unitPricePiastres must be non-negative" }

        return when (item.availability) {
            ItemAvailability.AVAILABLE -> {
                checkedMultiply(item.unitPricePiastres, item.requestedQty.toLong())
            }
            ItemAvailability.ALTERNATIVE_PROPOSED -> {
                if (item.customerDecision == CustomerDecision.ACCEPTED) {
                    val altPrice = requireNotNull(item.alternativeUnitPricePiastres) {
                        "Accepted alternative requires alternativeUnitPricePiastres"
                    }
                    val altQty = requireNotNull(item.alternativeQty) {
                        "Accepted alternative requires alternativeQty"
                    }
                    require(altPrice >= 0L) { "alternativeUnitPricePiastres must be non-negative" }
                    require(altQty >= 0) { "alternativeQty must be non-negative" }
                    checkedMultiply(altPrice, altQty.toLong())
                } else {
                    0L
                }
            }
            ItemAvailability.UNAVAILABLE -> 0L
        }
    }

    fun subtotalPiastres(items: List<OrderItem>): Long {
        var total = 0L
        for (item in items) {
            if (item.deletedAt != null) continue
            total = checkedAdd(total, lineTotalPiastres(item))
        }
        return total
    }

    fun totalPiastres(subtotalPiastres: Long, deliveryFeePiastres: Long): Long {
        require(subtotalPiastres >= 0L) { "subtotalPiastres must be non-negative" }
        require(deliveryFeePiastres >= 0L) { "deliveryFeePiastres must be non-negative" }
        return checkedAdd(subtotalPiastres, deliveryFeePiastres)
    }

    fun totalPiastres(items: List<OrderItem>, deliveryFeePiastres: Long): Long =
        totalPiastres(subtotalPiastres(items), deliveryFeePiastres)
}
