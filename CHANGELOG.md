# Changelog

All notable changes to **Pharmacy-App** are recorded in this file per T9.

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

### Pending / Blocked for Phase 1B
- Official KMP wizard baseline (`gradle/libs.versions.toml` and root Gradle scripts) not yet present in repository.
- Unfilled placeholders: `Q1 root package` (`<PREFIX>`) and `T1(c) Android Studio version` (`<STUDIO VERSION>`).
