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

> No new Gradle dependencies were added in Phase 1B-2; `:core:design` reuses the existing baseline aliases from the KMP wizard (`compose-*`, `kotlin-test`).

| Dependency | Version | Maven Coordinate | POM License | Commercial Closed-Source OK? | Verified Source |
| :--- | :--- | :--- | :--- | :--- | :--- |
| *(Wizard baseline dependencies pending full POM audit before first shipping release)* | — | — | — | — | `gradle/libs.versions.toml` |
