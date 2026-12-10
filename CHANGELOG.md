# Changelog

All notable changes to **Pharmacy-App** are recorded in this file per T9.

## [Phase 1B-1] - 2026-12-10 (identity revised to dev.dotp.rx)
### Changed
- KMP wizard baseline moved from `KotlinProject/` to the repo root (androidApp, desktopApp, shared, iosApp, gradle, wrapper). Packages renamed `org.example.project` -> `dev.dotp.rx`; `rootProject.name` = `Rx`; iOS bundle id `dev.dotp.rx`. **NOT COMPILED** (verified by the user's Android Studio sync).
- `ARCHITECTURE.md`: version table now copied from the wizard files; unverified claims listed; Console API links corrected; `requireInstaPayBeforePrep` requires `CONFIRMED`; staff may move `AWAITING_CUSTOMER -> UNDER_REVIEW`; offline-ordering test required.
- `.gitignore`: wizard rules merged into the root file (secret rules kept).
### Removed
- Leftover React/Vite files (`.env.example`, `index.html`, `tsconfig.json`, `vite.config.ts`, `src/`), `KotlinProject/` wrapper folder.
- Kept: `package.json` preview shim and `metadata.json`.

## [Phase 1B-0] - 2026-12-08
### Added
- `ARCHITECTURE.md` with confirmed toolchain rules, module dependency graph, `Navigator` abstraction, white-label architecture, T5 domain revisions, T6 pure state machine, T7 roadmap, and verified Olive Moss tokens/screens.
- Extracted `neighborhood_pharmacy_android_apps.zip` into `docs/design/stitch_neighborhood_pharmacy_android_app/` (`olive_moss_reference_3_design_system.md` + 6 client + 6 pharmacist `code.html` screens).
- `IOS_TODO.md` to track iOS targets, `expect/actual` declarations, and uncompiled iOS `actual` implementations (T3).
- `LICENSES.md` to record third-party POM licenses as dependencies are added (T8).
- `.gitignore` rules for keystores, `local.properties`, `secrets/`, `.env`, and Gradle/KMP build artifacts (T8).

### Removed
- React/Vite starter template files (`index.html`, `package.json`, `tsconfig.json`, `vite.config.ts`, `bun.lock`, `.env.example`, `src/*`) and `neighborhood_pharmacy_android_apps.zip` (post-extraction).
- *(Preview shim)* Added a minimal zero-dependency `package.json` so AI Studio's web preview runner (`bun install` / port 3000) exits cleanly; remove on local KMP repo sync.

