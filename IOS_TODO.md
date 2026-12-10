# iOS Readiness & `expect/actual` Ledger (T3)

**Status (2026-12-10):** the wizard iOS app (`iosApp/`) uses shared Compose UI (`ComposeView` -> `MainViewController`). It has **never been built** (no Mac). `iosArm64()` / `iosSimulatorArm64()` are declared in `shared/build.gradle.kts`.

Per condition **T3**:
- `kotlin.native.ignoreDisabledTargets=true`: add to `gradle.properties` only if Gradle sync on Windows complains about the iOS targets (not added speculatively).
- All shared modules declare `iosArm64()` and `iosSimulatorArm64()`.
- Every phase must pass `:module:compileCommonMainKotlinMetadata` to prevent Android/JVM-only APIs from leaking into `commonMain`.
- No `:ios:app` module is created until a macOS host with Xcode is available.

## Uncompiled `expect/actual` Implementations

| Module | `expect` Declaration | Purpose | `androidMain` Status | `jvmMain` Status | `iosMain` Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| *(None yet — Phase 1B-0 has no module code)* | — | — | — | — | — |
