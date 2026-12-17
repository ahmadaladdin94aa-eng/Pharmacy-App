package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ServerErrorCode
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.KeyValueSessionManager
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.data.supabase.SupabaseDataModule
import dev.dotp.rx.core.data.supabase.SupabaseErrorMapper
import dev.dotp.rx.core.data.supabase.SupabasePlatformRepository
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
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
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SupabaseIntegrationTest {

    private val t0 = Instant.fromEpochSeconds(1_765_000_000L)
    private val testConfig = SupabaseConfig(
        url = "https://example.supabase.co",
        publishableKey = "sb_publishable_test_key",
        googleWebClientId = "",
        defaultPharmacySlug = "amal-demo",
    )

    private fun MockRequestHandleScope.jsonRespond(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpResponseData = respond(
        content = body,
        status = status,
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
    )

    private val sampleSessionJson = """
        {
          "access_token": "jwt-access-token",
          "token_type": "bearer",
          "expires_in": 3600,
          "refresh_token": "refresh-token-1",
          "user": {
            "id": "auth-user-1",
            "aud": "authenticated",
            "email": "nurse@amalrx.test",
            "app_metadata": {},
            "user_metadata": {}
          }
        }
    """.trimIndent()

    @Test
    fun blankConfigDefaultsToFakeMode() {
        assertEquals(BackendMode.FAKE, SupabaseConfig().backendMode)
        assertEquals(BackendMode.FAKE, SupabaseConfig(url = "https://x.supabase.co", publishableKey = "").backendMode)
        assertEquals(BackendMode.FAKE, SupabaseConfig(url = "", publishableKey = "pk_123").backendMode)
        assertEquals(BackendMode.SUPABASE, testConfig.backendMode)
    }

    @Test
    fun emailOtpFlowSupportsPrimaryVerifyAndSignupFallbackAndPersistsSessionAcrossRestart() = runTest {
        val store = InMemoryKeyValueStore()
        var verifyAttempts = 0
        val requestedPaths = mutableListOf<String>()
        val requestedBodies = mutableListOf<String>()

        val engine = MockEngine { request: HttpRequestData ->
            val path = request.url.encodedPath
            val bodyText = request.body.toByteArray().decodeToString()
            requestedPaths += path
            requestedBodies += bodyText

            when {
                path.endsWith("/auth/v1/otp") -> jsonRespond("{}")
                path.endsWith("/auth/v1/verify") -> {
                    verifyAttempts++
                    val type = Json.parseToJsonElement(bodyText).jsonObject["type"]?.jsonPrimitive?.content
                    if (type == "email") {
                        jsonRespond(
                            """{"error":"otp_expired","error_code":"otp_expired","error_description":"Email link is invalid or has expired"}""",
                            HttpStatusCode.BadRequest,
                        )
                    } else {
                        assertEquals("signup", type)
                        jsonRespond(sampleSessionJson)
                    }
                }
                path.endsWith("/auth/v1/logout") -> jsonRespond("{}")
                path.endsWith("/rest/v1/platform_admins") -> jsonRespond("[]")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond(
                    """
                    [
                      {
                        "id": "staff-1",
                        "pharmacy_id": "pharm-1",
                        "full_name": "Nora",
                        "phone": "+201012345678",
                        "email": "nurse@amalrx.test",
                        "role": "pharmacist",
                        "is_active": true,
                        "created_at": "2025-12-01T10:00:00Z",
                        "updated_at": "2025-12-01T10:00:00Z"
                      }
                    ]
                    """.trimIndent(),
                )
                else -> jsonRespond("[]")
            }
        }

        val module1 = SupabaseDataModule(
            config = testConfig,
            keyValueStore = store,
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
        )

        val sendRes = module1.authRepository.sendEmailCode("  Nurse@AmalRx.test ")
        assertIs<Outcome.Success<Unit>>(sendRes)
        assertTrue(requestedPaths.any { it.endsWith("/auth/v1/otp") })

        val verifyRes = assertIs<Outcome.Success<Session>>(
            module1.authRepository.verifyEmailCode("Nurse@AmalRx.test", "123456"),
        ).value
        assertEquals(2, verifyAttempts)
        assertEquals("staff-1", verifyRes.userId)
        assertEquals("pharm-1", verifyRes.pharmacyId)
        assertNotNull(store.getString(KeyValueSessionManager.KEY_SESSION))

        // Simulate app restart with a fresh SupabaseDataModule using the same KeyValueStore
        val module2 = SupabaseDataModule(
            config = testConfig,
            keyValueStore = store,
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
        )
        val restored = module2.authRepository.restoreSessionIfPresent()
        assertNotNull(restored)
        assertEquals("staff-1", restored.userId)
        assertEquals("nurse@amalrx.test", restored.email)

        // Sign out clears stored session
        assertIs<Outcome.Success<Unit>>(module2.authRepository.signOut())
        assertNull(store.getString(KeyValueSessionManager.KEY_SESSION))
    }

    @Test
    fun errorMapperMapsAll36ServerErrorCodesAndUnknownFallback() {
        assertEquals(36, ServerErrorCode.entries.size)
        for (entry in ServerErrorCode.entries) {
            val mapped = AppError.fromServerCode(entry.code)
            assertEquals(entry, mapped.serverCode, "Failed to preserve serverCode for ${entry.code}")

            val fromJson = SupabaseErrorMapper.extractServerError("""{"message":"${entry.code}"}""")
            assertNotNull(fromJson, "Failed JSON extraction for ${entry.code}")
            assertEquals(entry, fromJson.serverCode)
        }

        val unknown = AppError.fromServerCode("some_new_pg_error", "Custom message")
        assertIs<AppError.Unknown>(unknown)
        assertEquals("some_new_pg_error", unknown.rawCode)
        assertEquals("Custom message", unknown.message)
    }

    @Test
    fun createOrderBuildsExactRpcPayloadAndSupportsIdempotentRetryWithSameClientOrderId() = runTest {
        val capturedBodies = mutableListOf<String>()
        val clientOrderId = "01941234-5678-7000-8000-000000000001"
        val sampleOrderJson = """
            {
              "id": "$clientOrderId",
              "pharmacy_id": "pharm-1",
              "customer_id": "cust-1",
              "customer_name_snapshot": "Salma",
              "customer_phone_snapshot": "+201099988877",
              "address_label_snapshot": "Home",
              "address_street_snapshot": "12 El Tahrir St",
              "status": "sent",
              "payment_method": "cash_on_delivery",
              "payment_status": "pending",
              "has_prescription": false,
              "subtotal_piastres": 10000,
              "delivery_fee_piastres": 1500,
              "total_piastres": 11500,
              "created_at": "2025-12-06T00:00:00Z",
              "updated_at": "2025-12-06T00:00:00Z"
            }
        """.trimIndent()

        var callCount = 0
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            if (path.endsWith("/rest/v1/rpc/create_order")) {
                capturedBodies += body
                callCount++
                if (callCount == 1) {
                    jsonRespond("""{"message":"order_id_conflict"}""", HttpStatusCode.Conflict)
                } else {
                    jsonRespond(sampleOrderJson)
                }
            } else {
                jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
        )

        val order = Order(
            id = clientOrderId,
            pharmacyId = "pharm-1",
            customerId = "cust-1",
            customerNameSnapshot = "Salma",
            customerPhoneSnapshot = "+201099988877",
            deliveryAddressId = "addr-1",
            addressLabelSnapshot = "Home",
            addressStreetSnapshot = "12 El Tahrir St",
            deliveryZoneId = "zone-1",
            status = OrderStatus.SENT,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            paymentStatus = PaymentStatus.PENDING,
            deliveryFeePiastres = 1500L,
            subtotalPiastres = 10000L,
            totalPiastres = 11500L,
            customerNote = "Call on arrival",
            createdAt = t0,
            updatedAt = t0,
        )
        val items = listOf(
            OrderItem(
                id = "item-1",
                pharmacyId = "pharm-1",
                orderId = clientOrderId,
                productId = "prod-1",
                productUnitId = "unit-box-1",
                requestedQty = 2,
                nameAr = "دواء",
                nameEn = "Medicine",
                unitPricePiastres = 5000L,
                createdAt = t0,
                updatedAt = t0,
            ),
        )

        val firstAttempt = module.orderRepository.createOrder("pharm-1", order, items, actorId = "cust-1", autoSubmit = true)
        val err = assertIs<Outcome.Failure>(firstAttempt).error
        assertEquals(ServerErrorCode.ORDER_ID_CONFLICT, err.serverCode)

        // Retry with same client-generated UUID
        val secondAttempt = module.orderRepository.createOrder("pharm-1", order, items, actorId = "cust-1", autoSubmit = true)
        val created = assertIs<Outcome.Success<Order>>(secondAttempt).value
        assertEquals(clientOrderId, created.id)
        assertEquals(2, capturedBodies.size)
        assertEquals(capturedBodies[0], capturedBodies[1])

        val parsed = Json.parseToJsonElement(capturedBodies[0]).jsonObject
        assertEquals(clientOrderId, parsed["p_order_id"]?.jsonPrimitive?.content)
        val rpcItems = parsed["p_items"]?.jsonArray
        assertNotNull(rpcItems)
        assertEquals(1, rpcItems.size)
        assertEquals("unit-box-1", rpcItems[0].jsonObject["product_unit_id"]?.jsonPrimitive?.content)
        assertEquals("2", rpcItems[0].jsonObject["qty"]?.jsonPrimitive?.content)
    }

    @Test
    fun adminInspectRejectsBlankReasonClientSideBeforeMakingHttpCall() = runTest {
        val engine = MockEngine {
            jsonRespond("{}")
        }
        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
        )
        val platformRepo = module.platformRepository as SupabasePlatformRepository

        val orderFail = platformRepo.adminViewOrder(orderId = "ord-1", reason = "   ")
        val orderErr = assertIs<AppError.Validation>(assertIs<Outcome.Failure>(orderFail).error)
        assertEquals(ServerErrorCode.REASON_REQUIRED, orderErr.serverCode)

        val customerFail = platformRepo.adminViewCustomer(customerId = "cust-1", reason = "")
        val customerErr = assertIs<AppError.Validation>(assertIs<Outcome.Failure>(customerFail).error)
        assertEquals(ServerErrorCode.REASON_REQUIRED, customerErr.serverCode)

        assertEquals(0, engine.requestHistory.size)
    }

    @Test
    fun loadCustomerForSessionQueriesDirectlyAndReturnsFailureOnHttpErrorNeverNull() = runTest {
        val store = InMemoryKeyValueStore()
        var customerMode = "present"
        val requestedUrls = mutableListOf<String>()

        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            requestedUrls += request.url.toString()
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(sampleSessionJson)
                path.endsWith("/rest/v1/platform_admins") -> jsonRespond("[]")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond("[]")
                path.endsWith("/rest/v1/customers") -> when (customerMode) {
                    "present" -> jsonRespond(
                        """
                        [
                          {
                            "id": "cust-new",
                            "pharmacy_id": "pharm-1",
                            "auth_user_id": "auth-user-1",
                            "full_name": "Sara Ali",
                            "phone": "+201099887766",
                            "created_at": "2025-12-06T00:00:00Z",
                            "updated_at": "2025-12-06T00:00:00Z"
                          }
                        ]
                        """.trimIndent(),
                    )
                    "empty" -> jsonRespond("[]")
                    else -> jsonRespond("""{"message":"upstream_error"}""", HttpStatusCode.InternalServerError)
                }
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = store,
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            defaultPharmacyIdProvider = { "pharm-1" },
        )

        assertIs<Outcome.Success<Session>>(module.authRepository.verifyEmailCode("sara@example.com", "123456"))

        // 1. Existing customer row -> returns customer and filters deleted_at is null newest first
        customerMode = "present"
        requestedUrls.clear()
        val found = assertIs<Outcome.Success<dev.dotp.rx.core.model.Customer?>>(
            module.authRepository.loadCustomerForSession("pharm-1"),
        ).value
        assertNotNull(found)
        assertEquals("cust-new", found.id)
        assertEquals("+201099887766", found.phone)
        val queryUrl = requestedUrls.single { it.contains("/rest/v1/customers") }
        assertTrue(queryUrl.contains("pharmacy_id=eq.pharm-1"))
        assertTrue(queryUrl.contains("auth_user_id=eq.auth-user-1"))
        assertTrue(queryUrl.contains("deleted_at=is.null"))

        // 2. Confirmed 0 rows -> returns Success(null)
        customerMode = "empty"
        val emptyRes = assertIs<Outcome.Success<dev.dotp.rx.core.model.Customer?>>(
            module.authRepository.loadCustomerForSession("pharm-1"),
        ).value
        assertNull(emptyRes)

        // 3. Backend/network failure -> returns Outcome.Failure, NEVER null
        customerMode = "error"
        val errorRes = module.authRepository.loadCustomerForSession("pharm-1")
        assertIs<Outcome.Failure>(errorRes)
    }

    @Test
    fun claimOrCreateCustomerProfileUsesRpcOnlyWithNoFallbackAndNoDefaultAddress() = runTest {
        var rpcShouldFail = false
        val requestedPaths = mutableListOf<String>()
        val rpcBodies = mutableListOf<String>()

        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            requestedPaths += path
            val body = request.body.toByteArray().decodeToString()
            when {
                path.endsWith("/auth/v1/verify") -> jsonRespond(sampleSessionJson)
                path.endsWith("/rest/v1/platform_admins") -> jsonRespond("[]")
                path.endsWith("/rest/v1/rpc/claim_staff_invite") -> jsonRespond("[]")
                path.endsWith("/rest/v1/rpc/claim_or_create_customer_profile") -> {
                    rpcBodies += body
                    if (rpcShouldFail) {
                        jsonRespond("""{"message":"customer_claim_failed"}""", HttpStatusCode.BadRequest)
                    } else {
                        jsonRespond(
                            """
                            {
                              "id": "cust-rpc-1",
                              "pharmacy_id": "pharm-1",
                              "auth_user_id": "auth-user-1",
                              "full_name": "Nour Hassan",
                              "phone": "+201012345678",
                              "created_at": "2025-12-06T00:00:00Z",
                              "updated_at": "2025-12-06T00:00:00Z"
                            }
                            """.trimIndent(),
                        )
                    }
                }
                else -> jsonRespond("[]")
            }
        }

        val module = SupabaseDataModule(
            config = testConfig,
            keyValueStore = InMemoryKeyValueStore(),
            timeProvider = FixedTimeProvider(t0),
            httpEngine = engine,
            defaultPharmacyIdProvider = { "pharm-1" },
        )

        assertIs<Outcome.Success<Session>>(module.authRepository.verifyEmailCode("nour@example.com", "123456"))
        requestedPaths.clear()

        // 1. Success via RPC; no addresses insert or direct customers mutation
        val okRes = assertIs<Outcome.Success<dev.dotp.rx.core.model.Customer>>(
            module.authRepository.claimOrCreateCustomerProfile("pharm-1", "Nour Hassan", "01012345678"),
        ).value
        assertEquals("cust-rpc-1", okRes.id)
        assertNull(okRes.defaultAddressId)
        assertTrue(requestedPaths.any { it.endsWith("/rest/v1/rpc/claim_or_create_customer_profile") })
        assertTrue(requestedPaths.none { it.endsWith("/rest/v1/addresses") })
        val rpcJson = Json.parseToJsonElement(rpcBodies.single()).jsonObject
        assertEquals("pharm-1", rpcJson["p_pharmacy_id"]?.jsonPrimitive?.content)
        assertEquals("Nour Hassan", rpcJson["p_full_name"]?.jsonPrimitive?.content)
        assertEquals("+201012345678", rpcJson["p_phone"]?.jsonPrimitive?.content)

        // 2. RPC error returns Failure directly with NO silent fallback to /rest/v1/customers
        rpcShouldFail = true
        requestedPaths.clear()
        val failRes = module.authRepository.claimOrCreateCustomerProfile("pharm-1", "Nour Hassan", "01012345678")
        assertIs<Outcome.Failure>(failRes)
        assertTrue(requestedPaths.any { it.endsWith("/rest/v1/rpc/claim_or_create_customer_profile") })
        assertTrue(requestedPaths.none { it.endsWith("/rest/v1/customers") })
    }
}
