# Architecture — Pharmacy-App (KMP)

> **Phase:** 1B-2 (`:core:design` + Olive Moss Theme + Theme Gallery)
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
| **minSdk** | `24` (project requirement R3; also the wizard default) | `gradle/libs.versions.toml` |
| **Gradle** | `9.9.3` | `gradle/wrapper/gradle-wrapper.properties` |
| **JDK toolchain** | `21` (Azul, resolved by foojay) | `gradle/gradle-daemon-jvm.properties` |
| **Java/Kotlin bytecode target** | `11` | `androidApp/` and `shared/build.gradle.kts` |

**Unverified claims (do not rely on them):**
- Android Studio "Rabbit 3" <-> AGP `9.3.1` compatibility: **NOT VERIFIED**; the user confirms by Gradle sync.
- The earlier claim that Compose Multiplatform 1.13 *requires* minSdk 24 is **NOT VERIFIED**; JetBrains' compatibility page lists API 21. The wizard sets 24, and we need 24 regardless.
- Earlier notes about Kotlin/AGP/Gradle compatibility caps and "CMP 1.13 targets Kotlin 2.4.20" conflict with the wizard's Kotlin `2.5.0`; they are removed. The wizard's combination is the baseline until sync proves otherwise.
- Core library desugaring (`desugar_jdk_libs`) is **not yet configured**; it is added in the Phase 1D API 24 compat probe.
- The wizard's single `shared` module will be split into `:core:*` / `:feat:*` in Phase 1B. The wizard's `androidApp`, `desktopApp`, `iosApp` stay.

---

## 2. Core Architectural Decisions & Rejected Alternatives

| Decision | Chosen Approach | Rejected Alternatives & Why |
| :--- | :--- | :--- |
| **Shared Code & Platform Boundary (R1, T3)** | `commonMain` default; platform APIs behind interfaces or `expect/actual` in `androidMain`, `jvmMain` (desktop), `iosMain`. `kotlin.native.ignoreDisabledTargets=true`; iOS targets declared in shared modules; `compileCommonMainKotlinMetadata` enforced every phase; `IOS_TODO.md` tracks all uncompiled iOS `actual`s. No `:ios:app` module until a Mac is available. | Keeping Android-only libraries (`Room`, `Hilt`, `Retrofit`, `Glide`, `Firebase`) or deferring iOS target declarations — rejected because it breaks `commonMain` safety and causes costly rewrites when adding Windows Desktop and iOS. |
| **Dependency Injection (R4)** | Manual DI via one `AppContainer` interface per app entry (`ClientContainer`, `PharmContainer`, `AdminContainer` or shared sub-containers). | `Koin` / `Hilt` / `Kotlin-Inject` — rejected (`Hilt` is Android-only; extra DI framework adds reflection/KSP complexity without need for 3 focused apps). |
| **Data & Offline Sync Strategy (R5, Q6)** | Repository interfaces (`Flow` reads, `suspend` writes) + in-memory fakes in Phase 1D/2; `supabase-kt` (`3.9.0`, MIT) in Phase 3; `PowerSync` (`1.16.2`, Apache-2.0) in Phase 5. Both pinned in `libs.versions.toml` only in Phase 1B; verified on API 24 via non-shipping compat probe in Phase 1D. | Hand-rolling a custom Ktor 3 Supabase Auth/Realtime client — rejected (`Q2`: maintenance burden for Auth/Realtime); wiring SQLite/PowerSync in Phase 1 — rejected (R5: keep data interfaces DB-agnostic first). |
| **API 24 + `supabase-kt` Strategy (Q2)** | Enable `isCoreLibraryDesugaringEnabled = true` (`desugar_jdk_libs:2.1.5`) + `tools:overrideLibrary` if `supabase-kt` AARs declare `minSdkVersion="26"`, verified by a non-shipping Phase 1D compat probe on an API 24 emulator (initialising Auth, Postgrest, Realtime, Storage, and PowerSync). | Raising `minSdk` to `26` immediately — rejected unless the Phase 1D compat probe proves an un-desugared API 26 failure and user approves. |
| **Navigation Abstraction (T4)** | App-owned `Navigator` interface in `:core:common` / `:core:design` (`goTo`, `back`, `replaceRoot`, typed serializable `Route` markers) wrapping Compose Navigation (`org.jetbrains.androidx.navigation:navigation-compose:2.10.0` vs `org.jetbrains.androidx.navigation3:navigation3-ui:1.1.1`, exact artifact locked after checking wizard baseline stability). | Calling `NavController` or `SnapshotStateList` directly inside feature composables — rejected so Navigation 2 vs Navigation 3 can be swapped in one adapter without touching `:feat:*` screens. |
| **Arabic Typography Selection (Q3)** | Bundle both OFL-1.1 candidates (**IBM Plex Sans Arabic** and **Cairo**) in `:core:design` Theme Gallery for device review on phone; remove the losing font family before production. | Picking one blind without inspecting `"ج.م"`, Arabic-Indic digits (`٠–٩`), and `tnum` alignment on a physical Android screen. |
| **White-Label Mechanism (T4)** | `pharmacies/<slug>/` folder (`brand.properties` + `res/` overlay) injected via Gradle `-Ppharmacy=<slug>` (default `demo`), generating `BrandConfig` (`tenantId`, brand colors, app name, icons) reusable by **both `:app:client` and `:app:pharm`**. | Duplicating source modules per pharmacy or runtime remote-only branding without per-tenant `applicationId`/launcher icon/signing key isolation. |

---

## 3. Module Plan & Dependency Graph (T4, R8)

- `:core:model` (`commonMain`, `commonTest`): Sync-ready domain entities, enums (stable string codes), pure order state machine, piastre math. **No dependencies.**
- `:core:common` (`commonMain`, `androidMain`, `jvmMain`, `iosMain`, `commonTest`): `AppContainer` base contract, `Navigator` interface, `Clock`/`TimeProvider`, `UuidV7`, `Fmt` (money/numbers/dates/phone), coroutine dispatchers, `AppError`. **Has NO dependency on `:core:model` (T4).**
- `:core:data` (`commonMain`, `commonTest`): Repository interfaces (`Flow`/`suspend`), Auth/Storage/Push/Audit interfaces, deterministic in-memory fakes. Depends on `:core:model`, `:core:common`.
- `:core:design` (`commonMain`, `androidMain`, `jvmMain`, `iosMain`): Olive Moss M3 theme + white-label override slot, Arabic fonts (`IBM Plex Sans Arabic` + `Cairo` during selection), Compose string resources (`ar` default + `en`), mirrored RTL icons, shared components, Theme Gallery. Depends on `:core:common`, `:core:model`.
- `:feat:client`, `:feat:pharm`, `:feat:admin` (`commonMain`, `commonTest`): Independent feature modules. Depend on `:core:model`, `:core:common`, `:core:data`, `:core:design`. **Zero cross-feature dependencies.**
- `:app:client`, `:app:pharm`, `:app:admin` (`androidMain`): Android application shells (`minSdk 24`, desugaring, ABI splits). `:app:client` and `:app:pharm` both consume the shared Gradle white-label plugin/script from `pharmacies/<slug>/` (when branded pharmacy builds are requested).
- `:desk:pharm` (`jvmMain`): Windows x64 Compose Desktop pharmacy shell (`packageExe`/`packageMsi`).
- *(Deferred)* `:probe:api24` (Phase 1D non-shipping compat probe module); `:ios:app` (Phase 6 on macOS).

```text
:app:client  ──► :feat:client ──┐
:app:pharm   ──► :feat:pharm  ──┼──► :core:design ──┬──► :core:common
:desk:pharm  ──► :feat:pharm  ──┤                   ├──► :core:model
:app:admin   ──► :feat:admin  ──┴──► :core:data  ───┘
```

---

## 4. White-Label & Signing / Google Verification Policy (T4, T8)

- **Tenant Bundle (`pharmacies/<slug>/`):** `brand.properties` (`slug`, `tenantId`, `applicationId`, `appNameAr`, `appNameEn`, `primaryHex`, `onPrimaryHex`, `primaryContainerHex`, `supportPhone`) + `res/` (`mipmap-*`, `drawable/brand_logo`, `values/strings.xml`, `values-ar/strings.xml`).
- **Shared Application:** Gradle helper script applied to `:app:client` (and optionally `:app:pharm` for branded pharmacy staff builds) via `-Ppharmacy=<slug>`.
- **Signing & Secrets (T8):** Never commit `.jks`/`.keystore`, `local.properties`, `secrets/`, `.env`, or Supabase `service_role` keys. Only the public Supabase `anon` key may ship in client/desktop builds.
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
- **`AuditEntry`:** Append-only (`createdAt` only mutable-free record); logs **pharmacist, staff, AND admin** views/edits (`VIEW_PRESCRIPTION`, `VIEW_CUSTOMER`, `ADMIN_VIEW_ORDER`, `EDIT_ORDER_PRICING`, `CONFIRM_PAYMENT`).
- **`Consent`:** Stores `textHash: String` (SHA-256 of accepted legal text) and `locale: String` (`"ar"`/`"en"`) alongside `policyVersion`, `consentType`, `granted`, `grantedAt`, `revokedAt`.
- **`Subscription`:** (`id`, `pharmacyId`, `plan: String`, `priceMinor: Long`, `status: SubscriptionStatus`, `validUntil: Instant`, `graceUntil: Instant?`, `createdAt`, `updatedAt`, `deletedAt`). **Invariant:** Subscription status may restrict new platform features/orders per commercial rules, but **never blocks a pharmacy from reading/exporting its own records**.
- **`Pharmacy` timeouts & payment guard:** `answerTimeoutMinutes: Int = 15`, `customerConfirmTimeoutMinutes: Int = 30`, `requireInstaPayBeforePrep: Boolean = false`.

### Reserved Future Architecture Notes (Must Not Be Blocked)
1. **Stock Batches & Lot/Expiry Inventory:** `ProductUnit` and `OrderItem` keep `productId` + `unitType` decoupled from stock quantity; later `StockBatch(id, pharmacyId, productId, lotNumber, expiresOn, qtyBaseUnits)` and `OrderItemBatchAllocation(orderItemId, batchId, qtyBaseUnits)` attach without altering `Product` or `OrderItem` IDs.
2. **In-Store POS Sales:** `Order` / `Payment` / `ProductUnit` model supports an additive `OrderChannel` (`app`, `pos`) and `CashDrawerSession` later without changing existing order pricing/payment tables.
3. **Egyptian E-Receipt (ETA / Tax Authority):** `Order` + `OrderItem` + `Payment` already store minor-unit totals and snapshots; additive `ReceiptRecord(orderId, etaUuid, qrPayload, submittedAt)` attaches cleanly as a separate entity.
4. **Drug Track-and-Trace (EDA / GS1 DataMatrix):** `Product.barcode` plus future `SerialUnit(batchId, gtin, serialNumber)` / scan events on `OrderItemBatchAllocation` attach cleanly without refactoring `Product`, `ProductUnit`, or `OrderItem`.

---

## 6. Pure Order State Machine (T6)

Implemented as a **pure function in `:core:model` (`commonMain`)** with zero side effects or I/O.

- **States:** `SENT`, `UNDER_REVIEW`, `AWAITING_CUSTOMER`, `PREPARING`, `OUT_FOR_DELIVERY`, `DELIVERED`, `REJECTED`, `CANCELLED_BY_CUSTOMER`, `CANCELLED_BY_PHARMACY`, `EXPIRED`.
- **Mandatory Rules:**
  - `UNDER_REVIEW -> PREPARING` is **REMOVED**. Every order passes through `AWAITING_CUSTOMER` so the customer explicitly confirms the final priced total (and any alternatives/unavailable items).
  - `AWAITING_CUSTOMER -> UNDER_REVIEW` is **ADDED**; it may be triggered by the CUSTOMER (change / re-quote request) **or by STAFF** (pharmacy re-opens the quote).
  - `EXPIRED` may be triggered **ONLY by `SYSTEM`** using the **server clock**, never by `CUSTOMER` or client clock.
  - `expiresAt` is **server-set and recomputed on each state entry** (`SENT` -> `answerTimeoutMinutes`, default `15`; `AWAITING_CUSTOMER` -> `customerConfirmTimeoutMinutes`, default `30`).
  - `-> PREPARING` does **not** globally require InstaPay confirmation; instead it checks the per-pharmacy flag `requireInstaPayBeforePrep` (if `true` and `paymentMethod == INSTAPAY`, `Payment` must be `CONFIRMED` (never merely `SUBMITTED`); otherwise preparation proceeds immediately).
  - `OUT_FOR_DELIVERY -> DELIVERED` strictly requires `Payment.status == CONFIRMED`.
  - **Deterministic Event Reduction:** Events are sorted by `(serverSeq ascending nulls last, occurredAt ascending, id ascending)`. Any event whose `fromStatus` does not match the current reduced state (or violates a transition guard) is **not applied** and is surfaced in the projection as an explicit `OrderConflict` for UI/pharmacist/admin resolution.
  - **Required test:** offline-created events keep a stable order, and an event that becomes invalid once its `serverSeq` arrives is surfaced as an `OrderConflict`, never silently dropped.

```text
(init) ─[CUSTOMER]─► SENT ─[STAFF]─► UNDER_REVIEW ──► AWAITING_CUSTOMER ─[CUSTOMER]─► PREPARING ─► OUT_FOR_DELIVERY ─► DELIVERED
                      │                  │ ▲                 │      │                    │                │
                      ├─[SYSTEM]► EXPIRED│ └────[CUSTOMER]───┘      ├─[SYSTEM]► EXPIRED  │                │
                      ├─[CUST]──► CANCELLED_BY_CUST                 ├─[CUST]──► CANCEL_C │                │
                      └─[STAFF]─► REJECTED / CANCEL_PHARM           └─[STAFF]─► CANCEL_P └─[STAFF]► CANCEL_P
```

---

## 7. Phase Roadmap (T7)

1. **1B-0 & 1B-1:** Baseline cleanup, repo hygiene, `ARCHITECTURE.md`, T1 table, wizard relocation to repo root, and `dev.dotp.rx` identity rename.
2. **1B-2 (current):** `:core:design` module + Olive Moss M3 theme + bundled static fonts (`IBM Plex Sans Arabic`, `Plus Jakarta Sans`, `Spline Sans Mono`; `Cairo` blocked/fallback) + interactive `ThemeGallery` + `desktopApp` `1100x720 dp` window + `OliveTokensTest`.
3. **1C:** `:core:model` (domain entities + pure order state machine + `commonTest`), `:core:common`, and `:core:data` (created with real code and tests, no empty placeholder modules).
4. **1D:** `:core:data` fakes + three Android app shells (`:app:client`, `:app:pharm`, `:app:admin`) + non-shipping API 24 compat probe (`supabase-kt` + `PowerSync`) + RTL / `320dp` / `1.0–2.0x` font checks.
5. **2:** All features (`:feat:client`, `:feat:pharm`, `:feat:admin`) running on fakes.
6. **3:** Supabase integration (Auth, Postgres RLS, Realtime, Storage, server `orderNumber` & `expiresAt` triggers).
7. **4:** Push & alerts (FCM on Android, Realtime listener + sound on Desktop, Android battery-optimization guidance, delivery reliability test) -> **Pilot launch**.
8. **5:** PowerSync offline-first SQLite sync.
9. **6:** Multi-tenant white-label release automation + iOS build & Xcode verification on macOS.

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

