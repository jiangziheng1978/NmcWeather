# NmcWeather

License: MIT (see [LICENSE](LICENSE)). Store metadata for F-Droid lives in
`fastlane/metadata/android/`; a draft fdroiddata entry is in `fdroid/`.

A minimal Android app that fetches weather from the China Meteorological
Administration public site **https://www.nmc.cn/** (no API key required).

Features: current conditions (temperature, feels-like, humidity, wind, rain,
sunrise/sunset) with a weather icon, weather alert banner, 7-day forecast
(day/night, with icons; night clear/partly shows a moon), a province -> city
picker with persisted selection (default: Nanjing), user-managed favorite
city chips (tap = switch, x = remove, "+" = add via picker; specialty icons
for catalog cities: duck/chicken/zongzi/scroll), and the national 7-day
precipitation forecast maps (top bar "降水图": day chips + one large map,
tap for full-screen, reread on every open). Weather icons are hand-drawn Compose
Canvas paths keyed by NMC `img` codes; the current-conditions icon falls back
to today's forecast day icon, then overcast, so it is always present. The
city chips use vector drawables sharing path data with the web SVGs.
A local web version with the same features plus a precipitation column chart
is also included (see below).

## Tech stack

- Kotlin + Jetpack Compose (Material3), single Activity
- Networking: `HttpsURLConnection` + `org.json` (both built into Android —
  no Retrofit/Gson dependencies)
- Coroutines + ViewModel + StateFlow
- minSdk 26 / targetSdk 35 / compileSdk 35, AGP 8.7.3, Kotlin 2.1.0, Gradle 8.11.1

## NMC endpoints used

| Endpoint | Purpose |
|---|---|
| `GET /rest/province` | Province list (`code`, `name`) |
| `GET /rest/province/{provinceCode}` | City list of a province |
| `GET /rest/weather?stationid={cityCode}` | Current conditions + 7-day forecast |

Important details (verified against the live site):

- `stationid` is the **encoded city code** (e.g. `Wqsps` = Beijing), not a
  numeric station id. City codes come from the province/city endpoints.
- Requests must send a browser `User-Agent` and `Referer: https://www.nmc.cn/`,
  otherwise the server returns `{"code":0,"data":""}`.
- Missing measurements are encoded as `9999`, `"-"` or `""`; the parser
  normalizes them to `null`.
- These are the site's internal JSON endpoints, not an officially documented
  API — they may change without notice.

## Project layout

```
app/src/main/java/com/jzi5nj/nmcweather/
├── MainActivity.kt          # Entry point, Compose setup
├── data/
│   ├── Models.kt            # Province / City / CurrentWeather / DayForecast / WeatherData
│   └── NmcApi.kt            # HTTP helper + endpoint functions + JSON parsing
└── ui/
    ├── WeatherViewModel.kt  # UiState (Loading/Success/Error), refresh(), city picker state
    ├── WeatherScreen.kt     # Alert banner, current-conditions card, 7-day forecast
    ├── CityPicker.kt        # Two-pane province -> city picker dialog
    ├── WeatherIcons.kt      # Canvas-drawn icons keyed by NMC img codes
    ├── MapsScreen.kt        # Precipitation forecast maps dialog + bitmap cache
    └── Theme.kt             # Material3 theme
web/
└── server.py                # Local web version: static host + NMC proxy (stdlib only)
```

## Local web version

A browser page for Nanjing (default) with: current conditions + weather icon,
7-day forecast with day/night icons (night clear/partly shows a moon), a
precipitation column chart (mm, direct-labeled, hover/keyboard tooltip, table
view), the official national 7-day precipitation forecast maps scraped from
nmc.cn publish pages (day chips + one large map, click for full-screen),
user-managed favorite city chips (x removes, "+" adds via picker; persisted
in localStorage), and a province -> city picker (tap the city name in the
header; choice persisted in localStorage).
Refresh updates everything; the server re-scrapes map URLs on demand (10 min
cache), so newly issued maps appear without any code change. The frontend lives at
`~/Documents/NmcWeather/index.html`; the server lives in `web/server.py`.

Server endpoints: `/api/rest/*` (NMC JSON proxy), `/api/precip-maps` (current
map URLs for forecast days 1-7), `/api/precip-img?u=...` (image forwarder,
whitelisted to `image.nmc.cn/product/*ER24*` so the page needs no direct
internet access).

```bash
python3 web/server.py            # serves http://localhost:8000/
# options: --port 8080  --web-root /path/to/dir-containing-index.html
```

Why a local server instead of opening the HTML directly: NMC requires a browser
`User-Agent` and `Referer: https://www.nmc.cn/` — headers that browser JS is
forbidden to set — and sends no CORS headers. `server.py` therefore proxies
`/api/rest/*` to `https://www.nmc.cn/rest/*` with those headers added
(loopback-only, path-restricted; Python stdlib, no dependencies).

## Build & run

Open the project in **Android Studio** (Ladybug or newer recommended); the IDE
will provision the Android SDK automatically on first sync. Then run the `app`
configuration on an emulator or a device (Android 8.0+).

Command line (an SDK is installed at `~/Android/Sdk`, referenced by
`local.properties`; JDK 21 is on PATH):

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

If downloads need the local proxy, pass it per invocation (no global config):

```bash
JAVA_OPTS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=3128" \
./gradlew assembleDebug --no-daemon \
  -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=3128
```

Install on a connected device/emulator: `~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`

### Release build

```bash
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Release signing reads `keystore.properties` (gitignored, points at
`keystore/release.jks`, self-signed, ~27 y validity). Without that file the
release build is unsigned. Keep both files backed up: losing the key means
losing the ability to ship updates under the same signature. Release and
debug signatures differ — uninstall the debug build before installing
release on the same device.

### Favorites (single build, user-managed)

There is one build for everyone: the quick-switch chips are user-managed
favorites, persisted per device (SharedPreferences). First launch seeds
Nanjing + Dezhou; users add cities via the "+" chip (city picker) and remove
them via the x on each chip. Specialty icons come from
`WeatherViewModel.CITY_CATALOG` (nanjing duck / dezhou chicken / huzhou
zongzi / jining scroll); other cities show their name only. The switched
city is likewise persisted and restored on next launch.

Note that Gradle manages `app/build/outputs/apk/release/` per build (a new
build clears previous outputs), so the deliverable is collected in `dist/`
(gitignored) by the "构建 release" VS Code task.

## Extension points

Implemented: 7-day forecast UI, weather alert banner, sunrise/sunset/rain/
wind-speed details, province -> city picker (persisted via SharedPreferences).

Ideas for later:

- **More fields** — add to `Models.kt` and read them in the parsing section of
  `NmcApi.kt`; all JSON field names are confined to that one section.
- **Web version parity** — forecast, icons, maps and city picker are done;
  the alert banner can still be ported from the Compose screen.
- **Auto refresh / pull-to-refresh**, hourly data if NMC adds it.
- **Android precipitation column chart** — port from the web version if wanted.
