# iOS Readiness & `expect/actual` Ledger (T3)

**Status (2026-12-10, Phase 1C-2):**
- `iosApp/` uses shared Compose UI (`ComposeView` -> `MainViewController`).
- `iosArm64()` and `iosSimulatorArm64()` targets are declared in `shared/build.gradle.kts`, `core/design/build.gradle.kts`, `core/model/build.gradle.kts`, `core/common/build.gradle.kts`, and `core/data/build.gradle.kts`.
- **iOS binaries have never been built** (no macOS / Xcode host yet). Common metadata compilation (`compileCommonMainKotlinMetadata`) passes on Linux for `:core:model`, `:core:common`, `:core:data`, `:core:design`, and `:shared`.

Per condition **T3**:
- `kotlin.native.ignoreDisabledTargets=true`: add to `gradle.properties` only if Gradle sync on Windows complains about the iOS targets (not added speculatively).
- All shared modules declare `iosArm64()` and `iosSimulatorArm64()`.
- Every phase must pass `:module:compileCommonMainKotlinMetadata` to prevent Android/JVM-only APIs from leaking into `commonMain`.
- No `:ios:app` module is created until a macOS host with Xcode is available.

## Uncompiled `expect/actual` Implementations

| Module | `expect` Declaration | Purpose | `androidMain` Status | `jvmMain` Status | `iosMain` Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `:shared` | Wizard `Platform` (`getPlatform()`) | Baseline platform name stub (not used by `ThemeGallery`) | Compiled | Compiled | Never built (no Mac) |
| `:core:design` | *(None — pure Compose Multiplatform commonMain + Compose Resources)* | Olive Moss theme, fonts, strings, `ThemeGallery` | Compiled | Compiled | Metadata compiled; iOS framework never built (no Mac) |
| `:core:model` | *(None — pure Kotlin stdlib commonMain)* | Domain enums, entities, `MoneyMath`, `OrderStateMachine` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:common` | *(None — pure Kotlin stdlib commonMain)* | `TimeProvider`, `UuidV7Generator`, `AppError`, `Outcome`, `SearchText`, `Fmt`, `Navigator`, `AppContainer` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
| `:core:data` | *(None — pure Kotlin + coroutines commonMain)* | Repository interfaces, `FakeServer`, in-memory fakes, `DemoSeed` | Metadata/host compiled | Compiled & tested | Metadata compiled; iOS binary never built (no Mac) |
