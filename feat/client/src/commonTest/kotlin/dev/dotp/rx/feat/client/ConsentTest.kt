package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.data.CustomerRepository
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.core.model.Customer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ConsentTest {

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
    fun phoneValidationAndFixedOtpCheck() = runTest(testDispatcher) {
        assertEquals("+201000000099", PhoneValidator.normalizeEgyptianMobile("0100 000-0099"))
        assertNull(PhoneValidator.normalizeEgyptianMobile("02012345678"))

        val container = FakeClientContainer(enableDebugSimulator = false)
        val signInVm = SignInViewModel(container)
        val events = mutableListOf<SignInEvent>()
        val eventJob = backgroundScope.launch { signInVm.events.collect { events += it } }

        signInVm.onPhoneChanged("01000000099")
        signInVm.requestOtp()
        advanceUntilIdle()
        assertTrue(signInVm.uiState.value.otpSent)

        // Wrong OTP rejected even though Fake AuthRepository allows any non-blank string.
        signInVm.onOtpChanged("999999")
        signInVm.verifyOtp()
        advanceUntilIdle()
        assertEquals(SignInError.INVALID_OTP, signInVm.uiState.value.error)
        assertTrue(events.isEmpty())

        // Fixed OTP "123456" succeeds and routes to Consent when no consents granted yet.
        signInVm.onOtpChanged("123456")
        signInVm.verifyOtp()
        advanceUntilIdle()
        assertEquals(SignInEvent.NavigateToConsent, events.single())

        eventJob.cancel()
    }

    @Test
    fun consentRecordsAllThreeTypesWithSha256AndLocale() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value
        assertNotNull(customer)

        val vm = ConsentViewModel(container)
        val events = mutableListOf<ConsentEvent>()
        val eventJob = backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.events.collect { events += it }
        }

        val texts = mapOf(
            ConsentType.TERMS to "TEMPLATE - NOT LEGAL ADVICE terms text",
            ConsentType.PRIVACY to "TEMPLATE - NOT LEGAL ADVICE privacy text",
            ConsentType.HEALTH_DATA to "TEMPLATE - NOT LEGAL ADVICE health text",
        )

        vm.setAccepted(ConsentType.TERMS, true)
        vm.setAccepted(ConsentType.PRIVACY, true)
        assertFalse(vm.uiState.value.allAccepted)

        vm.submitConsents("ar-EG", texts)
        assertEquals(ConsentError.MUST_ACCEPT_ALL, vm.uiState.value.error)

        vm.setAccepted(ConsentType.HEALTH_DATA, true)
        assertTrue(vm.uiState.value.allAccepted)

        vm.submitConsents("ar-EG", texts)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSubmitting)
        assertNull(vm.uiState.value.error, "Unexpected consent error: ${vm.uiState.value.error} / ${vm.uiState.value.errorDetail}")
        val stored = container.consentRepository
            .observeConsentsForCustomer(container.pharmacyId, customer.id)
            .first()
        assertEquals(3, stored.size)
        assertTrue(stored.all { it.granted && it.locale == "ar" && it.policyVersion == "0.1-template" })
        assertTrue(stored.all { it.textHash.length == 64 && it.textHash.all { c -> c in '0'..'9' || c in 'a'..'f' } })
        assertEquals(ConsentEvent.ConsentRecorded, events.single())

        eventJob.cancel()
    }

    @Test
    fun routeCodecRoundTrip() {
        val routes = listOf(
            ClientRoute.SignIn,
            ClientRoute.Consent,
            ClientRoute.Home,
            ClientRoute.Search("بانادول 500"),
            ClientRoute.ProductDetails("prod-123"),
            ClientRoute.Cart(focusRxUpload = true),
            ClientRoute.Orders,
            ClientRoute.OrderTracking("ord-456"),
            ClientRoute.Account,
            ClientRoute.Addresses,
        )
        for (route in routes) {
            val encoded = ClientRouteCodec.encode(route)
            val decoded = ClientRouteCodec.decode(encoded)
            assertEquals(route, decoded)
        }
    }

    @Test
    fun restoreSessionWithExistingCustomerAndConsentsYieldsHomeRoute() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(container.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()

        val customer = container.activeCustomer.value
        assertNotNull(customer)
        assertTrue(customer.phone.isNotBlank())

        val texts = mapOf(
            ConsentType.TERMS to "terms",
            ConsentType.PRIVACY to "privacy",
            ConsentType.HEALTH_DATA to "health",
        )
        val consentVm = ConsentViewModel(container)
        consentVm.setAccepted(ConsentType.TERMS, true)
        consentVm.setAccepted(ConsentType.PRIVACY, true)
        consentVm.setAccepted(ConsentType.HEALTH_DATA, true)
        consentVm.submitConsents("ar-EG", texts)
        advanceUntilIdle()

        // Clear activeCustomer to simulate fresh app start / restored session
        container.setActiveCustomer(null)
        assertNull(container.activeCustomer.value)

        // Resolve restored initial route
        val initialResult = resolveRestoredClientRouteResult(container)
        assertEquals(RestoredRouteResult.Ready(ClientRoute.Home), initialResult)
        assertNotNull(container.activeCustomer.value)
        assertEquals(customer.id, container.activeCustomer.value?.id)
    }

    @Test
    fun restoredSessionWithExistingCustomerAndAllConsentsRoutesHomeEvenIfObserveCustomersEmitsEmptyFirst() = runTest(testDispatcher) {
        val delegate = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(delegate.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()
        val customer = assertNotNull(delegate.activeCustomer.value)

        // Grant all 3 consents
        val now = delegate.timeProvider.now()
        for (type in ConsentType.entries) {
            assertIs<Outcome.Success<Consent>>(
                delegate.consentRepository.recordConsent(
                    delegate.pharmacyId,
                    Consent(
                        id = delegate.generateId(),
                        pharmacyId = delegate.pharmacyId,
                        customerId = customer.id,
                        consentType = type,
                        policyVersion = "0.1-template",
                        textHash = "a".repeat(64),
                        locale = "en",
                        granted = true,
                        grantedAt = now,
                        createdAt = now,
                        updatedAt = now,
                    ),
                ),
            )
        }

        delegate.setActiveCustomer(null)
        val staleContainer = object : ClientContainer by delegate {
            override val customerRepository: CustomerRepository = object : CustomerRepository by delegate.customerRepository {
                override fun observeCustomers(pharmacyId: String): Flow<List<Customer>> = flow {
                    emit(emptyList())
                }
            }
        }

        val result = resolveRestoredClientRouteResult(staleContainer)
        assertEquals(RestoredRouteResult.Ready(ClientRoute.Home), result)
        assertEquals(customer.id, delegate.activeCustomer.value?.id)

        // If loadCustomerForSession fails on backend/network, route gate returns Failed, never Onboarding.
        val failingContainer = object : ClientContainer by staleContainer {
            override suspend fun loadCustomerForSession(): Outcome<Customer?> =
                Outcome.Failure(AppError.Network("Offline"))
        }
        val failureResult = resolveRestoredClientRouteResult(failingContainer)
        assertIs<RestoredRouteResult.Failed>(failureResult)
    }

    @Test
    fun restoredSessionWithExistingCustomerAndMissingConsentsRoutesConsentEvenIfObserveCustomersEmitsEmptyFirst() = runTest(testDispatcher) {
        val delegate = FakeClientContainer(enableDebugSimulator = false)
        assertTrue(delegate.authRepository.verifyOtp("+201000000099", "123456") is Outcome.Success)
        advanceUntilIdle()
        val customer = assertNotNull(delegate.activeCustomer.value)

        delegate.setActiveCustomer(null)
        val staleContainer = object : ClientContainer by delegate {
            override val customerRepository: CustomerRepository = object : CustomerRepository by delegate.customerRepository {
                override fun observeCustomers(pharmacyId: String): Flow<List<Customer>> = flow {
                    emit(emptyList())
                }
            }
        }

        val result = resolveRestoredClientRouteResult(staleContainer)
        assertEquals(RestoredRouteResult.Ready(ClientRoute.Consent), result)
        assertEquals(customer.id, delegate.activeCustomer.value?.id)
    }

    @Test
    fun consentCompletionNavigatesToHomeWithNoOnboardingInBetween() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        val signInVm = SignInViewModel(container)
        val signInEvents = mutableListOf<SignInEvent>()
        val signInJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            signInVm.events.collect { signInEvents += it }
        }
        signInVm.onEmailChanged("new_user@example.com")
        signInVm.sendEmailCode()
        advanceUntilIdle()
        signInVm.onEmailOtpChanged("123456")
        signInVm.verifyEmailCode()
        advanceUntilIdle()
        assertEquals(SignInEvent.NavigateToOnboarding, signInEvents.single())

        // User is directed to onboarding once
        val onboardingVm = CustomerOnboardingViewModel(container)
        val onboardingEvents = mutableListOf<CustomerOnboardingEvent>()
        val onboardingJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            onboardingVm.events.collect { onboardingEvents += it }
        }

        onboardingVm.onFullNameChanged("Amira Sayed")
        onboardingVm.onPhoneChanged("01099887766")
        onboardingVm.saveProfile()
        advanceUntilIdle()

        // activeCustomer is set synchronously before emitting navigation event, and only 1 onboarding event occurs
        assertEquals(CustomerOnboardingEvent.NavigateToConsent, onboardingEvents.single())
        val customer = container.activeCustomer.value
        assertNotNull(customer)
        assertEquals("+201099887766", customer.phone)

        // Now user accepts consents (even if activeCustomer was cleared prior to consent submit, it resolves via loadCustomerForSession)
        val consentVm = ConsentViewModel(container)
        val consentEvents = mutableListOf<ConsentEvent>()
        val consentJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            consentVm.events.collect { consentEvents += it }
        }

        consentVm.setAccepted(ConsentType.TERMS, true)
        consentVm.setAccepted(ConsentType.PRIVACY, true)
        consentVm.setAccepted(ConsentType.HEALTH_DATA, true)
        val texts = mapOf(
            ConsentType.TERMS to "terms",
            ConsentType.PRIVACY to "privacy",
            ConsentType.HEALTH_DATA to "health",
        )
        consentVm.submitConsents("ar-EG", texts)
        advanceUntilIdle()

        assertEquals(ConsentEvent.ConsentRecorded, consentEvents.single())
        assertNotNull(container.activeCustomer.value)

        // Verify that once customer + consents exist, Onboarding is NEVER shown again
        val routeAfterConsent = resolveRestoredClientRouteResult(container)
        assertEquals(RestoredRouteResult.Ready(ClientRoute.Home), routeAfterConsent)

        // Subsequent sign-in with same email goes directly to Home (not Onboarding)
        val signInEventsAfter = mutableListOf<SignInEvent>()
        val signInVm2 = SignInViewModel(container)
        val signInJob2 = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            signInVm2.events.collect { signInEventsAfter += it }
        }
        signInVm2.onEmailChanged("new_user@example.com")
        signInVm2.sendEmailCode()
        advanceUntilIdle()
        signInVm2.onEmailOtpChanged("123456")
        signInVm2.verifyEmailCode()
        advanceUntilIdle()
        assertEquals(SignInEvent.NavigateToHome, signInEventsAfter.single())

        val subsequentOnboardingVm = CustomerOnboardingViewModel(container)
        val subsequentEvents = mutableListOf<CustomerOnboardingEvent>()
        val subJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            subsequentOnboardingVm.events.collect { subsequentEvents += it }
        }
        advanceUntilIdle()
        assertEquals(CustomerOnboardingEvent.NavigateToHome, subsequentEvents.single())

        signInJob.cancel()
        signInJob2.cancel()
        onboardingJob.cancel()
        consentJob.cancel()
        subJob.cancel()
    }

    @Test
    fun supabaseModeFirstTimeCustomerHasZeroAddressesAfterOnboardingAndBlocksOrderWithoutAddress() = runTest(testDispatcher) {
        val delegate = FakeClientContainer(enableDebugSimulator = false)
        // Simulate SUPABASE mode ensureCustomerForSession behavior: creates customer via claimOrCreateCustomerProfile with ZERO addresses.
        val supabaseContainer = object : ClientContainer by delegate {
            override val backendMode: BackendMode = BackendMode.SUPABASE
            override suspend fun ensureCustomerForSession(normalizedPhone: String, fullName: String?): Outcome<Customer> {
                val res = delegate.authRepository.claimOrCreateCustomerProfile(
                    pharmacyId = delegate.pharmacyId,
                    fullName = fullName?.trim()?.takeIf { it.isNotEmpty() } ?: normalizedPhone,
                    phone = normalizedPhone,
                )
                if (res is Outcome.Success) {
                    delegate.setActiveCustomer(res.value)
                }
                return res
            }
        }

        // Sign in new user and complete onboarding + consent
        assertIs<Outcome.Success<Unit>>(supabaseContainer.authRepository.sendEmailCode("firsttime@example.com"))
        assertIs<Outcome.Success<*>>(supabaseContainer.authRepository.verifyEmailCode("firsttime@example.com", "123456"))

        val onboardingVm = CustomerOnboardingViewModel(supabaseContainer)
        onboardingVm.onFullNameChanged("Laila Mahmoud")
        onboardingVm.onPhoneChanged("01055443322")
        onboardingVm.saveProfile()
        advanceUntilIdle()

        val customer = assertNotNull(supabaseContainer.activeCustomer.value)
        val addressesAfterOnboarding = supabaseContainer.addressRepository
            .observeAddressesForCustomer(supabaseContainer.pharmacyId, customer.id)
            .first()
        assertTrue(addressesAfterOnboarding.isEmpty(), "First-time SUPABASE customer must start with 0 addresses")

        // Add product to cart and verify order submission is blocked with CartValidationError.ADDRESS_REQUIRED
        val cartVm = CartViewModel(supabaseContainer)
        val cartEvents = mutableListOf<CartEvent>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            launch { cartVm.uiState.collect {} }
            launch { cartVm.events.collect { cartEvents += it } }
        }
        advanceUntilIdle()

        val panadol = supabaseContainer.catalogRepository
            .observeProducts(supabaseContainer.pharmacyId)
            .first()
            .first { !it.requiresPrescription }
        val unit = supabaseContainer.catalogRepository
            .observeProductUnits(supabaseContainer.pharmacyId, panadol.id)
            .first()
            .first { it.isSellable }
        supabaseContainer.cartStore.addItem(panadol, unit, delta = 1)
        advanceUntilIdle()

        assertTrue(cartVm.uiState.value.addresses.isEmpty())
        assertNull(cartVm.uiState.value.selectedAddress)
        assertFalse(cartVm.uiState.value.canSubmitOrder)

        cartVm.submitOrder()
        advanceUntilIdle()

        assertEquals(CartValidationError.ADDRESS_REQUIRED, cartVm.uiState.value.cartValidationError)
        assertTrue(cartEvents.isEmpty())
        val ordersCreated = supabaseContainer.orderRepository
            .observeOrdersForCustomer(supabaseContainer.pharmacyId, customer.id)
            .first()
        assertTrue(ordersCreated.isEmpty())

        collectJob.cancel()
    }
}
