# Changelog

All notable changes to **Pharmacy-App** are recorded in this file per T9.

## [Phase 2D-VERIFY] - 2026-12-13
### Changed
- `gradle/libs.versions.toml` & `desktopApp/build.gradle.kts`: added `app-version = "1.0.0"` to `[versions]` and updated `nativeDistributions.packageVersion` to `libs.versions.app.version.get()`; verified with `:desktopApp:compileKotlin` (exit `0`).
### Verified
- Executed JVM tests with `--rerun`: `:feat:client:jvmTest`, `:core:common:jvmTest`, `:core:design:jvmTest` (all exit `0`).
- Executed `:feat:client:compileCommonMainKotlinMetadata` (exit `0`).
- `:app:client:assembleDebug` exited `0` with `:app:client:assembleDebug UP-TO-DATE` (marked `NOT RUN` per strict rerun policy since `--rerun` was not passed).
- Executed Android lint with `--rerun` (all exit `0`, `0` errors, `0` informational):
  - `:app:pharm:lintDebug`: 0 errors, 5 warnings (`DataExtractionRules`, 2x `ObsoleteSdkInt`, 2x `MonochromeLauncherIcon`).
  - `:app:client:lintDebug`: 0 errors, 10 warnings (3x `AndroidGradlePluginVersion`, 2x `NewerVersionAvailable`, `DataExtractionRules`, 2x `ObsoleteSdkInt`, 2x `MonochromeLauncherIcon`).
  - `:app:admin:lintDebug`: 0 errors, 5 warnings (`DataExtractionRules`, 2x `ObsoleteSdkInt`, 2x `MonochromeLauncherIcon`).

## [Phase 2D] - 2026-12-13
### Added
- `:core:common`:
  - Pure `JsonEscaper` (`JsonEscaperTest` covering `\`, `"`, `\n`, `\r`, `\t`, `\b`, `\f`, control chars `< 0x20` as `\u00XX`).
  - Pure `ShortcutMap` (`ShortcutMapTest`: `Ctrl+F`, `Ctrl+N`, `F5`, `Esc`, `Ctrl+Enter`) and pure `WindowGeometry` (`WindowGeometryTest`: `1200x800` default, `960x640` minimum clamp, serialization).
  - `FilePicker.saveFile(...)` + `decodeUtf8BomTolerant(...)` (`FakeFilePicker.lastSavedFile`), plus `jvmMain` `FileKeyValueStore` (atomic temp+move `.properties` under `%APPDATA%\dotp-rx\pharm` / `~/.dotp-rx/pharm`, `FileKeyValueStoreTest`) and `DesktopFilePicker` (`java.awt.FileDialog` load/save).
- `:core:model`: `AuditAction.REACTIVATE_SUBSCRIPTION` (`reactivate_subscription`) and `EnumsTest` golden-list update.
- `:core:design`:
  - Pure `WindowSizeClass` (`COMPACT`/`MEDIUM`/`EXPANDED`, `WindowSizeClassTest`), `rememberWindowSizeClass()`, `AdaptiveNavScaffold` (`FloatingDock` / rail / sidebar with 40dp+ hover rows), `AdaptiveManagementContainer`, and `ThemeGallery` multi-width preview.
  - `LocalShortcutEvents` / `OnShortcutCommand` and `expect/actual PlatformVerticalScrollbar` (`VerticalScrollbar` in `jvmMain`; no-op in `androidMain` & `iosMain`).
- `:feat:pharm`:
  - Two-pane `OrdersInboxScreen` on `EXPANDED` preserving `selectedOrderId` inline while keeping route navigation on `COMPACT`/`MEDIUM`, centered `720.dp` management screens with `EXPANDED` table headers, `ExportDataScreen` `"Save as CSV…"` button (`export_save_as_cta`, `export_saved_feedback`), `PlatformVerticalScrollbar` + desktop shortcut bindings, `AdaptiveInboxTest`, and `jvmMain` `DesktopAlertPlayer`.
- `docs/windows.md`: JDK 21, WiX 3.x, `:desktopApp:run`/`packageMsi`/`packageExe` instructions, shortcuts, SmartScreen caveat, and open decisions.
### Changed
- `:core:data`: required explicit `ViewerContext` (`viewer.isPlatformAdmin`) on `PlatformRepository.setSubscription` and `recordManualPayment`, recorded `AuditAction.REACTIVATE_SUBSCRIPTION` on `SUSPENDED -> ACTIVE`, and escaped all free-text audit `metadataJson` payloads via `JsonEscaper`.
- `:core:design`: updated `PlatformBackHandler.jvm.kt` to handle unconsumed `Esc` key presses cleanly.
- `:desktopApp`: switched from `:shared` (`App()`) to `:feat:pharm` (`PharmApp`), wired `FileKeyValueStore`, `DesktopFilePicker`, `DesktopAlertPlayer`, `WindowGeometry` persistence (`1200x800` default, `960x640` min), localized `"Pharmacy"` title, `TargetFormat.Msi`/`Exe` (`perUserInstall = true`, `packageName = "Pharmacy"`), and `-Drx.debug=true` strictly on `:desktopApp:run`.
- `ARCHITECTURE.md`, `IOS_TODO.md`, and `docs/qa-checklist.md`: documented Phase 2D architecture, desktop `jvmMain` status, and unverified Windows QA checks.

## [Phase 2C-FIX] - 2026-12-12
### Added
- `:core:model`:
  - `AuditAction.SUSPEND_SUBSCRIPTION`, `SubscriptionRules` (`validateTransition` including `TRIAL/ACTIVE/GRACE -> SUSPENDED` with non-blank reason & `SUSPENDED -> ACTIVE` with future `validUntil`, `effectiveStatus`, `graceDeadline` with `DEFAULT_GRACE_DAYS = 7` / `graceUntil` override), and `SubscriptionRulesTest` covering all transition pairs and fixed-clock boundaries.
  - Pure `PlatformMetrics.compute(...)` (`PlatformMetricsSummary`, `PlatformPharmacyMetricRow`) calculating effective subscription counts, 24h/7d rolling order volumes, confirmed delivered sales (`OrderStatus.DELIVERED` + `PaymentStatus.CONFIRMED` only), and per-pharmacy rows, with `PlatformMetricsTest`.
- `:core:design`: `expect/actual plainTextClipEntry(text)` (`androidMain`, `jvmMain`, `iosMain`) supporting non-deprecated `LocalClipboard.setClipEntry(...)`.
- `:core:data`: `FakeServer.afterCreatePharmacyBeforeChildrenHook` and rollback atomicity + duplicate slug / active owner phone guards in `InMemoryPlatformRepository.createPharmacy`, plus atomicity & subscription transition tests in `PlatformAdminTest`.
### Changed
- `:core:data`: enforced `SubscriptionRules.validateTransition` (including `SUSPEND_SUBSCRIPTION` audit entry on suspension) inside `InMemoryPlatformRepository.setSubscription` and `recordManualPayment` (renewing `validUntil` past `now` on payment), and documented `DemoSeed.DEMO_OWNER_PHONE` + unified debug phone table in `DemoSeed.kt` and `ARCHITECTURE.md`.
- `:feat:admin`: wired `AdminDashboardViewModel` and `AdminDashboardScreen` to `PlatformMetrics.compute(...)`, split `AdminViewModelsTest` into 11 focused single-rule tests, and migrated `WhiteLabelHelperScreen` from deprecated `LocalClipboardManager` to `LocalClipboard`.
- `:feat:pharm`: migrated `ExportDataScreen` from deprecated `LocalClipboardManager` to `LocalClipboard`.
- `docs/qa-checklist.md` & `IOS_TODO.md`: updated Phase 2C-FIX QA matrix and `plainTextClipEntry` iOS ledger.

## [Phase 2C] - 2026-12-12
### Added
- `:core:model`:
  - `Pharmacy.acceptingOrders`, `closedMessageAr`, `closedMessageEn`, and `PharmacySettingsBounds` (`1..240` min timeouts).
  - Extended `Permission` / `Permissions` with `MANAGE_ZONES_COURIERS`, `VIEW_CUSTOMERS`, `VIEW_REPORTS`, `EXPORT_DATA`, `VIEW_AUDIT`.
  - Pure `PharmacyReports` rolling-window analytics (`LAST_24_HOURS`, `LAST_7_DAYS`, `LAST_30_DAYS`) plus `OrdersCsvExporter` & `ProductsCsvExporter` (`PharmacySettingsAndReportsTest`, `CsvExportersTest`).
- `:core:data`:
  - `PharmacyAnalyticsRepository` & `PlatformRepository` (cross-pharmacy pharmacies, subscriptions, customers, orders, audit log, manual payment recording, and pharmacy onboarding) implemented in `InMemoryRepositories` / `FakeServer`.
  - Seeded second demo pharmacy (`"صيدلية النور التجريبية"` / `"Al Nour Demo Pharmacy"`), demo `OWNER` (`+201000000002`), and platform admin (`+201000000000`).
  - Added `PharmacyManagement2CTest` and `PlatformAdminTest`.
- `:feat:pharm`: 9 management screens replacing the Phase 2B disabled rows via a permission-gated `Manage` hub (`DeliveryZonesScreen`, `CouriersScreen`, `StaffManagementScreen`, `PharmacySettingsScreen`, `CustomersListScreen`, `CustomerDetailScreen`, `AuditLogScreen`, `ReportsScreen`, `ExportDataScreen`) + ViewModels & `ManagementViewModelsTest`.
- `:feat:admin` KMP module (`commonMain` + `commonTest`) included in `settings.gradle.kts` and wired into `:app:admin`:
  - `AdminContainer`, `FakeAdminContainer`, `AdminRoutes`, ViewModels, 10 screens (`AdminSignInScreen`, `AdminDashboardScreen`, `PharmaciesListScreen`, `CreatePharmacyScreen`, `PharmacyDetailScreen`, `SubscriptionEditorScreen`, `AllOrdersScreen`, `AdminOrderDetailScreen`, `CrossCustomersScreen`, `PlatformAuditScreen`, `WhiteLabelHelperScreen`), and `AdminViewModelsTest`.
- `docs/qa-checklist.md`: Section 5 covering Phase 2C Pharmacy Management and Admin App scenarios (`UNTESTED`).
### Changed
- `:feat:client`: surfaced `Pharmacy.acceptingOrders == false` closed-store `InfoBanner` on Home & Cart and disabled order submission while closed (`CartViewModelTest`).
- `:app:admin`: wired `AdminApp(container, debugTools = BuildConfig.DEBUG)` with `SharedPreferencesKeyValueStore` and live `UserSettings` theming.
- `ARCHITECTURE.md` & `IOS_TODO.md`: documented Phase 2C modules, closed-pharmacy/staff/export invariants, rolling-window reporting open decision (`calendar-day reports need kotlinx-datetime`), and `:feat:admin` iOS metadata targets.

## [Phase 2B] - 2026-12-11
### Added
- `:core:model`: `Permission` enum and `Permissions` RBAC matrix (`OWNER`, `PHARMACIST`, `ASSISTANT`, `COURIER` + assigned-delivery checks) with exhaustive `PermissionsTest`.
- `:core:common`: `AdvanceableTimeProvider`, `PhoneValidator` (de-duplicated from feature modules), `KeyValueStore` (`InMemoryKeyValueStore` + Android `SharedPreferencesKeyValueStore`), `UserSettings`/`UserSettingsStore` (theme mode `SYSTEM`/`LIGHT`/`DARK`, font preference default `PLEX_ARABIC`, language placeholder), and `FilePicker`/`FakeFilePicker` with `UserSettingsTest`.
- `:core:data`: `OrderInboxSupport`, `ProductCsvParser` + `ProductCsvImporter`, `OrderRepository.observePayment(...)`, `FakeServer` enforcement of RBAC permissions (`AppError.Forbidden`), `HEALTH_DATA` consent-revoked order blocking, and `EDIT_ORDER_PRICING` audit metadata diffs; added `PermissionsEnforcementTest`, `CsvParserTest`, and `SubscriptionNonBlockingTest`.
- `:core:design`: Shared `CountdownBadge`, `OliveChoiceChip`, `SelectableOptionCard`, `UserPreferencesSection`, `PrescriptionPlaceholderCard`, `rememberIsDarkTheme`, and `toAppFontChoice` previewed in `ThemeGallery`.
- `:feat:pharm` KMP feature module (`commonMain` + `commonTest`) included in `settings.gradle.kts` and wired into `:app:pharm`:
  - `PharmContainer`, `FakePharmContainer`, `AlertPlayer`/`FakeAlertPlayer`, typed `@Immutable` `PharmRoute` + `PharmRouteCodec`, `PharmSignInViewModel`, `OrdersInboxViewModel`, `NewOrderAlertViewModel` (60s fake-clock snooze/re-alert), `OrderReviewViewModel`, `DispatchViewModel`, `DeliveryPaymentViewModel`, `ProductsViewModel` (editor + CSV preview/picker import), `PharmAccountViewModel`, 7 screens + foreground `NewOrderAlertOverlay`, 7 disabled `"Phase 2C"` management rows, and `debugTools`-gated `CustomerSimulatorSheet`.
  - Unit tests in `PharmFlowTest`.
- `:feat:client` Phase 2B leftovers: Saved Addresses CRUD (`AddressesViewModel` + `AddressesScreen`), immutable `HEALTH_DATA` consent revocation & re-grant blocking Cart & `FakeServer`, live `UserPreferencesSection` (`ThemeMode` & `FontPreference`), and `AddressesAndAccountTest`.
- `docs/qa-checklist.md`: Section 4 covering Phase 2B pharmacy screens, role checks, alert re-show, and client leftovers (`UNTESTED`).
### Changed
- `:app:client`, `:app:pharm`, `:app:admin`: wired `SharedPreferencesKeyValueStore(applicationContext)` into containers and applied live `UserSettings` (`ThemeModePreference`, `FontPreference`) inside `OliveMossTheme`.
- `ARCHITECTURE.md` & `IOS_TODO.md`: documented Phase 2B module status, RBAC rules, CSV import contract, `KeyValueStore`/`FilePicker`/`AlertPlayer` platform boundaries, and open decisions.

## [Phase 2A] - 2026-12-10
### Added
- `:core:common`: Pure Kotlin `Sha256` (`hex`, `digest`) with NIST test vectors and Arabic UTF-8 coverage (`Sha256Test`).
- `:core:design`:
  - Shared public UI kit composables (`OliveTopBar`, `PrimaryButton`, `SecondaryButton`, `TextAction`, `SearchField`, `ProductPlaceholderArt`, `ProductCard`, `QuantityStepper`, `PriceText`, `OrderStatusChip` covering all 10 `OrderStatus` values, `SectionHeader`, `FloatingDock`, `InfoBanner`, `EmptyState`, `ErrorState`, `LoadingState`, `ConfirmDialog`, `VerticalStepperTimeline`, `OliveListRow`) and pure vector `OliveIcons` (with `autoMirror = true` directional icons), plus updated `ThemeGallery`.
  - Navigation infrastructure: `StackNavigator` (implementing `Navigator`), `RouteCodec`, `rememberSavedNavigator`, RTL-aware `OliveNavHost`, and `expect/actual PlatformBackHandler` (`androidx.activity.compose.BackHandler` on Android, no-op on JVM and iOS).
  - Locale strings (`values/` + `values-ar/`) for UI kit actions and all 10 order statuses.
- `:feat:client` KMP feature module (`commonMain` + `commonTest`) included in `settings.gradle.kts`:
  - `ClientContainer`, `FakeClientContainer`, `AdvanceableTimeProvider`, `ClientCartStore`, `PrescriptionPicker` / `FakePrescriptionPicker`, `PhoneValidator`, typed `@Immutable` `ClientRoute` + `ClientRouteCodec`, ViewModels (`SignInViewModel`, `ConsentViewModel`, `HomeViewModel`, `SearchViewModel`, `ProductDetailsViewModel`, `CartViewModel`, `OrdersViewModel`, `OrderTrackingViewModel`, `AccountViewModel`), 9 localized EN/AR screens citing Stitch `code.html` references, and `debugTools`-gated `PharmacySimulatorSheet`.
  - 5 `commonTest` suites: `CartViewModelTest`, `CheckoutTest`, `OrderTrackingTest`, `SearchTest`, `ConsentTest`.
- `docs/qa-checklist.md`: Section 3 listing all 9 Phase 2A client screens (`UNTESTED`).
### Changed
- `:core:design/build.gradle.kts`: depends on `:core:model`, `:core:common`, and `androidx.activity.compose` (`androidMain`).
- `:app:client`: `buildFeatures { buildConfig = true }`, added `:feat:client` dependency, and simplified `MainActivity` to delegate solely to `OliveMossTheme { ClientApp(container = container, debugTools = BuildConfig.DEBUG) }`.
- `ARCHITECTURE.md` & `IOS_TODO.md`: documented Phase 2A navigation/state architecture, `rememberSaveable` bounds, `PlatformBackHandler` / `PrescriptionPicker` iOS status, and release R8 stripping caveat for `debugTools`.

## [Phase 1D-3] - 2026-12-10
### Added
- `:probe:api24` check `10b. TLS chain`: opens HTTPS connections with a custom `X509TrustManager` (delegating to the platform default trust manager) for `["supabase.com", "www.google.com", "github.com"]` plus optional `SUPABASE_PROJECT_HOST`, printing every certificate's `subject`, `issuer`, `notBefore`, `notAfter`, `sigAlg`, and `SHA-256` fingerprint along with `PASS`/`FAIL` even when trust validation fails.
### Changed
- **minSdk 24 -> 30 (Android 11):** Final owner decision updating `android-minSdk = "30"` in `gradle/libs.versions.toml` (dropping Android 7–10) after the TLS trust-anchor failure to `supabase.com` on an API 24 emulator (probe checks 10–11). Core library desugaring stays enabled for now and is noted as likely removable later (`minSdk >= 26`).
- Updated `README.md`, `ARCHITECTURE.md` (T1 table, decision record, probe table, desugaring cleanup note, and Cloudflare CA rotation risk note), `docs/probe-api24.md`, `docs/qa-checklist.md`, and `:probe:api24` UI strings/manifest label for `minSdk = 30` while retaining the historical `:probe:api24` module name.

## [Phase 1D-2] - 2026-12-10
### Added
- Three Android application shells replacing `:androidApp`:
  - `:app:client` (`app/client`, `applicationId = "dev.dotp.rx.client[.<slug>]"`, `ClientContainer`)
  - `:app:pharm` (`app/pharm`, `applicationId = "dev.dotp.rx.pharm"`, `PharmContainer`)
  - `:app:admin` (`app/admin`, `applicationId = "dev.dotp.rx.admin"`, `AdminContainer`)
  - Each enables `isCoreLibraryDesugaringEnabled = true` (`desugar_jdk_libs:2.1.5`), `minSdk = 24`, `allowBackup="false"`, `supportsRtl="true"`, `usesCleartextTraffic="false"`, zero permissions, live `"Fake data check"` (product count + order counts via `observeProjection`), and button to open `ThemeGallery()`.
- Minimal white-label & external release signing hooks for `:app:client`: `pharmacies/demo/brand.properties`, `-Ppharmacy=<slug>` resource/id configuration, and optional `RX_KEYSTORE_DIR` release `signingConfig`.
- `:probe:api24` checks 10 (`HttpsURLConnection` TLS handshake to `supabase.com`, `www.google.com`, `github.com`) and 11 (`HttpClient(OkHttp)` GET `https://supabase.com`).
- Documentation: `docs/white-label.md`, `docs/signing.md`, and `docs/qa-checklist.md`.
### Changed
- `settings.gradle.kts` replaces `:androidApp` with `:app:client`, `:app:pharm`, `:app:admin`.
- `docs/probe-api24.md` and `ARCHITECTURE.md` updated for Phase 1D-2 modules, white-label/signing scope, and current API 24 probe status (x86 emulator checks 1–8 PASS with real TLS/WebSocket/ARM caveats).
### Removed
- `:androidApp` module and `androidApp/` directory.

## [Phase 1D-1] - 2026-12-10
### Added
- Non-shipping diagnostic Android module `:probe:api24` (`applicationId = "dev.dotp.rx.probe"`, `minSdk = 24`) with Compose UI (`MainActivity.kt`), `Run checks` (9 checks, 15s timeout each on `Dispatchers.IO`), device ABI/SDK/model header, and `Copy report` clipboard export.
- `gradle/libs.versions.toml` probe-only coordinates verified from Maven Central / Google Maven POMs: `supabase-kt` BOM + `auth-kt`, `postgrest-kt`, `realtime-kt`, `storage-kt` (`3.9.0`), `io.ktor:ktor-client-okhttp:3.6.0`, `com.powersync:core:1.16.2`, and `com.android.tools:desugar_jdk_libs:2.1.5` (`isCoreLibraryDesugaringEnabled = true`).
- `docs/probe-api24.md` run instructions, check interpretation guide, and device results table template.
### Changed
- `settings.gradle.kts` includes `:probe:api24`.
- `LICENSES.md` updated with verified POM licenses for all Phase 1D-1 probe dependencies and transitive AARs (`powersync-sqlite-core:0.5.4`, `sqlite-bundled-android:2.7.1`).
- `ARCHITECTURE.md` updated with Phase 1D-1 probe section and empty device results table (no API 24 compatibility claim made prior to device run).

## [Phase 1C-2] - 2026-12-10
### Added
- `:core:common`: `Outcome<out T>` (`Success`, `Failure(AppError)`, `map`, `flatMap`, `getOrNull`, `outcome { }`) + `OutcomeTest`; `SearchText.normalize` (lowercase Latin, strip Arabic tashkeel `U+064B..U+0652` and tatweel `U+0640`, unify `أ إ آ -> ا`, `ى -> ي`, `ة -> ه`, `پ -> ب`, convert Arabic-Indic & Eastern Arabic-Indic digits to ASCII, collapse whitespace, trim).
- `:core:data` KMP module (`commonMain`, `commonTest`; `android`, `jvm`, `iosArm64`, `iosSimulatorArm64`):
  - 14 repository interfaces (`AuthRepository`, `PharmacyRepository`, `StaffRepository`, `CustomerRepository`, `AddressRepository`, `CatalogRepository`, `DeliveryZoneRepository`, `CourierRepository`, `OrderRepository`, `PrescriptionRepository`, `AuditRepository`, `ConsentRepository`, `SubscriptionRepository`, `PushTokenRepository`), `Session`, `ViewerContext`, `StorageService`, and `PushService`.
  - Deterministic `FakeServer` (injected `TimeProvider`, seeded `UuidV7Generator`, `Mutex`-serialized commands, per-pharmacy sequential `"RX-0001"` order numbers, monotonic `serverSeq` & `serverRecordedAt`, and `runExpiryJob()`), `InMemory*` repositories, `FakeDataModule`, and `DemoSeed` (1 demo pharmacy, 3 delivery zones, 2 staff, 1 courier, 1 customer + address, and 30 drugs with Arabic/English names and DEMO placeholder prices).
  - 5 `:core:data` `commonTest` suites: `TenantIsolationTest`, `OrderLifecycleTest`, `OrderExpiryTest`, `AuditAndPrescriptionTest`, and `CatalogSearchTest`.
- `:core:model`: 3 new `OrderStateMachineTest` cases covering client-clock skew immunity, unsynced `expiresAt` preservation, and `hasConfirmableItem = false` denial.
### Changed
- `:core:model`: `OrderEvent.serverRecordedAt` added so `OrderStateMachine.reduce()` derives `expiresAt` solely from server timestamps (preserving previous `expiresAt` when `null`); `hasConfirmableItem` made required in `reduce()`; `Pharmacy.init` enforces `require(id == pharmacyId)`.
- `:core:common`: `AppError` updated to a `sealed class : Exception(message, cause)` so `outcome { }` catches thrown `AppError` instances cleanly.
- `gradle/libs.versions.toml`: added `kotlinx-coroutines-core` and `kotlinx-coroutines-test` catalog entries referencing existing `kotlinx-coroutines = "1.11.0"`.
- `settings.gradle.kts` includes `:core:data`.
- `ARCHITECTURE.md` updated for Phase 1C-2, admin prescription `reason` audit rules, and open customer auth decision before Phase 3; `IOS_TODO.md` updated with `:core:data`.

## [Phase 1C-1] - 2026-12-10
### Added
- `:core:model` KMP module (`commonMain`, `commonTest`; Kotlin stdlib only) with 12 stable `lowercase_snake` enums (`OrderStatus`, `Actor`, `PaymentMethod`, `PaymentStatus`, `SaleUnitType`, `SubscriptionStatus`, `ItemAvailability`, `CustomerDecision`, `StaffRole`, `ConsentType`, `AuditAction`, `OrderEventKind`), all 17 sync-ready domain entities (`Entities.kt`), pure overflow-checked piastre arithmetic (`MoneyMath.kt`), and deterministic `OrderStateMachine.kt` (`decide`, `decidePayment`, `expiresAtFor`, `reduce` with `OrderConflict` surfacing).
- `:core:common` KMP module (`commonMain`, `commonTest`; zero dependency on `:core:model`) with `TimeProvider` (`SystemTimeProvider`, `FixedTimeProvider`), RFC 9562 `UuidV7Generator`, `AppError`, `Fmt` (Latin & Arabic-Indic piastre formatting with `EGP`/`ج.م`), `Navigator` + `Route` marker, and `AppContainer` marker.
- `commonTest` suites: `OrderStateMachineTest` (330 status transitions, 48 payment transitions, guards, `expiresAtFor`, 100x shuffle determinism, offline conflict surfacing, duplicate event idempotency), `MoneyMathTest`, `EnumsTest`, `UuidV7Test`, and `FmtTest`.
### Changed
- `settings.gradle.kts` includes `:core:model` and `:core:common`.
- `ARCHITECTURE.md` section 6 replaced with exact status/payment transition tables, 3 recorded decisions, and open decisions (`Actor.ADMIN`); Roadmap split into `1C-1` (`:core:model` + `:core:common`) and `1C-2` (`:core:data`).
- `IOS_TODO.md` updated with `:core:model` and `:core:common`.

## [Phase 1B-2] - 2026-12-10
### Added
- `:core:design` KMP module (`android`, `jvm`, `iosArm64`, `iosSimulatorArm64`) with `packageOfResClass = "dev.dotp.rx.core.design.resources"`.
- Olive Moss Material 3 design system in `dev.dotp.rx.core.design`: `OliveTokens.kt` (exact Light/Dark palettes, spacing, shapes, elevation, motion, type scale cited to `olive_moss_reference_3_design_system.md`), `OliveTypography.kt` (bundled static TTF resolution + `tnum`), `OliveTheme.kt` (`OliveMossTheme` with white-label override slot), and `ThemeGallery.kt` (Light/Dark, LTR/RTL, and font switcher without restart).
- Verified static TTF fonts (`sfnt=00010000`, non-variable): `ibm_plex_sans_arabic_{regular,medium,semibold,bold}.ttf`, `plus_jakarta_sans_{regular,medium,semibold,bold}.ttf`, `spline_sans_mono_{regular,medium}.ttf`.
- Compose string resources in `values/strings.xml` (English) and `values-ar/strings.xml` (Arabic).
- `OliveTokensTest` in `:core:design:commonTest` verifying palette hexes, spacing, shapes, and typography scale tokens.
### Changed
- `shared/build.gradle.kts` and `shared/.../App.kt` wired to `:core:design` (`ThemeGallery()`).
- `desktopApp/.../main.kt` window sized to `1100.dp x 720.dp` (title `"Rx"`).
- `.gitignore` appended with `*.base64`, `debug.keystore*`, `*.pem`, `*.pfx`.
### Removed
- Unused demo files: `shared/src/commonMain/kotlin/dev/dotp/rx/Greeting.kt`, `shared/src/commonMain/kotlin/dev/dotp/rx/GreetingUtil.kt`, `shared/src/commonMain/composeResources/drawable/compose-multiplatform.xml`.
### Blocked
- Static TTFs for `Cairo` (`cairo_{regular,medium,semibold,bold}.ttf`) are unavailable upstream (only variable font `Cairo[slnt,wght].ttf` is published); `AppFontChoice.CAIRO` falls back to system `SansSerif`.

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

