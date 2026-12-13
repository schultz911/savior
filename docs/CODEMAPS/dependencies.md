<!-- Generated: 2026-12-14 | Files scanned: 93 | Token estimate: ~650 -->
# Dependencies and Build Codemap

See `gradle/libs.versions.toml`, `app/build.gradle.kts` and `.github/workflows/`. The wrapper pins Gradle 9.3.1 and its SHA-256 digest. `app/gradle.lockfile` locks `releaseRuntimeClasspath`.

## Toolchain and SDK

- Android Gradle Plugin: `9.1.1` | Kotlin Compose plugin: `2.2.10` | KSP: `2.3.5` | JDK: `21` (Java `11` bytecode)
- `compileSdk`: 36.1 | `minSdk = 24` (Android 7.0) | `targetSdk = 36` (Android 16)
- `applicationId = "com.aistudio.spendtracker.spndtr"` | `versionCode = 48` | `versionName = "3.1.6"`

## Runtime Libraries

- **UI**: Compose BOM `2025.09.01` (Material 3 `1.4.0` provides `SheetState` distance and velocity thresholds), `activity-compose:1.10.1`, `lifecycle-*:2.9.4`
- **Persistence & Background**: `room-runtime` / `room-compiler:2.7.0`, `work-runtime:2.10.0`
- **Security**: `androidx.biometric:1.1.0`, `fragment-ktx:1.8.6`
- **Optional OpenRouter client**: `retrofit:2.12.0`, `converter-moshi:2.12.0`, `moshi-kotlin-codegen:1.15.2`, `okhttp:4.12.0`, `logging-interceptor:4.12.0` (disabled in release)
- **Exchange rates**: `data/ExchangeRates.kt` uses OkHttp for Frankfurter `/v2/rates` with a currency pair and date. No AI key is required.
- **Async**: `kotlinx-coroutines-core` / `kotlinx-coroutines-android:1.10.2`

The release signing configuration reads `KEYSTORE_PATH`, `STORE_PASSWORD` and `KEY_PASSWORD` from the build environment. The upload alias is `upload`.

## Test Libraries

- JVM tests use JUnit 4.13.2, Robolectric 4.16.1, `androidx.test:core:1.7.0` and `kotlinx-coroutines-test:1.10.2`. Compose tests use `createComposeRule` with `roborazzi` and `roborazzi-compose` 1.59.0.
- Device tests use `compose-ui-test-junit4`, `espresso-core:3.7.0`, `androidx.test.ext:junit:1.3.0` and `runner:1.7.0`.

## CI and Release Automation

- `.github/workflows/ci.yml`: Zero-Hex, Zero-Emoji, Markdown link guardrails + `testDebugUnitTest`, `verifyRoborazziDebug`, `lintDebug`, `assembleDebug`, `assembleRelease`. A shared workflow runs the emulator matrix.
- `.github/workflows/release.yml` waits for emulator tests. It requires `KEYSTORE_B64`, `STORE_PASSWORD` and `KEY_PASSWORD`. It checks the tag, version code and signer before publishing `app-release.apk` and `SHA256SUMS.txt`.
- `.githooks/pre-commit`: Runs the same checks locally, in CI and before signing.
- `.github/workflows/emulator.yml` runs selected tests on APIs 24, 30 and 33. API 36 runs all debug tests plus `OptimizedSmokeTest` from `androidTestRelease/`. The `optimizedSmoke/` probe uses the debug-signed `.smoke` app to check Vault recovery.
