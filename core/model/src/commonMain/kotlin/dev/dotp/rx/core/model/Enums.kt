package dev.dotp.rx.core.model

enum class OrderStatus(
    val code: String,
    val isTerminal: Boolean = false,
) {
    SENT("sent"),
    UNDER_REVIEW("under_review"),
    AWAITING_CUSTOMER("awaiting_customer"),
    PREPARING("preparing"),
    OUT_FOR_DELIVERY("out_for_delivery"),
    DELIVERED("delivered", isTerminal = true),
    REJECTED("rejected", isTerminal = true),
    CANCELLED_BY_CUSTOMER("cancelled_by_customer", isTerminal = true),
    CANCELLED_BY_PHARMACY("cancelled_by_pharmacy", isTerminal = true),
    EXPIRED("expired", isTerminal = true);

    companion object {
        fun fromCode(code: String): OrderStatus? = entries.firstOrNull { it.code == code }
    }
}

enum class Actor(val code: String) {
    CUSTOMER("customer"),
    STAFF("staff"),
    SYSTEM("system");

    companion object {
        fun fromCode(code: String): Actor? = entries.firstOrNull { it.code == code }
    }
}

enum class PaymentMethod(val code: String) {
    CASH_ON_DELIVERY("cash_on_delivery"),
    INSTAPAY("instapay");

    companion object {
        fun fromCode(code: String): PaymentMethod? = entries.firstOrNull { it.code == code }
    }
}

enum class PaymentStatus(val code: String) {
    PENDING("pending"),
    SUBMITTED("submitted"),
    CONFIRMED("confirmed"),
    REJECTED("rejected");

    companion object {
        fun fromCode(code: String): PaymentStatus? = entries.firstOrNull { it.code == code }
    }
}

enum class SaleUnitType(val code: String) {
    BOX("box"),
    STRIP("strip"),
    TABLET("tablet");

    companion object {
        fun fromCode(code: String): SaleUnitType? = entries.firstOrNull { it.code == code }
    }
}

enum class SubscriptionStatus(val code: String) {
    TRIAL("trial"),
    ACTIVE("active"),
    GRACE("grace"),
    EXPIRED("expired"),
    SUSPENDED("suspended");

    companion object {
        fun fromCode(code: String): SubscriptionStatus? = entries.firstOrNull { it.code == code }
    }
}

enum class ItemAvailability(val code: String) {
    AVAILABLE("available"),
    UNAVAILABLE("unavailable"),
    ALTERNATIVE_PROPOSED("alternative_proposed");

    companion object {
        fun fromCode(code: String): ItemAvailability? = entries.firstOrNull { it.code == code }
    }
}

enum class CustomerDecision(val code: String) {
    PENDING("pending"),
    ACCEPTED("accepted"),
    DECLINED("declined");

    companion object {
        fun fromCode(code: String): CustomerDecision? = entries.firstOrNull { it.code == code }
    }
}

enum class StaffRole(val code: String) {
    OWNER("owner"),
    PHARMACIST("pharmacist"),
    ASSISTANT("assistant"),
    COURIER("courier");

    companion object {
        fun fromCode(code: String): StaffRole? = entries.firstOrNull { it.code == code }
    }
}

enum class ConsentType(val code: String) {
    TERMS("terms"),
    PRIVACY("privacy"),
    HEALTH_DATA("health_data");

    companion object {
        fun fromCode(code: String): ConsentType? = entries.firstOrNull { it.code == code }
    }
}

enum class AuditAction(val code: String) {
    VIEW_PRESCRIPTION("view_prescription"),
    VIEW_CUSTOMER("view_customer"),
    ADMIN_VIEW_ORDER("admin_view_order"),
    EDIT_ORDER_PRICING("edit_order_pricing"),
    CONFIRM_PAYMENT("confirm_payment"),
    EXPORT_DATA("export_data"),
    SUSPEND_SUBSCRIPTION("suspend_subscription"),
    REACTIVATE_SUBSCRIPTION("reactivate_subscription");

    companion object {
        fun fromCode(code: String): AuditAction? = entries.firstOrNull { it.code == code }
    }
}

enum class OrderEventKind(val code: String) {
    STATUS_CHANGE("status_change"),
    PAYMENT_CHANGE("payment_change");

    companion object {
        fun fromCode(code: String): OrderEventKind? = entries.firstOrNull { it.code == code }
    }
}
