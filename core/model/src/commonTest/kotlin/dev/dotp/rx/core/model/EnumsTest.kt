package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EnumsTest {

    private val snakeRegex = Regex("^[a-z]+(_[a-z]+)*$")

    @Test
    fun enumCodesMatchGoldenListsAndRoundTrip() {
        assertEnumGolden(
            values = OrderStatus.entries,
            codes = OrderStatus.entries.map { it.code },
            golden = listOf(
                "sent",
                "under_review",
                "awaiting_customer",
                "preparing",
                "out_for_delivery",
                "delivered",
                "rejected",
                "cancelled_by_customer",
                "cancelled_by_pharmacy",
                "expired",
            ),
            fromCode = OrderStatus::fromCode,
        )
        assertEnumGolden(
            values = Actor.entries,
            codes = Actor.entries.map { it.code },
            golden = listOf("customer", "staff", "system"),
            fromCode = Actor::fromCode,
        )
        assertEnumGolden(
            values = PaymentMethod.entries,
            codes = PaymentMethod.entries.map { it.code },
            golden = listOf("cash_on_delivery", "instapay"),
            fromCode = PaymentMethod::fromCode,
        )
        assertEnumGolden(
            values = PaymentStatus.entries,
            codes = PaymentStatus.entries.map { it.code },
            golden = listOf("pending", "submitted", "confirmed", "rejected"),
            fromCode = PaymentStatus::fromCode,
        )
        assertEnumGolden(
            values = SaleUnitType.entries,
            codes = SaleUnitType.entries.map { it.code },
            golden = listOf("box", "strip", "tablet"),
            fromCode = SaleUnitType::fromCode,
        )
        assertEnumGolden(
            values = SubscriptionStatus.entries,
            codes = SubscriptionStatus.entries.map { it.code },
            golden = listOf("trial", "active", "grace", "expired", "suspended"),
            fromCode = SubscriptionStatus::fromCode,
        )
        assertEnumGolden(
            values = ItemAvailability.entries,
            codes = ItemAvailability.entries.map { it.code },
            golden = listOf("available", "unavailable", "alternative_proposed"),
            fromCode = ItemAvailability::fromCode,
        )
        assertEnumGolden(
            values = CustomerDecision.entries,
            codes = CustomerDecision.entries.map { it.code },
            golden = listOf("pending", "accepted", "declined"),
            fromCode = CustomerDecision::fromCode,
        )
        assertEnumGolden(
            values = StaffRole.entries,
            codes = StaffRole.entries.map { it.code },
            golden = listOf("owner", "pharmacist", "assistant", "courier"),
            fromCode = StaffRole::fromCode,
        )
        assertEnumGolden(
            values = ConsentType.entries,
            codes = ConsentType.entries.map { it.code },
            golden = listOf("terms", "privacy", "health_data"),
            fromCode = ConsentType::fromCode,
        )
        assertEnumGolden(
            values = AuditAction.entries,
            codes = AuditAction.entries.map { it.code },
            golden = listOf(
                "view_prescription",
                "view_customer",
                "admin_view_order",
                "edit_order_pricing",
                "confirm_payment",
                "export_data",
                "suspend_subscription",
                "reactivate_subscription",
            ),
            fromCode = AuditAction::fromCode,
        )
        assertEnumGolden(
            values = OrderEventKind.entries,
            codes = OrderEventKind.entries.map { it.code },
            golden = listOf("status_change", "payment_change"),
            fromCode = OrderEventKind::fromCode,
        )
    }

    private fun <E : Enum<E>> assertEnumGolden(
        values: List<E>,
        codes: List<String>,
        golden: List<String>,
        fromCode: (String) -> E?,
    ) {
        assertEquals(golden, codes)
        assertEquals(codes.size, codes.toSet().size)
        for ((index, value) in values.withIndex()) {
            val code = codes[index]
            assertTrue(snakeRegex.matches(code), "Not lowercase_snake: $code")
            assertEquals(value, fromCode(code))
            assertNull(fromCode(value.name))
        }
        assertNull(fromCode("unknown_code_xyz"))
        assertNull(fromCode(""))
    }
}
