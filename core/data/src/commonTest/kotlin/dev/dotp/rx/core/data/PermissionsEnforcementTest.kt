package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class PermissionsEnforcementTest {

    @Test
    fun assistantBlockedFromPricesPaymentPrescriptionAndProductMutations() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 707L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val pharmacist = demo.staff.first { it.role == StaffRole.PHARMACIST }
        val assistant = demo.staff.first { it.role == StaffRole.ASSISTANT }
        val customerId = demo.customer.id
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }

        val orderId = module.server.idGenerator.nextId()
        val itemId = module.server.idGenerator.nextId()
        val item = OrderItem(
            id = itemId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            productId = product.id,
            productUnitId = unit.id,
            requestedQty = 1,
            nameAr = product.nameAr,
            nameEn = product.nameEn,
            unitPricePiastres = unit.pricePiastres,
            availability = ItemAvailability.AVAILABLE,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        val order = Order(
            id = orderId,
            pharmacyId = pharmacyId,
            customerId = customerId,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryAddressId = demo.address.id,
            addressLabelSnapshot = demo.address.label,
            addressStreetSnapshot = demo.address.street,
            deliveryFeePiastres = 1500L,
            subtotalPiastres = unit.pricePiastres,
            totalPiastres = unit.pricePiastres + 1500L,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, order, listOf(item), customerId, autoSubmit = true),
        )

        val rx = assertIs<Outcome.Success<Prescription>>(
            module.prescriptionRepository.upload(
                pharmacyId = pharmacyId,
                orderId = orderId,
                customerId = customerId,
                fileName = "rx.jpg",
                mimeType = "image/jpeg",
                bytes = byteArrayOf(1, 2, 3),
                retainUntil = time.now() + 90.days,
            ),
        ).value

        // Assistant CAN startReview
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.startReview(pharmacyId, orderId, assistant.id),
        )

        // Assistant CANNOT view prescription image
        val assistantRxOutcome = module.prescriptionRepository.getSignedUrl(
            pharmacyId = pharmacyId,
            prescriptionId = rx.id,
            viewer = ViewerContext(userId = assistant.id, role = StaffRole.ASSISTANT, pharmacyId = pharmacyId),
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(assistantRxOutcome).error)

        // Assistant CANNOT edit unit price or delivery fee when proposing quote
        val editedPriceOutcome = module.orderRepository.proposeQuote(
            pharmacyId = pharmacyId,
            orderId = orderId,
            actorId = assistant.id,
            updatedItems = listOf(item.copy(unitPricePiastres = unit.pricePiastres + 500L)),
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(editedPriceOutcome).error)

        val editedFeeOutcome = module.orderRepository.proposeQuote(
            pharmacyId = pharmacyId,
            orderId = orderId,
            actorId = assistant.id,
            updatedItems = listOf(item),
            deliveryFeePiastres = 2500L,
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(editedFeeOutcome).error)

        // Pharmacist CAN edit prices and appends EDIT_ORDER_PRICING audit with old/new values
        val newUnitPrice = unit.pricePiastres + 300L
        val pharmacistQuote = assertIs<Outcome.Success<Order>>(
            module.orderRepository.proposeQuote(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = pharmacist.id,
                updatedItems = listOf(item.copy(unitPricePiastres = newUnitPrice)),
                deliveryFeePiastres = 2000L,
            ),
        ).value
        assertEquals(newUnitPrice + 2000L, pharmacistQuote.totalPiastres)

        val audit = module.auditRepository.observe(pharmacyId).first()
        val priceAudit = audit.firstOrNull { it.action == AuditAction.EDIT_ORDER_PRICING }
        assertTrue(priceAudit != null)
        assertEquals(pharmacist.id, priceAudit.actorId)
        val changesText = priceAudit.metadata?.get("changes").toString()
        assertTrue(changesText.contains(unit.pricePiastres.toString()))
        assertTrue(changesText.contains(newUnitPrice.toString()))

        assertIs<Outcome.Success<Order>>(
            module.orderRepository.customerConfirm(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = customerId,
                itemDecisions = mapOf(itemId to CustomerDecision.ACCEPTED),
            ),
        )
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.startDelivery(pharmacyId, orderId, assistant.id, courierId = demo.courier.id),
        )

        // Assistant CANNOT confirm payment
        val assistantPayOutcome = module.orderRepository.confirmPayment(pharmacyId, orderId, assistant.id)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(assistantPayOutcome).error)

        // Assistant signed-in session CANNOT mutate catalog products
        assertIs<Outcome.Success<Session>>(module.authRepository.verifyOtp(assistant.phone, "123456"))
        val assistantProductEdit = module.catalogRepository.upsertProduct(
            pharmacyId = pharmacyId,
            product = product.copy(nameEn = "Tampered"),
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(assistantProductEdit).error)
    }

    @Test
    fun courierLimitedToAssignedDeliveriesOnly() = runTest {
        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 808L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id
        val pharmacist = demo.staff.first { it.role == StaffRole.PHARMACIST }
        val assignedCourier = demo.courier
        val otherCourierStaffId = module.server.idGenerator.nextId()
        val otherCourierStaff = StaffUser(
            id = otherCourierStaffId,
            pharmacyId = pharmacyId,
            fullName = "سائق آخر",
            phone = "+201000000029",
            role = StaffRole.COURIER,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        val otherCourier = Courier(
            id = module.server.idGenerator.nextId(),
            pharmacyId = pharmacyId,
            staffUserId = otherCourierStaffId,
            fullName = "سائق آخر",
            phone = "+201000000029",
            createdAt = time.now(),
            updatedAt = time.now(),
        )
        assertIs<Outcome.Success<StaffUser>>(module.staffRepository.upsertStaff(pharmacyId, otherCourierStaff))
        assertIs<Outcome.Success<Courier>>(module.courierRepository.upsertCourier(pharmacyId, otherCourier))

        val orderId = module.server.idGenerator.nextId()
        val itemId = module.server.idGenerator.nextId()
        val product = demo.products.first()
        val unit = demo.productUnits.first { it.productId == product.id }
        val item = OrderItem(
            id = itemId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            productId = product.id,
            productUnitId = unit.id,
            requestedQty = 1,
            nameAr = product.nameAr,
            nameEn = product.nameEn,
            unitPricePiastres = unit.pricePiastres,
            availability = ItemAvailability.AVAILABLE,
            createdAt = time.now(),
            updatedAt = time.now(),
        )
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
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.createOrder(pharmacyId, order, listOf(item), demo.customer.id, autoSubmit = true),
        )
        assertIs<Outcome.Success<Order>>(module.orderRepository.startReview(pharmacyId, orderId, pharmacist.id))
        assertIs<Outcome.Success<Order>>(module.orderRepository.proposeQuote(pharmacyId, orderId, pharmacist.id, listOf(item)))
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.customerConfirm(pharmacyId, orderId, demo.customer.id, mapOf(itemId to CustomerDecision.ACCEPTED)),
        )
        assertIs<Outcome.Success<Order>>(
            module.orderRepository.startDelivery(pharmacyId, orderId, pharmacist.id, courierId = assignedCourier.id),
        )
        assertIs<Outcome.Success<Order>>(module.orderRepository.confirmPayment(pharmacyId, orderId, pharmacist.id))

        // Unassigned courier cannot read order or mark delivered
        val unassignedRead = module.orderRepository.getOrder(
            pharmacyId = pharmacyId,
            orderId = orderId,
            viewer = ViewerContext(userId = otherCourierStaffId, role = StaffRole.COURIER, pharmacyId = pharmacyId),
        )
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(unassignedRead).error)

        val unassignedDeliver = module.orderRepository.markDelivered(pharmacyId, orderId, otherCourierStaffId)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(unassignedDeliver).error)

        // Assigned courier CAN read and mark delivered
        val assignedRead = module.orderRepository.getOrder(
            pharmacyId = pharmacyId,
            orderId = orderId,
            viewer = ViewerContext(
                userId = requireNotNull(assignedCourier.staffUserId),
                role = StaffRole.COURIER,
                pharmacyId = pharmacyId,
            ),
        )
        assertIs<Outcome.Success<Order>>(assignedRead)

        val delivered = assertIs<Outcome.Success<Order>>(
            module.orderRepository.markDelivered(pharmacyId, orderId, requireNotNull(assignedCourier.staffUserId)),
        ).value
        assertEquals(OrderStatus.DELIVERED, delivered.status)

        // Catalog edits require EDIT_PRODUCTS (Product import uses Pharmacist)
        val prodOutcome = module.catalogRepository.upsertProduct(pharmacyId, product)
        assertIs<Outcome.Success<Product>>(prodOutcome)
    }
}
