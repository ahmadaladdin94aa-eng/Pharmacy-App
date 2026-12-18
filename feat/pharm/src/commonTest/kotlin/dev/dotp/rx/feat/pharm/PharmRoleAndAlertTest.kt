package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.InboxTab
import dev.dotp.rx.core.data.OrderChangeEvent
import dev.dotp.rx.core.data.OrderChangeOperation
import dev.dotp.rx.core.data.OrderChangeSource
import dev.dotp.rx.core.data.OrderChangeTable
import dev.dotp.rx.core.data.RealtimeConnectionState
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.StaffRole
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PharmRoleAndAlertTest {

    private val testDispatcher = StandardTestDispatcher()
    private val t0 = Instant.fromEpochSeconds(1_765_000_000L)
    private val testConfig = SupabaseConfig(
        url = "https://example.supabase.co",
        publishableKey = "sb_publishable_test_key",
        googleWebClientId = "",
        defaultPharmacySlug = "amal-demo",
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeRealtimeSource : OrderChangeSource {
        private val _events = MutableSharedFlow<OrderChangeEvent>(extraBufferCapacity = 64)
        override val events: Flow<OrderChangeEvent> = _events.asSharedFlow()

        private val _connectionState = MutableStateFlow(RealtimeConnectionState.CONNECTED)
        override val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()

        private val _pollTicks = MutableSharedFlow<Long>(extraBufferCapacity = 64)
        override val pollTicks: Flow<Long> = _pollTicks.asSharedFlow()

        suspend fun emitEvent(event: OrderChangeEvent) {
            _events.emit(event)
        }

        suspend fun emitPollTick(tick: Long) {
            _pollTicks.emit(tick)
        }

        override suspend fun start(pharmacyId: String) {
            _connectionState.value = RealtimeConnectionState.CONNECTED
        }

        override suspend fun onAuthTokenRefreshed(accessToken: String) = Unit

        override suspend fun stop() {
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
        }
    }

    private fun MockRequestHandleScope.jsonRespond(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpResponseData = respond(
        content = body,
        status = status,
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
    )

    private fun orderJson(
        id: String = "ord-1",
        status: String = "sent",
        paymentStatus: String = "pending",
        paymentMethod: String = "cash_on_delivery",
        courierId: String? = null,
    ): String = """
        {
          "id": "$id",
          "pharmacy_id": "pharm-1",
          "customer_id": "cust-1",
          "customer_name_snapshot": "Maha Hassan",
          "customer_phone_snapshot": "+201099887766",
          "order_number": "ORD-1001",
          "status": "$status",
          "payment_status": "$paymentStatus",
          "payment_method": "$paymentMethod",
          "address_label_snapshot": "Home",
          "address_street_snapshot": "12 Degla St",
          "delivery_zone_id": "zone-1",
          ${if (courierId != null) """"courier_id": "$courierId",""" else ""}
          "delivery_fee_piastres": 1500,
          "subtotal_piastres": 10000,
          "total_piastres": 11500,
          "customer_note": null,
          "has_prescription": false,
          "created_at": "2025-12-06T00:00:00Z",
          "updated_at": "2025-12-06T00:00:00Z"
        }
    """.trimIndent()

    private val sampleItemJson = """
        [
          {
            "id": "item-1",
            "pharmacy_id": "pharm-1",
            "order_id": "ord-1",
            "product_id": "prod-1",
            "product_unit_id": "unit-1",
            "requested_qty": 2,
            "name_ar": "باراسيتامول",
            "name_en": "Paracetamol",
            "unit_price_piastres": 5000,
            "availability": "available",
            "created_at": "2025-12-06T00:00:00Z",
            "updated_at": "2025-12-06T00:00:00Z"
          }
        ]
    """.trimIndent()

    private val samplePharmacyJson = """
        [
          {
            "id": "pharm-1",
            "slug": "amal-demo",
            "name_ar": "صيدلية الأمل",
            "name_en": "Al-Amal Pharmacy",
            "phone": "+201000000001",
            "address_line": "Maadi, Cairo",
            "is_active": true,
            "accepting_orders": true
          }
        ]
    """.trimIndent()

    private val sampleCourierJson = """
        [
          {
            "id": "courier-1",
            "pharmacy_id": "pharm-1",
            "staff_user_id": "staff-courier",
            "full_name": "Khaled Courier",
            "phone": "+201000000020",
            "vehicle_type": "Motorcycle",
            "is_active": true
          }
        ]
    """.trimIndent()

    @Test
    fun roleGatingEnforcedForAllFourRoles() = runTest(testDispatcher) {
        var currentRole = StaffRole.COURIER
        var currentStaffId = "staff-courier"
        var customerTableQueries = 0

        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(
                    """{"access_token":"tok-$currentStaffId","token_type":"bearer","expires_in":3600,"refresh_token":"ref","user":{"id":"auth-u-1","aud":"authenticated","email":"user@amalrx.test"}}""",
                )
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"$currentStaffId","pharmacy_id":"pharm-1","auth_user_id":"auth-u-1","full_name":"Staff Member","role":"${currentRole.code}","is_active":true}]""",
                )
                path.endsWith("/rest/v1/pharmacies") -> jsonRespond(samplePharmacyJson)
                path.endsWith("/rest/v1/couriers") -> jsonRespond(sampleCourierJson)
                path.endsWith("/rest/v1/orders") -> jsonRespond("[${orderJson(status = "out_for_delivery", courierId = "courier-1")}]")
                path.endsWith("/rest/v1/order_items") -> jsonRespond(sampleItemJson)
                path.endsWith("/rest/v1/customers") -> {
                    customerTableQueries++
                    jsonRespond("[]")
                }
                else -> jsonRespond("[]")
            }
        }

        val container = SupabasePharmContainer(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = AdvanceableTimeProvider(t0),
            httpEngine = engine,
            orderChangeSourceOverride = FakeRealtimeSource(),
            coroutineScope = backgroundScope,
        )

        val collectorDispatcher = UnconfinedTestDispatcher(testDispatcher.scheduler)
        val inboxVm = OrdersInboxViewModel(container)
        val reviewVm = OrderReviewViewModel("ord-1", container)
        val dispatchVm = DispatchViewModel("ord-1", container)
        val deliveryVm = DeliveryPaymentViewModel("ord-1", container)
        val staffVm = StaffManagementViewModel(container)
        val settingsVm = PharmacySettingsViewModel(container)
        val customersVm = CustomersViewModel(container)

        val jobs = listOf(
            backgroundScope.launch(collectorDispatcher) { inboxVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { reviewVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { dispatchVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { deliveryVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { staffVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { settingsVm.uiState.collect {} },
            backgroundScope.launch(collectorDispatcher) { customersVm.uiState.collect {} },
        )

        // 1. COURIER: delivery-only inbox tab, no review/dispatch/customers/admin access, zero customer queries.
        currentRole = StaffRole.COURIER
        currentStaffId = "staff-courier"
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("user@amalrx.test", "123456"))
        advanceUntilIdle()
        assertEquals(StaffRole.COURIER, inboxVm.uiState.value.role)
        assertEquals(InboxTab.DELIVERY, inboxVm.uiState.value.selectedTab)
        assertFalse(reviewVm.uiState.value.canReview)
        assertFalse(dispatchVm.uiState.value.canDispatch)
        assertFalse(customersVm.uiState.value.canView)
        assertFalse(Permissions.allows(StaffRole.COURIER, Permission.VIEW_CUSTOMERS))
        assertEquals(true, deliveryVm.uiState.value.selectedEntry?.canMarkDeliveredByRole)
        assertEquals(false, deliveryVm.uiState.value.selectedEntry?.canConfirmPayment)
        assertEquals(0, customerTableQueries)

        // 2. ASSISTANT: can review & prepare, cannot edit prices, view rx, confirm payment, view customers, or manage staff.
        currentRole = StaffRole.ASSISTANT
        currentStaffId = "staff-assistant"
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("user@amalrx.test", "123456"))
        advanceUntilIdle()
        assertTrue(reviewVm.uiState.value.canReview)
        assertFalse(reviewVm.uiState.value.canEditPrices)
        assertFalse(reviewVm.uiState.value.canViewPrescriptions)
        assertTrue(dispatchVm.uiState.value.canDispatch)
        assertFalse(staffVm.uiState.value.canManage)
        assertFalse(settingsVm.uiState.value.canEdit)
        assertEquals(false, deliveryVm.uiState.value.selectedEntry?.canConfirmPayment)
        assertEquals(0, customerTableQueries)

        // 3. PHARMACIST: can review, edit prices, view rx, confirm payment, view customers; cannot manage staff/settings.
        currentRole = StaffRole.PHARMACIST
        currentStaffId = "staff-pharm"
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("user@amalrx.test", "123456"))
        advanceUntilIdle()
        assertTrue(reviewVm.uiState.value.canReview)
        assertTrue(reviewVm.uiState.value.canEditPrices)
        assertTrue(reviewVm.uiState.value.canViewPrescriptions)
        assertEquals(true, deliveryVm.uiState.value.selectedEntry?.canConfirmPayment)
        assertFalse(staffVm.uiState.value.canManage)
        assertFalse(settingsVm.uiState.value.canEdit)

        // 4. OWNER: full management & settings permissions.
        currentRole = StaffRole.OWNER
        currentStaffId = "staff-owner"
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("user@amalrx.test", "123456"))
        advanceUntilIdle()
        assertTrue(staffVm.uiState.value.canManage)
        assertTrue(settingsVm.uiState.value.canEdit)
        assertTrue(customersVm.uiState.value.canView)

        jobs.forEach { it.cancel() }
    }

    @Test
    fun ownerPaymentRpcCallsTransitionPayment() = runTest(testDispatcher) {
        val rpcPayloads = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(
                    """{"access_token":"tok-owner","token_type":"bearer","expires_in":3600,"refresh_token":"ref","user":{"id":"auth-owner","aud":"authenticated","email":"owner@amalrx.test"}}""",
                )
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"staff-owner","pharmacy_id":"pharm-1","auth_user_id":"auth-owner","full_name":"Owner","role":"owner","is_active":true}]""",
                )
                path.endsWith("/rest/v1/pharmacies") -> jsonRespond(samplePharmacyJson)
                path.endsWith("/rest/v1/orders") -> jsonRespond(
                    "[${orderJson(status = "out_for_delivery", paymentStatus = "submitted", paymentMethod = "instapay")}]",
                )
                path.endsWith("/rest/v1/rpc/transition_payment") -> {
                    rpcPayloads += path to body
                    jsonRespond(orderJson(status = "out_for_delivery", paymentStatus = "confirmed", paymentMethod = "instapay"))
                }
                else -> jsonRespond("[]")
            }
        }

        val container = SupabasePharmContainer(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = AdvanceableTimeProvider(t0),
            httpEngine = engine,
            orderChangeSourceOverride = FakeRealtimeSource(),
            coroutineScope = backgroundScope,
        )
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("owner@amalrx.test", "123456"))
        advanceUntilIdle()

        val vm = DeliveryPaymentViewModel("ord-1", container)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        vm.confirmPayment("ord-1", note = "Verified InstaPay transfer")
        advanceUntilIdle()

        assertEquals(1, rpcPayloads.size)
        val (path, rawBody) = rpcPayloads.single()
        assertTrue(path.endsWith("/rest/v1/rpc/transition_payment"))
        val json = Json.parseToJsonElement(rawBody).jsonObject
        assertEquals("ord-1", json["p_order_id"]?.jsonPrimitive?.content)
        assertEquals("confirmed", json["p_to_payment"]?.jsonPrimitive?.content)
        assertEquals("Verified InstaPay transfer", json["p_note"]?.jsonPrimitive?.content)
        assertNull(vm.uiState.value.appError)

        collectJob.cancel()
    }

    @Test
    fun pharmacistQuoteHitsItemAndOrderRpcs() = runTest(testDispatcher) {
        val rpcCalls = mutableListOf<Pair<String, String>>()
        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(
                    """{"access_token":"tok-pharm","token_type":"bearer","expires_in":3600,"refresh_token":"ref","user":{"id":"auth-pharm","aud":"authenticated","email":"pharm@amalrx.test"}}""",
                )
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"staff-pharm","pharmacy_id":"pharm-1","auth_user_id":"auth-pharm","full_name":"Pharmacist","role":"pharmacist","is_active":true}]""",
                )
                path.endsWith("/rest/v1/pharmacies") -> jsonRespond(samplePharmacyJson)
                path.endsWith("/rest/v1/orders") -> jsonRespond("[${orderJson(status = "under_review")}]")
                path.endsWith("/rest/v1/order_items") -> jsonRespond(sampleItemJson)
                path.endsWith("/rest/v1/rpc/staff_set_item") -> {
                    rpcCalls += "staff_set_item" to body
                    jsonRespond("{}")
                }
                path.endsWith("/rest/v1/rpc/transition_order") -> {
                    rpcCalls += "transition_order" to body
                    jsonRespond(orderJson(status = "awaiting_customer"))
                }
                else -> jsonRespond("[]")
            }
        }

        val container = SupabasePharmContainer(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = AdvanceableTimeProvider(t0),
            httpEngine = engine,
            orderChangeSourceOverride = FakeRealtimeSource(),
            coroutineScope = backgroundScope,
        )
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("pharm@amalrx.test", "123456"))
        advanceUntilIdle()

        val vm = OrderReviewViewModel("ord-1", container)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        vm.updateUnitPriceInput("item-1", "65.00")
        advanceUntilIdle()
        vm.sendQuote()
        advanceUntilIdle()

        val itemRpc = rpcCalls.firstOrNull { it.first == "staff_set_item" }
        assertNotNull(itemRpc)
        val itemJson = Json.parseToJsonElement(itemRpc.second).jsonObject
        assertEquals("ord-1", itemJson["p_order_id"]?.jsonPrimitive?.content)
        assertEquals("item-1", itemJson["p_order_item_id"]?.jsonPrimitive?.content)
        assertEquals("6500", itemJson["p_unit_price_piastres"]?.jsonPrimitive?.content)

        val orderRpc = rpcCalls.firstOrNull { it.first == "transition_order" }
        assertNotNull(orderRpc)
        val orderJson = Json.parseToJsonElement(orderRpc.second).jsonObject
        assertEquals("ord-1", orderJson["p_order_id"]?.jsonPrimitive?.content)
        assertEquals("awaiting_customer", orderJson["p_to_status"]?.jsonPrimitive?.content)

        collectJob.cancel()
    }

    @Test
    fun assistantAndCourierHitTransitionOrder() = runTest(testDispatcher) {
        var activeRole = StaffRole.ASSISTANT
        var activeStaffId = "staff-assistant"
        var currentOrderStatus = "sent"
        var currentPaymentStatus = "pending"
        val transitionBodies = mutableListOf<String>()

        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(
                    """{"access_token":"tok-$activeStaffId","token_type":"bearer","expires_in":3600,"refresh_token":"ref","user":{"id":"auth-u","aud":"authenticated","email":"worker@amalrx.test"}}""",
                )
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"$activeStaffId","pharmacy_id":"pharm-1","auth_user_id":"auth-u","full_name":"Worker","role":"${activeRole.code}","is_active":true}]""",
                )
                path.endsWith("/rest/v1/pharmacies") -> jsonRespond(samplePharmacyJson)
                path.endsWith("/rest/v1/couriers") -> jsonRespond(sampleCourierJson)
                path.endsWith("/rest/v1/orders") -> jsonRespond(
                    "[${orderJson(status = currentOrderStatus, paymentStatus = currentPaymentStatus, courierId = "courier-1")}]",
                )
                path.endsWith("/rest/v1/order_items") -> jsonRespond(sampleItemJson)
                path.endsWith("/rest/v1/rpc/transition_order") -> {
                    transitionBodies += body
                    val parsed = Json.parseToJsonElement(body).jsonObject
                    val target = parsed["p_to_status"]?.jsonPrimitive?.content ?: currentOrderStatus
                    currentOrderStatus = target
                    jsonRespond(orderJson(status = target, paymentStatus = currentPaymentStatus, courierId = "courier-1"))
                }
                else -> jsonRespond("[]")
            }
        }

        val container = SupabasePharmContainer(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = AdvanceableTimeProvider(t0),
            httpEngine = engine,
            orderChangeSourceOverride = FakeRealtimeSource(),
            coroutineScope = backgroundScope,
        )

        // 1. ASSISTANT calls startReview -> transition_order(under_review).
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("worker@amalrx.test", "123456"))
        advanceUntilIdle()
        val reviewVm = OrderReviewViewModel("ord-1", container)
        val reviewJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            reviewVm.uiState.collect {}
        }
        advanceUntilIdle()
        reviewVm.startReview()
        advanceUntilIdle()

        assertEquals(1, transitionBodies.size)
        val firstJson = Json.parseToJsonElement(transitionBodies[0]).jsonObject
        assertEquals("under_review", firstJson["p_to_status"]?.jsonPrimitive?.content)

        // 2. COURIER calls markDelivered on confirmed COD order -> transition_order(delivered).
        activeRole = StaffRole.COURIER
        activeStaffId = "staff-courier"
        currentOrderStatus = "out_for_delivery"
        currentPaymentStatus = "confirmed"
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("worker@amalrx.test", "123456"))
        advanceUntilIdle()

        val deliveryVm = DeliveryPaymentViewModel("ord-1", container)
        val deliveryJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            deliveryVm.uiState.collect {}
        }
        advanceUntilIdle()
        deliveryVm.markDelivered("ord-1")
        advanceUntilIdle()

        assertEquals(2, transitionBodies.size)
        val secondJson = Json.parseToJsonElement(transitionBodies[1]).jsonObject
        assertEquals("delivered", secondJson["p_to_status"]?.jsonPrimitive?.content)

        reviewJob.cancel()
        deliveryJob.cancel()
    }

    @Test
    fun supabaseAlertFiresOnlyOnRealtimeInsert() = runTest(testDispatcher) {
        val fakeSource = FakeRealtimeSource()
        val fakeAlertPlayer = FakeAlertPlayer()

        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(
                    """{"access_token":"tok-pharm","token_type":"bearer","expires_in":3600,"refresh_token":"ref","user":{"id":"auth-pharm","aud":"authenticated","email":"pharm@amalrx.test"}}""",
                )
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"staff-pharm","pharmacy_id":"pharm-1","auth_user_id":"auth-pharm","full_name":"Pharmacist","role":"pharmacist","is_active":true}]""",
                )
                path.endsWith("/rest/v1/pharmacies") -> jsonRespond(samplePharmacyJson)
                path.endsWith("/rest/v1/orders") -> jsonRespond("[${orderJson(id = "ord-1", status = "sent")}]")
                path.endsWith("/rest/v1/order_items") -> jsonRespond(sampleItemJson)
                else -> jsonRespond("[]")
            }
        }

        val container = SupabasePharmContainer(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = AdvanceableTimeProvider(t0),
            alertPlayer = fakeAlertPlayer,
            httpEngine = engine,
            orderChangeSourceOverride = fakeSource,
            coroutineScope = backgroundScope,
        )
        assertEquals(BackendMode.SUPABASE, container.backendMode)
        assertIs<Outcome.Success<Session>>(container.authRepository.verifyEmailCode("pharm@amalrx.test", "123456"))
        advanceUntilIdle()

        val alertVm = NewOrderAlertViewModel(container)
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            alertVm.uiState.collect {}
        }
        advanceUntilIdle()

        // 1. Initial load of SENT order must NOT fire alert/sound.
        assertEquals(1, alertVm.uiState.value.pendingSentCount)
        assertNull(alertVm.uiState.value.activeAlert)
        assertEquals(0, fakeAlertPlayer.playCount)

        // 2. 15s polling fallback & UPDATE event must NOT fire alert/sound.
        fakeSource.emitPollTick(1L)
        fakeSource.emitEvent(
            OrderChangeEvent(
                table = OrderChangeTable.ORDERS,
                operation = OrderChangeOperation.UPDATE,
                pharmacyId = "pharm-1",
                orderId = "ord-1",
                recordId = "ord-1",
            ),
        )
        advanceUntilIdle()
        assertNull(alertVm.uiState.value.activeAlert)
        assertEquals(0, fakeAlertPlayer.playCount)

        // 3. Realtime INSERT on orders triggers alert & sound ONCE per order.id.
        fakeSource.emitEvent(
            OrderChangeEvent(
                table = OrderChangeTable.ORDERS,
                operation = OrderChangeOperation.INSERT,
                pharmacyId = "pharm-1",
                orderId = "ord-1",
                recordId = "ord-1",
            ),
        )
        advanceUntilIdle()
        assertEquals("ord-1", alertVm.uiState.value.activeAlert?.order?.id)
        assertEquals(1, fakeAlertPlayer.playCount)

        // 4. Duplicate INSERT for the same order.id does not replay sound.
        fakeSource.emitEvent(
            OrderChangeEvent(
                table = OrderChangeTable.ORDERS,
                operation = OrderChangeOperation.INSERT,
                pharmacyId = "pharm-1",
                orderId = "ord-1",
                recordId = "ord-1",
            ),
        )
        advanceUntilIdle()
        assertEquals(1, fakeAlertPlayer.playCount)

        collectJob.cancel()
    }
}
