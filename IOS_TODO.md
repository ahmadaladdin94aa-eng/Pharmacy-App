# iOS Readiness & `expect/actual` Ledger (T3)

Per condition **T3**:
- `kotlin.native.ignoreDisabledTargets=true` must be enabled in `gradle.properties` when KMP modules are created.
- All shared modules declare `iosArm64()` and `iosSimulatorArm64()`.
- Every phase must pass `:module:compileCommonMainKotlinMetadata` to prevent Android/JVM-only APIs from leaking into `commonMain`.
- No `:ios:app` module is created until a macOS host with Xcode is available.

## Uncompiled `expect/actual` Implementations

| Module | `expect` Declaration | Purpose | `androidMain` Status | `jvmMain` Status | `iosMain` Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| *(None yet — Phase 1B-0 has no module code)* | — | — | — | — | — |
