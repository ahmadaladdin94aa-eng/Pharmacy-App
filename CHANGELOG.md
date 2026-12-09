# Changelog

All notable changes to **Pharmacy-App** are recorded in this file per T9.

## [Phase 1B-0] - 2026-12-08
### Added
- `ARCHITECTURE.md` with confirmed toolchain rules, module dependency graph, `Navigator` abstraction, white-label architecture, T5 domain revisions, T6 pure state machine, and T7 roadmap.
- `IOS_TODO.md` to track iOS targets, `expect/actual` declarations, and uncompiled iOS `actual` implementations (T3).
- `LICENSES.md` to record third-party POM licenses as dependencies are added (T8).
- `.gitignore` rules for keystores, `local.properties`, `secrets/`, `.env`, and Gradle/KMP build artifacts (T8).

### Removed
- React/Vite starter template files (`index.html`, `package.json`, `tsconfig.json`, `vite.config.ts`, `bun.lock`, `.env.example`, `src/*`).

### Pending / Blocked in Phase 1B-0
- Official KMP wizard baseline (`gradle/libs.versions.toml` and root Gradle scripts) not yet present in repository.
- Design archive not yet present to extract into `docs/design/`.
- Unfilled placeholders: `Q1 root package` (`<PREFIX>`) and `T1(c) Android Studio version` (`<STUDIO VERSION>`).
