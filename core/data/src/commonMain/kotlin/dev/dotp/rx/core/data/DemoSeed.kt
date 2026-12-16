package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.model.Address
import dev.dotp.rx.core.model.Courier
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.DeliveryZone
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import dev.dotp.rx.core.model.SubscriptionStatus
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Deterministic demo seed for local development & tests.
 *
 * All fake OTP logins accept `"123456"`.
 *
 * ### Debug Phones Table
 * | Phone | Pharmacy | Role / Type | Display Name | Used By |
 * | :--- | :--- | :--- | :--- | :--- |
 * | `+201000000000` | Platform-wide | Platform Admin | Platform Admin | `:app:admin` (`DemoSeed.PLATFORM_ADMIN_PHONE`) |
 * | `+201000000001` | `amal-demo` (Pharmacy 1) | Store contact phone *(not a login)* | صيدلية الأمل التجريبية / Demo Pharmacy | Store profile |
 * | `+201000000002` | `amal-demo` (Pharmacy 1) | `StaffRole.OWNER` | م. نهى الشريف | `:app:pharm` (`DemoSeed.DEMO_OWNER_PHONE`) |
 * | `+201000000010` | `amal-demo` (Pharmacy 1) | `StaffRole.PHARMACIST` | د. كريم منصور | `:app:pharm` |
 * | `+201000000011` | `amal-demo` (Pharmacy 1) | `StaffRole.ASSISTANT` | أحمد سامي | `:app:pharm` |
 * | `+201000000020` | `amal-demo` (Pharmacy 1) | `StaffRole.COURIER` + `Courier` | محمود حسن | `:app:pharm` |
 * | `+201000000099` | `amal-demo` (Pharmacy 1) | `Customer` | سارة علي | `:app:client` |
 * | `+201000000003` | `al-nour` (Pharmacy 2) | Store contact phone *(not a login)* | صيدلية النور التجريبية / Al Nour Demo Pharmacy | Store profile |
 * | `+201000000030` | `al-nour` (Pharmacy 2) | `StaffRole.OWNER` | د. منى عبد الله | `:app:pharm` |
 * | `+201000000031` | `al-nour` (Pharmacy 2) | `Courier` *(unlinked store courier)* | سائق صيدلية النور | Dispatch |
 * | `+201000000098` | `al-nour` (Pharmacy 2) | `Customer` | طارق محمود | Admin / seed tests |
 *
 * NOTE: Every price below is a DEMO placeholder value invented for testing only;
 * NONE of these amounts represent real Egyptian pharmacy or EDA pricing.
 */
data class DemoSeedBundle(
    val pharmacy: Pharmacy,
    val zones: List<DeliveryZone>,
    val staff: List<StaffUser>,
    val courier: Courier,
    val customer: Customer,
    val address: Address,
    val products: List<Product>,
    val productUnits: List<ProductUnit>,
    val subscription: Subscription,
)

object DemoSeed {

    const val PLATFORM_ADMIN_PHONE = "+201000000000"
    const val PLATFORM_ADMIN_EMAIL = "admin@dotp.rx"

    /** Owner (`m. Noha El-Sherif`, `StaffRole.OWNER`) of the primary demo pharmacy `"amal-demo"` (`صيدلية الأمل التجريبية`). */
    const val DEMO_OWNER_PHONE = "+201000000002"
    const val DEMO_OWNER_EMAIL = "owner@amal.rx"
    const val DEMO_PHARMACIST_EMAIL = "pharmacist@amal.rx"
    const val DEMO_ASSISTANT_EMAIL = "assistant@amal.rx"
    const val DEMO_COURIER_EMAIL = "courier@amal.rx"
    const val DEMO_CUSTOMER_EMAIL = "sara@customer.rx"

    private data class ProductSpec(
        val nameAr: String,
        val nameEn: String,
        val strength: String,
        val dosageForm: String,
        val activeIngredient: String,
        val barcode: String,
        val requiresPrescription: Boolean,
        val boxUnits: Int,
        val boxPriceDemoPiastres: Long, // DEMO price (not real pricing)
        val stripUnits: Int? = null,
        val stripPriceDemoPiastres: Long? = null, // DEMO price (not real pricing)
    )

    private val specs: List<ProductSpec> = listOf(
        ProductSpec("أسبرين بروتكت ١٠٠ مجم", "Aspirin Protect 100mg", "100mg", "Enteric Tablet", "Acetylsalicylic Acid", "622100100001", false, 30, 6300L, 10, 2100L), // DEMO price
        ProductSpec("بانادول إكسترا ٥٠٠ مجم", "Panadol Extra 500mg", "500mg/65mg", "Tablet", "Paracetamol + Caffeine", "622100100002", false, 24, 7500L, 12, 3750L), // DEMO price
        ProductSpec("بانادول أدفانس ٥٠٠ مجم", "Panadol Advance 500mg", "500mg", "Tablet", "Paracetamol", "622100100003", false, 24, 6600L, 12, 3300L), // DEMO price
        ProductSpec("أوجمنتين ١ جم", "Augmentin 1g", "875mg/125mg", "Tablet", "Amoxicillin + Clavulanic Acid", "622100100004", true, 14, 15400L, 7, 7700L), // DEMO price
        ProductSpec("كتافلام ٥٠ مجم", "Cataflam 50mg", "50mg", "Tablet", "Diclofenac Potassium", "622100100005", false, 20, 6400L, 10, 3200L), // DEMO price
        ProductSpec("كونكور ٥ مجم", "Concor 5mg", "5mg", "Tablet", "Bisoprolol", "622100100006", true, 30, 10800L, 10, 3600L), // DEMO price
        ProductSpec("جلوكوفاج ١٠٠٠ مجم", "Glucophage 1000mg", "1000mg", "Tablet", "Metformin HCl", "622100100007", true, 30, 9600L, 10, 3200L), // DEMO price
        ProductSpec("نيكسيوم ٤٠ مجم", "Nexium 40mg", "40mg", "Tablet", "Esomeprazole", "622100100008", false, 28, 22400L, 7, 5600L), // DEMO price
        ProductSpec("أنتينال ٢٠٠ مجم", "Antinal 200mg", "200mg", "Capsule", "Nifuroxazide", "622100100009", false, 24, 4800L, 12, 2400L), // DEMO price
        ProductSpec("كلاريتين ١٠ مجم", "Claritin 10mg", "10mg", "Tablet", "Loratadine", "622100100010", false, 20, 7200L, 10, 3600L), // DEMO price
        ProductSpec("زيرتك ١٠ مجم", "Zyrtec 10mg", "10mg", "Tablet", "Cetirizine", "622100100011", false, 20, 6800L, 10, 3400L), // DEMO price
        ProductSpec("أزيثرومايسين ٥٠٠ مجم", "Azithromycin 500mg", "500mg", "Tablet", "Azithromycin", "622100100012", true, 3, 5700L), // DEMO price
        ProductSpec("بروفين ٦٠٠ مجم", "Brufen 600mg", "600mg", "Tablet", "Ibuprofen", "622100100013", false, 30, 8100L, 10, 2700L), // DEMO price
        ProductSpec("فولتارين ١٠٠ مجم إس آر", "Voltaren 100mg SR", "100mg", "Tablet", "Diclofenac Sodium", "622100100014", false, 20, 9000L, 10, 4500L), // DEMO price
        ProductSpec("كونجستال", "Congestal", "650mg/60mg/4mg", "Tablet", "Paracetamol + Pseudoephedrine + Chlorpheniramine", "622100100015", false, 20, 4200L, 10, 2100L), // DEMO price
        ProductSpec("كومتركس", "Comtrex", "500mg/30mg/2mg", "Tablet", "Paracetamol + Pseudoephedrine + Brompheniramine", "622100100016", false, 20, 4600L, 10, 2300L), // DEMO price
        ProductSpec("كونترولوك ٤٠ مجم", "Controloc 40mg", "40mg", "Tablet", "Pantoprazole", "622100100017", false, 28, 17600L, 7, 4400L), // DEMO price
        ProductSpec("أوميبرازول ٢٠ مجم", "Omeprazole 20mg", "20mg", "Capsule", "Omeprazole", "622100100018", false, 28, 5600L, 7, 1400L), // DEMO price
        ProductSpec("ليبيتور ٢٠ مجم", "Lipitor 20mg", "20mg", "Tablet", "Atorvastatin", "622100100019", true, 30, 21000L, 10, 7000L), // DEMO price
        ProductSpec("كريستور ١٠ مجم", "Crestor 10mg", "10mg", "Tablet", "Rosuvastatin", "622100100020", true, 28, 24000L, 7, 6000L), // DEMO price
        ProductSpec("أملوديبين ٥ مجم", "Amlodipine 5mg", "5mg", "Tablet", "Amlodipine", "622100100021", true, 30, 5400L, 10, 1800L), // DEMO price
        ProductSpec("فالسارتان ١٦٠ مجم", "Valsartan 160mg", "160mg", "Tablet", "Valsartan", "622100100022", true, 28, 14000L, 7, 3500L), // DEMO price
        ProductSpec("فيتامين سي ١٠٠٠ مجم فوار", "Vitamin C 1000mg Effervescent", "1000mg", "Effervescent Tablet", "Ascorbic Acid", "622100100023", false, 12, 4800L), // DEMO price
        ProductSpec("فيتامين د٣ ٢٠٠٠ وحدة", "Vitamin D3 2000 IU", "2000 IU", "Capsule", "Cholecalciferol", "622100100024", false, 30, 8400L, 10, 2800L), // DEMO price
        ProductSpec("أوتريفين نقط للأنف", "Otrivin Nasal Drops", "0.1%", "Nasal Drops", "Xylometazoline", "622100100025", false, 1, 3500L), // DEMO price
        ProductSpec("فنتولين بخاخ", "Ventolin Inhaler", "100mcg", "Inhaler", "Salbutamol", "622100100026", true, 1, 9500L), // DEMO price
        ProductSpec("بيبانتين كريم مرطب", "Bepanthen Cream", "5%", "Cream 30g", "Dexpanthenol", "622100100027", false, 1, 12500L), // DEMO price
        ProductSpec("فيوسيدين كريم", "Fucidin Cream", "2%", "Cream 20g", "Fusidic Acid", "622100100028", true, 1, 7800L), // DEMO price
        ProductSpec("سيبروفلوكساسين ٥٠٠ مجم", "Ciprofloxacin 500mg", "500mg", "Tablet", "Ciprofloxacin", "622100100029", true, 10, 6200L), // DEMO price
        ProductSpec("نيوروتون أقراص", "Neuroton Tablets", "B1/B6/B12", "Tablet", "Vitamin B Complex", "622100100030", false, 30, 6900L, 10, 2300L), // DEMO price
    )

    fun create(
        idGenerator: UuidV7Generator,
        now: Instant,
    ): DemoSeedBundle {
        val pharmacyId = idGenerator.nextId()
        val pharmacy = Pharmacy(
            id = pharmacyId,
            pharmacyId = pharmacyId,
            slug = "amal-demo",
            nameAr = "صيدلية الأمل التجريبية",
            nameEn = "Demo Pharmacy",
            phone = "+201000000001",
            addressLine = "14 شارع 9، المعادي، القاهرة",
            answerTimeoutMinutes = 15,
            customerConfirmTimeoutMinutes = 30,
            requireInstaPayBeforePrep = false,
            instaPayHandle = "amal.demo@instapay",
            createdAt = now,
            updatedAt = now,
        )

        val zone1Id = idGenerator.nextId()
        val zones = listOf(
            DeliveryZone(
                id = zone1Id,
                pharmacyId = pharmacyId,
                nameAr = "المعادي القريبة",
                nameEn = "Nearby Maadi",
                feePiastres = 1500L, // DEMO price
                minOrderPiastres = 5000L, // DEMO price
                estimatedMinutes = 25,
                createdAt = now,
                updatedAt = now,
            ),
            DeliveryZone(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                nameAr = "زهراء المعادي",
                nameEn = "Zahraa El-Maadi",
                feePiastres = 2500L, // DEMO price
                minOrderPiastres = 8000L, // DEMO price
                estimatedMinutes = 40,
                createdAt = now,
                updatedAt = now,
            ),
            DeliveryZone(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                nameAr = "المعادي الجديدة",
                nameEn = "New Maadi",
                feePiastres = 3000L, // DEMO price
                minOrderPiastres = 10000L, // DEMO price
                estimatedMinutes = 45,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val courierStaffId = idGenerator.nextId()
        val staff = listOf(
            StaffUser(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                fullName = "م. نهى الشريف",
                phone = DEMO_OWNER_PHONE,
                email = DEMO_OWNER_EMAIL,
                role = StaffRole.OWNER,
                createdAt = now,
                updatedAt = now,
            ),
            StaffUser(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                fullName = "د. كريم منصور",
                phone = "+201000000010",
                email = DEMO_PHARMACIST_EMAIL,
                role = StaffRole.PHARMACIST,
                createdAt = now,
                updatedAt = now,
            ),
            StaffUser(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                fullName = "أحمد سامي",
                phone = "+201000000011",
                email = DEMO_ASSISTANT_EMAIL,
                role = StaffRole.ASSISTANT,
                createdAt = now,
                updatedAt = now,
            ),
            StaffUser(
                id = courierStaffId,
                pharmacyId = pharmacyId,
                fullName = "محمود حسن",
                phone = "+201000000020",
                email = DEMO_COURIER_EMAIL,
                role = StaffRole.COURIER,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val courier = Courier(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            staffUserId = courierStaffId,
            fullName = "محمود حسن",
            phone = "+201000000020",
            vehicleType = "Motorcycle",
            createdAt = now,
            updatedAt = now,
        )

        val customerId = idGenerator.nextId()
        val addressId = idGenerator.nextId()
        val customer = Customer(
            id = customerId,
            pharmacyId = pharmacyId,
            fullName = "سارة علي",
            phone = "+201000000099",
            defaultAddressId = addressId,
            createdAt = now,
            updatedAt = now,
        )
        val address = Address(
            id = addressId,
            pharmacyId = pharmacyId,
            customerId = customerId,
            label = "المنزل",
            street = "22 شارع 77، المعادي",
            building = "12",
            floor = "3",
            apartment = "6",
            landmark = "بجوار محطة المترو",
            deliveryZoneId = zone1Id,
            isDefault = true,
            createdAt = now,
            updatedAt = now,
        )

        val products = mutableListOf<Product>()
        val units = mutableListOf<ProductUnit>()
        for (spec in specs) {
            val productId = idGenerator.nextId()
            products += Product(
                id = productId,
                pharmacyId = pharmacyId,
                nameAr = spec.nameAr,
                nameEn = spec.nameEn,
                barcode = spec.barcode,
                strength = spec.strength,
                dosageForm = spec.dosageForm,
                activeIngredient = spec.activeIngredient,
                requiresPrescription = spec.requiresPrescription,
                createdAt = now,
                updatedAt = now,
            )
            units += ProductUnit(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                productId = productId,
                unitType = SaleUnitType.BOX,
                unitsPerPack = spec.boxUnits,
                pricePiastres = spec.boxPriceDemoPiastres, // DEMO price
                isSellable = true,
                createdAt = now,
                updatedAt = now,
            )
            if (spec.stripUnits != null && spec.stripPriceDemoPiastres != null) {
                units += ProductUnit(
                    id = idGenerator.nextId(),
                    pharmacyId = pharmacyId,
                    productId = productId,
                    unitType = SaleUnitType.STRIP,
                    unitsPerPack = spec.stripUnits,
                    pricePiastres = spec.stripPriceDemoPiastres, // DEMO price
                    isSellable = true,
                    createdAt = now,
                    updatedAt = now,
                )
            }
        }

        val subscription = Subscription(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            plan = "pilot-demo",
            pricePiastres = 0L, // DEMO price
            status = SubscriptionStatus.TRIAL,
            validUntil = now + 30.days,
            createdAt = now,
            updatedAt = now,
        )

        return DemoSeedBundle(
            pharmacy = pharmacy,
            zones = zones,
            staff = staff,
            courier = courier,
            customer = customer,
            address = address,
            products = products,
            productUnits = units,
            subscription = subscription,
        )
    }

    fun createSecondPharmacy(
        idGenerator: UuidV7Generator,
        now: Instant,
    ): DemoSeedBundle {
        val pharmacyId = idGenerator.nextId()
        val pharmacy = Pharmacy(
            id = pharmacyId,
            pharmacyId = pharmacyId,
            slug = "al-nour",
            nameAr = "صيدلية النور التجريبية",
            nameEn = "Al Nour Demo Pharmacy",
            phone = "+201000000003",
            addressLine = "25 شارع عباس العقاد، مدينة نصر، القاهرة",
            answerTimeoutMinutes = 20,
            customerConfirmTimeoutMinutes = 45,
            requireInstaPayBeforePrep = false,
            instaPayHandle = "alnour.demo@instapay",
            createdAt = now,
            updatedAt = now,
        )

        val zoneId = idGenerator.nextId()
        val zones = listOf(
            DeliveryZone(
                id = zoneId,
                pharmacyId = pharmacyId,
                nameAr = "مدينة نصر",
                nameEn = "Nasr City",
                feePiastres = 2000L,
                minOrderPiastres = 6000L,
                estimatedMinutes = 30,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val staff = listOf(
            StaffUser(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                fullName = "د. منى عبد الله",
                phone = "+201000000030",
                role = StaffRole.OWNER,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val courier = Courier(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            fullName = "سائق صيدلية النور",
            phone = "+201000000031",
            createdAt = now,
            updatedAt = now,
        )

        val customerId = idGenerator.nextId()
        val addressId = idGenerator.nextId()
        val customer = Customer(
            id = customerId,
            pharmacyId = pharmacyId,
            fullName = "طارق محمود",
            phone = "+201000000098",
            defaultAddressId = addressId,
            createdAt = now,
            updatedAt = now,
        )

        val address = Address(
            id = addressId,
            pharmacyId = pharmacyId,
            customerId = customerId,
            label = "المنزل",
            street = "شارع الطيران",
            deliveryZoneId = zoneId,
            isDefault = true,
            createdAt = now,
            updatedAt = now,
        )

        val products = mutableListOf<Product>()
        val units = mutableListOf<ProductUnit>()
        for (spec in specs.take(6)) {
            val prodId = idGenerator.nextId()
            products += Product(
                id = prodId,
                pharmacyId = pharmacyId,
                nameAr = spec.nameAr,
                nameEn = spec.nameEn,
                barcode = spec.barcode,
                strength = spec.strength,
                dosageForm = spec.dosageForm,
                activeIngredient = spec.activeIngredient,
                requiresPrescription = spec.requiresPrescription,
                createdAt = now,
                updatedAt = now,
            )
            units += ProductUnit(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                productId = prodId,
                unitType = SaleUnitType.BOX,
                unitsPerPack = spec.boxUnits,
                pricePiastres = spec.boxPriceDemoPiastres,
                isSellable = true,
                createdAt = now,
                updatedAt = now,
            )
        }

        val subscription = Subscription(
            id = idGenerator.nextId(),
            pharmacyId = pharmacyId,
            plan = "growth-demo",
            pricePiastres = 50000L,
            status = SubscriptionStatus.ACTIVE,
            validUntil = now + 60.days,
            createdAt = now,
            updatedAt = now,
        )

        return DemoSeedBundle(
            pharmacy = pharmacy,
            zones = zones,
            staff = staff,
            courier = courier,
            customer = customer,
            address = address,
            products = products,
            productUnits = units,
            subscription = subscription,
        )
    }
}

