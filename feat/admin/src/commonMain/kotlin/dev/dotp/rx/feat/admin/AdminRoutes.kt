package dev.dotp.rx.feat.admin

import dev.dotp.rx.core.common.Route
import dev.dotp.rx.core.design.RouteCodec

/**
 * Typed navigation routes for the Platform Admin application (`:feat:admin`).
 */
sealed interface AdminRoute : Route {
    data object SignIn : AdminRoute
    data object Dashboard : AdminRoute
    data object Pharmacies : AdminRoute
    data object CreatePharmacy : AdminRoute
    data class PharmacyDetail(val pharmacyId: String) : AdminRoute
    data class SubscriptionEditor(val pharmacyId: String) : AdminRoute
    data object AllOrders : AdminRoute
    data class OrderDetail(val pharmacyId: String, val orderId: String) : AdminRoute
    data object Customers : AdminRoute
    data object AuditLog : AdminRoute
    data object WhiteLabelHelper : AdminRoute
}

object AdminRouteCodec : RouteCodec<AdminRoute> {
    private const val KEY_SIGN_IN = "admin_signin"
    private const val KEY_DASHBOARD = "admin_dashboard"
    private const val KEY_PHARMACIES = "admin_pharmacies"
    private const val KEY_CREATE_PHARMACY = "admin_create_pharmacy"
    private const val KEY_PHARMACY_DETAIL = "admin_pharmacy:"
    private const val KEY_SUBSCRIPTION_EDITOR = "admin_sub:"
    private const val KEY_ALL_ORDERS = "admin_orders"
    private const val KEY_ORDER_DETAIL = "admin_order:"
    private const val KEY_CUSTOMERS = "admin_customers"
    private const val KEY_AUDIT = "admin_audit"
    private const val KEY_WHITELABEL = "admin_whitelabel"

    override fun encode(route: AdminRoute): String = when (route) {
        AdminRoute.SignIn -> KEY_SIGN_IN
        AdminRoute.Dashboard -> KEY_DASHBOARD
        AdminRoute.Pharmacies -> KEY_PHARMACIES
        AdminRoute.CreatePharmacy -> KEY_CREATE_PHARMACY
        is AdminRoute.PharmacyDetail -> "$KEY_PHARMACY_DETAIL${route.pharmacyId}"
        is AdminRoute.SubscriptionEditor -> "$KEY_SUBSCRIPTION_EDITOR${route.pharmacyId}"
        AdminRoute.AllOrders -> KEY_ALL_ORDERS
        is AdminRoute.OrderDetail -> "$KEY_ORDER_DETAIL${route.pharmacyId}|${route.orderId}"
        AdminRoute.Customers -> KEY_CUSTOMERS
        AdminRoute.AuditLog -> KEY_AUDIT
        AdminRoute.WhiteLabelHelper -> KEY_WHITELABEL
    }

    override fun decode(raw: String): AdminRoute? = when {
        raw == KEY_SIGN_IN -> AdminRoute.SignIn
        raw == KEY_DASHBOARD -> AdminRoute.Dashboard
        raw == KEY_PHARMACIES -> AdminRoute.Pharmacies
        raw == KEY_CREATE_PHARMACY -> AdminRoute.CreatePharmacy
        raw.startsWith(KEY_PHARMACY_DETAIL) -> AdminRoute.PharmacyDetail(raw.removePrefix(KEY_PHARMACY_DETAIL))
        raw.startsWith(KEY_SUBSCRIPTION_EDITOR) -> AdminRoute.SubscriptionEditor(raw.removePrefix(KEY_SUBSCRIPTION_EDITOR))
        raw == KEY_ALL_ORDERS -> AdminRoute.AllOrders
        raw.startsWith(KEY_ORDER_DETAIL) -> {
            val parts = raw.removePrefix(KEY_ORDER_DETAIL).split("|", limit = 2)
            if (parts.size == 2) AdminRoute.OrderDetail(parts[0], parts[1]) else null
        }
        raw == KEY_CUSTOMERS -> AdminRoute.Customers
        raw == KEY_AUDIT -> AdminRoute.AuditLog
        raw == KEY_WHITELABEL -> AdminRoute.WhiteLabelHelper
        else -> null
    }
}
