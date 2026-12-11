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
 * Platform interface for picking a local file (e.g. CSV price list).
 * Real Android/Desktop/iOS pickers replace [FakeFilePicker] in later phases (IOS_TODO.md).
 */
interface FilePicker {
    suspend fun pickFile(acceptedMimeTypes: List<String> = emptyList()): Outcome<PickedFile?>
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
) : FilePicker {
    override suspend fun pickFile(acceptedMimeTypes: List<String>): Outcome<PickedFile?> =
        Outcome.Success(sampleFile)
}
