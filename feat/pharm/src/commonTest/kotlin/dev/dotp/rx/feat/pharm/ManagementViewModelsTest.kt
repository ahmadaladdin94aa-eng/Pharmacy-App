package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.SubscriptionStatus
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
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

@OptIn(ExperimentalCoroutinesApi::class)
class ManagementViewModelsTest {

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
    fun managementRouteCodecRoundTrip() {
        val routes = listOf(
            PharmRoute.ManageZones,
            PharmRoute.ManageCouriers,
            PharmRoute.ManageStaff,
            PharmRoute.ManageSettings,
            PharmRoute.Customers,
            PharmRoute.CustomerDetail("cust-42"),
            PharmRoute.AuditLog,
            PharmRoute.Reports,
            PharmRoute.ExportData,
        )
        for (route in routes) {
            assertEquals(route, PharmRouteCodec.decode(PharmRouteCodec.encode(route)))
        }
    }

    @Test
    fun zonesAndCouriersCrudWorksWithOptionalStaffLink() = runTest(testDispatcher) {
        val container = FakePharmContainer()
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val zonesVm = DeliveryZonesViewModel(container)
        val zonesJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { zonesVm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(zonesVm.uiState.value.canManage)
        val initialZones = zonesVm.uiState.value.zones.size
        zonesVm.startAdd()
        zonesVm.updateEditor {
            it.copy(
                nameAr = "الزمالك",
                nameEn = "Zamalek",
                feeEgp = "25.50",
                minOrderEgp = "0.00",
                etaMinutes = "40",
            )
        }
        zonesVm.save()
        advanceUntilIdle()
        assertEquals(initialZones + 1, zonesVm.uiState.value.zones.size)
        val addedZone = zonesVm.uiState.value.zones.first { it.nameEn == "Zamalek" }
        assertEquals(2550L, addedZone.feePiastres)
        assertEquals(0L, addedZone.minOrderPiastres)

        // Edit and deactivate zone
        zonesVm.startEdit(addedZone)
        zonesVm.updateEditor { it.copy(isActive = false) }
        zonesVm.save()
        advanceUntilIdle()
        assertFalse(zonesVm.uiState.value.zones.first { it.id == addedZone.id }.isActive)

        // Couriers CRUD + optional staff link
        val couriersVm = CouriersViewModel(container)
        val couriersJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { couriersVm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(couriersVm.uiState.value.canManage)
        val courierStaff = couriersVm.uiState.value.staffCandidates.first { it.role == StaffRole.COURIER }

        couriersVm.startAdd()
        couriersVm.updateEditor {
            it.copy(
                fullName = "Tarek Courier",
                phone = "01012345678",
                vehicleType = "Bicycle",
                staffUserId = courierStaff.id,
            )
        }
        couriersVm.save()
        advanceUntilIdle()
        val createdCourier = couriersVm.uiState.value.couriers.first { it.fullName == "Tarek Courier" }
        assertEquals("+201012345678", createdCourier.phone)
        assertEquals(courierStaff.id, createdCourier.staffUserId)

        zonesJob.cancel()
        couriersJob.cancel()
    }

    @Test
    fun staffManagementAndPharmacySettingsRespectOwnerRoleAndBounds() = runTest(testDispatcher) {
        val container = FakePharmContainer()
        // Pharmacist lacks MANAGE_STAFF and EDIT_PHARMACY_SETTINGS
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val staffVm = StaffManagementViewModel(container)
        val settingsVm = PharmacySettingsViewModel(container)
        val jobs = listOf(
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { staffVm.uiState.collect {} },
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { settingsVm.uiState.collect {} },
        )
        advanceUntilIdle()
        assertFalse(staffVm.uiState.value.canManage)
        assertFalse(settingsVm.uiState.value.canEdit)

        // Switch to Owner
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_OWNER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        assertTrue(staffVm.uiState.value.canManage)
        assertTrue(settingsVm.uiState.value.canEdit)

        // Owner cannot deactivate themselves or demote last owner
        val owner = staffVm.uiState.value.staff.first { it.role == StaffRole.OWNER }
        staffVm.toggleActive(owner)
        advanceUntilIdle()
        assertNotNull(staffVm.uiState.value.errorMessage)
        assertTrue(staffVm.uiState.value.staff.first { it.id == owner.id }.isActive)

        // Invite new staff and toggle active
        staffVm.startAdd()
        staffVm.updateEditor {
            it.copy(fullName = "Nadia Tech", phone = "01198765432", role = StaffRole.ASSISTANT)
        }
        staffVm.save()
        advanceUntilIdle()
        val invited = staffVm.uiState.value.staff.first { it.fullName == "Nadia Tech" }
        assertTrue(invited.isActive)
        staffVm.toggleActive(invited)
        advanceUntilIdle()
        assertFalse(staffVm.uiState.value.staff.first { it.id == invited.id }.isActive)

        // Pharmacy settings bounds check & closed toggle
        settingsVm.updateField { it.copy(answerTimeoutMinutes = "0") }
        settingsVm.save()
        advanceUntilIdle()
        assertNotNull(settingsVm.uiState.value.errorMessage)
        assertFalse(settingsVm.uiState.value.savedFeedback)

        settingsVm.updateField {
            it.copy(
                answerTimeoutMinutes = "20",
                confirmTimeoutMinutes = "45",
                acceptingOrders = false,
                closedMessageAr = "مغلق للصيانة",
                closedMessageEn = "Closed for maintenance",
            )
        }
        settingsVm.save()
        advanceUntilIdle()
        assertTrue(settingsVm.uiState.value.savedFeedback)
        val updatedPharmacy = container.activePharmacy.value!!
        assertEquals(20, updatedPharmacy.answerTimeoutMinutes)
        assertEquals(45, updatedPharmacy.customerConfirmTimeoutMinutes)
        assertFalse(updatedPharmacy.acceptingOrders)
        assertEquals("Closed for maintenance", updatedPharmacy.closedMessageEn)

        jobs.forEach { it.cancel() }
    }

    @Test
    fun customersAuditReportsAndExpiredSubscriptionExportWorkEndToEnd() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_OWNER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        val ownerId = container.currentSession.value!!.userId

        // Create and deliver one order for report stats
        val order = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value
        clock.advanceBy(1.hours)
        assertTrue(container.orderRepository.startReview(container.pharmacyId, order.id, ownerId) is Outcome.Success)
        val items = container.orderRepository.observeOrderItems(container.pharmacyId, order.id).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, order.id, ownerId, items, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(order.id) is Outcome.Success)
        val courierId = container.courierRepository.observeCouriers(container.pharmacyId).first().first().id
        assertTrue(container.orderRepository.startDelivery(container.pharmacyId, order.id, ownerId, courierId) is Outcome.Success)
        assertTrue(container.orderRepository.confirmPayment(container.pharmacyId, order.id, ownerId) is Outcome.Success)
        assertTrue(container.orderRepository.markDelivered(container.pharmacyId, order.id, ownerId) is Outcome.Success)

        // Customers search & detail audit logging
        val customersVm = CustomersViewModel(container)
        val customersJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { customersVm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(customersVm.uiState.value.customers.isNotEmpty())
        val firstCustomer = customersVm.uiState.value.customers.first()
        customersVm.onSearchQueryChanged(firstCustomer.phone.takeLast(4))
        advanceUntilIdle()
        assertEquals(listOf(firstCustomer.id), customersVm.uiState.value.customers.map { it.id })

        val detailVm = CustomerDetailViewModel(firstCustomer.id, container)
        val detailJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { detailVm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(firstCustomer.id, detailVm.uiState.value.customer?.id)

        // Reports window switching
        val reportsVm = ReportsViewModel(container)
        val reportsJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { reportsVm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(reportsVm.uiState.value.canView)
        assertTrue((reportsVm.uiState.value.summary?.deliveredOrdersCount ?: 0) >= 1)
        reportsVm.selectWindow(ReportWindow.LAST_24_HOURS)
        advanceUntilIdle()
        assertNotNull(reportsVm.uiState.value.summary)

        // Expire subscription and verify Owner ExportData still succeeds & audits
        val currentSub = container.subscription.value!!
        assertTrue(
            container.subscriptionRepository.upsertSubscription(
                container.pharmacyId,
                currentSub.copy(status = SubscriptionStatus.EXPIRED),
            ) is Outcome.Success,
        )
        val exportVm = ExportDataViewModel(container)
        val exportJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { exportVm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(exportVm.uiState.value.canExport)
        exportVm.exportOrders()
        advanceUntilIdle()
        assertTrue(exportVm.uiState.value.csvContent?.contains("order_number") == true)
        exportVm.exportProducts()
        advanceUntilIdle()
        assertTrue(exportVm.uiState.value.csvContent?.contains("name_ar") == true)

        // AuditLogViewModel sees both VIEW_CUSTOMER and EXPORT_DATA
        val auditVm = AuditLogViewModel(container)
        val auditJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { auditVm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue(auditVm.uiState.value.canView)
        assertTrue(auditVm.uiState.value.entries.any { it.action == AuditAction.VIEW_CUSTOMER && it.targetId == firstCustomer.id })
        auditVm.selectFilter(AuditAction.EXPORT_DATA)
        advanceUntilIdle()
        assertEquals(2, auditVm.uiState.value.entries.size)

        customersJob.cancel()
        detailJob.cancel()
        reportsJob.cancel()
        exportJob.cancel()
        auditJob.cancel()
    }

    @Test
    fun exportDataSaveAsWritesUtf8WithoutBomViaFilePicker() = runTest(testDispatcher) {
        val picker = dev.dotp.rx.core.common.FakeFilePicker()
        val container = FakePharmContainer(filePicker = picker)
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_OWNER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val exportVm = ExportDataViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { exportVm.uiState.collect {} }
        advanceUntilIdle()

        exportVm.exportProducts()
        advanceUntilIdle()
        val csv = exportVm.uiState.value.csvContent
        assertNotNull(csv)

        exportVm.saveCsvToFile()
        advanceUntilIdle()

        assertEquals("products.csv", exportVm.uiState.value.savedFileName)
        val saved = picker.lastSavedFile
        assertNotNull(saved)
        assertEquals("products.csv", saved.fileName)
        assertEquals("text/csv", saved.mimeType)
        assertFalse(
            saved.bytes.size >= 3 &&
                saved.bytes[0] == 0xEF.toByte() &&
                saved.bytes[1] == 0xBB.toByte() &&
                saved.bytes[2] == 0xBF.toByte(),
        )
        assertEquals(csv, saved.bytes.decodeToString())

        job.cancel()
    }
}
