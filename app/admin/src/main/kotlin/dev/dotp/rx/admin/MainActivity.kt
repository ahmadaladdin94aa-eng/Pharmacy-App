package dev.dotp.rx.admin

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
import dev.dotp.rx.feat.admin.AdminApp
import dev.dotp.rx.feat.admin.AdminContainer

class MainActivity : ComponentActivity() {
    private val container: AdminContainer by lazy { createAdminContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val settings by container.userSettingsStore.settings.collectAsState(initial = UserSettings())
            OliveMossTheme(
                darkTheme = rememberIsDarkTheme(settings.themeMode),
                fontChoice = settings.fontPreference.toAppFontChoice(),
            ) {
                AdminApp(
                    container = container,
                    debugTools = BuildConfig.DEBUG,
                )
            }
        }
    }
}
