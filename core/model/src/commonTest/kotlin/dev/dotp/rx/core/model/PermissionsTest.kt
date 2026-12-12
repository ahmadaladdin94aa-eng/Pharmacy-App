package dev.dotp.rx.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PermissionsTest {

    @Test
    fun exhaustiveRolePermissionTable() {
        val expected: Map<Pair<StaffRole, Permission>, Boolean> = buildMap {
            val allPermissions = Permission.entries
            for (permission in allPermissions) {
                put(StaffRole.OWNER to permission, true)
                put(
                    StaffRole.PHARMACIST to permission,
                    permission !in setOf(
                        Permission.MANAGE_STAFF,
                        Permission.MANAGE_SUBSCRIPTION,
                        Permission.EDIT_PHARMACY_SETTINGS,
                        Permission.EXPORT_DATA,
                        Permission.VIEW_AUDIT,
                    ),
                )
                put(
                    StaffRole.ASSISTANT to permission,
                    permission in setOf(
                        Permission.VIEW_ORDERS,
                        Permission.REVIEW_ORDER,
                        Permission.PREPARE_AND_DISPATCH,
                        Permission.VIEW_PRODUCTS,
                    ),
                )
                put(
                    StaffRole.COURIER to permission,
                    permission in setOf(
                        Permission.VIEW_ASSIGNED_DELIVERIES,
                        Permission.MARK_DELIVERED,
                    ),
                )
            }
        }

        assertEquals(StaffRole.entries.size * Permission.entries.size, expected.size)

        for (role in StaffRole.entries) {
            for (permission in Permission.entries) {
                val expectedAllowed = expected.getValue(role to permission)
                assertEquals(
                    expectedAllowed,
                    Permissions.allows(role, permission),
                    "Unexpected permission result for role=$role permission=$permission",
                )
            }
        }
    }

    @Test
    fun courierAssignedDeliveryGuardRequiresMatchingCourierId() {
        val courierIds = setOf("courier-1")
        assertTrue(
            Permissions.allowsAssignedDeliveryAction(
                role = StaffRole.COURIER,
                orderCourierId = "courier-1",
                actorCourierIds = courierIds,
                permission = Permission.MARK_DELIVERED,
            ),
        )
        assertFalse(
            Permissions.allowsAssignedDeliveryAction(
                role = StaffRole.COURIER,
                orderCourierId = "courier-2",
                actorCourierIds = courierIds,
                permission = Permission.MARK_DELIVERED,
            ),
        )
        assertFalse(
            Permissions.allowsAssignedDeliveryAction(
                role = StaffRole.COURIER,
                orderCourierId = null,
                actorCourierIds = courierIds,
                permission = Permission.VIEW_ASSIGNED_DELIVERIES,
            ),
        )
        assertTrue(
            Permissions.allowsAssignedDeliveryAction(
                role = StaffRole.PHARMACIST,
                orderCourierId = "courier-2",
                actorCourierIds = emptySet(),
                permission = Permission.MARK_DELIVERED,
            ),
        )
        assertFalse(
            Permissions.allowsAssignedDeliveryAction(
                role = StaffRole.ASSISTANT,
                orderCourierId = "courier-1",
                actorCourierIds = courierIds,
                permission = Permission.MARK_DELIVERED,
            ),
        )
    }
}
