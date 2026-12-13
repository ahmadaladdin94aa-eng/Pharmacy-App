package dev.dotp.rx.core.common

/**
 * Pure RFC 8259 compliant JSON string escaper for metadata serialization without external JSON dependencies.
 */
object JsonEscaper {

    /**
     * Escapes characters inside a JSON string literal (without surrounding quotes).
     * Handles backslash, double quote, `\b`, `\f`, `\n`, `\r`, `\t`, and every control char `< 0x20` as `\u00XX`.
     */
    fun escape(value: String): String {
        if (value.isEmpty()) return ""
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    val code = ch.code
                    if (code < 0x20) {
                        sb.append("\\u00")
                        val hex = code.toString(16).padStart(2, '0').uppercase()
                        sb.append(hex)
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    /**
     * Wraps [escape] output in double quotes for direct embedding as a JSON string value.
     */
    fun quote(value: String): String = "\"${escape(value)}\""
}
