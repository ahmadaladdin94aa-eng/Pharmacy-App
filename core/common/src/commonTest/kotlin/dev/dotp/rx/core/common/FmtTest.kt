package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class FmtTest {

    @Test
    fun formatsLatinAndArabicIndicMoney() {
        assertEquals("0.00", Fmt.formatPiastres(0L, DigitSystem.LATIN))
        assertEquals("٠٫٠٠", Fmt.formatPiastres(0L, DigitSystem.ARABIC_INDIC))

        assertEquals("0.05", Fmt.formatPiastres(5L, DigitSystem.LATIN))
        assertEquals("٠٫٠٥", Fmt.formatPiastres(5L, DigitSystem.ARABIC_INDIC))

        assertEquals("12.50", Fmt.formatPiastres(1250L, DigitSystem.LATIN))
        assertEquals("١٢٫٥٠", Fmt.formatPiastres(1250L, DigitSystem.ARABIC_INDIC))

        assertEquals("12.50 EGP", Fmt.formatPiastres(1250L, DigitSystem.LATIN, CurrencyDisplay.EGP))
        assertEquals("١٢٫٥٠ ج.م", Fmt.formatPiastres(1250L, DigitSystem.ARABIC_INDIC, CurrencyDisplay.ARABIC_EGP))

        assertEquals("-12.50", Fmt.formatPiastres(-1250L, DigitSystem.LATIN))
        assertEquals("-١٢٫٥٠", Fmt.formatPiastres(-1250L, DigitSystem.ARABIC_INDIC))
    }

    @Test
    fun formatsLargeValuesAndExtremeBounds() {
        assertEquals("123456789.01", Fmt.formatPiastres(12_345_678_901L, DigitSystem.LATIN))
        assertEquals("١٢٣٤٥٦٧٨٩٫٠١", Fmt.formatPiastres(12_345_678_901L, DigitSystem.ARABIC_INDIC))
        assertEquals(
            "-92233720368547758.08",
            Fmt.formatPiastres(Long.MIN_VALUE, DigitSystem.LATIN),
        )
    }
}
