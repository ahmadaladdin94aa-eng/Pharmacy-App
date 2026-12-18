package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.EmailValidator
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.PhoneValidator
import dev.dotp.rx.core.common.SearchText
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderEvent
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Payment
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.OrdersCsvExporter
import dev.dotp.rx.core.model.PharmacyReportSummary
import dev.dotp.rx.core.model.PharmacyReports
import dev.dotp.rx.core.model.PharmacySettingsBounds
import dev.dotp.rx.core.model.ProductsCsvExporter
import dev.dotp.rx.core.model.PushToken
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionDecision
import dev.dotp.rx.core.model.SubscriptionRules
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class InMemoryAuthRepository(
    private val server: FakeServer,
) : AuthRepository {
    private val pendingPhones = mutableSetOf<String>()
    private val pendingEmails = mutableSetOf<String>()
    private val emailUserIds = mutableMapOf<String, String>()

    override val session: Flow<Session?> = server.sessionFlow

    override suspend fun requestOtp(phone: String): Outcome<Unit> {
        if (phone.isBlank()) {
            return Outcome.Failure(AppError.Validation("phone", "Phone number is required"))
        }
        pendingPhones += phone.trim()
        return Outcome.Success(Unit)
    }

    override suspend fun verifyOtp(phone: String, code: String): Outcome<Session> {
        val cleanPhone = phone.trim()
        if (cleanPhone.isEmpty() || code.isBlank()) {
            return Outcome.Failure(AppError.Validation("code", "Phone and verification code are required"))
        }
        val staffMatch = server.staffFlow.value.values.firstOrNull {
            it.phone == cleanPhone && it.deletedAt == null && it.isActive
        }
        val courierMatch = if (staffMatch == null) {
            server.couriersFlow.value.values.firstOrNull {
                it.phone == cleanPhone && it.deletedAt == null && it.isActive
            }
        } else {
            null
        }
        val customerMatch = server.customersFlow.value.values.firstOrNull {
            it.phone == cleanPhone && it.deletedAt == null
        }
        val isPlatformAdmin = cleanPhone == DemoSeed.PLATFORM_ADMIN_PHONE
        val created = when {
            isPlatformAdmin -> Session(
                userId = "platform-admin",
                role = null,
                pharmacyId = null,
                isPlatformAdmin = true,
                email = DemoSeed.PLATFORM_ADMIN_EMAIL,
            )
            staffMatch != null -> Session(
                userId = staffMatch.id,
                role = staffMatch.role,
                pharmacyId = staffMatch.pharmacyId,
                email = staffMatch.email,
            )
            courierMatch != null -> Session(
                userId = courierMatch.staffUserId ?: courierMatch.id,
                role = StaffRole.COURIER,
                pharmacyId = courierMatch.pharmacyId,
            )
            customerMatch != null -> Session(
                userId = customerMatch.id,
                role = null,
                pharmacyId = customerMatch.pharmacyId,
            )
            else -> Session(
                userId = server.idGenerator.nextId(),
                role = null,
                pharmacyId = null,
            )
        }
        pendingPhones.remove(cleanPhone)
        server.sessionFlow.value = created
        return Outcome.Success(created)
    }

    override suspend fun sendEmailCode(email: String): Outcome<Unit> {
        val normalized = EmailValidator.normalize(email)
            ?: return Outcome.Failure(AppError.Validation("email", "Enter a valid email address"))
        pendingEmails += normalized
        return Outcome.Success(Unit)
    }

    override suspend fun verifyEmailCode(email: String, code: String): Outcome<Session> {
        val normalized = EmailValidator.normalize(email)
            ?: return Outcome.Failure(AppError.Validation("email", "Enter a valid email address"))
        val cleanCode = code.trim()
        if (cleanCode.length != AuthConstants.EMAIL_OTP_LENGTH || cleanCode != "123456") {
            return Outcome.Failure(AppError.Validation("code", "Invalid 6-digit verification code"))
        }
        val staffMatch = server.staffFlow.value.values.firstOrNull {
            it.email?.trim()?.lowercase() == normalized && it.deletedAt == null && it.isActive
        }
        val isPlatformAdmin = normalized == DemoSeed.PLATFORM_ADMIN_EMAIL
        val stableUid = emailUserIds[normalized]
        val customerMatch = if (normalized == DemoSeed.DEMO_CUSTOMER_EMAIL) {
            server.customersFlow.value.values.firstOrNull { it.phone == "+201000000099" && it.deletedAt == null }
        } else if (stableUid != null) {
            server.customersFlow.value.values.firstOrNull {
                (it.id == stableUid || it.authUserId == stableUid) && it.deletedAt == null
            }
        } else {
            null
        }
        val created = when {
            isPlatformAdmin -> Session(
                userId = "platform-admin",
                role = null,
                pharmacyId = null,
                isPlatformAdmin = true,
                email = normalized,
            )
            staffMatch != null -> Session(
                userId = staffMatch.id,
                role = staffMatch.role,
                pharmacyId = staffMatch.pharmacyId,
                email = normalized,
            )
            customerMatch != null -> Session(
                userId = customerMatch.id,
                role = null,
                pharmacyId = customerMatch.pharmacyId,
                email = normalized,
            )
            else -> Session(
                userId = emailUserIds.getOrPut(normalized) { server.idGenerator.nextId() },
                role = null,
                pharmacyId = null,
                email = normalized,
            )
        }
        pendingEmails.remove(normalized)
        server.sessionFlow.value = created
        return Outcome.Success(created)
    }

    override suspend fun signInWithGoogle(idToken: String, rawNonce: String): Outcome<Session> {
        if (idToken.isBlank() || rawNonce.isBlank()) {
            return Outcome.Failure(AppError.Validation("idToken", "Google ID token and nonce are required"))
        }
        return Outcome.Failure(
            AppError.Validation("google", "Google Sign-In is only available when connected to Supabase"),
        )
    }

    override suspend fun claimOrCreateCustomerProfile(
        pharmacyId: String,
        fullName: String,
        phone: String,
    ): Outcome<Customer> = server.mutex.withLock {
        val currentSession = server.sessionFlow.value
            ?: return@withLock Outcome.Failure(AppError.Unauthorized("Not authenticated"))
        val cleanName = fullName.trim().ifEmpty { "Customer" }
        val normalizedPhone = PhoneValidator.normalizeEgyptianMobile(phone)
            ?: return@withLock Outcome.Failure(AppError.Validation("phone", "Invalid Egyptian mobile number"))
        val now = server.timeProvider.now()
        val existing = server.customersFlow.value.values.firstOrNull {
            it.pharmacyId == pharmacyId &&
                it.deletedAt == null &&
                (it.id == currentSession.userId || it.authUserId == currentSession.userId || it.phone == normalizedPhone)
        }
        val stored = existing?.copy(
            authUserId = existing.authUserId ?: currentSession.userId,
            fullName = cleanName,
            phone = normalizedPhone,
            updatedAt = now,
        ) ?: Customer(
            id = currentSession.userId.ifBlank { server.idGenerator.nextId() },
            pharmacyId = pharmacyId,
            authUserId = currentSession.userId,
            fullName = cleanName,
            phone = normalizedPhone,
            createdAt = now,
            updatedAt = now,
        )
        currentSession.email?.trim()?.lowercase()?.let { email ->
            emailUserIds[email] = stored.authUserId ?: stored.id
        }
        server.customersFlow.value = server.customersFlow.value + (stored.id to stored)
        server.sessionFlow.value = currentSession.copy(userId = stored.id, pharmacyId = pharmacyId)
        Outcome.Success(stored)
    }

    override suspend fun claimStaffInvite(): Outcome<StaffUser?> = server.mutex.withLock {
        val currentSession = server.sessionFlow.value
            ?: return@withLock Outcome.Failure(AppError.Unauthorized("Not authenticated"))
        val sessionEmail = currentSession.email?.trim()?.lowercase()
        val staffMatch = server.staffFlow.value.values.firstOrNull { staff ->
            staff.deletedAt == null && staff.isActive && (
                staff.id == currentSession.userId ||
                    staff.authUserId == currentSession.userId ||
                    (sessionEmail != null && staff.email?.trim()?.lowercase() == sessionEmail)
                )
        }
        if (staffMatch != null) {
            val linked = staffMatch.copy(
                authUserId = staffMatch.authUserId ?: currentSession.userId,
                updatedAt = server.timeProvider.now(),
            )
            server.staffFlow.value = server.staffFlow.value + (linked.id to linked)
            server.sessionFlow.value = currentSession.copy(
                userId = linked.id,
                role = linked.role,
                pharmacyId = linked.pharmacyId,
            )
            Outcome.Success(linked)
        } else {
            Outcome.Success(null)
        }
    }

    override suspend fun signOut(): Outcome<Unit> {
        server.sessionFlow.value = null
        return Outcome.Success(Unit)
    }
}

class InMemoryPharmacyRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : PharmacyRepository {
    override fun observePharmacy(pharmacyId: String): Flow<Pharmacy?> =
        server.pharmaciesFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                null
            } else {
                map[pharmacyId]?.takeIf { it.deletedAt == null }
            }
        }

    override suspend fun upsertPharmacy(pharmacy: Pharmacy): Outcome<Pharmacy> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacy.id)?.let { return@withLock Outcome.Failure(it) }
        server.enforceSessionPermission(pharmacy.id, Permission.EDIT_PHARMACY_SETTINGS)?.let { return@withLock Outcome.Failure(it) }
        if (!PharmacySettingsBounds.isValidTimeoutMinutes(pharmacy.answerTimeoutMinutes) ||
            !PharmacySettingsBounds.isValidTimeoutMinutes(pharmacy.customerConfirmTimeoutMinutes)
        ) {
            return@withLock Outcome.Failure(
                AppError.Validation(
                    "timeout",
                    "Timeout minutes must be between ${PharmacySettingsBounds.MIN_TIMEOUT_MINUTES} and ${PharmacySettingsBounds.MAX_TIMEOUT_MINUTES}",
                ),
            )
        }
        val now = server.timeProvider.now()
        val stored = pharmacy.copy(updatedAt = now)
        server.pharmaciesFlow.value = server.pharmaciesFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryStaffRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : StaffRepository {
    override fun observeStaff(pharmacyId: String): Flow<List<StaffUser>> =
        server.staffFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override suspend fun upsertStaff(pharmacyId: String, staff: StaffUser): Outcome<StaffUser> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.enforceSessionPermission(pharmacyId, Permission.MANAGE_STAFF)?.let { return@withLock Outcome.Failure(it) }
        if (staff.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Staff pharmacyId mismatch"))
        }

        val session = server.sessionFlow.value
        if (session != null && session.userId == staff.id && !staff.isActive) {
            return@withLock Outcome.Failure(AppError.Forbidden("Cannot deactivate your own staff account"))
        }

        val activeOwners = server.staffFlow.value.values.filter {
            it.pharmacyId == pharmacyId && it.deletedAt == null && it.isActive && it.role == StaffRole.OWNER
        }
        val isTargetCurrentOwner = activeOwners.any { it.id == staff.id }
        if (isTargetCurrentOwner) {
            val willRemainActiveOwner = staff.isActive && staff.role == StaffRole.OWNER && staff.deletedAt == null
            if (!willRemainActiveOwner && activeOwners.size <= 1) {
                return@withLock Outcome.Failure(AppError.Forbidden("Cannot deactivate or demote the last active OWNER"))
            }
        }

        val stored = staff.copy(updatedAt = server.timeProvider.now())
        server.staffFlow.value = server.staffFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryCustomerRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : CustomerRepository {
    override fun observeCustomers(pharmacyId: String): Flow<List<Customer>> =
        server.customersFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override suspend fun getCustomer(
        pharmacyId: String,
        customerId: String,
        viewer: ViewerContext,
    ): Outcome<Customer> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }

        val customer = server.customersFlow.value[customerId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Customer", customerId))

        if (!viewer.isPlatformAdmin && viewer.role != null) {
            val allowed = when (viewer.role) {
                StaffRole.COURIER -> {
                    val courierIds = server.actorCourierIds(pharmacyId, viewer.userId)
                    Permissions.allows(viewer.role, Permission.VIEW_ASSIGNED_DELIVERIES) &&
                        server.ordersFlow.value.values.any { order ->
                            order.pharmacyId == pharmacyId &&
                                order.deletedAt == null &&
                                order.customerId == customerId &&
                                order.courierId != null &&
                                order.courierId in courierIds
                        }
                }
                else -> Permissions.allows(viewer.role, Permission.VIEW_CUSTOMERS)
            }
            if (!allowed) {
                return@withLock Outcome.Failure(
                    AppError.Forbidden("Role ${viewer.role.code} cannot view customer $customerId"),
                )
            }
        }

        server.appendAuditLocked(
            server.buildAuditEntry(
                pharmacyId = pharmacyId,
                viewer = viewer,
                action = AuditAction.VIEW_CUSTOMER,
                targetType = "customer",
                targetId = customerId,
                metadata = if (viewer.isPlatformAdmin) {
                    mapOf("platformAdmin" to true)
                } else {
                    mapOf("staffRole" to viewer.role?.code)
                },
            ),
        )
        Outcome.Success(customer)
    }

    override suspend fun upsertCustomer(pharmacyId: String, customer: Customer): Outcome<Customer> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (customer.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Customer pharmacyId mismatch"))
        }
        val stored = customer.copy(updatedAt = server.timeProvider.now())
        server.customersFlow.value = server.customersFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryAddressRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : AddressRepository {
    override fun observeAddressesForCustomer(pharmacyId: String, customerId: String): Flow<List<Address>> =
        server.addressesFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.customerId == customerId &&
                        it.deletedAt == null
                }
            }
        }

    override suspend fun upsertAddress(pharmacyId: String, address: Address): Outcome<Address> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (address.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Address pharmacyId mismatch"))
        }
        val stored = address.copy(updatedAt = server.timeProvider.now())
        server.addressesFlow.value = server.addressesFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }

    override suspend fun deleteAddress(pharmacyId: String, addressId: String): Outcome<Unit> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        val existing = server.addressesFlow.value[addressId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Address", addressId))
        val now = server.timeProvider.now()
        server.addressesFlow.value = server.addressesFlow.value + (
            addressId to existing.copy(deletedAt = now, updatedAt = now)
            )
        Outcome.Success(Unit)
    }
}

class InMemoryCatalogRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : CatalogRepository {
    override fun observeProducts(pharmacyId: String, query: String?): Flow<List<Product>> {
        val normalizedQuery = query?.let(SearchText::normalize).orEmpty()
        return server.productsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values
                    .asSequence()
                    .filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
                    .filter { product ->
                        if (normalizedQuery.isEmpty()) {
                            true
                        } else {
                            SearchText.normalize(product.nameAr).contains(normalizedQuery) ||
                                SearchText.normalize(product.nameEn).contains(normalizedQuery) ||
                                (product.activeIngredient?.let(SearchText::normalize)?.contains(normalizedQuery) == true) ||
                                (product.barcode?.let(SearchText::normalize)?.contains(normalizedQuery) == true)
                        }
                    }
                    .toList()
            }
        }
    }

    override fun observeProductUnits(pharmacyId: String, productId: String): Flow<List<ProductUnit>> =
        server.productUnitsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.productId == productId &&
                        it.deletedAt == null
                }
            }
        }

    override suspend fun upsertProduct(pharmacyId: String, product: Product): Outcome<Product> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.enforceCatalogEditPermission(pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (product.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Product pharmacyId mismatch"))
        }
        val stored = product.copy(updatedAt = server.timeProvider.now())
        server.productsFlow.value = server.productsFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }

    override suspend fun upsertProductUnit(pharmacyId: String, unit: ProductUnit): Outcome<ProductUnit> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.enforceCatalogEditPermission(pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (unit.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "ProductUnit pharmacyId mismatch"))
        }
        val stored = unit.copy(updatedAt = server.timeProvider.now())
        server.productUnitsFlow.value = server.productUnitsFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryDeliveryZoneRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : DeliveryZoneRepository {
    override fun observeZones(pharmacyId: String): Flow<List<DeliveryZone>> =
        server.zonesFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override suspend fun upsertZone(pharmacyId: String, zone: DeliveryZone): Outcome<DeliveryZone> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.enforceSessionPermission(pharmacyId, Permission.MANAGE_ZONES_COURIERS)?.let { return@withLock Outcome.Failure(it) }
        if (zone.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "DeliveryZone pharmacyId mismatch"))
        }
        val stored = zone.copy(updatedAt = server.timeProvider.now())
        server.zonesFlow.value = server.zonesFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryCourierRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : CourierRepository {
    override fun observeCouriers(pharmacyId: String): Flow<List<Courier>> =
        server.couriersFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override suspend fun upsertCourier(pharmacyId: String, courier: Courier): Outcome<Courier> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.enforceSessionPermission(pharmacyId, Permission.MANAGE_ZONES_COURIERS)?.let { return@withLock Outcome.Failure(it) }
        if (courier.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Courier pharmacyId mismatch"))
        }
        val stored = courier.copy(updatedAt = server.timeProvider.now())
        server.couriersFlow.value = server.couriersFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryOrderRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : OrderRepository {

    override fun observeOrdersForCustomer(pharmacyId: String, customerId: String): Flow<List<Order>> =
        server.ordersFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.customerId == customerId &&
                        it.deletedAt == null
                }
            }
        }

    override fun observeOrdersForPharmacy(pharmacyId: String, statusFilter: OrderStatus?): Flow<List<Order>> =
        server.ordersFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.deletedAt == null &&
                        (statusFilter == null || it.status == statusFilter)
                }
            }
        }

    override fun observeOrder(pharmacyId: String, orderId: String): Flow<Order?> =
        server.ordersFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                null
            } else {
                map[orderId]?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override fun observeOrderItems(pharmacyId: String, orderId: String): Flow<List<OrderItem>> =
        server.orderItemsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map[orderId].orEmpty().filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override fun observeEvents(pharmacyId: String, orderId: String): Flow<List<OrderEvent>> =
        server.orderEventsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map[orderId].orEmpty().filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override fun observeProjection(pharmacyId: String, orderId: String): Flow<OrderProjection> =
        server.orderProjectionsFlow.map { map ->
            val order = server.ordersFlow.value[orderId]
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId ||
                order == null ||
                order.pharmacyId != pharmacyId ||
                order.deletedAt != null
            ) {
                OrderProjection(
                    status = null,
                    paymentStatus = PaymentStatus.PENDING,
                    expiresAt = null,
                    conflicts = emptyList(),
                )
            } else {
                map[orderId] ?: OrderProjection(
                    status = null,
                    paymentStatus = PaymentStatus.PENDING,
                    expiresAt = null,
                    conflicts = emptyList(),
                )
            }
        }

    override fun observePayment(pharmacyId: String, orderId: String): Flow<Payment?> =
        server.paymentsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                null
            } else {
                map.values.firstOrNull {
                    it.pharmacyId == pharmacyId &&
                        it.orderId == orderId &&
                        it.deletedAt == null
                }
            }
        }

    override suspend fun getOrder(
        pharmacyId: String,
        orderId: String,
        viewer: ViewerContext,
    ): Outcome<Order> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }

        val order = server.ordersFlow.value[orderId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Order", orderId))

        if (!viewer.isPlatformAdmin && viewer.role != null) {
            val permission = if (viewer.role == StaffRole.COURIER) {
                Permission.VIEW_ASSIGNED_DELIVERIES
            } else {
                Permission.VIEW_ORDERS
            }
            val allowed = Permissions.allowsAssignedDeliveryAction(
                role = viewer.role,
                orderCourierId = order.courierId,
                actorCourierIds = server.actorCourierIds(pharmacyId, viewer.userId),
                permission = permission,
            )
            if (!allowed) {
                return@withLock Outcome.Failure(
                    AppError.Forbidden("Role ${viewer.role.code} cannot view order $orderId"),
                )
            }
        }

        if (viewer.isPlatformAdmin) {
            server.appendAuditLocked(
                server.buildAuditEntry(
                    pharmacyId = pharmacyId,
                    viewer = viewer,
                    action = AuditAction.ADMIN_VIEW_ORDER,
                    targetType = "order",
                    targetId = orderId,
                    metadata = mapOf("platformAdmin" to true),
                ),
            )
        }
        Outcome.Success(order)
    }

    override suspend fun createOrder(
        pharmacyId: String,
        order: Order,
        items: List<OrderItem>,
        actorId: String,
        autoSubmit: Boolean,
    ): Outcome<Order> = server.createOrderInternal(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        order = order,
        items = items,
        actorId = actorId,
        autoSubmit = autoSubmit,
    )

    override suspend fun submit(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runStatusCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = OrderStatus.SENT,
            actor = Actor.CUSTOMER,
            actorId = actorId,
            note = note,
        )

    override suspend fun startReview(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runStatusCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = OrderStatus.UNDER_REVIEW,
            actor = Actor.STAFF,
            actorId = actorId,
            note = note,
        )

    override suspend fun proposeQuote(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        updatedItems: List<OrderItem>,
        deliveryFeePiastres: Long?,
        note: String?,
    ): Outcome<Order> = server.runStatusCommand(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        orderId = orderId,
        target = OrderStatus.AWAITING_CUSTOMER,
        actor = Actor.STAFF,
        actorId = actorId,
        note = note,
        updatedItems = updatedItems,
        deliveryFeePiastres = deliveryFeePiastres,
    )

    override suspend fun customerConfirm(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        itemDecisions: Map<String, CustomerDecision>,
        note: String?,
    ): Outcome<Order> = server.runStatusCommand(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        orderId = orderId,
        target = OrderStatus.PREPARING,
        actor = Actor.CUSTOMER,
        actorId = actorId,
        note = note,
        itemDecisions = itemDecisions,
    )

    override suspend fun requestRequote(
        pharmacyId: String,
        orderId: String,
        actor: Actor,
        actorId: String,
        note: String?,
    ): Outcome<Order> = server.runStatusCommand(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        orderId = orderId,
        target = OrderStatus.UNDER_REVIEW,
        actor = actor,
        actorId = actorId,
        note = note,
    )

    override suspend fun startDelivery(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        courierId: String?,
        note: String?,
    ): Outcome<Order> = server.runStatusCommand(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        orderId = orderId,
        target = OrderStatus.OUT_FOR_DELIVERY,
        actor = Actor.STAFF,
        actorId = actorId,
        note = note,
        courierId = courierId,
    )

    override suspend fun markDelivered(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runStatusCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = OrderStatus.DELIVERED,
            actor = Actor.STAFF,
            actorId = actorId,
            note = note,
        )

    override suspend fun cancel(
        pharmacyId: String,
        orderId: String,
        actor: Actor,
        actorId: String,
        note: String?,
    ): Outcome<Order> {
        val target = when (actor) {
            Actor.CUSTOMER -> OrderStatus.CANCELLED_BY_CUSTOMER
            Actor.STAFF -> OrderStatus.CANCELLED_BY_PHARMACY
            Actor.SYSTEM -> return Outcome.Failure(AppError.Validation("actor", "SYSTEM cannot cancel; use expiry job"))
        }
        return server.runStatusCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = target,
            actor = actor,
            actorId = actorId,
            note = note,
        )
    }

    override suspend fun reject(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runStatusCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = OrderStatus.REJECTED,
            actor = Actor.STAFF,
            actorId = actorId,
            note = note,
        )

    override suspend fun submitPayment(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        referenceCode: String?,
        note: String?,
    ): Outcome<Order> = server.runPaymentCommand(
        scopedPharmacyId = scopedPharmacyId,
        pharmacyId = pharmacyId,
        orderId = orderId,
        target = PaymentStatus.SUBMITTED,
        actor = Actor.CUSTOMER,
        actorId = actorId,
        referenceCode = referenceCode,
        note = note,
    )

    override suspend fun confirmPayment(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runPaymentCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = PaymentStatus.CONFIRMED,
            actor = Actor.STAFF,
            actorId = actorId,
            note = note,
        )

    override suspend fun rejectPayment(pharmacyId: String, orderId: String, actorId: String, note: String?): Outcome<Order> =
        server.runPaymentCommand(
            scopedPharmacyId = scopedPharmacyId,
            pharmacyId = pharmacyId,
            orderId = orderId,
            target = PaymentStatus.REJECTED,
            actor = Actor.STAFF,
            actorId = actorId,
            note = note,
        )
}

class InMemoryPrescriptionRepository(
    private val server: FakeServer,
    private val storageService: StorageService,
    private val scopedPharmacyId: String? = null,
) : PrescriptionRepository {

    override fun observePrescriptionsForOrder(pharmacyId: String, orderId: String): Flow<List<Prescription>> =
        server.prescriptionsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.orderId == orderId &&
                        it.deletedAt == null
                }
            }
        }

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
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return Outcome.Failure(it) }

        val storagePath = when (
            val uploadOutcome = storageService.uploadPrivate(
                pharmacyId = pharmacyId,
                pathPrefix = "prescriptions/$orderId",
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes,
            )
        ) {
            is Outcome.Success -> uploadOutcome.value
            is Outcome.Failure -> return uploadOutcome
        }

        val now = server.timeProvider.now()
        val prescription = Prescription(
            id = server.idGenerator.nextId(),
            pharmacyId = pharmacyId,
            orderId = orderId,
            customerId = customerId,
            storagePath = storagePath,
            mimeType = mimeType,
            retainUntil = retainUntil,
            notes = notes,
            createdAt = now,
            updatedAt = now,
        )
        server.mutex.withLock {
            server.prescriptionsFlow.value = server.prescriptionsFlow.value + (prescription.id to prescription)
        }
        return Outcome.Success(prescription)
    }

    override suspend fun getSignedUrl(
        pharmacyId: String,
        prescriptionId: String,
        viewer: ViewerContext,
        reason: String?,
    ): Outcome<String> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }

        if (!viewer.isPlatformAdmin && viewer.role != null &&
            !Permissions.allows(viewer.role, Permission.VIEW_PRESCRIPTION_IMAGES)
        ) {
            return@withLock Outcome.Failure(
                AppError.Forbidden("Role ${viewer.role.code} cannot view prescription images"),
            )
        }

        if (viewer.isPlatformAdmin && reason.isNullOrBlank()) {
            return@withLock Outcome.Failure(
                AppError.Forbidden("Platform admin must provide a non-blank reason to view a prescription"),
            )
        }

        val prescription = server.prescriptionsFlow.value[prescriptionId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Prescription", prescriptionId))

        val signedOutcome = storageService.createSignedUrl(
            pharmacyId = pharmacyId,
            storagePath = prescription.storagePath,
        )
        if (signedOutcome is Outcome.Failure) {
            return@withLock signedOutcome
        }

        val metadata: Map<String, Any?>? = if (viewer.isPlatformAdmin) {
            mapOf(
                "platformAdmin" to true,
                "reason" to reason.orEmpty(),
            )
        } else {
            reason?.takeIf { it.isNotBlank() }?.let {
                mapOf(
                    "platformAdmin" to false,
                    "reason" to it,
                )
            }
        }

        server.appendAuditLocked(
            server.buildAuditEntry(
                pharmacyId = pharmacyId,
                viewer = viewer,
                action = AuditAction.VIEW_PRESCRIPTION,
                targetType = "prescription",
                targetId = prescriptionId,
                metadata = metadata,
            ),
        )

        signedOutcome
    }
}

class InMemoryAuditRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : AuditRepository {
    override fun observe(pharmacyId: String): Flow<List<AuditEntry>> =
        server.auditEntriesFlow.map { entries ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                entries.filter { it.pharmacyId == pharmacyId }
            }
        }

    override suspend fun fetchAudit(pharmacyId: String, viewer: ViewerContext): Outcome<List<AuditEntry>> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }
        if (!viewer.isPlatformAdmin && viewer.role != null && !Permissions.allows(viewer.role, Permission.VIEW_AUDIT)) {
            return@withLock Outcome.Failure(AppError.Forbidden("Role ${viewer.role.code} lacks permission ${Permission.VIEW_AUDIT.code}"))
        }
        val entries = server.auditEntriesFlow.value
            .filter { it.pharmacyId == pharmacyId }
            .sortedByDescending { it.createdAt }
        Outcome.Success(entries)
    }

    override suspend fun record(entry: AuditEntry): Outcome<AuditEntry> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, entry.pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.appendAuditLocked(entry)
        Outcome.Success(entry)
    }
}

class InMemoryConsentRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : ConsentRepository {
    override fun observeConsentsForCustomer(pharmacyId: String, customerId: String): Flow<List<Consent>> =
        server.consentsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.customerId == customerId &&
                        it.deletedAt == null
                }
            }
        }

    override suspend fun recordConsent(pharmacyId: String, consent: Consent): Outcome<Consent> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (consent.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Consent pharmacyId mismatch"))
        }
        val stored = consent.copy(updatedAt = server.timeProvider.now())
        server.consentsFlow.value = server.consentsFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemorySubscriptionRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : SubscriptionRepository {
    override fun observeSubscription(pharmacyId: String): Flow<Subscription?> =
        server.subscriptionsFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                null
            } else {
                map.values.firstOrNull { it.pharmacyId == pharmacyId && it.deletedAt == null }
            }
        }

    override suspend fun upsertSubscription(
        pharmacyId: String,
        subscription: Subscription,
    ): Outcome<Subscription> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (subscription.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Subscription pharmacyId mismatch"))
        }
        val stored = subscription.copy(updatedAt = server.timeProvider.now())
        server.subscriptionsFlow.value = server.subscriptionsFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }
}

class InMemoryPushTokenRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : PushTokenRepository {
    override fun observeTokensForUser(pharmacyId: String, userId: String): Flow<List<PushToken>> =
        server.pushTokensFlow.map { map ->
            if (scopedPharmacyId != null && scopedPharmacyId != pharmacyId) {
                emptyList()
            } else {
                map.values.filter {
                    it.pharmacyId == pharmacyId &&
                        it.userId == userId &&
                        it.deletedAt == null
                }
            }
        }

    override suspend fun registerToken(pharmacyId: String, token: PushToken): Outcome<PushToken> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        if (token.pharmacyId != pharmacyId) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "PushToken pharmacyId mismatch"))
        }
        val stored = token.copy(updatedAt = server.timeProvider.now())
        server.pushTokensFlow.value = server.pushTokensFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }

    override suspend fun deactivateToken(pharmacyId: String, tokenId: String): Outcome<Unit> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        val existing = server.pushTokensFlow.value[tokenId]
            ?.takeIf { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("PushToken", tokenId))
        val now = server.timeProvider.now()
        server.pushTokensFlow.value = server.pushTokensFlow.value + (
            tokenId to existing.copy(isActive = false, updatedAt = now)
            )
        Outcome.Success(Unit)
    }
}

class InMemoryPharmacyAnalyticsRepository(
    private val server: FakeServer,
    private val scopedPharmacyId: String? = null,
) : PharmacyAnalyticsRepository {
    override suspend fun computeReport(
        pharmacyId: String,
        window: ReportWindow,
        viewer: ViewerContext,
    ): Outcome<PharmacyReportSummary> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }
        if (!viewer.isPlatformAdmin && viewer.role != null && !Permissions.allows(viewer.role, Permission.VIEW_REPORTS)) {
            return@withLock Outcome.Failure(AppError.Forbidden("Role ${viewer.role.code} lacks permission ${Permission.VIEW_REPORTS.code}"))
        }

        val orders = server.ordersFlow.value.values.filter { it.pharmacyId == pharmacyId }
        val orderItems = server.orderItemsFlow.value.filterKeys { orderId ->
            server.ordersFlow.value[orderId]?.pharmacyId == pharmacyId
        }
        val events = server.orderEventsFlow.value.values.flatten().filter { it.pharmacyId == pharmacyId }

        val summary = PharmacyReports.compute(
            orders = orders,
            orderItems = orderItems,
            events = events,
            window = window,
            now = server.timeProvider.now(),
        )
        Outcome.Success(summary)
    }

    override suspend fun exportOrdersCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }
        if (!viewer.isPlatformAdmin && viewer.role != null && !Permissions.allows(viewer.role, Permission.EXPORT_DATA)) {
            return@withLock Outcome.Failure(AppError.Forbidden("Role ${viewer.role.code} lacks permission ${Permission.EXPORT_DATA.code}"))
        }

        val orders = server.ordersFlow.value.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
        val customers = server.customersFlow.value.values.filter { it.pharmacyId == pharmacyId }.associate { it.id to it.phone }
        val counts = server.orderItemsFlow.value.mapValues { it.value.filter { item -> item.deletedAt == null }.size }

        val csv = OrdersCsvExporter.export(orders, customers, counts)
        server.appendAuditLocked(
            server.buildAuditEntry(
                pharmacyId = pharmacyId,
                viewer = viewer,
                action = AuditAction.EXPORT_DATA,
                targetType = "export",
                targetId = "orders_csv",
                metadata = mapOf("count" to orders.size),
            ),
        )
        Outcome.Success(csv)
    }

    override suspend fun exportProductsCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String> = server.mutex.withLock {
        server.checkTenant(scopedPharmacyId, pharmacyId)?.let { return@withLock Outcome.Failure(it) }
        server.checkViewer(pharmacyId, viewer)?.let { return@withLock Outcome.Failure(it) }
        if (!viewer.isPlatformAdmin && viewer.role != null && !Permissions.allows(viewer.role, Permission.EXPORT_DATA)) {
            return@withLock Outcome.Failure(AppError.Forbidden("Role ${viewer.role.code} lacks permission ${Permission.EXPORT_DATA.code}"))
        }

        val products = server.productsFlow.value.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
        val units = server.productUnitsFlow.value.values.filter { it.pharmacyId == pharmacyId && it.deletedAt == null }

        val csv = ProductsCsvExporter.export(products, units)
        server.appendAuditLocked(
            server.buildAuditEntry(
                pharmacyId = pharmacyId,
                viewer = viewer,
                action = AuditAction.EXPORT_DATA,
                targetType = "export",
                targetId = "products_csv",
                metadata = mapOf("count" to products.size),
            ),
        )
        Outcome.Success(csv)
    }
}

class InMemoryPlatformRepository(
    private val server: FakeServer,
) : PlatformRepository {
    override fun observeAllPharmacies(): Flow<List<Pharmacy>> =
        server.pharmaciesFlow.map { map ->
            map.values.filter { it.deletedAt == null }.sortedBy { it.nameAr }
        }

    override fun observeAllSubscriptions(): Flow<List<Subscription>> =
        server.subscriptionsFlow.map { map ->
            map.values.filter { it.deletedAt == null }
        }

    override fun observeAllCustomers(): Flow<List<Customer>> =
        server.customersFlow.map { map ->
            map.values.filter { it.deletedAt == null }.sortedBy { it.fullName }
        }

    override fun observeOrdersAcrossPharmacies(statusFilter: OrderStatus?): Flow<List<Order>> =
        server.ordersFlow.map { map ->
            map.values.filter { it.deletedAt == null && (statusFilter == null || it.status == statusFilter) }
                .sortedByDescending { it.createdAt }
        }

    override fun observePlatformAudit(): Flow<List<AuditEntry>> =
        server.auditEntriesFlow.map { list ->
            list.sortedByDescending { it.createdAt }
        }

    override suspend fun createPharmacy(
        pharmacy: Pharmacy,
        ownerStaff: StaffUser,
        defaultZone: DeliveryZone,
        subscription: Subscription,
    ): Outcome<Pharmacy> = server.mutex.withLock {
        val prevPharmacies = server.pharmaciesFlow.value
        val prevStaff = server.staffFlow.value
        val prevZones = server.zonesFlow.value
        val prevSubs = server.subscriptionsFlow.value

        val normalizedSlug = pharmacy.slug.trim().lowercase()
        if (normalizedSlug.isBlank()) {
            return@withLock Outcome.Failure(AppError.Validation("slug", "Pharmacy slug is required"))
        }
        if (prevPharmacies.values.any { it.deletedAt == null && it.slug.trim().lowercase() == normalizedSlug }) {
            return@withLock Outcome.Failure(AppError.Conflict("Pharmacy slug '$normalizedSlug' already exists"))
        }
        val normalizedOwnerPhone = ownerStaff.phone.trim()
        if (ownerStaff.role != StaffRole.OWNER) {
            return@withLock Outcome.Failure(AppError.Validation("role", "Initial staff account must have OWNER role"))
        }
        if (normalizedOwnerPhone.isBlank()) {
            return@withLock Outcome.Failure(AppError.Validation("phone", "Owner phone is required"))
        }
        if (prevStaff.values.any { it.deletedAt == null && it.isActive && it.phone == normalizedOwnerPhone }) {
            return@withLock Outcome.Failure(AppError.Conflict("Phone $normalizedOwnerPhone is already registered to an active staff member"))
        }

        val now = server.timeProvider.now()
        val storedPharmacy = pharmacy.copy(slug = normalizedSlug, createdAt = now, updatedAt = now)
        val storedOwner = ownerStaff.copy(pharmacyId = storedPharmacy.id, phone = normalizedOwnerPhone, createdAt = now, updatedAt = now)
        val storedZone = defaultZone.copy(pharmacyId = storedPharmacy.id, createdAt = now, updatedAt = now)
        val storedSub = subscription.copy(pharmacyId = storedPharmacy.id, createdAt = now, updatedAt = now)

        return@withLock try {
            server.pharmaciesFlow.value = prevPharmacies + (storedPharmacy.id to storedPharmacy)
            server.afterCreatePharmacyBeforeChildrenHook?.invoke()
            server.staffFlow.value = prevStaff + (storedOwner.id to storedOwner)
            server.zonesFlow.value = prevZones + (storedZone.id to storedZone)
            server.subscriptionsFlow.value = prevSubs + (storedSub.id to storedSub)
            Outcome.Success(storedPharmacy)
        } catch (ce: CancellationException) {
            server.pharmaciesFlow.value = prevPharmacies
            server.staffFlow.value = prevStaff
            server.zonesFlow.value = prevZones
            server.subscriptionsFlow.value = prevSubs
            throw ce
        } catch (t: Throwable) {
            server.pharmaciesFlow.value = prevPharmacies
            server.staffFlow.value = prevStaff
            server.zonesFlow.value = prevZones
            server.subscriptionsFlow.value = prevSubs
            Outcome.Failure(t as? AppError ?: AppError.Unexpected(t.message ?: "Failed to create pharmacy", t))
        }
    }

    override suspend fun updatePharmacy(pharmacy: Pharmacy): Outcome<Pharmacy> = server.mutex.withLock {
        val now = server.timeProvider.now()
        val stored = pharmacy.copy(updatedAt = now)
        server.pharmaciesFlow.value = server.pharmaciesFlow.value + (stored.id to stored)
        Outcome.Success(stored)
    }

    override suspend fun setSubscription(
        pharmacyId: String,
        subscription: Subscription,
        viewer: ViewerContext,
        reason: String?,
    ): Outcome<Subscription> = server.mutex.withLock {
        if (!viewer.isPlatformAdmin) {
            return@withLock Outcome.Failure(AppError.Forbidden("Only platform admin can update subscriptions"))
        }
        val pharmacy = server.pharmaciesFlow.value[pharmacyId]?.takeIf { it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Pharmacy", pharmacyId))
        if (subscription.pharmacyId != pharmacy.id) {
            return@withLock Outcome.Failure(AppError.Validation("pharmacyId", "Subscription pharmacyId mismatch"))
        }
        val now = server.timeProvider.now()
        val existing = server.subscriptionsFlow.value.values.firstOrNull {
            it.pharmacyId == pharmacyId && it.deletedAt == null
        }
        if (existing != null) {
            when (
                val decision = SubscriptionRules.validateTransition(
                    current = existing,
                    next = subscription,
                    now = now,
                    reason = reason,
                )
            ) {
                SubscriptionDecision.Allowed -> Unit
                is SubscriptionDecision.Denied -> {
                    return@withLock Outcome.Failure(AppError.Validation("status", decision.message))
                }
            }
        } else if (subscription.status == SubscriptionStatus.SUSPENDED && reason.isNullOrBlank()) {
            return@withLock Outcome.Failure(
                AppError.Validation("reason", "Suspending a subscription requires a non-blank reason"),
            )
        }
        val stored = subscription.copy(pharmacyId = pharmacyId, updatedAt = now)
        server.subscriptionsFlow.value = server.subscriptionsFlow.value + (stored.id to stored)
        val fromCode = existing?.status?.code ?: "none"
        val toCode = stored.status.code
        val cleanReason = reason.orEmpty().trim()
        if (stored.status == SubscriptionStatus.SUSPENDED && existing?.status != SubscriptionStatus.SUSPENDED) {
            server.appendAuditLocked(
                server.buildAuditEntry(
                    pharmacyId = pharmacyId,
                    viewer = viewer,
                    action = AuditAction.SUSPEND_SUBSCRIPTION,
                    targetType = "subscription",
                    targetId = stored.id,
                    metadata = mapOf(
                        "reason" to cleanReason,
                        "from" to fromCode,
                        "to" to toCode,
                        "actor" to viewer.userId,
                    ),
                ),
            )
        } else if (existing?.status == SubscriptionStatus.SUSPENDED && stored.status == SubscriptionStatus.ACTIVE) {
            val metadata = buildMap<String, Any?> {
                put("from", fromCode)
                put("to", toCode)
                put("actor", viewer.userId)
                if (cleanReason.isNotEmpty()) {
                    put("reason", cleanReason)
                }
            }
            server.appendAuditLocked(
                server.buildAuditEntry(
                    pharmacyId = pharmacyId,
                    viewer = viewer,
                    action = AuditAction.REACTIVATE_SUBSCRIPTION,
                    targetType = "subscription",
                    targetId = stored.id,
                    metadata = metadata,
                ),
            )
        }
        Outcome.Success(stored)
    }

    override suspend fun recordManualPayment(
        pharmacyId: String,
        amountPiastres: Long,
        reference: String,
        viewer: ViewerContext,
        notes: String?,
    ): Outcome<Unit> = server.mutex.withLock {
        if (!viewer.isPlatformAdmin) {
            return@withLock Outcome.Failure(AppError.Forbidden("Only platform admin can record manual payments"))
        }
        if (amountPiastres <= 0L) {
            return@withLock Outcome.Failure(AppError.Validation("amountPiastres", "Payment amount must be positive"))
        }
        if (reference.isBlank()) {
            return@withLock Outcome.Failure(AppError.Validation("reference", "Payment reference is required"))
        }
        val sub = server.subscriptionsFlow.value.values.firstOrNull { it.pharmacyId == pharmacyId && it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Subscription", pharmacyId))
        val now = server.timeProvider.now()
        val renewedValidUntil = maxOf(sub.validUntil, now + 30.days)
        val candidate = sub.copy(
            status = SubscriptionStatus.ACTIVE,
            validUntil = renewedValidUntil,
            graceUntil = null,
            updatedAt = now,
        )
        when (val decision = SubscriptionRules.validateTransition(current = sub, next = candidate, now = now)) {
            SubscriptionDecision.Allowed -> Unit
            is SubscriptionDecision.Denied -> {
                return@withLock Outcome.Failure(AppError.Validation("status", decision.message))
            }
        }
        server.subscriptionsFlow.value = server.subscriptionsFlow.value + (sub.id to candidate)
        if (sub.status == SubscriptionStatus.SUSPENDED && candidate.status == SubscriptionStatus.ACTIVE) {
            val metadata = buildMap<String, Any?> {
                put("from", sub.status.code)
                put("to", candidate.status.code)
                put("actor", viewer.userId)
                put("reference", reference.trim())
                val cleanNotes = notes?.trim().orEmpty()
                if (cleanNotes.isNotEmpty()) {
                    put("notes", cleanNotes)
                }
            }
            server.appendAuditLocked(
                server.buildAuditEntry(
                    pharmacyId = pharmacyId,
                    viewer = viewer,
                    action = AuditAction.REACTIVATE_SUBSCRIPTION,
                    targetType = "subscription",
                    targetId = sub.id,
                    metadata = metadata,
                ),
            )
        }
        Outcome.Success(Unit)
    }

    override suspend fun getCustomerAcrossPharmacies(customerId: String, viewer: ViewerContext): Outcome<Customer> = server.mutex.withLock {
        if (!viewer.isPlatformAdmin) {
            return@withLock Outcome.Failure(AppError.Forbidden("Only platform admin can view customers across pharmacies"))
        }
        val customer = server.customersFlow.value[customerId]?.takeIf { it.deletedAt == null }
            ?: return@withLock Outcome.Failure(AppError.NotFound("Customer", customerId))
        server.appendAuditLocked(
            server.buildAuditEntry(
                pharmacyId = customer.pharmacyId,
                viewer = viewer,
                action = AuditAction.VIEW_CUSTOMER,
                targetType = "customer",
                targetId = customerId,
                metadata = mapOf("platformAdmin" to true),
            ),
        )
        Outcome.Success(customer)
    }
}

