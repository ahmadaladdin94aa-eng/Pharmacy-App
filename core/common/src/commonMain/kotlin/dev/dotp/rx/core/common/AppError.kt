package dev.dotp.rx.core.common

enum class ServerErrorCode(val code: String) {
    NOT_AUTHENTICATED("not_authenticated"),
    FORBIDDEN("forbidden"),
    ORDER_NOT_FOUND("order_not_found"),
    CUSTOMER_NOT_FOUND("customer_not_found"),
    PHARMACY_NOT_FOUND("pharmacy_not_found"),
    ADDRESS_NOT_FOUND("address_not_found"),
    COURIER_NOT_FOUND("courier_not_found"),
    ORDER_ID_CONFLICT("order_id_conflict"),
    EVENT_ID_CONFLICT("event_id_conflict"),
    SLUG_TAKEN("slug_taken"),
    TERMINAL_STATE("terminal_state"),
    SELF_TRANSITION("self_transition"),
    INVALID_TRANSITION("invalid_transition"),
    ACTOR_NOT_ALLOWED("actor_not_allowed"),
    CUSTOMER_CANCEL_TOO_LATE("customer_cancel_too_late"),
    EXPIRED_SYSTEM_ONLY("expired_system_only"),
    NO_CONFIRMABLE_ITEMS("no_confirmable_items"),
    INSTAPAY_CONFIRMATION_REQUIRED("instapay_confirmation_required"),
    PAYMENT_NOT_CONFIRMED("payment_not_confirmed"),
    LAST_OWNER("last_owner"),
    ORDER_NOT_EDITABLE("order_not_editable"),
    PHARMACY_CLOSED("pharmacy_closed"),
    PHARMACY_SUSPENDED("pharmacy_suspended"),
    INVALID_PAYMENT_METHOD("invalid_payment_method"),
    INSTAPAY_UNAVAILABLE("instapay_unavailable"),
    NO_DELIVERY_ZONE("no_delivery_zone"),
    EMPTY_ORDER("empty_order"),
    TOO_MANY_ITEMS("too_many_items"),
    INVALID_QUANTITY("invalid_quantity"),
    PRODUCT_UNAVAILABLE("product_unavailable"),
    BELOW_MINIMUM_ORDER("below_minimum_order"),
    INVALID_DECISIONS("invalid_decisions"),
    INVALID_AVAILABILITY("invalid_availability"),
    INVALID_PRICE("invalid_price"),
    ALTERNATIVE_REQUIRED("alternative_required"),
    REASON_REQUIRED("reason_required"),
    ;

    companion object {
        private val byCode: Map<String, ServerErrorCode> = entries.associateBy { it.code }

        fun fromCode(raw: String): ServerErrorCode? = byCode[raw.trim().lowercase()]
    }
}

sealed class AppError(
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause) {

    open val serverCode: ServerErrorCode? get() = null

    data class Network(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError(message, cause)

    data class Unauthorized(
        override val message: String,
        override val serverCode: ServerErrorCode? = null,
    ) : AppError(message)

    data class Forbidden(
        override val message: String,
        override val serverCode: ServerErrorCode? = null,
    ) : AppError(message)

    data class NotFound(
        val entity: String,
        val id: String? = null,
        override val serverCode: ServerErrorCode? = null,
    ) : AppError("$entity not found${id?.let { ": $it" } ?: ""}")

    data class Validation(
        val field: String? = null,
        override val message: String,
        override val serverCode: ServerErrorCode? = null,
    ) : AppError(message)

    data class Conflict(
        override val message: String,
        override val serverCode: ServerErrorCode? = null,
    ) : AppError(message)

    data class RateLimited(
        val retryAfterSeconds: Long? = null,
    ) : AppError("Rate limited")

    data class Timeout(
        override val message: String,
    ) : AppError(message)

    data class Unknown(
        val rawCode: String,
        override val message: String = rawCode,
        override val cause: Throwable? = null,
    ) : AppError(message, cause)

    data class Unexpected(
        override val message: String,
        override val cause: Throwable? = null,
    ) : AppError(message, cause)

    companion object {
        fun fromServerCode(code: String, detail: String? = null): AppError {
            val cleanCode = code.trim().lowercase()
            val msg = detail?.takeIf { it.isNotBlank() } ?: cleanCode
            val serverCode = ServerErrorCode.fromCode(cleanCode)
                ?: return Unknown(rawCode = cleanCode, message = msg)
            return when (serverCode) {
                ServerErrorCode.NOT_AUTHENTICATED -> Unauthorized(msg, serverCode)

                ServerErrorCode.FORBIDDEN,
                ServerErrorCode.ACTOR_NOT_ALLOWED,
                ServerErrorCode.EXPIRED_SYSTEM_ONLY,
                ServerErrorCode.LAST_OWNER,
                ServerErrorCode.PHARMACY_CLOSED,
                ServerErrorCode.PHARMACY_SUSPENDED -> Forbidden(msg, serverCode)

                ServerErrorCode.ORDER_NOT_FOUND -> NotFound("Order", serverCode = serverCode)
                ServerErrorCode.CUSTOMER_NOT_FOUND -> NotFound("Customer", serverCode = serverCode)
                ServerErrorCode.PHARMACY_NOT_FOUND -> NotFound("Pharmacy", serverCode = serverCode)
                ServerErrorCode.ADDRESS_NOT_FOUND -> NotFound("Address", serverCode = serverCode)
                ServerErrorCode.COURIER_NOT_FOUND -> NotFound("Courier", serverCode = serverCode)

                ServerErrorCode.ORDER_ID_CONFLICT,
                ServerErrorCode.EVENT_ID_CONFLICT,
                ServerErrorCode.SLUG_TAKEN,
                ServerErrorCode.TERMINAL_STATE,
                ServerErrorCode.SELF_TRANSITION,
                ServerErrorCode.INVALID_TRANSITION,
                ServerErrorCode.CUSTOMER_CANCEL_TOO_LATE,
                ServerErrorCode.NO_CONFIRMABLE_ITEMS,
                ServerErrorCode.INSTAPAY_CONFIRMATION_REQUIRED,
                ServerErrorCode.PAYMENT_NOT_CONFIRMED,
                ServerErrorCode.ORDER_NOT_EDITABLE -> Conflict(msg, serverCode)

                ServerErrorCode.INVALID_PAYMENT_METHOD,
                ServerErrorCode.INSTAPAY_UNAVAILABLE -> Validation("paymentMethod", msg, serverCode)
                ServerErrorCode.NO_DELIVERY_ZONE -> Validation("deliveryZoneId", msg, serverCode)
                ServerErrorCode.EMPTY_ORDER,
                ServerErrorCode.TOO_MANY_ITEMS,
                ServerErrorCode.PRODUCT_UNAVAILABLE,
                ServerErrorCode.BELOW_MINIMUM_ORDER -> Validation("items", msg, serverCode)
                ServerErrorCode.INVALID_QUANTITY -> Validation("qty", msg, serverCode)
                ServerErrorCode.INVALID_DECISIONS -> Validation("decisions", msg, serverCode)
                ServerErrorCode.INVALID_AVAILABILITY -> Validation("availability", msg, serverCode)
                ServerErrorCode.INVALID_PRICE -> Validation("price", msg, serverCode)
                ServerErrorCode.ALTERNATIVE_REQUIRED -> Validation("alternative", msg, serverCode)
                ServerErrorCode.REASON_REQUIRED -> Validation("reason", msg, serverCode)
            }
        }
    }
}
