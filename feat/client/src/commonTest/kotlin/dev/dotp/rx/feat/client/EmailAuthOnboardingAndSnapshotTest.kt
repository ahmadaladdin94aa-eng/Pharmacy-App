package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.ConsentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EmailAuthOnboardingAndSnapshotTest {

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
    fun emailOtpSignInEnforcesCooldownAndRejectsWrongCode() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        val signInVm = SignInViewModel(container)
        val events = mutableListOf<SignInEvent>()
        val eventJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            signInVm.events.collect { events += it }
        }

        // Invalid email format rejected locally
        signInVm.onEmailChanged("not-an-email")
        signInVm.sendEmailCode()
        assertEquals(SignInError.INVALID_EMAIL, signInVm.uiState.value.error)

        // Demo email starts 60-second resend cooldown
        signInVm.fillDemoEmail()
        signInVm.sendEmailCode()
        runCurrent()

        assertTrue(signInVm.uiState.value.emailOtpSent)
        assertEquals(AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS, signInVm.uiState.value.emailResendCooldownSeconds)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS - 1, signInVm.uiState.value.emailResendCooldownSeconds)

        // Short code rejected locally
        signInVm.onEmailOtpChanged("123")
        signInVm.verifyEmailCode()
        assertEquals(SignInError.INVALID_EMAIL_CODE, signInVm.uiState.value.error)

        // Wrong 6-digit code fails on auth repository without navigating
        signInVm.onEmailOtpChanged("999999")
        signInVm.verifyEmailCode()
        runCurrent()
        assertEquals(SignInError.BACKEND_ERROR, signInVm.uiState.value.error)
        assertTrue(signInVm.uiState.value.appError is AppError.Validation)
        assertTrue(events.isEmpty())

        // Seed all required consents so seeded demo customer navigates directly to Home
        val now = container.timeProvider.now()
        val demoCustomer = container.dataModule.demoBundle!!.customer
        for (type in ConsentType.entries) {
            container.consentRepository.recordConsent(
                container.pharmacyId,
                Consent(
                    id = container.generateId(),
                    pharmacyId = container.pharmacyId,
                    customerId = demoCustomer.id,
                    consentType = type,
                    policyVersion = "0.1-template",
                    textHash = "a".repeat(64),
                    locale = "en",
                    granted = true,
                    grantedAt = now,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }

        // Correct 6-digit code signs in demo customer and routes to Home
        signInVm.onEmailOtpChanged("123456")
        signInVm.verifyEmailCode()
        advanceUntilIdle()
        assertNull(signInVm.uiState.value.error)
        assertEquals(DemoSeed.DEMO_CUSTOMER_EMAIL, container.currentSession.value?.email)
        assertEquals(SignInEvent.NavigateToHome, events.single())

        eventJob.cancel()
    }

    @Test
    fun newEmailRoutesToOnboardingAndCreatesCustomerAndDefaultAddress() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        val signInVm = SignInViewModel(container)
        val signInEvents = mutableListOf<SignInEvent>()
        val signInJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            signInVm.events.collect { signInEvents += it }
        }

        signInVm.onEmailChanged("newbuyer@example.com")
        signInVm.sendEmailCode()
        runCurrent()
        signInVm.onEmailOtpChanged("123456")
        signInVm.verifyEmailCode()
        advanceUntilIdle()

        assertNotNull(container.currentSession.value)
        assertNull(container.activeCustomer.value)
        assertEquals(SignInEvent.NavigateToOnboarding, signInEvents.single())

        val onboardingVm = CustomerOnboardingViewModel(container)
        val onboardingEvents = mutableListOf<CustomerOnboardingEvent>()
        val onboardingJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            onboardingVm.events.collect { onboardingEvents += it }
        }

        // Blank name validation
        onboardingVm.onPhoneChanged("01012345678")
        onboardingVm.saveProfile()
        assertEquals(CustomerOnboardingError.NAME_REQUIRED, onboardingVm.uiState.value.error)

        // Invalid phone validation
        onboardingVm.onFullNameChanged("Nadia Hassan")
        onboardingVm.onPhoneChanged("021234567")
        onboardingVm.saveProfile()
        assertEquals(CustomerOnboardingError.INVALID_PHONE, onboardingVm.uiState.value.error)

        // Valid name + mobile creates customer & default address and moves to Consent
        onboardingVm.onPhoneChanged("01012345678")
        onboardingVm.saveProfile()
        advanceUntilIdle()

        val createdCustomer = container.activeCustomer.value
        assertNotNull(createdCustomer)
        assertEquals("Nadia Hassan", createdCustomer.fullName)
        assertEquals("+201012345678", createdCustomer.phone)
        val addresses = container.addressRepository
            .observeAddressesForCustomer(container.pharmacyId, createdCustomer.id)
            .first()
        assertEquals(1, addresses.size)
        assertEquals(CustomerOnboardingEvent.NavigateToConsent, onboardingEvents.single())

        signInJob.cancel()
        onboardingJob.cancel()
    }

    @Test
    fun submitOrderPopulatesCustomerNameAndPhoneSnapshots() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.sendEmailCode(DemoSeed.DEMO_CUSTOMER_EMAIL) is Outcome.Success)
        assertTrue(container.authRepository.verifyEmailCode(DemoSeed.DEMO_CUSTOMER_EMAIL, "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value!!
        val vm = CartViewModel(container)
        val events = mutableListOf<CartEvent>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            launch { vm.uiState.collect {} }
            launch { vm.events.collect { events += it } }
        }
        advanceUntilIdle()

        val panadol = container.catalogRepository
            .observeProducts(container.pharmacyId)
            .first()
            .first { !it.requiresPrescription && it.nameEn.contains("Panadol Extra") }
        val boxUnit = container.catalogRepository
            .observeProductUnits(container.pharmacyId, panadol.id)
            .first()
            .first { it.unitType.code == "box" }

        container.cartStore.addItem(panadol, boxUnit, delta = 1)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canSubmitOrder)

        vm.submitOrder()
        advanceUntilIdle()

        val submitted = events.single() as CartEvent.OrderSubmitted
        val savedOrder = container.orderRepository.observeOrder(container.pharmacyId, submitted.orderId).first()
        assertNotNull(savedOrder)
        assertEquals(customer.fullName, savedOrder.customerNameSnapshot)
        assertEquals(customer.phone, savedOrder.customerPhoneSnapshot)

        collectJob.cancel()
    }

    @Test
    fun routeCodecIncludesOnboardingRoundTrip() {
        val encoded = ClientRouteCodec.encode(ClientRoute.Onboarding)
        assertEquals(ClientRoute.Onboarding, ClientRouteCodec.decode(encoded))
    }
}
