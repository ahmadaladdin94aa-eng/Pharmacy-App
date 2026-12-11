package dev.dotp.rx.core.common

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

interface KeyValueStore {
    suspend fun getString(key: String): String?
    suspend fun putString(key: String, value: String)
    suspend fun remove(key: String)
    fun observeString(key: String): Flow<String?>
}

class InMemoryKeyValueStore(
    initialValues: Map<String, String> = emptyMap(),
) : KeyValueStore {
    private val entries = MutableStateFlow(initialValues)

    override suspend fun getString(key: String): String? = entries.value[key]

    override suspend fun putString(key: String, value: String) {
        entries.update { it + (key to value) }
    }

    override suspend fun remove(key: String) {
        entries.update { it - key }
    }

    override fun observeString(key: String): Flow<String?> =
        entries.map { it[key] }.distinctUntilChanged()
}
