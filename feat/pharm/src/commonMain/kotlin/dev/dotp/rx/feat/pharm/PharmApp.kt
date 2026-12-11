package dev.dotp.rx.feat.pharm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.dotp.rx.core.data.OrderInboxSupport
import dev.dotp.rx.core.design.OliveNavHost
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.rememberSavedNavigator
import dev.dotp.rx.core.model.OrderStatus
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.feat.pharm.resources.Res
import dev.dotp.rx.feat.pharm.resources.debug_sim_fab
import org.jetbrains.compose.resources.stringResource

/**
 * Root composable for the Pharmacy application (`:feat:pharm`).
 *
 * Manages role-aware navigation, live badge counts, foreground incoming-order alert overlay,
 * and optional [debugTools] customer/clock simulator.
 */
@Composable
fun PharmApp(
    container: PharmContainer,
    debugTools: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val session by container.currentSession.collectAsStateWithLifecycle()
    val courierIds by container.activeCourierIds.collectAsStateWithLifecycle()
    val allOrders by container.orderRepository
        .observeOrdersForPharmacy(container.pharmacyId)
        .collectAsState(initial = emptyList())

    val role = session?.role
    val visibleOrders = remember(allOrders, role, courierIds) {
        OrderInboxSupport.filterForRole(
            orders = allOrders,
            actorRole = role,
            actorCourierIds = courierIds,
        )
    }
    val newOrdersCount = visibleOrders.count { it.status == OrderStatus.SENT }
    val dispatchCount = visibleOrders.count { it.status == OrderStatus.PREPARING }
    val deliveryCount = visibleOrders.count { it.status == OrderStatus.OUT_FOR_DELIVERY }

    val initialRoute = if (session == null || role == null) PharmRoute.SignIn else PharmRoute.Inbox
    val navigator = rememberSavedNavigator(
        initialRoute = initialRoute,
        codec = PharmRouteCodec,
    )

    val alertViewModel: NewOrderAlertViewModel = viewModel(key = "pharm_alert_${session?.userId.orEmpty()}") {
        NewOrderAlertViewModel(container)
    }
    val alertState by alertViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(alertViewModel) {
        alertViewModel.events.collect { event ->
            when (event) {
                is NewOrderAlertEvent.OpenReview -> navigator.goTo(PharmRoute.OrderReview(event.orderId))
            }
        }
    }

    LaunchedEffect(session) {
        val currentSession = session
        if (currentSession == null || currentSession.role == null) {
            if (navigator.currentRoute !is PharmRoute.SignIn) {
                navigator.replaceRoot(PharmRoute.SignIn)
            }
        } else if (currentSession.role == StaffRole.COURIER &&
            (navigator.currentRoute is PharmRoute.Dispatch ||
                navigator.currentRoute is PharmRoute.Products ||
                navigator.currentRoute is PharmRoute.OrderReview)
        ) {
            navigator.replaceRoot(PharmRoute.Inbox)
        }
    }

    var showSimulator by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        OliveNavHost(
            navigator = navigator,
            modifier = Modifier.fillMaxSize(),
        ) { rawRoute ->
            when (val route = rawRoute as PharmRoute) {
                PharmRoute.SignIn -> {
                    val vm: PharmSignInViewModel = viewModel(key = "pharm_signin") {
                        PharmSignInViewModel(container)
                    }
                    PharmSignInScreen(
                        viewModel = vm,
                        debugTools = debugTools,
                        onSignedIn = { navigator.replaceRoot(PharmRoute.Inbox) },
                    )
                }

                PharmRoute.Inbox -> {
                    val vm: OrdersInboxViewModel = viewModel(key = "pharm_inbox_${session?.userId.orEmpty()}") {
                        OrdersInboxViewModel(container)
                    }
                    OrdersInboxScreen(
                        viewModel = vm,
                        newOrdersCount = newOrdersCount,
                        dispatchCount = dispatchCount,
                        deliveryCount = deliveryCount,
                        onOpenOrder = { row ->
                            val target = when (row.order.status) {
                                OrderStatus.PREPARING -> PharmRoute.Dispatch(row.order.id)
                                OrderStatus.OUT_FOR_DELIVERY -> PharmRoute.DeliveryPayment(row.order.id)
                                else -> PharmRoute.OrderReview(row.order.id)
                            }
                            navigator.goTo(target)
                        },
                        onNavigateTab = { target -> navigator.switchTopLevel(PharmRoute.Inbox, target) },
                    )
                }

                is PharmRoute.OrderReview -> {
                    val vm: OrderReviewViewModel = viewModel(key = "pharm_review_${route.orderId}") {
                        OrderReviewViewModel(route.orderId, container)
                    }
                    OrderReviewScreen(
                        viewModel = vm,
                        onBack = { navigator.back() },
                        onQuoteSent = { navigator.switchTopLevel(PharmRoute.Inbox, PharmRoute.Inbox) },
                        onOrderRejected = { navigator.switchTopLevel(PharmRoute.Inbox, PharmRoute.Inbox) },
                    )
                }

                is PharmRoute.Dispatch -> {
                    val vm: DispatchViewModel = viewModel(key = "pharm_dispatch_${route.orderId.orEmpty()}") {
                        DispatchViewModel(route.orderId, container)
                    }
                    DispatchScreen(
                        viewModel = vm,
                        newOrdersCount = newOrdersCount,
                        dispatchCount = dispatchCount,
                        deliveryCount = deliveryCount,
                        role = role,
                        onBack = if (navigator.canGoBack) {
                            { navigator.back() }
                        } else {
                            null
                        },
                        onDispatched = { orderId ->
                            navigator.switchTopLevel(PharmRoute.Inbox, PharmRoute.DeliveryPayment(orderId))
                        },
                        onNavigateTab = { target -> navigator.switchTopLevel(PharmRoute.Inbox, target) },
                    )
                }

                is PharmRoute.DeliveryPayment -> {
                    val vm: DeliveryPaymentViewModel = viewModel(
                        key = "pharm_delivery_${session?.userId.orEmpty()}_${route.orderId.orEmpty()}",
                    ) {
                        DeliveryPaymentViewModel(route.orderId, container)
                    }
                    DeliveryPaymentScreen(
                        viewModel = vm,
                        newOrdersCount = newOrdersCount,
                        dispatchCount = dispatchCount,
                        deliveryCount = deliveryCount,
                        onBack = if (navigator.canGoBack) {
                            { navigator.back() }
                        } else {
                            null
                        },
                        onMarkedDelivered = {
                            navigator.switchTopLevel(PharmRoute.Inbox, PharmRoute.Inbox)
                        },
                        onNavigateTab = { target -> navigator.switchTopLevel(PharmRoute.Inbox, target) },
                    )
                }

                PharmRoute.Products -> {
                    val vm: ProductsViewModel = viewModel(key = "pharm_products_${session?.userId.orEmpty()}") {
                        ProductsViewModel(container)
                    }
                    ProductsScreen(
                        viewModel = vm,
                        newOrdersCount = newOrdersCount,
                        dispatchCount = dispatchCount,
                        deliveryCount = deliveryCount,
                        role = role,
                        onNavigateTab = { target -> navigator.switchTopLevel(PharmRoute.Inbox, target) },
                    )
                }

                PharmRoute.Account -> {
                    val vm: PharmAccountViewModel = viewModel(key = "pharm_account_${session?.userId.orEmpty()}") {
                        PharmAccountViewModel(container)
                    }
                    PharmAccountScreen(
                        viewModel = vm,
                        newOrdersCount = newOrdersCount,
                        dispatchCount = dispatchCount,
                        deliveryCount = deliveryCount,
                        onSignedOut = { navigator.replaceRoot(PharmRoute.SignIn) },
                        onNavigateTab = { target -> navigator.switchTopLevel(PharmRoute.Inbox, target) },
                    )
                }
            }
        }

        if (alertState.activeAlert != null && session != null && role != StaffRole.COURIER) {
            NewOrderAlertOverlay(
                state = alertState,
                onAccept = alertViewModel::acceptOrder,
                onReject = alertViewModel::rejectOrder,
                onLater = alertViewModel::dismissForLater,
                onToggleMute = alertViewModel::toggleMute,
            )
        }

        val simActions = container.customerSimulatorActions
        if (debugTools && simActions != null && session != null) {
            FloatingActionButton(
                onClick = { showSimulator = true },
                shape = OliveShapeTokens.full,
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = OliveSpacing.xl, end = OliveSpacing.pageMargin),
            ) {
                Text(
                    text = stringResource(Res.string.debug_sim_fab),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = OliveSpacing.sm),
                )
            }

            if (showSimulator) {
                CustomerSimulatorSheet(
                    actions = simActions,
                    allOrders = allOrders,
                    onDismiss = { showSimulator = false },
                )
            }
        }
    }
}
