package dev.dotp.rx.feat.admin

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
    fun signInRejectsNonAdminAndAcceptsPlatformAdmin() = runTest(testDispatcher) {
        val container = FakeAdminContainer()
        val vm = AdminSignInViewModel(container)

        vm.onPhoneChanged(DemoSeed.DEMO_OWNER_PHONE)
        vm.onOtpChanged("123456")
        vm.verifyOtp()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isNonAdminRejected)
        assertNull(container.currentSession.value)

        vm.fillDemoAdminPhone()
        vm.verifyOtp()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isNonAdminRejected)
        assertTrue(container.currentSession.value?.isPlatformAdmin == true)
    }

    @Test
    fun onboardingPharmacySubscriptionManualPaymentOrdersAuditAndWhiteLabelWork() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakeAdminContainer(advanceableClock = clock, seedSampleOrders = true)
        assertTrue(container.authRepository.verifyOtp(DemoSeed.PLATFORM_ADMIN_PHONE, "123456") is dev.dotp.rx.core.common.Outcome.Success)
        advanceUntilIdle()

        val dashboardVm = AdminDashboardViewModel(container)
        val pharmListVm = PharmaciesListViewModel(container)
        val jobs = mutableListOf(
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { dashboardVm.uiState.collect {} },
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { pharmListVm.uiState.collect {} },
        )
        advanceUntilIdle()
        assertTrue(dashboardVm.uiState.value.totalPharmacies >= 2)
        assertTrue(dashboardVm.uiState.value.totalOrders >= 2)

        // Create pharmacy
        val createVm = CreatePharmacyViewModel(container)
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
        val createdPharmId = createdRow.pharmacy.id

        // Subscription manual payment sets ACTIVE
        val subVm = SubscriptionEditorViewModel(createdPharmId, container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { subVm.uiState.collect {} }
        advanceUntilIdle()
        subVm.update { it.copy(status = SubscriptionStatus.EXPIRED) }
        subVm.saveSubscription()
        advanceUntilIdle()
        assertEquals(SubscriptionStatus.EXPIRED, container.subscriptionRepository.observeSubscription(createdPharmId).first()?.status)

        subVm.update { it.copy(paymentAmountEgp = "600.00", paymentReference = "CASH-991") }
        subVm.recordManualPayment()
        advanceUntilIdle()
        assertEquals(SubscriptionStatus.ACTIVE, container.subscriptionRepository.observeSubscription(createdPharmId).first()?.status)

        // Inspect all orders across pharmacies -> audit ADMIN_VIEW_ORDER & VIEW_PRESCRIPTION with reason
        val ordersVm = AllOrdersViewModel(container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { ordersVm.uiState.collect {} }
        advanceUntilIdle()
        val firstOrder = ordersVm.uiState.value.orders.first().order

        val orderDetailVm = AdminOrderDetailViewModel(firstOrder.pharmacyId, firstOrder.id, container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { orderDetailVm.uiState.collect {} }
        advanceUntilIdle()
        val rx = orderDetailVm.uiState.value.prescriptions.first()

        // Blank reason fails
        orderDetailVm.promptViewPrescription(rx.id)
        orderDetailVm.onRxReasonChanged("   ")
        orderDetailVm.confirmViewPrescription()
        advanceUntilIdle()
        assertNotNull(orderDetailVm.uiState.value.errorMessage)
        assertNull(orderDetailVm.uiState.value.verifiedPrescriptionUrl)

        // Non-blank reason succeeds & appends audit
        orderDetailVm.onRxReasonChanged("Dispute #404 verification")
        orderDetailVm.confirmViewPrescription()
        advanceUntilIdle()
        assertNotNull(orderDetailVm.uiState.value.verifiedPrescriptionUrl)

        // Cross-pharmacy customers lookup logs VIEW_CUSTOMER
        val customersVm = CrossCustomersViewModel(container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { customersVm.uiState.collect {} }
        advanceUntilIdle()
        val targetCustomer = customersVm.uiState.value.rows.first().customer
        customersVm.inspectCustomer(targetCustomer.id)
        advanceUntilIdle()
        assertEquals(targetCustomer.id, customersVm.uiState.value.inspectedCustomer?.id)

        // Audit viewer sees ADMIN_VIEW_ORDER, VIEW_PRESCRIPTION, VIEW_CUSTOMER
        val auditVm = PlatformAuditViewModel(container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { auditVm.uiState.collect {} }
        advanceUntilIdle()
        val actions = auditVm.uiState.value.entries.map { it.action }.toSet()
        assertTrue(AuditAction.ADMIN_VIEW_ORDER in actions)
        assertTrue(AuditAction.VIEW_PRESCRIPTION in actions)
        assertTrue(AuditAction.VIEW_CUSTOMER in actions)

        // White-label helper output
        val wlVm = WhiteLabelHelperViewModel(container)
        jobs += backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { wlVm.uiState.collect {} }
        advanceUntilIdle()
        wlVm.selectPharmacy(createdRow.pharmacy)
        advanceUntilIdle()
        assertTrue(wlVm.uiState.value.propertiesContent.contains("slug=al-nasr"))
        assertEquals("./gradlew :app:client:assembleDebug -PbrandSlug=al-nasr", wlVm.uiState.value.gradleCommand)

        jobs.forEach { it.cancel() }
    }
}
