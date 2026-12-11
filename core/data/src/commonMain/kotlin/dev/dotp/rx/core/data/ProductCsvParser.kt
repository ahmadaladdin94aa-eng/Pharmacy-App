package dev.dotp.rx.core.data

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.TimeProvider
import dev.dotp.rx.core.common.UuidV7Generator
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.SaleUnitType

data class ParsedCsvProductRow(
    val lineNumber: Int,
    val nameAr: String,
    val nameEn: String,
    val barcode: String?,
    val strength: String?,
    val dosageForm: String?,
    val manufacturer: String?,
    val activeIngredient: String?,
    val requiresPrescription: Boolean,
    val unitType: SaleUnitType,
    val unitsPerPack: Int,
    val pricePiastres: Long,
)

data class CsvRowError(
    val lineNumber: Int,
    val reason: String,
    val rawLine: String,
)

data class CsvParseResult(
    val headerError: String? = null,
    val validRows: List<ParsedCsvProductRow> = emptyList(),
    val errors: List<CsvRowError> = emptyList(),
) {
    val isHeaderValid: Boolean get() = headerError == null
}

data class CsvApplySummary(
    val importedCount: Int,
    val failedCount: Int,
    val failureMessage: String? = null,
)

object ProductCsvParser {

    val EXPECTED_HEADERS: List<String> = listOf(
        "name_ar",
        "name_en",
        "barcode",
        "strength",
        "dosage_form",
        "manufacturer",
        "active_ingredient",
        "requires_prescription",
        "unit_type",
        "units_per_pack",
        "price_egp",
    )

    fun parse(
        csvText: String,
        existingBarcodes: Set<String> = emptySet(),
    ): CsvParseResult {
        val normalizedText = csvText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val rawRecords = splitCsvRecords(normalizedText)
            .filter { it.text.isNotBlank() }

        if (rawRecords.isEmpty()) {
            return CsvParseResult(
                headerError = "CSV is empty. Expected header: ${EXPECTED_HEADERS.joinToString(",")}",
            )
        }

        val headerRecord = rawRecords.first()
        val headerFields = parseCsvFields(headerRecord.text)
            ?.map { it.trim().removePrefix("\uFEFF").lowercase() }
            ?: return CsvParseResult(headerError = "Unclosed quote in CSV header row (line ${headerRecord.lineNumber}).")

        if (headerFields != EXPECTED_HEADERS) {
            return CsvParseResult(
                headerError = "Invalid header. Expected: ${EXPECTED_HEADERS.joinToString(",")} but got: ${headerFields.joinToString(",")}",
            )
        }

        val seenBarcodes = existingBarcodes.map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
        val validRows = mutableListOf<ParsedCsvProductRow>()
        val errors = mutableListOf<CsvRowError>()

        for (record in rawRecords.drop(1)) {
            val fields = parseCsvFields(record.text)
            if (fields == null) {
                errors += CsvRowError(record.lineNumber, "Unclosed quote in row", record.text)
                continue
            }
            if (fields.size != EXPECTED_HEADERS.size) {
                errors += CsvRowError(
                    record.lineNumber,
                    "Expected ${EXPECTED_HEADERS.size} columns, found ${fields.size}",
                    record.text,
                )
                continue
            }

            val nameAr = fields[0].trim()
            val nameEn = fields[1].trim()
            val barcode = fields[2].trim().ifEmpty { null }
            val strength = fields[3].trim().ifEmpty { null }
            val dosageForm = fields[4].trim().ifEmpty { null }
            val manufacturer = fields[5].trim().ifEmpty { null }
            val activeIngredient = fields[6].trim().ifEmpty { null }
            val rxRaw = fields[7].trim()
            val unitTypeRaw = fields[8].trim()
            val unitsPerPackRaw = fields[9].trim()
            val priceRaw = fields[10].trim()

            if (nameAr.isBlank() || nameEn.isBlank()) {
                errors += CsvRowError(record.lineNumber, "Both name_ar and name_en are required", record.text)
                continue
            }

            if (barcode != null && !seenBarcodes.add(barcode)) {
                errors += CsvRowError(record.lineNumber, "Duplicate barcode: $barcode", record.text)
                continue
            }

            val requiresRx = parseBoolean(rxRaw)
            if (requiresRx == null) {
                errors += CsvRowError(record.lineNumber, "Invalid requires_prescription value: '$rxRaw'", record.text)
                continue
            }

            val unitType = SaleUnitType.fromCode(unitTypeRaw.lowercase())
            if (unitType == null) {
                errors += CsvRowError(
                    record.lineNumber,
                    "Invalid unit_type '$unitTypeRaw' (expected box, strip, or tablet)",
                    record.text,
                )
                continue
            }

            val unitsPerPack = Fmt.toAsciiDigits(unitsPerPackRaw).toIntOrNull()
            if (unitsPerPack == null || unitsPerPack <= 0) {
                errors += CsvRowError(record.lineNumber, "units_per_pack must be a positive integer", record.text)
                continue
            }

            val pricePiastres = parseEgpToPiastres(priceRaw)
            if (pricePiastres == null) {
                errors += CsvRowError(
                    record.lineNumber,
                    "Invalid price_egp '$priceRaw' (use up to 2 decimal places with '.' or ',')",
                    record.text,
                )
                continue
            }

            validRows += ParsedCsvProductRow(
                lineNumber = record.lineNumber,
                nameAr = nameAr,
                nameEn = nameEn,
                barcode = barcode,
                strength = strength,
                dosageForm = dosageForm,
                manufacturer = manufacturer,
                activeIngredient = activeIngredient,
                requiresPrescription = requiresRx,
                unitType = unitType,
                unitsPerPack = unitsPerPack,
                pricePiastres = pricePiastres,
            )
        }

        return CsvParseResult(
            headerError = null,
            validRows = validRows,
            errors = errors,
        )
    }

    /**
     * Parses an EGP amount string with either '.' or ',' decimal separator into integer piastres.
     * Accepts up to 2 fractional digits; rejects <= 0 or > 2 decimals.
     */
    fun parseEgpToPiastres(raw: String): Long? {
        val cleaned = Fmt.toAsciiDigits(raw.trim()).replace(" ", "")
        if (cleaned.isEmpty() || cleaned.startsWith("-")) return null
        val dotCount = cleaned.count { it == '.' }
        val commaCount = cleaned.count { it == ',' }
        if (dotCount + commaCount > 1) return null

        val normalized = cleaned.replace(',', '.')
        val parts = normalized.split('.')
        return when (parts.size) {
            1 -> {
                val whole = parts[0].toLongOrNull() ?: return null
                if (whole <= 0L) null else whole * 100L
            }
            2 -> {
                val wholeStr = parts[0].ifEmpty { "0" }
                val fracStr = parts[1]
                if (fracStr.isEmpty() || fracStr.length > 2) return null
                val whole = wholeStr.toLongOrNull() ?: return null
                val frac = fracStr.padEnd(2, '0').toLongOrNull() ?: return null
                val total = whole * 100L + frac
                if (total <= 0L) null else total
            }
            else -> null
        }
    }

    private fun parseBoolean(raw: String): Boolean? = when (raw.trim().lowercase()) {
        "", "false", "0", "no", "n", "لا" -> false
        "true", "1", "yes", "y", "نعم" -> true
        else -> null
    }

    private data class CsvRecord(
        val lineNumber: Int,
        val text: String,
    )

    private fun splitCsvRecords(input: String): List<CsvRecord> {
        val records = mutableListOf<CsvRecord>()
        val current = StringBuilder()
        var inQuotes = false
        var lineNumber = 1
        var recordStartLine = 1
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '"' -> {
                    current.append(ch)
                    if (inQuotes && i + 1 < input.length && input[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == '\n' && !inQuotes -> {
                    records += CsvRecord(recordStartLine, current.toString())
                    current.clear()
                    lineNumber++
                    recordStartLine = lineNumber
                }
                else -> {
                    if (ch == '\n') lineNumber++
                    current.append(ch)
                }
            }
            i++
        }
        if (current.isNotEmpty()) {
            records += CsvRecord(recordStartLine, current.toString())
        }
        return records
    }

    private fun parseCsvFields(line: String): List<String>? {
        val result = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result += field.toString()
                    field.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (inQuotes) return null
        result += field.toString()
        return result
    }
}

object ProductCsvImporter {

    suspend fun applyValidRows(
        pharmacyId: String,
        rows: List<ParsedCsvProductRow>,
        catalogRepository: CatalogRepository,
        idGenerator: UuidV7Generator,
        timeProvider: TimeProvider,
    ): Outcome<CsvApplySummary> {
        val now = timeProvider.now()
        var imported = 0
        for (row in rows) {
            val productId = idGenerator.nextId()
            val product = Product(
                id = productId,
                pharmacyId = pharmacyId,
                nameAr = row.nameAr,
                nameEn = row.nameEn,
                barcode = row.barcode,
                strength = row.strength,
                dosageForm = row.dosageForm,
                manufacturer = row.manufacturer,
                activeIngredient = row.activeIngredient,
                requiresPrescription = row.requiresPrescription,
                isActive = true,
                createdAt = now,
                updatedAt = now,
            )
            when (val prodOutcome = catalogRepository.upsertProduct(pharmacyId, product)) {
                is Outcome.Failure -> {
                    val err = prodOutcome.error
                    if (err is AppError.Forbidden) return Outcome.Failure(err)
                    return Outcome.Failure(err)
                }
                is Outcome.Success -> Unit
            }

            val unit = ProductUnit(
                id = idGenerator.nextId(),
                pharmacyId = pharmacyId,
                productId = productId,
                unitType = row.unitType,
                unitsPerPack = row.unitsPerPack,
                pricePiastres = row.pricePiastres,
                isSellable = true,
                createdAt = now,
                updatedAt = now,
            )
            when (val unitOutcome = catalogRepository.upsertProductUnit(pharmacyId, unit)) {
                is Outcome.Failure -> return Outcome.Failure(unitOutcome.error)
                is Outcome.Success -> imported++
            }
        }
        return Outcome.Success(
            CsvApplySummary(
                importedCount = imported,
                failedCount = 0,
            ),
        )
    }
}
