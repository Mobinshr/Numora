# Numora

**Numora — Smart Calculator** is a lightweight native Android calculator.

## First release

- Standard arithmetic with operator precedence and parentheses
- Live result preview
- Percent and sign toggle
- Calculation history stored locally
- Copy result to clipboard
- Dark, distraction-free interface
- Minimum Android 5.0 (API 21)
- Package: `com.mobin.numora`

Built with Kotlin and native Android Views. No WebView and no third-party runtime libraries.

## Build

The project uses Android Gradle Plugin 8.7.3, Kotlin 2.0.21 and compile SDK 35.

GitHub Actions expects the repository secret `ANDROID_DEBUG_KEYSTORE_BASE64`, containing the stable keystore used by the other Mobinshr apps. The workflow verifies its certificate before producing and publishing the APK.
