package dev.dotp.rx.core.common

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

enum class ThemeModePreference(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeModePreference =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class FontPreference(val code: String) {
    PLEX_ARABIC("plex_arabic"),
    CAIRO("cairo"),
    JAKARTA("jakarta"),
    SYSTEM("system");

    companion object {
        fun fromCode(code: String?): FontPreference =
            entries.firstOrNull { it.code == code } ?: PLEX_ARABIC
    }
}

enum class PreferredLanguage(val code: String) {
    SYSTEM("system"),
    AR("ar"),
    EN("en");

    companion object {
        fun fromCode(code: String?): PreferredLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

data class UserSettings(
    val themeMode: ThemeModePreference = ThemeModePreference.SYSTEM,
    val fontPreference: FontPreference = FontPreference.PLEX_ARABIC,
    val preferredLanguage: PreferredLanguage = PreferredLanguage.SYSTEM,
)

/**
 * Persists user-facing display settings across sessions using [KeyValueStore].
 */
class UserSettingsStore(
    private val keyValueStore: KeyValueStore,
) {
    val settings: Flow<UserSettings> = combine(
        keyValueStore.observeString(KEY_THEME_MODE),
        keyValueStore.observeString(KEY_FONT_PREFERENCE),
        keyValueStore.observeString(KEY_PREFERRED_LANGUAGE),
    ) { themeRaw, fontRaw, langRaw ->
        UserSettings(
            themeMode = ThemeModePreference.fromCode(themeRaw),
            fontPreference = FontPreference.fromCode(fontRaw),
            preferredLanguage = PreferredLanguage.fromCode(langRaw),
        )
    }

    suspend fun getSnapshot(): UserSettings = UserSettings(
        themeMode = ThemeModePreference.fromCode(keyValueStore.getString(KEY_THEME_MODE)),
        fontPreference = FontPreference.fromCode(keyValueStore.getString(KEY_FONT_PREFERENCE)),
        preferredLanguage = PreferredLanguage.fromCode(keyValueStore.getString(KEY_PREFERRED_LANGUAGE)),
    )

    suspend fun setThemeMode(mode: ThemeModePreference) {
        keyValueStore.putString(KEY_THEME_MODE, mode.code)
    }

    suspend fun setFontPreference(font: FontPreference) {
        keyValueStore.putString(KEY_FONT_PREFERENCE, font.code)
    }

    suspend fun setPreferredLanguage(language: PreferredLanguage) {
        keyValueStore.putString(KEY_PREFERRED_LANGUAGE, language.code)
    }

    suspend fun resetDefaults() {
        keyValueStore.remove(KEY_THEME_MODE)
        keyValueStore.remove(KEY_FONT_PREFERENCE)
        keyValueStore.remove(KEY_PREFERRED_LANGUAGE)
    }

    companion object {
        const val KEY_THEME_MODE: String = "user_settings.theme_mode"
        const val KEY_FONT_PREFERENCE: String = "user_settings.font_preference"
        const val KEY_PREFERRED_LANGUAGE: String = "user_settings.preferred_language"
    }
}
