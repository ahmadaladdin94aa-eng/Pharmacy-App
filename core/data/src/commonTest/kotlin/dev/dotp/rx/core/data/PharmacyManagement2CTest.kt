package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class PharmacyManagement2CTest {

    private val t0 = Instant.parse("2026-12-11T12:00:00Z")

    @Test
    fun closedPharmacyRejectsCreateOrderWithForbidden() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 12345L,
            seedDemo = true,
        )
        val bundle = module.demoBundle!!
        val pharmacyRepo = module.pharmacyRepository
        val orderRepo = module.orderRepository

        // Close pharmacy
        val closedPharmacy = bundle.pharmacy.copy(
            acceptingOrders = false,
            closedMessageAr = "الصيدلية مغلقة حالياً ولا تستقبل طلبات",
        )
        assertIs<Outcome.Success<*>>(pharmacyRepo.upsertPharmacy(closedPharmacy))

        val order = Order(
            id = "test-order-1",
            pharmacyId = bundle.pharmacy.id,
            customerId = bundle.customer.id,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryFeePiastres = 1500L,
            subtotalPiastres = 5000L,
            totalPiastres = 6500L,
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "Street",
            createdAt = t0,
            updatedAt = t0,
        )
        val item = OrderItem(
            id = "test-item-1",
            pharmacyId = bundle.pharmacy.id,
            orderId = order.id,
            productId = bundle.products.first().id,
            productUnitId = bundle.productUnits.first().id,
            requestedQty = 1,
            nameAr = "Item",
            nameEn = "Item",
            unitPricePiastres = 5000L,
            createdAt = t0,
            updatedAt = t0,
        )

        val result = orderRepo.createOrder(
            pharmacyId = bundle.pharmacy.id,
            order = order,
            items = listOf(item),
            actorId = bundle.customer.id,
            autoSubmit = true,
        )

        val failure = assertIs<Outcome.Failure>(result)
        val error = assertIs<AppError.Forbidden>(failure.error)
        assertTrue(error.message.contains("مغلقة"))
    }

    @Test
    fun staffManagementGuardsPreventSelfDeactivationAndLastOwnerDemotion() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 999L,
            seedDemo = true,
        )
        val bundle = module.demoBundle!!
        val staffRepo = module.staffRepository

        val ownerUser = bundle.staff.first { it.role == StaffRole.OWNER }

        // Sign in as OWNER
        module.server.sessionFlow.value = Session(
            userId = ownerUser.id,
            role = StaffRole.OWNER,
            pharmacyId = bundle.pharmacy.id,
        )

        // Attempt 1: Owner tries to deactivate self
        val deactivatedSelf = ownerUser.copy(isActive = false)
        val deactivateOutcome = staffRepo.upsertStaff(bundle.pharmacy.id, deactivatedSelf)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(deactivateOutcome).error)

        // Sign in as another staff member (pharmacist) and try to edit staff -> forbidden
        val pharmacistUser = bundle.staff.first { it.role == StaffRole.PHARMACIST }
        module.server.sessionFlow.value = Session(
            userId = pharmacistUser.id,
            role = StaffRole.PHARMACIST,
            pharmacyId = bundle.pharmacy.id,
        )
        val pharmacistEditOutcome = staffRepo.upsertStaff(bundle.pharmacy.id, pharmacistUser.copy(fullName = "Changed"))
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(pharmacistEditOutcome).error)

        // Sign in as Platform Admin and try to demote the sole active owner
        module.server.sessionFlow.value = Session(
            userId = "admin",
            role = null,
            pharmacyId = null,
            isPlatformAdmin = true,
        )
        val demoteSoleOwner = ownerUser.copy(role = StaffRole.PHARMACIST)
        val demoteOutcome = staffRepo.upsertStaff(bundle.pharmacy.id, demoteSoleOwner)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(demoteOutcome).error)
    }

    @Test
    fun pharmacySettingsBoundsAreValidated() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 888L,
            seedDemo = true,
        )
        val bundle = module.demoBundle!!
        val pharmacyRepo = module.pharmacyRepository

        // Owner login
        val ownerUser = bundle.staff.first { it.role == StaffRole.OWNER }
        module.server.sessionFlow.value = Session(
            userId = ownerUser.id,
            role = StaffRole.OWNER,
            pharmacyId = bundle.pharmacy.id,
        )

        // Invalid timeout: 0
        val invalidZero = bundle.pharmacy.copy(answerTimeoutMinutes = 0)
        assertIs<AppError.Validation>(assertIs<Outcome.Failure>(pharmacyRepo.upsertPharmacy(invalidZero)).error)

        // Invalid timeout: 241
        val invalidHigh = bundle.pharmacy.copy(customerConfirmTimeoutMinutes = 241)
        assertIs<AppError.Validation>(assertIs<Outcome.Failure>(pharmacyRepo.upsertPharmacy(invalidHigh)).error)

        // Valid timeout: 60
        val valid = bundle.pharmacy.copy(answerTimeoutMinutes = 60, customerConfirmTimeoutMinutes = 120)
        assertIs<Outcome.Success<*>>(pharmacyRepo.upsertPharmacy(valid))
    }

    @Test
    fun exportDataAllowedWithExpiredSubscriptionAndLogsAudit() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 777L,
            seedDemo = true,
        )
        val bundle = module.demoBundle!!
        val analyticsRepo = module.analyticsRepository

        // Set subscription to EXPIRED
        val expiredSub = Subscription(
            id = "sub-exp",
            pharmacyId = bundle.pharmacy.id,
            plan = "trial",
            pricePiastres = 0L,
            status = SubscriptionStatus.EXPIRED,
            validUntil = t0 - 5.days,
            createdAt = t0 - 30.days,
            updatedAt = t0,
        )
        module.server.subscriptionsFlow.value += (expiredSub.id to expiredSub)

        val ownerUser = bundle.staff.first { it.role == StaffRole.OWNER }
        val viewer = ViewerContext(
            userId = ownerUser.id,
            role = StaffRole.OWNER,
            pharmacyId = bundle.pharmacy.id,
        )

        // Export Orders CSV
        val ordersCsv = assertIs<Outcome.Success<String>>(
            analyticsRepo.exportOrdersCsv(bundle.pharmacy.id, viewer),
        ).value
        assertTrue(ordersCsv.contains("order_number"))

        // Export Products CSV
        val productsCsv = assertIs<Outcome.Success<String>>(
            analyticsRepo.exportProductsCsv(bundle.pharmacy.id, viewer),
        ).value
        assertTrue(productsCsv.contains("name_ar"))

        // Check Audit entries
        val auditEntries = module.auditRepository.observe(bundle.pharmacy.id).first()
        val exportAudits = auditEntries.filter { it.action == AuditAction.EXPORT_DATA }
        assertEquals(2, exportAudits.size)

        // Pharmacist cannot export data
        val pharmacistUser = bundle.staff.first { it.role == StaffRole.PHARMACIST }
        val pharmacistViewer = ViewerContext(
            userId = pharmacistUser.id,
            role = StaffRole.PHARMACIST,
            pharmacyId = bundle.pharmacy.id,
        )
        val forbiddenExport = analyticsRepo.exportOrdersCsv(bundle.pharmacy.id, pharmacistViewer)
        assertIs<AppError.Forbidden>(assertIs<Outcome.Failure>(forbiddenExport).error)
    }

    @Test
    fun getCustomerAppendsViewCustomerAudit() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 666L,
            seedDemo = true,
        )
        val bundle = module.demoBundle!!
        val customerRepo = module.customerRepository

        val pharmacistUser = bundle.staff.first { it.role == StaffRole.PHARMACIST }
        val viewer = ViewerContext(
            userId = pharmacistUser.id,
            role = StaffRole.PHARMACIST,
            pharmacyId = bundle.pharmacy.id,
        )

        val customer = assertIs<Outcome.Success<*>>(
            customerRepo.getCustomer(bundle.pharmacy.id, bundle.customer.id, viewer),
        )
        assertNotNull(customer)

        val auditEntries = module.auditRepository.observe(bundle.pharmacy.id).first()
        val viewAudits = auditEntries.filter { it.action == AuditAction.VIEW_CUSTOMER }
        assertEquals(1, viewAudits.size)
        assertEquals(bundle.customer.id, viewAudits.first().targetId)
    }

    @Test
    fun platformAdminOtpVerificationReturnsPlatformAdminSession() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(t0),
            seed = 555L,
            seedDemo = true,
        )
        val authRepo = module.authRepository

        val sessionOutcome = authRepo.verifyOtp(DemoSeed.PLATFORM_ADMIN_PHONE, "123456")
        val session = assertIs<Outcome.Success<Session>>(sessionOutcome).value
        assertTrue(session.isPlatformAdmin)
        assertEquals("platform-admin", session.userId)
    }
}
