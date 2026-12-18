# Packaging request: NmcWeather (com.jzi5nj.nmcweather)

<!-- Draft for https://gitlab.com/fdroid/rfp/-/issues/new -->
<!-- Replace https://github.com/jiangziheng1978/NmcWeather with the public repository URL before submitting. -->

## App information

- **Name:** NmcWeather (NMC天气)
- **Package ID:** com.jzi5nj.nmcweather
- **Source code:** https://github.com/jiangziheng1978/NmcWeather
- **License:** MIT
- **Current version:** 0.1.0 (versionCode 1), tag `v0.1.0`

## Description

Weather app for China using the public website of the China Meteorological
Administration (www.nmc.cn). No API key required.

Features: current conditions with hand-drawn weather icons, weather alert
banner, 7-day day/night forecast, national 7-day precipitation forecast maps
(day chips, swipe, full-screen), user-managed favorite cities with one-tap
switching, province/city picker. Choice and favorites persist locally.

A companion local web version (Python stdlib server + single HTML page) lives
in the same repository under `web/`; it is not part of the Android build.

## F-Droid suitability

- All dependencies are free software: AndroidX / Jetpack Compose /
  kotlinx-coroutines (Apache-2.0). No Google Play services, no proprietary
  blobs, no ads, no tracking, no analytics.
- Network access is limited to public NMC endpoints (free public service);
  the endpoints are the site's internal public JSON, not an officially
  documented API (noted in the app description).
- Icons and launcher art are original hand-drawn vectors (MIT).
- `gradle/wrapper/gradle-wrapper.jar` is the official Gradle 8.11.1 wrapper
  (SHA-256 verified against gradle.org checksums).
- No secrets in the repository; release signing material is gitignored.

## Build information

- Gradle 8.11.1 (wrapper), AGP 8.7.3, Kotlin 2.1.0, compileSdk/targetSdk 35,
  minSdk 26. Single module `app`, no flavors. `./gradlew assembleRelease`.
- Store metadata (zh-CN + en-US) in `fastlane/metadata/android/`.
- Draft fdroiddata metadata: `fdroid/com.jzi5nj.nmcweather.yml` in the repo
  (reproduced below).

```yaml
Categories:
  - Weather
License: MIT
AuthorName: jzi5nj
SourceCode: https://github.com/jiangziheng1978/NmcWeather
IssueTracker: https://github.com/jiangziheng1978/NmcWeather/issues
AutoName: NMC Weather
RepoType: git
Repo: https://github.com/jiangziheng1978/NmcWeather.git
Builds:
  - versionName: 0.1.0
    versionCode: 1
    commit: v0.1.0
    subdir: app
    gradle:
      - yes
AutoUpdateMode: Version v%v
UpdateCheckMode: Tags
CurrentVersion: 0.1.0
CurrentVersionCode: 1
```

## Checklist

- [x] Source publicly available under an OSI-approved license
- [x] No anti-features expected (no ads/tracking/non-free deps)
- [x] Builds from source with free tooling
- [x] Tagged release for auto-update
- [ ] Screenshots in fastlane metadata (to be added from a real device)