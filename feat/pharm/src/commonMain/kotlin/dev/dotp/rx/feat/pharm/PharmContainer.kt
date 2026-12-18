package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.FakeFilePicker
import dev.dotp.rx.core.common.FilePicker
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.KeyValueStore
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UserSettingsStore
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.data.AddressRepository
import dev.dotp.rx.core.data.AuditRepository
import dev.dotp.rx.core.data.AuthRepository
import dev.dotp.rx.core.data.CatalogRepository
import dev.dotp.rx.core.data.CourierRepository
import dev.dotp.rx.core.data.CustomerRepository
import dev.dotp.rx.core.data.DeliveryZoneRepository
import dev.dotp.rx.core.data.FakeDataModule
import dev.dotp.rx.core.data.OrderChangeSource
import dev.dotp.rx.core.data.OrderRepository
import dev.dotp.rx.core.data.PharmacyRepository
import dev.dotp.rx.core.data.PrescriptionRepository
import dev.dotp.rx.core.data.RealtimeConnectionState
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.data.StaffRepository
import dev.dotp.rx.core.data.SubscriptionRepository
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.data.supabase.SupabaseDataModule
import dev.dotp.rx.core.model.Actor
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.CustomerDecision
import dev.dotp.rx.core.model.ItemAvailability
import dev.dotp.rx.core.model.MoneyMath
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Debug-only customer & clock hooks surfaced in the Pharmacy app when `debugTools = true`.
 * Null in release/non-debug configurations so simulator UI is omitted.
 */
interface CustomerSimulatorActions {
    suspend fun createIncomingDemoOrder(
        paymentMethod: PaymentMethod = PaymentMethod.CASH_ON_DELIVERY,
        withPrescription: Boolean = false,
    ): Outcome<Order>

    suspend fun customerConfirmQuote(orderId: String): Outcome<Order>
    suspend fun customerSubmitInstaPay(orderId: String, referenceCode: String = "IPN-884120"): Outcome<Order>
    suspend fun customerCancelOrder(orderId: String): Outcome<Order>
    suspend fun advanceClockSeconds(seconds: Int = 60): Instant
    suspend fun advanceTimeAndRunExpiry(minutes: Int = 35): List<Order>
}

interface PharmContainer : AppContainer {
    val backendMode: BackendMode
    val googleWebClientId: String
    val pharmacyId: String
    val timeProvider: TimeProvider
    val currentTimeFlow: StateFlow<Instant>
    val idGenerator: UuidV7Generator
    val authRepository: AuthRepository
    val pharmacyRepository: PharmacyRepository
    val staffRepository: StaffRepository
    val customerRepository: CustomerRepository
    val addressRepository: AddressRepository
    val catalogRepository: CatalogRepository
    val deliveryZoneRepository: DeliveryZoneRepository
    val courierRepository: CourierRepository
    val orderRepository: OrderRepository
    val prescriptionRepository: PrescriptionRepository
    val auditRepository: AuditRepository
    val subscriptionRepository: SubscriptionRepository
    val analyticsRepository: dev.dotp.rx.core.data.PharmacyAnalyticsRepository
    val filePicker: FilePicker
    val alertPlayer: AlertPlayer
    val userSettingsStore: UserSettingsStore
    val currentSession: StateFlow<Session?>
    val activePharmacy: StateFlow<Pharmacy?>
    val activeStaffUser: StateFlow<StaffUser?>
    val activeCourierIds: StateFlow<Set<String>>
    val subscription: StateFlow<Subscription?>
    val customerSimulatorActions: CustomerSimulatorActions?
    val realtimeConnectionState: StateFlow<RealtimeConnectionState>
    val orderSyncError: StateFlow<AppError?>

    fun generateId(): String
    suspend fun resolveCustomer(customerId: String): Outcome<Customer>
    fun viewerContextOrNull(): ViewerContext?
    suspend fun restoreSessionIfPresent()
    suspend fun refreshData()
    suspend fun stopRealtime() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class FakePharmContainer(
    private val advanceableClock: AdvanceableTimeProvider = AdvanceableTimeProvider(),
    seed: Long = 20261210L,
    enableDebugSimulator: Boolean = true,
    keyValueStore: KeyValueStore = InMemoryKeyValueStore(),
    override val filePicker: FilePicker = FakeFilePicker(),
    override val alertPlayer: AlertPlayer = FakeAlertPlayer(),
) : PharmContainer {

    val dataModule: FakeDataModule = FakeDataModule(
        timeProvider = advanceableClock,
        seed = seed,
        seedDemo = true,
    )

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val backendMode: BackendMode = BackendMode.FAKE
    override val googleWebClientId: String = ""

    override val pharmacyId: String = requireNotNull(dataModule.demoBundle?.pharmacy?.id) {
        "FakePharmContainer requires seeded demo pharmacy"
    }

    override val timeProvider: TimeProvider = advanceableClock
    override val currentTimeFlow: StateFlow<Instant> = advanceableClock.nowFlow
    override val idGenerator: UuidV7Generator = dataModule.server.idGenerator
    override val authRepository: AuthRepository = dataModule.authRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val staffRepository: StaffRepository = dataModule.staffRepository
    override val customerRepository: CustomerRepository = dataModule.scopedCustomers(pharmacyId)
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val catalogRepository: CatalogRepository = dataModule.scopedCatalog(pharmacyId)
    override val deliveryZoneRepository: DeliveryZoneRepository = dataModule.deliveryZoneRepository
    override val courierRepository: CourierRepository = dataModule.courierRepository
    override val orderRepository: OrderRepository = dataModule.scopedOrders(pharmacyId)
    override val prescriptionRepository: PrescriptionRepository = dataModule.scopedPrescriptions(pharmacyId)
    override val auditRepository: AuditRepository = dataModule.scopedAudit(pharmacyId)
    override val subscriptionRepository: SubscriptionRepository = dataModule.subscriptionRepository
    override val analyticsRepository: dev.dotp.rx.core.data.PharmacyAnalyticsRepository = dataModule.scopedAnalytics(pharmacyId)
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activePharmacy: StateFlow<Pharmacy?> = pharmacyRepository.observePharmacy(pharmacyId)
        .stateIn(scope, SharingStarted.Eagerly, dataModule.demoBundle?.pharmacy)

    override val activeStaffUser: StateFlow<StaffUser?> = currentSession
        .flatMapLatest { session ->
            if (session == null || session.role == null) {
                flowOf(null)
            } else {
                staffRepository.observeStaff(pharmacyId).combine(flowOf(session)) { staffList, s ->
                    staffList.firstOrNull { it.id == s.userId }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activeCourierIds: StateFlow<Set<String>> = currentSession
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(emptySet())
            } else {
                courierRepository.observeCouriers(pharmacyId).combine(flowOf(session)) { couriers, s ->
                    buildSet {
                        couriers
                            .filter { it.id == s.userId || it.staffUserId == s.userId }
                            .forEach { add(it.id) }
                        add(s.userId)
                    }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val subscription: StateFlow<Subscription?> = subscriptionRepository.observeSubscription(pharmacyId)
        .stateIn(scope, SharingStarted.Eagerly, dataModule.demoBundle?.subscription)

    override val customerSimulatorActions: CustomerSimulatorActions? =
        if (enableDebugSimulator) FakeCustomerSimulatorActions() else null

    override val realtimeConnectionState: StateFlow<RealtimeConnectionState> =
        MutableStateFlow(RealtimeConnectionState.DISCONNECTED).asStateFlow()

    override val orderSyncError: StateFlow<AppError?> =
        MutableStateFlow<AppError?>(null).asStateFlow()

    override fun generateId(): String = idGenerator.nextId()

    override fun viewerContextOrNull(): ViewerContext? {
        val session = currentSession.value ?: return null
        val role = activeStaffUser.value?.role ?: session.role
        return ViewerContext(
            userId = session.userId,
            role = role,
            pharmacyId = session.pharmacyId ?: pharmacyId,
            isPlatformAdmin = session.isPlatformAdmin,
        )
    }

    override suspend fun resolveCustomer(customerId: String): Outcome<Customer> {
        val viewer = viewerContextOrNull()
            ?: ViewerContext(
                userId = activeStaffUser.value?.id ?: "staff-viewer",
                role = currentSession.value?.role ?: StaffRole.PHARMACIST,
                pharmacyId = pharmacyId,
            )
        return customerRepository.getCustomer(pharmacyId, customerId, viewer)
    }

    override suspend fun restoreSessionIfPresent() = Unit

    override suspend fun refreshData() = Unit

    private inner class FakeCustomerSimulatorActions : CustomerSimulatorActions {
        private val demoCustomerId: String
            get() = dataModule.demoBundle?.customer?.id ?: "demo-customer"

        override suspend fun createIncomingDemoOrder(
            paymentMethod: PaymentMethod,
            withPrescription: Boolean,
        ): Outcome<Order> {
            val now = timeProvider.now()
            val orderId = generateId()
            val customer = dataModule.demoBundle?.customer
            val address = dataModule.demoBundle?.address
            val zone = dataModule.demoBundle?.zones?.firstOrNull()
            val products = catalogRepository.observeProducts(pharmacyId).first().filter { it.isActive }
            val chosenProducts = products.take(2)

            val items = chosenProducts.mapNotNull { product ->
                val unit = catalogRepository.observeProductUnits(pharmacyId, product.id).first()
                    .firstOrNull { it.isSellable } ?: return@mapNotNull null
                OrderItem(
                    id = generateId(),
                    pharmacyId = pharmacyId,
                    orderId = orderId,
                    productId = product.id,
                    productUnitId = unit.id,
                    requestedQty = 1,
                    nameAr = product.nameAr,
                    nameEn = product.nameEn,
                    unitPricePiastres = unit.pricePiastres,
                    availability = ItemAvailability.AVAILABLE,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            val subtotal = MoneyMath.subtotalPiastres(items)
            val fee = zone?.feePiastres ?: 1500L
            val total = MoneyMath.totalPiastres(subtotal, fee)

            val addressDetails = address?.let { a ->
                listOfNotNull(
                    a.building?.let { "Bldg $it" },
                    a.floor?.let { "Floor $it" },
                    a.apartment?.let { "Apt $it" },
                    a.landmark,
                ).joinToString(", ").ifEmpty { null }
            }

            val order = Order(
                id = orderId,
                pharmacyId = pharmacyId,
                customerId = customer?.id ?: demoCustomerId,
                customerNameSnapshot = customer?.fullName,
                customerPhoneSnapshot = customer?.phone,
                status = OrderStatus.SENT,
                paymentStatus = PaymentStatus.PENDING,
                paymentMethod = paymentMethod,
                deliveryAddressId = address?.id,
                addressLabelSnapshot = address?.label ?: "Home",
                addressStreetSnapshot = address?.street ?: "22 شارع 77، المعادي",
                addressDetailsSnapshot = addressDetails,
                deliveryZoneId = zone?.id ?: address?.deliveryZoneId,
                deliveryFeePiastres = fee,
                subtotalPiastres = subtotal,
                totalPiastres = total,
                customerNote = "DEBUG: Please deliver before evening.",
                hasPrescription = withPrescription || chosenProducts.any { it.requiresPrescription },
                createdAt = now,
                updatedAt = now,
            )

            val created = orderRepository.createOrder(
                pharmacyId = pharmacyId,
                order = order,
                items = items,
                actorId = customer?.id ?: demoCustomerId,
                autoSubmit = true,
            )
            if (created is Outcome.Success && (withPrescription || chosenProducts.any { it.requiresPrescription })) {
                prescriptionRepository.upload(
                    pharmacyId = pharmacyId,
                    orderId = orderId,
                    customerId = customer?.id ?: demoCustomerId,
                    fileName = "demo_rx_${now.toEpochMilliseconds()}.jpg",
                    mimeType = "image/jpeg",
                    bytes = "DEMO_RX_IMAGE".encodeToByteArray(),
                    retainUntil = now + 365.days,
                    notes = "Demo uploaded prescription",
                )
            }
            return created
        }

        override suspend fun customerConfirmQuote(orderId: String): Outcome<Order> {
            val items = orderRepository.observeOrderItems(pharmacyId, orderId).first()
            val decisions = items
                .filter { it.availability == ItemAvailability.ALTERNATIVE_PROPOSED }
                .associate { it.id to CustomerDecision.ACCEPTED }
            return orderRepository.customerConfirm(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = demoCustomerId,
                itemDecisions = decisions,
                note = "DEBUG simulator: customer accepted quote",
            )
        }

        override suspend fun customerSubmitInstaPay(orderId: String, referenceCode: String): Outcome<Order> =
            orderRepository.submitPayment(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actorId = demoCustomerId,
                referenceCode = referenceCode,
                note = "DEBUG simulator: customer sent InstaPay ref $referenceCode",
            )

        override suspend fun customerCancelOrder(orderId: String): Outcome<Order> =
            orderRepository.cancel(
                pharmacyId = pharmacyId,
                orderId = orderId,
                actor = Actor.CUSTOMER,
                actorId = demoCustomerId,
                note = "DEBUG simulator: cancelled by customer",
            )

        override suspend fun advanceClockSeconds(seconds: Int): Instant {
            advanceableClock.advanceBy(seconds.seconds)
            return advanceableClock.now()
        }

        override suspend fun advanceTimeAndRunExpiry(minutes: Int): List<Order> {
            advanceableClock.advanceBy(minutes.minutes)
            return dataModule.server.runExpiryJob(advanceableClock.now())
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SupabasePharmContainer(
    config: SupabaseConfig,
    keyValueStore: KeyValueStore,
    override val timeProvider: TimeProvider = dev.dotp.rx.core.common.SystemTimeProvider,
    override val filePicker: FilePicker = FakeFilePicker(),
    override val alertPlayer: AlertPlayer = FakeAlertPlayer(),
    httpEngine: HttpClientEngine? = null,
    orderChangeSourceOverride: OrderChangeSource? = null,
    coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : PharmContainer {

    private val scope: CoroutineScope = coroutineScope

    val dataModule: SupabaseDataModule = SupabaseDataModule(
        config = config,
        keyValueStore = keyValueStore,
        timeProvider = timeProvider,
        httpEngine = httpEngine,
        defaultPharmacyIdProvider = { currentSession.value?.pharmacyId },
        enableRealtime = true,
        checkPlatformAdmin = false,
        orderChangeSourceOverride = orderChangeSourceOverride,
        scope = scope,
    )

    override val backendMode: BackendMode = BackendMode.SUPABASE
    override val googleWebClientId: String = config.googleWebClientId
    override val currentTimeFlow: StateFlow<Instant> = MutableStateFlow(timeProvider.now())
    override val idGenerator: UuidV7Generator = dataModule.idGenerator
    override val authRepository: AuthRepository = dataModule.authRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val staffRepository: StaffRepository = dataModule.staffRepository
    override val customerRepository: CustomerRepository = dataModule.customerRepository
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val catalogRepository: CatalogRepository = dataModule.catalogRepository
    override val deliveryZoneRepository: DeliveryZoneRepository = dataModule.deliveryZoneRepository
    override val courierRepository: CourierRepository = dataModule.courierRepository
    override val orderRepository: OrderRepository = dataModule.orderRepository
    override val prescriptionRepository: PrescriptionRepository = dataModule.prescriptionRepository
    override val auditRepository: AuditRepository = dataModule.auditRepository
    override val subscriptionRepository: SubscriptionRepository = dataModule.subscriptionRepository
    override val analyticsRepository: dev.dotp.rx.core.data.PharmacyAnalyticsRepository = dataModule.analyticsRepository
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val realtimeConnectionState: StateFlow<RealtimeConnectionState> =
        dataModule.orderChangeSource.connectionState

    override val orderSyncError: StateFlow<AppError?> =
        dataModule.lastOrderSyncError

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            currentSession
                .distinctUntilChanged { a, b ->
                    a?.userId == b?.userId &&
                        a?.role == b?.role &&
                        a?.pharmacyId == b?.pharmacyId
                }
                .collect { session ->
                    val pid = session?.pharmacyId?.ifBlank { null }
                    if (session?.role != null && pid != null) {
                        dataModule.orderChangeSource.start(pid)
                    } else {
                        dataModule.orderChangeSource.stop()
                    }
                }
        }
    }

    override val pharmacyId: String
        get() = currentSession.value?.pharmacyId.orEmpty()

    override val activePharmacy: StateFlow<Pharmacy?> = currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId
            if (pid.isNullOrBlank()) flowOf(null) else pharmacyRepository.observePharmacy(pid)
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activeStaffUser: StateFlow<StaffUser?> = currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId
            if (session == null || session.role == null || pid.isNullOrBlank()) {
                flowOf(null)
            } else {
                staffRepository.observeStaff(pid).combine(flowOf(session)) { staffList, s ->
                    staffList.firstOrNull { it.id == s.userId }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val activeCourierIds: StateFlow<Set<String>> = currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId
            if (session == null || session.role == null || pid.isNullOrBlank()) {
                flowOf(emptySet())
            } else {
                courierRepository.observeCouriers(pid).combine(flowOf(session)) { couriers, s ->
                    buildSet {
                        couriers
                            .filter { it.id == s.userId || it.staffUserId == s.userId }
                            .forEach { add(it.id) }
                        add(s.userId)
                    }
                }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    override val subscription: StateFlow<Subscription?> = currentSession
        .flatMapLatest { session ->
            val pid = session?.pharmacyId
            if (session == null || session.role == null || pid.isNullOrBlank()) {
                flowOf(null)
            } else {
                subscriptionRepository.observeSubscription(pid)
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val customerSimulatorActions: CustomerSimulatorActions? = null

    override fun generateId(): String = idGenerator.nextId()

    override fun viewerContextOrNull(): ViewerContext? {
        val session = currentSession.value ?: return null
        val role = activeStaffUser.value?.role ?: session.role
        return ViewerContext(
            userId = session.userId,
            role = role,
            pharmacyId = session.pharmacyId,
            isPlatformAdmin = session.isPlatformAdmin,
        )
    }

    override suspend fun resolveCustomer(customerId: String): Outcome<Customer> {
        val pid = pharmacyId
        if (pid.isBlank()) {
            return Outcome.Failure(AppError.Unauthorized("No active pharmacy link"))
        }
        val viewer = viewerContextOrNull()
            ?: return Outcome.Failure(AppError.Unauthorized("Not authenticated"))
        return customerRepository.getCustomer(pid, customerId, viewer)
    }

    override suspend fun restoreSessionIfPresent() {
        var session = dataModule.authRepository.restoreSessionIfPresent()
        if (session != null && session.role == null) {
            dataModule.authRepository.claimStaffInvite()
            session = authRepository.session.first()
        }
        val pid = session?.pharmacyId?.ifBlank { null }
        if (session?.role != null && pid != null) {
            dataModule.orderChangeSource.start(pid)
        } else {
            dataModule.orderChangeSource.stop()
        }
        dataModule.refreshAll()
    }

    override suspend fun refreshData() {
        dataModule.refreshAll()
    }

    override suspend fun stopRealtime() {
        dataModule.orderChangeSource.stop()
    }
}
