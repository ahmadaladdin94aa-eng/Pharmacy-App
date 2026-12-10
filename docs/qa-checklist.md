# QA Verification Checklist

> **Honesty Rule:** Every row remains **`UNTESTED`** unless backed by verified run evidence recorded in this repository.

## 1. Device & OS Matrix

| Target Environment | Scope | Status | Evidence / Notes |
| :--- | :--- | :--- | :--- |
| **API 24 x86 Emulator (`Android 7.0`)** | `:probe:api24` checks 1–8 | **DONE (Checks 1–8 PASS)** | Checks 1–8 passed on API 24 x86 emulator; note Checks 5 & 6 only prove handled failure against `example.invalid` (real TLS/WebSocket not exercised there). |
| **API 24 x86 Emulator (`Android 7.0`)** | `:probe:api24` checks 10–11 (real TLS + OkHttp GET) | **UNTESTED** | Added in Phase 1D-2; pending emulator run. |
| **API 24 ARM Physical Device (`Android 7.0`)** | `:probe:api24` checks 1–11 + 3 shells | **TODO / UNTESTED** | Required before pilot sign-off; PowerSync ARM native `.so` load & real device TLS still unverified on physical ARM API 24 hardware. |
| **API 29 (`Android 10`)** | `:app:client`, `:app:pharm`, `:app:admin` | **UNTESTED** | — |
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
