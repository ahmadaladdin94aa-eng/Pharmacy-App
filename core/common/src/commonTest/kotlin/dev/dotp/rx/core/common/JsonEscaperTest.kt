package dev.dotp.rx.core.common

import kotlin.test.Test
import kotlin.test.assertEquals

class JsonEscaperTest {

    @Test
    fun escapesBackslashAndDoubleQuote() {
        assertEquals("""a\\b\"c""", JsonEscaper.escape("""a\b"c"""))
        assertEquals(""""a\\b\"c"""", JsonEscaper.quote("""a\b"c"""))
    }

    @Test
    fun escapesStandardWhitespaceControlSequences() {
        assertEquals("""\n""", JsonEscaper.escape("\n"))
        assertEquals("""\r""", JsonEscaper.escape("\r"))
        assertEquals("""\t""", JsonEscaper.escape("\t"))
        assertEquals("""\b""", JsonEscaper.escape("\b"))
        assertEquals("""\f""", JsonEscaper.escape("\u000C"))
        assertEquals("""line1\nline2\r\t\b\fend""", JsonEscaper.escape("line1\nline2\r\t\b\u000Cend"))
    }

    @Test
    fun escapesAllRemainingControlCharsBelow0x20AsUnicodeHex() {
        val specialNamed = setOf(0x08, 0x09, 0x0A, 0x0C, 0x0D)
        for (code in 0x00 until 0x20) {
            if (code in specialNamed) continue
            val expected = "\\u00" + code.toString(16).padStart(2, '0').uppercase()
            assertEquals(expected, JsonEscaper.escape(code.toChar().toString()), "Failed for control char 0x${code.toString(16)}")
        }
    }

    @Test
    fun preservesNormalAsciiAndArabicTextAndHandlesEmpty() {
        assertEquals("", JsonEscaper.escape(""))
        assertEquals("\"\"", JsonEscaper.quote(""))
        assertEquals("Pharmacy #1 — صيدلية الأمل", JsonEscaper.escape("Pharmacy #1 — صيدلية الأمل"))
    }
}
