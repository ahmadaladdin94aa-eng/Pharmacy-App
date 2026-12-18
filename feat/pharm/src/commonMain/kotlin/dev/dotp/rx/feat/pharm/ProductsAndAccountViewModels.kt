package dev.dotp.rx.feat.pharm

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.dotp.rx.core.common.AppError
import dev.dotp.rx.core.common.Fmt
import dev.dotp.rx.core.common.FontPreference
import dev.dotp.rx.core.common.Outcome
import dev.dotp.rx.core.common.ThemeModePreference
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.data.CsvApplySummary
import dev.dotp.rx.core.data.CsvParseResult
import dev.dotp.rx.core.data.ProductCsvImporter
import dev.dotp.rx.core.data.ProductCsvParser
import dev.dotp.rx.core.model.Permission
import dev.dotp.rx.core.model.Permissions
import dev.dotp.rx.core.model.Pharmacy
import dev.dotp.rx.core.model.Product
import dev.dotp.rx.core.model.ProductUnit
import dev.dotp.rx.core.model.SaleUnitType
import dev.dotp.rx.core.model.StaffRole
import dev.dotp.rx.core.model.StaffUser
import dev.dotp.rx.core.model.Subscription
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class ProductWithUnitsItem(
    val product: Product,
    val units: List<ProductUnit>,
)

@Immutable
data class ProductUnitDraft(
    val existingId: String? = null,
    val unitType: SaleUnitType = SaleUnitType.BOX,
    val unitsPerPackInput: String = "1",
    val priceEgpInput: String = "0.00",
    val isSellable: Boolean = true,
)

@Immutable
data class ProductEditorDraft(
    val editingProductId: String? = null,
    val nameAr: String = "",
    val nameEn: String = "",
    val barcode: String = "",
    val strength: String = "",
    val dosageForm: String = "",
    val manufacturer: String = "",
    val activeIngredient: String = "",
    val requiresPrescription: Boolean = false,
    val isActive: Boolean = true,
    val units: List<ProductUnitDraft> = listOf(ProductUnitDraft()),
    val showValidationError: Boolean = false,
)

@Immutable
data class CsvImportUiState(
    val isOpen: Boolean = false,
    val rawCsv: String = "",
    val pickedFileName: String? = null,
    val parseResult: CsvParseResult? = null,
    val isApplying: Boolean = false,
    val applySummary: CsvApplySummary? = null,
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@Immutable
data class ProductsUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val items: List<ProductWithUnitsItem> = emptyList(),
    val canEditCatalog: Boolean = false,
    val editor: ProductEditorDraft? = null,
    val csvImport: CsvImportUiState = CsvImportUiState(),
    val isSaving: Boolean = false,
    val appError: AppError? = null,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProductsViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _editor = MutableStateFlow<ProductEditorDraft?>(null)
    private val _csvImport = MutableStateFlow(CsvImportUiState())
    private val _isSaving = MutableStateFlow(false)
    private val _appError = MutableStateFlow<AppError?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private fun resolvedPharmacyId(): String =
        container.currentSession.value?.pharmacyId?.ifBlank { null } ?: container.pharmacyId

    private val catalogFlow: Flow<List<ProductWithUnitsItem>> = combine(
        container.currentSession,
        _searchQuery,
    ) { session, query -> session to query }
        .flatMapLatest { (session, query) ->
            val pid = session?.pharmacyId?.ifBlank { null } ?: container.pharmacyId.ifBlank { null }.orEmpty()
            val role = session?.role
            if (pid.isBlank() || role == null || role == StaffRole.COURIER) {
                flowOf(emptyList())
            } else {
                container.catalogRepository
                    .observeProducts(pid, query.ifBlank { null })
                    .flatMapLatest { products ->
                        if (products.isEmpty()) {
                            flowOf(emptyList())
                        } else {
                            combine(
                                products.sortedBy { it.nameEn }.map { product ->
                                    container.catalogRepository
                                        .observeProductUnits(pid, product.id)
                                        .map { units ->
                                            ProductWithUnitsItem(
                                                product = product,
                                                units = units.sortedBy { it.unitType.ordinal },
                                            )
                                        }
                                },
                            ) { it.toList() }
                        }
                    }
            }
        }

    val uiState: StateFlow<ProductsUiState> = combine(
        combine(
            catalogFlow,
            _searchQuery,
            container.currentSession,
        ) { items, query, session ->
            Triple(items, query, session)
        },
        _editor,
        _csvImport,
        _isSaving,
        combine(_appError, _errorMessage) { appErr, errMsg -> appErr to errMsg },
    ) { (items, query, session), editor, csvState, saving, (appErr, errorMsg) ->
        val role = session?.role
        val canEdit = role != null && Permissions.allows(role, Permission.EDIT_PRODUCTS)
        ProductsUiState(
            isLoading = false,
            searchQuery = query,
            items = items,
            canEditCatalog = canEdit,
            editor = editor,
            csvImport = csvState,
            isSaving = saving,
            appError = appErr,
            errorMessage = errorMsg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProductsUiState(isLoading = true),
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun startAddProduct() {
        if (!uiState.value.canEditCatalog) return
        _appError.value = null
        _errorMessage.value = null
        _editor.value = ProductEditorDraft(
            units = listOf(
                ProductUnitDraft(
                    unitType = SaleUnitType.BOX,
                    unitsPerPackInput = "10",
                    priceEgpInput = "25.00",
                    isSellable = true,
                ),
            ),
        )
    }

    fun startEditProduct(item: ProductWithUnitsItem) {
        if (!uiState.value.canEditCatalog) return
        _appError.value = null
        _errorMessage.value = null
        val p = item.product
        _editor.value = ProductEditorDraft(
            editingProductId = p.id,
            nameAr = p.nameAr,
            nameEn = p.nameEn,
            barcode = p.barcode.orEmpty(),
            strength = p.strength.orEmpty(),
            dosageForm = p.dosageForm.orEmpty(),
            manufacturer = p.manufacturer.orEmpty(),
            activeIngredient = p.activeIngredient.orEmpty(),
            requiresPrescription = p.requiresPrescription,
            isActive = p.isActive,
            units = if (item.units.isNotEmpty()) {
                item.units.map { u ->
                    ProductUnitDraft(
                        existingId = u.id,
                        unitType = u.unitType,
                        unitsPerPackInput = u.unitsPerPack.toString(),
                        priceEgpInput = piastresToEditableEgp(u.pricePiastres),
                        isSellable = u.isSellable,
                    )
                }
            } else {
                listOf(ProductUnitDraft())
            },
        )
    }

    fun dismissEditor() {
        _editor.value = null
    }

    fun updateEditor(transform: (ProductEditorDraft) -> ProductEditorDraft) {
        _editor.update { current ->
            current?.let(transform)?.copy(showValidationError = false)
        }
    }

    fun addUnitDraft() {
        _editor.update { current ->
            current ?: return@update null
            val usedTypes = current.units.map { it.unitType }.toSet()
            val nextType = SaleUnitType.entries.firstOrNull { it !in usedTypes } ?: SaleUnitType.STRIP
            current.copy(
                units = current.units + ProductUnitDraft(
                    unitType = nextType,
                    unitsPerPackInput = "1",
                    priceEgpInput = "10.00",
                    isSellable = true,
                ),
                showValidationError = false,
            )
        }
    }

    fun removeUnitDraft(index: Int) {
        _editor.update { current ->
            current ?: return@update null
            if (current.units.size <= 1 || index !in current.units.indices) return@update current
            current.copy(
                units = current.units.filterIndexed { i, _ -> i != index },
                showValidationError = false,
            )
        }
    }

    fun updateUnitDraft(index: Int, transform: (ProductUnitDraft) -> ProductUnitDraft) {
        _editor.update { current ->
            current ?: return@update null
            if (index !in current.units.indices) return@update current
            current.copy(
                units = current.units.mapIndexed { i, unit ->
                    if (i == index) transform(unit) else unit
                },
                showValidationError = false,
            )
        }
    }

    fun saveEditor() {
        val draft = _editor.value ?: return
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        val nameAr = draft.nameAr.trim()
        val nameEn = draft.nameEn.trim()
        val parsedUnits = draft.units.mapNotNull { u ->
            val pack = Fmt.toAsciiDigits(u.unitsPerPackInput.trim()).toIntOrNull()
            val price = ProductCsvParser.parseEgpToPiastres(u.priceEgpInput)
            if (pack == null || pack <= 0 || price == null) null else Triple(u, pack, price)
        }

        if (nameAr.isEmpty() || nameEn.isEmpty() || parsedUnits.size != draft.units.size || parsedUnits.isEmpty()) {
            _editor.value = draft.copy(showValidationError = true)
            return
        }

        viewModelScope.launch {
            _isSaving.value = true
            _appError.value = null
            _errorMessage.value = null
            val now = container.timeProvider.now()
            val productId = draft.editingProductId ?: container.generateId()
            val existingProduct = uiState.value.items
                .firstOrNull { it.product.id == productId }
                ?.product

            val product = Product(
                id = productId,
                pharmacyId = pid,
                nameAr = nameAr,
                nameEn = nameEn,
                barcode = draft.barcode.trim().ifEmpty { null },
                strength = draft.strength.trim().ifEmpty { null },
                dosageForm = draft.dosageForm.trim().ifEmpty { null },
                manufacturer = draft.manufacturer.trim().ifEmpty { null },
                activeIngredient = draft.activeIngredient.trim().ifEmpty { null },
                requiresPrescription = draft.requiresPrescription,
                isActive = draft.isActive,
                createdAt = existingProduct?.createdAt ?: now,
                updatedAt = now,
            )

            when (val prodRes = container.catalogRepository.upsertProduct(pid, product)) {
                is Outcome.Failure -> {
                    _appError.value = prodRes.error
                    _errorMessage.value = prodRes.error.message
                    _isSaving.value = false
                    return@launch
                }
                is Outcome.Success -> Unit
            }

            val existingUnitsById = uiState.value.items
                .firstOrNull { it.product.id == productId }
                ?.units
                ?.associateBy { it.id }
                .orEmpty()

            for ((unitDraft, pack, price) in parsedUnits) {
                val unitId = unitDraft.existingId ?: container.generateId()
                val existingUnit = existingUnitsById[unitId]
                val unit = ProductUnit(
                    id = unitId,
                    pharmacyId = pid,
                    productId = productId,
                    unitType = unitDraft.unitType,
                    unitsPerPack = pack,
                    pricePiastres = price,
                    isSellable = unitDraft.isSellable,
                    createdAt = existingUnit?.createdAt ?: now,
                    updatedAt = now,
                )
                when (val unitRes = container.catalogRepository.upsertProductUnit(pid, unit)) {
                    is Outcome.Failure -> {
                        _appError.value = unitRes.error
                        _errorMessage.value = unitRes.error.message
                        _isSaving.value = false
                        return@launch
                    }
                    is Outcome.Success -> Unit
                }
            }

            _editor.value = null
            _isSaving.value = false
        }
    }

    fun toggleProductActive(product: Product) {
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _appError.value = null
            _errorMessage.value = null
            val updated = product.copy(
                isActive = !product.isActive,
                updatedAt = container.timeProvider.now(),
            )
            when (val res = container.catalogRepository.upsertProduct(pid, updated)) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun toggleUnitSellable(unit: ProductUnit) {
        val pid = resolvedPharmacyId()
        if (pid.isBlank()) return
        viewModelScope.launch {
            _appError.value = null
            _errorMessage.value = null
            val updated = unit.copy(
                isSellable = !unit.isSellable,
                updatedAt = container.timeProvider.now(),
            )
            when (val res = container.catalogRepository.upsertProductUnit(pid, updated)) {
                is Outcome.Success -> Unit
                is Outcome.Failure -> {
                    _appError.value = res.error
                    _errorMessage.value = res.error.message
                }
            }
        }
    }

    fun openCsvImport() {
        if (!uiState.value.canEditCatalog) return
        _appError.value = null
        _errorMessage.value = null
        val starter = "${ProductCsvParser.EXPECTED_HEADERS.joinToString(",")}\n"
        _csvImport.value = CsvImportUiState(
            isOpen = true,
            rawCsv = starter,
            parseResult = null,
            applySummary = null,
        )
    }

    fun dismissCsvImport() {
        _csvImport.value = CsvImportUiState(isOpen = false)
    }

    fun onCsvTextChanged(text: String) {
        viewModelScope.launch {
            val parsed = parseWithExistingBarcodes(text)
            _csvImport.update {
                it.copy(
                    rawCsv = text,
                    parseResult = parsed,
                    applySummary = null,
                    appError = null,
                    errorMessage = null,
                )
            }
        }
    }

    fun pickCsvFile() {
        viewModelScope.launch {
            _csvImport.update { it.copy(appError = null, errorMessage = null, applySummary = null) }
            when (val pickRes = container.filePicker.pickFile(listOf("text/csv"))) {
                is Outcome.Failure -> {
                    _csvImport.update { it.copy(appError = pickRes.error, errorMessage = pickRes.error.message) }
                }
                is Outcome.Success -> {
                    val file = pickRes.value ?: return@launch
                    val text = dev.dotp.rx.core.common.decodeUtf8BomTolerant(file.bytes)
                    val parsed = parseWithExistingBarcodes(text)
                    _csvImport.update {
                        it.copy(
                            rawCsv = text,
                            pickedFileName = file.fileName,
                            parseResult = parsed,
                            applySummary = null,
                            appError = null,
                            errorMessage = null,
                        )
                    }
                }
            }
        }
    }

    fun applyCsvImport() {
        val csvState = _csvImport.value
        val validRows = csvState.parseResult?.validRows.orEmpty()
        val pid = resolvedPharmacyId()
        if (validRows.isEmpty() || csvState.isApplying || pid.isBlank()) return

        viewModelScope.launch {
            _csvImport.update { it.copy(isApplying = true, appError = null, errorMessage = null) }
            when (
                val res = ProductCsvImporter.applyValidRows(
                    pharmacyId = pid,
                    rows = validRows,
                    catalogRepository = container.catalogRepository,
                    idGenerator = container.idGenerator,
                    timeProvider = container.timeProvider,
                )
            ) {
                is Outcome.Success -> {
                    _csvImport.update {
                        it.copy(
                            isApplying = false,
                            applySummary = res.value,
                            appError = null,
                            errorMessage = null,
                        )
                    }
                }
                is Outcome.Failure -> {
                    _csvImport.update {
                        it.copy(
                            isApplying = false,
                            appError = res.error,
                            errorMessage = res.error.message,
                        )
                    }
                }
            }
        }
    }

    private suspend fun parseWithExistingBarcodes(csvText: String): CsvParseResult {
        val pid = resolvedPharmacyId()
        val existingBarcodes = if (pid.isBlank()) {
            emptySet()
        } else {
            container.catalogRepository
                .observeProducts(pid)
                .first()
                .mapNotNull { it.barcode?.trim()?.takeIf { b -> b.isNotEmpty() } }
                .toSet()
        }
        return ProductCsvParser.parse(csvText, existingBarcodes)
    }
}

@Immutable
data class PharmAccountUiState(
    val isLoading: Boolean = true,
    val staffUser: StaffUser? = null,
    val role: StaffRole? = null,
    val pharmacy: Pharmacy? = null,
    val subscription: Subscription? = null,
    val userSettings: UserSettings = UserSettings(),
)

sealed interface PharmAccountEvent {
    data object SignedOut : PharmAccountEvent
}

class PharmAccountViewModel(
    private val container: PharmContainer,
) : ViewModel() {

    private val _events = Channel<PharmAccountEvent>(Channel.BUFFERED)
    val events: Flow<PharmAccountEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<PharmAccountUiState> = combine(
        container.activeStaffUser,
        container.currentSession,
        container.activePharmacy,
        container.subscription,
        container.userSettingsStore.settings,
    ) { staff, session, pharmacy, subscription, settings ->
        PharmAccountUiState(
            isLoading = false,
            staffUser = staff,
            role = staff?.role ?: session?.role,
            pharmacy = pharmacy,
            subscription = subscription,
            userSettings = settings,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PharmAccountUiState(isLoading = true),
    )

    fun setThemeMode(mode: ThemeModePreference) {
        viewModelScope.launch {
            container.userSettingsStore.setThemeMode(mode)
        }
    }

    fun setFontPreference(font: FontPreference) {
        viewModelScope.launch {
            container.userSettingsStore.setFontPreference(font)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.alertPlayer.stopAlert()
            container.authRepository.signOut()
            _events.send(PharmAccountEvent.SignedOut)
        }
    }
}
