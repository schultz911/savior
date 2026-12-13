# Contributing to Savior

Install JDK 21 and Android SDK 36.1. Set `ANDROID_HOME` or open the project in Android Studio to configure `local.properties`. Install Platform Tools and an Android emulator or connect a test device. The app supports Android API 24 through 36. [App build configuration](../app/build.gradle.kts)

<!-- AUTO-GENERATED: gradle-commands -->
| Command | Purpose |
| --- | --- |
| `./gradlew testDebugUnitTest` | Run JVM and Robolectric tests in `app/src/test/`. |
| `./gradlew verifyRoborazziDebug` | Compare Compose screens with the images in `app/src/test/screenshots/`. |
| `./gradlew lintDebug` | Run Android Lint. |
| `./gradlew assembleDebug` | Build the debug APK in `app/build/outputs/apk/debug/`. |
| `./gradlew assembleRelease` | Build the optimized release APK in `app/build/outputs/apk/release/`. Defaults to unsigned without signing configuration. |
| `./gradlew connectedDebugAndroidTest` | Run the full debug suite on a disposable Android 16 emulator. Tests can clear app data. |
| `./gradlew -PoptimizedSmoke=true connectedReleaseAndroidTest` | Unset `KEYSTORE_PATH` first. The debug-signed `.smoke` app launches and restores a synthetic Vault into a second in-memory Room database. Outputs go to `app/build/optimizedSmoke/`. |
| `./gradlew testDebugUnitTest --tests com.example.InterfaceStateRegressionTest` | Check transaction labels, conversion coverage, percentages, refund notices and bill matching. |
| `./gradlew assembleDebugAndroidTest` | Build the instrumentation APK without launching a device. |
| `./gradlew testDebugUnitTest --tests com.example.SchemaMigrationTest` | Upgrade exported Room schemas 7 through 14 and check row preservation and query plans. |
| `bash .github/check-emulator.sh` | With `adb` on your path, check that a disposable emulator has booted and its foreground window is stable. |
| `bash .githooks/pre-commit` | Check Compose colors, notification symbols and local links in the four root documents listed in the hook. |
<!-- END AUTO-GENERATED: gradle-commands -->

Use synthetic SMS and transaction data in tests. Keep parser and ledger regression coverage in the JVM suite. Use the instrumented suite for changes that depend on Android or Compose interactions. Run only the posted-notification routing tests with `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.NotificationRoutingTest`.

- Follow the [design tokens](../DESIGN.md) and [repository guardrails](../AGENTS.md). Run `bash .githooks/pre-commit` to check UI colors, notification copy, and relative Markdown links.
- In the pull request, describe the behavior change and list the verification performed. Include screenshots for visual changes and migration coverage for schema changes.
- Check the [CI workflow](../.github/workflows/ci.yml) for the checks run on GitHub.

<!-- AUTO-GENERATED: verification-checklist -->
## Before submitting

- [ ] Run `./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug assembleDebug assembleRelease` with JDK 21. Review any screenshot changes in both themes.
- [ ] Add deterministic cases under `app/src/test/`. For a change in spending logic, compare complete, partially converted and pending-only data. Check future entries, excluded rows and linked refunds separately.
- [ ] For a Room change, commit the exported JSON. [ProductionAuditFixesTest](../app/src/test/java/com/example/ProductionAuditFixesTest.kt) exercises migration SQL. [SchemaMigrationTest](../app/src/test/java/com/example/SchemaMigrationTest.kt) opens earlier schemas through Room and checks the indexes.
- [ ] Run `connectedDebugAndroidTest` on a disposable API 36 emulator for UI changes. Record screen size, theme and locale. Check forms with the keyboard open and long lists at a row boundary. The [emulator workflow](../.github/workflows/emulator.yml) also checks launch, lock and notification routing on APIs 24, 30 and 33.
- [ ] Run the hook and `git diff --check`. Report which checks ran, reused results or could not run.
<!-- END AUTO-GENERATED: verification-checklist -->

## Release dependencies

After an intentional runtime dependency change, run `./gradlew :app:dependencies --configuration releaseRuntimeClasspath --write-locks` and review the changes to [the app lockfile](../app/gradle.lockfile). Run `./gradlew assembleRelease` without lock updates before submitting.
