package dev.dotp.rx.feat.pharm

import dev.dotp.rx.core.common.Route
import dev.dotp.rx.core.design.RouteCodec

/**
 * Typed navigation routes for the Pharmacy application (`:feat:pharm`).
 */
sealed interface PharmRoute : Route {
    data object SignIn : PharmRoute
    data object UnlinkedGate : PharmRoute
    data object Inbox : PharmRoute
    data class OrderReview(val orderId: String) : PharmRoute
    data class Dispatch(val orderId: String? = null) : PharmRoute
    data class DeliveryPayment(val orderId: String? = null) : PharmRoute
    data object Products : PharmRoute
    data object Account : PharmRoute
    data object ManageZones : PharmRoute
    data object ManageCouriers : PharmRoute
    data object ManageStaff : PharmRoute
    data object ManageSettings : PharmRoute
    data object Customers : PharmRoute
    data class CustomerDetail(val customerId: String) : PharmRoute
    data object AuditLog : PharmRoute
    data object Reports : PharmRoute
    data object ExportData : PharmRoute
}

object PharmRouteCodec : RouteCodec<PharmRoute> {
    private const val KEY_SIGN_IN = "signin"
    private const val KEY_UNLINKED = "unlinked"
    private const val KEY_INBOX = "inbox"
    private const val KEY_ORDER_REVIEW = "order_review:"
    private const val KEY_DISPATCH = "dispatch:"
    private const val KEY_DELIVERY = "delivery:"
    private const val KEY_PRODUCTS = "products"
    private const val KEY_ACCOUNT = "account"
    private const val KEY_MANAGE_ZONES = "manage_zones"
    private const val KEY_MANAGE_COURIERS = "manage_couriers"
    private const val KEY_MANAGE_STAFF = "manage_staff"
    private const val KEY_MANAGE_SETTINGS = "manage_settings"
    private const val KEY_CUSTOMERS = "customers"
    private const val KEY_CUSTOMER_DETAIL = "customer_detail:"
    private const val KEY_AUDIT_LOG = "audit_log"
    private const val KEY_REPORTS = "reports"
    private const val KEY_EXPORT_DATA = "export_data"

    override fun encode(route: PharmRoute): String = when (route) {
        PharmRoute.SignIn -> KEY_SIGN_IN
        PharmRoute.UnlinkedGate -> KEY_UNLINKED
        PharmRoute.Inbox -> KEY_INBOX
        is PharmRoute.OrderReview -> "$KEY_ORDER_REVIEW${route.orderId}"
        is PharmRoute.Dispatch -> "$KEY_DISPATCH${route.orderId.orEmpty()}"
        is PharmRoute.DeliveryPayment -> "$KEY_DELIVERY${route.orderId.orEmpty()}"
        PharmRoute.Products -> KEY_PRODUCTS
        PharmRoute.Account -> KEY_ACCOUNT
        PharmRoute.ManageZones -> KEY_MANAGE_ZONES
        PharmRoute.ManageCouriers -> KEY_MANAGE_COURIERS
        PharmRoute.ManageStaff -> KEY_MANAGE_STAFF
        PharmRoute.ManageSettings -> KEY_MANAGE_SETTINGS
        PharmRoute.Customers -> KEY_CUSTOMERS
        is PharmRoute.CustomerDetail -> "$KEY_CUSTOMER_DETAIL${route.customerId}"
        PharmRoute.AuditLog -> KEY_AUDIT_LOG
        PharmRoute.Reports -> KEY_REPORTS
        PharmRoute.ExportData -> KEY_EXPORT_DATA
    }

    override fun decode(raw: String): PharmRoute? = when {
        raw == KEY_SIGN_IN -> PharmRoute.SignIn
        raw == KEY_UNLINKED -> PharmRoute.UnlinkedGate
        raw == KEY_INBOX -> PharmRoute.Inbox
        raw.startsWith(KEY_ORDER_REVIEW) ->
            PharmRoute.OrderReview(raw.removePrefix(KEY_ORDER_REVIEW))
        raw.startsWith(KEY_DISPATCH) ->
            PharmRoute.Dispatch(raw.removePrefix(KEY_DISPATCH).ifEmpty { null })
        raw.startsWith(KEY_DELIVERY) ->
            PharmRoute.DeliveryPayment(raw.removePrefix(KEY_DELIVERY).ifEmpty { null })
        raw == KEY_PRODUCTS -> PharmRoute.Products
        raw == KEY_ACCOUNT -> PharmRoute.Account
        raw == KEY_MANAGE_ZONES -> PharmRoute.ManageZones
        raw == KEY_MANAGE_COURIERS -> PharmRoute.ManageCouriers
        raw == KEY_MANAGE_STAFF -> PharmRoute.ManageStaff
        raw == KEY_MANAGE_SETTINGS -> PharmRoute.ManageSettings
        raw == KEY_CUSTOMERS -> PharmRoute.Customers
        raw.startsWith(KEY_CUSTOMER_DETAIL) ->
            PharmRoute.CustomerDetail(raw.removePrefix(KEY_CUSTOMER_DETAIL))
        raw == KEY_AUDIT_LOG -> PharmRoute.AuditLog
        raw == KEY_REPORTS -> PharmRoute.Reports
        raw == KEY_EXPORT_DATA -> PharmRoute.ExportData
        else -> null
    }
}

/**
 * On [WindowSizeClass.EXPANDED], selecting an order updates the two-pane detail slot without
 * pushing a navigation route; on [WindowSizeClass.COMPACT] and [WindowSizeClass.MEDIUM], it
 * navigates to a detail route.
 */
internal fun shouldPushDetailRouteOnSelect(sizeClass: dev.dotp.rx.core.design.WindowSizeClass): Boolean =
    sizeClass != dev.dotp.rx.core.design.WindowSizeClass.EXPANDED

internal fun detailRouteForOrder(order: dev.dotp.rx.core.model.Order): PharmRoute = when (order.status) {
    dev.dotp.rx.core.model.OrderStatus.PREPARING -> PharmRoute.Dispatch(order.id)
    dev.dotp.rx.core.model.OrderStatus.OUT_FOR_DELIVERY -> PharmRoute.DeliveryPayment(order.id)
    else -> PharmRoute.OrderReview(order.id)
}
