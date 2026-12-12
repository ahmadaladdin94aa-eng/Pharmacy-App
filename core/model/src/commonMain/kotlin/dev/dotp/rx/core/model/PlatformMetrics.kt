package dev.dotp.rx.core.model

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

data class PlatformPharmacyMetricRow(
    val pharmacy: Pharmacy,
    val effectiveSubscriptionStatus: SubscriptionStatus?,
    val totalOrders: Int,
    val ordersLast24h: Int,
    val ordersLast7d: Int,
    val pendingOrders: Int,
    val confirmedDeliveredOrdersCount: Int,
    val confirmedDeliveredSalesPiastres: Long,
)

data class PlatformMetricsSummary(
    val totalPharmacies: Int,
    val pharmacyCountsByEffectiveStatus: Map<SubscriptionStatus, Int>,
    val totalOrders: Int,
    val ordersLast24h: Int,
    val ordersLast7d: Int,
    val pendingOrders: Int,
    val confirmedDeliveredOrdersCount: Int,
    val confirmedDeliveredSalesPiastres: Long,
    val perPharmacyRows: List<PlatformPharmacyMetricRow>,
)

/**
 * Pure platform-level KPI & per-pharmacy dashboard metrics calculator.
 * Rolling 24 h / 7 d windows are evaluated relative to the injected [now].
 */
object PlatformMetrics {

    private fun isPendingAction(status: OrderStatus): Boolean =
        status == OrderStatus.SENT ||
            status == OrderStatus.UNDER_REVIEW ||
            status == OrderStatus.AWAITING_CUSTOMER

    private fun isConfirmedDeliveredSale(order: Order): Boolean =
        order.status == OrderStatus.DELIVERED && order.paymentStatus == PaymentStatus.CONFIRMED

    fun compute(
        pharmacies: List<Pharmacy>,
        subscriptions: List<Subscription>,
        orders: List<Order>,
        now: Instant,
        graceDays: Int = SubscriptionRules.DEFAULT_GRACE_DAYS,
    ): PlatformMetricsSummary {
        val activePharmacies = pharmacies.filter { it.deletedAt == null }
        val activeSubsByPharmacy = subscriptions
            .filter { it.deletedAt == null }
            .associateBy { it.pharmacyId }
        val activeOrders = orders.filter { it.deletedAt == null }

        val cutoff24h = now - 24.hours
        val cutoff7d = now - 7.days

        val countsByStatus = mutableMapOf<SubscriptionStatus, Int>()
        for (status in SubscriptionStatus.entries) {
            countsByStatus[status] = 0
        }

        val ordersByPharmacy = activeOrders.groupBy { it.pharmacyId }
        val rows = activePharmacies.map { pharmacy ->
            val sub = activeSubsByPharmacy[pharmacy.id]
            val effective = sub?.let { SubscriptionRules.effectiveStatus(it, now, graceDays) }
            if (effective != null) {
                countsByStatus[effective] = (countsByStatus[effective] ?: 0) + 1
            }

            val pharmOrders = ordersByPharmacy[pharmacy.id].orEmpty()
            var count24h = 0
            var count7d = 0
            var pending = 0
            var confirmedDeliveredCount = 0
            var confirmedDeliveredSales = 0L

            for (order in pharmOrders) {
                if (order.createdAt in cutoff24h..now) count24h++
                if (order.createdAt in cutoff7d..now) count7d++
                if (isPendingAction(order.status)) pending++
                if (isConfirmedDeliveredSale(order)) {
                    confirmedDeliveredCount++
                    confirmedDeliveredSales = MoneyMath.checkedAdd(confirmedDeliveredSales, order.totalPiastres)
                }
            }

            PlatformPharmacyMetricRow(
                pharmacy = pharmacy,
                effectiveSubscriptionStatus = effective,
                totalOrders = pharmOrders.size,
                ordersLast24h = count24h,
                ordersLast7d = count7d,
                pendingOrders = pending,
                confirmedDeliveredOrdersCount = confirmedDeliveredCount,
                confirmedDeliveredSalesPiastres = confirmedDeliveredSales,
            )
        }

        var total24h = 0
        var total7d = 0
        var totalPending = 0
        var totalConfirmedDeliveredCount = 0
        var totalConfirmedDeliveredSales = 0L

        for (order in activeOrders) {
            if (order.createdAt in cutoff24h..now) total24h++
            if (order.createdAt in cutoff7d..now) total7d++
            if (isPendingAction(order.status)) totalPending++
            if (isConfirmedDeliveredSale(order)) {
                totalConfirmedDeliveredCount++
                totalConfirmedDeliveredSales = MoneyMath.checkedAdd(totalConfirmedDeliveredSales, order.totalPiastres)
            }
        }

        return PlatformMetricsSummary(
            totalPharmacies = activePharmacies.size,
            pharmacyCountsByEffectiveStatus = countsByStatus,
            totalOrders = activeOrders.size,
            ordersLast24h = total24h,
            ordersLast7d = total7d,
            pendingOrders = totalPending,
            confirmedDeliveredOrdersCount = totalConfirmedDeliveredCount,
            confirmedDeliveredSalesPiastres = totalConfirmedDeliveredSales,
            perPharmacyRows = rows,
        )
    }
}
