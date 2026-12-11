package dev.dotp.rx.client

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.dotp.rx.core.design.OliveMossTheme
import dev.dotp.rx.feat.client.ClientApp
import dev.dotp.rx.feat.client.ClientContainer

class MainActivity : ComponentActivity() {
    private val container: ClientContainer by lazy { createClientContainer() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            OliveMossTheme {
                ClientApp(
                    container = container,
                    debugTools = BuildConfig.DEBUG,
                )
            }
        }
    }
}
