<img src="hero.png"/>

# Another Widget — personal fork

> This is a **personal fork** of [tommasoberlose/another-widget](https://github.com/tommasoberlose/another-widget).
> The upstream project is archived. This fork exists for my own use: it is not supported, not kept in
> sync with upstream, and not intended to be merged back. Use it, but expect it to fit my needs.

The application id is `cc.hikamous.anotherwidget`, so this build **installs next to the Play Store
version** instead of replacing it.

## What this fork changes

### 1. Android 17, 16 KB Page Size & Modernized Stack (`v2.3.5-hikamod.1`)

- **Target platform**: `compileSdk 37` / `targetSdk 37` / `minSdk 36` (Android 16+), built with
  Gradle 9.6.0, AGP 9.5.3, built-in Kotlin 2.2.10, KSP 2.3.15, and JVM 17 bytecode.
- **Native 16 KB compliance (`pageSizeCompat=0`)**:
  - Replaced **Realm** with **Room** (`EventDatabase` + exported schema v1, preserving all 10 `Event`
    fields, atomic sync/cursor state, and leaving any legacy Realm files untouched on disk).
  - Replaced **RenderScript** shadow rendering with pure-software `Bitmap.extractAlpha` +
    `BlurMaskFilter`, removing all legacy Realm/RenderScript `.so` binaries.
- **Jetpack Compose Material 3 Expressive configuration UI** (while keeping desktop widgets on
  `RemoteViews` with both `MainWidget` 4×1 and `WideWidget` 5×1 providers intact):
  - Organized into **Content** (Clock, Calendar, Weather, Second Row), **Appearance** (Layout, Font &
    Date), **Tap Actions**, and **App Settings**, with dynamic color (falling back to `#0092CA`) and
    `>= 840dp` adaptive two-pane support.
  - **WYSIWYG live widget preview** (`RealWidgetPreview` reusing the desktop `generateWidgetView`
    pipeline) on both Home and pinned at the top of Appearance, re-rendering reactively on every edit.
  - Complete **3-locale i18n** for all Compose screens: English (`values`), Simplified Chinese
    (`values-zh-rCN`), and Traditional Chinese (`values-zh-rTW`).
  - In-place runtime permission detection & prompts (`READ_CALENDAR`, `ACCESS_COARSE_LOCATION` +
    `ACCESS_FINE_LOCATION`, `ACTION_NOTIFICATION_LISTENER_SETTINGS`, `ACTIVITY_RECOGNITION`) and
    direct battery-optimization settings shortcut, refreshed on `ON_RESUME`.
- **Target 37 background scheduling & widget hardening**:
  - Migrated background calendar, weather, and location refreshes to `WorkManager` unique workers
    (`ExistingPeriodicWorkPolicy.UPDATE`), guarded exact alarms via `canScheduleExactAlarms()`,
    enforced `usesCleartextTraffic="false"` (HTTPS GeoNames), and excluded `Preferences.xml` from
    Android Auto Backup / D2D transfer to protect QWeather API keys.
  - Enforced the Android 17 `RemoteViews` bitmap budget (`6L * bounds.width() * bounds.height()`)
    with hotspot-first deduplication and visible degraded fallback.
- **Removed unused legacy SDKs**: Play Billing donation flow and placeholder Firebase/Crashlytics
  are removed; diagnostics stay local via opt-in `DebugLogger`.

### 2. Weather: QWeather only

- **Removed every previous weather backend**: OpenWeatherMap, Weatherbit, WeatherAPI, HERE,
  AccuWeather, weather.gov and YR.no — including their repositories, Retrofit services, icon
  mappings, API-key settings and the "weather provider" picker.
- **Uses the QWeather hourly forecast** (`GET {apiHost}/weather/v1/hourly/{latitude}/{longitude}`).
- **Caches 24 hours of hourly data locally** and advances the widget from that cache, so the three
  cadences stay independent:

  | | |
  |---|---|
  | Widget display progression | 1 hour, from cache, no network |
  | QWeather request | 3 hours |
  | Location refresh | 6 hours |

- The displayed hour is selected from the cache by its `forecastTime`, so rain forecast for later
  today never shows a rain icon now. A cache that has run out of relevant hours is not displayed.
- Moving more than ~10 km invalidates the weather cache immediately; in-flight responses from stale
  credential/location generations are discarded via a single `Mutex` + monotonic generation counter.
- **A "Test" button in the settings** makes one real request with the values currently typed in (no
  need to save first) and reports either the temperature, condition and hour count, or a precise
  reason for failure: invalid key, wrong API host, quota, rate limit, app-restriction rejection,
  host not resolvable, timeout.
- Unknown condition codes fall back to a generic icon instead of leaving the widget blank.
- Transient failures keep the previously fetched weather on screen (within TTL and same region).

### 3. Location without Google Play services

- `FusedLocationProviderClient` was replaced with `android.location.LocationManager`
  (GPS / NETWORK providers probed at runtime).
- A single fix with a 15 second timeout, then the best last-known position.
- An expired location only means "refresh it" — the old coordinates stay usable, so a failed
  location refresh never costs you the weather.
- Manual location completely bypasses the location subsystem and needs no permission.
- `play-services-location` is **kept** for the optional Google Fit step counter (`ActivityRecognition`).

### 4. Backup & Restore

- Settings → Backup & Restore, through Android's own file picker (SAF) — no storage permissions.
- Versioned, human-readable JSON (`another-widget-backup-YYYY-MM-DD-HHmm.json`) with 83 settings
  (validated via modern K05 rules, with crash-safe cold-start reconciliation).
- **Never included**: the API key, the weather cache, the location cache and other runtime state.
- Validated before anything is written, applied in a single preferences transaction, unknown fields
  ignored, individual invalid values skipped.

### 5. Home screen sizing

Choose **Another Widget 4×1** or **Another Widget 5×1** in the widget picker. Both use
the same settings. Existing widgets keep their original binding. To fill a five-column
row, add the 5×1 entry directly. Launchers that size widgets in dp use 250dp and
340dp respectively, so the exact number of cells can vary by launcher and grid.

## Building

Requires **JDK 21** (for Gradle 9.6 / AGP 9.5.3) and an Android SDK with **platform 37** and
**build-tools 36.0.0**. `app/google-services.json` is no longer required.

Two local files are gitignored and must be provided:

| file | content |
|---|---|
| `local.properties` | `sdk.dir=/path/to/android/sdk` |
| `apikey.properties` | `GOOGLE_API_KEY="anything"` — the value **must be quoted** |

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest          # 129 JVM unit tests
./gradlew assembleRelease            # includes lintVitalRelease (0 fatals)
python3 -B qa/contracts.py           # specification & contract checks
```

## Configuring the weather

Content → Weather → QWeather, then fill in the **API host** and **API key** from your QWeather
console project, and press **Test** to confirm it works before saving.

The API host is unique per project. A wrong one produces either "the API host could not be resolved"
or "the server turned the request away" — both are reported explicitly instead of as a generic
connection error.

The API key is deliberately **not** part of a backup (and `Preferences.xml` is excluded from Android
Auto Backup), so after restoring on a new device it has to be entered once.

## Architecture & Docs

- Four-layer client architecture blueprint: [docs/handoff/CLIENT_ARCHITECTURE_BLUEPRINT.md](docs/handoff/CLIENT_ARCHITECTURE_BLUEPRINT.md)
- Handoff index & decisions: [docs/handoff/README.md](docs/handoff/README.md) · [docs/handoff/S00_DECISION_RECORD.md](docs/handoff/S00_DECISION_RECORD.md)
- Product contracts: [spec/README.md](spec/README.md)

## License

Copyright (C) 2017-2020 Tommaso Berlose (http://tommasoberlose.com)

Another Widget binaries and source code can be used according to the [MIT Licence](LICENSE).
