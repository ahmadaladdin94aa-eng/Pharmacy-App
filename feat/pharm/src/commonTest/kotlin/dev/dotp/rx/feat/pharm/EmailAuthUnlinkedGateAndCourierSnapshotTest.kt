package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class EmailAuthUnlinkedGateAndCourierSnapshotTest {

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
    fun emailOtpSignsInSeededStaffAndEnforcesCooldown() = runTest(testDispatcher) {
        val container = FakePharmContainer(enableDebugSimulator = false)
        val vm = PharmSignInViewModel(container)
        val events = mutableListOf<PharmSignInEvent>()
        val eventJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.events.collect { events += it }
        }

        vm.fillDemoEmail(PharmSignInViewModel.DEMO_PHARMACIST_EMAIL)
        vm.sendEmailCode()
        runCurrent()

        assertTrue(vm.uiState.value.emailOtpSent)
        assertEquals(AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS, vm.uiState.value.emailResendCooldownSeconds)

        // Wrong code shows backend validation error
        vm.onEmailOtpChanged("000000")
        vm.verifyEmailCode()
        runCurrent()
        assertEquals(PharmSignInError.BACKEND_ERROR, vm.uiState.value.error)
        assertTrue(vm.uiState.value.appError is AppError.Validation)
        assertTrue(events.isEmpty())

        // Correct code logs in as PHARMACIST
        vm.onEmailOtpChanged("123456")
        vm.verifyEmailCode()
        advanceUntilIdle()

        assertNull(vm.uiState.value.error)
        assertEquals(StaffRole.PHARMACIST, container.currentSession.value?.role)
        assertEquals(PharmSignInEvent.SignedIn, events.single())

        eventJob.cancel()
    }

    @Test
    fun unlinkedEmailRoutesToUnlinkedGateAndCheckAgainLinksInvitedStaff() = runTest(testDispatcher) {
        val container = FakePharmContainer(enableDebugSimulator = false)
        val signInVm = PharmSignInViewModel(container)
        val signInEvents = mutableListOf<PharmSignInEvent>()
        val signInJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            signInVm.events.collect { signInEvents += it }
        }

        val unlinkedEmail = "newstaff@amal.rx"
        signInVm.onEmailChanged(unlinkedEmail)
        signInVm.sendEmailCode()
        runCurrent()
        signInVm.onEmailOtpChanged("123456")
        signInVm.verifyEmailCode()
        advanceUntilIdle()

        // Authenticated without a pharmacy role -> routed to unlinked gate without signing out
        assertNotNull(container.currentSession.value)
        assertNull(container.currentSession.value?.role)
        assertEquals(unlinkedEmail, container.currentSession.value?.email)
        assertEquals(PharmSignInEvent.SignedInUnlinked, signInEvents.single())

        val gateVm = UnlinkedStaffViewModel(container)
        val gateEvents = mutableListOf<UnlinkedStaffEvent>()
        val gateJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            gateVm.uiState.collect {}
        }
        val gateEventsJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            gateVm.events.collect { gateEvents += it }
        }
        advanceUntilIdle()
        assertEquals(unlinkedEmail, gateVm.uiState.value.email)

        // Check before invite exists -> stays unlinked with feedback
        gateVm.checkAgain()
        advanceUntilIdle()
        assertTrue(gateVm.uiState.value.notLinkedYet)
        assertTrue(gateEvents.isEmpty())

        // Pharmacy owner invites this email to staff
        val now = container.timeProvider.now()
        assertTrue(
            container.staffRepository.upsertStaff(
                container.pharmacyId,
                StaffUser(
                    id = container.generateId(),
                    pharmacyId = container.pharmacyId,
                    fullName = "د. ياسمين طارق",
                    phone = "+201099988877",
                    email = unlinkedEmail,
                    role = StaffRole.PHARMACIST,
                    isActive = true,
                    createdAt = now,
                    updatedAt = now,
                ),
            ) is Outcome.Success,
        )

        // Check again links the account and emits Linked
        gateVm.checkAgain()
        advanceUntilIdle()
        assertFalse(gateVm.uiState.value.notLinkedYet)
        assertEquals(StaffRole.PHARMACIST, container.currentSession.value?.role)
        assertEquals(container.pharmacyId, container.currentSession.value?.pharmacyId)
        assertEquals(UnlinkedStaffEvent.Linked, gateEvents.single())

        signInJob.cancel()
        gateJob.cancel()
        gateEventsJob.cancel()
    }

    @Test
    fun courierInboxDispatchAndDeliveryRenderCustomerSnapshotsFromOrder() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        // Pharmacist prepares and dispatches an incoming demo order (populated with customer snapshots)
        assertTrue(container.authRepository.sendEmailCode(DemoSeed.DEMO_PHARMACIST_EMAIL) is Outcome.Success)
        assertTrue(container.authRepository.verifyEmailCode(DemoSeed.DEMO_PHARMACIST_EMAIL, "123456") is Outcome.Success)
        advanceUntilIdle()

        val pharmacistId = container.currentSession.value!!.userId
        val courier = container.courierRepository.observeCouriers(container.pharmacyId).first().first()
        val order = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value
        assertEquals(container.dataModule.demoBundle!!.customer.fullName, order.customerNameSnapshot)
        assertEquals(container.dataModule.demoBundle!!.customer.phone, order.customerPhoneSnapshot)

        assertTrue(container.orderRepository.startReview(container.pharmacyId, order.id, pharmacistId) is Outcome.Success)
        val items = container.orderRepository.observeOrderItems(container.pharmacyId, order.id).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, order.id, pharmacistId, items, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(order.id) is Outcome.Success)

        val dispatchVm = DispatchViewModel(order.id, container)
        val dispatchJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            dispatchVm.uiState.collect {}
        }
        advanceUntilIdle()
        val dispatchItem = dispatchVm.uiState.value.orders.single()
        assertEquals(order.customerNameSnapshot, dispatchItem.customerName)
        assertEquals(order.customerPhoneSnapshot, dispatchItem.customerPhone)

        assertTrue(container.orderRepository.startDelivery(container.pharmacyId, order.id, pharmacistId, courier.id) is Outcome.Success)

        // Sign in as courier via email OTP and verify inbox & delivery screens use Order snapshots
        assertTrue(container.authRepository.verifyEmailCode(DemoSeed.DEMO_COURIER_EMAIL, "123456") is Outcome.Success)
        advanceUntilIdle()

        val inboxVm = OrdersInboxViewModel(container)
        val deliveryVm = DeliveryPaymentViewModel(order.id, container)
        val jobs = listOf(
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { inboxVm.uiState.collect {} },
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { deliveryVm.uiState.collect {} },
        )
        advanceUntilIdle()

        assertEquals(InboxTab.DELIVERY, inboxVm.uiState.value.selectedTab)
        val inboxRow = inboxVm.uiState.value.orders.single()
        assertEquals("سارة", inboxRow.customerFirstName)

        val deliveryEntry = deliveryVm.uiState.value.entries.single()
        assertEquals(order.customerNameSnapshot, deliveryEntry.customerName)
        assertEquals(order.customerPhoneSnapshot, deliveryEntry.customerPhone)

        dispatchJob.cancel()
        jobs.forEach { it.cancel() }
    }

    @Test
    fun routeCodecIncludesUnlinkedGateRoundTrip() {
        val encoded = PharmRouteCodec.encode(PharmRoute.UnlinkedGate)
        assertEquals(PharmRoute.UnlinkedGate, PharmRouteCodec.decode(encoded))
    }
}
