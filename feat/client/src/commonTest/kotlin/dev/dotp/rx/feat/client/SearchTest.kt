package dev.dotp.rx.feat.client

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SearchTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun normalizedArabicEnglishSearchAndDebounce() = runTest(testDispatcher) {
        val container = FakeClientContainer(enableDebugSimulator = false)
        val vm = SearchViewModel(container, debounceMillis = 250L)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }

        advanceTimeBy(300L)
        advanceUntilIdle()
        assertEquals(30, vm.uiState.value.results.size)

        // Arabic normalization variant for "بانادول إكسترا"
        vm.onQueryChanged("بانادول اكسترا 500")
        advanceTimeBy(300L)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.results.any { it.product.nameEn.contains("Panadol Extra") })

        // Active ingredient search
        vm.onQueryChanged("Esomeprazole")
        advanceTimeBy(300L)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.results.any { it.product.nameEn.contains("Nexium") })

        // Non-matching query yields empty state
        vm.onQueryChanged("nonexistent-xyz-medicine")
        advanceTimeBy(300L)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.results.isEmpty())

        collectJob.cancel()
    }
}
