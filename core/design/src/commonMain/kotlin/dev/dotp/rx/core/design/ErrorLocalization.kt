package dev.dotp.rx.core.design

import androidx.compose.runtime.Composable
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.ServerErrorCode
import dev.dotp.rx.core.design.resources.Res
import dev.dotp.rx.core.design.resources.err_actor_not_allowed
import dev.dotp.rx.core.design.resources.err_address_not_found
import dev.dotp.rx.core.design.resources.err_alternative_required
import dev.dotp.rx.core.design.resources.err_below_minimum_order
import dev.dotp.rx.core.design.resources.err_courier_not_found
import dev.dotp.rx.core.design.resources.err_customer_cancel_too_late
import dev.dotp.rx.core.design.resources.err_customer_not_found
import dev.dotp.rx.core.design.resources.err_empty_order
import dev.dotp.rx.core.design.resources.err_event_id_conflict
import dev.dotp.rx.core.design.resources.err_expired_system_only
import dev.dotp.rx.core.design.resources.err_forbidden
import dev.dotp.rx.core.design.resources.err_instapay_confirmation_required
import dev.dotp.rx.core.design.resources.err_instapay_unavailable
import dev.dotp.rx.core.design.resources.err_invalid_availability
import dev.dotp.rx.core.design.resources.err_invalid_decisions
import dev.dotp.rx.core.design.resources.err_invalid_payment_method
import dev.dotp.rx.core.design.resources.err_invalid_price
import dev.dotp.rx.core.design.resources.err_invalid_quantity
import dev.dotp.rx.core.design.resources.err_invalid_transition
import dev.dotp.rx.core.design.resources.err_last_owner
import dev.dotp.rx.core.design.resources.err_network
import dev.dotp.rx.core.design.resources.err_no_confirmable_items
import dev.dotp.rx.core.design.resources.err_no_delivery_zone
import dev.dotp.rx.core.design.resources.err_not_authenticated
import dev.dotp.rx.core.design.resources.err_order_id_conflict
import dev.dotp.rx.core.design.resources.err_order_not_editable
import dev.dotp.rx.core.design.resources.err_order_not_found
import dev.dotp.rx.core.design.resources.err_payment_not_confirmed
import dev.dotp.rx.core.design.resources.err_pharmacy_closed
import dev.dotp.rx.core.design.resources.err_pharmacy_not_found
import dev.dotp.rx.core.design.resources.err_pharmacy_suspended
import dev.dotp.rx.core.design.resources.err_product_unavailable
import dev.dotp.rx.core.design.resources.err_rate_limited
import dev.dotp.rx.core.design.resources.err_reason_required
import dev.dotp.rx.core.design.resources.err_self_transition
import dev.dotp.rx.core.design.resources.err_slug_taken
import dev.dotp.rx.core.design.resources.err_terminal_state
import dev.dotp.rx.core.design.resources.err_timeout
import dev.dotp.rx.core.design.resources.err_too_many_items
import dev.dotp.rx.core.design.resources.err_unknown
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

fun ServerErrorCode.toStringResource(): StringResource = when (this) {
    ServerErrorCode.NOT_AUTHENTICATED -> Res.string.err_not_authenticated
    ServerErrorCode.FORBIDDEN -> Res.string.err_forbidden
    ServerErrorCode.ORDER_NOT_FOUND -> Res.string.err_order_not_found
    ServerErrorCode.CUSTOMER_NOT_FOUND -> Res.string.err_customer_not_found
    ServerErrorCode.PHARMACY_NOT_FOUND -> Res.string.err_pharmacy_not_found
    ServerErrorCode.ADDRESS_NOT_FOUND -> Res.string.err_address_not_found
    ServerErrorCode.COURIER_NOT_FOUND -> Res.string.err_courier_not_found
    ServerErrorCode.ORDER_ID_CONFLICT -> Res.string.err_order_id_conflict
    ServerErrorCode.EVENT_ID_CONFLICT -> Res.string.err_event_id_conflict
    ServerErrorCode.SLUG_TAKEN -> Res.string.err_slug_taken
    ServerErrorCode.TERMINAL_STATE -> Res.string.err_terminal_state
    ServerErrorCode.SELF_TRANSITION -> Res.string.err_self_transition
    ServerErrorCode.INVALID_TRANSITION -> Res.string.err_invalid_transition
    ServerErrorCode.ACTOR_NOT_ALLOWED -> Res.string.err_actor_not_allowed
    ServerErrorCode.CUSTOMER_CANCEL_TOO_LATE -> Res.string.err_customer_cancel_too_late
    ServerErrorCode.EXPIRED_SYSTEM_ONLY -> Res.string.err_expired_system_only
    ServerErrorCode.NO_CONFIRMABLE_ITEMS -> Res.string.err_no_confirmable_items
    ServerErrorCode.INSTAPAY_CONFIRMATION_REQUIRED -> Res.string.err_instapay_confirmation_required
    ServerErrorCode.PAYMENT_NOT_CONFIRMED -> Res.string.err_payment_not_confirmed
    ServerErrorCode.LAST_OWNER -> Res.string.err_last_owner
    ServerErrorCode.ORDER_NOT_EDITABLE -> Res.string.err_order_not_editable
    ServerErrorCode.PHARMACY_CLOSED -> Res.string.err_pharmacy_closed
    ServerErrorCode.PHARMACY_SUSPENDED -> Res.string.err_pharmacy_suspended
    ServerErrorCode.INVALID_PAYMENT_METHOD -> Res.string.err_invalid_payment_method
    ServerErrorCode.INSTAPAY_UNAVAILABLE -> Res.string.err_instapay_unavailable
    ServerErrorCode.NO_DELIVERY_ZONE -> Res.string.err_no_delivery_zone
    ServerErrorCode.EMPTY_ORDER -> Res.string.err_empty_order
    ServerErrorCode.TOO_MANY_ITEMS -> Res.string.err_too_many_items
    ServerErrorCode.INVALID_QUANTITY -> Res.string.err_invalid_quantity
    ServerErrorCode.PRODUCT_UNAVAILABLE -> Res.string.err_product_unavailable
    ServerErrorCode.BELOW_MINIMUM_ORDER -> Res.string.err_below_minimum_order
    ServerErrorCode.INVALID_DECISIONS -> Res.string.err_invalid_decisions
    ServerErrorCode.INVALID_AVAILABILITY -> Res.string.err_invalid_availability
    ServerErrorCode.INVALID_PRICE -> Res.string.err_invalid_price
    ServerErrorCode.ALTERNATIVE_REQUIRED -> Res.string.err_alternative_required
    ServerErrorCode.REASON_REQUIRED -> Res.string.err_reason_required
}

@Composable
fun localizedAppError(error: AppError): String {
    error.serverCode?.let { return stringResource(it.toStringResource()) }
    return when (error) {
        is AppError.Network -> stringResource(Res.string.err_network)
        is AppError.RateLimited -> stringResource(Res.string.err_rate_limited)
        is AppError.Timeout -> stringResource(Res.string.err_timeout)
        is AppError.Unauthorized -> stringResource(Res.string.err_not_authenticated)
        is AppError.Forbidden -> stringResource(Res.string.err_forbidden)
        is AppError.Unknown -> stringResource(Res.string.err_unknown)
        is AppError.NotFound -> error.message
        is AppError.Validation -> error.message
        is AppError.Conflict -> error.message
        is AppError.Unexpected -> stringResource(Res.string.err_unknown)
    }
}
