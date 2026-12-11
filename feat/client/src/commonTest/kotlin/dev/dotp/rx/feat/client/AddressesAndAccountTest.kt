package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.model.ConsentType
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
class AddressesAndAccountTest {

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
    fun savedAddressesCrudValidationAndDefaultSync() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value
        assertNotNull(customer)

        val vm = AddressesViewModel(container)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.addresses.size)
        val initialDefault = vm.uiState.value.addresses.first()

        // Validation catches blank label and street
        vm.startAdd()
        vm.saveEditor()
        advanceUntilIdle()
        assertEquals(AddressValidationError.LABEL_REQUIRED, vm.uiState.value.editor?.validationError)

        vm.updateEditor { it.copy(label = "Work") }
        vm.saveEditor()
        advanceUntilIdle()
        assertEquals(AddressValidationError.STREET_REQUIRED, vm.uiState.value.editor?.validationError)

        // Valid add as new default
        val secondZone = vm.uiState.value.zones.last().id
        vm.updateEditor {
            it.copy(
                label = "Work",
                street = "100 Street 10, New Maadi",
                building = "8",
                deliveryZoneId = secondZone,
                isDefault = true,
            )
        }
        vm.saveEditor()
        advanceUntilIdle()

        assertNull(vm.uiState.value.editor)
        assertEquals(2, vm.uiState.value.addresses.size)
        val work = vm.uiState.value.addresses.first { it.label == "Work" }
        assertTrue(work.isDefault)
        assertEquals(work.id, container.activeCustomer.value?.defaultAddressId)
        assertFalse(vm.uiState.value.addresses.first { it.id == initialDefault.id }.isDefault)

        // Edit existing
        vm.startEdit(work)
        vm.updateEditor { it.copy(street = "105 Updated Street, New Maadi", isDefault = true) }
        vm.saveEditor()
        advanceUntilIdle()
        assertEquals(
            "105 Updated Street, New Maadi",
            vm.uiState.value.addresses.first { it.id == work.id }.street,
        )

        // Delete current default promotes remaining address
        vm.deleteAddress(work.id)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.addresses.size)
        assertTrue(vm.uiState.value.addresses.single().isDefault)
        assertEquals(initialDefault.id, container.activeCustomer.value?.defaultAddressId)

        collectJob.cancel()
    }

    @Test
    fun consentRevocationAppendsImmutableRowAndBlocksOrderingUntilRegranted() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value!!
        val consentVm = ConsentViewModel(container)
        ConsentType.entries.forEach { consentVm.setAccepted(it, true) }
        consentVm.submitConsents(
            "en-EG",
            mapOf(
                ConsentType.TERMS to "terms body",
                ConsentType.PRIVACY to "privacy body",
                ConsentType.HEALTH_DATA to "health body",
            ),
        )
        advanceUntilIdle()

        val prod = container.catalogRepository.observeProducts(container.pharmacyId).first().first { !it.requiresPrescription }
        val unit = container.catalogRepository.observeProductUnits(container.pharmacyId, prod.id).first().first()
        container.cartStore.addItem(prod, unit, delta = 2)

        val cartVm = CartViewModel(container)
        val accountVm = AccountViewModel(container)
        val jobs = listOf(
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { cartVm.uiState.collect {} },
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { accountVm.uiState.collect {} },
        )
        advanceUntilIdle()

        assertFalse(cartVm.uiState.value.healthDataConsentRevoked)
        assertTrue(cartVm.uiState.value.canSubmitOrder)

        // Revoke HEALTH_DATA -> new immutable row appended
        accountVm.revokeConsent(ConsentType.HEALTH_DATA, "en-EG", "health body")
        advanceUntilIdle()

        val allAfterRevoke = container.consentRepository
            .observeConsentsForCustomer(container.pharmacyId, customer.id)
            .first()
        assertEquals(4, allAfterRevoke.size)
        val latestHealth = accountVm.uiState.value.latestConsents[ConsentType.HEALTH_DATA]
        assertNotNull(latestHealth)
        assertFalse(latestHealth.granted)
        assertNotNull(latestHealth.revokedAt)

        // Cart blocks order submission
        assertTrue(cartVm.uiState.value.healthDataConsentRevoked)
        assertFalse(cartVm.uiState.value.canSubmitOrder)

        // Direct FakeServer createOrder call also rejects with Forbidden
        val now = container.timeProvider.now()
        val orderId = container.generateId()
        val directAttempt = container.orderRepository.createOrder(
            pharmacyId = container.pharmacyId,
            order = Order(
                id = orderId,
                pharmacyId = container.pharmacyId,
                customerId = customer.id,
                status = OrderStatus.SENT,
                paymentStatus = PaymentStatus.PENDING,
                paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
                deliveryAddressId = customer.defaultAddressId,
                addressLabelSnapshot = "Home",
                addressStreetSnapshot = "22 St",
                deliveryFeePiastres = 1500L,
                subtotalPiastres = unit.pricePiastres * 2,
                totalPiastres = unit.pricePiastres * 2 + 1500L,
                createdAt = now,
                updatedAt = now,
            ),
            items = listOf(
                OrderItem(
                    id = container.generateId(),
                    pharmacyId = container.pharmacyId,
                    orderId = orderId,
                    productId = prod.id,
                    productUnitId = unit.id,
                    requestedQty = 2,
                    nameAr = prod.nameAr,
                    nameEn = prod.nameEn,
                    unitPricePiastres = unit.pricePiastres,
                    availability = ItemAvailability.AVAILABLE,
                    createdAt = now,
                    updatedAt = now,
                ),
            ),
            actorId = customer.id,
        )
        assertTrue(directAttempt is Outcome.Failure && directAttempt.error is AppError.Forbidden)

        // Re-grant restores ordering
        accountVm.grantConsent(ConsentType.HEALTH_DATA, "ar-EG", "health body")
        advanceUntilIdle()
        val allAfterRegrant = container.consentRepository
            .observeConsentsForCustomer(container.pharmacyId, customer.id)
            .first()
        assertEquals(5, allAfterRegrant.size)
        assertFalse(cartVm.uiState.value.healthDataConsentRevoked)
        assertTrue(cartVm.uiState.value.canSubmitOrder)

        // Settings update works cleanly
        accountVm.setThemeMode(ThemeModePreference.DARK)
        accountVm.setFontPreference(FontPreference.JAKARTA)
        advanceUntilIdle()
        assertEquals(ThemeModePreference.DARK, accountVm.uiState.value.userSettings.themeMode)
        assertEquals(FontPreference.JAKARTA, accountVm.uiState.value.userSettings.fontPreference)

        jobs.forEach { it.cancel() }
    }
}
