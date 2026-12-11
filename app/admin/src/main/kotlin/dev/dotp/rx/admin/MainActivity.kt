package dev.dotp.rx.admin

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.dotp.rx.core.common.SharedPreferencesKeyValueStore
import dev.dotp.rx.core.common.UserSettings
import dev.dotp.rx.core.design.OliveMossTheme
import dev.dotp.rx.core.design.ThemeGallery
import dev.dotp.rx.core.design.rememberIsDarkTheme
import dev.dotp.rx.core.design.toAppFontChoice
import dev.dotp.rx.core.model.OrderStatus

class MainActivity : ComponentActivity() {
    private val container: AdminContainer by lazy {
        AdminContainer(
            keyValueStore = SharedPreferencesKeyValueStore(applicationContext),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val appId = applicationContext.packageName
        setContent {
            val settings by container.userSettingsStore.settings.collectAsState(initial = UserSettings())
            OliveMossTheme(
                darkTheme = rememberIsDarkTheme(settings.themeMode),
                fontChoice = settings.fontPreference.toAppFontChoice(),
            ) {
                AdminShellRoot(
                    container = container,
                    applicationId = appId,
                )
            }
        }
    }
}

@Composable
private fun AdminShellRoot(
    container: AdminContainer,
    applicationId: String,
) {
    var showGallery by remember { mutableStateOf(false) }

    if (showGallery) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                OutlinedButton(
                    onClick = { showGallery = false },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text("Back to Admin Shell")
                }
                ThemeGallery(modifier = Modifier.weight(1f))
            }
        }
        return
    }

    val productCount by container.observeProductCount().collectAsState(initial = 0)
    val orderCounts by container.observeOrderCountByStatus().collectAsState(
        initial = OrderStatus.entries.associateWith { 0 },
    )

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "لوحة الإدارة — Platform Admin",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "applicationId: $applicationId",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "SDK_INT: ${Build.VERSION.SDK_INT}",
                style = MaterialTheme.typography.bodyMedium,
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Fake data check (${container.pharmacyLabel})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Product count: $productCount",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Order count by status (observeProjection):",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    OrderStatus.entries.forEach { status ->
                        Text(
                            text = "  • ${status.code}: ${orderCounts[status] ?: 0}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Button(
                onClick = { showGallery = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Open ThemeGallery")
            }
        }
    }
}
