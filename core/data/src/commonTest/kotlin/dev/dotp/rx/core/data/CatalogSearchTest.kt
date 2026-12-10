package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.SearchText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class CatalogSearchTest {

    @Test
    fun arabicAndLatinCatalogSearchNormalizesVariantsAndDigits() = runTest {
        val module = FakeDataModule(
            timeProvider = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L)),
            seed = 505L,
        )
        val demo = requireNotNull(module.demoBundle)
        val pharmacyId = demo.pharmacy.id

        // Direct SearchText.normalize checks
        assertEquals("اسبرين", SearchText.normalize("اسبرين"))
        assertEquals("اسبرين", SearchText.normalize("أسبرين"))
        assertEquals("اسبرين", SearchText.normalize("اسپرين"))
        assertEquals("اسبرين", SearchText.normalize("أَسْبِرِين"))
        assertEquals("مستشفي المدينه", SearchText.normalize("  مُسْتَشْفَى   الْمَدِينَة  "))
        assertEquals("500", SearchText.normalize("٥٠٠"))
        assertEquals("500", SearchText.normalize("۵۰۰"))

        // All Arabic Aspirin query variants return the exact same seeded Aspirin product
        val baseline = module.catalogRepository.observeProducts(pharmacyId, "اسبرين").first()
        assertEquals(1, baseline.size)
        assertTrue(baseline.first().nameEn.contains("Aspirin", ignoreCase = true))

        for (variant in listOf("أسبرين", "اسپرين", "أَسْبِرِين", "إسبرين")) {
            val matches = module.catalogRepository.observeProducts(pharmacyId, variant).first()
            assertEquals(baseline.map { it.id }, matches.map { it.id }, "Mismatch for variant: $variant")
        }

        // Arabic-Indic "٥٠٠" matches "500" products (Panadol Extra 500mg, Panadol Advance 500mg, etc.)
        val ascii500 = module.catalogRepository.observeProducts(pharmacyId, "500").first()
        val arabic500 = module.catalogRepository.observeProducts(pharmacyId, "٥٠٠").first()
        val eastern500 = module.catalogRepository.observeProducts(pharmacyId, "۵۰۰").first()

        assertTrue(ascii500.isNotEmpty())
        assertEquals(ascii500.map { it.id }, arabic500.map { it.id })
        assertEquals(ascii500.map { it.id }, eastern500.map { it.id })
        assertTrue(arabic500.any { it.nameEn.contains("Panadol Extra 500mg") })
    }
}
