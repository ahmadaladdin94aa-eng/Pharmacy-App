package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Address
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
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.PharmacyReportSummary
import dev.dotp.rx.core.model.PushToken
import dev.dotp.rx.core.model.ReportWindow
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.time.Instant

object AuthConstants {
    const val EMAIL_OTP_LENGTH: Int = 6
    const val EMAIL_RESEND_COOLDOWN_SECONDS: Int = 60
}

interface AuthRepository {
    val session: Flow<Session?>
    suspend fun requestOtp(phone: String): Outcome<Unit>
    suspend fun verifyOtp(phone: String, code: String): Outcome<Session>
    suspend fun sendEmailCode(email: String): Outcome<Unit>
    suspend fun verifyEmailCode(email: String, code: String): Outcome<Session>
    suspend fun signInWithGoogle(idToken: String, rawNonce: String): Outcome<Session>
    suspend fun claimOrCreateCustomerProfile(
        pharmacyId: String,
        fullName: String,
        phone: String,
    ): Outcome<Customer>
    suspend fun claimStaffInvite(): Outcome<StaffUser?>
    suspend fun signOut(): Outcome<Unit>
}

interface PharmacyRepository {
    fun observePharmacy(pharmacyId: String): Flow<Pharmacy?>
    suspend fun upsertPharmacy(pharmacy: Pharmacy): Outcome<Pharmacy>
}

interface StaffRepository {
    fun observeStaff(pharmacyId: String): Flow<List<StaffUser>>
    suspend fun upsertStaff(pharmacyId: String, staff: StaffUser): Outcome<StaffUser>
}

interface CustomerRepository {
    fun observeCustomers(pharmacyId: String): Flow<List<Customer>>
    suspend fun getCustomer(pharmacyId: String, customerId: String, viewer: ViewerContext): Outcome<Customer>
    suspend fun upsertCustomer(pharmacyId: String, customer: Customer): Outcome<Customer>
}

interface AddressRepository {
    fun observeAddressesForCustomer(pharmacyId: String, customerId: String): Flow<List<Address>>
    suspend fun upsertAddress(pharmacyId: String, address: Address): Outcome<Address>
    suspend fun deleteAddress(pharmacyId: String, addressId: String): Outcome<Unit>
}

interface CatalogRepository {
    fun observeProducts(pharmacyId: String, query: String? = null): Flow<List<Product>>
    fun observeProductUnits(pharmacyId: String, productId: String): Flow<List<ProductUnit>>
    suspend fun upsertProduct(pharmacyId: String, product: Product): Outcome<Product>
    suspend fun upsertProductUnit(pharmacyId: String, unit: ProductUnit): Outcome<ProductUnit>
}

interface DeliveryZoneRepository {
    fun observeZones(pharmacyId: String): Flow<List<DeliveryZone>>
    suspend fun upsertZone(pharmacyId: String, zone: DeliveryZone): Outcome<DeliveryZone>
}

interface CourierRepository {
    fun observeCouriers(pharmacyId: String): Flow<List<Courier>>
    suspend fun upsertCourier(pharmacyId: String, courier: Courier): Outcome<Courier>
}

interface OrderRepository {
    val newOrderInserts: Flow<String>
        get() = emptyFlow()

    fun observeOrdersForCustomer(pharmacyId: String, customerId: String): Flow<List<Order>>
    fun observeOrdersForPharmacy(pharmacyId: String, statusFilter: OrderStatus? = null): Flow<List<Order>>
    fun observeOrder(pharmacyId: String, orderId: String): Flow<Order?>
    fun observeOrderItems(pharmacyId: String, orderId: String): Flow<List<OrderItem>>
    fun observeEvents(pharmacyId: String, orderId: String): Flow<List<OrderEvent>>
    fun observeProjection(pharmacyId: String, orderId: String): Flow<OrderProjection>
    fun observePayment(pharmacyId: String, orderId: String): Flow<Payment?>

    suspend fun getOrder(pharmacyId: String, orderId: String, viewer: ViewerContext): Outcome<Order>

    suspend fun createOrder(
        pharmacyId: String,
        order: Order,
        items: List<OrderItem>,
        actorId: String,
        autoSubmit: Boolean = true,
    ): Outcome<Order>

    suspend fun submit(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>
    suspend fun startReview(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>
    suspend fun proposeQuote(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        updatedItems: List<OrderItem>,
        deliveryFeePiastres: Long? = null,
        note: String? = null,
    ): Outcome<Order>

    suspend fun customerConfirm(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        itemDecisions: Map<String, CustomerDecision> = emptyMap(),
        note: String? = null,
    ): Outcome<Order>

    suspend fun requestRequote(
        pharmacyId: String,
        orderId: String,
        actor: Actor,
        actorId: String,
        note: String? = null,
    ): Outcome<Order>

    suspend fun startDelivery(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        courierId: String? = null,
        note: String? = null,
    ): Outcome<Order>

    suspend fun markDelivered(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>
    suspend fun cancel(pharmacyId: String, orderId: String, actor: Actor, actorId: String, note: String? = null): Outcome<Order>
    suspend fun reject(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>

    suspend fun submitPayment(
        pharmacyId: String,
        orderId: String,
        actorId: String,
        referenceCode: String? = null,
        note: String? = null,
    ): Outcome<Order>

    suspend fun confirmPayment(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>
    suspend fun rejectPayment(pharmacyId: String, orderId: String, actorId: String, note: String? = null): Outcome<Order>
}

interface PrescriptionRepository {
    fun observePrescriptionsForOrder(pharmacyId: String, orderId: String): Flow<List<Prescription>>

    suspend fun upload(
        pharmacyId: String,
        orderId: String,
        customerId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        retainUntil: Instant,
        notes: String? = null,
    ): Outcome<Prescription>

    suspend fun getSignedUrl(
        pharmacyId: String,
        prescriptionId: String,
        viewer: ViewerContext,
        reason: String? = null,
    ): Outcome<String>
}

/**
 * Append-only audit log repository (no update or delete operations).
 */
interface AuditRepository {
    fun observe(pharmacyId: String): Flow<List<AuditEntry>>
    suspend fun fetchAudit(pharmacyId: String, viewer: ViewerContext): Outcome<List<AuditEntry>>
    suspend fun record(entry: AuditEntry): Outcome<AuditEntry>
}

interface ConsentRepository {
    fun observeConsentsForCustomer(pharmacyId: String, customerId: String): Flow<List<Consent>>
    suspend fun recordConsent(pharmacyId: String, consent: Consent): Outcome<Consent>
}

interface SubscriptionRepository {
    fun observeSubscription(pharmacyId: String): Flow<Subscription?>
    suspend fun upsertSubscription(pharmacyId: String, subscription: Subscription): Outcome<Subscription>
}

interface PushTokenRepository {
    fun observeTokensForUser(pharmacyId: String, userId: String): Flow<List<PushToken>>
    suspend fun registerToken(pharmacyId: String, token: PushToken): Outcome<PushToken>
    suspend fun deactivateToken(pharmacyId: String, tokenId: String): Outcome<Unit>
}

interface PharmacyAnalyticsRepository {
    suspend fun computeReport(pharmacyId: String, window: ReportWindow, viewer: ViewerContext): Outcome<PharmacyReportSummary>
    suspend fun exportOrdersCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String>
    suspend fun exportProductsCsv(pharmacyId: String, viewer: ViewerContext): Outcome<String>
}

interface PlatformRepository {
    fun observeAllPharmacies(): Flow<List<Pharmacy>>
    fun observeAllSubscriptions(): Flow<List<Subscription>>
    fun observeAllCustomers(): Flow<List<Customer>>
    fun observeOrdersAcrossPharmacies(statusFilter: OrderStatus? = null): Flow<List<Order>>
    fun observePlatformAudit(): Flow<List<AuditEntry>>
    suspend fun createPharmacy(
        pharmacy: Pharmacy,
        ownerStaff: StaffUser,
        defaultZone: DeliveryZone,
        subscription: Subscription,
    ): Outcome<Pharmacy>
    suspend fun updatePharmacy(pharmacy: Pharmacy): Outcome<Pharmacy>
    suspend fun setSubscription(
        pharmacyId: String,
        subscription: Subscription,
        viewer: ViewerContext,
        reason: String? = null,
    ): Outcome<Subscription>
    suspend fun recordManualPayment(
        pharmacyId: String,
        amountPiastres: Long,
        reference: String,
        viewer: ViewerContext,
        notes: String? = null,
    ): Outcome<Unit>
    suspend fun getCustomerAcrossPharmacies(customerId: String, viewer: ViewerContext): Outcome<Customer>
}

