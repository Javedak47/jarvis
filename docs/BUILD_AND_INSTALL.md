# Build and install Jarvis

## Current build status

The project uses Gradle 8.11.1, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Java 21 for CI, and targets Android API 35 (minimum API 26). The CI workflow builds a debug APK, checks its ABI contents, runs JVM unit tests and Android lint, and uploads reports.

A debug APK is for testing and is not a Play Store release. A release build must be signed with a private keystore. Never commit a keystore, signing password, API key, or access token to this repository.

## Enable GitHub Actions for this fork

GitHub may require the owner of a fork to enable Actions before workflows run.

1. Open the repository on GitHub.
2. Open the **Actions** tab.
3. If GitHub shows an **Enable Actions** or **I understand my workflows, go ahead and enable them** control, enable Actions for this repository.
4. Open **Actions → CI** and choose **Run workflow** for branch `jarvis/initial-audit-2026-12-12` if the workflow has not started automatically.
5. Wait for the run to finish. Do not install an APK from a failed or incomplete run.

## Download the debug APK

1. Open **Actions → CI**.
2. Open the latest successful run for the feature branch.
3. In **Artifacts**, download `jarvis-debug-apk`.
4. Extract the ZIP and install the APK on the Android test phone.
5. Android may ask permission to install apps from the browser or file manager. Grant that permission only to the app you are using to install this APK.

If the workflow fails, open the failed job and inspect the first Gradle error. Fix that error before treating later errors as independent.

## Build locally with Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Install JDK 21 for Gradle.
3. Open this repository as a project and let Gradle sync.
4. Run `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).
5. Run `./gradlew testDebugUnitTest lintDebug`.
6. Find the debug APK under `app/build/outputs/apk/debug/`.

The first build downloads the pinned sherpa-onnx AAR and verifies its SHA-256 digest. A network connection is required for this dependency and other uncached Gradle dependencies.

## Before wider release

- Complete the Android 14 real-device checklist in [DEVICE_VALIDATION.md](DEVICE_VALIDATION.md).
- Configure release signing only with private repository secrets and a protected keystore.
- Test upgrades from the previous app version so saved settings and encrypted credentials migrate correctly.
- Review permissions and privacy disclosures for the exact features being shipped.
