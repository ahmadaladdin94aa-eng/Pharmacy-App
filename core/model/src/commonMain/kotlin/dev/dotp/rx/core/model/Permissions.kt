package dev.dotp.rx.core.model

enum class Permission(val code: String) {
    VIEW_ORDERS("view_orders"),
    REVIEW_ORDER("review_order"),
    EDIT_PRICES("edit_prices"),
    PREPARE_AND_DISPATCH("prepare_and_dispatch"),
    CONFIRM_PAYMENT("confirm_payment"),
    VIEW_PRESCRIPTION_IMAGES("view_prescription_images"),
    VIEW_PRODUCTS("view_products"),
    EDIT_PRODUCTS("edit_products"),
    VIEW_ASSIGNED_DELIVERIES("view_assigned_deliveries"),
    MARK_DELIVERED("mark_delivered"),
    MANAGE_STAFF("manage_staff"),
    MANAGE_SUBSCRIPTION("manage_subscription"),
    EDIT_PHARMACY_SETTINGS("edit_pharmacy_settings"),
    MANAGE_ZONES_COURIERS("manage_zones_couriers"),
    VIEW_CUSTOMERS("view_customers"),
    VIEW_REPORTS("view_reports"),
    EXPORT_DATA("export_data"),
    VIEW_AUDIT("view_audit");

    companion object {
        fun fromCode(code: String): Permission? = entries.firstOrNull { it.code == code }
    }
}

object Permissions {

    private val pharmacistRestricted = setOf(
        Permission.MANAGE_STAFF,
        Permission.MANAGE_SUBSCRIPTION,
        Permission.EDIT_PHARMACY_SETTINGS,
        Permission.EXPORT_DATA,
        Permission.VIEW_AUDIT,
    )

    private val assistantAllowed = setOf(
        Permission.VIEW_ORDERS,
        Permission.REVIEW_ORDER,
        Permission.PREPARE_AND_DISPATCH,
        Permission.VIEW_PRODUCTS,
    )

    private val courierAllowed = setOf(
        Permission.VIEW_ASSIGNED_DELIVERIES,
        Permission.MARK_DELIVERED,
    )

    fun allows(role: StaffRole, permission: Permission): Boolean = when (role) {
        StaffRole.OWNER -> true
        StaffRole.PHARMACIST -> permission !in pharmacistRestricted
        StaffRole.ASSISTANT -> permission in assistantAllowed
        StaffRole.COURIER -> permission in courierAllowed
    }

    fun allowsAssignedDeliveryAction(
        role: StaffRole,
        orderCourierId: String?,
        actorCourierIds: Set<String>,
        permission: Permission,
    ): Boolean {
        if (!allows(role, permission)) return false
        return if (role == StaffRole.COURIER) {
            orderCourierId != null && orderCourierId in actorCourierIds
        } else {
            true
        }
    }
}
