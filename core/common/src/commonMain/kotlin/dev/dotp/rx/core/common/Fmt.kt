package dev.dotp.rx.core.common

import kotlin.time.Instant

enum class DigitSystem {
    LATIN,
    ARABIC_INDIC,
}

enum class CurrencyDisplay {
    NONE,
    EGP,
    ARABIC_EGP,
}

object Fmt {

    private val arabicIndicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun toArabicIndicDigits(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                in '0'..'9' -> sb.append(arabicIndicDigits[ch - '0'])
                '.' -> sb.append('٫')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toAsciiDigits(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch - '٠')).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch - '۰')).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatDateIso(
        instant: Instant,
        digits: DigitSystem = DigitSystem.LATIN,
    ): String {
        val isoDate = instant.toString().substringBefore('T')
        return when (digits) {
            DigitSystem.LATIN -> isoDate
            DigitSystem.ARABIC_INDIC -> toArabicIndicDigits(isoDate)
        }
    }

    fun formatPiastres(
        piastres: Long,
        digits: DigitSystem = DigitSystem.LATIN,
        currency: CurrencyDisplay = CurrencyDisplay.NONE,
    ): String {
        val isNegative = piastres < 0L
        val whole = if (isNegative) -(piastres / 100L) else piastres / 100L
        val frac = if (isNegative) -(piastres % 100L) else piastres % 100L
        val fracStr = if (frac < 10L) "0$frac" else "$frac"
        val sign = if (isNegative) "-" else ""
        val latin = "$sign$whole.$fracStr"

        val numberPart = when (digits) {
            DigitSystem.LATIN -> latin
            DigitSystem.ARABIC_INDIC -> toArabicIndicDigits(latin)
        }

        return when (currency) {
            CurrencyDisplay.NONE -> numberPart
            CurrencyDisplay.EGP -> "$numberPart EGP"
            CurrencyDisplay.ARABIC_EGP -> "$numberPart ج.م"
        }
    }
}
