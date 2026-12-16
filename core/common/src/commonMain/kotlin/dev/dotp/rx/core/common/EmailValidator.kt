package dev.dotp.rx.core.common

object EmailValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun normalize(raw: String): String? {
        val trimmed = raw.trim().lowercase()
        return trimmed.takeIf { it.isNotEmpty() && !it.contains(' ') && EMAIL_REGEX.matches(it) }
    }

    fun isValid(raw: String): Boolean = normalize(raw) != null
}
