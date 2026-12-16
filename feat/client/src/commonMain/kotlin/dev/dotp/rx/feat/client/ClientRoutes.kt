package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import dev.dotp.rx.core.common.Route
import dev.dotp.rx.core.design.RouteCodec

/**
 * Typed navigation routes for the client ordering journey.
 */
@Immutable
sealed interface ClientRoute : Route {

    @Immutable
    data object SignIn : ClientRoute

    @Immutable
    data object Onboarding : ClientRoute

    @Immutable
    data object Consent : ClientRoute

    @Immutable
    data object Home : ClientRoute

    @Immutable
    data class Search(val initialQuery: String = "") : ClientRoute

    @Immutable
    data class ProductDetails(val productId: String) : ClientRoute

    @Immutable
    data class Cart(val focusRxUpload: Boolean = false) : ClientRoute

    @Immutable
    data object Orders : ClientRoute

    @Immutable
    data class OrderTracking(val orderId: String) : ClientRoute

    @Immutable
    data object Account : ClientRoute

    @Immutable
    data object Addresses : ClientRoute
}

/**
 * Compact String codec for persisting [ClientRoute] back-stacks inside Android `rememberSaveable`.
 * Only primitive string fields are preserved across process death.
 */
object ClientRouteCodec : RouteCodec<ClientRoute> {

    private const val PREFIX_SIGN_IN = "signin"
    private const val PREFIX_ONBOARDING = "onboarding"
    private const val PREFIX_CONSENT = "consent"
    private const val PREFIX_HOME = "home"
    private const val PREFIX_SEARCH = "search:"
    private const val PREFIX_PRODUCT = "product:"
    private const val PREFIX_CART = "cart:"
    private const val PREFIX_ORDERS = "orders"
    private const val PREFIX_TRACKING = "tracking:"
    private const val PREFIX_ACCOUNT = "account"
    private const val PREFIX_ADDRESSES = "addresses"

    override fun encode(route: ClientRoute): String = when (route) {
        ClientRoute.SignIn -> PREFIX_SIGN_IN
        ClientRoute.Onboarding -> PREFIX_ONBOARDING
        ClientRoute.Consent -> PREFIX_CONSENT
        ClientRoute.Home -> PREFIX_HOME
        is ClientRoute.Search -> "$PREFIX_SEARCH${encodeArg(route.initialQuery)}"
        is ClientRoute.ProductDetails -> "$PREFIX_PRODUCT${encodeArg(route.productId)}"
        is ClientRoute.Cart -> "$PREFIX_CART${route.focusRxUpload}"
        ClientRoute.Orders -> PREFIX_ORDERS
        is ClientRoute.OrderTracking -> "$PREFIX_TRACKING${encodeArg(route.orderId)}"
        ClientRoute.Account -> PREFIX_ACCOUNT
        ClientRoute.Addresses -> PREFIX_ADDRESSES
    }

    override fun decode(raw: String): ClientRoute? = when {
        raw == PREFIX_SIGN_IN -> ClientRoute.SignIn
        raw == PREFIX_ONBOARDING -> ClientRoute.Onboarding
        raw == PREFIX_CONSENT -> ClientRoute.Consent
        raw == PREFIX_HOME -> ClientRoute.Home
        raw.startsWith(PREFIX_SEARCH) -> ClientRoute.Search(decodeArg(raw.removePrefix(PREFIX_SEARCH)))
        raw.startsWith(PREFIX_PRODUCT) -> {
            val id = decodeArg(raw.removePrefix(PREFIX_PRODUCT))
            id.takeIf { it.isNotEmpty() }?.let(ClientRoute::ProductDetails)
        }
        raw.startsWith(PREFIX_CART) -> {
            val focus = raw.removePrefix(PREFIX_CART).toBooleanStrictOrNull() ?: false
            ClientRoute.Cart(focusRxUpload = focus)
        }
        raw == PREFIX_ORDERS -> ClientRoute.Orders
        raw.startsWith(PREFIX_TRACKING) -> {
            val id = decodeArg(raw.removePrefix(PREFIX_TRACKING))
            id.takeIf { it.isNotEmpty() }?.let(ClientRoute::OrderTracking)
        }
        raw == PREFIX_ACCOUNT -> ClientRoute.Account
        raw == PREFIX_ADDRESSES -> ClientRoute.Addresses
        else -> null
    }

    private fun encodeArg(value: String): String = buildString(value.length * 2) {
        for (byte in value.encodeToByteArray()) {
            val v = byte.toInt() and 0xFF
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0F])
        }
    }

    private fun decodeArg(hex: String): String {
        if (hex.isEmpty() || hex.length % 2 != 0) return ""
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return ""
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return ""
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out.decodeToString()
    }
}
