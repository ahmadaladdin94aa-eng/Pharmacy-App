package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.Route
import dev.dotp.rx.core.design.RouteCodec

/**
 * Typed navigation routes for the Pharmacy application (`:feat:pharm`).
 */
sealed interface PharmRoute : Route {
    data object SignIn : PharmRoute
    data object Inbox : PharmRoute
    data class OrderReview(val orderId: String) : PharmRoute
    data class Dispatch(val orderId: String? = null) : PharmRoute
    data class DeliveryPayment(val orderId: String? = null) : PharmRoute
    data object Products : PharmRoute
    data object Account : PharmRoute
}

object PharmRouteCodec : RouteCodec<PharmRoute> {
    private const val KEY_SIGN_IN = "signin"
    private const val KEY_INBOX = "inbox"
    private const val KEY_ORDER_REVIEW = "order_review:"
    private const val KEY_DISPATCH = "dispatch:"
    private const val KEY_DELIVERY = "delivery:"
    private const val KEY_PRODUCTS = "products"
    private const val KEY_ACCOUNT = "account"

    override fun encode(route: PharmRoute): String = when (route) {
        PharmRoute.SignIn -> KEY_SIGN_IN
        PharmRoute.Inbox -> KEY_INBOX
        is PharmRoute.OrderReview -> "$KEY_ORDER_REVIEW${route.orderId}"
        is PharmRoute.Dispatch -> "$KEY_DISPATCH${route.orderId.orEmpty()}"
        is PharmRoute.DeliveryPayment -> "$KEY_DELIVERY${route.orderId.orEmpty()}"
        PharmRoute.Products -> KEY_PRODUCTS
        PharmRoute.Account -> KEY_ACCOUNT
    }

    override fun decode(raw: String): PharmRoute? = when {
        raw == KEY_SIGN_IN -> PharmRoute.SignIn
        raw == KEY_INBOX -> PharmRoute.Inbox
        raw.startsWith(KEY_ORDER_REVIEW) ->
            PharmRoute.OrderReview(raw.removePrefix(KEY_ORDER_REVIEW))
        raw.startsWith(KEY_DISPATCH) ->
            PharmRoute.Dispatch(raw.removePrefix(KEY_DISPATCH).ifEmpty { null })
        raw.startsWith(KEY_DELIVERY) ->
            PharmRoute.DeliveryPayment(raw.removePrefix(KEY_DELIVERY).ifEmpty { null })
        raw == KEY_PRODUCTS -> PharmRoute.Products
        raw == KEY_ACCOUNT -> PharmRoute.Account
        else -> null
    }
}
