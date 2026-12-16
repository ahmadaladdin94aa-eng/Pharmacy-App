# iOS Readiness & `expect/actual` Ledger (T3)

**Status (2026-12-15, Phase 3B):**
- `iosApp/` uses shared Compose UI (`ComposeView` -> `MainViewController`).
- `iosArm64()` and `iosSimulatorArm64()` targets are declared in `shared/build.gradle.kts`, `core/design/build.gradle.kts`, `core/model/build.gradle.kts`, `core/common/build.gradle.kts`, `core/data/build.gradle.kts`, `feat/client/build.gradle.kts`, `feat/pharm/build.gradle.kts`, and `feat/admin/build.gradle.kts`.
- **iOS binaries have never been built** (no macOS / Xcode host yet). Common metadata compilation (`compileCommonMainKotlinMetadata`) targets `:core:model`, `:core:common`, `:core:data`, `:core:design`, `:feat:client`, `:feat:pharm`, `:feat:admin`, and `:shared` on Linux.

Per condition **T3**:
- `kotlin.native.ignoreDisabledTargets=true`: add to `gradle.properties` only if Gradle sync on Windows complains about the iOS targets (not added speculatively).
- All shared modules declare `iosArm64()` and `iosSimulatorArm64()`.
- Every phase must pass `:module:compileCommonMainKotlinMetadata` to prevent Android/JVM-only APIs from leaking into `commonMain`.
- No `:ios:app` module is created until a macOS host with Xcode is available.

## Uncompiled `expect/actual` & Platform Interface Implementations

| Module | Declaration | Purpose | `androidMain` Status | `jvmMain` Status | `iosMain` Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `:shared` | Wizard `Platform` (`getPlatform()`) | Baseline platform name stub (not used by `ThemeGallery`) | Compiled | Compiled | Never built (no Mac) |
| `:core:design` | `expect fun PlatformBackHandler(enabled, onBack)` | Intercepts system back / desktop `Esc` (`BackHandler` on Android; AWT `KeyEventPostProcessor` on JVM) | Compiled (`BackHandler`) | Compiled (AWT `Esc` handler; not verified on Windows host) | No-op stub; edge-swipe back never built (no Mac) |
| `:core:design` | `expect fun PlatformVerticalScrollbar(...)` | Visible vertical scrollbar on Desktop lists/columns | Compiled (no-op) | Compiled (`VerticalScrollbar`; not verified on Windows host) | Compiled metadata (no-op); binary never built (no Mac) |
| `:core:design` | `expect fun plainTextClipEntry(text)` | Builds platform `ClipEntry` for `LocalClipboard.setClipEntry` (CMP 1.13 `LocalClipboardManager` replacement) | Compiled (`ClipData.newPlainText`) | Compiled (`StringSelection`) | `ClipEntry.withPlainText(text)` metadata compiled; binary never built (no Mac) |
| `:core:design` | `expect fun rememberGoogleSignInLauncher(webClientId, onResult)` | Launches native Google Sign-In and produces `GoogleSignInToken(idToken, rawNonce)` | Compiled (Android Credential Manager) | Stub returning `null` (omits Google button on Desktop) | Stub returning `null`; wire iOS GoogleSignIn SDK / ASAuthorization before iOS release (no Mac) |
| `:core:common` | `interface KeyValueStore` | Local key-value settings, Supabase session persistence (`KeyValueSessionManager`), and desktop window geometry | `SharedPreferencesKeyValueStore` in `:app:*` (`androidMain`) | `FileKeyValueStore` in `jvmMain` (`%APPDATA%\dotp-rx\pharm` / `~/.dotp-rx/pharm`; unit-tested on Linux, not verified on Windows) | `NSUserDefaults` implementation pending (no Mac) |
| `:core:common` | `interface FilePicker` | Selects or saves CSV/local files (`pickFile`, `saveFile`) | Uses `FakeFilePicker` (Android SAF `ActivityResult` picker pending) | `DesktopFilePicker` in `jvmMain` (AWT `FileDialog`; not verified on Windows host) | Real iOS `UIDocumentPicker` unimplemented (no Mac) |
| `:feat:client` | `interface PrescriptionPicker` (`FakePrescriptionPicker` in `commonMain`) | Selects or captures a prescription photo/document cleanly without camera/gallery SDKs in `commonMain` | Uses `FakePrescriptionPicker` (real Android `ActivityResult` picker pending) | Uses `FakePrescriptionPicker` | Real iOS `PHPicker` / `UIDocumentPicker` unimplemented (no Mac) |
| `:feat:pharm` | `interface AlertPlayer` (`FakeAlertPlayer` in `commonMain`) | Foreground incoming-order alert sound/vibration/notification trigger | Uses `FakeAlertPlayer` (real Android sound/vibration pending Phase 4) | `DesktopAlertPlayer` in `jvmMain` (`Toolkit.beep` + `SystemTray`; not verified on Windows host) | Real iOS `AVAudioPlayer` / `UNUserNotification` unimplemented (no Mac) |
| `:core:model` | *(None — pure Kotlin stdlib commonMain)* | Domain enums, entities, `MoneyMath`, `OrderStateMachine`, `Permissions`, `AppError` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:common` | *(None — pure Kotlin stdlib commonMain)* | `TimeProvider`, `UuidV7Generator`, `AppError`, `Outcome`, `SearchText`, `EmailValidator`, `Fmt`, `PhoneValidator`, `Sha256`, `Navigator`, `AppContainer`, `UserSettings` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:data` | `SupabaseDataModule` & `SupabaseClientFactory` (`ktor-client-darwin` declared in `iosMain`) | Repository interfaces, `FakeServer`, `Supabase*Repository` (`auth-kt`, `postgrest-kt`, `functions-kt`), `KeyValueSessionManager`, `DemoSeed` | Metadata/host compiled (`OkHttp`) | Compiled & tested (`OkHttp`) | Metadata compiled (`Darwin` dep declared; wire iOS container entry points with `NSUserDefaults` on macOS) |
| `:feat:client` | *(Pure Compose Multiplatform commonMain + ViewModel + Compose Resources)* | Client ordering ViewModels, Onboarding gate, 11 routes, `ClientCartStore`, `FakeClientContainer`, `SupabaseClientContainer` | Compiled in `:app:client` | Compiled & unit-tested | Metadata compiled; iOS binary never built (no Mac) |
| `:feat:pharm` | *(Pure Compose Multiplatform commonMain + ViewModel + Compose Resources)* | Pharmacy & Courier ViewModels, Unlinked staff gate, 17 routes, `FakePharmContainer`, `SupabasePharmContainer` | Compiled in `:app:pharm` | Compiled & unit-tested | Metadata compiled; iOS binary never built (no Mac) |
| `:feat:admin` | *(Pure Compose Multiplatform commonMain + ViewModel + Compose Resources)* | Platform Admin ViewModels, 10 routes, `FakeAdminContainer`, `SupabaseAdminContainer` | Compiled in `:app:admin` | Compiled & unit-tested | Metadata compiled; iOS binary never built (no Mac) |

