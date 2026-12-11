package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FakeFilePicker
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PickedFile
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.StaffRole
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
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class PharmFlowTest {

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
    fun routeCodecRoundTrip() {
        val routes = listOf(
            PharmRoute.SignIn,
            PharmRoute.Inbox,
            PharmRoute.OrderReview("order-123"),
            PharmRoute.Dispatch(null),
            PharmRoute.Dispatch("order-456"),
            PharmRoute.DeliveryPayment(null),
            PharmRoute.DeliveryPayment("order-789"),
            PharmRoute.Products,
            PharmRoute.Account,
        )
        for (route in routes) {
            assertEquals(route, PharmRouteCodec.decode(PharmRouteCodec.encode(route)))
        }
        assertNull(PharmRouteCodec.decode("unknown_route"))
    }

    @Test
    fun inboxSortsSentOldestFirstAndScopesCourierToAssignedDeliveries() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val firstOrder = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value
        clock.advanceBy(10.seconds)
        val secondOrder = (sim.createIncomingDemoOrder(PaymentMethod.INSTAPAY, false) as Outcome.Success).value
        clock.advanceBy(10.seconds)

        // Dispatch firstOrder to the seeded courier
        val pharmacistId = container.currentSession.value!!.userId
        val courierId = container.courierRepository.observeCouriers(container.pharmacyId).first().first().id
        assertTrue(container.orderRepository.startReview(container.pharmacyId, firstOrder.id, pharmacistId) is Outcome.Success)
        val firstItems = container.orderRepository.observeOrderItems(container.pharmacyId, firstOrder.id).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, firstOrder.id, pharmacistId, firstItems, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(firstOrder.id) is Outcome.Success)
        assertTrue(container.orderRepository.startDelivery(container.pharmacyId, firstOrder.id, pharmacistId, courierId) is Outcome.Success)

        // Third SENT order created later than secondOrder
        val thirdOrder = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, false) as Outcome.Success).value

        val inboxVm = OrdersInboxViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            inboxVm.uiState.collect {}
        }
        advanceUntilIdle()

        // NEW tab shows secondOrder before thirdOrder (oldest first)
        assertEquals(InboxTab.NEW, inboxVm.uiState.value.selectedTab)
        assertEquals(listOf(secondOrder.id, thirdOrder.id), inboxVm.uiState.value.orders.map { it.order.id })

        // Switch to COURIER -> sees only DELIVERY/DONE for assigned order
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_COURIER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        inboxVm.selectTab(InboxTab.NEW)
        advanceUntilIdle()
        assertEquals(emptyList(), inboxVm.uiState.value.orders)

        inboxVm.selectTab(InboxTab.DELIVERY)
        advanceUntilIdle()
        assertEquals(listOf(firstOrder.id), inboxVm.uiState.value.orders.map { it.order.id })

        // Order assigned to another courier is hidden from this courier
        val otherOrderId = container.generateId()
        val now = clock.now()
        val prod = container.catalogRepository.observeProducts(container.pharmacyId).first().first()
        val unit = container.catalogRepository.observeProductUnits(container.pharmacyId, prod.id).first().first()
        assertTrue(
            container.orderRepository.createOrder(
                pharmacyId = container.pharmacyId,
                order = Order(
                    id = otherOrderId,
                    pharmacyId = container.pharmacyId,
                    customerId = container.dataModule.demoBundle!!.customer.id,
                    status = OrderStatus.SENT,
                    paymentStatus = PaymentStatus.PENDING,
                    paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
                    addressLabelSnapshot = "Home",
                    addressStreetSnapshot = "Other St",
                    deliveryFeePiastres = 1500L,
                    subtotalPiastres = unit.pricePiastres,
                    totalPiastres = unit.pricePiastres + 1500L,
                    createdAt = now,
                    updatedAt = now,
                ),
                items = listOf(
                    OrderItem(
                        id = container.generateId(),
                        pharmacyId = container.pharmacyId,
                        orderId = otherOrderId,
                        productId = prod.id,
                        productUnitId = unit.id,
                        requestedQty = 1,
                        nameAr = prod.nameAr,
                        nameEn = prod.nameEn,
                        unitPricePiastres = unit.pricePiastres,
                        createdAt = now,
                        updatedAt = now,
                    ),
                ),
                actorId = container.dataModule.demoBundle!!.customer.id,
            ) is Outcome.Success,
        )
        assertTrue(container.orderRepository.startReview(container.pharmacyId, otherOrderId, pharmacistId) is Outcome.Success)
        val otherItems = container.orderRepository.observeOrderItems(container.pharmacyId, otherOrderId).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, otherOrderId, pharmacistId, otherItems, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(otherOrderId) is Outcome.Success)
        assertTrue(container.orderRepository.startDelivery(container.pharmacyId, otherOrderId, pharmacistId, "other-courier-id") is Outcome.Success)
        advanceUntilIdle()
        assertEquals(listOf(firstOrder.id), inboxVm.uiState.value.orders.map { it.order.id })

        job.cancel()
    }

    @Test
    fun quoteBuilderGuardsEmptyItemsComputesAlternativeTotalsAndAuditsPricingEdit() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val order = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, true) as Outcome.Success).value
        val vm = OrderReviewViewModel(order.id, container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.canEditPrices)
        assertTrue(vm.uiState.value.canViewPrescriptions)
        assertEquals(2, vm.uiState.value.items.size)

        // Mark all unavailable -> cannot send quote
        vm.uiState.value.items.forEach { vm.setAvailability(it.source.id, ItemAvailability.UNAVAILABLE) }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.hasConfirmableItem)
        assertFalse(vm.uiState.value.canSendQuote)

        // Mark first item as alternative from catalog and edit fee
        val firstItemId = vm.uiState.value.items.first().source.id
        val altOption = vm.uiState.value.catalogAlternatives.last()
        val altUnit = altOption.units.first()
        vm.selectAlternative(firstItemId, altOption.product, altUnit)
        vm.updateAlternativePriceInput(firstItemId, "90.00")
        vm.updateDeliveryFeeInput("20.00")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.canSendQuote)
        assertEquals(9000L, vm.uiState.value.subtotalPiastres)
        assertEquals(2000L, vm.uiState.value.deliveryFeePiastres)
        assertEquals(11000L, vm.uiState.value.totalPiastres)

        vm.sendQuote()
        advanceUntilIdle()

        val updatedOrder = container.orderRepository.observeOrder(container.pharmacyId, order.id).first()!!
        assertEquals(OrderStatus.AWAITING_CUSTOMER, updatedOrder.status)
        assertEquals(2000L, updatedOrder.totalPiastres)

        assertTrue(sim.customerConfirmQuote(order.id) is Outcome.Success)
        val confirmedOrder = container.orderRepository.observeOrder(container.pharmacyId, order.id).first()!!
        assertEquals(11000L, confirmedOrder.totalPiastres)

        val audits = container.auditRepository.observe(container.pharmacyId).first()
        assertTrue(audits.any { it.action == AuditAction.EDIT_ORDER_PRICING && it.targetId == order.id })

        // Assistant cannot edit prices or view Rx
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_ASSISTANT_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        assertEquals(StaffRole.ASSISTANT, vm.uiState.value.role)
        assertFalse(vm.uiState.value.canEditPrices)
        assertFalse(vm.uiState.value.canViewPrescriptions)

        job.cancel()
    }

    @Test
    fun dispatchAndDeliveryRequirePaymentConfirmationBeforeDeliveredAndEnforceRoles() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val container = FakePharmContainer(advanceableClock = clock, enableDebugSimulator = true)
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        val pharmacistId = container.currentSession.value!!.userId

        val order = (sim.createIncomingDemoOrder(PaymentMethod.INSTAPAY, false) as Outcome.Success).value
        assertTrue(container.orderRepository.startReview(container.pharmacyId, order.id, pharmacistId) is Outcome.Success)
        val items = container.orderRepository.observeOrderItems(container.pharmacyId, order.id).first()
        assertTrue(container.orderRepository.proposeQuote(container.pharmacyId, order.id, pharmacistId, items, null, null) is Outcome.Success)
        assertTrue(sim.customerConfirmQuote(order.id) is Outcome.Success)

        val dispatchVm = DispatchViewModel(order.id, container)
        val deliveryVm = DeliveryPaymentViewModel(order.id, container)
        val jobs = listOf(
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { dispatchVm.uiState.collect {} },
            backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { deliveryVm.uiState.collect {} },
        )
        advanceUntilIdle()

        assertEquals(1, dispatchVm.uiState.value.orders.size)
        dispatchVm.startDelivery()
        advanceUntilIdle()

        // Customer submits InstaPay transfer reference
        assertTrue(sim.customerSubmitInstaPay(order.id, "IPN-777001") is Outcome.Success)
        advanceUntilIdle()

        val entry = deliveryVm.uiState.value.entries.single()
        assertEquals(PaymentStatus.SUBMITTED, entry.effectivePaymentStatus)
        assertEquals("IPN-777001", entry.payment?.referenceCode)
        assertTrue(entry.isDeliveryBlockedByUnconfirmedPayment)

        // Direct markDelivered before confirmation returns Conflict(PAYMENT_NOT_CONFIRMED)
        val blockedMark = container.orderRepository.markDelivered(container.pharmacyId, order.id, pharmacistId)
        assertTrue(blockedMark is Outcome.Failure && blockedMark.error is AppError.Conflict)

        // Reject InstaPay then resubmit and verify
        deliveryVm.rejectPayment(order.id, "Amount mismatch")
        advanceUntilIdle()
        assertEquals(PaymentStatus.REJECTED, deliveryVm.uiState.value.entries.single().effectivePaymentStatus)

        assertTrue(sim.customerSubmitInstaPay(order.id, "IPN-777002") is Outcome.Success)
        deliveryVm.confirmPayment(order.id, "Verified in bank app")
        advanceUntilIdle()
        val afterVerify = deliveryVm.uiState.value.entries.single()
        assertEquals(PaymentStatus.CONFIRMED, afterVerify.effectivePaymentStatus)
        assertFalse(afterVerify.isDeliveryBlockedByUnconfirmedPayment)

        // Courier can mark delivered once payment is confirmed, but cannot confirmPayment
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_COURIER_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        val courierEntry = deliveryVm.uiState.value.entries.single()
        assertFalse(courierEntry.canConfirmPayment)
        assertTrue(courierEntry.canMarkDeliveredByRole)

        deliveryVm.markDelivered(order.id)
        advanceUntilIdle()
        val finalOrder = container.orderRepository.observeOrder(container.pharmacyId, order.id).first()!!
        assertEquals(OrderStatus.DELIVERED, finalOrder.status)

        jobs.forEach { it.cancel() }
    }

    @Test
    fun newOrderAlertSnoozesAndReshowsAfter60sAndInvokesAlertPlayer() = runTest(testDispatcher) {
        val clock = AdvanceableTimeProvider()
        val alertPlayer = FakeAlertPlayer()
        val container = FakePharmContainer(
            advanceableClock = clock,
            enableDebugSimulator = true,
            alertPlayer = alertPlayer,
        )
        val sim = container.customerSimulatorActions!!

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val alertVm = NewOrderAlertViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            alertVm.uiState.collect {}
        }
        advanceUntilIdle()
        assertNull(alertVm.uiState.value.activeAlert)

        // Incoming SENT order triggers alert & sound
        val order = (sim.createIncomingDemoOrder(PaymentMethod.CASH_ON_DELIVERY, true) as Outcome.Success).value
        advanceUntilIdle()
        assertEquals(order.id, alertVm.uiState.value.activeAlert?.order?.id)
        assertEquals(1, alertPlayer.playCount)

        // Dismiss for later -> hides overlay for 60s
        alertVm.dismissForLater(order.id)
        advanceUntilIdle()
        assertNull(alertVm.uiState.value.activeAlert)

        clock.advanceBy(59.seconds)
        advanceUntilIdle()
        assertNull(alertVm.uiState.value.activeAlert)

        // At +60s alert re-shows and rings again while order is still SENT
        clock.advanceBy(1.seconds)
        advanceUntilIdle()
        assertEquals(order.id, alertVm.uiState.value.activeAlert?.order?.id)
        assertEquals(2, alertPlayer.playCount)

        // Accept moves order to UNDER_REVIEW and clears active alert
        alertVm.acceptOrder(order.id)
        advanceUntilIdle()
        assertNull(alertVm.uiState.value.activeAlert)
        assertEquals(OrderStatus.UNDER_REVIEW, container.orderRepository.observeOrder(container.pharmacyId, order.id).first()?.status)

        job.cancel()
    }

    @Test
    fun productsViewModelImportsCsvFromPickerAndBlocksAssistantFromCatalogEdits() = runTest(testDispatcher) {
        val csvContent = """
            name_ar,name_en,barcode,strength,dosage_form,manufacturer,active_ingredient,requires_prescription,unit_type,units_per_pack,price_egp
            نيوروبين أدفانس,Neurobion Advance,622100888001,100mg,Tablet,P&G,Vitamin B1/B6/B12,false,box,20,85.00
            ,MissingArabic,622100888002,10mg,Tablet,Co,Ing,false,box,10,15.00
        """.trimIndent()
        val container = FakePharmContainer(
            enableDebugSimulator = false,
            filePicker = FakeFilePicker(
                PickedFile(
                    fileName = "import.csv",
                    mimeType = "text/csv",
                    bytes = csvContent.encodeToByteArray(),
                ),
            ),
        )

        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_PHARMACIST_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()

        val vm = ProductsViewModel(container)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.canEditCatalog)
        val initialCount = vm.uiState.value.items.size

        vm.openCsvImport()
        vm.pickCsvFile()
        advanceUntilIdle()

        val preview = vm.uiState.value.csvImport.parseResult
        assertNotNull(preview)
        assertEquals(1, preview.validRows.size)
        assertEquals(1, preview.errors.size)

        vm.applyCsvImport()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.csvImport.applySummary?.importedCount)
        assertEquals(initialCount + 1, vm.uiState.value.items.size)

        // Assistant has read-only catalog access
        assertTrue(container.authRepository.verifyOtp(PharmSignInViewModel.DEMO_ASSISTANT_PHONE, "123456") is Outcome.Success)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.canEditCatalog)

        job.cancel()
    }
}
