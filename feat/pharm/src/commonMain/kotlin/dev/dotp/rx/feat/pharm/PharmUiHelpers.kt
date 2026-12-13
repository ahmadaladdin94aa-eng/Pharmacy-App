package dev.dotp.rx.feat.pharm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import dev.dotp.rx.core.common.CurrencyDisplay
import dev.dotp.rx.core.common.DigitSystem
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.design.DockItem
import dev.dotp.rx.core.design.FloatingDock
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.SubscriptionStatus
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.desktop_window_title
import dev.dotp.rx.feat.pharm.resources.dock_account
import dev.dotp.rx.feat.pharm.resources.dock_delivery
import dev.dotp.rx.feat.pharm.resources.dock_dispatch
import dev.dotp.rx.feat.pharm.resources.dock_orders
import dev.dotp.rx.feat.pharm.resources.dock_products
import dev.dotp.rx.feat.pharm.resources.payment_confirmed
import dev.dotp.rx.feat.pharm.resources.payment_pending
import dev.dotp.rx.feat.pharm.resources.payment_rejected
import dev.dotp.rx.feat.pharm.resources.payment_submitted
import dev.dotp.rx.feat.pharm.resources.role_assistant
import dev.dotp.rx.feat.pharm.resources.role_courier
import dev.dotp.rx.feat.pharm.resources.role_owner
import dev.dotp.rx.feat.pharm.resources.role_pharmacist
import dev.dotp.rx.feat.pharm.resources.sub_active
import dev.dotp.rx.feat.pharm.resources.sub_expired
import dev.dotp.rx.feat.pharm.resources.sub_past_due
import dev.dotp.rx.feat.pharm.resources.sub_suspended
import dev.dotp.rx.feat.pharm.resources.sub_trial
import dev.dotp.rx.feat.pharm.resources.unit_box
import dev.dotp.rx.feat.pharm.resources.unit_strip
import dev.dotp.rx.feat.pharm.resources.unit_tablet
import org.jetbrains.compose.resources.stringResource

@Composable
fun pharmDesktopWindowTitle(): String = stringResource(Res.string.desktop_window_title)

@Composable
internal fun isArabicUiLocale(): Boolean =
    LocalLocale.current.language.startsWith("ar", ignoreCase = true)

@Composable
internal fun roleLabel(role: StaffRole): String = when (role) {
    StaffRole.OWNER -> stringResource(Res.string.role_owner)
    StaffRole.PHARMACIST -> stringResource(Res.string.role_pharmacist)
    StaffRole.ASSISTANT -> stringResource(Res.string.role_assistant)
    StaffRole.COURIER -> stringResource(Res.string.role_courier)
}

@Composable
internal fun saleUnitLabel(unitType: SaleUnitType): String = when (unitType) {
    SaleUnitType.BOX -> stringResource(Res.string.unit_box)
    SaleUnitType.STRIP -> stringResource(Res.string.unit_strip)
    SaleUnitType.TABLET -> stringResource(Res.string.unit_tablet)
}

@Composable
internal fun paymentStatusLabel(status: PaymentStatus): String = when (status) {
    PaymentStatus.PENDING -> stringResource(Res.string.payment_pending)
    PaymentStatus.SUBMITTED -> stringResource(Res.string.payment_submitted)
    PaymentStatus.CONFIRMED -> stringResource(Res.string.payment_confirmed)
    PaymentStatus.REJECTED -> stringResource(Res.string.payment_rejected)
}

@Composable
internal fun subscriptionStatusLabel(status: SubscriptionStatus): String = when (status) {
    SubscriptionStatus.TRIAL -> stringResource(Res.string.sub_trial)
    SubscriptionStatus.ACTIVE -> stringResource(Res.string.sub_active)
    SubscriptionStatus.GRACE -> stringResource(Res.string.sub_past_due)
    SubscriptionStatus.SUSPENDED -> stringResource(Res.string.sub_suspended)
    SubscriptionStatus.EXPIRED -> stringResource(Res.string.sub_expired)
}

internal fun piastresToEditableEgp(piastres: Long): String =
    Fmt.formatPiastres(piastres = piastres, digits = DigitSystem.LATIN, currency = CurrencyDisplay.NONE)

@Composable
internal fun pharmNavItems(
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    role: StaffRole?,
): List<dev.dotp.rx.core.design.AdaptiveNavItem> {
    val isCourier = role == StaffRole.COURIER
    return buildList {
        add(
            dev.dotp.rx.core.design.AdaptiveNavItem(
                key = "inbox",
                label = stringResource(Res.string.dock_orders),
                icon = OliveIcons.Orders,
                badgeCount = if (isCourier) deliveryCount else newOrdersCount,
            ),
        )
        if (!isCourier) {
            add(
                dev.dotp.rx.core.design.AdaptiveNavItem(
                    key = "dispatch",
                    label = stringResource(Res.string.dock_dispatch),
                    icon = OliveIcons.Inventory,
                    badgeCount = dispatchCount,
                ),
            )
        }
        add(
            dev.dotp.rx.core.design.AdaptiveNavItem(
                key = "delivery",
                label = stringResource(Res.string.dock_delivery),
                icon = OliveIcons.Delivery,
                badgeCount = deliveryCount,
            ),
        )
        if (!isCourier) {
            add(
                dev.dotp.rx.core.design.AdaptiveNavItem(
                    key = "products",
                    label = stringResource(Res.string.dock_products),
                    icon = OliveIcons.Medication,
                ),
            )
        }
        add(
            dev.dotp.rx.core.design.AdaptiveNavItem(
                key = "account",
                label = stringResource(Res.string.dock_account),
                icon = OliveIcons.Account,
            ),
        )
    }
}

internal fun navigateToTabKey(key: String, onNavigateTab: (PharmRoute) -> Unit) {
    val target = when (key) {
        "inbox" -> PharmRoute.Inbox
        "dispatch" -> PharmRoute.Dispatch()
        "delivery" -> PharmRoute.DeliveryPayment()
        "products" -> PharmRoute.Products
        "account" -> PharmRoute.Account
        else -> PharmRoute.Inbox
    }
    onNavigateTab(target)
}

@Composable
internal fun PharmBottomDock(
    selectedKey: String,
    newOrdersCount: Int,
    dispatchCount: Int,
    deliveryCount: Int,
    role: StaffRole?,
    onNavigateTab: (PharmRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navItems = pharmNavItems(
        newOrdersCount = newOrdersCount,
        dispatchCount = dispatchCount,
        deliveryCount = deliveryCount,
        role = role,
    )
    val dockItems = navItems.map { DockItem(it.key, it.label, it.icon, it.badgeCount) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
    ) {
        FloatingDock(
            items = dockItems,
            selectedKey = selectedKey,
            onSelect = { key -> navigateToTabKey(key, onNavigateTab) },
        )
    }
}
