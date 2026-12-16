# Windows Pharmacy Desktop App (`:desktopApp`)

> **Status (Phase 3B):** Compiles on Linux via `:desktopApp:assemble`; **not executed or packaged on a Windows host yet** (no Windows display or WiX Toolset on the build container).

`:desktopApp` builds and runs the **Pharmacy** Windows desktop application reusing `:feat:pharm` (`PharmApp`) and Olive Moss design tokens (`:core:design`). It selects `SupabasePharmContainer` when Supabase credentials are configured via `DesktopSupabaseConfigLoader` and automatically falls back to `FakePharmContainer` when unset.

---

## 1. Prerequisites on Windows

| Requirement | Version / Details | Notes |
| :--- | :--- | :--- |
| **JDK** | **JDK 21** | Matches `gradle/gradle-daemon-jvm.properties` (`temurin`/`azul` 21). |
| **WiX Toolset** *(for MSI / EXE)* | **WiX Toolset 3.x** (`3.11` / `3.14`) | Required by `jpackage` for `:desktopApp:packageMsi` and `:desktopApp:packageExe`. WiX binaries must be on `PATH`. |
| **Application Icon** *(pending)* | `desktopApp/src/main/resources/pharmacy.ico` | Referenced via commented `TODO` in `desktopApp/build.gradle.kts`; add verified `.ico` before release distribution. |

---

## 2. Running & Packaging Commands (Windows PowerShell / CMD)

Run from the repository root (`C:\dev\rx`):

- **Run debug build (with Customer Simulator & fake clock tools enabled via `-Drx.debug=true`):**
  ```bat
  .\gradlew.bat :desktopApp:run --max-workers=2 --console=plain
  ```
- **Compile desktop JAR without launching GUI:**
  ```bat
  .\gradlew.bat :desktopApp:assemble --max-workers=2 --console=plain
  ```
- **Build per-user Windows MSI installer (WiX 3.x required):**
  ```bat
  .\gradlew.bat :desktopApp:packageMsi --max-workers=2 --console=plain
  ```
- **Build per-user Windows EXE installer (WiX 3.x required):**
  ```bat
  .\gradlew.bat :desktopApp:packageExe --max-workers=2 --console=plain
  ```

> **Note:** `-Drx.debug=true` is attached strictly to `:desktopApp:run` in `desktopApp/build.gradle.kts`, so packaged installers run with debug tools disabled.

---

## 3. Data Directory, Window State & Supabase Configuration

- **Settings & Window Geometry File:** Stored via `FileKeyValueStore` under:
  - Windows: `%APPDATA%\dotp-rx\pharm\settings.properties`
  - Linux / macOS: `~/.dotp-rx/pharm/settings.properties`
  Uses atomic temp-file + move writes (`ATOMIC_MOVE`, falling back to `REPLACE_EXISTING`). Corrupted or missing files fall back to empty defaults. Persisted Supabase auth sessions are also stored via `KeyValueStore`.
- **Optional Supabase Configuration:** `DesktopSupabaseConfigLoader` checks JVM system properties (`-DSUPABASE_URL=...`), environment variables, and `local.properties` for `SUPABASE_URL` and `SUPABASE_PUBLISHABLE_KEY` (publishable key only — never embed a `service_role` key). When blank, `:desktopApp` uses `FakePharmContainer`. See [`docs/backend.md`](backend.md).
- **Desktop Sign-In:** Uses Email + 6-digit OTP; Android-only Google Credential Manager sign-in is omitted automatically on JVM Desktop (`rememberGoogleSignInLauncher` returns `null`).
- **Window Size & Constraints:** Default `1200x800 dp`, minimum enforced size `960x640 dp`, and last position/size restored across launches.
- **Installer Scope:** `perUserInstall = true`, `menuGroup = "Pharmacy"`, `packageName = "Pharmacy"`, stable `upgradeUuid` configured in `desktopApp/build.gradle.kts`.
- **Windows SmartScreen Warning:** Unsigned `.msi` / `.exe` installers trigger Windows Defender SmartScreen warnings until signed with an Authenticode code-signing certificate.

---

## 4. Keyboard Shortcuts

Handled via pure `ShortcutMap` (`:core:common`) and `PlatformBackHandler.jvm.kt` (`:core:design`):

| Shortcut | Command | Behaviour |
| :--- | :--- | :--- |
| **`Ctrl + F`** | `FOCUS_SEARCH` | Focuses the search bar on Products and Customers screens. |
| **`Ctrl + N`** | `NEW_ITEM` | Opens the "New" editor dialog on Products, Delivery Zones, Couriers, and Staff (when permitted by role). |
| **`F5`** | `REFRESH` | Triggers inbox / reports refresh. |
| **`Esc`** | `BACK` | Dismisses active dialog first; when unconsumed, navigates back (`PlatformBackHandler`). |
| **`Ctrl + Enter`** | `CONFIRM_DIALOG` | Confirms active editor/reject/settings/quote submission action when enabled. |

---

## 5. Open Decisions & Current Caveats

1. **Offline-First Sync (`PowerSync`):** `:desktopApp` connects online to Supabase via `SupabasePharmContainer` (`OkHttp` engine) and polls on foreground resume / F5; PowerSync offline cache + realtime sync is slated for a later phase.
2. **Code Signing (Authenticode):** Not configured; required before external pharmacy pilot distribution to avoid Windows SmartScreen blocks.
3. **Auto-Update Mechanism:** Not implemented yet (MSI `upgradeUuid` supports manual in-place upgrades; background update feed/Conveyor/Sparkle alternative TBD).
4. **App Icon Asset:** Default `jpackage` icon is used until `src/main/resources/pharmacy.ico` is added.
5. **Windows Host Verification:** `FileKeyValueStore`, `DesktopFilePicker`, `DesktopAlertPlayer` (beep + `SystemTray`), `PlatformBackHandler` (`Esc`), scrollbars, and MSI/EXE installers have **not been verified on a Windows host**.

