# Quality Assurance Standard

This repository follows the Mobin Apps QA baseline.

## Automated checks

The **Quality Gate** workflow runs for pull requests targeting `main`, every push to `main`, and manual dispatch. The check is named **Quality Gate / quality**.

- Verify that the application version, version code and minimum SDK are valid in the Gradle build configuration. The README is maintained as a stable product overview and is not used as release metadata.
- Run the project's automated test suite.
- Compile the app and build a debug APK without using release-signing secrets.
- The release workflow independently runs its release build, APK identity checks, and permanent signing-certificate verification before publishing.

## Project-specific automated commands

- `gradle :app:testDebugUnitTest`
- `gradle :app:compileReleaseKotlin`
- `gradle :app:assembleDebug`

## Manual device checks still required

These checks cannot be fully simulated by GitHub-hosted CI:

- ترتیب تقدم عملیات، پرانتز، منفی، اعشار، درصد و تقسیم بر صفر
- تاریخچه، کپی نتیجه، ورودی‌های سریع و رفتار صفحه‌کلید
- نصب و به‌روزرسانی روی حداقل نسخه اندروید پشتیبانی‌شده

## Release rule

A release must not be published when the metadata check, unit tests, compilation, APK packaging, or release-signature verification fails. Passing CI does not replace testing on physical Android devices.
