package dev.dotp.rx.core.model

import kotlin.time.Instant

data class Pharmacy(
    val id: String,
    val pharmacyId: String = id,
    val slug: String,
    val nameAr: String,
    val nameEn: String,
    val phone: String,
    val addressLine: String,
    val isActive: Boolean = true,
    val acceptingOrders: Boolean = true,
    val closedMessageAr: String? = null,
    val closedMessageEn: String? = null,
    val answerTimeoutMinutes: Int = 15,
    val customerConfirmTimeoutMinutes: Int = 30,
    val requireInstaPayBeforePrep: Boolean = false,
    val instaPayHandle: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
) {
    init {
        // Pharmacy is the tenant root; pharmacyId duplicates id so every synced entity carries pharmacyId uniformly.
        require(id == pharmacyId) { "Pharmacy.pharmacyId ($pharmacyId) must equal Pharmacy.id ($id)" }
    }
}

object PharmacySettingsBounds {
    const val MIN_TIMEOUT_MINUTES: Int = 1
    const val MAX_TIMEOUT_MINUTES: Int = 240

    fun isValidTimeoutMinutes(minutes: Int): Boolean =
        minutes in MIN_TIMEOUT_MINUTES..MAX_TIMEOUT_MINUTES
}

data class StaffUser(
    val id: String,
    val pharmacyId: String,
    val authUserId: String? = null,
    val fullName: String,
    val phone: String,
    val email: String? = null,
    val role: StaffRole,
    val isActive: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Customer(
    val id: String,
    val pharmacyId: String,
    val authUserId: String? = null,
    val fullName: String,
    val phone: String,
    val defaultAddressId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Address(
    val id: String,
    val pharmacyId: String,
    val customerId: String,
    val label: String,
    val street: String,
    val building: String? = null,
    val floor: String? = null,
    val apartment: String? = null,
    val landmark: String? = null,
    val deliveryZoneId: String? = null,
    val isDefault: Boolean = false,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Product(
    val id: String,
    val pharmacyId: String,
    val nameAr: String,
    val nameEn: String,
    val barcode: String? = null,
    val strength: String? = null,
    val dosageForm: String? = null,
    val manufacturer: String? = null,
    val activeIngredient: String? = null,
    val requiresPrescription: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class ProductUnit(
    val id: String,
    val pharmacyId: String,
    val productId: String,
    val unitType: SaleUnitType,
    val unitsPerPack: Int,
    val pricePiastres: Long,
    val isSellable: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class DeliveryZone(
    val id: String,
    val pharmacyId: String,
    val nameAr: String,
    val nameEn: String,
    val feePiastres: Long,
    val minOrderPiastres: Long = 0L,
    val estimatedMinutes: Int,
    val isActive: Boolean = true,
    val polygonOrCodesJson: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Order(
    val id: String,
    val pharmacyId: String,
    val customerId: String,
    val customerNameSnapshot: String? = null,
    val customerPhoneSnapshot: String? = null,
    val orderNumber: String? = null,
    val status: OrderStatus,
    val paymentStatus: PaymentStatus,
    val paymentMethod: PaymentMethod,
    val expiresAt: Instant? = null,
    val deliveryAddressId: String? = null,
    val addressLabelSnapshot: String,
    val addressStreetSnapshot: String,
    val addressDetailsSnapshot: String? = null,
    val deliveryZoneId: String? = null,
    val courierId: String? = null,
    val deliveryFeePiastres: Long,
    val subtotalPiastres: Long,
    val totalPiastres: Long,
    val customerNote: String? = null,
    val hasPrescription: Boolean = false,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
) {
    fun displayReference(): String = orderNumber ?: id.takeLast(6).uppercase()
}

data class OrderItem(
    val id: String,
    val pharmacyId: String,
    val orderId: String,
    val productId: String,
    val productUnitId: String,
    val requestedQty: Int,
    val nameAr: String,
    val nameEn: String,
    val unitPricePiastres: Long,
    val availability: ItemAvailability = ItemAvailability.AVAILABLE,
    val alternativeProductId: String? = null,
    val alternativeProductUnitId: String? = null,
    val alternativeNameAr: String? = null,
    val alternativeNameEn: String? = null,
    val alternativeQty: Int? = null,
    val alternativeUnitPricePiastres: Long? = null,
    val customerDecision: CustomerDecision = CustomerDecision.PENDING,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

/**
 * Append-only order transition or payment event.
 *
 * [actorId] identifies `staff_users.id` when [actor] is [Actor.STAFF],
 * `customers.id` when [actor] is [Actor.CUSTOMER], and is `null` when [actor] is [Actor.SYSTEM].
 */
data class OrderEvent(
    val id: String,
    val pharmacyId: String,
    val orderId: String,
    val kind: OrderEventKind,
    val actor: Actor,
    val actorId: String? = null,
    val fromStatus: OrderStatus? = null,
    val toStatus: OrderStatus? = null,
    val fromPayment: PaymentStatus? = null,
    val toPayment: PaymentStatus? = null,
    val occurredAt: Instant,
    val serverSeq: Long? = null,
    val serverRecordedAt: Instant? = null,
    val note: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Prescription(
    val id: String,
    val pharmacyId: String,
    val orderId: String,
    val customerId: String,
    val storagePath: String,
    val mimeType: String,
    val retainUntil: Instant,
    val notes: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Courier(
    val id: String,
    val pharmacyId: String,
    val staffUserId: String? = null,
    val fullName: String,
    val phone: String,
    val vehicleType: String? = null,
    val isActive: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Payment(
    val id: String,
    val pharmacyId: String,
    val orderId: String,
    val method: PaymentMethod,
    val status: PaymentStatus,
    val amountPiastres: Long,
    val referenceCode: String? = null,
    val confirmedByStaffId: String? = null,
    val confirmedAt: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Consent(
    val id: String,
    val pharmacyId: String,
    val customerId: String,
    val consentType: ConsentType,
    val policyVersion: String,
    val textHash: String,
    val locale: String,
    val granted: Boolean,
    val grantedAt: Instant,
    val revokedAt: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

/**
 * Append-only audit log record (no updatedAt or deletedAt).
 */
data class AuditEntry(
    val id: String,
    val pharmacyId: String,
    val actorId: String,
    val actorRole: StaffRole? = null,
    val action: AuditAction,
    val targetType: String,
    val targetId: String,
    val metadata: Map<String, Any?>? = null,
    val createdAt: Instant,
)

data class PushToken(
    val id: String,
    val pharmacyId: String,
    val userId: String,
    val platform: String,
    val token: String,
    val isActive: Boolean = true,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

data class Subscription(
    val id: String,
    val pharmacyId: String,
    val plan: String,
    val pricePiastres: Long,
    val status: SubscriptionStatus,
    val validUntil: Instant,
    val graceUntil: Instant? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)
