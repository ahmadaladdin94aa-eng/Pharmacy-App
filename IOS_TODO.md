# iOS Readiness & `expect/actual` Ledger (T3)

**Status (2026-12-10, Phase 2A):**
- `iosApp/` uses shared Compose UI (`ComposeView` -> `MainViewController`).
- `iosArm64()` and `iosSimulatorArm64()` targets are declared in `shared/build.gradle.kts`, `core/design/build.gradle.kts`, `core/model/build.gradle.kts`, `core/common/build.gradle.kts`, `core/data/build.gradle.kts`, and `feat/client/build.gradle.kts`.
- **iOS binaries have never been built** (no macOS / Xcode host yet). Common metadata compilation (`compileCommonMainKotlinMetadata`) passes on Linux for `:core:model`, `:core:common`, `:core:data`, `:core:design`, `:feat:client`, and `:shared`.

Per condition **T3**:
- `kotlin.native.ignoreDisabledTargets=true`: add to `gradle.properties` only if Gradle sync on Windows complains about the iOS targets (not added speculatively).
- All shared modules declare `iosArm64()` and `iosSimulatorArm64()`.
- Every phase must pass `:module:compileCommonMainKotlinMetadata` to prevent Android/JVM-only APIs from leaking into `commonMain`.
- No `:ios:app` module is created until a macOS host with Xcode is available.

## Uncompiled `expect/actual` & Platform Interface Implementations

| Module | Declaration | Purpose | `androidMain` Status | `jvmMain` Status | `iosMain` Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `:shared` | Wizard `Platform` (`getPlatform()`) | Baseline platform name stub (not used by `ThemeGallery`) | Compiled | Compiled | Never built (no Mac) |
| `:core:design` | `expect fun PlatformBackHandler(enabled, onBack)` | Intercepts system back presses (`androidx.activity.compose.BackHandler` on Android; CMP 1.13 deprecated `ui-backhandler` in favor of `navigationevent-compose`) | Compiled (`BackHandler`) | Compiled (no-op) | No-op stub; edge-swipe back never built (no Mac) |
| `:feat:client` | `interface PrescriptionPicker` (`FakePrescriptionPicker` in `commonMain`) | Selects or captures a prescription photo/document cleanly without camera/gallery SDKs in `commonMain` | Uses `FakePrescriptionPicker` (real Android `ActivityResult` picker pending) | Uses `FakePrescriptionPicker` | Real iOS `PHPicker` / `UIDocumentPicker` unimplemented (no Mac) |
| `:core:model` | *(None — pure Kotlin stdlib commonMain)* | Domain enums, entities, `MoneyMath`, `OrderStateMachine` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:common` | *(None — pure Kotlin stdlib commonMain)* | `TimeProvider`, `UuidV7Generator`, `AppError`, `Outcome`, `SearchText`, `Fmt`, `Sha256`, `Navigator`, `AppContainer` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:data` | *(None — pure Kotlin + coroutines commonMain)* | Repository interfaces, `FakeServer`, in-memory fakes, `DemoSeed` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:feat:client` | *(Pure Compose Multiplatform commonMain + ViewModel + Compose Resources)* | Client ordering ViewModels, 9 screens, `ClientCartStore`, `FakeClientContainer` | Compiled in `:app:client` | Compiled & unit-tested | Metadata compiled; iOS binary never built (no Mac) |
