package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ServerErrorCode
import dev.dotp.rx.core.data.PlatformRepository
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Pharmacy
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePlatformRepository(
    private val client: SupabaseClient,
    private val refreshSignal: MutableStateFlow<Long>,
) : PlatformRepository {

    private fun bumpRefresh() {
        refreshSignal.value = refreshSignal.value + 1L
    }

    override fun observeAllPharmacies(): Flow<List<Pharmacy>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("pharmacies").select {
                    order("name_ar", PostgrestSortOrder.ASCENDING)
                }.decodeList<PharmacyRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override fun observeAllSubscriptions(): Flow<List<Subscription>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("subscriptions").select()
                    .decodeList<SubscriptionRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override fun observeAllCustomers(): Flow<List<Customer>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("customers").select {
                    order("full_name", PostgrestSortOrder.ASCENDING)
                }.decodeList<CustomerRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override fun observeOrdersAcrossPharmacies(statusFilter: OrderStatus?): Flow<List<Order>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("orders").select {
                    if (statusFilter != null) {
                        filter { eq("status", statusFilter.code) }
                    }
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<OrderRow>()
                    .filter { it.deletedAt == null }
                    .map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override fun observePlatformAudit(): Flow<List<AuditEntry>> =
        refreshSignal.mapLatest {
            runCatching {
                client.postgrest.from("audit_log").select {
                    order("created_at", PostgrestSortOrder.DESCENDING)
                }.decodeList<AuditEntryRow>()
                    .map { it.toDomain() }
            }.getOrElse { emptyList() }
        }.catch { emit(emptyList()) }

    override suspend fun createPharmacy(
        pharmacy: Pharmacy,
        ownerStaff: StaffUser,
        defaultZone: DeliveryZone,
        subscription: Subscription,
    ): Outcome<Pharmacy> {
        return try {
            val res = client.postgrest.rpc(
                function = "create_pharmacy",
                parameters = buildJsonObject {
                    put("p_pharmacy_id", pharmacy.id)
                    put("p_slug", pharmacy.slug.trim().lowercase())
                    put("p_name_ar", pharmacy.nameAr)
                    put("p_name_en", pharmacy.nameEn)
                    put("p_phone", pharmacy.phone)
                    put("p_address_line", pharmacy.addressLine)
                    pharmacy.instaPayHandle?.let { put("p_instapay_handle", it) }
                    put("p_owner_name", ownerStaff.fullName)
                    put("p_owner_phone", ownerStaff.phone)
                    ownerStaff.email?.let { put("p_owner_email", it) }
                    put("p_zone_name_ar", defaultZone.nameAr)
                    put("p_zone_name_en", defaultZone.nameEn)
                    put("p_zone_fee_piastres", defaultZone.feePiastres)
                    put("p_zone_estimated_minutes", defaultZone.estimatedMinutes)
                    put("p_plan", subscription.plan)
                },
            )
            val created = runCatching {
                SupabaseJson.decodeFromString(PharmacyRow.serializer(), res.data).toDomain()
            }.getOrNull() ?: pharmacy
            bumpRefresh()
            Outcome.Success(created)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun updatePharmacy(pharmacy: Pharmacy): Outcome<Pharmacy> {
        return try {
            val saved = client.postgrest.from("pharmacies").upsert(PharmacyRow.fromDomain(pharmacy)) {
                select()
            }.decodeSingle<PharmacyRow>().toDomain()
            bumpRefresh()
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun setSubscription(
        pharmacyId: String,
        subscription: Subscription,
        viewer: ViewerContext,
        reason: String?,
    ): Outcome<Subscription> {
        if (!viewer.isPlatformAdmin) {
            return Outcome.Failure(AppError.Forbidden("Only platform admin can update subscriptions", ServerErrorCode.FORBIDDEN))
        }
        return try {
            val res = client.postgrest.rpc(
                function = "set_subscription",
                parameters = buildJsonObject {
                    put("p_pharmacy_id", pharmacyId)
                    put("p_plan", subscription.plan)
                    put("p_status", subscription.status.code)
                    put("p_valid_until", subscription.validUntil.toString())
                    subscription.graceUntil?.let { put("p_grace_until", it.toString()) }
                    reason?.takeIf { it.isNotBlank() }?.let { put("p_reason", it.trim()) }
                },
            )
            val saved = runCatching {
                SupabaseJson.decodeFromString(SubscriptionRow.serializer(), res.data).toDomain()
            }.getOrNull() ?: subscription
            bumpRefresh()
            Outcome.Success(saved)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun recordManualPayment(
        pharmacyId: String,
        amountPiastres: Long,
        reference: String,
        viewer: ViewerContext,
        notes: String?,
    ): Outcome<Unit> {
        if (!viewer.isPlatformAdmin) {
            return Outcome.Failure(AppError.Forbidden("Only platform admin can record manual payments", ServerErrorCode.FORBIDDEN))
        }
        return try {
            client.postgrest.rpc(
                function = "record_manual_payment",
                parameters = buildJsonObject {
                    put("p_pharmacy_id", pharmacyId)
                    put("p_amount_piastres", amountPiastres)
                    put("p_reference", reference.trim())
                    notes?.takeIf { it.isNotBlank() }?.let { put("p_notes", it.trim()) }
                },
            )
            bumpRefresh()
            Outcome.Success(Unit)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    override suspend fun getCustomerAcrossPharmacies(customerId: String, viewer: ViewerContext): Outcome<Customer> =
        adminViewCustomer(customerId = customerId, reason = "Platform admin customer inspection")

    suspend fun adminViewOrder(orderId: String, reason: String): Outcome<Order> {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return Outcome.Failure(
                AppError.Validation(
                    field = "reason",
                    message = "A non-blank reason is required to inspect an order",
                    serverCode = ServerErrorCode.REASON_REQUIRED,
                ),
            )
        }
        return try {
            val res = client.postgrest.rpc(
                function = "admin_view_order",
                parameters = buildJsonObject {
                    put("p_order_id", orderId)
                    put("p_reason", cleanReason)
                },
            )
            val order = SupabaseJson.decodeFromString(OrderRow.serializer(), res.data).toDomain()
            bumpRefresh()
            Outcome.Success(order)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }

    suspend fun adminViewCustomer(customerId: String, reason: String): Outcome<Customer> {
        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return Outcome.Failure(
                AppError.Validation(
                    field = "reason",
                    message = "A non-blank reason is required to inspect a customer",
                    serverCode = ServerErrorCode.REASON_REQUIRED,
                ),
            )
        }
        return try {
            val res = client.postgrest.rpc(
                function = "admin_view_customer",
                parameters = buildJsonObject {
                    put("p_customer_id", customerId)
                    put("p_reason", cleanReason)
                },
            )
            val customer = SupabaseJson.decodeFromString(CustomerRow.serializer(), res.data).toDomain()
            bumpRefresh()
            Outcome.Success(customer)
        } catch (t: Throwable) {
            Outcome.Failure(SupabaseErrorMapper.map(t))
        }
    }
}
