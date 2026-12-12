<div align="center">

# MirrorStore

**A Google Play-inspired Material You (Material 3) Android App Store Client & Split-APK (`APK` / `APKM` / `XAPK`) Installer**

[![Android CI, Release & Pages](https://github.com/aswew2432/mirror_apk/actions/workflows/android-ci.yml/badge.svg)](https://github.com/aswew2432/mirror_apk/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/aswew2432/mirror_apk?label=Release&color=0B57D0)](https://github.com/aswew2432/mirror_apk/releases/latest)
[![Platform](https://img.shields.io/badge/Android-8.0%20%E2%86%92%2016%20(API%2026%E2%80%9336)-3DDC84?logo=android&logoColor=white)](#android-80--android-16-handling)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.10-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#ui--ux-highlights)

[**Releases & Downloads**](https://github.com/aswew2432/mirror_apk/releases) · [**GitHub Pages Showcase**](https://aswew2432.github.io/mirror_apk/) · [**Architecture**](#architecture--package-structure) · [**Build Instructions**](#getting-started--build-instructions)

<br />

<img src="docs/assets/mockup_showcase.png" alt="MirrorStore Device Mockup Showcase" width="100%" />

</div>

---

## Table of Contents

1. [Overview](#overview)
2. [App Screenshots](#app-screenshots)
3. [Key Features](#key-features)
4. [Tech Stack](#tech-stack)
5. [Architecture & Package Structure](#architecture--package-structure)
6. [Android 8.0 → Android 16 Handling](#android-80--android-16-handling)
7. [Getting Started & Build Instructions](#getting-started--build-instructions)
8. [Testing](#testing)
9. [Known Limitations](#known-limitations)
10. [Third-Party Disclaimer](#third-party-disclaimer)

---

## Overview

**MirrorStore** is a native Kotlin + Jetpack Compose Android client designed with a clean **Google Play Store look and feel** and **Material 3 (Material You)** adaptive design. It discovers, verifies, downloads, and installs Android packages from **APKMirror** (or any pluggable custom mirror source) using Android's official `PackageInstaller` Session API — supporting both standalone `.apk` files and multi-split `.apkm` / `.xapk` bundles.

---

## App Screenshots

| Home & Carousels (Light) | App Detail & Variants | Library & Downloads (Dark) | Grouped Settings (AMOLED) |
| :---: | :---: | :---: | :---: |
| <img src="docs/assets/screenshot_home_light.png" width="210" alt="Home Screen" /> | <img src="docs/assets/screenshot_detail_light.png" width="210" alt="App Detail Screen" /> | <img src="docs/assets/screenshot_library_dark.png" width="210" alt="Library Screen" /> | <img src="docs/assets/screenshot_settings_amoled.png" width="210" alt="AMOLED Settings Screen" /> |

---

## Key Features

### UI / UX (Google Play + Material You)
- **Adaptive Navigation**: Bottom `NavigationBar` on phones (**Apps**, **Games**, **Search**, **Library**) that automatically transforms into a `NavigationRail` on tablets, foldables, and landscape displays (`>= 600dp`).
- **Home & Discovery**: Floating Play-style top search bar with profile avatar shortcut, category chips (*For you*, *Top charts*, *Categories*, *New*), horizontal carousels (*Trending now*, *Recently updated*), and ranked *Top free* lists.
- **Rich App Detail Page**: Shared-element app icon transition, rating/size/ABI metrics bar, *Install / Update / Open* smart primary button, cryptographic SHA-256 verification badge, screenshots carousel, *What's new* changelog, historical **Version Picker** (select older or beta releases), and **Permissions & App Info**.
- **Material You Dynamic Theme**: Uses `dynamicLightColorScheme` / `dynamicDarkColorScheme` on Android 12+, with 5 hand-crafted Material 3 fallback palettes (*Play Sapphire Blue*, *Play Emerald*, *Iris Violet*, *Sunset Coral*, *Warm Amber*) on Android 8–11, plus **AMOLED pure black** (`#000000`) mode.
- **Polished States & Accessibility**: Shimmer skeleton loaders, empty states, error cards with retry, `>= 48dp` touch targets, TalkBack semantics, and multi-locale strings (`en`, `ar`, and per-app language picker).

### Polite Swappable Data Source (`ApkSource`) & Auto-Download Handoff
- **Clean Abstraction**: `ApkSource` interface backed by `ApkMirrorSource`, **`FDroidApkSource`** (F-Droid API and direct APK downloads when available), and `CustomJsonApkSource`, dynamically switched at runtime via `DynamicApkSourceRouter`.
- **Automatic In-App Verification Handoff (`InteractiveWebDownloadSheet` + `WebKitCookieBridgeJar`)**: Whenever an upstream page requires human verification (`HTTP 403`/`503`), MirrorStore opens a visible in-app `WebView` (with `androidx.browser` Custom Tab fallback). If the page starts a supported download, the in-app WebView can hand its URL to `ApkDownloadWorker` without manual file picking. The server may require further interaction or reject a separate download request. Custom Tabs do not hand their downloads back automatically. Android can require permission and install confirmation.
- **Respectful Networking**: Parses and obeys `robots.txt` (`Allow`, `Disallow`, and `Crawl-delay`), enforces per-host token-bucket spacing (`HostRateLimiter`), sets an explicit open-source `User-Agent`, and caches parsed models in **Room** (`page_cache`) alongside **OkHttp's 30 MB HTTP cache**.
- **Multi-Step Download Resolution**: Automatically traverses APKMirror's variant page → intermediate key page → final `download.php?id=...&key=...` URL while extracting SHA-256, MD5, exact byte size, and certificate fingerprints.
- **Smart Device Variant Scoring**: `VariantSelector` matches device `Build.SUPPORTED_ABIS` (`arm64-v8a`, `armeabi-v7a`, `x86_64`), `Build.VERSION.SDK_INT`, and screen density DPI (`nodpi`, `320-640dpi`, etc.).

### Built-in Downloader & Split-APK Session Installer
- **Resumable WorkManager Engine**: `ApkDownloadWorker` supports HTTP `Range` pause/resume, cancellation, exponential backoff retry, Wi-Fi-only constraints, `StatFs` storage pre-checks before downloading, and post-install APK cleanup.
- **Pre-Install Verification (`ApkVerifier`)**: Validates archive completeness, streaming **SHA-256 / MD5** digests, and compares the downloaded APK's signing certificate against the installed app's certificate — warning before any signature conflict occurs.
- **Atomic Split-APK Sessions (`MirrorPackageInstaller`)**: Safely extracts `.apkm`, `.xapk`, and `.zip` split bundles (with canonical Zip-Slip path traversal protection) and streams all splits into a single `PackageInstaller.Session`.
- **Optional Privileged Installers**: Toggle between **Standard PackageInstaller** (default), **Shizuku**, or **Root (`su pm install-create`)** in Settings.

---

## Tech Stack

| Layer | Libraries & Versions |
| :--- | :--- |
| **Language & SDK** | Kotlin `2.1.10`, Java `17`, `minSdk = 26` (Android 8.0), `targetSdk = 36` & `compileSdk = 36` (Android 16) |
| **UI & Design** | Jetpack Compose (`2025.02.00` BOM), Material 3, Adaptive `WindowSizeClass`, Navigation Compose `2.8.8`, `CoreSplashScreen` |
| **DI & Async** | Dagger Hilt `2.55` + `hilt-work`, Kotlin Coroutines & `StateFlow` / `SharedFlow` `1.10.1` |
| **Networking & HTML** | OkHttp `4.12.0`, Retrofit `2.11.0`, Kotlinx Serialization `1.8.0`, Jsoup `1.18.3`, Coil Compose `2.7.0` |
| **Persistence & Background** | Room `2.6.1` (KSP), Jetpack DataStore Preferences `1.1.3`, WorkManager `2.10.0` |
| **Privileged Optional** | RikkaApps Shizuku API `13.1.5` |
| **Testing** | JUnit 4, MockK, CashApp Turbine, Coroutines Test, Compose UI Test (`createComposeRule`) |

---

## Architecture & Package Structure

```text
app/src/main/java/com/mirrorstore/app/
├── core/
│   ├── di/                  # Hilt modules (Database, OkHttp cache, ApkSource bindings)
│   ├── network/             # HostRateLimiter & RFC 9309 RobotsTxtPolicy parser
│   └── util/                # AndroidVersionCompat (API 26→36), DeviceSpecProvider, HashVerifier
├── domain/
│   ├── model/               # Pure Kotlin models (AppSummary, AppDetail, ApkVariant, Settings)
│   ├── source/              # Swappable ApkSource interface
│   └── usecase/             # VariantSelector (ABI, minSdk, DPI, APK/APKM scoring)
├── data/
│   ├── local/               # Room Database, Entities, and DAOs (downloads, installed, cache)
│   ├── preferences/         # Jetpack DataStore Preferences (grouped Material 3 settings)
│   ├── repository/          # InstalledAppsRepository & StoreUserDataRepository
│   └── source/
│       ├── apkmirror/       # Stateless Jsoup ApkMirrorParser + polite ApkMirrorSource
│       ├── catalog/         # Offline/CDN-fallback seed catalog
│       └── custom/          # CustomJsonApkSource & DynamicApkSourceRouter
├── download/                # ApkDownloadWorker, MirrorDownloadManager, UpdateCheckWorker
├── installer/               # MirrorPackageInstaller (Session/Shizuku/Root), ApkVerifier, Receivers
└── ui/
    ├── components/          # PlayTopSearchBar, CarouselAppCard, RankedAppRow, Shimmer, ErrorCard
    ├── navigation/          # MirrorStoreAppShell (BottomBar / NavigationRail + SharedTransitionLayout)
    ├── screens/             # onboarding, home, search, detail, library, settings
    └── theme/               # Dynamic Material You + 5 Material 3 fallback palettes + AMOLED black
```

---

## Android 8.0 → Android 16 Handling

All platform-specific behavior is centralized in [`AndroidVersionCompat.kt`](app/src/main/java/com/mirrorstore/app/core/util/AndroidVersionCompat.kt) and documented at every call site:

| Android Version | API Level | Specific Handling in MirrorStore |
| :--- | :---: | :--- |
| **Android 8.0 / 8.1 (Oreo)** | `26–27` | • Declares `REQUEST_INSTALL_PACKAGES` and checks `PackageManager.canRequestPackageInstalls()`, routing users to per-app `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` (`package:com.mirrorstore.app`).<br>• Registers `NotificationChannel`s for downloads and update alerts.<br>• Uses `FileProvider` (`@xml/file_paths`) and legacy `GET_SIGNATURES` fallback for certificate hashing.<br>• Provides 5 hand-crafted Material 3 color palettes since Dynamic Color is Android 12+. |
| **Android 9 (Pie)** | `28` | • Uses `PackageInfo.signingInfo` (`GET_SIGNING_CERTIFICATES`) to support APK Signature Scheme v2/v3 key rotation and `PackageInfo.longVersionCode` for 64-bit version comparisons.<br>• Enforces HTTPS-only cleartext blocking via `@xml/network_security_config`. |
| **Android 10 (Q)** | `29` | • Adopts **Scoped Storage** (`context.filesDir/apks` and `getExternalFilesDir(DIRECTORY_DOWNLOADS)`), eliminating runtime storage permission prompts (`WRITE_EXTERNAL_STORAGE` capped at `maxSdkVersion="28"`). |
| **Android 11 (R)** | `30` | • Declares `<queries>` for launcher intents and Shizuku (`moe.shizuku.privileged.api`) plus `QUERY_ALL_PACKAGES` so MirrorStore can inspect installed user apps and compare signing keys.<br>• Reads installer origin via `PackageManager.getInstallSourceInfo()`. |
| **Android 12 / 12L (S)** | `31–32` | • Enables **Material You** wallpaper palettes via `dynamicLightColorScheme` / `dynamicDarkColorScheme`.<br>• Calls `SessionParams.setRequireUserAction(USER_ACTION_NOT_REQUIRED)` paired with `UPDATE_PACKAGES_WITHOUT_USER_ACTION` for silent updates of MirrorStore-installed apps.<br>• Uses explicit `PendingIntent.FLAG_MUTABLE` with package-scoped `InstallResultReceiver` for `PackageInstaller.Session.commit()`.<br>• Adopts `androidx.core:core-splashscreen`. |
| **Android 13 (Tiramisu)** | `33` | • Requests runtime `POST_NOTIFICATIONS` permission gracefully after onboarding.<br>• Opts into **Predictive Back gesture** (`android:enableOnBackInvokedCallback="true"`).<br>• Uses typed `PackageManager.PackageInfoFlags.of(...)` and `Intent.getParcelableExtra(..., Intent::class.java)`.<br>• Declares `@xml/locales_config` for native system per-app language settings. |
| **Android 14 (Upside Down Cake)** | `34` | • Declares `FOREGROUND_SERVICE_DATA_SYNC` in `AndroidManifest.xml` and passes `ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC` into WorkManager's `ForegroundInfo`.<br>• Calls `SessionParams.setRequestUpdateOwnership(true)` so other stores ask before overwriting MirrorStore-managed apps.<br>• Scopes all mutable `PendingIntent`s to `context.packageName` to satisfy Android 14 security enforcement. |
| **Android 15 (Vanilla Ice Cream)** | `35` | • Full edge-to-edge rendering via `enableEdgeToEdge()` with Compose `WindowInsets.safeDrawing`.<br>• Pre-checks `versionCode` before opening `PackageInstaller` sessions to respect Android 15 stricter downgrade blocks unless explicitly enabled. |
| **Android 16 (Baklava)** | `36` | • Compiled and targeted against `compileSdk = 36` / `targetSdk = 36`.<br>• Imposes zero portrait/aspect-ratio locks in `AndroidManifest.xml`, complying with Android 16's large-screen adaptive resizability mandate via `WindowWidthSizeClass` + `NavigationRail`. |

---

## Getting Started & Build Instructions

### Prerequisites
- **Android Studio Meerkat / Ladybug (2024.3+)** or command-line **Android SDK Platform 36**
- **JDK 17** (Temurin / JetBrains Runtime 17)

### Clone & Build via Gradle Wrapper

```bash
git clone https://github.com/aswew2432/mirror_apk.git
cd mirror_apk

# Build debug APK
./gradlew assembleDebug

# Build R8-minified release APK
./gradlew assembleRelease
```

Generated APKs are written to:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

### Automated GitHub Actions CI
Every push and pull request runs [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml), which executes the JUnit test suite, compiles Debug & Release APKs against SDK 36, uploads workflow artifacts, deploys the GitHub Pages site (`docs/`), and attaches APKs + mockups to GitHub Releases.

---

## Testing

```bash
# Run JVM unit tests (APKMirror HTML fixtures, robots.txt, VariantSelector, ViewModels)
./gradlew testDebugUnitTest

# Run instrumented Compose UI tests on a connected device or emulator
./gradlew connectedDebugAndroidTest
```

- **HTML Fixture Tests** (`ApkMirrorParserTest`): Tests app list parsing, detail metadata & certificate extraction, variant tables (`APK` + `APKM` bundle badges), and 2-step download token resolution against offline HTML fixtures in `app/src/test/resources/fixtures/`.
- **Selector & Policy Tests** (`VariantSelectorAndRobotsTest`): Verifies ABI/SDK/DPI scoring and `robots.txt` `Allow`/`Disallow`/`Crawl-delay` compliance.
- **ViewModel Tests** (`HomeAndSearchViewModelTest`): Verifies coroutine `StateFlow` transitions, error handling, and search history persistence with MockK + Turbine.
- **Compose UI Tests** (`MirrorStoreComposeUiTest`): Verifies onboarding disclaimer consent, app cards, and error retry actions.

---

## Known Limitations

1. **Cloudflare / Bot Challenges on APKMirror**: Because APKMirror has no public REST API, aggressive automated scraping or residential VPN IPs may occasionally encounter Cloudflare Turnstile/JS challenges (`HTTP 403` / `429`). MirrorStore mitigates this via `robots.txt` compliance, `HostRateLimiter`, Room + OkHttp caching, and a rich offline fallback catalog, but interactive CAPTCHA solving is not embedded.
2. **Proprietary Encrypted `.apkm` Files**: Standard unencrypted `.apkm` / `.xapk` ZIP split bundles install natively via `PackageInstaller.Session`. Rare DRM-wrapped archives require unwrapping prior to session commit.
3. **Unattended Silent Updates Require Installer Ownership**: On Android 12+ (`USER_ACTION_NOT_REQUIRED`), silent background updates only bypass the system prompt for apps that were **originally installed by MirrorStore** (unless using Shizuku or Root mode).
4. **App Downgrades on Non-Root Devices**: Standard Android `PackageInstaller` rejects version downgrades on release-signed APKs unless the existing app is uninstalled first or **Root** / **Shizuku** (`-d` flag on debuggable/test builds) is used.

---

## Third-Party Disclaimer

> **MirrorStore** is an independent open-source project and is **not affiliated with, endorsed by, or sponsored by Google LLC or APKMirror / Illogical Robot LLC**. All third-party trademarks, application names, and packages belong to their respective owners. Always verify package permissions and signing certificates before installing packages from external sources.

### APKMirror availability

APKMirror is a third-party website, not an API controlled by this project. Pages can change, deny automated requests or require interaction, and downloads are not guaranteed to work unattended. The app does not bypass security checks. APKMirror results and variants are shown only when available from parsed pages or cache; unavailable data is not replaced with demo releases. Android may require user approval before installing.
