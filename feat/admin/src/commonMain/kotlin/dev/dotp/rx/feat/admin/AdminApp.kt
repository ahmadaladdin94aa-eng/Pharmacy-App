package dev.dotp.rx.feat.admin

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveNavHost
import dev.dotp.rx.core.design.rememberSavedNavigator
import dev.dotp.rx.core.model.OrderStatus
import kotlinx.coroutines.flow.flowOf

/**
 * Root composable for the Platform Admin application (`:feat:admin`).
 */
@Composable
fun AdminApp(
    container: AdminContainer,
    debugTools: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var isRestoringSession by remember(container) { mutableStateOf(true) }
    var restoredInitialRoute by remember(container) { mutableStateOf<AdminRoute>(AdminRoute.SignIn) }

    LaunchedEffect(container) {
        container.restoreSessionIfPresent()
        val restored = container.currentSession.value
        if (restored != null && !restored.isPlatformAdmin) {
            container.authRepository.signOut()
            restoredInitialRoute = AdminRoute.SignIn
        } else {
            restoredInitialRoute = if (restored?.isPlatformAdmin == true) AdminRoute.Dashboard else AdminRoute.SignIn
        }
        isRestoringSession = false
    }

    if (isRestoringSession) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            LoadingState()
        }
        return
    }

    val session by container.currentSession.collectAsStateWithLifecycle()
    val allOrdersFlow = remember(container, session?.userId, session?.isPlatformAdmin) {
        if (session?.isPlatformAdmin == true) {
            container.platformRepository.observeOrdersAcrossPharmacies()
        } else {
            flowOf(emptyList())
        }
    }
    val allOrders by allOrdersFlow.collectAsState(initial = emptyList())

    val pendingOrdersCount = allOrders.count {
        it.status == OrderStatus.SENT ||
            it.status == OrderStatus.UNDER_REVIEW ||
            it.status == OrderStatus.AWAITING_CUSTOMER
    }

    val navigator = rememberSavedNavigator(
        initialRoute = restoredInitialRoute,
        codec = AdminRouteCodec,
    )

    LaunchedEffect(session) {
        if (session?.isPlatformAdmin != true && navigator.currentRoute !is AdminRoute.SignIn) {
            navigator.replaceRoot(AdminRoute.SignIn)
        }
    }

    OliveNavHost(
        navigator = navigator,
        modifier = modifier.fillMaxSize(),
    ) { rawRoute ->
        when (val route = rawRoute as AdminRoute) {
            AdminRoute.SignIn -> {
                val vm: AdminSignInViewModel = viewModel(key = "admin_signin") {
                    AdminSignInViewModel(container)
                }
                AdminSignInScreen(
                    viewModel = vm,
                    debugTools = debugTools,
                    backendMode = container.backendMode,
                    googleWebClientId = container.googleWebClientId,
                    onSignedIn = { navigator.replaceRoot(AdminRoute.Dashboard) },
                )
            }

            AdminRoute.Dashboard -> {
                val vm: AdminDashboardViewModel = viewModel(key = "admin_dashboard_${session?.userId.orEmpty()}") {
                    AdminDashboardViewModel(container)
                }
                AdminDashboardScreen(
                    viewModel = vm,
                    onOpenRoute = { target ->
                        when (target) {
                            AdminRoute.Dashboard,
                            AdminRoute.Pharmacies,
                            AdminRoute.AllOrders,
                            AdminRoute.AuditLog,
                            AdminRoute.WhiteLabelHelper -> navigator.switchTopLevel(AdminRoute.Dashboard, target)
                            else -> navigator.goTo(target)
                        }
                    },
                    onSignedOut = { navigator.replaceRoot(AdminRoute.SignIn) },
                )
            }

            AdminRoute.Pharmacies -> {
                val vm: PharmaciesListViewModel = viewModel(key = "admin_pharmacies_${session?.userId.orEmpty()}") {
                    PharmaciesListViewModel(container)
                }
                PharmaciesListScreen(
                    viewModel = vm,
                    pendingOrdersCount = pendingOrdersCount,
                    onCreatePharmacy = { navigator.goTo(AdminRoute.CreatePharmacy) },
                    onOpenPharmacyDetail = { pharmId -> navigator.goTo(AdminRoute.PharmacyDetail(pharmId)) },
                    onNavigateTab = { target -> navigator.switchTopLevel(AdminRoute.Dashboard, target) },
                )
            }

            AdminRoute.CreatePharmacy -> {
                val vm: CreatePharmacyViewModel = viewModel(key = "admin_create_pharmacy") {
                    CreatePharmacyViewModel(container)
                }
                CreatePharmacyScreen(
                    viewModel = vm,
                    onBack = { navigator.back() },
                    onCreated = { pharmId ->
                        navigator.back()
                        navigator.goTo(AdminRoute.PharmacyDetail(pharmId))
                    },
                )
            }

            is AdminRoute.PharmacyDetail -> {
                val vm: PharmacyDetailViewModel = viewModel(key = "admin_pharmacy_detail_${route.pharmacyId}") {
                    PharmacyDetailViewModel(route.pharmacyId, container)
                }
                PharmacyDetailScreen(
                    viewModel = vm,
                    onBack = { navigator.back() },
                    onOpenSubscriptionEditor = {
                        navigator.goTo(AdminRoute.SubscriptionEditor(route.pharmacyId))
                    },
                )
            }

            is AdminRoute.SubscriptionEditor -> {
                val vm: SubscriptionEditorViewModel = viewModel(key = "admin_sub_${route.pharmacyId}") {
                    SubscriptionEditorViewModel(route.pharmacyId, container)
                }
                SubscriptionEditorScreen(
                    viewModel = vm,
                    onBack = { navigator.back() },
                )
            }

            AdminRoute.AllOrders -> {
                val vm: AllOrdersViewModel = viewModel(key = "admin_orders_${session?.userId.orEmpty()}") {
                    AllOrdersViewModel(container)
                }
                AllOrdersScreen(
                    viewModel = vm,
                    pendingOrdersCount = pendingOrdersCount,
                    onOpenOrderDetail = { pharmacyId, orderId ->
                        navigator.goTo(AdminRoute.OrderDetail(pharmacyId, orderId))
                    },
                    onNavigateTab = { target -> navigator.switchTopLevel(AdminRoute.Dashboard, target) },
                )
            }

            is AdminRoute.OrderDetail -> {
                val vm: AdminOrderDetailViewModel = viewModel(
                    key = "admin_order_${route.pharmacyId}_${route.orderId}",
                ) {
                    AdminOrderDetailViewModel(route.pharmacyId, route.orderId, container)
                }
                AdminOrderDetailScreen(
                    viewModel = vm,
                    onBack = { navigator.back() },
                )
            }

            AdminRoute.Customers -> {
                val vm: CrossCustomersViewModel = viewModel(key = "admin_customers_${session?.userId.orEmpty()}") {
                    CrossCustomersViewModel(container)
                }
                CrossCustomersScreen(
                    viewModel = vm,
                    onBack = { navigator.back() },
                )
            }

            AdminRoute.AuditLog -> {
                val vm: PlatformAuditViewModel = viewModel(key = "admin_audit_${session?.userId.orEmpty()}") {
                    PlatformAuditViewModel(container)
                }
                PlatformAuditScreen(
                    viewModel = vm,
                    pendingOrdersCount = pendingOrdersCount,
                    onNavigateTab = { target -> navigator.switchTopLevel(AdminRoute.Dashboard, target) },
                )
            }

            AdminRoute.WhiteLabelHelper -> {
                val vm: WhiteLabelHelperViewModel = viewModel(key = "admin_whitelabel") {
                    WhiteLabelHelperViewModel(container)
                }
                WhiteLabelHelperScreen(
                    viewModel = vm,
                    pendingOrdersCount = pendingOrdersCount,
                    onNavigateTab = { target -> navigator.switchTopLevel(AdminRoute.Dashboard, target) },
                )
            }
        }
    }
}
