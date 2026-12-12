package dev.dotp.rx.feat.client

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotp.rx.core.design.BannerTone
import dev.dotp.rx.core.design.EmptyState
import dev.dotp.rx.core.design.ErrorState
import dev.dotp.rx.core.design.InfoBanner
import dev.dotp.rx.core.design.LoadingState
import dev.dotp.rx.core.design.OliveIcons
import dev.dotp.rx.core.design.OliveShapeTokens
import dev.dotp.rx.core.design.OliveSpacing
import dev.dotp.rx.core.design.OliveTopBar
import dev.dotp.rx.core.design.OrderStatusChip
import dev.dotp.rx.core.design.PriceText
import dev.dotp.rx.core.design.PrimaryButton
import dev.dotp.rx.core.design.ProductCard
import dev.dotp.rx.core.design.ProductPlaceholderArt
import dev.dotp.rx.core.design.QuantityStepper
import dev.dotp.rx.core.design.SearchField
import dev.dotp.rx.core.design.SecondaryButton
import dev.dotp.rx.core.design.SectionHeader
import dev.dotp.rx.core.design.formatDigitsForLocale
import dev.dotp.rx.core.design.tabular
import dev.dotp.rx.feat.client.resources.Res
import dev.dotp.rx.feat.client.resources.badge_rx_required
import dev.dotp.rx.feat.client.resources.dock_cart
import dev.dotp.rx.feat.client.resources.home_active_orders_section
import dev.dotp.rx.feat.client.resources.home_greeting
import dev.dotp.rx.feat.client.resources.home_items_count
import dev.dotp.rx.feat.client.resources.home_no_orders_message
import dev.dotp.rx.feat.client.resources.home_no_orders_title
import dev.dotp.rx.feat.client.resources.home_pharmacy_label
import dev.dotp.rx.feat.client.resources.home_recent_orders_section
import dev.dotp.rx.feat.client.resources.home_search_cta
import dev.dotp.rx.feat.client.resources.home_upload_rx_button
import dev.dotp.rx.feat.client.resources.home_upload_rx_subtitle
import dev.dotp.rx.feat.client.resources.home_upload_rx_title
import dev.dotp.rx.feat.client.resources.home_view_all_orders
import dev.dotp.rx.feat.client.resources.pharmacy_closed_banner
import dev.dotp.rx.feat.client.resources.product_active_ingredient
import dev.dotp.rx.feat.client.resources.product_add_to_cart_cta
import dev.dotp.rx.feat.client.resources.product_barcode
import dev.dotp.rx.feat.client.resources.product_choose_unit
import dev.dotp.rx.feat.client.resources.product_details_title
import dev.dotp.rx.feat.client.resources.product_dosage_form
import dev.dotp.rx.feat.client.resources.product_manufacturer
import dev.dotp.rx.feat.client.resources.product_not_found
import dev.dotp.rx.feat.client.resources.product_rx_banner
import dev.dotp.rx.feat.client.resources.product_strength
import dev.dotp.rx.feat.client.resources.search_added_feedback
import dev.dotp.rx.feat.client.resources.search_ask_pharmacist_todo
import dev.dotp.rx.feat.client.resources.search_empty_message
import dev.dotp.rx.feat.client.resources.search_empty_title
import dev.dotp.rx.feat.client.resources.search_placeholder
import dev.dotp.rx.feat.client.resources.search_title
import org.jetbrains.compose.resources.stringResource

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_2._home/code.html
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSearch: () -> Unit,
    onUploadPrescription: () -> Unit,
    onOpenOrderTracking: (String) -> Unit,
    onOpenOrders: () -> Unit,
    onNavigateTab: (ClientRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isArabic = isArabicUiLocale()
    val language = LocalLocale.current.language

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        bottomBar = {
            ClientBottomDock(
                selectedKey = "home",
                activeOrdersCount = state.activeOrders.size,
                cartCount = state.cartCount,
                onNavigateTab = onNavigateTab,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = OliveSpacing.pageMargin,
                vertical = OliveSpacing.md,
            ),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.lg),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm)) {
                    val customerName = state.customer?.fullName.orEmpty()
                    if (customerName.isNotEmpty()) {
                        Text(
                            text = stringResource(Res.string.home_greeting, customerName),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    state.pharmacy?.let { pharmacy ->
                        if (!pharmacy.acceptingOrders) {
                            val closedMsg = if (isArabic) {
                                pharmacy.closedMessageAr ?: pharmacy.closedMessageEn ?: stringResource(Res.string.pharmacy_closed_banner)
                            } else {
                                pharmacy.closedMessageEn ?: pharmacy.closedMessageAr ?: stringResource(Res.string.pharmacy_closed_banner)
                            }
                            InfoBanner(
                                message = closedMsg,
                                tone = BannerTone.WARNING,
                            )
                        }

                        Surface(
                            shape = OliveShapeTokens.lg,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(OliveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                            ) {
                                Text(
                                    text = stringResource(Res.string.home_pharmacy_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (isArabic) pharmacy.nameAr else pharmacy.nameEn,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = pharmacy.addressLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSearch),
                ) {
                    SearchField(
                        value = "",
                        onValueChange = {},
                        placeholder = stringResource(Res.string.home_search_cta),
                        enabled = false,
                        readOnly = true,
                    )
                }
            }

            item {
                Surface(
                    shape = OliveShapeTokens.xl,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(OliveSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                    ) {
                        Text(
                            text = stringResource(Res.string.home_upload_rx_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(Res.string.home_upload_rx_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        PrimaryButton(
                            text = stringResource(Res.string.home_upload_rx_button),
                            onClick = onUploadPrescription,
                            leadingIcon = OliveIcons.Upload,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (state.activeOrders.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(Res.string.home_active_orders_section),
                        actionText = stringResource(Res.string.home_view_all_orders),
                        onActionClick = onOpenOrders,
                    )
                }
                items(state.activeOrders, key = { it.order.id }) { summary ->
                    HomeOrderCard(
                        summary = summary,
                        language = language,
                        onClick = { onOpenOrderTracking(summary.order.id) },
                    )
                }
            }

            if (state.recentOrders.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(Res.string.home_recent_orders_section),
                        actionText = stringResource(Res.string.home_view_all_orders),
                        onActionClick = onOpenOrders,
                    )
                }
                items(state.recentOrders, key = { it.order.id }) { summary ->
                    HomeOrderCard(
                        summary = summary,
                        language = language,
                        onClick = { onOpenOrderTracking(summary.order.id) },
                    )
                }
            }

            if (state.activeOrders.isEmpty() && state.recentOrders.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(Res.string.home_no_orders_title),
                        message = stringResource(Res.string.home_no_orders_message),
                        icon = OliveIcons.Orders,
                        actionLabel = stringResource(Res.string.home_search_cta),
                        onAction = onOpenSearch,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeOrderCard(
    summary: OrderSummaryItem,
    language: String,
    onClick: () -> Unit,
) {
    val status = summary.projection.status ?: summary.order.status
    val itemCountStr = formatDigitsForLocale(summary.itemCount, language)

    Surface(
        onClick = onClick,
        shape = OliveShapeTokens.lg,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OliveSpacing.touchMin),
    ) {
        Column(
            modifier = Modifier.padding(OliveSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = summary.order.displayReference(),
                    style = MaterialTheme.typography.titleLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OrderStatusChip(status = status)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.home_items_count, itemCountStr),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PriceText(
                    piastres = summary.order.totalPiastres,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_3._search_results/code.html
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onOpenProductDetails: (String) -> Unit,
    onOpenCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val isArabic = isArabicUiLocale()

    val addedTemplate = stringResource(Res.string.search_added_feedback, "%s")
    LaunchedEffect(viewModel, isArabic) {
        viewModel.events.collect { event ->
            when (event) {
                is SearchEvent.AddedToCart -> {
                    val name = if (isArabic) event.nameAr else event.nameEn
                    snackbarHostState.showSnackbar(addedTemplate.replace("%s", name))
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.search_title),
                onBack = onBack,
                actions = {
                    if (state.cartCount > 0) {
                        SecondaryButton(
                            text = formatDigitsForLocale(state.cartCount, LocalLocale.current.language),
                            onClick = onOpenCart,
                            leadingIcon = OliveIcons.Cart,
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            SearchField(
                value = state.query,
                onValueChange = viewModel::onQueryChanged,
                placeholder = stringResource(Res.string.search_placeholder),
                modifier = Modifier.padding(
                    horizontal = OliveSpacing.pageMargin,
                    vertical = OliveSpacing.sm,
                ),
            )

            when {
                state.isLoading -> LoadingState()
                state.results.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                    ) {
                        EmptyState(
                            title = stringResource(Res.string.search_empty_title),
                            message = stringResource(Res.string.search_empty_message),
                            icon = OliveIcons.Search,
                            actionLabel = stringResource(Res.string.search_ask_pharmacist_todo),
                            onAction = {},
                            actionEnabled = false,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = OliveSpacing.pageMargin,
                            vertical = OliveSpacing.sm,
                        ),
                        verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                    ) {
                        items(state.results, key = { it.product.id }) { item ->
                            Column(verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs)) {
                                if (item.units.size > 1) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                                    ) {
                                        item.units.forEach { unit ->
                                            FilterChip(
                                                selected = unit.id == item.selectedUnit.id,
                                                onClick = { viewModel.selectUnit(item.product.id, unit.id) },
                                                shape = OliveShapeTokens.full,
                                                label = {
                                                    Text(
                                                        text = saleUnitLabel(unit.unitType),
                                                        style = MaterialTheme.typography.labelSmall,
                                                    )
                                                },
                                                modifier = Modifier.heightIn(min = OliveSpacing.touchMin),
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                ),
                                            )
                                        }
                                    }
                                }

                                ProductCard(
                                    nameAr = item.product.nameAr,
                                    nameEn = item.product.nameEn,
                                    strength = item.product.strength,
                                    dosageForm = item.product.dosageForm,
                                    pricePiastres = item.selectedUnit.pricePiastres,
                                    unitLabel = unitWithPackLabel(
                                        item.selectedUnit.unitType,
                                        item.selectedUnit.unitsPerPack,
                                    ),
                                    requiresPrescription = item.product.requiresPrescription,
                                    quantityInCart = item.quantityInCart,
                                    onAddToCart = { viewModel.incrementCartItem(item) },
                                    onDecrementCart = { viewModel.decrementCartItem(item) },
                                    onClick = { onOpenProductDetails(item.product.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Source design: docs/design/stitch_neighborhood_pharmacy_android_app/olive_3._search_results/code.html
@Composable
fun ProductDetailsScreen(
    viewModel: ProductDetailsViewModel,
    onBack: () -> Unit,
    onOpenCart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val isArabic = isArabicUiLocale()

    val addedTemplate = stringResource(Res.string.search_added_feedback, "%s")
    LaunchedEffect(viewModel, isArabic) {
        viewModel.events.collect { event ->
            when (event) {
                is ProductDetailsEvent.AddedToCart -> {
                    val name = if (isArabic) event.nameAr else event.nameEn
                    snackbarHostState.showSnackbar(addedTemplate.replace("%s", name))
                }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        topBar = {
            OliveTopBar(
                title = stringResource(Res.string.product_details_title),
                onBack = onBack,
                actions = {
                    SecondaryButton(
                        text = stringResource(Res.string.dock_cart),
                        onClick = onOpenCart,
                        leadingIcon = OliveIcons.Cart,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        when {
            state.isLoading -> LoadingState(modifier = Modifier.padding(innerPadding))
            state.notFound || state.product == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(OliveSpacing.pageMargin),
                ) {
                    ErrorState(
                        message = stringResource(Res.string.product_not_found),
                        onRetry = onBack,
                    )
                }
            }
            else -> {
                val product = state.product!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = OliveSpacing.pageMargin, vertical = OliveSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(OliveSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProductPlaceholderArt(
                            requiresPrescription = product.requiresPrescription,
                            size = OliveSpacing.touchLarge,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.xs),
                        ) {
                            Text(
                                text = if (isArabic) product.nameAr else product.nameEn,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (isArabic) product.nameEn else product.nameAr,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (product.requiresPrescription) {
                        InfoBanner(
                            title = stringResource(Res.string.badge_rx_required),
                            message = stringResource(Res.string.product_rx_banner),
                            tone = BannerTone.WARNING,
                        )
                    }

                    Surface(
                        shape = OliveShapeTokens.lg,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(OliveSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(OliveSpacing.sm),
                        ) {
                            DetailRow(stringResource(Res.string.product_active_ingredient), product.activeIngredient)
                            DetailRow(stringResource(Res.string.product_strength), product.strength)
                            DetailRow(stringResource(Res.string.product_dosage_form), product.dosageForm)
                            DetailRow(stringResource(Res.string.product_manufacturer), product.manufacturer)
                            DetailRow(stringResource(Res.string.product_barcode), product.barcode)
                        }
                    }

                    Text(
                        text = stringResource(Res.string.product_choose_unit),
                        style = MaterialTheme.typography.titleLarge,
                    )

                    state.units.forEach { unit ->
                        val selected = unit.id == state.selectedUnit?.id
                        Surface(
                            onClick = { viewModel.selectUnit(unit.id) },
                            shape = OliveShapeTokens.md,
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = OliveSpacing.touchMin),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(OliveSpacing.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = unitWithPackLabel(unit.unitType, unit.unitsPerPack),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                PriceText(
                                    piastres = unit.pricePiastres,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuantityStepper(
                            quantity = state.quantity,
                            onDecrement = viewModel::decrementQuantity,
                            onIncrement = viewModel::incrementQuantity,
                            minQuantity = 1,
                        )
                        state.selectedUnit?.let { selectedUnit ->
                            PriceText(
                                piastres = selectedUnit.pricePiastres * state.quantity,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(OliveSpacing.xs))

                    PrimaryButton(
                        text = stringResource(Res.string.product_add_to_cart_cta),
                        onClick = viewModel::addToCart,
                        enabled = state.selectedUnit != null,
                        leadingIcon = OliveIcons.Cart,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String?,
) {
    if (value.isNullOrBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f),
        )
    }
}
