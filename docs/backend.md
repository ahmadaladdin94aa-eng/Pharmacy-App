# Supabase Backend Integration (Phase 3B)

All three applications (`:app:client`, `:app:pharm` + `:desktopApp`, `:app:admin`) share a dual-mode backend architecture controlled by `SupabaseConfig`:

- **`BackendMode.FAKE` (default when `SUPABASE_URL` or `SUPABASE_PUBLISHABLE_KEY` is blank):** Runs completely in-memory against `FakeDataModule` / `FakeServer` for deterministic unit tests and offline previews.
- **`BackendMode.SUPABASE`:** Connects to Supabase via `supabase-kt 3.9.0` (`auth-kt`, `postgrest-kt`, `functions-kt`) with `OkHttp` on Android/JVM Desktop and `Darwin` declared for iOS.

---

## 1. Local Configuration (`local.properties` / Environment)

Never commit `local.properties`, `.env*`, keystores, or any Supabase `service_role` key. Apps only accept the public **publishable** key (`sb_publishable_...`).

Add the following optional keys to root `local.properties` (or pass via Gradle `-P` / environment variables / JVM `-D` system properties for `:desktopApp`):

```properties
SUPABASE_URL=https://<your-project-ref>.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_...
GOOGLE_WEB_CLIENT_ID=<optional-google-oauth-web-client-id>
```

Android modules expose these as `BuildConfig.SUPABASE_URL`, `BuildConfig.SUPABASE_PUBLISHABLE_KEY`, and `BuildConfig.GOOGLE_WEB_CLIENT_ID`; Desktop reads them at startup via `DesktopSupabaseConfigLoader.load()`.

---

## 2. Authentication & Post-Login Gates

### Primary Sign-In: Email + 6-Digit OTP (`AuthConstants`)
- Primary authentication across Customer, Pharmacy, and Admin apps is Email + 6-digit OTP (`sendEmailCode`, `verifyEmailCode`) with a 60-second resend cooldown.
- On Android, when `GOOGLE_WEB_CLIENT_ID` is configured and `rememberGoogleSignInLauncher` returns a non-null launcher, a **Continue with Google** button exchanges the Credential Manager ID token + raw nonce via Supabase `signInWithGoogle`. On Desktop (`jvmMain`) and when `GOOGLE_WEB_CLIENT_ID` is blank, the Google button is omitted automatically.
- Legacy Phone OTP controls remain collapsed behind a toggle strictly in `BackendMode.FAKE` for deterministic local development and simulator testing.

### App-Specific Gates & Startup Restoration
Each app invokes `container.restoreSessionIfPresent()` under a startup loading gate before deciding its initial route:

1. **Client (`:feat:client`):** After Email or Google authentication (or session restore), if `activeCustomer == null` or `activeCustomer.phone.isBlank()`, routes to `ClientRoute.Onboarding` to collect full name + normalized Egyptian mobile (`claimOrCreateCustomerProfile` + default delivery address) before `Consent` / `Home`.
2. **Pharmacy & Desktop (`:feat:pharm`):** After Email or Google authentication (or session restore), attempts `claimStaffInvite()` when `session.role == null`. If still unlinked (`role == null`), stays authenticated on `PharmRoute.UnlinkedGate` ("No pharmacy linked") with **Check again** and **Sign out** actions.
3. **Admin (`:feat:admin`):** Enforces `session.isPlatformAdmin == true` on Email OTP, Google Sign-In, Phone OTP, and startup restore; non-admin sessions are signed out immediately.

Sessions are persisted across restarts in `KeyValueSessionManager` backed by `KeyValueStore` (`SharedPreferencesKeyValueStore` on Android, `FileKeyValueStore` on Desktop).

---

## 3. Courier RLS & Customer Snapshots

To satisfy strict row-level security where couriers do not query `customers`:
- `Order` stores `customerNameSnapshot` and `customerPhoneSnapshot` at order creation (`CartViewModel.submitOrder`, `FakePharmContainer.FakeCustomerSimulatorActions`, and `FakeAdminContainer`).
- Courier-reachable ViewModels (`OrdersInboxViewModel`, `DispatchViewModel`, `DeliveryPaymentViewModel`) read exclusively from these order snapshots rather than calling `customerRepository.observeCustomers(...)`.

---

## 4. Data Refresh & Error Localization

- **`PullToRefreshBox` + Foreground Polling:** `OrdersScreen`, `OrderTrackingScreen`, `OrdersInboxScreen`, and `AllOrdersScreen` support pull-to-refresh (`viewModel::refresh`) and automatically refresh every 20 seconds while in `Lifecycle.State.STARTED` via `repeatOnLifecycle(Lifecycle.State.STARTED)`.
- **Localized Server Errors:** `SupabaseErrorMapper` maps RPC/PostgREST error codes (`not_authenticated`, `forbidden`, `order_not_found`, `order_not_editable`, `invalid_transition`, etc.) to `sealed AppError`, rendered through `@Composable localizedAppError(error)` across English and Arabic string resources.
