package dev.dotp.rx.core.common

import kotlin.random.Random

/**
 * Hand-written RFC 9562 UUIDv7 generator with injected time source and kotlin.random.Random.
 */
class UuidV7Generator(
    private val timeProvider: TimeProvider = SystemTimeProvider,
    private val random: Random = Random.Default,
) {
    fun nextId(): String = generate(timeProvider.nowEpochMillis(), random)

    companion object {
        private const val HEX_DIGITS = "0123456789abcdef"

        fun generate(
            epochMillis: Long,
            random: Random = Random.Default,
        ): String {
            require(epochMillis >= 0L) { "UUIDv7 unix_ts_ms must be non-negative: $epochMillis" }

            val bytes = ByteArray(16)
            bytes[0] = ((epochMillis ushr 40) and 0xFFL).toByte()
            bytes[1] = ((epochMillis ushr 32) and 0xFFL).toByte()
            bytes[2] = ((epochMillis ushr 24) and 0xFFL).toByte()
            bytes[3] = ((epochMillis ushr 16) and 0xFFL).toByte()
            bytes[4] = ((epochMillis ushr 8) and 0xFFL).toByte()
            bytes[5] = (epochMillis and 0xFFL).toByte()

            random.nextBytes(bytes, fromIndex = 6, toIndex = 16)

            // Version 7 (0b0111 in upper 4 bits of byte 6)
            bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte()
            // Variant 10 (0b10 in upper 2 bits of byte 8)
            bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()

            return formatCanonical(bytes)
        }

        private fun formatCanonical(bytes: ByteArray): String {
            val out = CharArray(36)
            var outIdx = 0
            for (i in 0 until 16) {
                if (i == 4 || i == 6 || i == 8 || i == 10) {
                    out[outIdx++] = '-'
                }
                val value = bytes[i].toInt() and 0xFF
                out[outIdx++] = HEX_DIGITS[value ushr 4]
                out[outIdx++] = HEX_DIGITS[value and 0x0F]
            }
            return out.concatToString()
        }
    }
}
