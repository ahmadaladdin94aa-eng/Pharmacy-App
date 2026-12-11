package dev.dotp.rx.core.common

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Android SharedPreferences-backed [KeyValueStore] shared by `:app:client`, `:app:pharm`, and `:app:admin`.
 */
class SharedPreferencesKeyValueStore(
    context: Context,
    prefsName: String = DEFAULT_PREFS_NAME,
) : KeyValueStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private val snapshot = MutableStateFlow(readSnapshot())

    override suspend fun getString(key: String): String? = snapshot.value[key]

    override suspend fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        snapshot.update { it + (key to value) }
    }

    override suspend fun remove(key: String) {
        prefs.edit().remove(key).apply()
        snapshot.update { it - key }
    }

    override fun observeString(key: String): Flow<String?> =
        snapshot.map { it[key] }.distinctUntilChanged()

    private fun readSnapshot(): Map<String, String> = buildMap {
        for ((k, v) in prefs.all) {
            if (v is String) {
                put(k, v)
            }
        }
    }

    companion object {
        const val DEFAULT_PREFS_NAME: String = "olive_rx_settings"
    }
}
