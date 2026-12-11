package dev.dotp.rx.client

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
import dev.dotp.rx.feat.client.ClientApp
import dev.dotp.rx.feat.client.ClientContainer

class MainActivity : ComponentActivity() {
    private val container: ClientContainer by lazy { createClientContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val settings by container.userSettingsStore.settings.collectAsState(initial = UserSettings())
            OliveMossTheme(
                darkTheme = rememberIsDarkTheme(settings.themeMode),
                fontChoice = settings.fontPreference.toAppFontChoice(),
            ) {
                ClientApp(
                    container = container,
                    debugTools = BuildConfig.DEBUG,
                )
            }
        }
    }
}
