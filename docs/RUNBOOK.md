# Release and recovery runbook

## Publish an Android release

<!-- AUTO-GENERATED: release-workflow -->
1. Set `versionName` and increase `versionCode` in the [app build configuration](../app/build.gradle.kts). Check that the release commit includes [schema 15](../app/schemas/com.example.data.AppDatabase/15.json), the smoke test sources and both scripts in `.github/`. Verify that `./gradlew` is executable.
2. Run `bash .githooks/pre-commit` and `./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug assembleDebug assembleRelease`. With local tags up to date and `jq` installed, run `bash .github/check-release-version.sh v3.1.6` for this checkout. The [script](../.github/check-release-version.sh) reads the APK metadata, requires an exact tag match and compares the code with the highest other version tag.
3. Check the GitHub secrets `KEYSTORE_B64`, `STORE_PASSWORD` and `KEY_PASSWORD`. Push the release commit and matching `v*` tag. The [release workflow](../.github/workflows/release.yml) waits for the [emulator matrix](../.github/workflows/emulator.yml). APIs 24, 30 and 33 run selected tests. API 36 runs the full debug suite and an optimized smoke test signed with a test key.
4. The runner decodes the keystore, sets `KEYSTORE_PATH` and runs unit tests, screenshot checks, lint and the release build. It checks the tag and requires exactly one signer matching the pinned certificate before publishing `app-release.apk` and `SHA256SUMS.txt` on [GitHub Releases](https://github.com/schultz911/savior/releases). Never publish an unsigned build or one built with `-PallowDebugReleaseSigning=true`.
<!-- END AUTO-GENERATED: release-workflow -->

Download both published assets and run `shasum -a 256 -c SHA256SUMS.txt` beside the APK. Run `apksigner verify --print-certs app-release.apk` and compare the signer with the fingerprint pinned in the release workflow. Use `aapt dump badging app-release.apk` to verify the application ID, version name, and version code.

## Emulator checks

On disposable emulators, run `bash .github/check-emulator.sh` after boot. If the foreground window belongs to System UI or shows an error, inspect the emulator before retrying. The notification tests report the foreground package and window on timeout.

Savior opens Android battery settings without requesting an exemption. Battery optimization can delay background work. Inbox catch-up attempts bill reminders even when exchange refresh fails, and retries transient failures up to three times.

## Triage and recovery

| Symptom | Check or action |
| --- | --- |
| Release is missing | Inspect the tagged run in GitHub Actions. The release job waits for the emulator job and requires all three signing secrets. |
| Signed APK cannot upgrade an existing installation | Check the app version code and signer. Cross-signer upgrades require a fresh installation. Export and verify a portable vault before uninstalling. |
| New or historical SMS cannot be read | Check Savior's SMS permissions in Android settings and any restricted setting that prevents the app from receiving the permission. Try **Scan Inbox** after access is restored. |
| A notification opens an unexpected screen | Reproduce with a newly posted alert and note its type and whether the body or a named action was tapped. Run [NotificationRoutingTest](../app/src/androidTest/java/com/example/NotificationRoutingTest.kt) on an emulator with notifications enabled. |
| A selected month needs rebuilding | Hold **Scan Inbox** until **Reset & Rescan** opens. Review the selected month before confirming. The rebuild replaces that month’s records, including manual entries. Export a portable Vault first to archive the original records. Restore merges matching SMS entries and can keep the rebuilt values, so it may leave out earlier category edits, manual refunds and exclusions. Record those edits before resetting and check them afterward. |
| A shipped update needs to be rolled back | Prepare a forward release with the fix or revert and a higher version code. Preserve compatibility with any schema migrations already applied on users’ devices. |

Savior runs on the device. Use GitHub Actions and release asset checks to monitor publishing. Report incidents through [GitHub Issues](https://github.com/schultz911/savior/issues) with the version, Android version, and redacted reproduction steps.

<!-- AUTO-GENERATED: recovery-checks -->
## Device and data checks

| Situation | Check or recovery |
| --- | --- |
| Moving to another device | Export an encrypted Vault and keep its passphrase separately. Confirm a restore on a disposable profile before removing the original. Excel is unencrypted and cannot restore the ledger. |
| Recovering on the same device | In Settings → Encrypted Vault & Excel Export, Save creates a local snapshot. Up to three are retained. Restore uses the device key for current snapshots. Older snapshots may ask for their original passphrase. |
| Restore added fewer transactions than expected | Review existing matches, newer deletions, linked refunds, limits and rules. Restore merges history. A newer deletion can prevent a transaction from returning. File limits are 25 MiB before and 50 MiB after expansion. |
| A bill is still unpaid | Check the selected month, account, conversion and positive net payment. A confirmed link settles the full estimate. A fully refunded payment cannot settle a bill. |
| Spending appears incomplete | Check the posting time, blocked names, manual exclusion and currency conversion. A pending amount is unknown. Check connectivity before retrying rate retrieval. |
| Live bar or alerts are missing | Check the saved setting, Android notification permission and each channel separately. A future entry can trigger a Live bar refresh when due without a new alert. |

For a failed device test, inspect `app/build/reports/androidTests/connected/debug/index.html`. Record the failing assertion and emulator API before a rerun. To isolate a case, use `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.SaviorE2eTest#parseSmsPicker_searchesLongListAndPreservesDraftOnCancelAndSelection`. Run the full suite again to check for failures that depend on test order.

Use synthetic data for reproductions. Keep SMS bodies, keys, backups and account identifiers out of issue reports.
<!-- END AUTO-GENERATED: recovery-checks -->
