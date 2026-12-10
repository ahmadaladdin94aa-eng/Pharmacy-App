# White-Label Branding Guide (`:app:client`)

Phase 1D-2 introduces the minimal white-label Gradle hook for **`:app:client` only** (per T4, `:app:pharm` and `:app:admin` keep their own fixed platform IDs until branded pharmacy staff builds are explicitly requested).

---

## Application ID Rule

Every white-label client build computes its Android `applicationId` from `pharmacies/<slug>/brand.properties`:

```text
dev.dotp.rx.client + (if (applicationIdSuffix.isBlank()) "" else ".${applicationIdSuffix.trim()}")
```

- **Demo default (`-Ppharmacy=demo` or omitted):** `applicationIdSuffix=` (empty) -> **`dev.dotp.rx.client`**
- **Branded pharmacy (`-Ppharmacy=<slug>`):** `applicationIdSuffix=<slug>` -> **`dev.dotp.rx.client.<slug>`**

---

## Steps to Add a New White-Label Pharmacy

1. **Create a folder:** `pharmacies/<slug>/` (lowercase alphanumeric slug, matching `Pharmacy.slug`).
2. **Create `pharmacies/<slug>/brand.properties`:**
   ```properties
   slug=<slug>
   appNameAr=<Arabic Launcher Name>
   appNameEn=<English Launcher Name>
   applicationIdSuffix=<slug>
   primaryHex=#576532
   ```
3. **Build or run `:app:client` with `-Ppharmacy=<slug>`:**
   ```bash
   ./gradlew :app:client:assembleDebug -Ppharmacy=<slug>
   ```
   On Windows:
   ```powershell
   .\gradlew.bat :app:client:assembleDebug -Ppharmacy=<slug>
   ```
4. **Google Android Developer Console registration (T8):** Register `dev.dotp.rx.client.<slug>` and its release signing SHA-256 certificate before Play distribution.

---

## Phase 1D-2 Scope vs Deferred

| Capability | Phase 1D-2 Status | Deferred Phase |
| :--- | :--- | :--- |
| Read `pharmacies/<slug>/brand.properties` via `-Ppharmacy=<slug>` | **Implemented** | — |
| Set `applicationId` (`dev.dotp.rx.client[.<slug>]`) | **Implemented** | — |
| Set `versionNameSuffix` (`-<slug>`) | **Implemented** | — |
| Generate `values/strings.xml` + `values-ar/strings.xml` `app_name` overlay | **Implemented** | — |
| External release keystore config via `RX_KEYSTORE_DIR` | **Implemented** | — |
| Inject `primaryHex` into `OliveBrandOverride` (`BuildConfig`) | **Deferred** | Phase 2 / 6 |
| Launcher icon (`mipmap-*`) & splash asset overlay per pharmacy | **Deferred** | Phase 6 |
