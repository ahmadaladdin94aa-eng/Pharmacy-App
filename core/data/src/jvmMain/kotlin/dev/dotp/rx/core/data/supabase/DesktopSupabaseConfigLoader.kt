package dev.dotp.rx.core.data.supabase

import java.io.File
import java.util.Properties

object DesktopSupabaseConfigLoader {
    fun load(): SupabaseConfig {
        val localProps = Properties().apply {
            val candidates = listOf(
                File("local.properties"),
                File("../local.properties"),
            )
            candidates.firstOrNull { it.isFile }?.inputStream()?.use(::load)
        }

        fun value(key: String): String = (
            System.getProperty(key)
                ?: System.getenv(key)
                ?: localProps.getProperty(key)
                ?: ""
            ).trim()

        return SupabaseConfig(
            url = value("SUPABASE_URL"),
            publishableKey = value("SUPABASE_PUBLISHABLE_KEY"),
            googleWebClientId = value("GOOGLE_WEB_CLIENT_ID"),
        )
    }
}
