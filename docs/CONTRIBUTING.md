# Contributing to Savior

Install JDK 21 and Android SDK 36.1. Set `ANDROID_HOME` or open the project in Android Studio to configure `local.properties`. Install Platform Tools and an Android emulator or connect a test device. The app supports Android API 24 through 36. [App build configuration](../app/build.gradle.kts)

<!-- AUTO-GENERATED: gradle-commands -->
| Command | Purpose |
| --- | --- |
| `./gradlew testDebugUnitTest` | Run JVM and Robolectric tests in `app/src/test/`. |
| `./gradlew verifyRoborazziDebug` | Compare Compose screenshot baselines. |
| `./gradlew lintDebug` | Run Android Lint. |
| `./gradlew assembleDebug` | Build the debug APK in `app/build/outputs/apk/debug/`. |
| `./gradlew assembleRelease` | Build the optimized release APK in `app/build/outputs/apk/release/`. Defaults to unsigned without signing configuration. |
| `./gradlew connectedDebugAndroidTest` | Run instrumented tests in `app/src/androidTest/` on a device or emulator. |
<!-- END AUTO-GENERATED: gradle-commands -->

Use synthetic SMS and transaction data in tests. Keep parser and ledger regression coverage in the JVM suite. Use the instrumented suite for changes that depend on Android or Compose interactions. Run only the posted-notification routing tests with `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.NotificationRoutingTest`.

- Follow the [design tokens](../DESIGN.md) and [repository guardrails](../AGENTS.md). Run `bash .githooks/pre-commit` to check UI colors, notification copy, and relative Markdown links.
- In the pull request, describe the behavior change and list the verification performed. Include screenshots for visual changes and migration coverage for schema changes.
- Check the [CI workflow](../.github/workflows/ci.yml) for the checks run on GitHub.
