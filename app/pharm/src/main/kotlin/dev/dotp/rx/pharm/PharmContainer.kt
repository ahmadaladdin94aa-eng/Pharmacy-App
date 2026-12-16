package dev.dotp.rx.pharm

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.feat.pharm.FakePharmContainer
import dev.dotp.rx.feat.pharm.PharmContainer
import dev.dotp.rx.feat.pharm.SupabasePharmContainer

internal fun createPharmContainer(context: Context): PharmContainer {
    val store = SharedPreferencesKeyValueStore(context.applicationContext)
    val config = SupabaseConfig(
        url = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )
    return if (config.isSupabaseConfigured) {
        SupabasePharmContainer(
            config = config,
            keyValueStore = store,
        )
    } else {
        FakePharmContainer(
            enableDebugSimulator = BuildConfig.DEBUG,
            keyValueStore = store,
        )
    }
}
