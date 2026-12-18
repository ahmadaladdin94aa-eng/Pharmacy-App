package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.data.supabase.SupabaseDataModule
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePharmSyncTest {

    private val t0 = Instant.fromEpochSeconds(1_765_000_000L)
    private val testConfig = SupabaseConfig(
        url = "https://example.supabase.co",
        publishableKey = "sb_publishable_test_key",
        googleWebClientId = "",
        defaultPharmacySlug = "amal-demo",
    )

    private class TestOrderChangeSource : OrderChangeSource {
        private val _events = MutableSharedFlow<OrderChangeEvent>(extraBufferCapacity = 64)
        override val events: Flow<OrderChangeEvent> = _events.asSharedFlow()

        private val _connectionState = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
        override val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()

        private val _pollTicks = MutableSharedFlow<Long>(extraBufferCapacity = 64)
        override val pollTicks: Flow<Long> = _pollTicks.asSharedFlow()

        var startedPharmacyIds: MutableList<String> = mutableListOf()
        var stopCount: Int = 0

        suspend fun emitEvent(event: OrderChangeEvent) {
            _events.emit(event)
        }

        suspend fun emitPollTick(tick: Long) {
            _pollTicks.emit(tick)
        }

        override suspend fun start(pharmacyId: String) {
            startedPharmacyIds += pharmacyId
            _connectionState.value = RealtimeConnectionState.CONNECTED
        }

        override suspend fun onAuthTokenRefreshed(accessToken: String) = Unit

        override suspend fun stop() {
            stopCount++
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

    private val staffSessionJson = """
        {
          "access_token": "jwt-staff-token",
          "token_type": "bearer",
          "expires_in": 3600,
          "refresh_token": "refresh-staff-1",
          "user": {
            "id": "auth-staff-1",
            "aud": "authenticated",
            "email": "staff@amalrx.test",
            "app_metadata": {},
            "user_metadata": {}
          }
        }
    """.trimIndent()

    @Test
    fun backoffScheduleCapsAt30Seconds() = runTest {
        val expectedDelays = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L)
        assertEquals(expectedDelays, (0..6).map { RealtimeBackoffSchedule.delayForAttempt(it) })

        val attemptTimestamps = mutableListOf<Long>()
        val coordinator = RealtimeSyncCoordinator(
            scope = backgroundScope,
            connectAction = {
                attemptTimestamps += testScheduler.currentTime
                throw IllegalStateException("offline")
            },
        )

        coordinator.start("pharm-1")
        runCurrent()
        advanceTimeBy(92_000L)
        coordinator.stop()

        val deltas = attemptTimestamps.zipWithNext { prev, next -> next - prev }
        assertEquals(expectedDelays, deltas.take(7))
    }

    @Test
    fun coordinatorPolls15sWhenDownAndStops() = runTest {
        var shouldFail = true
        var pollCalls = 0
        var disconnectCalls = 0
        lateinit var coordinator: RealtimeSyncCoordinator
        coordinator = RealtimeSyncCoordinator(
            scope = backgroundScope,
            connectAction = {
                if (shouldFail) {
                    throw IllegalStateException("socket down")
                }
                coordinator.markConnected()
            },
            disconnectAction = { disconnectCalls++ },
            onPollTick = { pollCalls++ },
        )

        coordinator.start("pharm-1")
        runCurrent()
        // Wait 46s while disconnected -> 3 polls at 15s, 30s, 45s.
        advanceTimeBy(46_000L)
        assertEquals(3, pollCalls)

        // Allow reconnect to succeed and reach CONNECTED state.
        shouldFail = false
        advanceTimeBy(31_000L)
        assertEquals(RealtimeConnectionState.CONNECTED, coordinator.connectionState.value)
        val pollsAtConnected = pollCalls
        advanceTimeBy(45_000L)
        assertEquals(pollsAtConnected, pollCalls)

        // Drop connection again -> polling resumes every 15s.
        shouldFail = true
        coordinator.notifyDisconnected()
        runCurrent()
        advanceTimeBy(16_000L)
        assertEquals(pollsAtConnected + 1, pollCalls)

        // Sign-out / stop tears down polling and reconnect loop cleanly.
        val pollsBeforeStop = pollCalls
        coordinator.stop()
        assertEquals(1, disconnectCalls)
        assertEquals(RealtimeConnectionState.DISCONNECTED, coordinator.connectionState.value)
        advanceTimeBy(60_000L)
        assertEquals(pollsBeforeStop, pollCalls)
    }

    @Test
    fun staffInviteClaimSkipsAdminTable() = runTest {
        val requestedPaths = mutableListOf<String>()
        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            requestedPaths += path
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(staffSessionJson)
                path.endsWith("/auth/v1/logout") -> jsonRespond("{}")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """
                    [
                      {
                        "id": "staff-1",
                        "pharmacy_id": "pharm-1",
                        "auth_user_id": "auth-staff-1",
                        "full_name": "Dr. Kareem",
                        "phone": "+201000000010",
                        "email": "staff@amalrx.test",
                        "role": "pharmacist",
                        "is_active": true
                      }
                    ]
                    """.trimIndent(),
                )
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            enableRealtime = true,
            checkPlatformAdmin = false,
            scope = backgroundScope,
        )
        assertEquals(BackendMode.SUPABASE, module.config.backendMode)

        val sessionRes = module.authRepository.verifyEmailCode("staff@amalrx.test", "123456")
        val session = assertIs<Outcome.Success<Session>>(sessionRes).value
        assertEquals(StaffRole.PHARMACIST, session.role)
        assertEquals("pharm-1", session.pharmacyId)
        assertTrue(requestedPaths.any { it.endsWith("/rest/v1/rpc/claim_staff_invite") })
        assertTrue(requestedPaths.none { it.endsWith("/rest/v1/platform_admins") })
    }

    @Test
    fun unlinkedStaffClaimReturnsNull() = runTest {
        var linkedStaffReady = false
        val requestedPaths = mutableListOf<String>()
        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            requestedPaths += path
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(staffSessionJson)
                path.endsWith("/auth/v1/logout") -> jsonRespond("{}")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> {
                    if (linkedStaffReady) {
                        jsonRespond(
                            """
                            [
                              {
                                "id": "staff-2",
                                "pharmacy_id": "pharm-2",
                                "auth_user_id": "auth-staff-1",
                                "full_name": "Mona Assistant",
                                "phone": "+201000000011",
                                "email": "staff@amalrx.test",
                                "role": "assistant",
                                "is_active": true
                              }
                            ]
                            """.trimIndent(),
                        )
                    } else {
                        jsonRespond("[]")
                    }
                }
                path.endsWith("/rest/v1/staff_users") -> jsonRespond("[]")
                path.endsWith("/rest/v1/customers") -> jsonRespond("[]")
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            enableRealtime = true,
            checkPlatformAdmin = false,
            scope = backgroundScope,
        )

        val initialSession = assertIs<Outcome.Success<Session>>(
            module.authRepository.verifyEmailCode("staff@amalrx.test", "123456"),
        ).value
        assertNull(initialSession.role)
        assertNull(initialSession.pharmacyId)

        val unlinked = assertIs<Outcome.Success<StaffUser?>>(module.authRepository.claimStaffInvite()).value
        assertNull(unlinked)
        assertTrue(requestedPaths.none { it.endsWith("/rest/v1/platform_admins") })

        linkedStaffReady = true
        val linked = assertIs<Outcome.Success<StaffUser?>>(module.authRepository.claimStaffInvite()).value
        assertNotNull(linked)
        assertEquals(StaffRole.ASSISTANT, linked.role)
        assertEquals("pharm-2", linked.pharmacyId)
    }

    @Test
    fun realtimeInsertSignalsOncePerOrder() = runTest {
        val source = TestOrderChangeSource()
        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(staffSessionJson)
                path.endsWith("/auth/v1/logout") -> jsonRespond("{}")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """[{"id":"staff-1","pharmacy_id":"pharm-1","auth_user_id":"auth-staff-1","full_name":"Dr. Kareem","role":"pharmacist","is_active":true}]""",
                )
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            enableRealtime = true,
            checkPlatformAdmin = false,
            orderChangeSourceOverride = source,
            scope = backgroundScope,
        )

        val emittedIds = mutableListOf<String>()
        val collectJob = backgroundScope.launch {
            module.orderRepository.newOrderInserts.collect { emittedIds += it }
        }
        runCurrent()

        // Updates & polling ticks must never emit newOrderInserts.
        source.emitEvent(OrderChangeEvent(OrderChangeTable.ORDERS, OrderChangeOperation.UPDATE, "pharm-1", "ord-1", "ord-1"))
        source.emitPollTick(1L)
        advanceUntilIdle()
        assertEquals(emptyList(), emittedIds)

        // Duplicate INSERTs for the same orderId emit strictly once.
        source.emitEvent(OrderChangeEvent(OrderChangeTable.ORDERS, OrderChangeOperation.INSERT, "pharm-1", "ord-1", "ord-1"))
        source.emitEvent(OrderChangeEvent(OrderChangeTable.ORDERS, OrderChangeOperation.INSERT, "pharm-1", "ord-1", "ord-1"))
        advanceUntilIdle()
        assertEquals(listOf("ord-1"), emittedIds)

        // Sign-out stops OrderChangeSource & resets duplicate-tracking.
        assertIs<Outcome.Success<Unit>>(module.authRepository.signOut())
        advanceUntilIdle()
        assertEquals(1, source.stopCount)

        source.emitEvent(OrderChangeEvent(OrderChangeTable.ORDERS, OrderChangeOperation.INSERT, "pharm-1", "ord-1", "ord-1"))
        advanceUntilIdle()
        assertEquals(listOf("ord-1", "ord-1"), emittedIds)

        collectJob.cancel()
    }

    @Test
    fun childItemEventRefreshesTargetOrder() = runTest {
        val source = TestOrderChangeSource()
        var targetItemFetches = 0
        var otherItemFetches = 0

        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            val fullUrl = request.url.toString()
            when {
                path.endsWith("/rest/v1/order_items") -> {
                    when {
                        fullUrl.contains("ord-target") -> targetItemFetches++
                        fullUrl.contains("ord-other") -> otherItemFetches++
                    }
                    jsonRespond("[]")
                }
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            enableRealtime = true,
            checkPlatformAdmin = false,
            orderChangeSourceOverride = source,
            scope = backgroundScope,
        )

        val job1 = backgroundScope.launch {
            module.orderRepository.observeOrderItems("pharm-1", "ord-target").collect {}
        }
        val job2 = backgroundScope.launch {
            module.orderRepository.observeOrderItems("pharm-1", "ord-other").collect {}
        }
        advanceUntilIdle()
        assertEquals(1, targetItemFetches)
        assertEquals(1, otherItemFetches)

        // Emit child order_items UPDATE targeting ord-target only.
        source.emitEvent(
            OrderChangeEvent(
                table = OrderChangeTable.ORDER_ITEMS,
                operation = OrderChangeOperation.UPDATE,
                pharmacyId = "pharm-1",
                orderId = "ord-target",
                recordId = "item-1",
            ),
        )
        advanceUntilIdle()

        assertEquals(2, targetItemFetches)
        assertEquals(1, otherItemFetches)

        job1.cancel()
        job2.cancel()
    }
}
