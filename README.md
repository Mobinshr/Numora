# Numora

**Numora — Smart Calculator** is a lightweight native Android calculator.

**Current release:** 1.0.5 (versionCode 6).  
**Release tag:** `v1.0.5`  
**Release APK:** `app-release.apk`

## Features

- Standard arithmetic with operator precedence and parentheses
- Live result preview
- Percent and sign toggle
- Calculation history stored locally (last 30 calculations)
- In-app updater validates the official package ID, version code and SHA-256 digest before opening Android's installer; downloaded update files are cleaned after package replacement
- Copy result to clipboard
- Dark, distraction-free interface
- Minimum Android 5.0 (API 21)
- Package: `com.mobin.numora`

Built with Kotlin and native Android Views. No WebView and no third-party runtime libraries.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and compile SDK 35.

GitHub Actions uses the shared `MOBIN_APPS_SIGNING_BUNDLE` repository secret to restore the permanent Mobin Apps signing key. The workflow runs calculator unit tests, compiles the release Kotlin source, builds the optimized APK, verifies its signature and publishes it under a versioned tag (`vX.Y.Z`). Each release contains exactly one installable APK named `app-release.apk`. The release tag identifies the app version and the fixed filename preserves compatibility with existing in-app updater clients.
