package dev.dotp.rx.core.common

sealed interface AppError {
    data class Network(
        val message: String,
        val cause: Throwable? = null,
    ) : AppError

    data class Unauthorized(
        val message: String,
    ) : AppError

    data class Forbidden(
        val message: String,
    ) : AppError

    data class NotFound(
        val entity: String,
        val id: String? = null,
    ) : AppError

    data class Validation(
        val field: String? = null,
        val message: String,
    ) : AppError

    data class Conflict(
        val message: String,
    ) : AppError

    data class RateLimited(
        val retryAfterSeconds: Long? = null,
    ) : AppError

    data class Timeout(
        val message: String,
    ) : AppError

    data class Unexpected(
        val message: String,
        val cause: Throwable? = null,
    ) : AppError
}
