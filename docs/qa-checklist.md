# QA Verification Checklist

> **Honesty Rule:** Every row remains **`UNTESTED`** unless backed by verified run evidence recorded in this repository.

## 1. Device & OS Matrix

| Target Environment | Scope | Status | Evidence / Notes |
| :--- | :--- | :--- | :--- |
| **API 24 x86 Emulator (`Android 7.0`, Historical)** | `:probe:api24` checks 1–11 | **HISTORICAL / DROPPED (`minSdk -> 30`)** | Checks 1–8 passed on API 24 x86 emulator; Checks 10–11 hit TLS trust-anchor failure to `supabase.com`, triggering final owner decision to raise `minSdk` to 30 (Android 11; Android 7–10 dropped). |
| **API 30 Emulator (`Android 11`)** | `:probe:api24` checks 1–11 + `10b` + 3 shells | **UNTESTED** | Pending emulator run after Phase 1D-3 `minSdk = 30` update and `10b. TLS chain` capture. |
| **API 30 ARM Physical Device (`Android 11`)** | `:probe:api24` checks 1–11 + `10b` + 3 shells | **TODO / UNTESTED** | Required before pilot sign-off; PowerSync ARM native `.so` load & real device TLS still unverified on physical ARM API 30 hardware. |
| **API 34+ (`Android 14/15`)** | `:app:client`, `:app:pharm`, `:app:admin` | **UNTESTED** | Edge-to-edge insets, back navigation, storage/notifications pending. |

---

## 2. Shell & UI Behavior Matrix

Verify across `:app:client`, `:app:pharm`, and `:app:admin`:

| Check Area | Target Criteria | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Compact Width (`320 dp`)** | Zero text clipping, button truncation, or horizontal overflow across root & `ThemeGallery` | **UNTESTED** | — |
| **Font Scale `1.0x` & `2.0x`** | Layouts remain scrollable and touch targets `>= 48dp` at `2.0x` accessibility font scale | **UNTESTED** | — |
| **Arabic RTL Layout** | Proper RTL mirroring, readable mixed Arabic/Latin strings, tabular numbers | **UNTESTED** | — |
| **Dark Mode** | Olive Moss dark tokens (`#12140F` background, `#B9C98A` primary) contrast & readability | **UNTESTED** | — |
| **Screen Rotation / Config Change** | State survives configuration changes cleanly without crash | **UNTESTED** | — |
| **Process Kill & Relaunch** | App recovers cleanly after system process death | **UNTESTED** | — |
| **Offline Mode (Airplane Mode)** | Graceful offline behavior & local SQLite / PowerSync persistence without unhandled exceptions | **UNTESTED** | — |

---

## 3. Client Ordering Flow Screens (`:feat:client` / `:app:client`, Phase 2A)

| Screen | Key Verification Scenarios | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Welcome & Sign-In (`SignInScreen`)** | Egyptian mobile normalization (`01x` / `+20`), 60s resend timer, fixed `"123456"` demo OTP, debug hint | **UNTESTED** | Manual device verification pending. |
| **Consent (`ConsentScreen`)** | Terms/Privacy/Health checkboxes, Read modal sheet (`0.1-template`), SHA-256 + locale storage, gate blocks skip | **UNTESTED** | Manual device verification pending. |
| **Home (`HomeScreen`)** | Pharmacy header, search launch, Rx upload CTA -> Cart, active & recent order projection cards, `FloatingDock` | **UNTESTED** | Manual device verification pending. |
| **Search (`SearchScreen`)** | 250ms debounce, Arabic/Latin normalized search, unit toggle (`Box`/`Strip`), Rx badge, add to cart, empty state | **UNTESTED** | Manual device verification pending. |
| **Product Details (`ProductDetailsScreen`)** | Product metadata fields, selectable unit pricing, `QuantityStepper`, add to cart feedback | **UNTESTED** | Manual device verification pending. |
| **Cart & Checkout (`CartScreen`)** | Stepper, unit switch, note, `FakePrescriptionPicker`, zone fee & min-order block, Rx block, COD/InstaPay submit | **UNTESTED** | Manual device verification pending. |
| **Orders List (`OrdersScreen`)** | Active vs Past projection grouping, `OrderStatusChip`, empty state | **UNTESTED** | Manual device verification pending. |
| **Order Tracking (`OrderTrackingScreen`)** | Vertical timeline, expiry countdown, conflicts banner, quote accept/decline/confirm/requote/cancel, InstaPay proof, courier | **UNTESTED** | Manual device verification pending. |
| **Account (`AccountScreen`)** | Customer profile, pharmacy card, read-only consents list, disabled Phase 2B rows, sign out confirmation | **UNTESTED** | Manual device verification pending. |

---

## 4. Pharmacy Flow & Client Phase 2B Screens (`:feat:pharm`, `:feat:client`, Phase 2B)

| Area / Screen | Key Verification Scenarios | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Staff Sign-In (`PharmSignInScreen`)** | Registered staff/courier phone OTP (`123456`), customer/unregistered phone rejection, debug role quick-fill | **UNTESTED** | Manual device verification pending. |
| **Orders Inbox (`OrdersInboxScreen`)** | `NEW`/`IN_PROGRESS`/`DELIVERY`/`DONE` counts, `SENT` oldest-first sorting, Courier scoped to assigned deliveries only | **UNTESTED** | Manual device verification pending. |
| **New-Order Alert (`NewOrderAlertOverlay`)** | Incoming `SENT` order pulse overlay + `FakeAlertPlayer` trigger, Accept/Reject/`Later` snooze + 60s re-show loop, Mute toggle | **UNTESTED** | Manual device verification pending. |
| **Order Review (`OrderReviewScreen`)** | Availability chips, `>= 1` confirmable item guard, catalog alternative picker, editable prices & fee, `EDIT_ORDER_PRICING` audit, Assistant read-only prices & locked Rx | **UNTESTED** | Manual device verification pending. |
| **Dispatch (`DispatchScreen`)** | `PREPARING` queue, address + zone snapshot, disabled Maps row, active courier selector, `startDelivery` -> `OUT_FOR_DELIVERY` | **UNTESTED** | Manual device verification pending. |
| **Delivery & Payment (`DeliveryPaymentScreen`)** | COD confirm cash, InstaPay ref verify/reject, `PAYMENT_NOT_CONFIRMED` blocks `Mark Delivered`, Courier sees assigned orders and cannot confirm payment | **UNTESTED** | Manual device verification pending. |
| **Products & CSV (`ProductsScreen`)** | Search, Add/Edit product + sellable units, Active/Sellable switches, `FakeFilePicker` CSV preview & line-numbered errors, valid row import, Assistant locked | **UNTESTED** | Manual device verification pending. |
| **Pharmacy Account (`PharmAccountScreen`)** | Staff role card, read-only Subscription non-blocking info, live Theme/Font preferences (`SharedPreferencesKeyValueStore`), 7 disabled Phase 2C rows, Sign Out | **UNTESTED** | Manual device verification pending. |
| **Client Leftovers (`AddressesScreen`, `AccountScreen`, `CartScreen`)** | Saved Addresses CRUD + default sync, `HEALTH_DATA` consent revoke appends immutable row and blocks ordering until re-granted, live Theme/Font switching across `:app:client` | **UNTESTED** | Manual device verification pending. |

---

## 5. Pharmacy Management & Admin App (`:feat:pharm`, `:feat:admin`, Phase 2C)

| Area / Screen | Key Verification Scenarios | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Manage Hub (`PharmAccountScreen`)** | 8 permission-gated rows (`OWNER` sees all active; `PHARMACIST` sees Zones/Couriers/Customers/Reports active and Staff/Settings/Audit/Export locked; `ASSISTANT`/`COURIER` restricted) | **UNTESTED** | Manual device verification pending. |
| **Delivery Zones (`DeliveryZonesScreen`)** | Add/edit/toggle active state, 2-decimal EGP fee & min-order validation, ETA minutes, Arabic/English names | **UNTESTED** | Manual device verification pending. |
| **Couriers (`CouriersScreen`)** | Add/edit/deactivate courier, phone validation, optional radio link to existing `StaffUser` | **UNTESTED** | Manual device verification pending. |
| **Staff & Roles (`StaffManagementScreen`)** | `OWNER`-only invite by phone + role, change role, deactivate; blocks deactivating self or removing/demoting last active `OWNER` | **UNTESTED** | Manual device verification pending. |
| **Pharmacy Settings (`PharmacySettingsScreen`)** | `OWNER`-only names, phone, address, InstaPay handle, `1..240` timeout validation, `requireInstaPayBeforePrep`, `acceptingOrders` toggle + closed banner propagating to `:app:client` | **UNTESTED** | Manual device verification pending. |
| **Customers Directory (`CustomersListScreen`, `CustomerDetailScreen`)** | Phone/name search, customer profile view appends `VIEW_CUSTOMER` audit entry, order history summary | **UNTESTED** | Manual device verification pending. |
| **Export & Clipboard (`ExportDataScreen`, `WhiteLabelHelperScreen`)** | CSV export succeeds under `EXPIRED` subscription (`OrdersCsvExporter` / `ProductsCsvExporter`); copy actions use `LocalClipboard.setClipEntry` cleanly across Android/Desktop | **UNTESTED** | Manual device verification pending. |
| **Admin Sign-In & Platform Metrics (`AdminSignInScreen`, `AdminDashboardScreen`)** | Rejects non-admin phones, signs in `+201000000000` (`123456`), live `PlatformMetrics` (effective subscription breakdown, 24h/7d orders, confirmed delivered sales only, per-pharmacy rows), Settings/Theme/Font | **UNTESTED** | Manual device verification pending. |
| **Pharmacies, Atomic Onboarding & Subscription Rules (`PharmaciesListScreen`, `CreatePharmacyScreen`, `PharmacyDetailScreen`, `SubscriptionEditorScreen`)** | Search/filter pharmacies; atomic create pharmacy (duplicate slug/phone or partial write fails cleanly); subscription transition rules (`TRIAL->ACTIVE`, `ACTIVE->GRACE`, `GRACE->ACTIVE`, `any->EXPIRED` only past grace, `EXPIRED->ACTIVE` requires future `validUntil`) & manual payment renewal | **UNTESTED** | Manual device verification pending. |
| **Cross-Pharmacy Orders, Audited Rx, Customers, Audit & White-Label (`AllOrdersScreen`, `AdminOrderDetailScreen`, `CrossCustomersScreen`, `PlatformAuditScreen`, `WhiteLabelHelperScreen`)** | Order inspection records `ADMIN_VIEW_ORDER`; Rx inspection blocks blank reason and records `VIEW_PRESCRIPTION`; cross-pharmacy customer lookup logs `VIEW_CUSTOMER`; white-label helper outputs `brand.properties` & Gradle command | **UNTESTED** | Manual device verification pending. |

---

## 6. Adaptive Layout & Windows Pharmacy Desktop Shell (`:core:design`, `:feat:pharm`, `:desktopApp`, Phase 2D)

| Area / Screen | Key Verification Scenarios | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Adaptive Navigation (`AdaptiveNavScaffold`, `ThemeGallery`)** | `COMPACT` (`<600dp` bottom dock), `MEDIUM` (`600..839dp` rail), `EXPANDED` (`>=840dp` sidebar with hover state & `>=40dp` rows) | **UNTESTED** | Visual desktop/tablet verification pending. |
| **Two-Pane Inbox (`OrdersInboxScreen`)** | `EXPANDED` displays list + inline detail pane (or empty pane) without pushing detail route; resize back to `COMPACT` preserves `selectedOrderId`; courier scope preserved | **UNTESTED** | Manual desktop/tablet resize verification pending (VM logic covered by unit tests). |
| **Management Desktop Widths & Tables** | Management screens center at `720dp` max width on `EXPANDED`; table headers render above Zones, Couriers, Staff, Customers, and Audit Log | **UNTESTED** | Manual desktop verification pending. |
| **Desktop Persistence & Window State (`FileKeyValueStore`, `WindowGeometry`)** | Settings & window geometry (`1200x800` default, `960x640` min) persist under `%APPDATA%\dotp-rx\pharm` on Windows; corrupted file falls back cleanly | **UNTESTED (Windows)** | File store logic tested on Linux JVM; not verified on Windows host. |
| **Desktop File Picker & Alerts (`DesktopFilePicker`, `DesktopAlertPlayer`)** | CSV import opens Windows file dialog & tolerates UTF-8 BOM; Export `Save as CSV…` writes UTF-8 without BOM; new order triggers beep + tray balloon | **UNTESTED (Windows)** | Not verified on Windows host. |
| **Desktop Shortcuts & Scrollbars** | `Ctrl+F` focuses Search; `Ctrl+N` opens New item editor; `F5` refreshes; `Esc` backs out / closes dialog; `Ctrl+Enter` confirms dialog; visible scrollbars on long lists | **UNTESTED (Windows)** | Shortcut mapping unit-tested; interactive focus/AWT dispatch not verified on Windows host. |
| **MSI / EXE Packaging (`packageMsi`, `packageExe`)** | WiX 3.x builds per-user installer `Pharmacy` cleanly and installs/launches with debug simulator disabled | **UNTESTED (Windows)** | Package tasks not run on Linux build host (no WiX). |


