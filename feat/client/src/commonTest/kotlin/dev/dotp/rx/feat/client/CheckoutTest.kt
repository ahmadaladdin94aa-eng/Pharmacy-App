package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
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
class CheckoutTest {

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
    fun rxOrderRequiresPrescriptionAttachmentBeforeSubmit() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val vm = CartViewModel(container)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        val events = mutableListOf<CartEvent>()
        val eventJob = backgroundScope.launch { vm.events.collect { events += it } }
        advanceUntilIdle()

        val products = container.catalogRepository.observeProducts(container.pharmacyId).first()
        val augmentin = products.first { it.requiresPrescription && it.nameEn.contains("Augmentin") }
        val unit = container.catalogRepository.observeProductUnits(container.pharmacyId, augmentin.id).first().first()

        container.cartStore.addItem(augmentin, unit, delta = 1)
        vm.selectPaymentMethod(PaymentMethod.INSTAPAY)
        vm.onNoteChanged("Need urgent delivery")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasRxItems)
        assertTrue(vm.uiState.value.rxAttachmentMissing)
        assertFalse(vm.uiState.value.canSubmitOrder)

        vm.attachPrescription()
        advanceUntilIdle()

        assertNotNull(vm.uiState.value.attachment)
        assertFalse(vm.uiState.value.rxAttachmentMissing)
        assertTrue(vm.uiState.value.canSubmitOrder)

        vm.submitOrder()
        advanceUntilIdle()

        val submitted = events.filterIsInstance<CartEvent.OrderSubmitted>().single()
        val createdOrder = container.orderRepository.observeOrder(container.pharmacyId, submitted.orderId).first()
        assertNotNull(createdOrder)
        assertEquals(OrderStatus.SENT, createdOrder.status)
        assertTrue(createdOrder.hasPrescription)
        assertEquals(PaymentMethod.INSTAPAY, createdOrder.paymentMethod)

        val prescriptions = container.prescriptionRepository
            .observePrescriptionsForOrder(container.pharmacyId, createdOrder.id)
            .first()
        assertEquals(1, prescriptions.size)
        assertTrue(container.cartStore.state.value.items.isEmpty())

        collectJob.cancel()
        eventJob.cancel()
    }
}
