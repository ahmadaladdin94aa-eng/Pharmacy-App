package dev.dotp.rx.core.data.supabase

import dev.dotp.rx.core.common.KeyValueStore
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.ktor.client.engine.HttpClientEngine

object SupabaseClientFactory {
    fun create(
        config: SupabaseConfig,
        keyValueStore: KeyValueStore,
        httpEngine: HttpClientEngine? = null,
        enableRealtime: Boolean = false,
    ): SupabaseClient {
        val cleanUrl = config.url.trim()
        val cleanKey = config.publishableKey.trim()
        require(cleanUrl.isNotEmpty() && cleanKey.isNotEmpty()) {
            "SupabaseConfig must provide non-blank url and publishableKey"
        }
        return createSupabaseClient(
            supabaseUrl = cleanUrl,
            supabaseKey = cleanKey,
        ) {
            if (httpEngine != null) {
                this.httpEngine = httpEngine
            }
            defaultSerializer = KotlinXSerializer(SupabaseJson)
            install(Auth) {
                sessionManager = KeyValueSessionManager(keyValueStore)
                alwaysAutoRefresh = true
            }
            install(Postgrest)
            install(Functions)
            if (enableRealtime) {
                installOrderRealtime()
            }
        }
    }
}
