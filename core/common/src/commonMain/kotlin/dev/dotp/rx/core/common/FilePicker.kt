package dev.dotp.rx.core.common

/**
 * Platform-neutral file payload returned by [FilePicker].
 */
data class PickedFile(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val notes: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PickedFile) return false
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
 * Platform interface for picking and saving local files (e.g. CSV price lists and exports).
 * Real Android/Desktop/iOS pickers replace [FakeFilePicker] in later phases (IOS_TODO.md).
 */
interface FilePicker {
    suspend fun pickFile(acceptedMimeTypes: List<String> = emptyList()): Outcome<PickedFile?>

    suspend fun saveFile(
        suggestedFileName: String,
        mimeType: String = "text/csv",
        bytes: ByteArray,
    ): Outcome<Boolean> = Outcome.Success(false)
}

/**
 * Decodes [ByteArray] as UTF-8 while stripping a leading UTF-8 BOM (`0xEF 0xBB 0xBF`) if present.
 */
fun decodeUtf8BomTolerant(bytes: ByteArray): String {
    val hasBom = bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    val decoded = if (hasBom) {
        bytes.decodeToString(startIndex = 3)
    } else {
        bytes.decodeToString()
    }
    return decoded.removePrefix("\uFEFF")
}

class FakeFilePicker(
    private val sampleFile: PickedFile? = PickedFile(
        fileName = "price_list.csv",
        mimeType = "text/csv",
        bytes = (
            "name_ar,name_en,barcode,strength,dosage_form,manufacturer,active_ingredient,requires_prescription,unit_type,units_per_pack,price_egp\n" +
                "باراسيتامول ٥٠٠ مجم,Paracetamol 500mg,622100999001,500mg,Tablet,DemoPharma,Paracetamol,false,box,20,45.50\n" +
                "أموكسيسيلين ٥٠٠ مجم,Amoxicillin 500mg,622100999002,500mg,Capsule,DemoPharma,Amoxicillin,true,strip,10,32,5\n"
            ).encodeToByteArray(),
    ),
    private val saveResult: Outcome<Boolean> = Outcome.Success(true),
) : FilePicker {
    var lastSavedFile: PickedFile? = null
        private set

    override suspend fun pickFile(acceptedMimeTypes: List<String>): Outcome<PickedFile?> =
        Outcome.Success(sampleFile)

    override suspend fun saveFile(
        suggestedFileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Outcome<Boolean> {
        if (saveResult is Outcome.Success && saveResult.value) {
            lastSavedFile = PickedFile(
                fileName = suggestedFileName,
                mimeType = mimeType,
                bytes = bytes,
            )
        }
        return saveResult
    }
}
