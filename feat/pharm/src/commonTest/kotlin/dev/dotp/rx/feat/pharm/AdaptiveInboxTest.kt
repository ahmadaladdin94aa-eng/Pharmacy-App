package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.design.WindowSizeClass
import dev.dotp.rx.core.model.PaymentMethod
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AdaptiveInboxTest {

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
    fun windowSizeClassBoundariesAndOrderNavigationBehavior() {
        assertEquals(WindowSizeClass.COMPACT, WindowSizeClass.compute(599))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(600))
        assertEquals(WindowSizeClass.MEDIUM, WindowSizeClass.compute(839))
        assertEquals(WindowSizeClass.EXPANDED, WindowSizeClass.compute(840))

        // COMPACT and MEDIUM push detail route; EXPANDED stays inline in two-pane
        assertTrue(shouldPushDetailRouteOnSelect(WindowSizeClass.COMPACT))
        assertTrue(shouldPushDetailRouteOnSelect(WindowSizeClass.MEDIUM))
        assertFalse(shouldPushDetailRouteOnSelect(WindowSizeClass.EXPANDED))
    }

    @Test
    fun selectedOrderIdSurvivesSizeClassChangeAndStaysInViewModelState() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val order = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value
        val vm = OrdersInboxViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        assertNull(vm.uiState.value.selectedOrderId)
        vm.selectOrder(order.id)
        advanceUntilIdle()

        // Selected order survives across size-class switches (simulated by querying navigation policy at each width)
        assertEquals(order.id, vm.uiState.value.selectedOrderId)
        val compactClass = WindowSizeClass.compute(412)
        val expandedClass = WindowSizeClass.compute(1200)
        assertTrue(shouldPushDetailRouteOnSelect(compactClass))
        assertFalse(shouldPushDetailRouteOnSelect(expandedClass))
        assertEquals(order.id, vm.uiState.value.selectedOrderId)

        // Switching to a detail route on COMPACT yields the right destination
        assertEquals(PharmRoute.OrderReview(order.id), detailRouteForOrder(order))

        job.cancel()
    }

    @Test
    fun courierRoleRemainsScopedAndSelectedOrderCanBeCleared() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        val pharmacistId = container.currentSession.value!!.userId
        val courierId = container.courierRepository.observeCouriers(container.pharmacyId).first().first().id

        val assignedOrder = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value
        val unassignedOrder = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value

        assertTrue(container.orderRepository.startReview(container.pharmacyId, assignedOrder.id, pharmacistId) is Outcome.Success)
        val items = container.orderRepository.observeOrderItems(container.pharmacyId, assignedOrder.id).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, assignedOrder.id, pharmacistId, items, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(assignedOrder.id) is Outcome.Success)
        assertTrue(container.orderRepository.startDelivery(container.pharmacyId, assignedOrder.id, pharmacistId, courierId) is Outcome.Success)

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_COURIER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val vm = OrdersInboxViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.uiState.collect {}
        }
        vm.selectTab(InboxTab.DELIVERY)
        advanceUntilIdle()

        assertEquals(listOf(assignedOrder.id), vm.uiState.value.orders.map { it.order.id })
        assertFalse(vm.uiState.value.orders.any { it.order.id == unassignedOrder.id })

        vm.selectOrder(assignedOrder.id)
        advanceUntilIdle()
        assertEquals(assignedOrder.id, vm.uiState.value.selectedOrderId)
        assertEquals(PharmRoute.DeliveryPayment(assignedOrder.id), detailRouteForOrder(vm.uiState.value.orders.first().order))

        vm.selectOrder(null)
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedOrderId)

        job.cancel()
    }
}
