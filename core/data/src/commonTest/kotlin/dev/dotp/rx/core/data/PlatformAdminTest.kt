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
import dev.dotp.rx.core.model.SubscriptionRules
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

class PlatformAdminTest {

    private fun buildOnboardingInputs(
        data: FakeDataModule,
        slug: String = "shifa-maadi",
        ownerPhone: String = "+201099988870",
    ): Triple<Pharmacy, StaffUser, Pair<DeliveryZone, Subscription>> {
        val now = data.server.timeProvider.now()
        val pharmId = data.server.idGenerator.nextId()
        val pharmacy = Pharmacy(
            id = pharmId,
            pharmacyId = pharmId,
            slug = slug,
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
            phone = ownerPhone,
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
        return Triple(pharmacy, owner, zone to sub)
    }

    @Test
    fun createPharmacyCreatesOwnerZoneSubscriptionAndAllowsOwnerOtpLogin() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val (pharmacy, owner, zoneSub) = buildOnboardingInputs(data)
        val (zone, sub) = zoneSub

        val created = data.platformRepository.createPharmacy(pharmacy, owner, zone, sub)
        assertTrue(created is Outcome.Success)

        val allPharms = data.platformRepository.observeAllPharmacies().first()
        assertTrue(allPharms.any { it.id == pharmacy.id })
        assertEquals(1, data.deliveryZoneRepository.observeZones(pharmacy.id).first().size)
        assertEquals(SubscriptionStatus.TRIAL, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

        // Newly onboarded owner can sign in with OTP
        val login = data.authRepository.verifyOtp("+201099988870", "123456")
        assertTrue(login is Outcome.Success)
        assertEquals(pharmacy.id, login.value.pharmacyId)
        assertEquals(StaffRole.OWNER, login.value.role)
    }

    @Test
    fun setSubscriptionEnforcesTransitionRulesAndManualPaymentRenewsExpired() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val (pharmacy, owner, zoneSub) = buildOnboardingInputs(data)
        val (zone, sub) = zoneSub
        assertTrue(data.platformRepository.createPharmacy(pharmacy, owner, zone, sub) is Outcome.Success)

        // Invalid transition: TRIAL -> SUSPENDED rejected with AppError.Validation
        val suspendFail = data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.SUSPENDED))
        assertTrue(suspendFail is Outcome.Failure && suspendFail.error is AppError.Validation)

        // Invalid transition: TRIAL -> EXPIRED before grace period ends rejected
        val earlyExpireFail = data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.EXPIRED))
        assertTrue(earlyExpireFail is Outcome.Failure && earlyExpireFail.error is AppError.Validation)

        // Allowed: TRIAL -> ACTIVE -> GRACE
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.ACTIVE)) is Outcome.Success)
        assertEquals(SubscriptionStatus.ACTIVE, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.GRACE)) is Outcome.Success)
        assertEquals(SubscriptionStatus.GRACE, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

        // Advance clock strictly past validUntil + DEFAULT_GRACE_DAYS -> EXPIRED allowed
        clock.advanceBy(30.days + SubscriptionRules.DEFAULT_GRACE_DAYS.days + 1.seconds)
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.EXPIRED)) is Outcome.Success)
        assertEquals(SubscriptionStatus.EXPIRED, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

        // Re-activating EXPIRED -> ACTIVE with old validUntil in the past fails Validation
        val pastRenewFail = data.platformRepository.setSubscription(
            pharmacy.id,
            sub.copy(status = SubscriptionStatus.ACTIVE, validUntil = clock.now() - 1.days),
        )
        assertTrue(pastRenewFail is Outcome.Failure && pastRenewFail.error is AppError.Validation)

        // Manual payment renews validUntil into the future and sets ACTIVE
        assertTrue(data.platformRepository.recordManualPayment(pharmacy.id, 50000L, "IPN-SUB-01", "Renewal") is Outcome.Success)
        val renewed = data.subscriptionRepository.observeSubscription(pharmacy.id).first()!!
        assertEquals(SubscriptionStatus.ACTIVE, renewed.status)
        assertTrue(renewed.validUntil > clock.now())
    }

    @Test
    fun createPharmacyIsAtomicWhenMidWriteFailureOccurs() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val initialPharmacyCount = data.server.pharmaciesFlow.value.size
        val initialStaffCount = data.server.staffFlow.value.size
        val initialZonesCount = data.server.zonesFlow.value.size
        val initialSubsCount = data.server.subscriptionsFlow.value.size

        val (pharmacy, owner, zoneSub) = buildOnboardingInputs(data, slug = "atomic-fail", ownerPhone = "+201077766655")
        val (zone, sub) = zoneSub

        data.server.afterCreatePharmacyBeforeChildrenHook = {
            throw IllegalStateException("Simulated DB write failure after Pharmacy row")
        }

        val outcome = data.platformRepository.createPharmacy(pharmacy, owner, zone, sub)
        assertTrue(outcome is Outcome.Failure)

        // Nothing remains in any table
        assertEquals(initialPharmacyCount, data.server.pharmaciesFlow.value.size)
        assertEquals(initialStaffCount, data.server.staffFlow.value.size)
        assertEquals(initialZonesCount, data.server.zonesFlow.value.size)
        assertEquals(initialSubsCount, data.server.subscriptionsFlow.value.size)
        assertFalse(data.server.pharmaciesFlow.value.containsKey(pharmacy.id))
        assertFalse(data.server.staffFlow.value.containsKey(owner.id))
        assertFalse(data.server.zonesFlow.value.containsKey(zone.id))
        assertFalse(data.server.subscriptionsFlow.value.containsKey(sub.id))
    }

    @Test
    fun createPharmacyRejectsDuplicateSlugAndDuplicateOwnerPhoneWithZeroPartialState() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val initialPharmacyCount = data.server.pharmaciesFlow.value.size
        val initialStaffCount = data.server.staffFlow.value.size
        val initialZonesCount = data.server.zonesFlow.value.size
        val initialSubsCount = data.server.subscriptionsFlow.value.size

        // Duplicate slug ("amal-demo" already seeded)
        val dupSlug = buildOnboardingInputs(data, slug = "AMAL-DEMO", ownerPhone = "+201088877766")
        val dupSlugRes = data.platformRepository.createPharmacy(dupSlug.first, dupSlug.second, dupSlug.third.first, dupSlug.third.second)
        assertTrue(dupSlugRes is Outcome.Failure && dupSlugRes.error is AppError.Conflict)
        assertEquals(initialPharmacyCount, data.server.pharmaciesFlow.value.size)
        assertEquals(initialStaffCount, data.server.staffFlow.value.size)
        assertEquals(initialZonesCount, data.server.zonesFlow.value.size)
        assertEquals(initialSubsCount, data.server.subscriptionsFlow.value.size)

        // Duplicate owner phone (DemoSeed.DEMO_OWNER_PHONE already registered)
        val dupPhone = buildOnboardingInputs(data, slug = "brand-new-pharm", ownerPhone = DemoSeed.DEMO_OWNER_PHONE)
        val dupPhoneRes = data.platformRepository.createPharmacy(dupPhone.first, dupPhone.second, dupPhone.third.first, dupPhone.third.second)
        assertTrue(dupPhoneRes is Outcome.Failure && dupPhoneRes.error is AppError.Conflict)
        assertEquals(initialPharmacyCount, data.server.pharmaciesFlow.value.size)
        assertEquals(initialStaffCount, data.server.staffFlow.value.size)
        assertEquals(initialZonesCount, data.server.zonesFlow.value.size)
        assertEquals(initialSubsCount, data.server.subscriptionsFlow.value.size)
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
