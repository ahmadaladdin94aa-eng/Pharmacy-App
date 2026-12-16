package dev.dotp.rx.feat.admin

import dev.dotp.rx.core.data.AuthConstants
import dev.dotp.rx.core.data.DemoSeed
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AdminEmailAuthAndSnapshotTest {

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
    fun emailOtpRejectsNonAdminStaffAccountAndSignsOut() = runTest(testDispatcher) {
        val container = FakeAdminContainer(seedSampleOrders = false)
        val vm = AdminSignInViewModel(container)
        val events = mutableListOf<AdminSignInEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.events.collect { events += it }
        }

        vm.onEmailChanged(DemoSeed.DEMO_OWNER_EMAIL)
        vm.sendEmailCode()
        runCurrent()
        assertTrue(vm.uiState.value.emailOtpSent)
        assertEquals(AuthConstants.EMAIL_RESEND_COOLDOWN_SECONDS, vm.uiState.value.emailResendCooldownSeconds)

        vm.onEmailOtpChanged("123456")
        vm.verifyEmailCode()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isNonAdminRejected)
        assertNull(container.currentSession.value)
        assertTrue(events.isEmpty())

        job.cancel()
    }

    @Test
    fun emailOtpAcceptsPlatformAdminEmailAndEmitsSignedIn() = runTest(testDispatcher) {
        val container = FakeAdminContainer(seedSampleOrders = false)
        val vm = AdminSignInViewModel(container)
        val events = mutableListOf<AdminSignInEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.events.collect { events += it }
        }

        vm.fillDemoAdminEmail()
        vm.sendEmailCode()
        runCurrent()
        vm.onEmailOtpChanged("123456")
        vm.verifyEmailCode()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isNonAdminRejected)
        assertTrue(container.currentSession.value?.isPlatformAdmin == true)
        assertEquals(DemoSeed.PLATFORM_ADMIN_EMAIL, container.currentSession.value?.email)
        assertEquals(AdminSignInEvent.SignedIn, events.single())

        job.cancel()
    }

    @Test
    fun seededSampleOrdersPopulateCustomerSnapshots() = runTest(testDispatcher) {
        val container = FakeAdminContainer(seedSampleOrders = true)
        val demo = container.dataModule.demoBundle!!
        val orders = container.orderRepository.observeOrdersForPharmacy(demo.pharmacy.id).first()

        assertEquals(1, orders.size)
        val order = orders.single()
        assertEquals(demo.customer.fullName, order.customerNameSnapshot)
        assertEquals(demo.customer.phone, order.customerPhoneSnapshot)
    }
}
