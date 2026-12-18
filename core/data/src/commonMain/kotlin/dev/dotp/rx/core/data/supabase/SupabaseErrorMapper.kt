package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.ServerErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.exceptions.RestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

object SupabaseErrorMapper {

    fun map(throwable: Throwable): AppError {
        if (throwable is CancellationException) throw throwable
        if (throwable is AppError) return throwable

        return when (throwable) {
            is HttpRequestTimeoutException -> AppError.Timeout("Request timed out")
            is HttpRequestException -> AppError.Network("Network request failed", throwable)
            is AuthRestException -> mapAuthRest(throwable)
            is RestException -> mapRest(throwable)
            is IOException -> AppError.Network("Network I/O error", throwable)
            else -> extractServerError(throwable.message) ?: AppError.Unknown(
                rawCode = "unexpected",
                message = sanitizeMessage(throwable.message) ?: "Unexpected error",
                cause = throwable,
            )
        }
    }

    private fun mapAuthRest(ex: AuthRestException): AppError {
        val status = ex.statusCode
        if (status == 429) return AppError.RateLimited()
        val authCode = ex.errorCode?.value
        val desc = ex.errorDescription.takeIf { it.isNotBlank() }
        val combined = buildString {
            append(authCode ?: "")
            append(' ')
            append(desc ?: "")
            append(' ')
            append(ex.message ?: "")
        }
        extractServerError(combined)?.let { return it }
        return when (status) {
            401 -> AppError.Unauthorized(sanitizeMessage(desc ?: ex.message) ?: "Unauthorized")
            403 -> AppError.Forbidden(sanitizeMessage(desc ?: ex.message) ?: "Forbidden")
            400, 422 -> AppError.Validation(
                field = "auth",
                message = sanitizeMessage(desc ?: authCode ?: ex.message) ?: "Authentication failed",
            )
            else -> AppError.Unknown(
                rawCode = authCode ?: "auth_$status",
                message = sanitizeMessage(desc ?: ex.message) ?: "Authentication error",
                cause = ex,
            )
        }
    }

    private fun mapRest(ex: RestException): AppError {
        val status = ex.statusCode
        if (status == 429) return AppError.RateLimited()
        val parsed = extractJsonError(ex.message)
        val rawCode = (parsed.first ?: ex.error).takeIf { it.isNotBlank() }
        if (rawCode != null) {
            ServerErrorCode.fromCode(rawCode)?.let { known ->
                return AppError.fromServerCode(known.code, sanitizeMessage(parsed.second ?: ex.description))
            }
        }
        extractServerError(ex.description ?: ex.message)?.let { return it }
        if (rawCode != null) {
            return AppError.fromServerCode(rawCode, sanitizeMessage(parsed.second ?: ex.description))
        }
        return when (status) {
            401 -> AppError.Unauthorized("Not authenticated", ServerErrorCode.NOT_AUTHENTICATED)
            403 -> AppError.Forbidden("Forbidden", ServerErrorCode.FORBIDDEN)
            409 -> AppError.Conflict(sanitizeMessage(ex.description ?: ex.message) ?: "Conflict")
            else -> AppError.Unknown(
                rawCode = "http_$status",
                message = sanitizeMessage(ex.description ?: ex.message) ?: "Server error ($status)",
                cause = ex,
            )
        }
    }

    internal fun extractServerError(rawText: String?): AppError? {
        if (rawText.isNullOrBlank()) return null
        val jsonPair = extractJsonError(rawText)
        jsonPair.first?.let { code ->
            ServerErrorCode.fromCode(code)?.let {
                return AppError.fromServerCode(it.code, sanitizeMessage(jsonPair.second))
            }
        }
        val lower = rawText.lowercase()
        for (known in ServerErrorCode.entries) {
            if (Regex("""(^|[^a-z0-9_])${Regex.escape(known.code)}([^a-z0-9_]|$)""").containsMatchIn(lower)) {
                return AppError.fromServerCode(known.code, sanitizeMessage(jsonPair.second ?: rawText))
            }
        }
        return null
    }

    private fun extractJsonError(raw: String?): Pair<String?, String?> {
        if (raw.isNullOrBlank()) return null to null
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null to null
        val slice = raw.substring(start, end + 1)
        val obj = runCatching { SupabaseJson.parseToJsonElement(slice) as? JsonObject }.getOrNull()
            ?: return null to null
        val msg = obj["message"]?.asTextOrNull()
        val err = obj["error"]?.asTextOrNull()
        val code = obj["code"]?.asTextOrNull()
        val codeCandidate = when {
            msg != null && ServerErrorCode.fromCode(msg) != null -> msg
            code != null && ServerErrorCode.fromCode(code) != null -> code
            err != null && ServerErrorCode.fromCode(err) != null -> err
            else -> code ?: err ?: msg
        }
        return codeCandidate to (obj["details"]?.asTextOrNull() ?: msg ?: err)
    }

    private fun JsonElement.asTextOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun sanitizeMessage(raw: String?): String? =
        raw?.lineSequence()?.firstOrNull()?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
}
