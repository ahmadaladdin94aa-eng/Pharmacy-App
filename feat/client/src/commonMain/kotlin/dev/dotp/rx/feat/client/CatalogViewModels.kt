package dev.dotp.rx.feat.client

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.model.Customer
import dev.dotp.rx.core.model.Order
import dev.dotp.rx.core.model.OrderProjection
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class OrderSummaryItem(
    val order: Order,
    val projection: OrderProjection,
    val itemCount: Int,
)

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val pharmacy: Pharmacy? = null,
    val customer: Customer? = null,
    val activeOrders: List<OrderSummaryItem> = emptyList(),
    val recentOrders: List<OrderSummaryItem> = emptyList(),
    val cartCount: Int = 0,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val container: ClientContainer,
) : ViewModel() {

    private val ordersFlow: Flow<List<OrderSummaryItem>> = combine(
        container.activePharmacy,
        container.activeCustomer,
    ) { pharmacy, customer ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        pid to customer
    }.flatMapLatest { (pid, customer) ->
        if (pid == null || customer == null) {
            flowOf(emptyList())
        } else {
            container.orderRepository.observeOrdersForCustomer(pid, customer.id)
                .flatMapLatest { orders ->
                    if (orders.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        combine(
                            orders.sortedByDescending { it.createdAt }.map { order ->
                                combine(
                                    container.orderRepository.observeProjection(pid, order.id),
                                    container.orderRepository.observeOrderItems(pid, order.id),
                                ) { projection, items ->
                                    OrderSummaryItem(
                                        order = order,
                                        projection = projection,
                                        itemCount = items.sumOf { it.requestedQty },
                                    )
                                }
                            },
                        ) { summaries -> summaries.toList() }
                    }
                }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        container.activePharmacy,
        container.activeCustomer,
        ordersFlow,
        container.cartStore.state,
    ) { pharmacy, customer, orders, cart ->
        val active = orders.filter { summary ->
            val st = summary.projection.status ?: summary.order.status
            !st.isTerminal
        }
        val recent = orders.filter { summary ->
            val st = summary.projection.status ?: summary.order.status
            st.isTerminal
        }.take(5)
        HomeUiState(
            isLoading = false,
            pharmacy = pharmacy,
            customer = customer,
            activeOrders = active,
            recentOrders = recent,
            cartCount = cart.totalItemCount,
            errorMessage = null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(isLoading = true),
    )
}

@Immutable
data class SearchProductItem(
    val product: Product,
    val units: List<ProductUnit>,
    val selectedUnit: ProductUnit,
    val quantityInCart: Int,
)

@Immutable
data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = true,
    val results: List<SearchProductItem> = emptyList(),
    val cartCount: Int = 0,
    val errorMessage: String? = null,
)

sealed interface SearchEvent {
    data class AddedToCart(val nameAr: String, val nameEn: String) : SearchEvent
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(
    private val container: ClientContainer,
    initialQuery: String = "",
    debounceMillis: Long = 250L,
) : ViewModel() {

    private val _query = MutableStateFlow(initialQuery)
    private val _selectedUnitByProduct = MutableStateFlow<Map<String, String>>(emptyMap())

    private val _events = Channel<SearchEvent>(Channel.BUFFERED)
    val events: Flow<SearchEvent> = _events.receiveAsFlow()

    private val debouncedCatalogFlow: Flow<List<Pair<Product, List<ProductUnit>>>> = combine(
        _query.let { q -> if (debounceMillis > 0L) q.debounce(debounceMillis) else q },
        container.activePharmacy,
    ) { term, pharmacy ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        term to pid
    }.flatMapLatest { (term, pid) ->
        if (pid == null) {
            flowOf(emptyList())
        } else {
            container.catalogRepository.observeProducts(
                pharmacyId = pid,
                query = term.takeIf { it.isNotBlank() },
            ).flatMapLatest { products ->
                if (products.isEmpty()) {
                    flowOf(emptyList())
                } else {
                    combine(
                        products.filter { it.isActive }.map { product ->
                            container.catalogRepository
                                .observeProductUnits(pid, product.id)
                                .map { units -> product to units.filter { it.isSellable } }
                        },
                    ) { pairs -> pairs.toList() }
                }
            }
        }
    }

    val uiState: StateFlow<SearchUiState> = combine(
        _query,
        debouncedCatalogFlow,
        _selectedUnitByProduct,
        container.cartStore.state,
    ) { query, productUnits, selectedUnits, cart ->
        val items = productUnits.mapNotNull { (product, units) ->
            if (units.isEmpty()) return@mapNotNull null
            val chosenUnitId = selectedUnits[product.id]
            val selectedUnit = units.firstOrNull { it.id == chosenUnitId } ?: units.first()
            val qtyInCart = cart.items
                .firstOrNull { it.productUnitId == selectedUnit.id }
                ?.quantity ?: 0
            SearchProductItem(
                product = product,
                units = units,
                selectedUnit = selectedUnit,
                quantityInCart = qtyInCart,
            )
        }
        SearchUiState(
            query = query,
            isLoading = false,
            results = items,
            cartCount = cart.totalItemCount,
            errorMessage = null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SearchUiState(query = initialQuery, isLoading = true),
    )

    fun onQueryChanged(value: String) {
        _query.value = value
    }

    fun selectUnit(productId: String, unitId: String) {
        _selectedUnitByProduct.update { it + (productId to unitId) }
    }

    fun incrementCartItem(item: SearchProductItem) {
        container.cartStore.addItem(item.product, item.selectedUnit, delta = 1)
        if (item.quantityInCart == 0) {
            viewModelScope.launch {
                _events.send(SearchEvent.AddedToCart(item.product.nameAr, item.product.nameEn))
            }
        }
    }

    fun decrementCartItem(item: SearchProductItem) {
        val next = (item.quantityInCart - 1).coerceAtLeast(0)
        container.cartStore.updateQuantity(item.selectedUnit.id, next)
    }
}

@Immutable
data class ProductDetailsUiState(
    val isLoading: Boolean = true,
    val product: Product? = null,
    val units: List<ProductUnit> = emptyList(),
    val selectedUnit: ProductUnit? = null,
    val quantity: Int = 1,
    val quantityInCartForUnit: Int = 0,
    val notFound: Boolean = false,
)

sealed interface ProductDetailsEvent {
    data class AddedToCart(val nameAr: String, val nameEn: String) : ProductDetailsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProductDetailsViewModel(
    private val productId: String,
    private val container: ClientContainer,
) : ViewModel() {

    private val _selectedUnitId = MutableStateFlow<String?>(null)
    private val _quantity = MutableStateFlow(1)

    private val _events = Channel<ProductDetailsEvent>(Channel.BUFFERED)
    val events: Flow<ProductDetailsEvent> = _events.receiveAsFlow()

    private val productFlow = container.activePharmacy.flatMapLatest { pharmacy ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        if (pid == null) {
            flowOf(null)
        } else {
            container.catalogRepository.observeProducts(pid)
                .map { list -> list.firstOrNull { it.id == productId && it.deletedAt == null } }
        }
    }

    private val unitsFlow = container.activePharmacy.flatMapLatest { pharmacy ->
        val pid = pharmacy?.id?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }
        if (pid == null) {
            flowOf(emptyList())
        } else {
            container.catalogRepository.observeProductUnits(pid, productId)
                .map { units -> units.filter { it.isSellable && it.deletedAt == null } }
        }
    }

    val uiState: StateFlow<ProductDetailsUiState> = combine(
        productFlow,
        unitsFlow,
        _selectedUnitId,
        _quantity,
        container.cartStore.state,
    ) { product, units, selectedId, qty, cart ->
        val selected = units.firstOrNull { it.id == selectedId } ?: units.firstOrNull()
        val inCart = selected?.let { unit ->
            cart.items.firstOrNull { it.productUnitId == unit.id }?.quantity ?: 0
        } ?: 0
        ProductDetailsUiState(
            isLoading = false,
            product = product,
            units = units,
            selectedUnit = selected,
            quantity = qty,
            quantityInCartForUnit = inCart,
            notFound = product == null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProductDetailsUiState(isLoading = true),
    )

    fun selectUnit(unitId: String) {
        _selectedUnitId.value = unitId
    }

    fun incrementQuantity() {
        _quantity.update { it + 1 }
    }

    fun decrementQuantity() {
        _quantity.update { (it - 1).coerceAtLeast(1) }
    }

    fun addToCart() {
        val state = uiState.value
        val product = state.product ?: return
        val unit = state.selectedUnit ?: return
        container.cartStore.addItem(product, unit, delta = state.quantity)
        viewModelScope.launch {
            _events.send(ProductDetailsEvent.AddedToCart(product.nameAr, product.nameEn))
        }
    }
}
