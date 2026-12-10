package dev.dotp.rx.client

import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.SystemTimeProvider
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.data.FakeDataModule
import dev.dotp.rx.core.model.OrderStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class ClientContainer(
    timeProvider: TimeProvider = SystemTimeProvider,
) : AppContainer {
    private val dataModule = FakeDataModule(timeProvider = timeProvider, seedDemo = true)
    private val pharmacyId: String = dataModule.demoBundle?.pharmacy?.id.orEmpty()

    val pharmacyLabel: String = dataModule.demoBundle?.pharmacy?.let { "${it.nameAr} — ${it.nameEn}" } ?: "N/A"

    fun observeProductCount(): Flow<Int> =
        if (pharmacyId.isEmpty()) {
            flowOf(0)
        } else {
            dataModule.catalogRepository.observeProducts(pharmacyId).map { it.size }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeOrderCountByStatus(): Flow<Map<OrderStatus, Int>> {
        if (pharmacyId.isEmpty()) return flowOf(OrderStatus.entries.associateWith { 0 })
        return dataModule.orderRepository.observeOrdersForPharmacy(pharmacyId)
            .flatMapLatest { orders ->
                if (orders.isEmpty()) {
                    flowOf(OrderStatus.entries.associateWith { 0 })
                } else {
                    combine(
                        orders.map { order ->
                            dataModule.orderRepository.observeProjection(pharmacyId, order.id)
                        },
                    ) { projections ->
                        val counts = OrderStatus.entries.associateWith { 0 }.toMutableMap()
                        for (projection in projections) {
                            val status = projection.status
                            if (status != null) {
                                counts[status] = (counts[status] ?: 0) + 1
                            }
                        }
                        counts.toMap()
                    }
                }
            }
    }
}
