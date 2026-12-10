# Android Release Signing Policy

## Core Rules (T8)

1. **No secrets in the repository:** Never commit `.jks`, `.keystore`, `.p8`, `.p12`, `.pem`, `.pfx`, or signing passwords to the repository.
2. **One keystore per `applicationId`:** Every distributed application ID (`dev.dotp.rx.client`, `dev.dotp.rx.client.<slug>`, `dev.dotp.rx.pharm`, `dev.dotp.rx.admin`) uses its own dedicated release keystore stored **outside** the repository tree.
3. **Environment-driven release signing:** `:app:client` inspects the `RX_KEYSTORE_DIR` environment variable at Gradle configuration time.

---

## External Keystore Directory Layout (`RX_KEYSTORE_DIR`)

Set `RX_KEYSTORE_DIR` to an external directory on your build machine (for example, `C:\Users\<you>\.rx-keystores` or `/secure/rx-keystores`):

```text
<RX_KEYSTORE_DIR>/
  dev.dotp.rx.client.properties
  dev.dotp.rx.client.jks
  dev.dotp.rx.client.<slug>.properties
  dev.dotp.rx.client.<slug>.jks
```

Each `<applicationId>.properties` file contains:

```properties
storeFile=dev.dotp.rx.client.jks
storePassword=<keystore-password>
keyAlias=<key-alias>
keyPassword=<key-password>
```

(`storeFile` may be relative to `RX_KEYSTORE_DIR` or an absolute path.)

---

## Behavior When Unset

- When `RX_KEYSTORE_DIR` is **not set**, or `<RX_KEYSTORE_DIR>/<applicationId>.properties` / its `.jks` file does not exist:
  - Release signing is skipped cleanly (`signingConfig = null`).
  - `:app:client:assembleRelease` produces an **unsigned** APK without failing the build.
  - Debug builds continue using Android Studio / AGP's local debug keystore.
