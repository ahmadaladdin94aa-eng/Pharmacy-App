package dev.dotp.rx.core.common

object SearchText {

    fun normalize(s: String): String {
        if (s.isBlank()) return ""
        val sb = StringBuilder(s.length)
        var pendingSpace = false

        for (ch in s) {
            // Strip Arabic tashkeel (U+064B..U+0652) and tatweel (U+0640)
            if (ch in '\u064B'..'\u0652' || ch == '\u0640') {
                continue
            }

            if (ch.isWhitespace()) {
                if (sb.isNotEmpty()) {
                    pendingSpace = true
                }
                continue
            }

            if (pendingSpace) {
                sb.append(' ')
                pendingSpace = false
            }

            val normalizedChar = when (ch) {
                '\u0623', '\u0625', '\u0622' -> '\u0627' // أ إ آ -> ا
                '\u0649' -> '\u064A'                     // ى -> ي
                '\u0629' -> '\u0647'                     // ة -> ه
                '\u067E' -> '\u0628'                     // پ -> ب (common Egyptian/Persian transliteration variant)
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - 0x0660)).toChar() // Arabic-Indic digits
                in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - 0x06F0)).toChar() // Eastern Arabic-Indic digits
                else -> ch.lowercaseChar()
            }
            sb.append(normalizedChar)
        }

        return sb.toString()
    }
}
