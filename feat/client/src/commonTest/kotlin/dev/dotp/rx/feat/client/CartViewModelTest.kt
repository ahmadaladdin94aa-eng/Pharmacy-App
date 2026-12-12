package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.Outcome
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CartViewModelTest {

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
    fun addSwitchUnitAndMinimumOrderValidation() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val vm = CartViewModel(container)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val products = container.catalogRepository.observeProducts(container.pharmacyId).first()
        val panadol = products.first { !it.requiresPrescription && it.nameEn.contains("Panadol Extra") }
        val units = container.catalogRepository.observeProductUnits(container.pharmacyId, panadol.id).first()
        val boxUnit = units.first { it.unitType.code == "box" }
        val stripUnit = units.first { it.unitType.code == "strip" }

        // Strip is 3750 piastres; demo zone minOrderPiastres is 5000 -> below minimum order blocks send.
        container.cartStore.addItem(panadol, stripUnit, delta = 1)
        advanceUntilIdle()

        val stateLow = vm.uiState.value
        assertEquals(3750L, stateLow.subtotalPiastres)
        assertEquals(1500L, stateLow.deliveryFeePiastres)
        assertEquals(5250L, stateLow.totalPiastres)
        assertTrue(stateLow.belowMinOrder)
        assertFalse(stateLow.canSubmitOrder)

        // Switching to Box (7500 piastres) satisfies minOrderPiastres (5000).
        vm.switchUnit(stripUnit.id, boxUnit)
        advanceUntilIdle()

        val stateBox = vm.uiState.value
        assertEquals(7500L, stateBox.subtotalPiastres)
        assertEquals(9000L, stateBox.totalPiastres)
        assertFalse(stateBox.belowMinOrder)
        assertTrue(stateBox.canSubmitOrder)

        vm.updateQuantity(boxUnit.id, 2)
        advanceUntilIdle()
        assertEquals(15000L, vm.uiState.value.subtotalPiastres)
        assertEquals(16500L, vm.uiState.value.totalPiastres)

        collectJob.cancel()
    }

    @Test
    fun closedPharmacyDisablesSubmitOrder() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val vm = CartViewModel(container)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val products = container.catalogRepository.observeProducts(container.pharmacyId).first()
        val panadol = products.first { !it.requiresPrescription && it.nameEn.contains("Panadol Extra") }
        val units = container.catalogRepository.observeProductUnits(container.pharmacyId, panadol.id).first()
        val boxUnit = units.first { it.unitType.code == "box" }

        container.cartStore.addItem(panadol, boxUnit, delta = 1)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canSubmitOrder)

        // Close pharmacy
        val pharmacy = container.pharmacyRepository.observePharmacy(container.pharmacyId).first()!!
        container.pharmacyRepository.upsertPharmacy(pharmacy.copy(acceptingOrders = false))
        advanceUntilIdle()

        assertFalse(vm.uiState.value.canSubmitOrder)
        assertEquals(false, vm.uiState.value.pharmacy?.acceptingOrders)

        collectJob.cancel()
    }
}
