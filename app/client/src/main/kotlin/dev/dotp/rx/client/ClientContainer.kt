package dev.dotp.rx.client

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.feat.client.ClientContainer
import dev.dotp.rx.feat.client.FakeClientContainer
import dev.dotp.rx.feat.client.SupabaseClientContainer

internal fun createClientContainer(context: Context): ClientContainer {
    val store = SharedPreferencesKeyValueStore(context.applicationContext)
    val config = SupabaseConfig(
        url = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )
    return if (config.isSupabaseConfigured) {
        SupabaseClientContainer(
            config = config,
            keyValueStore = store,
        )
    } else {
        FakeClientContainer(
            enableDebugSimulator = BuildConfig.DEBUG,
            keyValueStore = store,
        )
    }
}
