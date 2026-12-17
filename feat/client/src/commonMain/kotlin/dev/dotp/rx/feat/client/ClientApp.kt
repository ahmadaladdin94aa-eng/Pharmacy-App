package dev.dotp.rx.feat.client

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
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.design.ErrorState
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveNavHost
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.localizedAppError
import dev.dotp.rx.core.design.rememberSavedNavigator
import dev.dotp.rx.core.model.ConsentType
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.debug_simulator_fab
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

sealed interface RestoredRouteResult {
    data class Ready(val route: ClientRoute) : RestoredRouteResult
    data class Failed(val error: AppError) : RestoredRouteResult
}

/**
 * Resolves the initial route when restoring an existing session.
 *
 * Queries the customer directly via [ClientContainer.loadCustomerForSession] so stale/empty flow
 * emissions never send an existing customer to Onboarding, and network/query errors surface as
 * [RestoredRouteResult.Failed].
 */
suspend fun resolveRestoredClientRouteResult(container: ClientContainer): RestoredRouteResult {
    container.restoreSessionIfPresent()
    val restoredSession = container.currentSession.value ?: container.authRepository.session.first()
    if (restoredSession == null) {
        return RestoredRouteResult.Ready(ClientRoute.SignIn)
    }

    val restoredCustomer = when (val customerOutcome = container.loadCustomerForSession()) {
        is Outcome.Failure -> return RestoredRouteResult.Failed(customerOutcome.error)
        is Outcome.Success -> customerOutcome.value
    }
    if (restoredCustomer != null) {
        container.setActiveCustomer(restoredCustomer)
    }
    if (restoredCustomer == null || restoredCustomer.phone.isBlank()) {
        return RestoredRouteResult.Ready(ClientRoute.Onboarding)
    }

    val pid = container.pharmacyId
    if (pid.isBlank()) {
        return RestoredRouteResult.Ready(ClientRoute.Consent)
    }
    val grantedTypes = container.consentRepository
        .observeConsentsForCustomer(pid, restoredCustomer.id)
        .first()
        .filter { it.deletedAt == null }
        .groupBy { it.consentType }
        .mapNotNull { (type, records) ->
            val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
            if (latest != null && latest.granted && latest.revokedAt == null) type else null
        }
        .toSet()
    val target = if (ConsentType.entries.all { it in grantedTypes }) ClientRoute.Home else ClientRoute.Consent
    return RestoredRouteResult.Ready(target)
}

/**
 * Root composable for the client application flow.
 *
 * Manages typed route navigation, scoped ViewModels backed by [ClientContainer], and an optional
 * debug-only pharmacist simulator overlay controlled by [debugTools].
 */
@Composable
fun ClientApp(
    container: ClientContainer,
    debugTools: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var isRestoringSession by remember(container) { mutableStateOf(true) }
    var restoredInitialRoute by remember(container) { mutableStateOf<ClientRoute>(ClientRoute.SignIn) }
    var restoreError by remember(container) { mutableStateOf<AppError?>(null) }
    var restoreAttempt by remember(container) { mutableStateOf(0) }

    LaunchedEffect(container, restoreAttempt) {
        isRestoringSession = true
        restoreError = null
        when (val result = resolveRestoredClientRouteResult(container)) {
            is RestoredRouteResult.Ready -> restoredInitialRoute = result.route
            is RestoredRouteResult.Failed -> restoreError = result.error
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

    val currentRestoreError = restoreError
    if (currentRestoreError != null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(OliveSpacing.pageMargin),
            contentAlignment = Alignment.Center,
        ) {
            ErrorState(
                message = localizedAppError(currentRestoreError),
                onRetry = { restoreAttempt++ },
            )
        }
        return
    }

    val session by container.currentSession.collectAsStateWithLifecycle()
    val pharmacy by container.activePharmacy.collectAsStateWithLifecycle()
    val customer by container.activeCustomer.collectAsStateWithLifecycle()
    val cartState by container.cartStore.state.collectAsStateWithLifecycle()

    val resolvedPharmacyId = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
    val customerOrdersFlow = remember(container, resolvedPharmacyId, customer?.id) {
        val cid = customer?.id
        if (cid == null || resolvedPharmacyId == null) {
            flowOf(emptyList())
        } else {
            container.orderRepository.observeOrdersForCustomer(resolvedPharmacyId, cid)
        }
    }
    val customerOrders by customerOrdersFlow.collectAsState(initial = emptyList())
    val activeOrdersCount = customerOrders.count { !it.status.isTerminal }

    val navigator = rememberSavedNavigator(
        initialRoute = restoredInitialRoute,
        codec = ClientRouteCodec,
    )

    // Keep route state aligned if session signs out unexpectedly or customer profile exists.
    LaunchedEffect(session, customer) {
        val currentSession = session
        val currentCustomer = customer
        if (currentSession == null) {
            if (navigator.currentRoute !is ClientRoute.SignIn) {
                navigator.replaceRoot(ClientRoute.SignIn)
            }
        } else if (currentCustomer != null && currentCustomer.phone.isNotBlank()) {
            if (navigator.currentRoute is ClientRoute.Onboarding) {
                val pid = container.pharmacyId
                val hasAllConsents = if (pid.isNotBlank()) {
                    val grantedTypes = container.consentRepository
                        .observeConsentsForCustomer(pid, currentCustomer.id)
                        .first()
                        .filter { it.deletedAt == null }
                        .groupBy { it.consentType }
                        .mapNotNull { (type, records) ->
                            val latest = records.maxWithOrNull(compareBy({ it.grantedAt }, { it.createdAt }, { it.id }))
                            if (latest != null && latest.granted && latest.revokedAt == null) type else null
                        }
                        .toSet()
                    ConsentType.entries.all { it in grantedTypes }
                } else {
                    false
                }
                navigator.replaceRoot(if (hasAllConsents) ClientRoute.Home else ClientRoute.Consent)
            }
        }
    }

    var showSimulator by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        OliveNavHost(
            navigator = navigator,
            modifier = Modifier.fillMaxSize(),
        ) { rawRoute ->
            when (val route = rawRoute as ClientRoute) {
                ClientRoute.SignIn -> {
                    val vm: SignInViewModel = viewModel(key = "signin") {
                        SignInViewModel(container)
                    }
                    SignInScreen(
                        viewModel = vm,
                        debugTools = debugTools,
                        backendMode = container.backendMode,
                        googleWebClientId = container.googleWebClientId,
                        onNavigateToOnboarding = { navigator.replaceRoot(ClientRoute.Onboarding) },
                        onNavigateToConsent = { navigator.replaceRoot(ClientRoute.Consent) },
                        onNavigateToHome = { navigator.replaceRoot(ClientRoute.Home) },
                    )
                }

                ClientRoute.Onboarding -> {
                    val vm: CustomerOnboardingViewModel = viewModel(key = "onboarding_${session?.userId.orEmpty()}") {
                        CustomerOnboardingViewModel(container)
                    }
                    CustomerOnboardingScreen(
                        viewModel = vm,
                        onNavigateToConsent = { navigator.replaceRoot(ClientRoute.Consent) },
                        onNavigateToHome = { navigator.replaceRoot(ClientRoute.Home) },
                        onSignedOut = { navigator.replaceRoot(ClientRoute.SignIn) },
                    )
                }

                ClientRoute.Consent -> {
                    val vm: ConsentViewModel = viewModel(key = "consent") {
                        ConsentViewModel(container)
                    }
                    ConsentScreen(
                        viewModel = vm,
                        onCompleted = { navigator.replaceRoot(ClientRoute.Home) },
                    )
                }

                ClientRoute.Home -> {
                    val vm: HomeViewModel = viewModel(key = "home_${customer?.id.orEmpty()}") {
                        HomeViewModel(container)
                    }
                    HomeScreen(
                        viewModel = vm,
                        onOpenSearch = { navigator.goTo(ClientRoute.Search()) },
                        onUploadPrescription = { navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Cart(focusRxUpload = true)) },
                        onOpenOrderTracking = { orderId -> navigator.goTo(ClientRoute.OrderTracking(orderId)) },
                        onOpenOrders = { navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Orders) },
                        onNavigateTab = { target -> navigator.switchTopLevel(ClientRoute.Home, target) },
                    )
                }

                is ClientRoute.Search -> {
                    val vm: SearchViewModel = viewModel(key = "search_${route.initialQuery}") {
                        SearchViewModel(container, initialQuery = route.initialQuery)
                    }
                    SearchScreen(
                        viewModel = vm,
                        onBack = { navigator.back() },
                        onOpenProductDetails = { productId -> navigator.goTo(ClientRoute.ProductDetails(productId)) },
                        onOpenCart = { navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Cart()) },
                    )
                }

                is ClientRoute.ProductDetails -> {
                    val vm: ProductDetailsViewModel = viewModel(key = "product_${route.productId}") {
                        ProductDetailsViewModel(route.productId, container)
                    }
                    ProductDetailsScreen(
                        viewModel = vm,
                        onBack = { navigator.back() },
                        onOpenCart = { navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Cart()) },
                    )
                }

                is ClientRoute.Cart -> {
                    val vm: CartViewModel = viewModel(key = "cart_${customer?.id.orEmpty()}") {
                        CartViewModel(container)
                    }
                    CartScreen(
                        viewModel = vm,
                        focusRxUpload = route.focusRxUpload,
                        activeOrdersCount = activeOrdersCount,
                        onOpenSearch = { navigator.goTo(ClientRoute.Search()) },
                        onManageAddresses = { navigator.goTo(ClientRoute.Addresses) },
                        onOpenAccount = { navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Account) },
                        onOrderSubmitted = { orderId ->
                            navigator.switchTopLevel(ClientRoute.Home, ClientRoute.Orders)
                            navigator.goTo(ClientRoute.OrderTracking(orderId))
                        },
                        onNavigateTab = { target -> navigator.switchTopLevel(ClientRoute.Home, target) },
                    )
                }

                ClientRoute.Orders -> {
                    val vm: OrdersViewModel = viewModel(key = "orders_${customer?.id.orEmpty()}") {
                        OrdersViewModel(container)
                    }
                    OrdersScreen(
                        viewModel = vm,
                        cartCount = cartState.totalItemCount,
                        onOpenOrderTracking = { orderId -> navigator.goTo(ClientRoute.OrderTracking(orderId)) },
                        onOpenSearch = { navigator.goTo(ClientRoute.Search()) },
                        onNavigateTab = { target -> navigator.switchTopLevel(ClientRoute.Home, target) },
                    )
                }

                is ClientRoute.OrderTracking -> {
                    val vm: OrderTrackingViewModel = viewModel(key = "tracking_${route.orderId}") {
                        OrderTrackingViewModel(route.orderId, container)
                    }
                    OrderTrackingScreen(
                        viewModel = vm,
                        onBack = { navigator.back() },
                    )
                }

                ClientRoute.Account -> {
                    val vm: AccountViewModel = viewModel(key = "account_${customer?.id.orEmpty()}") {
                        AccountViewModel(container)
                    }
                    AccountScreen(
                        viewModel = vm,
                        activeOrdersCount = activeOrdersCount,
                        cartCount = cartState.totalItemCount,
                        onManageAddresses = { navigator.goTo(ClientRoute.Addresses) },
                        onSignedOut = { navigator.replaceRoot(ClientRoute.SignIn) },
                        onNavigateTab = { target -> navigator.switchTopLevel(ClientRoute.Home, target) },
                    )
                }

                ClientRoute.Addresses -> {
                    val vm: AddressesViewModel = viewModel(key = "addresses_${customer?.id.orEmpty()}") {
                        AddressesViewModel(container)
                    }
                    AddressesScreen(
                        viewModel = vm,
                        onBack = { navigator.back() },
                    )
                }
            }
        }

        val simActions = container.debugSimulatorActions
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
                    text = stringResource(Res.string.debug_simulator_fab),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = OliveSpacing.sm),
                )
            }

            if (showSimulator) {
                val activeRoute = navigator.currentRoute
                val inspectedOrder = if (activeRoute is ClientRoute.OrderTracking) {
                    customerOrders.firstOrNull { it.id == activeRoute.orderId }
                } else {
                    null
                } ?: customerOrders
                    .sortedByDescending { it.createdAt }
                    .firstOrNull { !it.status.isTerminal }
                    ?: customerOrders.maxByOrNull { it.createdAt }

                PharmacySimulatorSheet(
                    targetOrder = inspectedOrder,
                    actions = simActions,
                    onDismiss = { showSimulator = false },
                )
            }
        }
    }
}
