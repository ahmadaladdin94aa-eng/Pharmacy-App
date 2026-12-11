package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.FixedTimeProvider
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.model.SaleUnitType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class CsvParserTest {

    @Test
    fun parsesBomCrlfQuotedCommasArabicCommaAndPeriodPricesAndDuplicateBarcodes() {
        val header = ProductCsvParser.EXPECTED_HEADERS.joinToString(",")
        val csv = "\uFEFF$header\r\n" +
            "\"باراسيتامول, ٥٠٠ مجم\",\"Paracetamol, 500mg\",622999000001,500mg,Tablet,\"GSK, Egypt\",Paracetamol,false,box,20,\"12,50\"\r\n" +
            "أوجمنتين ١ جم,Augmentin 1g,622999000002,1g,Tablet,GSK,Amoxicillin,true,strip,7,77.25\r\n" +
            "باركود مكرر,Duplicate Barcode,622999000001,10mg,Tablet,Nova,Loratadine,false,box,10,45.00\r\n" +
            "سعر بثلاثة أرقام,Too Many Decimals,622999000003,10mg,Tablet,Nova,Loratadine,false,tablet,1,12.345\r\n" +
            "وحدة غير صالحة,Bad Unit,622999000004,10mg,Tablet,Nova,Loratadine,false,bottle,1,12.00\r\n"

        val result = ProductCsvParser.parse(csv)
        assertTrue(result.isHeaderValid)
        assertEquals(2, result.validRows.size)
        assertEquals(3, result.errors.size)

        val row1 = result.validRows[0]
        assertEquals("باراسيتامول, ٥٠٠ مجم", row1.nameAr)
        assertEquals("Paracetamol, 500mg", row1.nameEn)
        assertEquals(SaleUnitType.BOX, row1.unitType)
        assertEquals(20, row1.unitsPerPack)
        assertEquals(1250L, row1.pricePiastres)
        assertFalse(row1.requiresPrescription)

        val row2 = result.validRows[1]
        assertEquals(SaleUnitType.STRIP, row2.unitType)
        assertEquals(7725L, row2.pricePiastres)
        assertTrue(row2.requiresPrescription)

        assertEquals(4, result.errors[0].lineNumber)
        assertTrue(result.errors[0].reason.contains("Duplicate barcode", ignoreCase = true))

        assertEquals(5, result.errors[1].lineNumber)
        assertTrue(result.errors[1].reason.contains("price_egp", ignoreCase = true))

        assertEquals(6, result.errors[2].lineNumber)
        assertTrue(result.errors[2].reason.contains("unit_type", ignoreCase = true))
    }

    @Test
    fun rejectsWrongOrMissingHeaderAndAppliesOnlyValidRows() = runTest {
        val badHeaderResult = ProductCsvParser.parse("wrong,header\nfoo,bar")
        assertFalse(badHeaderResult.isHeaderValid)
        assertNotNull(badHeaderResult.headerError)

        val header = ProductCsvParser.EXPECTED_HEADERS.joinToString(",")
        val mixedCsv = "$header\n" +
            "كونكور ٥ مجم,Concor 5mg,622888000001,5mg,Tablet,Merck,Bisoprolol,true,box,30,108.50\n" +
            ",Missing Arabic Name,622888000002,5mg,Tablet,Merck,Bisoprolol,true,box,30,10.00"
        val parsed = ProductCsvParser.parse(mixedCsv)
        assertTrue(parsed.isHeaderValid)
        assertEquals(1, parsed.validRows.size)
        assertEquals(1, parsed.errors.size)

        val time = FixedTimeProvider(Instant.fromEpochSeconds(1_765_000_000L))
        val module = FakeDataModule(timeProvider = time, seed = 919L)
        val demo = requireNotNull(module.demoBundle)
        val pharmacist = demo.staff.first()
        assertIs<Outcome.Success<Session>>(module.authRepository.verifyOtp(pharmacist.phone, "123456"))

        val beforeCount = module.catalogRepository.observeProducts(demo.pharmacy.id).first().size
        val summary = assertIs<Outcome.Success<CsvApplySummary>>(
            ProductCsvImporter.applyValidRows(
                pharmacyId = demo.pharmacy.id,
                rows = parsed.validRows,
                catalogRepository = module.catalogRepository,
                idGenerator = module.server.idGenerator,
                timeProvider = time,
            ),
        ).value
        assertEquals(1, summary.importedCount)
        val afterProducts = module.catalogRepository.observeProducts(demo.pharmacy.id).first()
        assertEquals(beforeCount + 1, afterProducts.size)
        val importedProduct = afterProducts.first { it.barcode == "622888000001" }
        val units = module.catalogRepository.observeProductUnits(demo.pharmacy.id, importedProduct.id).first()
        assertEquals(1, units.size)
        assertEquals(10850L, units.first().pricePiastres)
    }
}
