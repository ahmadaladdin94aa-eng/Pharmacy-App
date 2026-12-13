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
        val adminViewer = ViewerContext(userId = "platform-admin", role = null, pharmacyId = null, isPlatformAdmin = true)
        val (pharmacy, owner, zoneSub) = buildOnboardingInputs(data)
        val (zone, sub) = zoneSub
        assertTrue(data.platformRepository.createPharmacy(pharmacy, owner, zone, sub) is Outcome.Success)

        // Invalid transition: TRIAL -> SUSPENDED without reason fails Validation & writes no audit
        val suspendBlankFail = data.platformRepository.setSubscription(
            pharmacy.id,
            sub.copy(status = SubscriptionStatus.SUSPENDED),
            viewer = adminViewer,
            reason = "   ",
        )
        assertTrue(suspendBlankFail is Outcome.Failure && suspendBlankFail.error is AppError.Validation)
        assertTrue(
            data.platformRepository.observePlatformAudit().first().none {
                it.pharmacyId == pharmacy.id && it.action == AuditAction.SUSPEND_SUBSCRIPTION
            },
        )

        // Invalid transition: TRIAL -> EXPIRED before grace period ends rejected
        val earlyExpireFail = data.platformRepository.setSubscription(
            pharmacy.id,
            sub.copy(status = SubscriptionStatus.EXPIRED),
            viewer = adminViewer,
        )
        assertTrue(earlyExpireFail is Outcome.Failure && earlyExpireFail.error is AppError.Validation)

        // Allowed: TRIAL -> ACTIVE -> GRACE
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.ACTIVE), viewer = adminViewer) is Outcome.Success)
        assertEquals(SubscriptionStatus.ACTIVE, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.GRACE), viewer = adminViewer) is Outcome.Success)
        assertEquals(SubscriptionStatus.GRACE, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

        // Advance clock strictly past validUntil + DEFAULT_GRACE_DAYS -> EXPIRED allowed
        clock.advanceBy(30.days + SubscriptionRules.DEFAULT_GRACE_DAYS.days + 1.seconds)
        assertTrue(data.platformRepository.setSubscription(pharmacy.id, sub.copy(status = SubscriptionStatus.EXPIRED), viewer = adminViewer) is Outcome.Success)
        assertEquals(SubscriptionStatus.EXPIRED, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

        // Disallowed: EXPIRED -> SUSPENDED rejected even with non-blank reason
        val expiredSuspendFail = data.platformRepository.setSubscription(
            pharmacy.id,
            sub.copy(status = SubscriptionStatus.SUSPENDED),
            viewer = adminViewer,
            reason = "Admin attempt",
        )
        assertTrue(expiredSuspendFail is Outcome.Failure && expiredSuspendFail.error is AppError.Validation)

        // Re-activating EXPIRED -> ACTIVE with old validUntil in the past fails Validation
        val pastRenewFail = data.platformRepository.setSubscription(
            pharmacy.id,
            sub.copy(status = SubscriptionStatus.ACTIVE, validUntil = clock.now() - 1.days),
            viewer = adminViewer,
        )
        assertTrue(pastRenewFail is Outcome.Failure && pastRenewFail.error is AppError.Validation)

        // Manual payment renews validUntil into the future and sets ACTIVE
        assertTrue(data.platformRepository.recordManualPayment(pharmacy.id, 50000L, "IPN-SUB-01", viewer = adminViewer, notes = "Renewal") is Outcome.Success)
        val renewed = data.subscriptionRepository.observeSubscription(pharmacy.id).first()!!
        assertEquals(SubscriptionStatus.ACTIVE, renewed.status)
        assertTrue(renewed.validUntil > clock.now())
    }

    @Test
    fun setSubscriptionSupportsTrialActiveGraceToSuspendedWithAuditReasonAndSuspendedToActive() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val adminViewer = ViewerContext(userId = "platform-admin", role = null, pharmacyId = null, isPlatformAdmin = true)

        val cases = listOf(
            "trial-pharm" to ("+201099100001" to SubscriptionStatus.TRIAL),
            "active-pharm" to ("+201099100002" to SubscriptionStatus.ACTIVE),
            "grace-pharm" to ("+201099100003" to SubscriptionStatus.GRACE),
        )

        cases.forEachIndexed { idx, (slug, pair) ->
            val (phone, initialStatus) = pair
            val (pharmacy, owner, zoneSub) = buildOnboardingInputs(data, slug = slug, ownerPhone = phone)
            val sub = zoneSub.second.copy(status = initialStatus)
            assertTrue(data.platformRepository.createPharmacy(pharmacy, owner, zoneSub.first, sub) is Outcome.Success)

            // Missing reason rejected
            val noReason = data.platformRepository.setSubscription(
                pharmacy.id,
                sub.copy(status = SubscriptionStatus.SUSPENDED),
                viewer = adminViewer,
                reason = null,
            )
            assertTrue(noReason is Outcome.Failure && noReason.error is AppError.Validation)

            // Non-blank reason with quotes & newlines succeeds and escapes metadataJson properly
            val reasonText = "Policy \"violation\" #$idx\nLine2"
            val suspended = data.platformRepository.setSubscription(
                pharmacy.id,
                sub.copy(status = SubscriptionStatus.SUSPENDED),
                viewer = adminViewer,
                reason = reasonText,
            )
            assertTrue(suspended is Outcome.Success)
            assertEquals(SubscriptionStatus.SUSPENDED, data.subscriptionRepository.observeSubscription(pharmacy.id).first()?.status)

            val audit = data.platformRepository.observePlatformAudit().first()
                .firstOrNull { it.pharmacyId == pharmacy.id && it.action == AuditAction.SUSPEND_SUBSCRIPTION }
            assertTrue(audit != null && audit.targetId == sub.id)
            assertTrue(audit.metadataJson?.contains("""Policy \"violation\" #$idx\nLine2""") == true)

            // SUSPENDED -> ACTIVE fails if validUntil <= now
            val pastReactivate = data.platformRepository.setSubscription(
                pharmacy.id,
                sub.copy(status = SubscriptionStatus.ACTIVE, validUntil = clock.now()),
                viewer = adminViewer,
            )
            assertTrue(pastReactivate is Outcome.Failure && pastReactivate.error is AppError.Validation)

            // SUSPENDED -> ACTIVE succeeds when validUntil > now and appends REACTIVATE_SUBSCRIPTION audit
            val futureValid = clock.now() + 45.days
            val reactivated = data.platformRepository.setSubscription(
                pharmacy.id,
                sub.copy(status = SubscriptionStatus.ACTIVE, validUntil = futureValid),
                viewer = adminViewer,
            )
            assertTrue(reactivated is Outcome.Success)
            val saved = data.subscriptionRepository.observeSubscription(pharmacy.id).first()!!
            assertEquals(SubscriptionStatus.ACTIVE, saved.status)
            assertEquals(futureValid, saved.validUntil)

            val reactivateAudit = data.platformRepository.observePlatformAudit().first()
                .firstOrNull { it.pharmacyId == pharmacy.id && it.action == AuditAction.REACTIVATE_SUBSCRIPTION }
            assertTrue(reactivateAudit != null && reactivateAudit.targetId == sub.id)
            assertTrue(reactivateAudit.metadataJson?.contains(""""from":"suspended"""") == true)
            assertTrue(reactivateAudit.metadataJson?.contains(""""to":"active"""") == true)
            assertTrue(reactivateAudit.metadataJson?.contains(""""actor":"platform-admin"""") == true)
        }
    }

    @Test
    fun setSubscriptionAndManualPaymentRequirePlatformAdminViewer() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val demo = data.demoBundle!!
        val initialSub = data.subscriptionRepository.observeSubscription(demo.pharmacy.id).first()!!
        val initialAudits = data.platformRepository.observePlatformAudit().first().size

        val nonAdmin = ViewerContext(
            userId = demo.staff.first().id,
            role = StaffRole.OWNER,
            pharmacyId = demo.pharmacy.id,
            isPlatformAdmin = false,
        )

        val setSubOutcome = data.platformRepository.setSubscription(
            pharmacyId = demo.pharmacy.id,
            subscription = initialSub.copy(status = SubscriptionStatus.SUSPENDED),
            viewer = nonAdmin,
            reason = "Unauthorized attempt",
        )
        assertTrue(setSubOutcome is Outcome.Failure && setSubOutcome.error is AppError.Forbidden)

        val paymentOutcome = data.platformRepository.recordManualPayment(
            pharmacyId = demo.pharmacy.id,
            amountPiastres = 50_000L,
            reference = "UNAUTH-REF",
            viewer = nonAdmin,
            notes = "Unauthorized payment",
        )
        assertTrue(paymentOutcome is Outcome.Failure && paymentOutcome.error is AppError.Forbidden)

        assertEquals(initialSub, data.subscriptionRepository.observeSubscription(demo.pharmacy.id).first())
        assertEquals(initialAudits, data.platformRepository.observePlatformAudit().first().size)
    }

    @Test
    fun manualPaymentOnSuspendedSubscriptionWritesReactivateAudit() = runTest {
        val clock = AdvanceableTimeProvider()
        val data = FakeDataModule(timeProvider = clock, seedDemo = true)
        val adminViewer = ViewerContext(userId = "platform-admin-2", role = null, pharmacyId = null, isPlatformAdmin = true)
        val demo = data.demoBundle!!
        val initialSub = data.subscriptionRepository.observeSubscription(demo.pharmacy.id).first()!!

        assertTrue(
            data.platformRepository.setSubscription(
                pharmacyId = demo.pharmacy.id,
                subscription = initialSub.copy(status = SubscriptionStatus.SUSPENDED),
                viewer = adminViewer,
                reason = "Billing hold",
            ) is Outcome.Success,
        )

        assertTrue(
            data.platformRepository.recordManualPayment(
                pharmacyId = demo.pharmacy.id,
                amountPiastres = 50_000L,
                reference = "IPN-REACTIVATE-1",
                viewer = adminViewer,
                notes = "Cleared hold",
            ) is Outcome.Success,
        )

        val reactivateAudit = data.platformRepository.observePlatformAudit().first()
            .firstOrNull { it.pharmacyId == demo.pharmacy.id && it.action == AuditAction.REACTIVATE_SUBSCRIPTION }
        assertTrue(reactivateAudit != null)
        assertTrue(reactivateAudit.metadataJson?.contains(""""from":"suspended"""") == true)
        assertTrue(reactivateAudit.metadataJson?.contains(""""to":"active"""") == true)
        assertTrue(reactivateAudit.metadataJson?.contains(""""actor":"platform-admin-2"""") == true)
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
