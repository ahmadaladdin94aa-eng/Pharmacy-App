package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class CsvExportersTest {

    @Test
    fun ordersCsvExporterOutputsValidHeadersAndEscaping() {
        val now = Instant.parse("2026-12-11T10:00:00Z")
        val order = Order(
            id = "ord-001",
            pharmacyId = "ph-1",
            customerId = "cust-1",
            orderNumber = "ORD-1234",
            status = OrderStatus.DELIVERED,
            paymentStatus = PaymentStatus.CONFIRMED,
            paymentMethod = PaymentMethod.CASH_ON_DELIVERY,
            deliveryFeePiastres = 2500L,
            subtotalPiastres = 10050L,
            totalPiastres = 12550L,
            addressLabelSnapshot = "Office",
            addressStreetSnapshot = "Street, with comma",
            createdAt = now,
            updatedAt = now,
        )

        val csv = OrdersCsvExporter.export(
            orders = listOf(order),
            customerPhones = mapOf("cust-1" to "+201012345678"),
            itemCounts = mapOf("ord-001" to 3),
        )

        val lines = csv.trim().split("\n")
        assertEquals(2, lines.size)
        assertEquals("order_number,date,customer_phone,status,payment_status,total_egp,items_count", lines[0])

        val dataLine = lines[1]
        assertTrue(dataLine.contains("ORD-1234"))
        assertTrue(dataLine.contains("+201012345678"))
        assertTrue(dataLine.contains("delivered"))
        assertTrue(dataLine.contains("confirmed"))
        assertTrue(dataLine.contains("125.50"))
        assertTrue(dataLine.contains("3"))
    }

    @Test
    fun productsCsvExporterOutputsRFC4180EscapedFieldsAndPriceEgp() {
        val now = Instant.parse("2026-12-11T10:00:00Z")
        val product = Product(
            id = "prod-1",
            pharmacyId = "ph-1",
            nameAr = "أوجمنتين 1 جم \"أقراص\", مضاد",
            nameEn = "Augmentin 1g \"Tablets\", Antibiotic",
            barcode = "1234567890123",
            strength = "1g",
            dosageForm = "Tablet",
            manufacturer = "GSK",
            activeIngredient = "Amoxicillin / Clavulanic Acid",
            requiresPrescription = true,
            isActive = true,
            createdAt = now,
            updatedAt = now,
        )
        val unit = ProductUnit(
            id = "unit-1",
            pharmacyId = "ph-1",
            productId = "prod-1",
            unitType = SaleUnitType.BOX,
            unitsPerPack = 14,
            pricePiastres = 9950L, // 99.50 EGP
            createdAt = now,
            updatedAt = now,
        )

        val csv = ProductsCsvExporter.export(
            products = listOf(product),
            units = listOf(unit),
        )

        val lines = csv.trim().split("\n")
        assertEquals(2, lines.size)
        assertEquals(ProductsCsvExporter.HEADERS.joinToString(","), lines[0])

        val dataLine = lines[1]
        // Double quotes inside fields must be doubled per RFC-4180
        assertTrue(dataLine.contains("\"\"أقراص\"\""))
        assertTrue(dataLine.contains("\"\"Tablets\"\""))
        assertTrue(dataLine.contains("99.50"))
        assertTrue(dataLine.contains("true"))
    }
}
