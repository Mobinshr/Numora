# Numora

**Numora — Smart Calculator** is a lightweight native Android calculator.

**Current release:** 1.0.10 (versionCode 11).  
**Release tag:** `v1.0.10`  
**Release APK:** `app-release.apk`

## Features

- Standard arithmetic with operator precedence and parentheses
- Entered expression is visible while typing; the calculated result appears only after pressing equals
- Percentage and sign toggle (sign control is available from the four-dot menu)
- Four memory keys (MC, M+, M−, MR) and calculation history stored locally (last 30 calculations)
- In-app updater validates the official package ID, version code and SHA-256 digest before opening Android's installer; downloaded update files are cleaned after package replacement
- Copy result to clipboard
- Minimal full-screen black layout, expression display without live-answer preview, aligned circular keypad, tall equals key, and a custom animated four-dot menu with smooth touch feedback
- Minimum Android 8.0 (API 26)
- Package: `com.mobin.numora`

Built with Kotlin and native Android Views. No WebView and no third-party runtime libraries.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and compile SDK 35.

GitHub Actions uses the shared `MOBIN_APPS_SIGNING_BUNDLE` repository secret to restore the permanent Mobin Apps signing key. The workflow runs calculator unit tests, compiles the release Kotlin source, builds the optimized APK, verifies its signature and publishes it under a versioned tag (`vX.Y.Z`). Each release contains exactly one installable APK named `app-release.apk`. The release tag identifies the app version and the fixed filename preserves compatibility with existing in-app updater clients.
