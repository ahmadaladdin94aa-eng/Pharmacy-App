package dev.dotp.rx.core.common

/**
 * Normalizes and validates Egyptian mobile phone numbers.
 *
 * Accepts `01[0125]xxxxxxxx`, `+201[0125]xxxxxxxx`, or `201[0125]xxxxxxxx` (after stripping
 * spaces, hyphens, and parentheses) and normalizes to E.164 `+201xxxxxxxxx`.
 */
object PhoneValidator {

    private val e164EgyptRegex = Regex("""^\+201[0125]\d{8}$""")

    fun normalizeEgyptianMobile(raw: String): String? {
        val asciiDigits = Fmt.toAsciiDigits(raw)
        val compact = asciiDigits.trim()
            .replace(" ", "")
            .replace("-", "")
            .replace("(", "")
            .replace(")", "")
        if (compact.isEmpty()) return null

        val candidate = when {
            compact.startsWith("+") -> compact
            compact.startsWith("0020") -> "+${compact.drop(2)}"
            compact.startsWith("20") -> "+$compact"
            compact.startsWith("0") -> "+2$compact"
            else -> return null
        }

        return candidate.takeIf { e164EgyptRegex.matches(it) }
    }
}
