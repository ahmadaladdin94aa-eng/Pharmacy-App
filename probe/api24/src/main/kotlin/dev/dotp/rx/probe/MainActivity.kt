package dev.dotp.rx.probe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import com.powersync.addPowerSyncExtension
import com.powersync.db.schema.Column
import com.powersync.db.schema.Schema
import com.powersync.db.schema.Table
import dev.dotp.rx.core.design.OliveMossTheme
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.time.Duration
import java.time.Instant
import java.util.Optional
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.time.Clock

private const val PLACEHOLDER_URL = "https://example.invalid"
private const val DUMMY_ANON_KEY = "dummy-anon-key-not-a-secret-probe-only"
private const val SUPABASE_PROJECT_HOST = ""

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            OliveMossTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ProbeScreen(applicationContext)
                }
            }
        }
    }
}

@Composable
private fun ProbeScreen(appContext: Context) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var reportText by remember {
        mutableStateOf(
            buildString {
                appendLine(deviceHeader())
                appendLine()
                appendLine("Tap \"Run checks\" to run all checks (1–11 + 10b, minSdk 30).")
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Compat Probe (minSdk 30)",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = deviceHeader(),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                enabled = !running,
                onClick = {
                    running = true
                    reportText = buildString {
                        appendLine(deviceHeader())
                        appendLine()
                        appendLine("Running checks...")
                    }
                    scope.launch {
                        val lines = mutableListOf(deviceHeader(), "")
                        val checks = buildChecks(appContext)
                        for (check in checks) {
                            val resultLine = withContext(Dispatchers.IO) {
                                runSingleCheck(check.name, check.maxDetailChars, check.block)
                            }
                            lines += resultLine
                            reportText = lines.joinToString("\n")
                        }
                        running = false
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (running) "Running..." else "Run checks")
            }

            OutlinedButton(
                enabled = reportText.isNotBlank(),
                onClick = {
                    val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Rx Compat Probe Report", reportText))
                    Toast.makeText(appContext, "Report copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Copy report")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            SelectionContainer {
                Text(
                    text = reportText,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }
}

private fun deviceHeader(): String {
    val abis = Build.SUPPORTED_ABIS?.joinToString(",") ?: "unknown"
    return "SDK_INT=${Build.VERSION.SDK_INT} | MODEL=${Build.MODEL} | ABIS=[$abis]"
}

private data class ProbeCheck(
    val name: String,
    val maxDetailChars: Int = 200,
    val block: suspend () -> CheckOutcome,
)

private sealed interface CheckOutcome {
    data class Pass(val detail: String) : CheckOutcome
    data class Fail(val detail: String) : CheckOutcome
    data class Skip(val detail: String) : CheckOutcome
}

private suspend fun runSingleCheck(
    name: String,
    maxDetailChars: Int,
    block: suspend () -> CheckOutcome,
): String {
    val startNanos = System.nanoTime()
    return try {
        val outcome = withTimeout(15_000L) { block() }
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
        when (outcome) {
            is CheckOutcome.Pass -> "[PASS] $name — ${elapsedMs}ms — ${outcome.detail.take(maxDetailChars)}"
            is CheckOutcome.Fail -> "[FAIL] $name — ${elapsedMs}ms — ${outcome.detail.take(maxDetailChars)}"
            is CheckOutcome.Skip -> "[SKIP] $name — ${elapsedMs}ms — ${outcome.detail.take(maxDetailChars)}"
        }
    } catch (t: Throwable) {
        val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L
        val msg = (t.message ?: "").replace('\n', ' ').take(200)
        "[FAIL] $name — ${elapsedMs}ms — ${t::class.java.name}: $msg"
    }
}

private class CapturingSSLSocketFactory(
    private val delegate: SSLSocketFactory,
) : SSLSocketFactory() {
    @Volatile
    var lastProtocol: String? = null

    private fun track(socket: Socket): Socket {
        if (socket is SSLSocket) {
            socket.addHandshakeCompletedListener { event ->
                lastProtocol = event.session?.protocol
            }
        }
        return socket
    }

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun createSocket(s: Socket?, host: String?, port: Int, autoClose: Boolean): Socket =
        track(delegate.createSocket(s, host, port, autoClose))
    override fun createSocket(host: String?, port: Int): Socket =
        track(delegate.createSocket(host, port))
    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        track(delegate.createSocket(host, port, localHost, localPort))
    override fun createSocket(host: InetAddress?, port: Int): Socket =
        track(delegate.createSocket(host, port))
    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        track(delegate.createSocket(address, port, localAddress, localPort))
}

private fun buildChecks(context: Context): List<ProbeCheck> = listOf(
    ProbeCheck("1. Desugaring (java.time & Optional)") {
        val now = Instant.now()
        val dur = Duration.ofMinutes(15)
        val opt = Optional.of("api30")
        CheckOutcome.Pass("instant=$now, dur=${dur.toMinutes()}m, opt=${opt.get()}")
    },
    ProbeCheck("2. kotlin.time & Flow collect") {
        val now = Clock.System.now()
        var sum = 0
        flowOf(1, 2, 3).map { it * 10 }.collect { sum += it }
        CheckOutcome.Pass("now=$now, flowSum=$sum")
    },
    ProbeCheck("3. Create SupabaseClient (4 plugins)") {
        val client = buildProbeSupabaseClient()
        try {
            val installed = listOf(
                client.pluginManager.installedPlugins.keys.joinToString(","),
            ).first()
            CheckOutcome.Pass("created with plugins=[$installed]")
        } finally {
            client.close()
        }
    },
    ProbeCheck("4. Ktor OkHttp engine") {
        val httpClient = HttpClient(OkHttp)
        try {
            val engineClass = httpClient.engine::class.qualifiedName ?: httpClient.engine.toString()
            CheckOutcome.Pass("engine=$engineClass")
        } finally {
            httpClient.close()
        }
    },
    ProbeCheck("5. Supabase Auth network failure handling") {
        val client = buildProbeSupabaseClient()
        try {
            client.auth.signInWith(OTP) {
                phone = "+201000000000"
            }
            CheckOutcome.Fail("Unexpectedly succeeded against placeholder host")
        } catch (e: LinkageError) {
            CheckOutcome.Fail("${e::class.java.name}: ${e.message}")
        } catch (t: Throwable) {
            CheckOutcome.Pass("Handled network error: ${t::class.java.simpleName}: ${t.message}")
        } finally {
            client.close()
        }
    },
    ProbeCheck("6. Supabase Realtime placeholder connect") {
        val client = buildProbeSupabaseClient()
        try {
            withTimeout(10_000L) {
                client.realtime.connect()
            }
            val status = client.realtime.status.value
            CheckOutcome.Pass("connect returned without crash; status=$status")
        } catch (e: LinkageError) {
            CheckOutcome.Fail("${e::class.java.name}: ${e.message}")
        } catch (t: Throwable) {
            CheckOutcome.Pass("Handled connect failure: ${t::class.java.simpleName}: ${t.message}")
        } finally {
            runCatching { client.realtime.disconnect() }
            runCatching { client.close() }
        }
    },
    ProbeCheck("7. PowerSync DB write/read/watch/close") {
        val schema = Schema(
            Table(
                name = "probe_items",
                columns = listOf(Column.text("label")),
            ),
        )
        val db = PowerSyncDatabase(
            factory = DatabaseDriverFactory(context),
            schema = schema,
            dbFilename = "probe_api24.db",
        )
        try {
            db.execute("DELETE FROM probe_items WHERE id = ?", listOf("probe-1"))
            db.execute(
                "INSERT INTO probe_items (id, label) VALUES (?, ?)",
                listOf("probe-1", "api30-ok"),
            )
            val rows = db.getAll(
                sql = "SELECT id, label FROM probe_items WHERE id = ?",
                parameters = listOf("probe-1"),
            ) { cursor ->
                "${cursor.getString(0)}:${cursor.getString(1)}"
            }
            val watched = db.watch(
                sql = "SELECT label FROM probe_items WHERE id = ?",
                parameters = listOf("probe-1"),
            ) { cursor ->
                cursor.getString(0).orEmpty()
            }.first()
            CheckOutcome.Pass("rows=$rows, watched=$watched")
        } finally {
            db.close()
        }
    },
    ProbeCheck("8. PowerSync native SQLite core load") {
        val driver = BundledSQLiteDriver().apply {
            addPowerSyncExtension()
        }
        val conn = driver.open(":memory:")
        try {
            val version = conn.prepare("SELECT powersync_rs_version()").use { stmt ->
                if (stmt.step()) stmt.getText(0) else "no-row"
            }
            CheckOutcome.Pass("powersync_rs_version=$version")
        } finally {
            conn.close()
        }
    },
    ProbeCheck("9. kotlinx.serialization round trip") {
        CheckOutcome.Skip(
            "kotlin-serialization compiler plugin not applied; neither supabase-kt nor PowerSync requires it in :probe:api24",
        )
    },
    ProbeCheck("10. TLS handshake (HttpsURLConnection)", maxDetailChars = 1500) {
        val hosts = listOf("https://supabase.com", "https://www.google.com", "https://github.com")
        var anyFailed = false
        val details = hosts.map { hostUrl ->
            try {
                val factory = CapturingSSLSocketFactory(HttpsURLConnection.getDefaultSSLSocketFactory())
                val conn = (URL(hostUrl).openConnection() as HttpsURLConnection).apply {
                    sslSocketFactory = factory
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    requestMethod = "HEAD"
                }
                try {
                    conn.connect()
                    val code = conn.responseCode
                    val protocol = factory.lastProtocol ?: "unknown"
                    val cipher = conn.cipherSuite ?: "unknown"
                    val certs = conn.serverCertificates
                    val leafIssuer = (certs.firstOrNull() as? X509Certificate)?.issuerX500Principal?.name ?: "unknown"
                    val rootSubject = (certs.lastOrNull() as? X509Certificate)?.subjectX500Principal?.name ?: "unknown"
                    "$hostUrl -> PASS (http=$code, protocol=$protocol, cipher=$cipher, chainLen=${certs.size}, issuer=$leafIssuer, root=$rootSubject)"
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                anyFailed = true
                val msg = (t.message ?: "").replace('\n', ' ')
                "$hostUrl -> FAIL (${t::class.java.name}: $msg)"
            }
        }
        val joined = details.joinToString(" | ")
        if (anyFailed) CheckOutcome.Fail(joined) else CheckOutcome.Pass(joined)
    },
    ProbeCheck("10b. TLS chain", maxDetailChars = 16_000) {
        val hosts = buildList {
            add("supabase.com")
            add("www.google.com")
            add("github.com")
            val projectHost = SUPABASE_PROJECT_HOST.trim()
            if (projectHost.isNotEmpty()) add(projectHost)
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val defaultTrustManager = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        var anyFailed = false
        val sections = hosts.map { host ->
            var capturedChain: List<X509Certificate> = emptyList()
            val recordingTrustManager = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    defaultTrustManager.checkClientTrusted(chain, authType)
                }

                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    capturedChain = chain?.toList().orEmpty()
                    defaultTrustManager.checkServerTrusted(chain, authType)
                }

                override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTrustManager.acceptedIssuers
            }
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(recordingTrustManager), null)
            }
            val resultHeader = try {
                val conn = (URL("https://$host").openConnection() as HttpsURLConnection).apply {
                    sslSocketFactory = sslContext.socketFactory
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    requestMethod = "HEAD"
                }
                try {
                    conn.connect()
                    "PASS (http=${conn.responseCode}, chainSize=${capturedChain.size})"
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                anyFailed = true
                val msg = (t.message ?: "").replace('\n', ' ')
                "FAIL (${t::class.java.name}: $msg, chainSize=${capturedChain.size})"
            }
            buildString {
                appendLine("$host -> $resultHeader")
                if (capturedChain.isEmpty()) {
                    append("  (no server certificates captured before failure)")
                } else {
                    capturedChain.forEachIndexed { idx, cert ->
                        val sha256 = MessageDigest.getInstance("SHA-256")
                            .digest(cert.encoded)
                            .joinToString(":") { b -> "%02X".format(b.toInt() and 0xFF) }
                        appendLine(
                            "  [$idx] subject=${cert.subjectX500Principal.name} | " +
                                "issuer=${cert.issuerX500Principal.name} | " +
                                "notBefore=${cert.notBefore.toInstant()} | " +
                                "notAfter=${cert.notAfter.toInstant()} | " +
                                "sigAlg=${cert.sigAlgName} | " +
                                "sha256=$sha256",
                        )
                    }
                }
            }.trimEnd()
        }
        val report = "\n" + sections.joinToString("\n")
        if (anyFailed) CheckOutcome.Fail(report) else CheckOutcome.Pass(report)
    },
    ProbeCheck("11. OkHttp (Ktor engine) GET https://supabase.com") {
        val httpClient = HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000L
                requestTimeoutMillis = 10_000L
                socketTimeoutMillis = 10_000L
            }
        }
        try {
            val response = withTimeout(10_000L) {
                httpClient.get("https://supabase.com")
            }
            CheckOutcome.Pass("status=${response.status.value} ${response.status.description}")
        } finally {
            httpClient.close()
        }
    },
)

private fun buildProbeSupabaseClient(): SupabaseClient =
    createSupabaseClient(
        supabaseUrl = PLACEHOLDER_URL,
        supabaseKey = DUMMY_ANON_KEY,
    ) {
        httpEngine = OkHttp.create()
        install(Auth)
        install(Postgrest)
        install(Realtime)
        install(Storage)
    }
