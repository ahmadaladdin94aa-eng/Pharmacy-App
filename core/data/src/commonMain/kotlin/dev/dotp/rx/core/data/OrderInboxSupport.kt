package dev.dotp.rx.core.data

import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.StaffRole

enum class InboxTab {
    NEW,
    IN_PROGRESS,
    DELIVERY,
    DONE,
}

object OrderInboxSupport {

    fun tabFor(status: OrderStatus): InboxTab = when (status) {
        OrderStatus.SENT -> InboxTab.NEW
        OrderStatus.UNDER_REVIEW,
        OrderStatus.AWAITING_CUSTOMER,
        OrderStatus.PREPARING -> InboxTab.IN_PROGRESS
        OrderStatus.OUT_FOR_DELIVERY -> InboxTab.DELIVERY
        OrderStatus.DELIVERED,
        OrderStatus.REJECTED,
        OrderStatus.CANCELLED_BY_CUSTOMER,
        OrderStatus.CANCELLED_BY_PHARMACY,
        OrderStatus.EXPIRED -> InboxTab.DONE
    }

    /**
     * Sorts orders with [OrderStatus.SENT] first, then oldest [Order.createdAt] first.
     */
    fun sortSentFirstOldestFirst(orders: List<Order>): List<Order> =
        orders.sortedWith(
            compareBy<Order>(
                { if (it.status == OrderStatus.SENT) 0 else 1 },
                { it.createdAt },
                { it.id },
            ),
        )

    fun filterForRole(
        orders: List<Order>,
        actorRole: StaffRole?,
        actorCourierIds: Set<String>,
    ): List<Order> = if (actorRole == StaffRole.COURIER) {
        orders.filter { it.courierId != null && it.courierId in actorCourierIds }
    } else {
        orders
    }

    fun filterAndSort(
        orders: List<Order>,
        tab: InboxTab,
        actorRole: StaffRole?,
        actorCourierIds: Set<String>,
    ): List<Order> {
        val visible = filterForRole(orders, actorRole, actorCourierIds)
            .filter { tabFor(it.status) == tab }
        return sortSentFirstOldestFirst(visible)
    }

    fun countByTab(
        orders: List<Order>,
        actorRole: StaffRole?,
        actorCourierIds: Set<String>,
    ): Map<InboxTab, Int> {
        val visible = filterForRole(orders, actorRole, actorCourierIds)
        return InboxTab.entries.associateWith { tab ->
            visible.count { tabFor(it.status) == tab }
        }
    }
}
