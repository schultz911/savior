# Release and recovery runbook

## Publish an Android release

<!-- AUTO-GENERATED: release-workflow -->
1. Set `versionName` and increase `versionCode` in the [app build configuration](../app/build.gradle.kts). Update the version assertion in [LedgerInstrumentAndBackupTest.kt](../app/src/test/java/com/example/LedgerInstrumentAndBackupTest.kt).
2. Push the release commit and its `v*` tag. The [release workflow](../.github/workflows/release.yml) runs the API 36 emulator suite before unit tests, screenshot verification, lint, and the optimized release build.
3. The signing job requires GitHub secrets `KEYSTORE_B64`, `STORE_PASSWORD`, and `KEY_PASSWORD`. It checks the APK against the pinned release certificate and publishes `app-release.apk` and `SHA256SUMS.txt` on [GitHub Releases](https://github.com/schultz911/savior/releases).
<!-- END AUTO-GENERATED: release-workflow -->

Download both published assets and run `shasum -a 256 -c SHA256SUMS.txt` beside the APK. Run `apksigner verify --print-certs app-release.apk` and compare the signer with the fingerprint pinned in the release workflow. Use `aapt dump badging app-release.apk` to verify the application ID, version name, and version code.

## Triage and recovery

| Symptom | Check or action |
| --- | --- |
| Release is missing | Inspect the tagged run in GitHub Actions. The release job waits for the emulator job and requires all three signing secrets. |
| Signed APK cannot upgrade an existing installation | Check the app version code and signer. Cross-signer upgrades require a fresh installation. Export and verify a portable vault before uninstalling. |
| New or historical SMS cannot be read | Check Savior's SMS permissions in Android settings and any restricted setting that prevents the app from receiving the permission. Try **Scan Inbox** after access is restored. |
| A notification opens an unexpected screen | Reproduce with a newly posted alert and note its type and whether the body or a named action was tapped. Run [NotificationRoutingTest](../app/src/androidTest/java/com/example/NotificationRoutingTest.kt) on an emulator with notifications enabled. |
| A selected month needs rebuilding | Hold **Scan Inbox** until **Reset & Rescan** opens. Review the selected month before confirming. The rebuild replaces that month’s records, including manual entries. Export a portable vault first if any existing edits need to be kept. |
| A shipped update needs to be rolled back | Prepare a forward release with the fix or revert and a higher version code. Preserve compatibility with any schema migrations already applied on users’ devices. |

Savior runs on the device. Use GitHub Actions and release asset checks to monitor publishing. Report incidents through [GitHub Issues](https://github.com/schultz911/savior/issues) with the version, Android version, and redacted reproduction steps.
