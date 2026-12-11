package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class SubscriptionNonBlockingTest {

    @Test
    fun expiredOrSuspendedSubscriptionNeverBlocksOrdersProductsOrAudit() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 606L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val pharmacist = demo.staff.first { it.role == StaffRole.PHARMACIST }
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }

        val orderId = module.server.idGenerator.nextId()
        val order = Order(
            id = orderId,
            pharmacyId = pharmacyId,
            customerId = demo.customer.id,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            addressLabelSnapshot = demo.address.label,
            addressStreetSnapshot = demo.address.street,
            deliveryFeePiastres = 1500L,
            subtotalPiastres = unit.pricePiastres,
            totalPiastres = unit.pricePiastres + 1500L,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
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
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, order, listOf(item), demo.customer.id, autoSubmit = true),
        )

        val viewer = ViewerContext(userId = pharmacist.id, role = StaffRole.PHARMACIST, pharmacyId = pharmacyId)

        for (status in listOf(SubscriptionStatus.EXPIRED, SubscriptionStatus.SUSPENDED)) {
            assertIs<Outcome.Success<Subscription>>(
                module.subscriptionRepository.upsertSubscription(
                    pharmacyId = pharmacyId,
                    subscription = demo.subscription.copy(
                        status = status,
                        validUntil = time.now() - 5.days,
                    ),
                ),
            )

            assertEquals(1, module.orderRepository.observeOrdersForPharmacy(pharmacyId).first().size)
            assertIs<Outcome.Success<Order>>(module.orderRepository.getOrder(pharmacyId, orderId, viewer))
            assertTrue(module.catalogRepository.observeProducts(pharmacyId).first().isNotEmpty())
            assertTrue(module.catalogRepository.observeProductUnits(pharmacyId, product.id).first().isNotEmpty())
            assertTrue(module.auditRepository.observe(pharmacyId).first().isEmpty())
            assertEquals(status, module.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)
        }
    }
}
