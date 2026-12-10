<!-- Generated: 2026-12-10 | Files scanned: 79 | Token estimate: ~480 -->
# Dependencies and Build Codemap

Source of truth: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `.github/workflows/`.

## Toolchain and SDK

- Android Gradle Plugin: `9.1.1` | Kotlin Compose plugin: `2.2.10` | KSP: `2.3.5` | JDK: `21` (Java `11` bytecode)
- `compileSdk`: 36.1 | `minSdk = 24` (Android 7.0) | `targetSdk = 36` (Android 16)
- `applicationId = "com.aistudio.spendtracker.spndtr"` | `versionCode = 47` | `versionName = "3.1.5"`

## Runtime Libraries

- **UI**: Compose BOM `2025.09.01` (Material 3 `1.4.0` provides `SheetState` distance and velocity thresholds), `activity-compose:1.10.1`, `lifecycle-*:2.8.7`
- **Persistence & Background**: `room-runtime` / `room-ktx` / `room-compiler:2.7.0`, `work-runtime-ktx:2.10.0`
- **Security**: `androidx.biometric:1.1.0`, `fragment-ktx:1.8.6`
- **Optional Cloud AI (Tier 3)**: `retrofit:2.12.0`, `converter-moshi:2.12.0`, `moshi-kotlin:1.15.2`, `okhttp:4.12.0`, `logging-interceptor:4.12.0` (disabled in release)
- **Exchange rates**: Frankfurter public historical rates via OkHttp. Requests carry the currency pair and date.
- **Async**: `kotlinx-coroutines-core` / `kotlinx-coroutines-android:1.10.2`

## Test Libraries

- Unit & Robolectric: `junit:4.13.2`, `robolectric:4.16.1`, `kotlinx-coroutines-test:1.10.2`, `roborazzi:1.59.0`
- Instrumented E2E: `compose-ui-test-junit4`, `espresso-core:3.7.0`, `androidx.test.ext:junit:1.3.0`, `runner:1.6.2`

## CI and Release Automation

- `.github/workflows/ci.yml`: Zero-Hex, Zero-Emoji, Markdown link guardrails + `testDebugUnitTest`, `verifyRoborazziDebug`, `lintDebug`, `assembleDebug`, `assembleRelease`.
- `.github/workflows/release.yml`: Tag `v*` trigger runs emulator tests before building and publishing; fails fast without `KEYSTORE_B64`/`STORE_PASSWORD`/`KEY_PASSWORD`, verifies signed `app-release.apk`, publishes `SHA256SUMS.txt`.
- `.githooks/pre-commit`: Local mirror of the CI static guardrails.
