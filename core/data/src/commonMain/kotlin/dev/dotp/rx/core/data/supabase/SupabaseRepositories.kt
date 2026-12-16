package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ServerErrorCode
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.data.AddressRepository
import dev.dotp.rx.core.data.AuditRepository
import dev.dotp.rx.core.data.CatalogRepository
import dev.dotp.rx.core.data.ConsentRepository
import dev.dotp.rx.core.data.CourierRepository
import dev.dotp.rx.core.data.CustomerRepository
import dev.dotp.rx.core.data.DeliveryZoneRepository
import dev.dotp.rx.core.data.PharmacyAnalyticsRepository
import dev.dotp.rx.core.data.PharmacyRepository
import dev.dotp.rx.core.data.PrescriptionRepository
import dev.dotp.rx.core.data.PushTokenRepository
import dev.dotp.rx.core.data.StaffRepository
import dev.dotp.rx.core.data.SubscriptionRepository
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.OrdersCsvExporter
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.PharmacyReportSummary
import dev.dotp.rx.core.model.PharmacyReports
import dev.dotp.rx.core.model.PharmacySettingsBounds
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.ProductsCsvExporter
import dev.dotp.rx.core.model.PushToken
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order as PostgrestSortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.mapLatest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePharmacyRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : PharmacyRepository {

    override fun observePharmacy(pharmacyId: String): Flow<Pharmacy?> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("pharmacies").select {
                    filter { eq("id", pharmacyId) }
                }.decodeList<PharmacyRow>().firstOrNull { it.deletedAt == null }?.toDomain()
            }.getOrNull()
        }.catch { emit(null) }

    suspend fun findPharmacyBySlug(slug: String): Pharmacy? =
        runCatching {
            client.postgrest.from("pharmacies").select {
                filter { eq("slug", slug.trim().lowercase()) }
            }.decodeList<PharmacyRow>().firstOrNull { it.deletedAt == null }?.toDomain()
        }.getOrNull()

    suspend fun findAnyActivePharmacy(): Pharmacy? =
        runCatching {
            client.postgrest.from("pharmacies").select {
                filter { eq("is_active", true) }
            }.decodeList<PharmacyRow>().firstOrNull { it.deletedAt == null }?.toDomain()
        }.getOrNull()

    override suspend fun upsertPharmacy(pharmacy: Pharmacy): Outcome<Pharmacy> {
        if (!PharmacySettingsBounds.isValidTimeoutMinutes(pharmacy.answerTimeoutMinutes) ||
            !PharmacySettingsBounds.isValidTimeoutMinutes(pharmacy.customerConfirmTimeoutMinutes)
        ) {
            return Outcome.Failure(
                AppError.Validation(
                    "timeout",
                    "Timeout minutes must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES}",
                ),
            )
        }
        return try {
            val saved = client.postgrest.from("pharmacies").upsert(PharmacyRow.fromDomain(pharmacy)) {
                select()
            }.decodeSingle<PharmacyRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseStaffRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : StaffRepository {
    override fun observeStaff(pharmacyId: String): Flow<List<StaffUser>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("staff_users").select {
                    filter { eq("pharmacy_id", pharmacyId) }
                    order("full_name", PostgrestSortOrder.ASCENDING)
                }.decodeList<StaffUserRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upsertStaff(pharmacyId: String, staff: StaffUser): Outcome<StaffUser> {
        return try {
            val saved = client.postgrest.from("staff_users").upsert(
                StaffUserRow.fromDomain(staff.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<StaffUserRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseCustomerRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : CustomerRepository {
    override fun observeCustomers(pharmacyId: String): Flow<List<Customer>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("customers").select {
                    filter { eq("pharmacy_id", pharmacyId) }
                    order("full_name", PostgrestSortOrder.ASCENDING)
                }.decodeList<CustomerRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun getCustomer(pharmacyId: String, customerId: String, viewer: ViewerContext): Outcome<Customer> {
        return try {
            val customer = client.postgrest.from("customers").select {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("id", customerId)
                }
            }.decodeList<CustomerRow>()
                .firstOrNull { it.deletedAt == null }
                ?.toDomain()
                ?: return Outcome.Failure(AppError.NotFound("Customer", customerId, ServerErrorCode.CUSTOMER_NOT_FOUND))
            Outcome.Success(customer)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun upsertCustomer(pharmacyId: String, customer: Customer): Outcome<Customer> {
        return try {
            val saved = client.postgrest.from("customers").upsert(
                CustomerRow.fromDomain(customer.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<CustomerRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseAddressRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : AddressRepository {
    override fun observeAddressesForCustomer(pharmacyId: String, customerId: String): Flow<List<Address>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("addresses").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("customer_id", customerId)
                    }
                }.decodeList<AddressRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upsertAddress(pharmacyId: String, address: Address): Outcome<Address> {
        return try {
            val saved = client.postgrest.from("addresses").upsert(
                AddressRow.fromDomain(address.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<AddressRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun deleteAddress(pharmacyId: String, addressId: String): Outcome<Unit> {
        return try {
            client.postgrest.from("addresses").delete {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("id", addressId)
                }
            }
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(Unit)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseCatalogRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : CatalogRepository {
    override fun observeProducts(pharmacyId: String, query: String?): Flow<List<Product>> {
        val cleanQuery = query?.trim().orEmpty()
        return refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("products").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        if (cleanQuery.isNotEmpty()) {
                            val pattern = "%$cleanQuery%"
                            or {
                                ilike("name_ar", pattern)
                                ilike("name_en", pattern)
                                ilike("active_ingredient", pattern)
                                ilike("barcode", pattern)
                            }
                        }
                    }
                    order("name_en", PostgrestSortOrder.ASCENDING)
                }.decodeList<ProductRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }
    }

    override fun observeProductUnits(pharmacyId: String, productId: String): Flow<List<ProductUnit>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("product_units").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("product_id", productId)
                    }
                }.decodeList<ProductUnitRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upsertProduct(pharmacyId: String, product: Product): Outcome<Product> {
        return try {
            val saved = client.postgrest.from("products").upsert(
                ProductRow.fromDomain(product.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<ProductRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun upsertProductUnit(pharmacyId: String, unit: ProductUnit): Outcome<ProductUnit> {
        return try {
            val saved = client.postgrest.from("product_units").upsert(
                ProductUnitRow.fromDomain(unit.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<ProductUnitRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseDeliveryZoneRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : DeliveryZoneRepository {
    override fun observeZones(pharmacyId: String): Flow<List<DeliveryZone>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("delivery_zones").select {
                    filter { eq("pharmacy_id", pharmacyId) }
                    order("name_en", PostgrestSortOrder.ASCENDING)
                }.decodeList<DeliveryZoneRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upsertZone(pharmacyId: String, zone: DeliveryZone): Outcome<DeliveryZone> {
        return try {
            val saved = client.postgrest.from("delivery_zones").upsert(
                DeliveryZoneRow.fromDomain(zone.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<DeliveryZoneRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseCourierRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : CourierRepository {
    override fun observeCouriers(pharmacyId: String): Flow<List<Courier>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("couriers").select {
                    filter { eq("pharmacy_id", pharmacyId) }
                    order("full_name", PostgrestSortOrder.ASCENDING)
                }.decodeList<CourierRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upsertCourier(pharmacyId: String, courier: Courier): Outcome<Courier> {
        return try {
            val saved = client.postgrest.from("couriers").upsert(
                CourierRow.fromDomain(courier.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<CourierRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePrescriptionRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
    private val idGenerator: UuidV7Generator,
    private val timeProvider: TimeProvider,
) : PrescriptionRepository {

    override fun observePrescriptionsForOrder(pharmacyId: String, orderId: String): Flow<List<Prescription>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("prescriptions").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("order_id", orderId)
                    }
                }.decodeList<PrescriptionRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun upload(
        pharmacyId: String,
        orderId: String,
        customerId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        retainUntil: Instant,
        notes: String?,
    ): Outcome<Prescription> {
        return try {
            val rxId = idGenerator.nextId()
            val storagePath = "private/$pharmacyId/prescriptions/$orderId/$rxId-$fileName"
            val now = timeProvider.now()
            val row = PrescriptionRow(
                id = rxId,
                pharmacyId = pharmacyId,
                orderId = orderId,
                customerId = customerId,
                storagePath = storagePath,
                mimeType = mimeType,
                retainUntil = retainUntil.toString(),
                notes = notes,
                createdAt = now.toString(),
                updatedAt = now.toString(),
            )
            val saved = client.postgrest.from("prescriptions").insert(row) {
                select()
            }.decodeSingle<PrescriptionRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun getSignedUrl(
        pharmacyId: String,
        prescriptionId: String,
        viewer: ViewerContext,
        reason: String?,
    ): Outcome<String> {
        if (viewer.isPlatformAdmin && reason.isNullOrBlank()) {
            return Outcome.Failure(
                AppError.Validation(
                    field = "reason",
                    message = "Platform admin must provide a non-blank reason to view a prescription",
                    serverCode = ServerErrorCode.REASON_REQUIRED,
                ),
            )
        }
        return try {
            val res = client.postgrest.rpc(
                function = "get_prescription_signed_url",
                parameters = buildJsonObject {
                    put("p_prescription_id", prescriptionId)
                    reason?.takeIf { it.isNotBlank() }?.let { put("p_reason", it.trim()) }
                },
            )
            val url = extractSignedUrl(res.data)
                ?: return Outcome.Failure(AppError.Unexpected("Missing signed prescription URL"))
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(url)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    private fun extractSignedUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        return runCatching {
            when (val elem = SupabaseJson.parseToJsonElement(trimmed)) {
                is JsonPrimitive -> elem.contentOrNull
                is JsonObject -> (elem["signed_url"] as? JsonPrimitive)?.contentOrNull
                    ?: (elem["signedUrl"] as? JsonPrimitive)?.contentOrNull
                    ?: (elem["url"] as? JsonPrimitive)?.contentOrNull
                else -> null
            }
        }.getOrNull() ?: trimmed.trim('"')
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseAuditRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : AuditRepository {
    override fun observe(pharmacyId: String): Flow<List<AuditEntry>> =
        refreshSignal.mapLatest {
            runCatching {
                fetchList(pharmacyId)
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun fetchAudit(pharmacyId: String, viewer: ViewerContext): Outcome<List<AuditEntry>> {
        return try {
            Outcome.Success(fetchList(pharmacyId))
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun record(entry: AuditEntry): Outcome<AuditEntry> {
        return try {
            val saved = client.postgrest.from("audit_log").insert(AuditEntryRow.fromDomain(entry)) {
                select()
            }.decodeSingle<AuditEntryRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    private suspend fun fetchList(pharmacyId: String): List<AuditEntry> =
        client.postgrest.from("audit_log").select {
            filter { eq("pharmacy_id", pharmacyId) }
            order("created_at", PostgrestSortOrder.DESCENDING)
        }.decodeList<AuditEntryRow>().map { it.toDomain() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseConsentRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : ConsentRepository {
    override fun observeConsentsForCustomer(pharmacyId: String, customerId: String): Flow<List<Consent>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("consents").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("customer_id", customerId)
                    }
                    order("granted_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<ConsentRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun recordConsent(pharmacyId: String, consent: Consent): Outcome<Consent> {
        return try {
            val saved = client.postgrest.from("consents").upsert(
                ConsentRow.fromDomain(consent.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<ConsentRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseSubscriptionRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : SubscriptionRepository {
    override fun observeSubscription(pharmacyId: String): Flow<Subscription?> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("subscriptions").select {
                    filter { eq("pharmacy_id", pharmacyId) }
                }.decodeList<SubscriptionRow>().firstOrNull { it.deletedAt == null }?.toDomain()
            }.getOrNull()
        }.catch { emit(null) }

    override suspend fun upsertSubscription(pharmacyId: String, subscription: Subscription): Outcome<Subscription> {
        return try {
            val saved = client.postgrest.from("subscriptions").upsert(
                SubscriptionRow.fromDomain(subscription.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<SubscriptionRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePushTokenRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : PushTokenRepository {
    override fun observeTokensForUser(pharmacyId: String, userId: String): Flow<List<PushToken>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("push_tokens").select {
                    filter {
                        eq("pharmacy_id", pharmacyId)
                        eq("user_id", userId)
                    }
                }.decodeList<PushTokenRow>().filter { it.deletedAt == null }.map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun registerToken(pharmacyId: String, token: PushToken): Outcome<PushToken> {
        return try {
            val saved = client.postgrest.from("push_tokens").upsert(
                PushTokenRow.fromDomain(token.copy(pharmacyId = pharmacyId)),
            ) {
                select()
            }.decodeSingle<PushTokenRow>().toDomain()
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun deactivateToken(pharmacyId: String, tokenId: String): Outcome<Unit> {
        return try {
            client.postgrest.from("push_tokens").update(
                buildJsonObject { put("is_active", false) },
            ) {
                filter {
                    eq("pharmacy_id", pharmacyId)
                    eq("id", tokenId)
                }
            }
            refreshSignal.value = refreshSignal.value + 1L
            Outcome.Success(Unit)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}

class SupabasePharmacyAnalyticsRepository(
    private val client: SupabaseClient,
    private val timeProvider: TimeProvider,
    private val idGenerator: UuidV7Generator,
    private val auditRepository: AuditRepository,
) : PharmacyAnalyticsRepository {

    override suspend fun computeReport(
        pharmacyId: String,
        window: ReportWindow,
        viewer: ViewerContext,
    ): Outcome<PharmacyReportSummary> {
        return try {
            val orders = client.postgrest.from("orders").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<OrderRow>().map { it.toDomain() }

            val items = client.postgrest.from("order_items").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<OrderItemRow>().map { it.toDomain() }.groupBy { it.orderId }

            val events = client.postgrest.from("order_events").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<OrderEventRow>().map { it.toDomain() }

            Outcome.Success(
                PharmacyReports.compute(
                    orders = orders,
                    orderItems = items,
                    events = events,
                    window = window,
                    now = timeProvider.now(),
                ),
            )
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun exportOrdersCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String> {
        return try {
            val orders = client.postgrest.from("orders").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<OrderRow>().filter { it.deletedAt == null }.map { it.toDomain() }

            val customers = orders.associate { order ->
                order.customerId to order.customerPhoneSnapshot.orEmpty()
            }
            val itemCounts = client.postgrest.from("order_items").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<OrderItemRow>()
                .filter { it.deletedAt == null }
                .groupBy { it.orderId }
                .mapValues { it.value.size }

            val csv = OrdersCsvExporter.export(orders, customers, itemCounts)
            auditRepository.record(
                AuditEntry(
                    id = idGenerator.nextId(),
                    pharmacyId = pharmacyId,
                    actorId = viewer.userId,
                    actorRole = viewer.role,
                    action = AuditAction.EXPORT_DATA,
                    targetType = "export",
                    targetId = "orders_csv",
                    metadata = mapOf("count" to orders.size),
                    createdAt = timeProvider.now(),
                ),
            )
            Outcome.Success(csv)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun exportProductsCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String> {
        return try {
            val products = client.postgrest.from("products").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<ProductRow>().filter { it.deletedAt == null }.map { it.toDomain() }

            val units = client.postgrest.from("product_units").select {
                filter { eq("pharmacy_id", pharmacyId) }
            }.decodeList<ProductUnitRow>().filter { it.deletedAt == null }.map { it.toDomain() }

            val csv = ProductsCsvExporter.export(products, units)
            auditRepository.record(
                AuditEntry(
                    id = idGenerator.nextId(),
                    pharmacyId = pharmacyId,
                    actorId = viewer.userId,
                    actorRole = viewer.role,
                    action = AuditAction.EXPORT_DATA,
                    targetType = "export",
                    targetId = "products_csv",
                    metadata = mapOf("count" to products.size),
                    createdAt = timeProvider.now(),
                ),
            )
            Outcome.Success(csv)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}
