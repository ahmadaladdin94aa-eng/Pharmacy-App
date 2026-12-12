package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppContainer
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.model.Pharmacy
import kotlinx.coroutines.flow.update

/**
 * Deterministic wiring module for all in-memory repositories, fake server, and demo seed.
 */
class FakeDataModule(
    val timeProvider: TimeProvider,
    seed: Long = 20261210L,
    seedDemo: Boolean = true,
) : AppContainer {

    val server: FakeServer = FakeServer(timeProvider = timeProvider, seed = seed)
    val storageService: InMemoryStorageService = InMemoryStorageService(tokenGenerator = server.idGenerator::nextId)
    val pushService: InMemoryPushService = InMemoryPushService()

    val authRepository: AuthRepository = InMemoryAuthRepository(server)
    val pharmacyRepository: PharmacyRepository = InMemoryPharmacyRepository(server)
    val staffRepository: StaffRepository = InMemoryStaffRepository(server)
    val customerRepository: CustomerRepository = InMemoryCustomerRepository(server)
    val addressRepository: AddressRepository = InMemoryAddressRepository(server)
    val catalogRepository: CatalogRepository = InMemoryCatalogRepository(server)
    val deliveryZoneRepository: DeliveryZoneRepository = InMemoryDeliveryZoneRepository(server)
    val courierRepository: CourierRepository = InMemoryCourierRepository(server)
    val orderRepository: OrderRepository = InMemoryOrderRepository(server)
    val prescriptionRepository: PrescriptionRepository = InMemoryPrescriptionRepository(server, storageService)
    val auditRepository: AuditRepository = InMemoryAuditRepository(server)
    val consentRepository: ConsentRepository = InMemoryConsentRepository(server)
    val subscriptionRepository: SubscriptionRepository = InMemorySubscriptionRepository(server)
    val pushTokenRepository: PushTokenRepository = InMemoryPushTokenRepository(server)
    val analyticsRepository: PharmacyAnalyticsRepository = InMemoryPharmacyAnalyticsRepository(server)
    val platformRepository: PlatformRepository = InMemoryPlatformRepository(server)

    val demoBundle: DemoSeedBundle?
    val secondDemoBundle: DemoSeedBundle?

    init {
        if (seedDemo) {
            val bundle = DemoSeed.create(server.idGenerator, timeProvider.now())
            loadSeed(bundle)
            demoBundle = bundle

            val second = DemoSeed.createSecondPharmacy(server.idGenerator, timeProvider.now())
            loadSeed(second)
            secondDemoBundle = second
        } else {
            demoBundle = null
            secondDemoBundle = null
        }
    }

    fun scopedOrders(pharmacyId: String): OrderRepository =
        InMemoryOrderRepository(server, scopedPharmacyId = pharmacyId)

    fun scopedCatalog(pharmacyId: String): CatalogRepository =
        InMemoryCatalogRepository(server, scopedPharmacyId = pharmacyId)

    fun scopedCustomers(pharmacyId: String): CustomerRepository =
        InMemoryCustomerRepository(server, scopedPharmacyId = pharmacyId)

    fun scopedPrescriptions(pharmacyId: String): PrescriptionRepository =
        InMemoryPrescriptionRepository(server, storageService, scopedPharmacyId = pharmacyId)

    fun scopedAudit(pharmacyId: String): AuditRepository =
        InMemoryAuditRepository(server, scopedPharmacyId = pharmacyId)

    fun scopedAnalytics(pharmacyId: String): PharmacyAnalyticsRepository =
        InMemoryPharmacyAnalyticsRepository(server, scopedPharmacyId = pharmacyId)

    fun seedPharmacy(pharmacy: Pharmacy) {
        server.pharmaciesFlow.update { it + (pharmacy.id to pharmacy) }
    }

    private fun loadSeed(bundle: DemoSeedBundle) {
        server.pharmaciesFlow.value += (bundle.pharmacy.id to bundle.pharmacy)
        server.zonesFlow.value += bundle.zones.associateBy { it.id }
        server.staffFlow.value += bundle.staff.associateBy { it.id }
        server.couriersFlow.value += (bundle.courier.id to bundle.courier)
        server.customersFlow.value += (bundle.customer.id to bundle.customer)
        server.addressesFlow.value += (bundle.address.id to bundle.address)
        server.productsFlow.value += bundle.products.associateBy { it.id }
        server.productUnitsFlow.value += bundle.productUnits.associateBy { it.id }
        server.subscriptionsFlow.value += (bundle.subscription.id to bundle.subscription)
    }
}
