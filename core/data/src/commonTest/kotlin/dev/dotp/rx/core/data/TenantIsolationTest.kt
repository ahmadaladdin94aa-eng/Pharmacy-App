package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.StaffRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class TenantIsolationTest {

    @Test
    fun scopedAndFilteredRepositoriesIsolateTenantsCompletely() = runTest {
        val t0 = Instant.fromEpochSeconds(1_765_000_000L)
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 101L,
            seedDemo = false,
        )

        val pharmacyAId = module.server.idGenerator.nextId()
        val pharmacyBId = module.server.idGenerator.nextId()

        val pharmacyA = Pharmacy(
            id = pharmacyAId,
            pharmacyId = pharmacyAId,
            slug = "pharmacy-a",
            nameAr = "صيدلية أ",
            nameEn = "Pharmacy A",
            phone = "+201000000101",
            addressLine = "Maadi",
            createdAt = t0,
            updatedAt = t0,
        )
        val pharmacyB = Pharmacy(
            id = pharmacyBId,
            pharmacyId = pharmacyBId,
            slug = "pharmacy-b",
            nameAr = "صيدلية ب",
            nameEn = "Pharmacy B",
            phone = "+201000000202",
            addressLine = "Nasr City",
            createdAt = t0,
            updatedAt = t0,
        )
        module.seedPharmacy(pharmacyA)
        module.seedPharmacy(pharmacyB)

        val ordersA = module.scopedOrders(pharmacyAId)
        val catalogA = module.scopedCatalog(pharmacyAId)
        val customersA = module.scopedCustomers(pharmacyAId)
        val prescriptionsA = module.scopedPrescriptions(pharmacyAId)
        val auditA = module.scopedAudit(pharmacyAId)

        val ordersB = module.scopedOrders(pharmacyBId)
        val catalogB = module.scopedCatalog(pharmacyBId)
        val customersB = module.scopedCustomers(pharmacyBId)
        val prescriptionsB = module.scopedPrescriptions(pharmacyBId)
        val auditB = module.scopedAudit(pharmacyBId)

        val customerA = Customer(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyAId,
            fullName = "Customer A",
            phone = "+201111111111",
            createdAt = t0,
            updatedAt = t0,
        )
        assertIs<Outcome.Success<Customer>>(customersA.upsertCustomer(pharmacyAId, customerA))

        val productA = Product(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyAId,
            nameAr = "دواء أ",
            nameEn = "Med A",
            createdAt = t0,
            updatedAt = t0,
        )
        assertIs<Outcome.Success<Product>>(catalogA.upsertProduct(pharmacyAId, productA))

        val orderAId = module.server.idGenerator.nextId()
        val orderA = Order(
            id = orderAId,
            pharmacyId = pharmacyAId,
            customerId = customerA.id,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "1 Street A",
            deliveryFeePiastres = 1000L,
            subtotalPiastres = 5000L,
            totalPiastres = 6000L,
            createdAt = t0,
            updatedAt = t0,
        )
        val itemA = OrderItem(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyAId,
            orderId = orderAId,
            productId = productA.id,
            productUnitId = module.server.idGenerator.nextId(),
            requestedQty = 1,
            nameAr = productA.nameAr,
            nameEn = productA.nameEn,
            unitPricePiastres = 5000L,
            createdAt = t0,
            updatedAt = t0,
        )
        assertIs<Outcome.Success<Order>>(
            ordersA.createOrder(pharmacyAId, orderA, listOf(itemA), actorId = customerA.id, autoSubmit = true),
        )

        val rxAOutcome = prescriptionsA.upload(
            pharmacyId = pharmacyAId,
            orderId = orderAId,
            customerId = customerA.id,
            fileName = "rx_a.jpg",
            mimeType = "image/jpeg",
            bytes = byteArrayOf(1, 2, 3),
            retainUntil = t0 + 365.days,
        )
        val rxA = assertIs<Outcome.Success<dev.dotp.rx.core.model.Prescription>>(rxAOutcome).value

        val auditEntryA = AuditEntry(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyAId,
            actorId = "staff-a",
            actorRole = StaffRole.PHARMACIST,
            action = AuditAction.VIEW_CUSTOMER,
            targetType = "customer",
            targetId = customerA.id,
            createdAt = t0,
        )
        assertIs<Outcome.Success<AuditEntry>>(auditA.record(auditEntryA))

        // Pharmacy B querying its own tenant sees zero rows from Pharmacy A
        assertTrue(ordersB.observeOrdersForPharmacy(pharmacyBId).first().isEmpty())
        assertTrue(catalogB.observeProducts(pharmacyBId).first().isEmpty())
        assertTrue(customersB.observeCustomers(pharmacyBId).first().isEmpty())
        assertTrue(prescriptionsB.observePrescriptionsForOrder(pharmacyBId, orderAId).first().isEmpty())
        assertTrue(auditB.observe(pharmacyBId).first().isEmpty())

        // Pharmacy B scoped repos querying Pharmacy A's id also return empty / null
        assertTrue(ordersB.observeOrdersForPharmacy(pharmacyAId).first().isEmpty())
        assertNull(ordersB.observeOrder(pharmacyAId, orderAId).first())
        assertTrue(catalogB.observeProducts(pharmacyAId).first().isEmpty())
        assertTrue(customersB.observeCustomers(pharmacyAId).first().isEmpty())
        assertTrue(prescriptionsB.observePrescriptionsForOrder(pharmacyAId, orderAId).first().isEmpty())
        assertTrue(auditB.observe(pharmacyAId).first().isEmpty())

        // Cross-tenant mutations and reads fail with Forbidden
        val staffBViewer = ViewerContext(userId = "staff-b", role = StaffRole.PHARMACIST, pharmacyId = pharmacyBId)
        val crossOrderRead = module.orderRepository.getOrder(pharmacyAId, orderAId, staffBViewer)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(crossOrderRead).error)

        val scopedCrossRead = ordersB.getOrder(pharmacyAId, orderAId, staffBViewer)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(scopedCrossRead).error)

        val crossCustomerRead = module.customerRepository.getCustomer(pharmacyAId, customerA.id, staffBViewer)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(crossCustomerRead).error)

        val crossRxRead = module.prescriptionRepository.getSignedUrl(pharmacyAId, rxA.id, staffBViewer)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(crossRxRead).error)

        val crossOrderCommand = ordersB.startReview(pharmacyAId, orderAId, actorId = "staff-b")
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(crossOrderCommand).error)

        // Pharmacy A still retains its exact data intact
        assertEquals(1, ordersA.observeOrdersForPharmacy(pharmacyAId).first().size)
        assertEquals(1, catalogA.observeProducts(pharmacyAId).first().size)
        assertEquals(1, customersA.observeCustomers(pharmacyAId).first().size)
        assertEquals(1, prescriptionsA.observePrescriptionsForOrder(pharmacyAId, orderAId).first().size)
        assertEquals(1, auditA.observe(pharmacyAId).first().size)

        // Customer B is also isolated when calling cancel on Pharmacy A order via unscoped repo with wrong pharmacyId
        val wrongPharmacyCancel = module.orderRepository.cancel(pharmacyBId, orderAId, Actor.CUSTOMER, customerA.id)
        assertIs<AppError.NotFound>(assertIs<Outcome.Failure>(wrongPharmacyCancel).error)
    }
}
