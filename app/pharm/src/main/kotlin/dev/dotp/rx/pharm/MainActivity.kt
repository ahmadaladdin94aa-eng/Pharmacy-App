package dev.dotp.rx.pharm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.design.OliveMossTheme
import dev.dotp.rx.core.design.rememberIsDarkTheme
import dev.dotp.rx.core.design.toAppFontChoice
import dev.dotp.rx.feat.pharm.PharmApp
import dev.dotp.rx.feat.pharm.PharmContainer

class MainActivity : ComponentActivity() {
    private val container: PharmContainer by lazy { createPharmContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val settings by container.userSettingsStore.settings.collectAsState(initial = UserSettings())
            OliveMossTheme(
                darkTheme = rememberIsDarkTheme(settings.themeMode),
                fontChoice = settings.fontPreference.toAppFontChoice(),
            ) {
                PharmApp(
                    container = container,
                    debugTools = BuildConfig.DEBUG,
                )
            }
        }
    }
}
