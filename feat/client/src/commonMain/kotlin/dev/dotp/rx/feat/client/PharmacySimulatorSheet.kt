package dev.dotp.rx.feat.client

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.TextAction
import dev.dotp.rx.core.design.orderStatusLabel
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.action_close
import dev.dotp.rx.feat.client.resources.debug_sim_advance_expiry
import dev.dotp.rx.feat.client.resources.debug_sim_confirm_payment
import dev.dotp.rx.feat.client.resources.debug_sim_mark_delivered
import dev.dotp.rx.feat.client.resources.debug_sim_propose_quote
import dev.dotp.rx.feat.client.resources.debug_sim_reject
import dev.dotp.rx.feat.client.resources.debug_sim_start_delivery
import dev.dotp.rx.feat.client.resources.debug_sim_start_review
import dev.dotp.rx.feat.client.resources.debug_simulator_active_order
import dev.dotp.rx.feat.client.resources.debug_simulator_no_order
import dev.dotp.rx.feat.client.resources.debug_simulator_subtitle
import dev.dotp.rx.feat.client.resources.debug_simulator_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Debug-only modal bottom sheet simulating pharmacist, courier, and server expiry actions
 * against the active [FakeServer]. Rendered ONLY when `debugTools == true` and
 * [DebugSimulatorActions] is provided by the container.
 *
 * NOTE: Runtime flag guarding alone does not guarantee R8 dead-code elimination of debug UI in
 * release builds unless `:app:client` uses `isMinifyEnabled = true` or split release variants.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PharmacySimulatorSheet(
    targetOrder: Order?,
    actions: DebugSimulatorActions,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var feedback by remember { mutableStateOf<Pair<BannerTone, String>?>(null) }

    fun runOrderAction(block: suspend (String) -> Outcome<Order>) {
        val order = targetOrder ?: return
        scope.launch {
            feedback = when (val res = block(order.id)) {
                is Outcome.Success -> BannerTone.SUCCESS to "${res.value.displayReference()} -> ${res.value.status.code}"
                is Outcome.Failure -> BannerTone.ERROR to res.error.message
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.debug_simulator_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(Res.string.debug_simulator_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            feedback?.let { (tone, msg) ->
                InfoBanner(message = msg, tone = tone)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (targetOrder == null) {
                InfoBanner(
                    message = stringResource(Res.string.debug_simulator_no_order),
                    tone = BannerTone.INFO,
                )
            } else {
                InfoBanner(
                    message = stringResource(
                        Res.string.debug_simulator_active_order,
                        targetOrder.displayReference(),
                        orderStatusLabel(targetOrder.status),
                    ),
                    tone = BannerTone.INFO,
                )

                PrimaryButton(
                    text = stringResource(Res.string.debug_sim_start_review),
                    onClick = { runOrderAction(actions::startReview) },
                    enabled = targetOrder.status == OrderStatus.SENT,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_propose_quote),
                    onClick = { runOrderAction(actions::proposeQuote) },
                    enabled = targetOrder.status == OrderStatus.UNDER_REVIEW,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_start_delivery),
                    onClick = { runOrderAction(actions::startDelivery) },
                    enabled = targetOrder.status == OrderStatus.PREPARING,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_confirm_payment),
                    onClick = { runOrderAction(actions::confirmPayment) },
                    enabled = !targetOrder.status.isTerminal,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_mark_delivered),
                    onClick = { runOrderAction(actions::markDelivered) },
                    enabled = targetOrder.status == OrderStatus.OUT_FOR_DELIVERY,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(
                    text = stringResource(Res.string.debug_sim_reject),
                    onClick = { runOrderAction(actions::reject) },
                    enabled = targetOrder.status == OrderStatus.SENT || targetOrder.status == OrderStatus.UNDER_REVIEW,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SecondaryButton(
                text = stringResource(Res.string.debug_sim_advance_expiry),
                onClick = {
                    scope.launch {
                        val expired = actions.advanceTimeAndRunExpiry(minutes = 35)
                        feedback = BannerTone.WARNING to "Expired ${expired.size} order(s)"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            TextAction(
                text = stringResource(Res.string.action_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(OliveSpacing.md))
        }
    }
}
