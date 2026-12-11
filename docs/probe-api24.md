# Phase 1D-1..1D-3: Non-Shipping Compat Probe (`:probe:api24`)

`:probe:api24` (module name retained for historical continuity) is a standalone, throwaway Android diagnostic application (`applicationId = "dev.dotp.rx.probe"`, currently `minSdk = 30` / Android 11 after the final Phase 1D-3 decision raised `minSdk` from 24) designed to collect runtime evidence for `supabase-kt` (`3.9.0`), `PowerSync` (`1.16.2`), `Ktor OkHttp` (`3.6.0`), and `desugar_jdk_libs` (`2.1.5`) before Phase 3 integration.

No shipping module (`:core:*`, `:shared`, `:app:client`, `:app:pharm`, `:app:admin`, `:desktopApp`, `:iosApp`) references `:probe:api24`. Checks 1–9 use offline setups or `"https://example.invalid"` with a dummy placeholder anon key (**zero real credentials**). Checks 10, 10b, and 11 perform read-only TLS handshakes / public `GET` requests against public HTTPS endpoints (`supabase.com`, `www.google.com`, `github.com`, plus optional `SUPABASE_PROJECT_HOST` when set) with no credentials.

---

## How to Run

1. Connect an Android 11 (API 30) emulator or physical device via ADB (also optionally test newer Android versions for comparison):
   ```bash
   ./gradlew :probe:api24:installDebug
   adb shell am start -n dev.dotp.rx.probe/.MainActivity
   ```
   Or select the `probe.api24` run configuration in Android Studio and run Debug on an API 30 emulator/device.
2. Tap **"Run checks"**. Each check executes on `Dispatchers.IO` with a `15s` timeout, catching any `Throwable` (including `LinkageError`, `NoClassDefFoundError`, `UnsatisfiedLinkError`, and `NoSuchMethodError`).
3. Tap **"Copy report"** to copy the full device header and check lines to the clipboard, then record the results in the table below and in `ARCHITECTURE.md`.

---

## What Each Result Means

| Check | What It Exercises | `[PASS]` Meaning | `[FAIL]` / `[SKIP]` Meaning |
| :--- | :--- | :--- | :--- |
| **1. Desugaring (`java.time` & `Optional`)** | `java.time.Instant.now()`, `java.time.Duration`, `java.util.Optional` under `isCoreLibraryDesugaringEnabled = true` (`desugar_jdk_libs:2.1.5`) | Core library desugaring rewrote `java.time`/`Optional` cleanly on target API | Desugaring broken or missing class/method (`NoClassDefFoundError` / `NoSuchMethodError`) |
| **2. `kotlin.time` & `Flow` collect** | Kotlin 2.5.0 stdlib `Clock.System.now()` and `kotlinx.coroutines.flow.Flow` collection | Stdlib time APIs and coroutine runtime work without API-level bytecode issues | Coroutine/time runtime linkage issue on target API |
| **3. Create `SupabaseClient` (4 plugins)** | `createSupabaseClient` installing `Auth`, `Postgrest`, `Realtime`, `Storage` with `OkHttp` engine (offline) | All 4 plugins & serializers initialize without missing classes/APIs | Static/init class-loading error inside `supabase-kt:3.9.0` |
| **4. Ktor `OkHttp` engine** | `HttpClient(OkHttp)` instantiation | OkHttp/Ktor 3.6.0 engine loads on device TLS/Conscrypt stack | OkHttp / Ktor bytecode or TLS initialization failure on target API |
| **5. Supabase Auth network failure handling** | `client.auth.signInWith(OTP)` against `https://example.invalid` | Expected handled network failure (`UnknownHostException` / `HttpRequestException`) without crash or `LinkageError` | Unhandled crash, `NoClassDefFoundError`, `NoSuchMethodError`, or unexpected success |
| **6. Supabase Realtime placeholder connect** | `client.realtime.connect()` against `https://example.invalid` (10s bound inside 15s timeout) | WebSocket stack either returned or threw a handled network/connection error cleanly | Crash or `LinkageError` initializing Ktor WebSockets |
| **7. PowerSync DB write/read/watch/close** | `PowerSyncDatabase(DatabaseDriverFactory(context), schema)` write (`INSERT`), `getAll`, `watch` (`Flow`), `close` | Local SQLite schema view, writes, reactive `watch` queries, and teardown all work on target API | Native driver, SQLite wrapper, or PowerSync coroutine/JVM failure |
| **8. PowerSync native SQLite core load** | `BundledSQLiteDriver().addPowerSyncExtension()` + `SELECT powersync_rs_version()` | `libpowersync.so` and `androidx.sqlite:sqlite-bundled` native libraries load on device ABI | `UnsatisfiedLinkError` / missing ABI `.so` / SQLite extension init failure |
| **9. `kotlinx.serialization` round trip** | `@Serializable` round trip (only if `kotlin-serialization` plugin is required by libraries) | *(N/A unless plugin applied)* | `[SKIP]` expected because neither `supabase-kt` nor PowerSync requires the compiler plugin in `:probe:api24` |
| **10. TLS handshake (`HttpsURLConnection`)** | `HttpsURLConnection` `HEAD` handshake to `https://supabase.com`, `https://www.google.com`, `https://github.com` | All 3 hosts establish TLS cleanly; outputs protocol, cipher suite, certificate chain length, leaf issuer, and root subject | `SSLHandshakeException` / `CertPathValidatorException` / `UnknownHostException` or OS trust-store / TLS 1.2 failure |
| **10b. TLS chain** | Custom `X509TrustManager` captures full server certificate chain before delegating to platform default trust manager for `[supabase.com, www.google.com, github.com]` (+ `SUPABASE_PROJECT_HOST` if set) | Every host passes default validation and prints full chain (`subject`, `issuer`, `notBefore`, `notAfter`, `sigAlg`, `sha256`) | Prints `[FAIL]` + exception **and still outputs the captured server certificate chain** so missing root/intermediate CAs are diagnosed |
| **11. OkHttp (`Ktor engine`) GET `https://supabase.com`** | `HttpClient(OkHttp)` `GET https://supabase.com` with 10s connect/request/socket timeout | OkHttp completes real HTTPS GET on target API and logs HTTP status code | Network/TLS/OkHttp engine failure or timeout |

---

## Device Results Template

Fill in after executing `:probe:api24` on target API 30 hardware/emulator:

- **Device / Emulator Model:** `_TBD_`
- **Android API (`Build.VERSION.SDK_INT`):** `_TBD (target: 30)_`
- **ABIs (`Build.SUPPORTED_ABIS`):** `_TBD_`
- **APK Variant / Build:** `:probe:api24:assembleDebug`

| # | Check Name | Result (`PASS`/`FAIL`/`SKIP`) | Duration (ms) | Notes / Output / Exception (first 200 chars) |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Desugaring (`java.time` & `Optional`) | | | |
| 2 | `kotlin.time` & `Flow` collect | | | |
| 3 | Create `SupabaseClient` (4 plugins) | | | |
| 4 | Ktor `OkHttp` engine | | | |
| 5 | Supabase Auth network failure handling | | | |
| 6 | Supabase Realtime placeholder connect | | | |
| 7 | PowerSync DB write/read/watch/close | | | |
| 8 | PowerSync native SQLite core load | | | |
| 9 | `kotlinx.serialization` round trip | | | |
| 10 | TLS handshake (`HttpsURLConnection`) | | | |
| 10b | TLS chain (`X509TrustManager` capture) | | | |
| 11 | OkHttp (`Ktor engine`) GET `https://supabase.com` | | | |
