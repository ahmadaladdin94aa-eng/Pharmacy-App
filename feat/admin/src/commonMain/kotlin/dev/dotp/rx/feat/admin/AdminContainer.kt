package dev.dotp.rx.feat.admin

import dev.dotp.rx.core.common.AdvanceableTimeProvider
import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.InMemoryKeyValueStore
import dev.dotp.rx.core.common.KeyValueStore
import dev.dotp.rx.core.common.SystemTimeProvider
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UserSettingsStore
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.data.AddressRepository
import dev.dotp.rx.core.data.AuthRepository
import dev.dotp.rx.core.data.FakeDataModule
import dev.dotp.rx.core.data.OrderRepository
import dev.dotp.rx.core.data.PharmacyRepository
import dev.dotp.rx.core.data.PlatformRepository
import dev.dotp.rx.core.data.PrescriptionRepository
import dev.dotp.rx.core.data.Session
import dev.dotp.rx.core.data.SubscriptionRepository
import dev.dotp.rx.core.data.ViewerContext
import dev.dotp.rx.core.data.supabase.BackendMode
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.core.data.supabase.SupabaseDataModule
import dev.dotp.rx.core.model.MoneyMath
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderItem
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.PaymentMethod
import dev.dotp.rx.core.model.PaymentStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.days

interface AdminContainer : AppContainer {
    val backendMode: BackendMode
    val googleWebClientId: String
    val timeProvider: TimeProvider
    val idGenerator: UuidV7Generator
    val authRepository: AuthRepository
    val platformRepository: PlatformRepository
    val pharmacyRepository: PharmacyRepository
    val orderRepository: OrderRepository
    val addressRepository: AddressRepository
    val prescriptionRepository: PrescriptionRepository
    val subscriptionRepository: SubscriptionRepository
    val userSettingsStore: UserSettingsStore
    val currentSession: StateFlow<Session?>

    fun generateId(): String
    fun adminViewerOrNull(): ViewerContext?
    suspend fun restoreSessionIfPresent()
    suspend fun refreshData()
}

class FakeAdminContainer(
    private val advanceableClock: AdvanceableTimeProvider = AdvanceableTimeProvider(),
    seed: Long = 20261210L,
    keyValueStore: KeyValueStore = InMemoryKeyValueStore(),
    seedSampleOrders: Boolean = true,
) : AdminContainer {

    val dataModule: FakeDataModule = FakeDataModule(
        timeProvider = advanceableClock,
        seed = seed,
        seedDemo = true,
    )

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override val backendMode: BackendMode = BackendMode.FAKE
    override val googleWebClientId: String = ""
    override val timeProvider: TimeProvider = advanceableClock
    override val idGenerator: UuidV7Generator = dataModule.server.idGenerator
    override val authRepository: AuthRepository = dataModule.authRepository
    override val platformRepository: PlatformRepository = dataModule.platformRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val orderRepository: OrderRepository = dataModule.orderRepository
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val prescriptionRepository: PrescriptionRepository = dataModule.prescriptionRepository
    override val subscriptionRepository: SubscriptionRepository = dataModule.subscriptionRepository
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        if (seedSampleOrders) {
            runBlocking {
                listOfNotNull(dataModule.demoBundle, dataModule.secondDemoBundle).forEach { bundle ->
                    val product = bundle.products.firstOrNull() ?: return@forEach
                    val unit = bundle.productUnits.firstOrNull { it.productId == product.id } ?: return@forEach
                    val zone = bundle.zones.firstOrNull()
                    val now = advanceableClock.now()
                    val orderId = generateId()
                    val item = OrderItem(
                        id = generateId(),
                        pharmacyId = bundle.pharmacy.id,
                        orderId = orderId,
                        productId = product.id,
                        productUnitId = unit.id,
                        requestedQty = 1,
                        nameAr = product.nameAr,
                        nameEn = product.nameEn,
                        unitPricePiastres = unit.pricePiastres,
                        createdAt = now,
                        updatedAt = now,
                    )
                    val subtotal = MoneyMath.subtotalPiastres(listOf(item))
                    val fee = zone?.feePiastres ?: 1500L
                    val order = Order(
                        id = orderId,
                        pharmacyId = bundle.pharmacy.id,
                        customerId = bundle.customer.id,
                        customerNameSnapshot = bundle.customer.fullName,
                        customerPhoneSnapshot = bundle.customer.phone,
                        status = OrderStatus.SENT,
                        paymentStatus = PaymentStatus.PENDING,
                        paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
                        deliveryAddressId = bundle.address.id,
                        addressLabelSnapshot = bundle.address.label,
                        addressStreetSnapshot = bundle.address.street,
                        deliveryZoneId = zone?.id,
                        deliveryFeePiastres = fee,
                        subtotalPiastres = subtotal,
                        totalPiastres = MoneyMath.totalPiastres(subtotal, fee),
                        hasPrescription = true,
                        createdAt = now,
                        updatedAt = now,
                    )
                    orderRepository.createOrder(
                        pharmacyId = bundle.pharmacy.id,
                        order = order,
                        items = listOf(item),
                        actorId = bundle.customer.id,
                        autoSubmit = true,
                    )
                    prescriptionRepository.upload(
                        pharmacyId = bundle.pharmacy.id,
                        orderId = orderId,
                        customerId = bundle.customer.id,
                        fileName = "sample_rx_${bundle.pharmacy.slug}.jpg",
                        mimeType = "image/jpeg",
                        bytes = "ADMIN_DEMO_RX".encodeToByteArray(),
                        retainUntil = now + 365.days,
                        notes = "Sample prescription for admin inspection",
                    )
                }
            }
        }
    }

    override fun generateId(): String = idGenerator.nextId()

    override fun adminViewerOrNull(): ViewerContext? {
        val s = currentSession.value ?: return null
        if (!s.isPlatformAdmin) return null
        return ViewerContext(
            userId = s.userId,
            role = null,
            pharmacyId = null,
            isPlatformAdmin = true,
        )
    }

    override suspend fun restoreSessionIfPresent() = Unit

    override suspend fun refreshData() = Unit
}

class SupabaseAdminContainer(
    config: SupabaseConfig,
    keyValueStore: KeyValueStore,
    override val timeProvider: TimeProvider = SystemTimeProvider,
) : AdminContainer {

    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val dataModule: SupabaseDataModule = SupabaseDataModule(
        config = config,
        keyValueStore = keyValueStore,
        timeProvider = timeProvider,
    )

    override val backendMode: BackendMode = BackendMode.SUPABASE
    override val googleWebClientId: String = config.googleWebClientId
    override val idGenerator: UuidV7Generator = dataModule.idGenerator
    override val authRepository: AuthRepository = dataModule.authRepository
    override val platformRepository: PlatformRepository = dataModule.platformRepository
    override val pharmacyRepository: PharmacyRepository = dataModule.pharmacyRepository
    override val orderRepository: OrderRepository = dataModule.orderRepository
    override val addressRepository: AddressRepository = dataModule.addressRepository
    override val prescriptionRepository: PrescriptionRepository = dataModule.prescriptionRepository
    override val subscriptionRepository: SubscriptionRepository = dataModule.subscriptionRepository
    override val userSettingsStore: UserSettingsStore = UserSettingsStore(keyValueStore)

    override val currentSession: StateFlow<Session?> = authRepository.session
        .stateIn(scope, SharingStarted.Eagerly, null)

    override fun generateId(): String = idGenerator.nextId()

    override fun adminViewerOrNull(): ViewerContext? {
        val s = currentSession.value ?: return null
        if (!s.isPlatformAdmin) return null
        return ViewerContext(
            userId = s.userId,
            role = null,
            pharmacyId = null,
            isPlatformAdmin = true,
        )
    }

    override suspend fun restoreSessionIfPresent() {
        val restored = dataModule.authRepository.restoreSessionIfPresent()
        if (restored != null && !restored.isPlatformAdmin) {
            dataModule.authRepository.signOut()
        }
        dataModule.refreshAll()
    }

    override suspend fun refreshData() {
        dataModule.refreshAll()
    }
}
