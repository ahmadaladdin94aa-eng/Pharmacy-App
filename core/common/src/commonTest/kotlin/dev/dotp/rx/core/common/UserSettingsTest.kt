package dev.dotp.rx.core.common

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class UserSettingsTest {

    @Test
    fun defaultsAndRoundTripThroughKeyValueStore() = runTest {
        val backingStore = InMemoryKeyValueStore()
        val settingsStore = UserSettingsStore(backingStore)

        val initial = settingsStore.settings.first()
        assertEquals(ThemeModePreference.SYSTEM, initial.themeMode)
        assertEquals(FontPreference.PLEX_ARABIC, initial.fontPreference)
        assertEquals(PreferredLanguage.SYSTEM, initial.preferredLanguage)

        settingsStore.setThemeMode(ThemeModePreference.DARK)
        settingsStore.setFontPreference(FontPreference.JAKARTA)
        settingsStore.setPreferredLanguage(PreferredLanguage.AR)

        val updated = settingsStore.settings.first()
        assertEquals(ThemeModePreference.DARK, updated.themeMode)
        assertEquals(FontPreference.JAKARTA, updated.fontPreference)
        assertEquals(PreferredLanguage.AR, updated.preferredLanguage)

        // Fresh UserSettingsStore instance backed by the same KeyValueStore reads persisted settings.
        val reloadedStore = UserSettingsStore(backingStore)
        val snapshot = reloadedStore.getSnapshot()
        assertEquals(updated, snapshot)

        reloadedStore.resetDefaults()
        assertEquals(UserSettings(), reloadedStore.settings.first())
    }

    @Test
    fun phoneValidatorAndAdvanceableClock() {
        assertEquals("+201000000010", PhoneValidator.normalizeEgyptianMobile("٠١٠٠٠٠٠٠٠١٠"))
        assertEquals("+201234567890", PhoneValidator.normalizeEgyptianMobile("0123-456-7890"))
        assertNull(PhoneValidator.normalizeEgyptianMobile("0212345678"))

        val t0 = Instant.fromEpochSeconds(1_765_000_000L)
        val clock = AdvanceableTimeProvider(t0)
        assertEquals(t0, clock.nowFlow.value)
        clock.advanceBy(15.minutes)
        assertEquals(t0 + 15.minutes, clock.now())
    }
}
