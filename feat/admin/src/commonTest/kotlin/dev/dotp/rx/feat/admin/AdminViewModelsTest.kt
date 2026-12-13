package dev.dotp.rx.feat.admin

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.SubscriptionRules
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun TestScope.signedInContainer(
        clock: AdvanceableTimeProvider = AdvanceableTimeProvider(),
        seedSampleOrders: Boolean = true,
    ): FakeAdminContainer {
        val container = FakeAdminContainer(advanceableClock = clock, seedSampleOrders = seedSampleOrders)
        assertTrue(container.authRepository.verifyOtp(DemoSeed.PLATFORM_ADMIN_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        return container
    }

    @Test
    fun adminRouteCodecRoundTrip() {
        val routes = listOf(
            AdminRoute.SignIn,
            AdminRoute.Dashboard,
            AdminRoute.Pharmacies,
            AdminRoute.CreatePharmacy,
            AdminRoute.PharmacyDetail("pharm-1"),
            AdminRoute.SubscriptionEditor("pharm-1"),
            AdminRoute.AllOrders,
            AdminRoute.OrderDetail("pharm-1", "ord-99"),
            AdminRoute.Customers,
            AdminRoute.AuditLog,
            AdminRoute.WhiteLabelHelper,
        )
        for (route in routes) {
            assertEquals(route, AdminRouteCodec.decode(AdminRouteCodec.encode(route)))
        }
        assertNull(AdminRouteCodec.decode("invalid"))
    }

    @Test
    fun signInRejectsNonAdminPhone() = runTest(testDispatcher) {
        val container = FakeAdminContainer()
        val vm = AdminSignInViewModel(container)

        vm.onPhoneChanged(DemoSeed.DEMO_OWNER_PHONE)
        vm.onOtpChanged("123456")
        vm.verifyOtp()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isNonAdminRejected)
        assertNull(container.currentSession.value)
    }

    @Test
    fun signInAcceptsPlatformAdminPhone() = runTest(testDispatcher) {
        val container = FakeAdminContainer()
        val vm = AdminSignInViewModel(container)

        vm.fillDemoAdminPhone()
        vm.verifyOtp()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isNonAdminRejected)
        assertTrue(container.currentSession.value?.isPlatformAdmin == true)
    }

    @Test
    fun dashboardComputesPlatformMetricsAndConfirmedDeliveredSales() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = signedInContainer(clock = clock, seedSampleOrders = true)
        val firstBundle = container.dataModule.demoBundle!!
        val ownerId = firstBundle.staff.first().id
        val courier = firstBundle.courier
        val firstOrder = container.orderRepository.observeOrdersForPharmacy(firstBundle.pharmacy.id).first().first()
        val items = container.orderRepository.observeOrderItems(firstBundle.pharmacy.id, firstOrder.id).first()

        // Move first order through full lifecycle and confirm payment -> DELIVERED + CONFIRMED
        assertTrue(container.orderRepository.startReview(firstBundle.pharmacy.id, firstOrder.id, ownerId) is Outcome.Success)
        assertTrue(container.orderRepository.proposeQuote(firstBundle.pharmacy.id, firstOrder.id, ownerId, items, firstOrder.deliveryFeePiastres, null) is Outcome.Success)
        assertTrue(
            container.orderRepository.customerConfirm(
                firstBundle.pharmacy.id,
                firstOrder.id,
                firstOrder.customerId,
                items.associate { it.id to dev.dotp.rx.core.model.CustomerDecision.ACCEPTED },
            ) is Outcome.Success,
        )
        assertTrue(container.orderRepository.startDelivery(firstBundle.pharmacy.id, firstOrder.id, ownerId, courier.id) is Outcome.Success)
        assertTrue(container.orderRepository.confirmPayment(firstBundle.pharmacy.id, firstOrder.id, ownerId, null) is Outcome.Success)
        assertTrue(container.orderRepository.markDelivered(firstBundle.pharmacy.id, firstOrder.id, ownerId) is Outcome.Success)

        val dashboardVm = AdminDashboardViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            dashboardVm.uiState.collect {}
        }
        advanceUntilIdle()

        val state = dashboardVm.uiState.value
        assertEquals(2, state.totalPharmacies)
        assertEquals(1, state.activeSubscriptions) // amal-demo=TRIAL, al-nour=ACTIVE
        assertEquals(2, state.totalOrders)
        assertEquals(2, state.metrics.ordersLast24h)
        assertEquals(2, state.metrics.ordersLast7d)
        assertEquals(1, state.pendingOrders)
        assertEquals(firstOrder.totalPiastres, state.metrics.confirmedDeliveredSalesPiastres)
        assertEquals(2, state.metrics.perPharmacyRows.size)

        job.cancel()
    }

    @Test
    fun createPharmacyCreatesPharmacyOwnerZoneAndTrialSubscription() = runTest(testDispatcher) {
        val container = signedInContainer(seedSampleOrders = false)
        val pharmListVm = PharmaciesListViewModel(container)
        val createVm = CreatePharmacyViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            pharmListVm.uiState.collect {}
        }
        advanceUntilIdle()

        createVm.update {
            it.copy(
                nameAr = "صيدلية النصر",
                nameEn = "Al Nasr Pharmacy",
                slug = "al-nasr",
                phone = "01055566677",
                addressLine = "ش الهرم، الجيزة",
                ownerName = "د. كريم",
                ownerPhone = "01055566678",
                zoneFeeEgp = "18.00",
                zoneEtaMinutes = "35",
            )
        }
        createVm.submit()
        advanceUntilIdle()

        val createdRow = pharmListVm.uiState.value.rows.firstOrNull { it.pharmacy.slug == "al-nasr" }
        assertNotNull(createdRow)
        assertEquals(SubscriptionStatus.TRIAL, createdRow.subscription?.status)
        assertEquals(1, container.dataModule.deliveryZoneRepository.observeZones(createdRow.pharmacy.id).first().size)

        job.cancel()
    }

    @Test
    fun subscriptionEditEnforcesTransitionRulesAndExpiryBoundary() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = signedInContainer(clock = clock, seedSampleOrders = false)
        val pharmacyId = container.dataModule.demoBundle!!.pharmacy.id // starts TRIAL, validUntil = now + 30.days
        val subVm = SubscriptionEditorViewModel(pharmacyId, container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            subVm.uiState.collect {}
        }
        advanceUntilIdle()

        // Disallowed: TRIAL -> EXPIRED before validUntil + graceDays
        subVm.update { it.copy(status = SubscriptionStatus.EXPIRED) }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertNotNull(subVm.uiState.value.errorMessage)
        assertEquals(SubscriptionStatus.TRIAL, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)

        // Allowed: TRIAL -> ACTIVE -> GRACE
        subVm.update { it.copy(status = SubscriptionStatus.ACTIVE) }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertEquals(SubscriptionStatus.ACTIVE, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)

        // Advance clock past 30 days + DEFAULT_GRACE_DAYS -> EXPIRED allowed
        clock.advanceBy(30.days + SubscriptionRules.DEFAULT_GRACE_DAYS.days + 1.seconds)
        subVm.update { it.copy(status = SubscriptionStatus.EXPIRED) }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertEquals(SubscriptionStatus.EXPIRED, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)

        job.cancel()
    }

    @Test
    fun subscriptionSuspensionRequiresReasonAndAuditsBeforeReactivation() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = signedInContainer(clock = clock, seedSampleOrders = false)
        val pharmacyId = container.dataModule.demoBundle!!.pharmacy.id
        val subVm = SubscriptionEditorViewModel(pharmacyId, container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            subVm.uiState.collect {}
        }
        advanceUntilIdle()

        // Blank reason fails and writes no audit
        subVm.update { it.copy(status = SubscriptionStatus.SUSPENDED, reason = "  ") }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertNotNull(subVm.uiState.value.errorMessage)
        assertEquals(SubscriptionStatus.TRIAL, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)
        assertTrue(container.platformRepository.observePlatformAudit().first().none { it.action == AuditAction.SUSPEND_SUBSCRIPTION })

        // Non-blank reason succeeds and appends SUSPEND_SUBSCRIPTION audit entry
        subVm.update { it.copy(status = SubscriptionStatus.SUSPENDED, reason = "Overdue invoice") }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertNull(subVm.uiState.value.errorMessage)
        assertEquals(SubscriptionStatus.SUSPENDED, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)
        val audit = container.platformRepository.observePlatformAudit().first()
            .firstOrNull { it.pharmacyId == pharmacyId && it.action == AuditAction.SUSPEND_SUBSCRIPTION }
        assertNotNull(audit)
        assertTrue(audit.metadataJson?.contains("Overdue invoice") == true)

        // Reactivate SUSPENDED -> ACTIVE with future validUntil
        subVm.update { it.copy(status = SubscriptionStatus.ACTIVE) }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertNull(subVm.uiState.value.errorMessage)
        assertEquals(SubscriptionStatus.ACTIVE, container.subscriptionRepository.observeSubscription(pharmacyId).first()?.status)
        val reactivateAudit = container.platformRepository.observePlatformAudit().first()
            .firstOrNull { it.pharmacyId == pharmacyId && it.action == AuditAction.REACTIVATE_SUBSCRIPTION }
        assertNotNull(reactivateAudit)
        assertTrue(reactivateAudit.metadataJson?.contains(""""from":"suspended"""") == true)
        assertTrue(reactivateAudit.metadataJson?.contains(""""to":"active"""") == true)

        job.cancel()
    }

    @Test
    fun manualPaymentActivatesExpiredSubscriptionWithFutureValidity() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = signedInContainer(clock = clock, seedSampleOrders = false)
        val pharmacyId = container.dataModule.demoBundle!!.pharmacy.id

        // Move past grace period and mark EXPIRED
        clock.advanceBy(30.days + SubscriptionRules.DEFAULT_GRACE_DAYS.days + 1.seconds)
        val currentSub = container.subscriptionRepository.observeSubscription(pharmacyId).first()!!
        val adminViewer = container.adminViewerOrNull()!!
        assertTrue(
            container.platformRepository.setSubscription(
                pharmacyId,
                currentSub.copy(status = SubscriptionStatus.EXPIRED),
                viewer = adminViewer,
            ) is Outcome.Success,
        )

        val subVm = SubscriptionEditorViewModel(pharmacyId, container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            subVm.uiState.collect {}
        }
        advanceUntilIdle()

        subVm.update { it.copy(paymentAmountEgp = "600.00", paymentReference = "CASH-991") }
        subVm.recordManualPayment()
        advanceUntilIdle()

        val updatedSub = container.subscriptionRepository.observeSubscription(pharmacyId).first()!!
        assertEquals(SubscriptionStatus.ACTIVE, updatedSub.status)
        assertTrue(updatedSub.validUntil > clock.now())
        assertNull(subVm.uiState.value.errorMessage)

        job.cancel()
    }

    @Test
    fun ordersAuditRecordsAdminViewOrder() = runTest(testDispatcher) {
        val container = signedInContainer(seedSampleOrders = true)
        val ordersVm = AllOrdersViewModel(container)
        val job1 = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            ordersVm.uiState.collect {}
        }
        advanceUntilIdle()
        val targetOrder = ordersVm.uiState.value.orders.first().order

        val detailVm = AdminOrderDetailViewModel(targetOrder.pharmacyId, targetOrder.id, container)
        val job2 = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            detailVm.uiState.collect {}
        }
        advanceUntilIdle()

        val auditVm = PlatformAuditViewModel(container)
        val job3 = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            auditVm.uiState.collect {}
        }
        advanceUntilIdle()

        assertTrue(
            auditVm.uiState.value.entries.any {
                it.action == AuditAction.ADMIN_VIEW_ORDER &&
                    it.targetId == targetOrder.id &&
                    it.pharmacyId == targetOrder.pharmacyId
            },
        )

        job1.cancel()
        job2.cancel()
        job3.cancel()
    }

    @Test
    fun viewPrescriptionRequiresNonBlankReasonAndRecordsAudit() = runTest(testDispatcher) {
        val container = signedInContainer(seedSampleOrders = true)
        val firstBundle = container.dataModule.demoBundle!!
        val firstOrder = container.orderRepository.observeOrdersForPharmacy(firstBundle.pharmacy.id).first().first()

        val detailVm = AdminOrderDetailViewModel(firstOrder.pharmacyId, firstOrder.id, container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            detailVm.uiState.collect {}
        }
        advanceUntilIdle()
        val rx = detailVm.uiState.value.prescriptions.first()

        // Blank reason fails and reveals no signed URL
        detailVm.promptViewPrescription(rx.id)
        detailVm.onRxReasonChanged("   ")
        detailVm.confirmViewPrescription()
        advanceUntilIdle()
        assertNotNull(detailVm.uiState.value.errorMessage)
        assertNull(detailVm.uiState.value.verifiedPrescriptionUrl)

        // Non-blank reason succeeds and appends audited VIEW_PRESCRIPTION event
        detailVm.onRxReasonChanged("Dispute #404 verification")
        detailVm.confirmViewPrescription()
        advanceUntilIdle()
        assertNull(detailVm.uiState.value.errorMessage)
        assertNotNull(detailVm.uiState.value.verifiedPrescriptionUrl)

        val entries = container.platformRepository.observePlatformAudit().first()
        assertTrue(entries.any { it.action == AuditAction.VIEW_PRESCRIPTION && it.targetId == rx.id })

        job.cancel()
    }

    @Test
    fun customersLookupAuditsViewCustomerAcrossPharmacies() = runTest(testDispatcher) {
        val container = signedInContainer(seedSampleOrders = true)
        val customersVm = CrossCustomersViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            customersVm.uiState.collect {}
        }
        advanceUntilIdle()

        val targetCustomer = customersVm.uiState.value.rows.first().customer
        customersVm.inspectCustomer(targetCustomer.id)
        advanceUntilIdle()

        assertEquals(targetCustomer.id, customersVm.uiState.value.inspectedCustomer?.id)
        val entries = container.platformRepository.observePlatformAudit().first()
        assertTrue(
            entries.any {
                it.action == AuditAction.VIEW_CUSTOMER &&
                    it.targetId == targetCustomer.id &&
                    it.pharmacyId == targetCustomer.pharmacyId
            },
        )

        job.cancel()
    }

    @Test
    fun whiteLabelHelperGeneratesPropertiesAndGradleCommand() = runTest(testDispatcher) {
        val container = signedInContainer(seedSampleOrders = false)
        val wlVm = WhiteLabelHelperViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            wlVm.uiState.collect {}
        }
        advanceUntilIdle()

        val secondPharmacy = container.dataModule.secondDemoBundle!!.pharmacy
        wlVm.selectPharmacy(secondPharmacy)
        advanceUntilIdle()

        assertTrue(wlVm.uiState.value.propertiesContent.contains("slug=${secondPharmacy.slug}"))
        assertTrue(wlVm.uiState.value.propertiesContent.contains("appNameEn=${secondPharmacy.nameEn}"))
        assertEquals(
            "./gradlew :app:client:assembleDebug -PbrandSlug=${secondPharmacy.slug}",
            wlVm.uiState.value.gradleCommand,
        )

        job.cancel()
    }
}
