package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class PlatformAdminTest {

    @Test
    fun createPharmacyCreatesOwnerZoneSubscriptionAndAllowsOwnerOtpLogin() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val now = clock.now()
        val pharmId = data.server.idGenerator.nextId()

        val pharmacy = Pharmacy(
            id = pharmId,
            pharmacyId = pharmId,
            slug = "shifa-maadi",
            nameAr = "صيدلية الشفاء",
            nameEn = "Al Shifa Pharmacy",
            phone = "+201099988877",
            addressLine = "شارع 9، المعادي",
            createdAt = now,
            updatedAt = now,
        )
        val owner = StaffUser(
            id = data.server.idGenerator.nextId(),
            pharmacyId = pharmId,
            fullName = "د. طارق نبيل",
            phone = "+201099988870",
            role = StaffRole.OWNER,
            createdAt = now,
            updatedAt = now,
        )
        val zone = DeliveryZone(
            id = data.server.idGenerator.nextId(),
            pharmacyId = pharmId,
            nameAr = "المعادي الجديدة",
            nameEn = "New Maadi",
            feePiastres = 2000L,
            minOrderPiastres = 0L,
            estimatedMinutes = 25,
            createdAt = now,
            updatedAt = now,
        )
        val sub = Subscription(
            id = data.server.idGenerator.nextId(),
            pharmacyId = pharmId,
            plan = "growth-egp",
            pricePiastres = 50000L,
            status = SubscriptionStatus.TRIAL,
            validUntil = now + 30.days,
            createdAt = now,
            updatedAt = now,
        )

        val created = data.platformRepository.createPharmacy(pharmacy, owner, zone, sub)
        assertTrue(created is Outcome.Success)

        val allPharms = data.platformRepository.observeAllPharmacies().first()
        assertTrue(allPharms.any { it.id == pharmId })
        assertEquals(1, data.deliveryZoneRepository.observeZones(pharmId).first().size)
        assertEquals(SubscriptionStatus.TRIAL, data.subscriptionRepository.observeSubscription(pharmId).first()?.status)

        // Manual payment activates suspended/trial subscription
        assertTrue(
            data.platformRepository.setSubscription(pharmId, sub.copy(status = SubscriptionStatus.SUSPENDED)) is Outcome.Success,
        )
        assertEquals(SubscriptionStatus.SUSPENDED, data.subscriptionRepository.observeSubscription(pharmId).first()?.status)
        assertTrue(
            data.platformRepository.recordManualPayment(pharmId, 50000L, "IPN-SUB-01", "Annual renewal") is Outcome.Success,
        )
        assertEquals(SubscriptionStatus.ACTIVE, data.subscriptionRepository.observeSubscription(pharmId).first()?.status)

        // Newly onboarded owner can sign in with OTP
        val login = data.authRepository.verifyOtp("+201099988870", "123456")
        assertTrue(login is Outcome.Success)
        assertEquals(pharmId, login.value.pharmacyId)
        assertEquals(StaffRole.OWNER, login.value.role)
    }

    @Test
    fun crossPharmacyCustomerLookupRequiresPlatformAdminAndAuditsView() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val secondCustomer = data.secondDemoBundle!!.customer

        val nonAdmin = ViewerContext(
            userId = data.demoBundle!!.staff.first().id,
            role = StaffRole.OWNER,
            pharmacyId = data.demoBundle.pharmacy.id,
            isPlatformAdmin = false,
        )
        val forbidden = data.platformRepository.getCustomerAcrossPharmacies(secondCustomer.id, nonAdmin)
        assertTrue(forbidden is Outcome.Failure && forbidden.error is AppError.Forbidden)

        val admin = ViewerContext(
            userId = "platform-admin",
            role = null,
            pharmacyId = null,
            isPlatformAdmin = true,
        )
        val ok = data.platformRepository.getCustomerAcrossPharmacies(secondCustomer.id, admin)
        assertTrue(ok is Outcome.Success)
        assertEquals(secondCustomer.id, ok.value.id)

        val audit = data.platformRepository.observePlatformAudit().first()
        assertTrue(
            audit.any {
                it.pharmacyId == secondCustomer.pharmacyId &&
                    it.action == AuditAction.VIEW_CUSTOMER &&
                    it.targetId == secondCustomer.id
            },
        )
    }
}
