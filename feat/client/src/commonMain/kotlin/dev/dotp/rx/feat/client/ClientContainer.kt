package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.KeyValueStore
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.SystemTimeProvider
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UserSettingsStore
import dev.dotp.rx.core.data.AddressRepository
import dev.dotp.rx.core.data.AuthRepository
import dev.dotp.rx.core.data.CatalogRepository
import dev.dotp.rx.core.data.ConsentRepository
import dev.dotp.rx.core.data.CourierRepository
import dev.dotp.rx.core.data.CustomerRepository
import dev.dotp.rx.core.data.DeliveryZoneRepository
import dev.dotp.rx.core.data.FakeDataModule
import dev.dotp.rx.core.data.OrderRepository
import dev.dotp.rx.core.data.PharmacyRepository
import dev.dotp.rx.core.data.PrescriptionRepository
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.data.supabase.SupabaseDataModule
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.SaleUnitType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Platform-neutral prescription file payload returned by [PrescriptionPicker].
 */
data class PrescriptionAttachment(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val notes: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PrescriptionAttachment) return false
        return fileName == other.fileName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes) &&
            notes == other.notes
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + (notes?.hashCode() ?: 0)
        return result
    }
}

/**
 * Platform abstraction for selecting/capturing a prescription image or document.
 * Real Android/iOS pickers replace [FakePrescriptionPicker] in later hardware phases (IOS_TODO.md).
 */
interface PrescriptionPicker {
    suspend fun pickPrescription(): Outcome<PrescriptionAttachment?>
}

/**
 * Deterministic in-memory [PrescriptionPicker] yielding a sample placeholder payload.
 */
class FakePrescriptionPicker(
    private val timeProvider: TimeProvider,
) : PrescriptionPicker {
    override suspend fun pickPrescription(): Outcome<PrescriptionAttachment?> {
        val stamp = timeProvider.nowEpochMillis()
        val payload = "RX_DEMO_PLACEHOLDER_$stamp".encodeToByteArray()
        return Outcome.Success(
            PrescriptionAttachment(
                fileName = "rx_$stamp.jpg",
                mimeType = "image/jpeg",
                bytes = payload,
            ),
        )
    }
}

@Immutable
data class CartLineItem(
    val productId: String,
    val productUnitId: String,
    val nameAr: String,
    val nameEn: String,
    val unitType: SaleUnitType,
    val unitsPerPack: Int,
    val unitPricePiastres: Long,
    val requiresPrescription: Boolean,
    val quantity: Int,
)

@Immutable
data class CartState(
    val items: List<CartLineItem> = emptyList(),
    val customerNote: String = "",
    val attachment: PrescriptionAttachment? = null,
    val selectedAddressId: String? = null,
    val selectedPaymentMethod: PaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
) {
    val totalItemCount: Int get() = items.sumOf { it.quantity }
    val hasRxItems: Boolean get() = items.any { it.requiresPrescription }
}

/**
 * Shared reactive in-memory cart state scoped to one [ClientContainer] instance (no globals).
 */
class ClientCartStore {
    private val _state = MutableStateFlow(CartState())
    val state: StateFlow<CartState> = _state.asStateFlow()

    fun addItem(
        product: Product,
        unit: ProductUnit,
        delta: Int = 1,
    ) {
        if (delta <= 0) return
        _state.update { current ->
            val existingIndex = current.items.indexOfFirst { it.productUnitId == unit.id }
            val updatedItems = if (existingIndex >= 0) {
                current.items.mapIndexed { idx, item ->
                    if (idx == existingIndex) item.copy(quantity = item.quantity + delta) else item
                }
            } else {
                current.items + CartLineItem(
                    productId = product.id,
                    productUnitId = unit.id,
                    nameAr = product.nameAr,
                    nameEn = product.nameEn,
                    unitType = unit.unitType,
                    unitsPerPack = unit.unitsPerPack,
                    unitPricePiastres = unit.pricePiastres,
                    requiresPrescription = product.requiresPrescription,
                    quantity = delta,
                )
            }
            current.copy(items = updatedItems)
        }
    }

    fun updateQuantity(productUnitId: String, newQuantity: Int) {
        _state.update { current ->
            val updated = if (newQuantity <= 0) {
                current.items.filterNot { it.productUnitId == productUnitId }
            } else {
                current.items.map { item ->
                    if (item.productUnitId == productUnitId) item.copy(quantity = newQuantity) else item
                }
            }
            current.copy(items = updated)
        }
    }

    fun switchUnit(oldProductUnitId: String, newUnit: ProductUnit) {
        if (oldProductUnitId == newUnit.id) return
        _state.update { current ->
            val target = current.items.firstOrNull { it.productUnitId == oldProductUnitId } ?: return@update current
            val existingSameUnit = current.items.firstOrNull { it.productUnitId == newUnit.id }
            val rebuilt = current.items.mapNotNull { item ->
                when (item.productUnitId) {
                    oldProductUnitId -> if (existingSameUnit != null) {
                        null
                    } else {
                        target.copy(
                            productUnitId = newUnit.id,
                            unitType = newUnit.unitType,
                            unitsPerPack = newUnit.unitsPerPack,
                            unitPricePiastres = newUnit.pricePiastres,
                        )
                    }
                    newUnit.id -> item.copy(quantity = item.quantity + target.quantity)
                    else -> item
                }
            }
            current.copy(items = rebuilt)
        }
    }

    fun setNote(note: String) {
        _state.update { it.copy(customerNote = note) }
    }

    fun setAttachment(attachment: PrescriptionAttachment?) {
        _state.update { it.copy(attachment = attachment) }
    }

    fun selectAddress(addressId: String?) {
        _state.update { it.copy(selectedAddressId = addressId) }
    }

    fun selectPaymentMethod(method: PaymentMethod) {
        _state.update { it.copy(selectedPaymentMethod = method) }
    }

    fun clear() {
        _state.value = CartState()
    }
}

/**
 * Debug-only staff transition hooks exposed for [PharmacySimulatorSheet] when `debugTools = true`.
 * Null in release/non-debug configurations so simulator UI is omitted.
 */
interface DebugSimulatorActions {
    suspend fun startReview(orderId: String): Outcome<Order>
    suspend fun proposeQuote(orderId: String): Outcome<Order>
    suspend fun startDelivery(orderId: String): Outcome<Order>
    suspend fun confirmPayment(orderId: String): Outcome<Order>
    suspend fun markDelivered(orderId: String): Outcome<Order>
    suspend fun reject(orderId: String): Outcome<Order>
    suspend fun advanceTimeAndRunExpiry(minutes: Int = 35): List<Order>
}

/**
 * Manual dependency container contract for `:feat:client`.
 */
interface ClientContainer : AppContainer {
    val backendMode: BackendMode
    val googleWebClientId: String
    val pharmacyId: String
    val timeProvider: TimeProvider
    val currentTimeFlow: StateFlow<Instant>
    val authRepository: AuthRepository
    val pharmacyRepository: PharmacyRepository
    val customerRepository: CustomerRepository
    val addressRepository: AddressRepository
    val catalogRepository: CatalogRepository
    val deliveryZoneRepository: DeliveryZoneRepository
    val courierRepository: CourierRepository
    val orderRepository: OrderRepository
    val prescriptionRepository: PrescriptionRepository
    val consentRepository: ConsentRepository
    val prescriptionPicker: PrescriptionPicker
    val cartStore: ClientCartStore
    val userSettingsStore: UserSettingsStore
    val currentSession: StateFlow<Session?>
    val activePharmacy: StateFlow<Pharmacy?>
    val activeCustomer: StateFlow<Customer?>
    val debugSimulatorActions: DebugSimulatorActions?

    fun generateId(): String
    suspend fun loadCustomerForSession(): Outcome<Customer?>
    suspend fun ensureCustomerForSession(normalizedPhone: String, fullName: String? = null): Outcome<Customer>
    suspend fun restoreSessionIfPresent()
    suspend fun refreshData()
    fun setActiveCustomer(customer: Customer?)
}

/**
 * Deterministic in-memory [ClientContainer] backed by [FakeDataModule].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeClientContainer(
    private val advanceableClock: AdvanceableTimeProvider = AdvanceableTimeProvider(),
    seed: Long = 20261210L,
    enableDebugSimulator: Boolean = true,
    keyValueStore: KeyValueStore = InMemoryKeyValueStore(),
) : ClientContainer {

    val dataModule: FakeDataModule = FakeDataModule(
        timeProvider = advanceableClock,
        seed = seed,
        seedDemo = true,
    )

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val backendMode: BackendMode = BackendMode.FAKE
    override val googleWebClientId: String = ""

    override val pharmacyId: String = requireNotNull(dataModule.demoBundle?.pharmacy?.id) {
        "FakeClientContainer requires seeded demo pharmacy"
    }

    override val timeProvider: TimeProvider = advanceableClock
    override val currentTimeFlow: StateFlow<Instant> = advanceableClock.nowFlow
    override val authRepository: AuthRepository = dataModule.authRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val customerRepository: CustomerRepository = dataModule.scopedCustomers(pharmacyId)
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val catalogRepository: CatalogRepository = dataModule.scopedCatalog(pharmacyId)
    override val deliveryZoneRepository: DeliveryZoneRepository = dataModule.deliveryZoneRepository
    override val courierRepository: CourierRepository = dataModule.courierRepository
    override val orderRepository: OrderRepository = dataModule.scopedOrders(pharmacyId)
    override val prescriptionRepository: PrescriptionRepository = dataModule.scopedPrescriptions(pharmacyId)
    override val consentRepository: ConsentRepository = dataModule.consentRepository
    override val prescriptionPicker: PrescriptionPicker = FakePrescriptionPicker(advanceableClock)
    override val cartStore: ClientCartStore = ClientCartStore()
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activePharmacy: StateFlow<Pharmacy?> = pharmacyRepository.observePharmacy(pharmacyId)
        .stateIn(scope, SharingStarted.Eagerly, dataModule.demoBundle?.pharmacy)

    private val _activeCustomer = MutableStateFlow<Customer?>(null)
    override val activeCustomer: StateFlow<Customer?> = _activeCustomer.asStateFlow()

    override fun setActiveCustomer(customer: Customer?) {
        _activeCustomer.value = customer
    }

    init {
        scope.launch {
            combine(currentSession, customerRepository.observeCustomers(pharmacyId)) { session, customers ->
                if (session == null) {
                    null
                } else {
                    customers.firstOrNull { it.id == session.userId || it.authUserId == session.userId }
                }
            }.collect { matched ->
                if (matched != null) {
                    _activeCustomer.value = matched
                } else if (currentSession.value == null) {
                    _activeCustomer.value = null
                }
            }
        }
    }

    override val debugSimulatorActions: DebugSimulatorActions? =
        if (enableDebugSimulator) FakeDebugSimulatorActions() else null

    override fun generateId(): String = dataModule.server.idGenerator.nextId()

    override suspend fun loadCustomerForSession(): Outcome<Customer?> {
        val session = authRepository.session.first()
            ?: return Outcome.Failure(AppError.Unauthorized("No active session"))
        val customer = customerRepository.observeCustomers(pharmacyId).first()
            .filter { it.pharmacyId == pharmacyId && it.deletedAt == null }
            .sortedByDescending { it.createdAt }
            .firstOrNull {
                it.id == session.userId || it.authUserId == session.userId || (it.phone.isNotBlank() && it.phone == session.userId)
            }
        if (customer != null) {
            _activeCustomer.value = customer
        }
        return Outcome.Success(customer)
    }

    override suspend fun ensureCustomerForSession(normalizedPhone: String, fullName: String?): Outcome<Customer> {
        val session = authRepository.session.first()
            ?: return Outcome.Failure(AppError.Unauthorized("No active session"))
        val cleanName = fullName?.trim()?.takeIf { it.isNotEmpty() }
        val existing = customerRepository.observeCustomers(pharmacyId).first().firstOrNull {
            it.id == session.userId || it.authUserId == session.userId || it.phone == normalizedPhone
        }
        if (existing != null) {
            val res = if (cleanName != null && (existing.phone != normalizedPhone || existing.fullName != cleanName)) {
                customerRepository.upsertCustomer(
                    pharmacyId,
                    existing.copy(fullName = cleanName, phone = normalizedPhone, updatedAt = timeProvider.now()),
                )
            } else {
                Outcome.Success(existing)
            }
            if (res is Outcome.Success) {
                _activeCustomer.value = res.value
            }
            return res
        }

        val now = timeProvider.now()
        val zones: List<DeliveryZone> = deliveryZoneRepository.observeZones(pharmacyId).first()
        val defaultZoneId = zones.firstOrNull()?.id
        var storedCustomer = when (
            val res = authRepository.claimOrCreateCustomerProfile(
                pharmacyId = pharmacyId,
                fullName = cleanName ?: normalizedPhone,
                phone = normalizedPhone,
            )
        ) {
            is Outcome.Success -> res.value
            is Outcome.Failure -> return res
        }
        val existingAddresses = addressRepository.observeAddressesForCustomer(pharmacyId, storedCustomer.id).first()
        if (existingAddresses.isEmpty()) {
            val addressId = generateId()
            val defaultAddress = Address(
                id = addressId,
                pharmacyId = pharmacyId,
                customerId = storedCustomer.id,
                label = "Default",
                street = "12 شارع 9، المعادي",
                deliveryZoneId = defaultZoneId,
                isDefault = true,
                createdAt = now,
                updatedAt = now,
            )
            addressRepository.upsertAddress(pharmacyId, defaultAddress)
            if (storedCustomer.defaultAddressId == null) {
                val updated = customerRepository.upsertCustomer(
                    pharmacyId,
                    storedCustomer.copy(defaultAddressId = addressId, updatedAt = now),
                )
                if (updated is Outcome.Success) {
                    storedCustomer = updated.value
                }
            }
        }
        _activeCustomer.value = storedCustomer
        return Outcome.Success(storedCustomer)
    }

    override suspend fun restoreSessionIfPresent() {
        val session = authRepository.session.first()
        if (session != null) {
            loadCustomerForSession()
        }
    }

    override suspend fun refreshData() = Unit

    private inner class FakeDebugSimulatorActions : DebugSimulatorActions {
        private val staffActorId: String
            get() = dataModule.demoBundle?.staff?.firstOrNull()?.id ?: "debug-staff"

        private val courierId: String?
            get() = dataModule.demoBundle?.courier?.id

        override suspend fun startReview(orderId: String): Outcome<Order> =
            orderRepository.startReview(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                note = "DEBUG simulator: started pharmacist review",
            )

        override suspend fun proposeQuote(orderId: String): Outcome<Order> {
            val items = orderRepository.observeOrderItems(pharmacyId, orderId).first()
            val catalogProducts = catalogRepository.observeProducts(pharmacyId).first()
            val firstProduct = catalogProducts.firstOrNull()
            val firstUnit = firstProduct?.let { catalogRepository.observeProductUnits(pharmacyId, it.id).first().firstOrNull() }
            val updatedItems = if (items.size >= 2) {
                items.mapIndexed { idx, item ->
                    when (idx) {
                        0 -> item.copy(
                            availability = ItemAvailability.UNAVAILABLE,
                            customerDecision = CustomerDecision.PENDING,
                        )
                        1 -> {
                            val altProd = firstProduct ?: catalogProducts.lastOrNull()
                            val altUnit = altProd?.let {
                                catalogRepository.observeProductUnits(pharmacyId, it.id).first().firstOrNull()
                            }
                            item.copy(
                                availability = ItemAvailability.ALTERNATIVE_PROPOSED,
                                alternativeProductId = altProd?.id ?: item.productId,
                                alternativeProductUnitId = altUnit?.id ?: item.productUnitId,
                                alternativeNameAr = altProd?.nameAr ?: "بديل الصيدلي المقترح",
                                alternativeNameEn = altProd?.nameEn ?: "Pharmacist Proposed Alternative",
                                alternativeQty = item.requestedQty,
                                alternativeUnitPricePiastres = altUnit?.pricePiastres ?: item.unitPricePiastres,
                                customerDecision = CustomerDecision.PENDING,
                            )
                        }
                        else -> item.copy(availability = ItemAvailability.AVAILABLE)
                    }
                }
            } else if (items.size == 1) {
                val item = items.first()
                listOf(
                    item.copy(
                        availability = ItemAvailability.ALTERNATIVE_PROPOSED,
                        alternativeProductId = firstProduct?.id ?: item.productId,
                        alternativeProductUnitId = firstUnit?.id ?: item.productUnitId,
                        alternativeNameAr = firstProduct?.nameAr ?: "بديل متاح",
                        alternativeNameEn = firstProduct?.nameEn ?: "Available Alternative",
                        alternativeQty = item.requestedQty,
                        alternativeUnitPricePiastres = firstUnit?.pricePiastres ?: item.unitPricePiastres,
                        customerDecision = CustomerDecision.PENDING,
                    ),
                )
            } else if (firstProduct != null && firstUnit != null) {
                val now = timeProvider.now()
                listOf(
                    dev.dotp.rx.core.model.OrderItem(
                        id = generateId(),
                        pharmacyId = pharmacyId,
                        orderId = orderId,
                        productId = firstProduct.id,
                        productUnitId = firstUnit.id,
                        requestedQty = 1,
                        nameAr = firstProduct.nameAr,
                        nameEn = firstProduct.nameEn,
                        unitPricePiastres = firstUnit.pricePiastres,
                        availability = ItemAvailability.AVAILABLE,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            } else {
                emptyList()
            }

            return orderRepository.proposeQuote(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                updatedItems = updatedItems,
                note = "DEBUG simulator: quote ready for customer confirmation",
            )
        }

        override suspend fun startDelivery(orderId: String): Outcome<Order> =
            orderRepository.startDelivery(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                courierId = courierId,
                note = "DEBUG simulator: courier dispatched",
            )

        override suspend fun confirmPayment(orderId: String): Outcome<Order> =
            orderRepository.confirmPayment(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                note = "DEBUG simulator: payment confirmed",
            )

        override suspend fun markDelivered(orderId: String): Outcome<Order> =
            orderRepository.markDelivered(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                note = "DEBUG simulator: order delivered",
            )

        override suspend fun reject(orderId: String): Outcome<Order> =
            orderRepository.reject(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = staffActorId,
                note = "DEBUG simulator: order rejected",
            )

        override suspend fun advanceTimeAndRunExpiry(minutes: Int): List<Order> {
            advanceableClock.advanceBy(minutes.minutes)
            return dataModule.server.runExpiryJob(advanceableClock.now())
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabaseClientContainer(
    private val config: SupabaseConfig,
    keyValueStore: KeyValueStore,
    override val timeProvider: TimeProvider = SystemTimeProvider,
    override val prescriptionPicker: PrescriptionPicker = FakePrescriptionPicker(timeProvider),
) : ClientContainer {

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _pharmacyId = MutableStateFlow("")

    val dataModule: SupabaseDataModule = SupabaseDataModule(
        config = config,
        keyValueStore = keyValueStore,
        timeProvider = timeProvider,
        defaultPharmacyIdProvider = { _pharmacyId.value.ifBlank { null } },
    )

    override val backendMode: BackendMode = BackendMode.SUPABASE
    override val googleWebClientId: String = config.googleWebClientId
    override val pharmacyId: String get() = _pharmacyId.value
    override val currentTimeFlow: StateFlow<Instant> = MutableStateFlow(timeProvider.now())
    override val authRepository: AuthRepository = dataModule.authRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val customerRepository: CustomerRepository = dataModule.customerRepository
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val catalogRepository: CatalogRepository = dataModule.catalogRepository
    override val deliveryZoneRepository: DeliveryZoneRepository = dataModule.deliveryZoneRepository
    override val courierRepository: CourierRepository = dataModule.courierRepository
    override val orderRepository: OrderRepository = dataModule.orderRepository
    override val prescriptionRepository: PrescriptionRepository = dataModule.prescriptionRepository
    override val consentRepository: ConsentRepository = dataModule.consentRepository
    override val cartStore: ClientCartStore = ClientCartStore()
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activePharmacy: StateFlow<Pharmacy?> = _pharmacyId
        .flatMapLatest { pid ->
            if (pid.isBlank()) flowOf(null) else pharmacyRepository.observePharmacy(pid)
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _activeCustomer = MutableStateFlow<Customer?>(null)
    override val activeCustomer: StateFlow<Customer?> = _activeCustomer.asStateFlow()

    override fun setActiveCustomer(customer: Customer?) {
        _activeCustomer.value = customer
    }

    init {
        scope.launch {
            combine(_pharmacyId, currentSession) { pid, session -> pid to session }
                .flatMapLatest { (pid, session) ->
                    if (pid.isBlank() || session == null) {
                        flowOf(null)
                    } else {
                        customerRepository.observeCustomers(pid).map { list ->
                            list.firstOrNull { it.id == session.userId || it.authUserId == session.userId }
                        }
                    }
                }.collect { matched ->
                    if (matched != null) {
                        _activeCustomer.value = matched
                    } else if (currentSession.value == null) {
                        _activeCustomer.value = null
                    }
                }
        }
    }

    override val debugSimulatorActions: DebugSimulatorActions? = null

    override fun generateId(): String = dataModule.idGenerator.nextId()

    private suspend fun ensurePharmacyResolved(): String? {
        val existing = _pharmacyId.value
        if (existing.isNotBlank()) return existing
        val resolved = (dataModule.pharmacyRepository.findPharmacyBySlug(config.defaultPharmacySlug)
            ?: dataModule.pharmacyRepository.findAnyActivePharmacy())?.id
        if (!resolved.isNullOrBlank()) {
            _pharmacyId.value = resolved
        }
        return resolved?.takeIf { it.isNotBlank() }
    }

    override suspend fun loadCustomerForSession(): Outcome<Customer?> {
        val pid = ensurePharmacyResolved()
            ?: return Outcome.Failure(AppError.NotFound("Pharmacy"))
        authRepository.session.first()
            ?: return Outcome.Failure(AppError.Unauthorized("Please sign in first"))
        val res = dataModule.authRepository.loadCustomerForSession(pid)
        if (res is Outcome.Success) {
            _activeCustomer.value = res.value
        }
        return res
    }

    override suspend fun ensureCustomerForSession(normalizedPhone: String, fullName: String?): Outcome<Customer> {
        val pid = ensurePharmacyResolved()
            ?: return Outcome.Failure(AppError.NotFound("Pharmacy"))
        val cleanName = fullName?.trim()?.takeIf { it.isNotEmpty() } ?: normalizedPhone
        val storedCustomer = when (
            val res = authRepository.claimOrCreateCustomerProfile(
                pharmacyId = pid,
                fullName = cleanName,
                phone = normalizedPhone,
            )
        ) {
            is Outcome.Success -> res.value
            is Outcome.Failure -> return res
        }
        _activeCustomer.value = storedCustomer
        dataModule.refreshAll()
        return Outcome.Success(storedCustomer)
    }

    override suspend fun restoreSessionIfPresent() {
        ensurePharmacyResolved()
        val restored = dataModule.authRepository.restoreSessionIfPresent()
        val restoredPid = restored?.pharmacyId?.takeIf { it.isNotBlank() }
        if (restoredPid != null && _pharmacyId.value.isBlank()) {
            _pharmacyId.value = restoredPid
        }
        dataModule.refreshAll()
    }

    override suspend fun refreshData() {
        ensurePharmacyResolved()
        dataModule.refreshAll()
    }
}
