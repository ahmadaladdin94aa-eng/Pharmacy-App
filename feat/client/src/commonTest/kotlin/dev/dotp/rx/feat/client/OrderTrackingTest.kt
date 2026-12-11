package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OrderTrackingTest {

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
    fun quoteConfirmationPaymentAndCancelRules() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = true)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value!!
        val products = container.catalogRepository.observeProducts(container.pharmacyId).first().take(2)
        val now = container.timeProvider.now()
        val orderId = container.generateId()

        val items = products.map { p ->
            val u = container.catalogRepository.observeProductUnits(container.pharmacyId, p.id).first().first()
            OrderItem(
                id = container.generateId(),
                pharmacyId = container.pharmacyId,
                orderId = orderId,
                productId = p.id,
                productUnitId = u.id,
                requestedQty = 1,
                nameAr = p.nameAr,
                nameEn = p.nameEn,
                unitPricePiastres = u.pricePiastres,
                createdAt = now,
                updatedAt = now,
            )
        }
        val order = Order(
            id = orderId,
            pharmacyId = container.pharmacyId,
            customerId = customer.id,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.INSTAPAY,
            addressLabelSnapshot = "المنزل",
            addressStreetSnapshot = "22 شارع 77",
            deliveryFeePiastres = 1500L,
            subtotalPiastres = items.sumOf { it.unitPricePiastres },
            totalPiastres = items.sumOf { it.unitPricePiastres } + 1500L,
            createdAt = now,
            updatedAt = now,
        )
        assertTrue(container.orderRepository.createOrder(container.pharmacyId, order, items, customer.id).let { it is Outcome.Success })

        val sim = container.debugSimulatorActions!!
        assertTrue(sim.startReview(orderId) is Outcome.Success)
        assertTrue(sim.proposeQuote(orderId) is Outcome.Success)

        val vm = OrderTrackingViewModel(orderId, container)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(OrderStatus.AWAITING_CUSTOMER, vm.uiState.value.effectiveStatus)
        val altItem = vm.uiState.value.items.first { it.availability == ItemAvailability.ALTERNATIVE_PROPOSED }
        vm.setAlternativeDecision(altItem.id, CustomerDecision.ACCEPTED)
        vm.confirmQuote()
        advanceUntilIdle()

        assertEquals(OrderStatus.PREPARING, vm.uiState.value.effectiveStatus)
        assertFalse(vm.uiState.value.canCancel)

        // Direct customer cancel after PREPARING is denied by state machine.
        vm.cancelOrder("Changed mind")
        advanceUntilIdle()
        assertEquals(OrderStatus.PREPARING, vm.uiState.value.effectiveStatus)
        assertNotNull(vm.uiState.value.actionError)

        // Customer can submit InstaPay proof.
        vm.onInstaPayRefChanged("IPN-778899")
        vm.submitInstaPayPayment()
        advanceUntilIdle()
        assertEquals(PaymentStatus.SUBMITTED, vm.uiState.value.effectivePaymentStatus)

        collectJob.cancel()
    }

    @Test
    fun simulatorClockAdvanceTriggersServerExpiry() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = true)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value!!
        val p = container.catalogRepository.observeProducts(container.pharmacyId).first().first()
        val u = container.catalogRepository.observeProductUnits(container.pharmacyId, p.id).first().first()
        val now = container.timeProvider.now()
        val orderId = container.generateId()
        val order = Order(
            id = orderId,
            pharmacyId = container.pharmacyId,
            customerId = customer.id,
            status = OrderStatus.SENT,
            paymentStatus = PaymentStatus.PENDING,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            addressLabelSnapshot = "المنزل",
            addressStreetSnapshot = "22 شارع 77",
            deliveryFeePiastres = 1500L,
            subtotalPiastres = u.pricePiastres,
            totalPiastres = u.pricePiastres + 1500L,
            createdAt = now,
            updatedAt = now,
        )
        val item = OrderItem(
            id = container.generateId(),
            pharmacyId = container.pharmacyId,
            orderId = orderId,
            productId = p.id,
            productUnitId = u.id,
            requestedQty = 1,
            nameAr = p.nameAr,
            nameEn = p.nameEn,
            unitPricePiastres = u.pricePiastres,
            createdAt = now,
            updatedAt = now,
        )
        container.orderRepository.createOrder(container.pharmacyId, order, listOf(item), customer.id)

        val sim = container.debugSimulatorActions!!
        val expired = sim.advanceTimeAndRunExpiry(minutes = 35)
        assertEquals(1, expired.size)
        assertEquals(OrderStatus.EXPIRED, expired.first().status)
    }
}
