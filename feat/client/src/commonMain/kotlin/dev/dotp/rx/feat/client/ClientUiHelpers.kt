package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import dev.dotp.rx.core.design.DockItem
import dev.dotp.rx.core.design.FloatingDock
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.core.model.PaymentStatus
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.consent_health_body
import dev.dotp.rx.feat.client.resources.consent_health_title
import dev.dotp.rx.feat.client.resources.consent_privacy_body
import dev.dotp.rx.feat.client.resources.consent_privacy_title
import dev.dotp.rx.feat.client.resources.consent_terms_body
import dev.dotp.rx.feat.client.resources.consent_terms_title
import dev.dotp.rx.feat.client.resources.dock_account
import dev.dotp.rx.feat.client.resources.dock_cart
import dev.dotp.rx.feat.client.resources.dock_home
import dev.dotp.rx.feat.client.resources.dock_orders
import dev.dotp.rx.feat.client.resources.payment_confirmed
import dev.dotp.rx.feat.client.resources.payment_pending
import dev.dotp.rx.feat.client.resources.payment_rejected
import dev.dotp.rx.feat.client.resources.payment_submitted
import dev.dotp.rx.feat.client.resources.product_unit_pack
import dev.dotp.rx.feat.client.resources.unit_box
import dev.dotp.rx.feat.client.resources.unit_strip
import dev.dotp.rx.feat.client.resources.unit_tablet
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun isArabicUiLocale(): Boolean =
    LocalLocale.current.language.startsWith("ar", ignoreCase = true)

@Composable
internal fun saleUnitLabel(unitType: SaleUnitType): String = when (unitType) {
    SaleUnitType.BOX -> stringResource(Res.string.unit_box)
    SaleUnitType.STRIP -> stringResource(Res.string.unit_strip)
    SaleUnitType.TABLET -> stringResource(Res.string.unit_tablet)
}

@Composable
internal fun unitWithPackLabel(unitType: SaleUnitType, unitsPerPack: Int): String {
    val unitName = saleUnitLabel(unitType)
    val qtyStr = formatDigitsForLocale(unitsPerPack, LocalLocale.current.language)
    return stringResource(Res.string.product_unit_pack, unitName, qtyStr)
}

@Composable
internal fun paymentStatusLabel(status: PaymentStatus): String = when (status) {
    PaymentStatus.PENDING -> stringResource(Res.string.payment_pending)
    PaymentStatus.SUBMITTED -> stringResource(Res.string.payment_submitted)
    PaymentStatus.CONFIRMED -> stringResource(Res.string.payment_confirmed)
    PaymentStatus.REJECTED -> stringResource(Res.string.payment_rejected)
}

@Composable
internal fun consentTitleFor(type: ConsentType): String = when (type) {
    ConsentType.TERMS -> stringResource(Res.string.consent_terms_title)
    ConsentType.PRIVACY -> stringResource(Res.string.consent_privacy_title)
    ConsentType.HEALTH_DATA -> stringResource(Res.string.consent_health_title)
}

@Composable
internal fun consentBodyMap(): Map<ConsentType, String> = mapOf(
    ConsentType.TERMS to stringResource(Res.string.consent_terms_body),
    ConsentType.PRIVACY to stringResource(Res.string.consent_privacy_body),
    ConsentType.HEALTH_DATA to stringResource(Res.string.consent_health_body),
)

@Composable
internal fun ClientBottomDock(
    selectedKey: String,
    activeOrdersCount: Int,
    cartCount: Int,
    onNavigateTab: (ClientRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        DockItem(
            key = "home",
            label = stringResource(Res.string.dock_home),
            icon = OliveIcons.Home,
        ),
        DockItem(
            key = "orders",
            label = stringResource(Res.string.dock_orders),
            icon = OliveIcons.Orders,
            badgeCount = activeOrdersCount,
        ),
        DockItem(
            key = "cart",
            label = stringResource(Res.string.dock_cart),
            icon = OliveIcons.Cart,
            badgeCount = cartCount,
        ),
        DockItem(
            key = "account",
            label = stringResource(Res.string.dock_account),
            icon = OliveIcons.Account,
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
                val route = when (key) {
                    "home" -> ClientRoute.Home
                    "orders" -> ClientRoute.Orders
                    "cart" -> ClientRoute.Cart()
                    "account" -> ClientRoute.Account
                    else -> ClientRoute.Home
                }
                onNavigateTab(route)
            },
        )
    }
}
