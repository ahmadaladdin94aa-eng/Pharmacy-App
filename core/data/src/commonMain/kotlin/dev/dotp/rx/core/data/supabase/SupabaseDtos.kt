package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.AuditAction
import dev.dotp.rx.core.model.AuditEntry
import dev.dotp.rx.core.model.Consent
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderEvent
import dev.dotp.rx.core.model.OrderEventKind
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.Payment
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Prescription
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.PushToken
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.Instant

internal fun parseInstantOrEpoch(raw: String?): Instant =
    raw?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.fromEpochSeconds(0L)

internal fun JsonObject.toKotlinMap(): Map<String, Any?> =
    entries.associate { (k, v) -> k to v.toKotlinValue() }

internal fun JsonElement.toKotlinValue(): Any? = when (this) {
    is JsonNull -> null
    is JsonPrimitive -> when {
        isString -> content
        booleanOrNull != null -> booleanOrNull
        longOrNull != null -> longOrNull
        doubleOrNull != null -> doubleOrNull
        else -> content
    }
    is JsonObject -> toKotlinMap()
    is JsonArray -> map { it.toKotlinValue() }
}

internal fun Map<String, Any?>.toJsonObject(): JsonObject =
    JsonObject(entries.associate { (k, v) -> k to v.toJsonElement() })

internal fun Any?.toJsonElement(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is Boolean -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is String -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(
        entries.entriesToJson(),
    )
    is Iterable<*> -> JsonArray(map { it.toJsonElement() })
    else -> JsonPrimitive(toString())
}

private fun Set<Map.Entry<*, *>>.entriesToJson(): Map<String, JsonElement> =
    associate { (k, v) -> k.toString() to v.toJsonElement() }

@Serializable
internal data class PharmacyRow(
    val id: String,
    val slug: String,
    @SerialName("name_ar") val nameAr: String,
    @SerialName("name_en") val nameEn: String,
    val phone: String = "",
    @SerialName("address_line") val addressLine: String = "",
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("accepting_orders") val acceptingOrders: Boolean = true,
    @SerialName("closed_message_ar") val closedMessageAr: String? = null,
    @SerialName("closed_message_en") val closedMessageEn: String? = null,
    @SerialName("answer_timeout_minutes") val answerTimeoutMinutes: Int = 15,
    @SerialName("customer_confirm_timeout_minutes") val customerConfirmTimeoutMinutes: Int = 30,
    @SerialName("require_instapay_before_prep") val requireInstaPayBeforePrep: Boolean = false,
    @SerialName("instapay_handle") val instaPayHandle: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Pharmacy = Pharmacy(
        id = id,
        pharmacyId = id,
        slug = slug,
        nameAr = nameAr,
        nameEn = nameEn,
        phone = phone,
        addressLine = addressLine,
        isActive = isActive,
        acceptingOrders = acceptingOrders,
        closedMessageAr = closedMessageAr,
        closedMessageEn = closedMessageEn,
        answerTimeoutMinutes = answerTimeoutMinutes,
        customerConfirmTimeoutMinutes = customerConfirmTimeoutMinutes,
        requireInstaPayBeforePrep = requireInstaPayBeforePrep,
        instaPayHandle = instaPayHandle,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(p: Pharmacy): PharmacyRow = PharmacyRow(
            id = p.id,
            slug = p.slug,
            nameAr = p.nameAr,
            nameEn = p.nameEn,
            phone = p.phone,
            addressLine = p.addressLine,
            isActive = p.isActive,
            acceptingOrders = p.acceptingOrders,
            closedMessageAr = p.closedMessageAr,
            closedMessageEn = p.closedMessageEn,
            answerTimeoutMinutes = p.answerTimeoutMinutes,
            customerConfirmTimeoutMinutes = p.customerConfirmTimeoutMinutes,
            requireInstaPayBeforePrep = p.requireInstaPayBeforePrep,
            instaPayHandle = p.instaPayHandle,
            createdAt = p.createdAt.toString(),
            updatedAt = p.updatedAt.toString(),
            deletedAt = p.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class StaffUserRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("auth_user_id") val authUserId: String? = null,
    @SerialName("full_name") val fullName: String,
    val phone: String = "",
    val email: String? = null,
    val role: String,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): StaffUser = StaffUser(
        id = id,
        pharmacyId = pharmacyId,
        authUserId = authUserId,
        fullName = fullName,
        phone = phone,
        email = email,
        role = StaffRole.entries.firstOrNull { it.code.equals(role, ignoreCase = true) } ?: StaffRole.ASSISTANT,
        isActive = isActive,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(s: StaffUser): StaffUserRow = StaffUserRow(
            id = s.id,
            pharmacyId = s.pharmacyId,
            authUserId = s.authUserId,
            fullName = s.fullName,
            phone = s.phone,
            email = s.email,
            role = s.role.code,
            isActive = s.isActive,
            createdAt = s.createdAt.toString(),
            updatedAt = s.updatedAt.toString(),
            deletedAt = s.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class PlatformAdminRow(
    val id: String? = null,
    @SerialName("auth_user_id") val authUserId: String? = null,
    val email: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
)

@Serializable
internal data class CustomerRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("auth_user_id") val authUserId: String? = null,
    @SerialName("full_name") val fullName: String = "",
    val phone: String = "",
    @SerialName("default_address_id") val defaultAddressId: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Customer = Customer(
        id = id,
        pharmacyId = pharmacyId,
        authUserId = authUserId,
        fullName = fullName,
        phone = phone,
        defaultAddressId = defaultAddressId,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(c: Customer): CustomerRow = CustomerRow(
            id = c.id,
            pharmacyId = c.pharmacyId,
            authUserId = c.authUserId,
            fullName = c.fullName,
            phone = c.phone,
            defaultAddressId = c.defaultAddressId,
            createdAt = c.createdAt.toString(),
            updatedAt = c.updatedAt.toString(),
            deletedAt = c.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class AddressRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("customer_id") val customerId: String,
    val label: String,
    val street: String,
    val building: String? = null,
    val floor: String? = null,
    val apartment: String? = null,
    val landmark: String? = null,
    @SerialName("delivery_zone_id") val deliveryZoneId: String? = null,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Address = Address(
        id = id,
        pharmacyId = pharmacyId,
        customerId = customerId,
        label = label,
        street = street,
        building = building,
        floor = floor,
        apartment = apartment,
        landmark = landmark,
        deliveryZoneId = deliveryZoneId,
        isDefault = isDefault,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(a: Address): AddressRow = AddressRow(
            id = a.id,
            pharmacyId = a.pharmacyId,
            customerId = a.customerId,
            label = a.label,
            street = a.street,
            building = a.building,
            floor = a.floor,
            apartment = a.apartment,
            landmark = a.landmark,
            deliveryZoneId = a.deliveryZoneId,
            isDefault = a.isDefault,
            createdAt = a.createdAt.toString(),
            updatedAt = a.updatedAt.toString(),
            deletedAt = a.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class ProductRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("name_ar") val nameAr: String,
    @SerialName("name_en") val nameEn: String,
    val barcode: String? = null,
    val strength: String? = null,
    @SerialName("dosage_form") val dosageForm: String? = null,
    val manufacturer: String? = null,
    @SerialName("active_ingredient") val activeIngredient: String? = null,
    @SerialName("requires_prescription") val requiresPrescription: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Product = Product(
        id = id,
        pharmacyId = pharmacyId,
        nameAr = nameAr,
        nameEn = nameEn,
        barcode = barcode,
        strength = strength,
        dosageForm = dosageForm,
        manufacturer = manufacturer,
        activeIngredient = activeIngredient,
        requiresPrescription = requiresPrescription,
        isActive = isActive,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(p: Product): ProductRow = ProductRow(
            id = p.id,
            pharmacyId = p.pharmacyId,
            nameAr = p.nameAr,
            nameEn = p.nameEn,
            barcode = p.barcode,
            strength = p.strength,
            dosageForm = p.dosageForm,
            manufacturer = p.manufacturer,
            activeIngredient = p.activeIngredient,
            requiresPrescription = p.requiresPrescription,
            isActive = p.isActive,
            createdAt = p.createdAt.toString(),
            updatedAt = p.updatedAt.toString(),
            deletedAt = p.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class ProductUnitRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("product_id") val productId: String,
    @SerialName("unit_type") val unitType: String,
    @SerialName("units_per_pack") val unitsPerPack: Int = 1,
    @SerialName("price_piastres") val pricePiastres: Long = 0L,
    @SerialName("is_sellable") val isSellable: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): ProductUnit = ProductUnit(
        id = id,
        pharmacyId = pharmacyId,
        productId = productId,
        unitType = SaleUnitType.entries.firstOrNull { it.code.equals(unitType, ignoreCase = true) } ?: SaleUnitType.BOX,
        unitsPerPack = unitsPerPack,
        pricePiastres = pricePiastres,
        isSellable = isSellable,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(u: ProductUnit): ProductUnitRow = ProductUnitRow(
            id = u.id,
            pharmacyId = u.pharmacyId,
            productId = u.productId,
            unitType = u.unitType.code,
            unitsPerPack = u.unitsPerPack,
            pricePiastres = u.pricePiastres,
            isSellable = u.isSellable,
            createdAt = u.createdAt.toString(),
            updatedAt = u.updatedAt.toString(),
            deletedAt = u.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class DeliveryZoneRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("name_ar") val nameAr: String,
    @SerialName("name_en") val nameEn: String,
    @SerialName("fee_piastres") val feePiastres: Long = 0L,
    @SerialName("min_order_piastres") val minOrderPiastres: Long = 0L,
    @SerialName("estimated_minutes") val estimatedMinutes: Int = 30,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("polygon_or_codes_json") val polygonOrCodesJson: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): DeliveryZone = DeliveryZone(
        id = id,
        pharmacyId = pharmacyId,
        nameAr = nameAr,
        nameEn = nameEn,
        feePiastres = feePiastres,
        minOrderPiastres = minOrderPiastres,
        estimatedMinutes = estimatedMinutes,
        isActive = isActive,
        polygonOrCodesJson = polygonOrCodesJson,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(z: DeliveryZone): DeliveryZoneRow = DeliveryZoneRow(
            id = z.id,
            pharmacyId = z.pharmacyId,
            nameAr = z.nameAr,
            nameEn = z.nameEn,
            feePiastres = z.feePiastres,
            minOrderPiastres = z.minOrderPiastres,
            estimatedMinutes = z.estimatedMinutes,
            isActive = z.isActive,
            polygonOrCodesJson = z.polygonOrCodesJson,
            createdAt = z.createdAt.toString(),
            updatedAt = z.updatedAt.toString(),
            deletedAt = z.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class CourierRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("staff_user_id") val staffUserId: String? = null,
    @SerialName("full_name") val fullName: String,
    val phone: String = "",
    @SerialName("vehicle_type") val vehicleType: String? = null,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Courier = Courier(
        id = id,
        pharmacyId = pharmacyId,
        staffUserId = staffUserId,
        fullName = fullName,
        phone = phone,
        vehicleType = vehicleType,
        isActive = isActive,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(c: Courier): CourierRow = CourierRow(
            id = c.id,
            pharmacyId = c.pharmacyId,
            staffUserId = c.staffUserId,
            fullName = c.fullName,
            phone = c.phone,
            vehicleType = c.vehicleType,
            isActive = c.isActive,
            createdAt = c.createdAt.toString(),
            updatedAt = c.updatedAt.toString(),
            deletedAt = c.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class OrderRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("customer_id") val customerId: String,
    @SerialName("customer_name_snapshot") val customerNameSnapshot: String? = null,
    @SerialName("customer_phone_snapshot") val customerPhoneSnapshot: String? = null,
    @SerialName("order_number") val orderNumber: String? = null,
    val status: String,
    @SerialName("payment_status") val paymentStatus: String,
    @SerialName("payment_method") val paymentMethod: String,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("delivery_address_id") val deliveryAddressId: String? = null,
    @SerialName("address_label_snapshot") val addressLabelSnapshot: String = "",
    @SerialName("address_street_snapshot") val addressStreetSnapshot: String = "",
    @SerialName("address_details_snapshot") val addressDetailsSnapshot: String? = null,
    @SerialName("delivery_zone_id") val deliveryZoneId: String? = null,
    @SerialName("courier_id") val courierId: String? = null,
    @SerialName("delivery_fee_piastres") val deliveryFeePiastres: Long = 0L,
    @SerialName("subtotal_piastres") val subtotalPiastres: Long = 0L,
    @SerialName("total_piastres") val totalPiastres: Long = 0L,
    @SerialName("customer_note") val customerNote: String? = null,
    @SerialName("has_prescription") val hasPrescription: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Order = Order(
        id = id,
        pharmacyId = pharmacyId,
        customerId = customerId,
        customerNameSnapshot = customerNameSnapshot,
        customerPhoneSnapshot = customerPhoneSnapshot,
        orderNumber = orderNumber,
        status = OrderStatus.fromCode(status) ?: OrderStatus.SENT,
        paymentStatus = PaymentStatus.entries.firstOrNull { it.code.equals(paymentStatus, ignoreCase = true) } ?: PaymentStatus.PENDING,
        paymentMethod = PaymentMethod.entries.firstOrNull { it.code.equals(paymentMethod, ignoreCase = true) } ?: PaymentMethod.CASH_ON_DELIVERY,
        expiresAt = expiresAt?.let(::parseInstantOrEpoch),
        deliveryAddressId = deliveryAddressId,
        addressLabelSnapshot = addressLabelSnapshot,
        addressStreetSnapshot = addressStreetSnapshot,
        addressDetailsSnapshot = addressDetailsSnapshot,
        deliveryZoneId = deliveryZoneId,
        courierId = courierId,
        deliveryFeePiastres = deliveryFeePiastres,
        subtotalPiastres = subtotalPiastres,
        totalPiastres = totalPiastres,
        customerNote = customerNote,
        hasPrescription = hasPrescription,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )
}

@Serializable
internal data class OrderItemRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("order_id") val orderId: String,
    @SerialName("product_id") val productId: String,
    @SerialName("product_unit_id") val productUnitId: String,
    @SerialName("requested_qty") val requestedQty: Int = 1,
    @SerialName("name_ar") val nameAr: String = "",
    @SerialName("name_en") val nameEn: String = "",
    @SerialName("unit_price_piastres") val unitPricePiastres: Long = 0L,
    val availability: String = ItemAvailability.AVAILABLE.code,
    @SerialName("alternative_product_id") val alternativeProductId: String? = null,
    @SerialName("alternative_product_unit_id") val alternativeProductUnitId: String? = null,
    @SerialName("alternative_name_ar") val alternativeNameAr: String? = null,
    @SerialName("alternative_name_en") val alternativeNameEn: String? = null,
    @SerialName("alternative_qty") val alternativeQty: Int? = null,
    @SerialName("alternative_unit_price_piastres") val alternativeUnitPricePiastres: Long? = null,
    @SerialName("customer_decision") val customerDecision: String = CustomerDecision.PENDING.code,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): OrderItem = OrderItem(
        id = id,
        pharmacyId = pharmacyId,
        orderId = orderId,
        productId = productId,
        productUnitId = productUnitId,
        requestedQty = requestedQty,
        nameAr = nameAr,
        nameEn = nameEn,
        unitPricePiastres = unitPricePiastres,
        availability = ItemAvailability.entries.firstOrNull { it.code.equals(availability, ignoreCase = true) }
            ?: ItemAvailability.AVAILABLE,
        alternativeProductId = alternativeProductId,
        alternativeProductUnitId = alternativeProductUnitId,
        alternativeNameAr = alternativeNameAr,
        alternativeNameEn = alternativeNameEn,
        alternativeQty = alternativeQty,
        alternativeUnitPricePiastres = alternativeUnitPricePiastres,
        customerDecision = CustomerDecision.entries.firstOrNull { it.code.equals(customerDecision, ignoreCase = true) }
            ?: CustomerDecision.PENDING,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )
}

@Serializable
internal data class OrderEventRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("order_id") val orderId: String,
    val kind: String,
    val actor: String,
    @SerialName("actor_id") val actorId: String? = null,
    @SerialName("from_status") val fromStatus: String? = null,
    @SerialName("to_status") val toStatus: String? = null,
    @SerialName("from_payment") val fromPayment: String? = null,
    @SerialName("to_payment") val toPayment: String? = null,
    @SerialName("occurred_at") val occurredAt: String? = null,
    @SerialName("server_seq") val serverSeq: Long? = null,
    @SerialName("server_recorded_at") val serverRecordedAt: String? = null,
    val note: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): OrderEvent = OrderEvent(
        id = id,
        pharmacyId = pharmacyId,
        orderId = orderId,
        kind = OrderEventKind.entries.firstOrNull { it.code.equals(kind, ignoreCase = true) } ?: OrderEventKind.STATUS_CHANGE,
        actor = Actor.entries.firstOrNull { it.code.equals(actor, ignoreCase = true) } ?: Actor.SYSTEM,
        actorId = actorId,
        fromStatus = fromStatus?.let { OrderStatus.fromCode(it) },
        toStatus = toStatus?.let { OrderStatus.fromCode(it) },
        fromPayment = fromPayment?.let { code -> PaymentStatus.entries.firstOrNull { it.code.equals(code, ignoreCase = true) } },
        toPayment = toPayment?.let { code -> PaymentStatus.entries.firstOrNull { it.code.equals(code, ignoreCase = true) } },
        occurredAt = parseInstantOrEpoch(occurredAt ?: createdAt),
        serverSeq = serverSeq,
        serverRecordedAt = serverRecordedAt?.let(::parseInstantOrEpoch),
        note = note,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )
}

@Serializable
internal data class PaymentRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("order_id") val orderId: String,
    val method: String,
    val status: String,
    @SerialName("amount_piastres") val amountPiastres: Long = 0L,
    @SerialName("reference_code") val referenceCode: String? = null,
    @SerialName("confirmed_by_staff_id") val confirmedByStaffId: String? = null,
    @SerialName("confirmed_at") val confirmedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Payment = Payment(
        id = id,
        pharmacyId = pharmacyId,
        orderId = orderId,
        method = PaymentMethod.entries.firstOrNull { it.code.equals(method, ignoreCase = true) } ?: PaymentMethod.CASH_ON_DELIVERY,
        status = PaymentStatus.entries.firstOrNull { it.code.equals(status, ignoreCase = true) } ?: PaymentStatus.PENDING,
        amountPiastres = amountPiastres,
        referenceCode = referenceCode,
        confirmedByStaffId = confirmedByStaffId,
        confirmedAt = confirmedAt?.let(::parseInstantOrEpoch),
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )
}

@Serializable
internal data class PrescriptionRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("order_id") val orderId: String,
    @SerialName("customer_id") val customerId: String,
    @SerialName("storage_path") val storagePath: String,
    @SerialName("mime_type") val mimeType: String = "image/jpeg",
    @SerialName("retain_until") val retainUntil: String? = null,
    val notes: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Prescription = Prescription(
        id = id,
        pharmacyId = pharmacyId,
        orderId = orderId,
        customerId = customerId,
        storagePath = storagePath,
        mimeType = mimeType,
        retainUntil = parseInstantOrEpoch(retainUntil),
        notes = notes,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )
}

@Serializable
internal data class ConsentRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("customer_id") val customerId: String,
    @SerialName("consent_type") val consentType: String,
    @SerialName("policy_version") val policyVersion: String,
    @SerialName("text_hash") val textHash: String,
    val locale: String = "ar",
    val granted: Boolean = true,
    @SerialName("granted_at") val grantedAt: String? = null,
    @SerialName("revoked_at") val revokedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Consent = Consent(
        id = id,
        pharmacyId = pharmacyId,
        customerId = customerId,
        consentType = ConsentType.entries.firstOrNull { it.code.equals(consentType, ignoreCase = true) } ?: ConsentType.TERMS,
        policyVersion = policyVersion,
        textHash = textHash,
        locale = locale,
        granted = granted,
        grantedAt = parseInstantOrEpoch(grantedAt),
        revokedAt = revokedAt?.let(::parseInstantOrEpoch),
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(c: Consent): ConsentRow = ConsentRow(
            id = c.id,
            pharmacyId = c.pharmacyId,
            customerId = c.customerId,
            consentType = c.consentType.code,
            policyVersion = c.policyVersion,
            textHash = c.textHash,
            locale = c.locale,
            granted = c.granted,
            grantedAt = c.grantedAt.toString(),
            revokedAt = c.revokedAt?.toString(),
            createdAt = c.createdAt.toString(),
            updatedAt = c.updatedAt.toString(),
            deletedAt = c.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class AuditEntryRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("actor_id") val actorId: String,
    @SerialName("actor_role") val actorRole: String? = null,
    val action: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    val metadata: JsonObject? = null,
    @SerialName("created_at") val createdAt: String? = null,
) {
    fun toDomain(): AuditEntry = AuditEntry(
        id = id,
        pharmacyId = pharmacyId,
        actorId = actorId,
        actorRole = actorRole?.let { code -> StaffRole.entries.firstOrNull { it.code.equals(code, ignoreCase = true) } },
        action = AuditAction.entries.firstOrNull { it.code.equals(action, ignoreCase = true) } ?: AuditAction.VIEW_CUSTOMER,
        targetType = targetType,
        targetId = targetId,
        metadata = metadata?.toKotlinMap(),
        createdAt = parseInstantOrEpoch(createdAt),
    )

    companion object {
        fun fromDomain(e: AuditEntry): AuditEntryRow = AuditEntryRow(
            id = e.id,
            pharmacyId = e.pharmacyId,
            actorId = e.actorId,
            actorRole = e.actorRole?.code,
            action = e.action.code,
            targetType = e.targetType,
            targetId = e.targetId,
            metadata = e.metadata?.toJsonObject(),
            createdAt = e.createdAt.toString(),
        )
    }
}

@Serializable
internal data class PushTokenRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    @SerialName("user_id") val userId: String,
    val platform: String,
    val token: String,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): PushToken = PushToken(
        id = id,
        pharmacyId = pharmacyId,
        userId = userId,
        platform = platform,
        token = token,
        isActive = isActive,
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(t: PushToken): PushTokenRow = PushTokenRow(
            id = t.id,
            pharmacyId = t.pharmacyId,
            userId = t.userId,
            platform = t.platform,
            token = t.token,
            isActive = t.isActive,
            createdAt = t.createdAt.toString(),
            updatedAt = t.updatedAt.toString(),
            deletedAt = t.deletedAt?.toString(),
        )
    }
}

@Serializable
internal data class SubscriptionRow(
    val id: String,
    @SerialName("pharmacy_id") val pharmacyId: String,
    val plan: String,
    @SerialName("price_piastres") val pricePiastres: Long = 0L,
    val status: String,
    @SerialName("valid_until") val validUntil: String? = null,
    @SerialName("grace_until") val graceUntil: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
) {
    fun toDomain(): Subscription = Subscription(
        id = id,
        pharmacyId = pharmacyId,
        plan = plan,
        pricePiastres = pricePiastres,
        status = SubscriptionStatus.entries.firstOrNull { it.code.equals(status, ignoreCase = true) }
            ?: SubscriptionStatus.TRIAL,
        validUntil = parseInstantOrEpoch(validUntil),
        graceUntil = graceUntil?.let(::parseInstantOrEpoch),
        createdAt = parseInstantOrEpoch(createdAt),
        updatedAt = parseInstantOrEpoch(updatedAt ?: createdAt),
        deletedAt = deletedAt?.let(::parseInstantOrEpoch),
    )

    companion object {
        fun fromDomain(s: Subscription): SubscriptionRow = SubscriptionRow(
            id = s.id,
            pharmacyId = s.pharmacyId,
            plan = s.plan,
            pricePiastres = s.pricePiastres,
            status = s.status.code,
            validUntil = s.validUntil.toString(),
            graceUntil = s.graceUntil?.toString(),
            createdAt = s.createdAt.toString(),
            updatedAt = s.updatedAt.toString(),
            deletedAt = s.deletedAt?.toString(),
        )
    }
}
