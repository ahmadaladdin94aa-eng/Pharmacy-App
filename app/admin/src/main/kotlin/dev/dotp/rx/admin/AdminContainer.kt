package dev.dotp.rx.admin

import android.content.Context
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.core.data.supabase.SupabaseConfig
import dev.dotp.rx.feat.admin.AdminContainer
import dev.dotp.rx.feat.admin.FakeAdminContainer
import dev.dotp.rx.feat.admin.SupabaseAdminContainer

internal fun createAdminContainer(context: Context): AdminContainer {
    val store = SharedPreferencesKeyValueStore(context.applicationContext)
    val config = SupabaseConfig(
        url = BuildConfig.SUPABASE_URL,
        publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )
    return if (config.isSupabaseConfigured) {
        SupabaseAdminContainer(
            config = config,
            keyValueStore = store,
        )
    } else {
        FakeAdminContainer(
            keyValueStore = store,
        )
    }
}
