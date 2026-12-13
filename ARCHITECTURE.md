# Architecture — Pharmacy-App (KMP)

> **Phase:** 2D (Adaptive Layout + `:desktopApp` Windows Pharmacy Desktop Shell on Fakes + Phase 2C-FIX Carry-Overs)
> **Root Path (Windows):** `C:\dev\rx` (`< 40` chars, R8)
> **Repository:** `Pharmacy-App`
> **Root Package:** `dev.dotp.rx`

---

## 1. T1 Toolchain & Version Table

> **Baseline Rule (T1):** Versions come from the official KMP wizard project (generated 2026-12-10, committed as `7fdd9a4`). Any deviation requires pasted evidence. Values below are copied from the files named in the last column, not from memory.

**Identity (decided 2026-12-10, revised same day from com.leaf.rx to the owner-chosen prefix `dev.dotp`):** `applicationId` / base package `dev.dotp.rx`, `rootProject.name = "Rx"`, iOS bundle id `dev.dotp.rx`. Ownership of the `dotp.dev` domain and availability of `dev.dotp` under Google's package-name registration are **NOT VERIFIED**. White-label pharmacy apps will use `dev.dotp.rx.<slug>`.

| Item | Value | Source file |
| :--- | :--- | :--- |
| **Android Gradle Plugin** | `9.3.1` | `gradle/libs.versions.toml` |
| **Kotlin** | `2.5.0` | `gradle/libs.versions.toml` |
| **Compose Multiplatform** | `1.13.0` (Material3 `1.13.0`) | `gradle/libs.versions.toml` |
| **kotlinx-coroutines** | `1.11.0` | `gradle/libs.versions.toml` |
| **androidx activity / lifecycle** | `1.13.0` / `2.11.1` | `gradle/libs.versions.toml` |
| **compileSdk** | `37`, minor `1` (i.e. 37.1) | `gradle/libs.versions.toml` |
| **targetSdk** | `37` | `gradle/libs.versions.toml` |
| **minSdk** | `30` (`Android 11`; final owner decision replacing Android 7–10 after API 24 emulator TLS trust-anchor failure to `supabase.com`, probe checks 10–11) | `gradle/libs.versions.toml` |
| **Gradle** | `9.9.3` | `gradle/wrapper/gradle-wrapper.properties` |
| **JDK toolchain** | `21` (Azul, resolved by foojay) | `gradle/gradle-daemon-jvm.properties` |
| **Java/Kotlin bytecode target** | `11` | `app/*/build.gradle.kts` and `shared/build.gradle.kts` |

**Unverified claims & cleanup notes:**
- Android Studio "Rabbit 3" <-> AGP `9.3.1` compatibility: **NOT VERIFIED**; the user confirms by Gradle sync.
- The earlier claim that Compose Multiplatform 1.13 *requires* minSdk 24 is **NOT VERIFIED**; JetBrains' compatibility page lists API 21. The wizard defaulted to `24`, and the final Phase 1D-3 owner decision raised `minSdk` to `30` (`Android 11`), dropping Android 7–10.
- Earlier notes about Kotlin/AGP/Gradle compatibility caps and "CMP 1.13 targets Kotlin 2.4.20" conflict with the wizard's Kotlin `2.5.0`; they are removed. The wizard's combination is the baseline until sync proves otherwise.
- Core library desugaring (`desugar_jdk_libs:2.1.5`) remains enabled in `:probe:api24`, `:app:client`, `:app:pharm`, and `:app:admin` (`isCoreLibraryDesugaringEnabled = true`) for now; since `minSdk >= 26`, desugaring is likely removable as a later cleanup.
- The wizard's single `androidApp` module was replaced in Phase 1D-2 by `:app:client`, `:app:pharm`, and `:app:admin`. `desktopApp`, `shared`, and `iosApp` remain.

---

## 2. Core Architectural Decisions & Rejected Alternatives

| Decision | Chosen Approach | Rejected Alternatives & Why |
| :--- | :--- | :--- |
| **Shared Code & Platform Boundary (R1, T3)** | `commonMain` default; platform APIs behind interfaces or `expect/actual` in `androidMain`, `jvmMain` (desktop), `iosMain`. `kotlin.native.ignoreDisabledTargets=true`; iOS targets declared in shared modules; `compileCommonMainKotlinMetadata` enforced every phase; `IOS_TODO.md` tracks all uncompiled iOS `actual`s. No `:ios:app` module until a Mac is available. | Keeping Android-only libraries (`Room`, `Hilt`, `Retrofit`, `Glide`, `Firebase`) or deferring iOS target declarations — rejected because it breaks `commonMain` safety and causes costly rewrites when adding Windows Desktop and iOS. |
| **Dependency Injection (R4)** | Manual DI via one `AppContainer` interface per app entry (`ClientContainer`, `PharmContainer`, `AdminContainer` or shared sub-containers). | `Koin` / `Hilt` / `Kotlin-Inject` — rejected (`Hilt` is Android-only; extra DI framework adds reflection/KSP complexity without need for 3 focused apps). |
| **Data & Offline Sync Strategy (R5, Q6)** | Repository interfaces (`Flow` reads, `suspend` writes) + in-memory fakes in Phase 1D/2; `supabase-kt` (`3.9.0`, MIT) in Phase 3; `PowerSync` (`1.16.2`, Apache-2.0) in Phase 5. Both pinned in `libs.versions.toml` only in Phase 1B; exercised via non-shipping compat probe `:probe:api24` in Phase 1D. | Hand-rolling a custom Ktor 3 Supabase Auth/Realtime client — rejected (`Q2`: maintenance burden for Auth/Realtime); wiring SQLite/PowerSync in Phase 1 — rejected (R5: keep data interfaces DB-agnostic first). |
| **API 30+ + `supabase-kt` Strategy (Q2, Phase 1D-3 Decision)** | Final owner decision sets `minSdk = 30` (Android 11; Android 7–10 no longer supported) after API 24 emulator TLS trust-anchor failure to `supabase.com` in checks 10–11. Core library desugaring (`desugar_jdk_libs:2.1.5`) stays enabled for now and is likely removable as a later cleanup now that `minSdk >= 26`. | Keeping Android 7–10 (`minSdk 24/25`) or bundling custom trust roots — rejected by final owner decision setting `minSdk = 30`. |
| **Navigation Abstraction (T4, Phase 2A)** | App-owned `Navigator` interface (`:core:common`) implemented by `StackNavigator` + `OliveNavHost` + `rememberSavedNavigator` in `:core:design` using typed `@Immutable` `Route` classes, primitive `RouteCodec` string serialization for `rememberSaveable` (only compact string args survive process death; large state stays in repositories/ViewModels), RTL-aware horizontal slide/fade transitions, and `expect/actual PlatformBackHandler` (`androidx.activity.compose.BackHandler` on Android; no-op on JVM/iOS since CMP 1.13 deprecated `ui-backhandler` in favor of unbundled `navigationevent-compose`). | Calling external navigation libraries (`navigation-compose` / `navigation3`) or raw `SnapshotStateList` inside `:feat:*` screens — keeps feature modules decoupled from the host back-stack implementation. |
| **Arabic Typography Selection (Q3)** | Bundle both OFL-1.1 candidates (**IBM Plex Sans Arabic** and **Cairo**) in `:core:design` Theme Gallery for device review on phone; remove the losing font family before production. | Picking one blind without inspecting `"ج.م"`, Arabic-Indic digits (`٠–٩`), and `tnum` alignment on a physical Android screen. |
| **White-Label Mechanism (T4)** | `pharmacies/<slug>/` folder (`brand.properties` + `res/` overlay) injected via Gradle `-Ppharmacy=<slug>` (default `demo`), generating `BrandConfig` (`tenantId`, brand colors, app name, icons) reusable by **both `:app:client` and `:app:pharm`**. | Duplicating source modules per pharmacy or runtime remote-only branding without per-tenant `applicationId`/launcher icon/signing key isolation. |

---

## 3. Module Plan & Dependency Graph (T4, R8)

- `:core:model` (`commonMain`, `commonTest`): Sync-ready domain entities, enums (stable string codes including `SUSPEND_SUBSCRIPTION`, `REACTIVATE_SUBSCRIPTION`), pure order state machine, `SubscriptionRules`, `PlatformMetrics`, piastre math, RBAC `Permission`/`Permissions` matrix, `PharmacySettingsBounds` (`1..240` min), rolling-window `PharmacyReports`, and RFC-4180 `OrdersCsvExporter` / `ProductsCsvExporter`. **No dependencies.**
- `:core:common` (`commonMain`, `androidMain`, `jvmMain`, `iosMain`, `commonTest`): `AppContainer` base contract, `Navigator` interface, `Clock`/`TimeProvider` (including `AdvanceableTimeProvider`), `UuidV7`, `Fmt` (money/numbers/dates/phone), `PhoneValidator`, `Sha256`, `JsonEscaper`, `KeyValueStore` (`InMemoryKeyValueStore`, Android `SharedPreferencesKeyValueStore`, Desktop `FileKeyValueStore`) + `UserSettings`/`UserSettingsStore`, `FilePicker` (`FakeFilePicker`, Desktop `DesktopFilePicker` open/save-as with BOM-tolerant decode), `ShortcutMap`, `WindowGeometry`, coroutine dispatchers, `AppError`, `Outcome`, `SearchText`. **Has NO dependency on `:core:model` (T4).**
- `:core:data` (`commonMain`, `commonTest`): Repository interfaces (`Flow`/`suspend` including `PharmacyAnalyticsRepository` and `PlatformRepository`), Auth/Storage/Push/Audit interfaces, deterministic `FakeServer`/in-memory fakes enforcing `Permissions`, closed-pharmacy guards, `HEALTH_DATA` consent blocks, `SubscriptionRules` + `ViewerContext.isPlatformAdmin` enforcement, atomic `createPharmacy`, `JsonEscaper`-escaped `AuditEntry.metadataJson`, and `DemoSeed` (2 demo pharmacies + `OWNER` + `PLATFORM_ADMIN_PHONE`). Depends on `:core:model`, `:core:common`.
- `:core:design` (`commonMain`, `androidMain`, `jvmMain`, `iosMain`): Olive Moss M3 theme + white-label override slot, Arabic fonts (`IBM Plex Sans Arabic` + `Cairo` fallback), Compose string resources (`values/` + `values-ar/`), mirrored `OliveIcons`, `WindowSizeClass` (`COMPACT`/`MEDIUM`/`EXPANDED`) + `AdaptiveNavScaffold` + `AdaptiveManagementContainer`, `StackNavigator`/`OliveNavHost`/`PlatformBackHandler` (`BackHandler` on Android, `Esc` post-processor on JVM), `PlatformVerticalScrollbar` (`VerticalScrollbar` on JVM, no-op on mobile), `plainTextClipEntry`, `LocalShortcutEvents`/`OnShortcutCommand`, shared UI kit, and `ThemeGallery`. Depends on `:core:common`, `:core:model`.
- `:feat:client` (`commonMain`, `commonTest`): Client ordering flow on fakes (`ClientContainer`, `FakeClientContainer`, `PrescriptionPicker`/`FakePrescriptionPicker`, `ClientCartStore`, `ClientRoutes`, `ViewModel` + immutable `UiState`/`StateFlow`/`Channel`, 10 screens including closed-pharmacy notice/submit block, Saved Addresses CRUD + Consent revocation/re-grant + live theme/font preferences + debug-gated `PharmacySimulatorSheet`). Depends on `:core:model`, `:core:common`, `:core:data`, `:core:design`. **Zero cross-feature dependencies.**
- `:feat:pharm` (`commonMain`, `commonTest`, `jvmMain`): Pharmacy staff & courier flow on fakes (`PharmContainer`, `FakePharmContainer`, `AlertPlayer`/`FakeAlertPlayer`/`DesktopAlertPlayer`, `PharmRoutes`, adaptive two-pane inbox on `EXPANDED`, centered `720dp` management containers with table headers, desktop vertical scrollbars & keyboard shortcut hooks, 16 screens + foreground alert overlay + debug-gated `CustomerSimulatorSheet`). Depends on `:core:model`, `:core:common`, `:core:data`, `:core:design`. **Zero cross-feature dependencies.**
- `:feat:admin` (`commonMain`, `commonTest`): Platform operator & white-label helper app on fakes (`AdminContainer`, `FakeAdminContainer`, `AdminRoutes`, 10 screens: Sign-In, Dashboard KPIs, Pharmacies Directory, Create Pharmacy Onboarding, Pharmacy Detail, Subscription & Manual Payment Editor, Cross-Pharmacy Orders Explorer, Audited Order Detail with mandatory Rx reason dialog, Cross-Pharmacy Customers Lookup, Platform Audit Log Viewer, and White-Label `brand.properties` + `BrandConfig` Generator). Depends on `:core:model`, `:core:common`, `:core:data`, `:core:design`. **Zero cross-feature dependencies.**
- `:app:client`, `:app:pharm`, `:app:admin`: Android application shells (`:app:client` -> `ClientApp`, `:app:pharm` -> `PharmApp`, `:app:admin` -> `AdminApp`, all wired with `SharedPreferencesKeyValueStore` + `OliveMossTheme(UserSettings)`).
- `:desktopApp` (`jvmMain`): **Pharmacy Windows desktop shell** reusing `:feat:pharm` (`PharmApp`) with `FakePharmContainer`, `FileKeyValueStore` (`%APPDATA%\dotp-rx\pharm` / `~/.dotp-rx/pharm`), `DesktopFilePicker`, `DesktopAlertPlayer`, persisted `WindowGeometry` (`1200x800` default, `960x640` min), keyboard shortcut dispatch, and `jpackage` MSI/EXE packaging config (see `docs/windows.md`).
- `:shared` (`commonMain`, `androidMain`, `jvmMain`, `iosArm64`, `iosSimulatorArm64`): Shared UI shell entry kept for `iosApp` (`ThemeGallery`).
- `:probe:api24` (`androidMain`): Phase 1D non-shipping compat probe module (`dev.dotp.rx.probe`, historical name retained; builds against `minSdk = 30`).

```text
:app:client  ──► :feat:client ──┐
:app:pharm   ──► :feat:pharm  ──┼──► :core:design ──┬──► :core:common
:desktopApp  ──► :feat:pharm  ──┤                   ├──► :core:model
:app:admin   ──► :feat:admin  ──┴──► :core:data  ───┘
```

---

## 4. White-Label & Signing / Google Verification Policy (T4, T8)

- **Application ID Rule:**
  - `:app:client`: `dev.dotp.rx.client` + `""` (when `applicationIdSuffix` is empty, e.g. `-Ppharmacy=demo` or omitted) or `".<slug>"` (when `applicationIdSuffix=<slug>`).
  - `:app:pharm`: fixed `dev.dotp.rx.pharm`.
  - `:app:admin`: fixed `dev.dotp.rx.admin`.
- **Phase 1D-2 White-Label Scope Done (`:app:client` only) vs Deferred:**
  - **Done in 1D-2 (`docs/white-label.md`):** `pharmacies/demo/brand.properties` (`slug`, `appNameAr`, `appNameEn`, `applicationIdSuffix`, `primaryHex=#576532`), Gradle `-Ppharmacy=<slug>` resolution (default `demo`), dynamic `applicationId` & `versionNameSuffix = "-$slug"`, generated `values/strings.xml` + `values-ar/strings.xml` `app_name` resource overlay, and optional external release signing via `RX_KEYSTORE_DIR`.
  - **Deferred:** Injecting `primaryHex` into `OliveBrandOverride` theme slots (Phase 2/6), per-tenant launcher icon/splash asset overlays (Phase 6), and branded `:app:pharm` builds (if requested).
- **Signing & Secrets (`docs/signing.md`, T8):** Never commit `.jks`/`.keystore`, `local.properties`, `secrets/`, `.env`, `*.base64`, `*.pem`, `*.pfx`, or Supabase `service_role` keys. Only the public Supabase `anon` key may ship in client/desktop builds. Release signing in `:app:client` is active **only** when `RX_KEYSTORE_DIR` and `<RX_KEYSTORE_DIR>/<applicationId>.properties` + keystore exist on the build machine; otherwise release builds succeed unsigned (`signingConfig = null`).
- **Google Android Developer Verification:** Every distributed `applicationId` and its signing SHA-256 must be registered in Google Play Console / Android Developer Console. Programmatic registration is documented in the Android Developer Console API (`CreateAndroidPackage`, `POST /v1/developerAccounts/{id}/androidPackages`, base endpoint `https://androiddeveloperconsole.googleapis.com`): <https://developer.android.com/developer-verification/guides/developer-console-api> (reference: <https://developer.android.com/developer-verification/reference/developer-console-api>). The endpoint host/path shown here was not on the guide page and is **NOT VERIFIED**.

---

## 5. Domain Model & Reserved Future Hooks (T5)

All synced entities carry: `id: String` (client UUIDv7), `pharmacyId: String`, `createdAt: Instant`, `updatedAt: Instant`, `deletedAt: Instant? = null`, stable enum string codes, money as `Long` minor units (piastres).

### Domain Updates Applied in T5
- **`Order`:** `orderNumber: String?` is nullable and **server-assigned** (per-pharmacy sequence); UI displays a deterministic local short reference (derived from `id` suffix) until synced.
- **`Product`:** Adds `barcode: String?`, `strength: String?`, `dosageForm: String?`, `manufacturer: String?`, `activeIngredient: String?`.
- **`ProductUnit`** *(replaces embedded `SaleUnit`)*: Synced first-class entity (`id`, `pharmacyId`, `productId`, `unitType: SaleUnitType` [`box`, `strip`, `tablet`], `unitsPerPack: Int`, `pricePiastres: Long`, `isSellable: Boolean`, `createdAt`, `updatedAt`, `deletedAt`).
- **`DeliveryZone`:** First-class synced entity (`id`, `pharmacyId`, `nameAr`, `nameEn`, `feePiastres: Long`, `minOrderPiastres: Long`, `estimatedMinutes: Int`, `isActive: Boolean`, `polygonOrCodesJson: String?`, `createdAt`, `updatedAt`, `deletedAt`).
- **`Customer`:** Adds `authUserId: String?` (links one authenticated person across multiple pharmacies later without breaking per-pharmacy tenant rows).
- **`Prescription`:** Adds `retainUntil: Instant` (retention expiry); files stored in **private storage bucket only** (short-lived signed URLs, never public URLs).
- **`AuditEntry`:** Append-only (`createdAt` only, no `updatedAt`/`deletedAt`; `AuditRepository` exposes `observe` and `record` only); logs **pharmacist, staff, AND admin** views/edits (`VIEW_PRESCRIPTION`, `VIEW_CUSTOMER`, `ADMIN_VIEW_ORDER`, `EDIT_ORDER_PRICING`, `CONFIRM_PAYMENT`). Platform-admin access to a prescription requires a non-blank `reason` recorded in `metadataJson`, and returns `Forbidden` when omitted.
- **`Consent`:** Stores `textHash: String` (SHA-256 of accepted legal text) and `locale: String` (`"ar"`/`"en"`) alongside `policyVersion`, `consentType`, `granted`, `grantedAt`, `revokedAt`.
- **`Subscription`:** (`id`, `pharmacyId`, `plan: String`, `pricePiastres: Long`, `status: SubscriptionStatus`, `validUntil: Instant`, `graceUntil: Instant?`, `createdAt`, `updatedAt`, `deletedAt`). **Invariant:** Subscription status may restrict new platform features/orders per commercial rules, but **never blocks a pharmacy from reading/exporting its own records**.
- **`Pharmacy` timeouts & payment guard:** `answerTimeoutMinutes: Int = 15`, `customerConfirmTimeoutMinutes: Int = 30`, `requireInstaPayBeforePrep: Boolean = false`. `Pharmacy.pharmacyId` duplicates `Pharmacy.id` (enforced by `require(id == pharmacyId)`) so every synced entity carries `pharmacyId` uniformly.

### Reserved Future Architecture Notes (Must Not Be Blocked)
1. **Stock Batches & Lot/Expiry Inventory:** `ProductUnit` and `OrderItem` keep `productId` + `unitType` decoupled from stock quantity; later `StockBatch(id, pharmacyId, productId, lotNumber, expiresOn, qtyBaseUnits)` and `OrderItemBatchAllocation(orderItemId, batchId, qtyBaseUnits)` attach without altering `Product` or `OrderItem` IDs.
2. **In-Store POS Sales:** `Order` / `Payment` / `ProductUnit` model supports an additive `OrderChannel` (`app`, `pos`) and `CashDrawerSession` later without changing existing order pricing/payment tables.
3. **Egyptian E-Receipt (ETA / Tax Authority):** `Order` + `OrderItem` + `Payment` already store minor-unit totals and snapshots; additive `ReceiptRecord(orderId, etaUuid, qrPayload, submittedAt)` attaches cleanly as a separate entity.
4. **Drug Track-and-Trace (EDA / GS1 DataMatrix):** `Product.barcode` plus future `SerialUnit(batchId, gtin, serialNumber)` / scan events on `OrderItemBatchAllocation` attach cleanly without refactoring `Product`, `ProductUnit`, or `OrderItem`.

---

## 6. Pure Order State Machine (T6)

Implemented as a pure, deterministic state machine and reducer in `:core:model` (`commonMain`, `OrderStateMachine.kt`) with zero I/O and zero clock reads.

### Status Transitions (`OrderStateMachine.decide`)

Anything not listed below is **DENIED** (with specific `DenyReason`: `TERMINAL_STATE`, `SELF_TRANSITION`, `INVALID_TRANSITION`, `CUSTOMER_CANCEL_TOO_LATE`, `EXPIRED_SYSTEM_ONLY`, `ACTOR_NOT_ALLOWED`, `NO_CONFIRMABLE_ITEMS`, `INSTAPAY_CONFIRMATION_REQUIRED`, `PAYMENT_NOT_CONFIRMED`).

| From | To | Allowed Actor(s) | Guard |
| :--- | :--- | :--- | :--- |
| `init` (`null`) | `SENT` | `CUSTOMER` | — |
| `SENT` | `UNDER_REVIEW` | `STAFF` | — |
| `SENT` | `REJECTED` | `STAFF` | — |
| `SENT` | `CANCELLED_BY_CUSTOMER` | `CUSTOMER` | — |
| `SENT` | `EXPIRED` | `SYSTEM` | — |
| `UNDER_REVIEW` | `AWAITING_CUSTOMER` | `STAFF` | Order has `>= 1` item with `AVAILABLE` or `ALTERNATIVE_PROPOSED` |
| `UNDER_REVIEW` | `REJECTED` | `STAFF` | — |
| `UNDER_REVIEW` | `CANCELLED_BY_CUSTOMER` | `CUSTOMER` | — |
| `UNDER_REVIEW` | `EXPIRED` | `SYSTEM` | — |
| `AWAITING_CUSTOMER` | `PREPARING` | `CUSTOMER` | If `policy.requireInstaPayBeforePrep && paymentMethod == INSTAPAY`, `paymentStatus == CONFIRMED` |
| `AWAITING_CUSTOMER` | `UNDER_REVIEW` | `CUSTOMER`, `STAFF` | — |
| `AWAITING_CUSTOMER` | `CANCELLED_BY_CUSTOMER` | `CUSTOMER` | — |
| `AWAITING_CUSTOMER` | `CANCELLED_BY_PHARMACY` | `STAFF` | — |
| `AWAITING_CUSTOMER` | `EXPIRED` | `SYSTEM` | — |
| `PREPARING` | `OUT_FOR_DELIVERY` | `STAFF` | — |
| `PREPARING` | `CANCELLED_BY_PHARMACY` | `STAFF` | — |
| `OUT_FOR_DELIVERY` | `DELIVERED` | `STAFF` | `paymentStatus == CONFIRMED` |
| `OUT_FOR_DELIVERY` | `CANCELLED_BY_PHARMACY` | `STAFF` | — |

Terminal states (`DELIVERED`, `REJECTED`, `CANCELLED_BY_CUSTOMER`, `CANCELLED_BY_PHARMACY`, `EXPIRED`) accept no further status transitions. `EXPIRED` is strictly `SYSTEM`-only.

### Payment Transitions (`OrderStateMachine.decidePayment`)

| From | To | Allowed Actor(s) | Notes |
| :--- | :--- | :--- | :--- |
| `PENDING` | `SUBMITTED` | `CUSTOMER` | Customer submits InstaPay proof/reference |
| `SUBMITTED` | `CONFIRMED` | `STAFF` | Staff confirms InstaPay receipt |
| `SUBMITTED` | `REJECTED` | `STAFF` | Staff rejects invalid proof/reference |
| `REJECTED` | `SUBMITTED` | `CUSTOMER` | Customer resubmits payment proof |
| `PENDING` | `CONFIRMED` | `STAFF` | Staff/courier confirms cash collected |

### Expiry & Deterministic Event Reduction
- **`expiresAtFor(status, enteredAt, policy)`:** `SENT -> enteredAt + answerTimeoutMinutes` (default `15`), `UNDER_REVIEW -> enteredAt + answerTimeoutMinutes`, `AWAITING_CUSTOMER -> enteredAt + customerConfirmTimeoutMinutes` (default `30`), every other status -> `null`. In `reduce()`, `expiresAt` is derived **exclusively from `event.serverRecordedAt`** when non-null (unsynced events with `serverRecordedAt == null` leave `expiresAt` unchanged and never trust client `occurredAt`); the machine never reads a clock and never generates `EXPIRED` itself.
- **`reduce(events, policy, initialPaymentMethod, hasConfirmableItem)`:** `hasConfirmableItem: Boolean` is a **required parameter** (no default value), and Phase 3 server/database triggers must independently enforce `>= 1` confirmable item when moving `UNDER_REVIEW -> AWAITING_CUSTOMER`. `reduce()` deduplicates by `event.id`, sorts by `(serverSeq ascending nulls last, occurredAt ascending, id ascending)`, and applies valid `STATUS_CHANGE` / `PAYMENT_CHANGE` events. Any event whose `from*` state does not match the current reduced state or fails a transition/guard is **not applied** and is recorded in `OrderProjection.conflicts` (`OrderConflict`) with its reason—never silently dropped.

### Architectural Decisions Recorded in Phase 1C-1 & 1C-2
1. **No customer cancel after `PREPARING`:** Customers may cancel while `SENT`, `UNDER_REVIEW`, or `AWAITING_CUSTOMER`; once `PREPARING` or `OUT_FOR_DELIVERY` begins, customer cancellation is denied (`CUSTOMER_CANCEL_TOO_LATE`) and cancellation requires staff (`CANCELLED_BY_PHARMACY`).
2. **`UNDER_REVIEW` timeout:** `UNDER_REVIEW` shares `answerTimeoutMinutes` (default `15`) with `SENT` and recomputes `expiresAt` on entry (including when `AWAITING_CUSTOMER` re-opens to `UNDER_REVIEW`).
3. **`REJECTED` vs `CANCELLED_BY_PHARMACY`:** Staff declines an unconfirmed order in `SENT` or `UNDER_REVIEW` via `REJECTED`; once a quote has reached `AWAITING_CUSTOMER`, `PREPARING`, or `OUT_FOR_DELIVERY`, staff termination uses `CANCELLED_BY_PHARMACY`.
4. **Server-only `expiresAt` & Mandatory Admin Audit Reason (1C-2):** Client `occurredAt` never drives `expiresAt`; server `serverRecordedAt` (set by Postgres/FakeServer) is the sole source. Platform-admin prescription access requires a non-blank `reason` and always appends an immutable `AuditEntry`.

### Open Decisions
- **`Actor.ADMIN` not modelled yet:** Platform owner (`Admin` app) actions directly on orders/disputes (if any beyond audited read-only oversight) remain unmodelled until Phase 2/Admin workflows are specified.
- **Customer authentication method and SMS cost (decide before Phase 3):** In-memory `AuthRepository` simulates phone + OTP; production Phase 3 must finalize phone OTP provider / SMS cost vs alternative sign-in methods for Egyptian users.

---

## 7. Phase Roadmap (T7)

1. **1B-0 & 1B-1:** Baseline cleanup, repo hygiene, `ARCHITECTURE.md`, T1 table, wizard relocation to repo root, and `dev.dotp.rx` identity rename.
2. **1B-2:** `:core:design` module + Olive Moss M3 theme + bundled static fonts (`IBM Plex Sans Arabic`, `Plus Jakarta Sans`, `Spline Sans Mono`; `Cairo` blocked/fallback) + interactive `ThemeGallery` + `desktopApp` `1100x720 dp` window + `OliveTokensTest`.
3. **1C-1:** `:core:model` (enums, 17 entities, `MoneyMath`, `OrderStateMachine`, `commonTest`) + `:core:common` (`TimeProvider`, `UuidV7Generator`, `AppError`, `Fmt`, `Navigator`, `AppContainer`, `commonTest`).
4. **1C-2:** `:core:model` reducer fixes (`serverRecordedAt`, required `hasConfirmableItem`, `Pharmacy` invariant), `:core:common` (`Outcome`, `SearchText`), `:core:data` repository interfaces + `StorageService`/`PushService` + deterministic `FakeServer`/in-memory fakes + `DemoSeed` (30 Egyptian drugs) + 5 `commonTest` suites.
5. **1D-1:** Non-shipping `:probe:api24` Android app (`supabase-kt:3.9.0`, `PowerSync:1.16.2`, `Ktor OkHttp:3.6.0`, `desugar_jdk_libs:2.1.5`).
6. **1D-2:** Replaced `:androidApp` with three Android app shells (`:app:client`, `:app:pharm`, `:app:admin`), added minimal white-label & external signing hooks for `:app:client`, added `:probe:api24` TLS & OkHttp checks 10–11, and initialized `docs/qa-checklist.md`.
7. **1D-3:** Final decision raising `android-minSdk` `24 -> 30` (`Android 11`, dropping Android 7–10) after API 24 emulator TLS trust-anchor failure to `supabase.com` (checks 10–11), adding `:probe:api24` check `10b. TLS chain` (full `X509TrustManager` cert-chain capture & SHA-256 fingerprint logging), noting desugaring cleanup eligibility (`minSdk >= 26`), and recording the Cloudflare CA rotation risk policy.
8. **2A:** Shared UI kit + `StackNavigator`/`OliveNavHost`/`PlatformBackHandler` in `:core:design`, `Sha256` in `:core:common`, and `:feat:client` customer ordering flow on fakes wired into `:app:client`.
9. **2B:** Pure RBAC `Permission`/`Permissions` (`:core:model` + `:core:data` enforcement), `KeyValueStore`/`SharedPreferencesKeyValueStore`/`UserSettings`, `FilePicker`, `ProductCsvParser`/`ProductCsvImporter`, `:feat:pharm` 8-screen pharmacy & courier flow + foreground new-order alert overlay wired into `:app:pharm`, plus `:feat:client` Saved Addresses CRUD, immutable `HEALTH_DATA` consent revocation/re-grant blocking orders, and live theme/font settings.
10. **2C & 2C-FIX:** Pharmacy management screens (`:feat:pharm`), `:feat:admin` + `:app:admin` platform admin app, `SubscriptionRules`, atomic `createPharmacy`, and `PlatformMetrics`.
11. **2D (current):** Adaptive layout (`WindowSizeClass`, `AdaptiveNavScaffold`, `AdaptiveManagementContainer`, two-pane inbox on `EXPANDED`), carry-over security/audit hardening (`ViewerContext` required on subscription/payment mutations, `AuditAction.REACTIVATE_SUBSCRIPTION`, `JsonEscaper` across all audit JSON), and `:desktopApp` Windows Pharmacy desktop shell (`FileKeyValueStore`, `DesktopFilePicker`, `DesktopAlertPlayer`, `PlatformVerticalScrollbar`, `PlatformBackHandler` Esc, `ShortcutMap`, `WindowGeometry`, MSI/EXE packaging DSL).
12. **3:** Supabase integration (Auth, Postgres RLS, Realtime, Storage, server `orderNumber` & `expiresAt` triggers).
13. **4:** Push & alerts (FCM on Android, Realtime listener + sound/vibration/notification channel on Android & Desktop, battery-optimization guidance, delivery reliability test) -> **Pilot launch**.
14. **5:** PowerSync offline-first SQLite sync.
15. **6:** Multi-tenant white-label release automation + iOS build & Xcode verification on macOS.

### Phase 2A & 2B Architecture Notes & Open Decisions
- **State & DI Pattern:** Every screen binds an `androidx.lifecycle.ViewModel` exposing an immutable `StateFlow<UiState>` collected via `collectAsStateWithLifecycle()`, with one-shot navigation/toast feedback via `Channel` (`receiveAsFlow()`). Manual DI uses `ClientContainer` (`FakeClientContainer`) and `PharmContainer` (`FakePharmContainer`) passed into `ClientApp` / `PharmApp` with `debugTools = BuildConfig.DEBUG`.
- **Navigation & Saveable Limits:** `rememberSavedNavigator` persists only compact primitive strings produced by `ClientRouteCodec` / `PharmRouteCodec` inside Android's `rememberSaveable` bundle; transient cart contents and server entities live in stores/repositories.
- **Permissions Matrix (`:core:model` + `:core:data`):** `Permissions.allows(role, permission)` grants everything to `OWNER`; grants `PHARMACIST` everything except `MANAGE_STAFF`, `MANAGE_SUBSCRIPTION`, and `EDIT_PHARMACY_SETTINGS`; limits `ASSISTANT` to `VIEW_ORDERS`, `REVIEW_ORDER`, `PREPARE_AND_DISPATCH`, and `VIEW_PRODUCTS` (blocking `EDIT_PRICES`, `CONFIRM_PAYMENT`, and `VIEW_PRESCRIPTION_IMAGES`); and limits `COURIER` to `VIEW_ASSIGNED_DELIVERIES` and `MARK_DELIVERED` only on orders assigned to that courier (`Permissions.allowsAssignedDeliveryAction`). `FakeServer` enforces every rule and returns `Outcome.Failure(AppError.Forbidden)`.
- **CSV Price-List Contract (`ProductCsvParser` in `:core:data`):** RFC-4180 style header validation requiring exact columns `name_ar,name_en,barcode,strength,dosage_form,manufacturer,active_ingredient,requires_prescription,unit_type,units_per_pack,price_egp`; validates non-blank `name_ar`/`name_en`, valid `SaleUnitType`, positive integer `units_per_pack`, valid EGP price (`<= 2` decimal places via integer piastres, normalized Arabic-Indic digits), and duplicate barcode detection against both existing catalog products and earlier CSV rows. `ProductCsvImporter` upserts only parsed valid rows without aborting on row-level errors.
- **Consent Revocation & Legal Templates:** Terms, Privacy, and Health Data texts (`policyVersion = "0.1-template"`, hashed via `Sha256.hex`) are placeholders labeled `TEMPLATE - NOT LEGAL ADVICE` requiring legal sign-off before pilot launch. Revoking a consent appends a new immutable `Consent(granted = false, revokedAt = now)` row (never mutating past rows), and both `CartViewModel` and `FakeServer` block new order creation with `AppError.Forbidden` when the latest `HEALTH_DATA` consent is revoked until a new `granted = true` row is recorded.
- **Open Decisions Remaining for Phase 2C / 3 / 4:**
  - Maps SDK / external map intent handling (`"Open in maps"` in Cart & Dispatch stays disabled until chosen).
  - Runtime in-app language switching (`UserSettings.preferredLanguage` defaults to `"system"` and `UserPreferencesSection` shows `"Language: Follows device settings"` until runtime locale override across Compose Resources is enabled).
  - Real `PrescriptionPicker` and `FilePicker` platform implementations (Android `ActivityResultContracts`, iOS `PHPicker`/`UIDocumentPicker`, Desktop file chooser) plus `.xlsx` spreadsheet import if desired beyond `.csv`.
  - Real foreground alert sound/vibration/notification channels (`AlertPlayer` currently uses `FakeAlertPlayer` in `:feat:pharm`; Android/Desktop/iOS playback & wake behavior slated for Phase 4).
  - Debug simulator stripping: `PharmacySimulatorSheet` and `CustomerSimulatorSheet` are guarded by `debugTools = BuildConfig.DEBUG` and nullable container simulator interfaces, which does **not** guarantee R8 dead-code elimination while release `isMinifyEnabled = false`; split debug/release source sets or enable R8 minification before shipping release APKs.

### Phase 2C & 2C-FIX Architecture Notes & Open Decisions
- **Pharmacy Closure & Staff Invariants (`:core:model` + `:core:data`):** `Pharmacy.acceptingOrders` (with optional Arabic/English closure messages) is enforced in `FakeServer.createOrder` (`AppError.Forbidden`) and surfaced via `InfoBanner` + disabled checkout submit in `:feat:client`. `PharmacySettingsBounds` clamps `answerTimeoutMinutes` and `customerConfirmTimeoutMinutes` to `1..240`. Staff mutations forbid deactivating oneself or removing/demoting the last active `OWNER`.
- **Subscription Rules & Non-Blocking Export (`:core:model` + `:core:data`):** `SubscriptionRules` validates transitions (`TRIAL -> ACTIVE`, `ACTIVE -> GRACE`, `GRACE -> ACTIVE`, `TRIAL/ACTIVE/GRACE -> SUSPENDED` with non-blank reason written as `SUSPEND_SUBSCRIPTION` audit entry, `SUSPENDED -> ACTIVE` only with `validUntil > now`, `any -> EXPIRED` only if `now > validUntil + graceDays` or explicit `graceUntil`, `EXPIRED -> ACTIVE` only with `validUntil > now`; same-status metadata/date edits remain allowed) and computes pure `effectiveStatus(subscription, now)`. Enforced in `PlatformRepository.setSubscription` and `recordManualPayment`. `EXPORT_DATA` (`OrdersCsvExporter`, `ProductsCsvExporter`) remains permitted to `OWNER` even when status is `EXPIRED`, recording an append-only `EXPORT_DATA` `AuditEntry`.
- **Atomic Onboarding (`:core:data`):** `InMemoryPlatformRepository.createPharmacy` validates unique `slug` and unique active owner phone, snapshots state flows under `FakeServer.mutex`, and rolls back `Pharmacy`, `StaffUser`, `DeliveryZone`, and `Subscription` atomically on failure.
- **Rolling Report Windows & Platform Metrics (`:core:model`):** `PharmacyReports.compute(...)` computes per-pharmacy analytics and `PlatformMetrics.compute(...)` computes cross-pharmacy metrics (effective subscription counts, 24h/7d orders, delivered sales counting ONLY `paymentStatus == CONFIRMED`, per-pharmacy rows) over rolling intervals relative to `TimeProvider.now()`.
- **Admin App & Cross-Pharmacy Auditing (`:feat:admin` + `:core:data`):** Platform admin access (`PLATFORM_ADMIN_PHONE = "+201000000000"`) operates through `PlatformRepository`. Inspecting an order appends `ADMIN_VIEW_ORDER`; inspecting a prescription requires a non-blank `reason` and appends `VIEW_PRESCRIPTION`; opening a customer profile appends `VIEW_CUSTOMER`.
- **Debug Demo Accounts & `DEMO_OWNER_PHONE` (`DemoSeed.kt`, OTP = `"123456"`):**
  `DemoSeed.DEMO_OWNER_PHONE` (`+201000000002`, `"م. نهى الشريف"`) belongs to **Pharmacy 1 (`"amal-demo"` / `"صيدلية الأمل التجريبية"` / `"Demo Pharmacy"`)** as `StaffRole.OWNER`.

  | Phone | Pharmacy | Role / Type | Display Name | App / Notes |
  | :--- | :--- | :--- | :--- | :--- |
  | `+201000000000` | Platform-wide | Platform Admin | Platform Admin | `:app:admin` (`DemoSeed.PLATFORM_ADMIN_PHONE`) |
  | `+201000000001` | `amal-demo` (Pharmacy 1) | Store contact *(not a login)* | صيدلية الأمل التجريبية | Store profile only |
  | `+201000000002` | `amal-demo` (Pharmacy 1) | `OWNER` | م. نهى الشريف | `:app:pharm` (`DemoSeed.DEMO_OWNER_PHONE`) |
  | `+201000000010` | `amal-demo` (Pharmacy 1) | `PHARMACIST` | د. كريم منصور | `:app:pharm` |
  | `+201000000011` | `amal-demo` (Pharmacy 1) | `ASSISTANT` | أحمد سامي | `:app:pharm` |
  | `+201000000020` | `amal-demo` (Pharmacy 1) | `COURIER` + `Courier` | محمود حسن | `:app:pharm` |
  | `+201000000099` | `amal-demo` (Pharmacy 1) | `Customer` | سارة علي | `:app:client` |
  | `+201000000003` | `al-nour` (Pharmacy 2) | Store contact *(not a login)* | صيدلية النور التجريبية | Store profile only |
  | `+201000000030` | `al-nour` (Pharmacy 2) | `OWNER` | د. منى عبد الله | `:app:pharm` |
  | `+201000000031` | `al-nour` (Pharmacy 2) | `Courier` | سائق صيدلية النور | Unlinked dispatch courier |
  | `+201000000098` | `al-nour` (Pharmacy 2) | `Customer` | طارق محمود | Seeded second-tenant customer |

- **Open Decision Recorded (Phase 2C):** `"calendar-day reports need kotlinx-datetime"` — current analytics use rolling 24h / 7x24h / 30x24h durations from `TimeProvider.now()`; calendar-day / local Cairo timezone bucketing requires adding `kotlinx-datetime` when server/analytics specs are finalized in Phase 3+.

### Phase 2D Architecture Notes & Open Decisions (`docs/windows.md`)
- **Audit Hardening & Escaping (`:core:common`, `:core:model`, `:core:data`):** `PlatformRepository.setSubscription` and `recordManualPayment` require an explicit `ViewerContext` and return `AppError.Forbidden` without mutating state unless `viewer.isPlatformAdmin`. `AuditAction.REACTIVATE_SUBSCRIPTION` is recorded on `SUSPENDED -> ACTIVE`. All free-text audit `metadataJson` payloads escape strings via pure `JsonEscaper.escapeStringContent(...)`.
- **Adaptive Layout (`:core:design` + `:feat:pharm`):** `WindowSizeClass` classifies `COMPACT` (`< 600dp`), `MEDIUM` (`600..839dp`), and `EXPANDED` (`>= 840dp`). `AdaptiveNavScaffold` renders `FloatingDock` on `COMPACT`, a `80dp` `NavigationRail` on `MEDIUM`, and a `240dp` sidebar with `40dp+` hoverable rows on `EXPANDED`. On `EXPANDED`, `OrdersInboxScreen` presents a master/detail split using inline selection (`OrdersInboxViewModel.selectOrder`) without pushing a detail route; management screens center inside `AdaptiveManagementContainer(maxWidth = 720.dp)` with table headers on `EXPANDED`.
- **Windows Pharmacy Desktop Shell (`:desktopApp` + `jvmMain` drivers):** `:desktopApp` wires `PharmApp` to `FileKeyValueStore` (`%APPDATA%\dotp-rx\pharm\settings.properties` on Windows, `~/.dotp-rx/pharm/settings.properties` elsewhere, atomic writes), `DesktopFilePicker` (AWT `FileDialog` open with UTF-8 BOM tolerance + save-as CSV without BOM), `DesktopAlertPlayer` (beep + `SystemTray`, headless-safe, unverified on Windows host), `PlatformBackHandler` (`Esc` key post-processor), `PlatformVerticalScrollbar`, `WindowGeometry` (`1200x800` default, `960x640` min), and `ShortcutMap` (`Ctrl+F`, `Ctrl+N`, `F5`, `Esc`, `Ctrl+Enter`). Debug tools (`-Drx.debug=true`) are enabled solely on `:desktopApp:run`.
- **Open Decisions:** Authenticode installer signing, auto-update mechanism, `.ico` icon asset for Windows MSI/EXE, and Windows-host runtime QA (`docs/windows.md`).

### Phase 1D-1..1D-3 Probe (`:probe:api24`)
- **Purpose:** Throwaway Android diagnostic APK (`applicationId = "dev.dotp.rx.probe"`, module name `:probe:api24` kept historically, currently targeting `minSdk = 30` / Android 11) to collect runtime evidence for `supabase-kt:3.9.0`, `PowerSync:1.16.2`, `Ktor OkHttp:3.6.0`, and `desugar_jdk_libs:2.1.5`. Never referenced by shipping modules. See `docs/probe-api24.md`.
- **Static build observation (Linux build host):** All `supabase-kt:3.9.0` AARs declared `minSdkVersion="23"`, PowerSync `core-android`/`common-android:1.16.2` declared `minSdkVersion="24"`, and `powersync-sqlite-core:0.5.4` declared `minSdkVersion="21"`, so `manifest-merger` passed without `tools:overrideLibrary` under both `minSdk 24` and `minSdk 30`.
- **Known risk:** The certificate authority behind Supabase's API can change (Cloudflare serves the HTTP APIs and rotates CAs), so TLS must be re-tested on the oldest supported Android (`minSdk = 30`) whenever the Supabase project is created or its domain changes.
- **Probe Results So Far:**
  - **API 24 x86 Emulator (Historical):** Checks **1–8 returned `PASS`** (with Checks 5–6 exercising `"https://example.invalid"` only), Check **9 returned `SKIP`**, and Checks **10–11 failed due to a TLS trust-anchor failure to `supabase.com`**. That failure prompted the final Phase 1D-3 owner decision to raise `minSdk` to `30` (`Android 11`, dropping Android 7–10).
  - **API 30 Runtime Status (`docs/qa-checklist.md`):** Execution of Checks 1–11 and `10b. TLS chain` on **Android 11 (API 30)** emulators and **physical ARM API 30 hardware** remains **UNTESTED** (including real TLS chain behavior on API 30).

| # | Check | Expected Category | Historical API 24 x86 Emulator | API 30 Emulator / Physical ARM (`UNTESTED`) |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Desugaring (`java.time` & `Optional`) | `PASS` (desugared) / `FAIL` (`NoClassDefFoundError`/`NoSuchMethodError`) | `PASS` | `UNTESTED` |
| 2 | `kotlin.time` & `Flow` collect | `PASS` / `FAIL` (stdlib/coroutine runtime error) | `PASS` | `UNTESTED` |
| 3 | Create `SupabaseClient` (4 plugins) | `PASS` / `FAIL` (init linkage error) | `PASS` | `UNTESTED` |
| 4 | Ktor `OkHttp` engine | `PASS` / `FAIL` (engine/TLS linkage error) | `PASS` | `UNTESTED` |
| 5 | Supabase Auth network failure handling | `PASS` (handled error vs `example.invalid` only) / `FAIL` (`LinkageError`) | `PASS` (no real TLS) | `UNTESTED` |
| 6 | Supabase Realtime placeholder connect | `PASS` (handled error vs `example.invalid` only) / `FAIL` (`LinkageError`) | `PASS` (no real WebSocket) | `UNTESTED` |
| 7 | PowerSync DB write/read/watch/close | `PASS` / `FAIL` (SQLite/PowerSync error) | `PASS` | `UNTESTED` |
| 8 | PowerSync native SQLite core load | `PASS` / `FAIL` (`UnsatisfiedLinkError`) | `PASS` | `UNTESTED` |
| 9 | `kotlinx.serialization` round trip | `SKIP` (plugin not applied/required in probe) | `SKIP` | `UNTESTED` |
| 10 | TLS handshake (`HttpsURLConnection`) | `PASS` (3 hosts) / `FAIL` (TLS/cert error) | `FAIL` (trust anchor failure on `supabase.com`) | `UNTESTED` |
| 10b | TLS chain (`X509TrustManager` capture) | `PASS`/`FAIL` + full cert chain printed for every host | *(added in 1D-3)* | `UNTESTED` |
| 11 | OkHttp (`Ktor engine`) GET `https://supabase.com` | `PASS` (HTTP response) / `FAIL` (TLS/OkHttp error) | `FAIL` (trust anchor failure on `supabase.com`) | `UNTESTED` |

---

## 8. Verified Olive Moss Design System (`docs/design/`)

Extracted from `docs/design/stitch_neighborhood_pharmacy_android_app/olive_moss_reference_3_design_system.md` and the 12 `code.html` screens:

- **Color Roles (Light / Dark):**
  - Brand Primary: `#576532` (`onPrimary: #FFFFFF`, `primaryContainer: #6C7C42`) in light; `#B9C98A` (`onPrimary: #283310`, `primaryContainer: #3F4D1E`) in dark. White-label `:app:client` (and optional `:app:pharm`) swaps `primary`/`primaryContainer` per tenant.
  - Brand Charcoal Dock / Inverse Surface: `#1B1E16` (`inverseOnSurface: #F3F4F0`).
  - Neutrals (Light): `background/surface: #FFFFFF`, `surfaceContainerLow: #F3F4F0`, `surfaceContainer: #ECEEE8`, `surfaceContainerHigh: #E4E7DF`, `surfaceContainerHighest: #DCE0D6`, `secondaryContainer: #E5EBD6`, `outline: #707467`, `outlineVariant: #DCE0D6`.
  - Neutrals (Dark): `background/surface: #12140F`, `surfaceContainerLow: #1B1E16`, `surfaceContainer: #21251B`, `surfaceContainerHigh: #2B3024`, `surfaceContainerHighest: #363B2D`, `onSurface: #E4E6DF`, `outline: #8E9285`.
  - Semantics: `success: #236B36` (`successContainer: #D6F0DC`), `tertiary: #7A4200` (`tertiaryContainer: #FFE4C6`), `error: #BA1A1A` (`errorContainer: #FFDAD6`).
- **Typography & Layout Rules:**
  - Design spec uses **Plus Jakarta Sans** (Latin headings/UI) and **Spline Sans Mono** (tabular EGP figures/badges); for Arabic-first KMP (Q3), we bundle both **IBM Plex Sans Arabic** and **Cairo** (OFL-1.1) in `:core:design` Theme Gallery for phone selection, with `tnum` tabular numerals on prices/IDs.
  - Spacing: `4dp` base grid, `20dp` page margins, `16dp–24dp` section gaps, `48dp–56dp` minimum touch targets.
  - Shapes: `8dp` (`sm`), `12dp` (`md`, thumbnails/inputs), `16dp` (`lg`, medicine cards), `20dp` (`xl`, hero banners), pill `9999dp` (`full`, CTAs/category filters/search/charcoal dock).
- **Fonts (Phase 1B-2 Status):** Bundled verified static TTFs (`sfnt=00010000`, non-variable) in `core/design/src/commonMain/composeResources/font/`: **IBM Plex Sans Arabic** (`Regular`, `Medium`, `SemiBold`, `Bold`), **Plus Jakarta Sans** (`Regular`, `Medium`, `SemiBold`, `Bold`), and **Spline Sans Mono** (`Regular`, `Medium`), paired with `tnum` tabular numerals on numeric/price styles. **Cairo** static TTFs (`cairo_{regular,medium,semibold,bold}.ttf`) are **BLOCKED** upstream (only variable `Cairo[slnt,wght].ttf` is distributed); `AppFontChoice.CAIRO` falls back to system `FontFamily.SansSerif` until static weights are obtained.
- **Open Item — Runtime In-App Language Switching:** In Phase 1B-2, Compose Multiplatform string resources (`values/strings.xml`, `values-ar/strings.xml`) follow the OS/system locale while `ThemeGallery` toggles `LayoutDirection` (`LTR`/`RTL`), Light/Dark theme, and font family at runtime without restart. Full in-app locale override (`ar` <-> `en` independent of system locale) remains an open item for Phase 1D/2.
- **12 Reference Screens Extracted:**
  - **Client (6):** `olive_1._sign_up`, `olive_2._home`, `olive_3._search_results`, `olive_4._cart`, `olive_5._pharmacist_reply`, `olive_6._order_tracking`.
  - **Pharmacist (6):** `olive_pharmacist_1._orders`, `olive_pharmacist_2._new_order_alert`, `olive_pharmacist_3._order_review`, `olive_pharmacist_4._dispatch`, `olive_pharmacist_5._delivery_payment`, `olive_pharmacist_6._products`.

