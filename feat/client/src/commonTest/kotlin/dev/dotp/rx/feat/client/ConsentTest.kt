package dev.dotp.rx.feat.client

import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.model.ConsentType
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
}
