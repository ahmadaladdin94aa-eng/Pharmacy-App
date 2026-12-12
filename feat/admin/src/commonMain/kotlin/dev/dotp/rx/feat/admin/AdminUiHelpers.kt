package dev.dotp.rx.feat.admin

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
import dev.dotp.rx.core.data.ProductCsvParser
import dev.dotp.rx.core.design.DockItem
import dev.dotp.rx.core.design.FloatingDock
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.model.SubscriptionStatus
import dev.dotp.rx.feat.admin.resources.Res
import dev.dotp.rx.feat.admin.resources.dock_audit
import dev.dotp.rx.feat.admin.resources.dock_dashboard
import dev.dotp.rx.feat.admin.resources.dock_orders
import dev.dotp.rx.feat.admin.resources.dock_pharmacies
import dev.dotp.rx.feat.admin.resources.dock_whitelabel
import dev.dotp.rx.feat.admin.resources.sub_active
import dev.dotp.rx.feat.admin.resources.sub_expired
import dev.dotp.rx.feat.admin.resources.sub_grace
import dev.dotp.rx.feat.admin.resources.sub_suspended
import dev.dotp.rx.feat.admin.resources.sub_trial
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun isArabicUiLocale(): Boolean =
    LocalLocale.current.language.startsWith("ar", ignoreCase = true)

@Composable
internal fun subscriptionStatusLabel(status: SubscriptionStatus): String = when (status) {
    SubscriptionStatus.TRIAL -> stringResource(Res.string.sub_trial)
    SubscriptionStatus.ACTIVE -> stringResource(Res.string.sub_active)
    SubscriptionStatus.GRACE -> stringResource(Res.string.sub_grace)
    SubscriptionStatus.SUSPENDED -> stringResource(Res.string.sub_suspended)
    SubscriptionStatus.EXPIRED -> stringResource(Res.string.sub_expired)
}

internal fun parseAdminEgpToPiastres(raw: String, allowZero: Boolean = true): Long? {
    val cleaned = Fmt.toAsciiDigits(raw.trim()).replace(" ", "")
    if (allowZero && (cleaned.isEmpty() || cleaned == "0" || cleaned == "0.0" || cleaned == "0.00")) {
        return 0L
    }
    return ProductCsvParser.parseEgpToPiastres(cleaned)
}

internal fun piastresToEditableEgp(piastres: Long): String =
    Fmt.formatPiastres(piastres = piastres, digits = DigitSystem.LATIN, currency = CurrencyDisplay.NONE)

@Composable
internal fun AdminBottomDock(
    selectedKey: String,
    pendingOrdersCount: Int,
    onNavigateTab: (AdminRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        DockItem(
            key = "dashboard",
            label = stringResource(Res.string.dock_dashboard),
            icon = OliveIcons.Home,
        ),
        DockItem(
            key = "pharmacies",
            label = stringResource(Res.string.dock_pharmacies),
            icon = OliveIcons.Medication,
        ),
        DockItem(
            key = "orders",
            label = stringResource(Res.string.dock_orders),
            icon = OliveIcons.Orders,
            badgeCount = pendingOrdersCount,
        ),
        DockItem(
            key = "audit",
            label = stringResource(Res.string.dock_audit),
            icon = OliveIcons.Info,
        ),
        DockItem(
            key = "whitelabel",
            label = stringResource(Res.string.dock_whitelabel),
            icon = OliveIcons.Settings,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.sm),
    ) {
        FloatingDock(
            items = items,
            selectedKey = selectedKey,
            onSelect = { key ->
                val target = when (key) {
                    "dashboard" -> AdminRoute.Dashboard
                    "pharmacies" -> AdminRoute.Pharmacies
                    "orders" -> AdminRoute.AllOrders
                    "audit" -> AdminRoute.AuditLog
                    "whitelabel" -> AdminRoute.WhiteLabelHelper
                    else -> AdminRoute.Dashboard
                }
                onNavigateTab(target)
            },
        )
    }
}
