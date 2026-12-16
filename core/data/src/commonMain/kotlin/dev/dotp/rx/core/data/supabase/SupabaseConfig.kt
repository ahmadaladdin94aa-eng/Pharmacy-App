package dev.dotp.rx.core.data.supabase

enum class BackendMode {
    FAKE,
    SUPABASE,
}

data class SupabaseConfig(
    val url: String = "",
    val publishableKey: String = "",
    val googleWebClientId: String = "",
    val defaultPharmacySlug: String = "amal-demo",
) {
    val backendMode: BackendMode
        get() = if (url.isNotBlank() && publishableKey.isNotBlank()) {
            BackendMode.SUPABASE
        } else {
            BackendMode.FAKE
        }

    val isSupabaseConfigured: Boolean
        get() = backendMode == BackendMode.SUPABASE
}
