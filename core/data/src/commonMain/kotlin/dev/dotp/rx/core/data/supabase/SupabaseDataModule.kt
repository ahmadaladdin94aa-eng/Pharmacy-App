package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.KeyValueStore
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.data.AddressRepository
import dev.dotp.rx.core.data.AuditRepository
import dev.dotp.rx.core.data.CatalogRepository
import dev.dotp.rx.core.data.ConsentRepository
import dev.dotp.rx.core.data.CourierRepository
import dev.dotp.rx.core.data.CustomerRepository
import dev.dotp.rx.core.data.DeliveryZoneRepository
import dev.dotp.rx.core.data.OrderChangeSource
import dev.dotp.rx.core.data.OrderRepository
import dev.dotp.rx.core.data.PharmacyAnalyticsRepository
import dev.dotp.rx.core.data.PharmacyRepository
import dev.dotp.rx.core.data.PlatformRepository
import dev.dotp.rx.core.data.PrescriptionRepository
import dev.dotp.rx.core.data.PushTokenRepository
import dev.dotp.rx.core.data.StaffRepository
import dev.dotp.rx.core.data.SubscriptionRepository
import io.github.jan.supabase.SupabaseClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.random.Random

class SupabaseDataModule(
    val config: SupabaseConfig,
    val keyValueStore: KeyValueStore,
    val timeProvider: TimeProvider,
    httpEngine: HttpClientEngine? = null,
    defaultPharmacyId: String? = null,
    phoneLoginProvider: PhoneLoginProvider = UnavailablePhoneLoginProvider,
    defaultPharmacyIdProvider: () -> String? = { defaultPharmacyId },
    enableRealtime: Boolean = false,
    checkPlatformAdmin: Boolean = true,
    orderChangeSourceOverride: OrderChangeSource? = null,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : AppContainer {

    val refreshSignal: MutableStateFlow<Long> = MutableStateFlow(0L)
    val idGenerator: UuidV7Generator = UuidV7Generator(timeProvider = timeProvider, random = Random.Default)

    private val useRealtimePlugin: Boolean = enableRealtime && httpEngine == null

    val client: SupabaseClient = SupabaseClientFactory.create(
        config = config,
        keyValueStore = keyValueStore,
        httpEngine = httpEngine,
        enableRealtime = useRealtimePlugin,
    )

    val orderChangeSource: OrderChangeSource = orderChangeSourceOverride ?: SupabaseOrderChangeSource(
        client = client,
        realtimeEnabled = useRealtimePlugin,
        scope = scope,
    )

    val supabaseOrderRepository: SupabaseOrderRepository = SupabaseOrderRepository(
        client = client,
        refreshSignal = refreshSignal,
        orderChangeSource = orderChangeSource,
        scope = scope,
    )

    val authRepository: SupabaseAuthRepository = SupabaseAuthRepository(
        client = client,
        defaultPharmacyId = defaultPharmacyId,
        phoneLoginProvider = phoneLoginProvider,
        defaultPharmacyIdProvider = defaultPharmacyIdProvider,
        checkPlatformAdmin = checkPlatformAdmin,
        onSignedOut = {
            orderChangeSource.stop()
            supabaseOrderRepository.resetRealtimeTracking()
        },
    )
    val pharmacyRepository: SupabasePharmacyRepository = SupabasePharmacyRepository(client, refreshSignal)
    val staffRepository: StaffRepository = SupabaseStaffRepository(client, refreshSignal)
    val customerRepository: CustomerRepository = SupabaseCustomerRepository(client, refreshSignal)
    val addressRepository: AddressRepository = SupabaseAddressRepository(client, refreshSignal)
    val catalogRepository: CatalogRepository = SupabaseCatalogRepository(client, refreshSignal)
    val deliveryZoneRepository: DeliveryZoneRepository = SupabaseDeliveryZoneRepository(client, refreshSignal)
    val courierRepository: CourierRepository = SupabaseCourierRepository(client, refreshSignal)
    val orderRepository: OrderRepository = supabaseOrderRepository
    val lastOrderSyncError: StateFlow<AppError?> = supabaseOrderRepository.lastSyncError
    val prescriptionRepository: PrescriptionRepository = SupabasePrescriptionRepository(
        client = client,
        refreshSignal = refreshSignal,
        idGenerator = idGenerator,
        timeProvider = timeProvider,
    )
    val auditRepository: AuditRepository = SupabaseAuditRepository(client, refreshSignal)
    val consentRepository: ConsentRepository = SupabaseConsentRepository(client, refreshSignal)
    val subscriptionRepository: SubscriptionRepository = SupabaseSubscriptionRepository(client, refreshSignal)
    val pushTokenRepository: PushTokenRepository = SupabasePushTokenRepository(client, refreshSignal)
    val analyticsRepository: PharmacyAnalyticsRepository = SupabasePharmacyAnalyticsRepository(
        client = client,
        timeProvider = timeProvider,
        idGenerator = idGenerator,
        auditRepository = auditRepository,
    )
    val platformRepository: PlatformRepository = SupabasePlatformRepository(client, refreshSignal)

    fun refreshAll() {
        refreshSignal.value = refreshSignal.value + 1L
    }
}
