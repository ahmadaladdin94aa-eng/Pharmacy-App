package dev.dotp.rx.core.common

sealed class AppError(
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause) {

    data class Network(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError(message, cause)

    data class Unauthorized(
        override val message: String,
    ) : AppError(message)

    data class Forbidden(
        override val message: String,
    ) : AppError(message)

    data class NotFound(
        val entity: String,
        val id: String? = null,
    ) : AppError("$entity not found${id?.let { ": $it" } ?: ""}")

    data class Validation(
        val field: String? = null,
        override val message: String,
    ) : AppError(message)

    data class Conflict(
        override val message: String,
    ) : AppError(message)

    data class RateLimited(
        val retryAfterSeconds: Long? = null,
    ) : AppError("Rate limited")

    data class Timeout(
        override val message: String,
    ) : AppError(message)

    data class Unexpected(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError(message, cause)
}
