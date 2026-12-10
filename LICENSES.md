# Third-Party Licenses (T8)

> **Rule (T8):** Every dependency added to `gradle/libs.versions.toml` and every bundled third-party asset must have its license verified directly from its Maven POM / repository `LICENSE` / `METADATA.pb` file and recorded here before shipping.

## Font Assets (Bundled in `:core:design`, Phase 1B-2)

| Asset / Family | Files | License | Commercial Closed-Source OK? | Verified Source |
| :--- | :--- | :--- | :--- | :--- |
| **IBM Plex Sans Arabic** (`Regular`, `Medium`, `SemiBold`, `Bold`) | `ibm_plex_sans_arabic_{regular,medium,semibold,bold}.ttf` | **OFL-1.1** (`SIL Open Font License 1.1`) | Yes | `https://github.com/googlefonts/plex` (`google/fonts/main/ofl/ibmplexsansarabic/METADATA.pb`, `date_added: 2021-06-17`, commit `e80bf9282a630e70d6c1459f4125c9ec0e75316b`) |
| **Plus Jakarta Sans** (`Regular`, `Medium`, `SemiBold`, `Bold`) | `plus_jakarta_sans_{regular,medium,semibold,bold}.ttf` | **OFL-1.1** (`SIL Open Font License 1.1`) | Yes | `https://github.com/googlefonts/PlusJakartaSans` (`tokotype/PlusJakartaSans/master/fonts/ttf/`, `date_added: 2022-03-24`, commit `163c006ff169bbb932757276b98a26f36a1409d8`) |
| **Spline Sans Mono** (`Regular`, `Medium`) | `spline_sans_mono_{regular,medium}.ttf` | **OFL-1.1** (`SIL Open Font License 1.1`) | Yes | `https://github.com/googlefonts/SplineSansMono` (`SorkinType/SplineSansMono/main/fonts/ttf/`, `date_added: 2022-03-28`, commit `b167db03b7d7ae754bf7071c13415e7aeee7d073`) |
| **Cairo** *(BLOCKED — not bundled)* | Missing: `cairo_{regular,medium,semibold,bold}.ttf` | **OFL-1.1** (`SIL Open Font License 1.1`) | Yes | `https://github.com/Gue3bara/Cairo` / `google/fonts/main/ofl/cairo/METADATA.pb` — upstream only distributes variable font `Cairo[slnt,wght].ttf`; `AppFontChoice.CAIRO` falls back to system `SansSerif` |

## Gradle Dependencies (`gradle/libs.versions.toml`)

> Baseline wizard dependencies (`compose-*`, `androidx-*`, `kotlin-test`, `kotlinx-coroutines-*`) are inherited from the KMP wizard template. Probe-only dependencies below are scoped strictly to `:probe:api24` (non-shipping diagnostic module).

| Dependency | Version | Maven Coordinate | POM License | Commercial Closed-Source OK? | Verified Source |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **supabase-kt BOM** (`auth-kt`, `postgrest-kt`, `realtime-kt`, `storage-kt`) | `3.9.0` | `io.github.jan-tennert.supabase:{bom,auth-kt,postgrest-kt,realtime-kt,storage-kt}:3.9.0` | **MIT License** | Yes | `https://repo1.maven.org/maven2/io/github/jan-tennert/supabase/bom/3.9.0/bom-3.9.0.pom` |
| **Ktor Client OkHttp** | `3.6.0` | `io.ktor:ktor-client-okhttp:3.6.0` | **Apache-2.0** | Yes | `https://repo1.maven.org/maven2/io/ktor/ktor-client-okhttp/3.6.0/ktor-client-okhttp-3.6.0.pom` |
| **PowerSync Kotlin SDK** *(Android: `core-android`, `common-android`)* | `1.16.2` | `com.powersync:core:1.16.2` | **Apache-2.0** | Yes | `https://repo1.maven.org/maven2/com/powersync/core/1.16.2/core-1.16.2.pom` |
| **PowerSync SQLite Core** *(transitive AAR)* | `0.5.4` | `com.powersync:powersync-sqlite-core:0.5.4` | **Apache-2.0** | Yes | `https://repo1.maven.org/maven2/com/powersync/powersync-sqlite-core/0.5.4/powersync-sqlite-core-0.5.4.pom` |
| **AndroidX SQLite Bundled** *(transitive AAR)* | `2.7.1` | `androidx.sqlite:sqlite-bundled-android:2.7.1` | **Apache-2.0** | Yes | `https://dl.google.com/dl/android/maven2/androidx/sqlite/sqlite-bundled-android/2.7.1/sqlite-bundled-android-2.7.1.pom` |
| **Core Library Desugaring (`desugar_jdk_libs`)** | `2.1.5` | `com.android.tools:desugar_jdk_libs:2.1.5` | **GPL-2.0 with Classpath Exception** | Yes *(runtime linking exception)* | `https://dl.google.com/dl/android/maven2/com/android/tools/desugar_jdk_libs/2.1.5/desugar_jdk_libs-2.1.5.pom` |
