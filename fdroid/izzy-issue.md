# Inclusion request: NmcWeather (com.jzi5nj.nmcweather)

<!-- Draft for https://gitlab.com/IzzyOnDroid/repo/-/issues/new -->
<!-- Prerequisite: GitHub Release v0.1.0 with app-release.apk attached. -->

## App details

- **Name:** NmcWeather (NMC天气)
- **Package ID:** com.jzi5nj.nmcweather
- **Source code:** https://github.com/jiangziheng1978/NmcWeather
- **License:** MIT (OSI-approved)
- **APK source:** GitHub Releases of the above repo (developer-signed),
  release tag `v0.1.0`, asset `app-release.apk`
- **Category:** Weather
- **Author:** jzi5nj (GitHub: jiangziheng1978)

## Description (short)

Weather from China Meteorological Administration public site: current
conditions, 7-day forecast, precipitation maps. No ads, no tracking.

## Description (full)

NmcWeather fetches weather from the China Meteorological Administration
public website (www.nmc.cn); no API key required. Current conditions with
hand-drawn weather icons, weather alert banner, 7-day day/night forecast,
national 7-day precipitation forecast maps (day chips, swipe, full-screen),
user-managed favorite cities with one-tap switching, province/city picker.
Choice and favorites persist locally. A companion local web version lives in
the same repo under `web/` (not part of the Android build).

Data note: endpoints are the site's internal public JSON, not an officially
documented API; precipitation includes snow water equivalent.

## Compliance checklist

- [x] FOSS license (MIT), full source public
- [x] All dependencies free software (AndroidX / Compose / kotlinx-coroutines,
      Apache-2.0); no Google Play services, no proprietary blobs
- [x] No ads, no tracking, no analytics; network limited to public NMC
      endpoints (free public service)
- [x] Original hand-drawn vector icons (MIT)
- [x] Official Gradle wrapper jar, SHA-256 verified against gradle.org
- [x] No secrets in repo; signing material gitignored
- [x] fastlane metadata (zh-CN + en-US) in repo
- [x] Tagged releases for updates (AutoUpdate-friendly)
- [ ] Screenshots in fastlane metadata (to be added from a real device)
- [ ] Reproducible builds (not yet configured; developer-signed APK offered)

## Build info

Gradle 8.11.1 wrapper, AGP 8.7.3, Kotlin 2.1.0, compileSdk/targetSdk 35,
minSdk 26, single module `app`, no flavors: `./gradlew assembleRelease`.