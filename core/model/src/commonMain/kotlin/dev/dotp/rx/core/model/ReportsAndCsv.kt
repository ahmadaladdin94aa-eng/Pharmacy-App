package dev.dotp.rx.core.model

import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Supported rolling time windows for pharmacy and platform reports.
 * All windows are rolling from the current timestamp (or injected TimeProvider.now()).
 * Open decision noted: Calendar-day reporting will require kotlinx-datetime in a future phase.
 */
enum class ReportWindow(val durationSeconds: Long) {
    LAST_24_HOURS(24L * 3600L),
    LAST_7_DAYS(7L * 24L * 3600L),
    LAST_30_DAYS(30L * 24L * 3600L);
}

data class TopProductItem(
    val productId: String,
    val nameAr: String,
    val nameEn: String,
    val quantitySold: Int,
    val totalSalesPiastres: Long,
)

data class PharmacyReportSummary(
    val window: ReportWindow,
    val windowStart: Instant,
    val windowEnd: Instant,
    val totalDeliveredSalesPiastres: Long,
    val deliveredOrdersCount: Int,
    val ordersCountByStatus: Map<OrderStatus, Int>,
    val averageResponseTimeSeconds: Long?,
    val topProducts: List<TopProductItem>,
)

object PharmacyReports {

    fun compute(
        orders: List<Order>,
        orderItems: Map<String, List<OrderItem>> = emptyMap(),
        events: List<OrderEvent> = emptyList(),
        window: ReportWindow,
        now: Instant,
    ): PharmacyReportSummary {
        val windowStart = now - window.durationSeconds.seconds
        val windowEnd = now

        // Events grouped by orderId
        val eventsByOrderId = events.filter { it.deletedAt == null }.groupBy { it.orderId }

        // Non-deleted orders
        val activeOrders = orders.filter { it.deletedAt == null }

        // Find delivered orders within window
        val deliveredInWindow = mutableListOf<Order>()
        for (order in activeOrders) {
            if (order.status != OrderStatus.DELIVERED) continue
            val orderEvents = eventsByOrderId[order.id].orEmpty()
            val deliveredEvent = orderEvents.lastOrNull { it.toStatus == OrderStatus.DELIVERED }
            val deliveryTime = deliveredEvent?.occurredAt ?: order.updatedAt
            if (deliveryTime in windowStart..windowEnd) {
                deliveredInWindow += order
            }
        }

        val totalSalesPiastres = deliveredInWindow.sumOf { it.totalPiastres }
        val deliveredCount = deliveredInWindow.size

        // Orders count by status within window:
        // Include orders created or updated within the rolling window
        val ordersInWindow = activeOrders.filter { order ->
            order.createdAt in windowStart..windowEnd || order.updatedAt in windowStart..windowEnd
        }
        val statusCounts = mutableMapOf<OrderStatus, Int>()
        for (status in OrderStatus.entries) {
            statusCounts[status] = 0
        }
        for (order in ordersInWindow) {
            statusCounts[order.status] = (statusCounts[order.status] ?: 0) + 1
        }

        // Average staff response time: seconds from SENT to UNDER_REVIEW
        val responseTimesSeconds = mutableListOf<Long>()
        for (order in activeOrders) {
            val orderEvents = eventsByOrderId[order.id].orEmpty()
            val underReviewEvent = orderEvents.firstOrNull { it.toStatus == OrderStatus.UNDER_REVIEW }
            if (underReviewEvent != null && underReviewEvent.occurredAt in windowStart..windowEnd) {
                val sentEvent = orderEvents.firstOrNull { it.toStatus == OrderStatus.SENT }
                val sentTime = sentEvent?.occurredAt ?: order.createdAt
                val diff = (underReviewEvent.occurredAt - sentTime).inWholeSeconds
                if (diff >= 0) {
                    responseTimesSeconds += diff
                }
            }
        }
        val averageResponseTimeSeconds = if (responseTimesSeconds.isNotEmpty()) {
            responseTimesSeconds.average().roundToLong()
        } else {
            null
        }

        // Top 10 products sold by quantity across delivered orders in window
        val productStats = mutableMapOf<String, ProductAggregation>()
        for (order in deliveredInWindow) {
            val items = orderItems[order.id].orEmpty()
            for (item in items) {
                if (item.deletedAt != null) continue
                if (item.customerDecision == CustomerDecision.DECLINED ||
                    item.availability == ItemAvailability.UNAVAILABLE
                ) {
                    continue
                }
                val productId = item.alternativeProductId ?: item.productId
                val nameAr = item.alternativeNameAr ?: item.nameAr
                val nameEn = item.alternativeNameEn ?: item.nameEn
                val qty = item.alternativeQty ?: item.requestedQty
                val unitPrice = item.alternativeUnitPricePiastres ?: item.unitPricePiastres
                val existing = productStats[productId]
                if (existing == null) {
                    productStats[productId] = ProductAggregation(
                        productId = productId,
                        nameAr = nameAr,
                        nameEn = nameEn,
                        quantity = qty,
                        totalPiastres = qty * unitPrice,
                    )
                } else {
                    productStats[productId] = existing.copy(
                        quantity = existing.quantity + qty,
                        totalPiastres = existing.totalPiastres + (qty * unitPrice),
                    )
                }
            }
        }

        val topProducts = productStats.values
            .sortedWith(compareByDescending<ProductAggregation> { it.quantity }.thenByDescending { it.totalPiastres })
            .take(10)
            .map {
                TopProductItem(
                    productId = it.productId,
                    nameAr = it.nameAr,
                    nameEn = it.nameEn,
                    quantitySold = it.quantity,
                    totalSalesPiastres = it.totalPiastres,
                )
            }

        return PharmacyReportSummary(
            window = window,
            windowStart = windowStart,
            windowEnd = windowEnd,
            totalDeliveredSalesPiastres = totalSalesPiastres,
            deliveredOrdersCount = deliveredCount,
            ordersCountByStatus = statusCounts,
            averageResponseTimeSeconds = averageResponseTimeSeconds,
            topProducts = topProducts,
        )
    }

    private data class ProductAggregation(
        val productId: String,
        val nameAr: String,
        val nameEn: String,
        val quantity: Int,
        val totalPiastres: Long,
    )
}

object CsvFormat {
    /**
     * RFC-4180 field escaping: if field contains quote, comma, carriage return or newline,
     * escape internal quotes by doubling them and enclose in double quotes.
     */
    fun escape(field: String?): String {
        if (field == null) return ""
        val needsQuotes = field.contains('"') ||
            field.contains(',') ||
            field.contains('\n') ||
            field.contains('\r')
        return if (needsQuotes) {
            "\"${field.replace("\"", "\"\"")}\""
        } else {
            field
        }
    }

    fun formatPiastresEgp(piastres: Long): String {
        val sign = if (piastres < 0) "-" else ""
        val abs = kotlin.math.abs(piastres)
        val whole = abs / 100
        val frac = (abs % 100).toString().padStart(2, '0')
        return "$sign$whole.$frac"
    }
}

object OrdersCsvExporter {
    val HEADERS: List<String> = listOf(
        "order_number",
        "date",
        "customer_phone",
        "status",
        "payment_status",
        "total_egp",
        "items_count",
    )

    fun export(
        orders: List<Order>,
        customerPhones: Map<String, String> = emptyMap(),
        itemCounts: Map<String, Int> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append(HEADERS.joinToString(",")).append("\n")
        val sortedOrders = orders.filter { it.deletedAt == null }.sortedByDescending { it.createdAt }
        for (order in sortedOrders) {
            val phone = customerPhones[order.customerId] ?: ""
            val count = itemCounts[order.id] ?: 0
            val row = listOf(
                CsvFormat.escape(order.orderNumber ?: order.id.takeLast(6).uppercase()),
                CsvFormat.escape(order.createdAt.toString()),
                CsvFormat.escape(phone),
                CsvFormat.escape(order.status.code),
                CsvFormat.escape(order.paymentStatus.code),
                CsvFormat.escape(CsvFormat.formatPiastresEgp(order.totalPiastres)),
                CsvFormat.escape(count.toString()),
            )
            sb.append(row.joinToString(",")).append("\n")
        }
        return sb.toString()
    }
}

object ProductsCsvExporter {
    val HEADERS: List<String> = listOf(
        "name_ar",
        "name_en",
        "barcode",
        "strength",
        "dosage_form",
        "manufacturer",
        "active_ingredient",
        "requires_prescription",
        "unit_type",
        "units_per_pack",
        "price_egp",
    )

    fun export(
        products: List<Product>,
        units: List<ProductUnit>,
    ): String {
        val sb = StringBuilder()
        sb.append(HEADERS.joinToString(",")).append("\n")

        val unitsByProduct = units.filter { it.deletedAt == null }.groupBy { it.productId }
        val sortedProducts = products.filter { it.deletedAt == null }.sortedBy { it.nameAr }

        for (product in sortedProducts) {
            val productUnits = unitsByProduct[product.id].orEmpty()
            if (productUnits.isEmpty()) {
                val row = listOf(
                    CsvFormat.escape(product.nameAr),
                    CsvFormat.escape(product.nameEn),
                    CsvFormat.escape(product.barcode),
                    CsvFormat.escape(product.strength),
                    CsvFormat.escape(product.dosageForm),
                    CsvFormat.escape(product.manufacturer),
                    CsvFormat.escape(product.activeIngredient),
                    CsvFormat.escape(if (product.requiresPrescription) "true" else "false"),
                    CsvFormat.escape("box"),
                    CsvFormat.escape("1"),
                    CsvFormat.escape("0.00"),
                )
                sb.append(row.joinToString(",")).append("\n")
            } else {
                for (unit in productUnits) {
                    val row = listOf(
                        CsvFormat.escape(product.nameAr),
                        CsvFormat.escape(product.nameEn),
                        CsvFormat.escape(product.barcode),
                        CsvFormat.escape(product.strength),
                        CsvFormat.escape(product.dosageForm),
                        CsvFormat.escape(product.manufacturer),
                        CsvFormat.escape(product.activeIngredient),
                        CsvFormat.escape(if (product.requiresPrescription) "true" else "false"),
                        CsvFormat.escape(unit.unitType.code),
                        CsvFormat.escape(unit.unitsPerPack.toString()),
                        CsvFormat.escape(CsvFormat.formatPiastresEgp(unit.pricePiastres)),
                    )
                    sb.append(row.joinToString(",")).append("\n")
                }
            }
        }
        return sb.toString()
    }
}
