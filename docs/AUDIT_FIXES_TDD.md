# Savior audit fixes

The test journeys came from the 14-finding repository audit and the confirmed implementation decisions. The local checkpoint commits keep the test failures and the fixes in order.

| User journey | RED evidence | GREEN evidence |
| --- | --- | --- |
| Record separate purchases with the same bank sender and amount | `SmsParserAndRefundTest.distinctSmsIdsWithEqualAmountsRemainSeparate` failed on the second write | Both SMS IDs survive, and existing SMS parser tests pass |
| Recover from an inbox read failure and rescan safely | `QueryReadinessTest.inboxQueryWithoutAProviderFailsRatherThanReturningAnEmptyLedger` failed because the reader returned an empty list | A missing cursor fails the scan. The rescan query test confirms that earlier months, manual rows, and refund settlements survive |
| Record separate refunds and match a purchase that can still be refunded | `QueryReadinessTest.refundSkipsExhaustedDebitsAndKeepsDistinctBankMessages` picked the exhausted purchase | The query picks an eligible purchase and preserves distinct refund messages |
| Open a vault without leaving the ledger partially changed | `VaultReadinessTest.databaseFailureRollsBackPreviouslyWrittenMerchantRules` failed after replacing a merchant rule | The injected expense insert error rolls back the rule write. The portable-vault and local-snapshot suites pass |
| See the same category total in Analytics and budget alerts | The new `categoryTotalsExcludeBlacklistedPurchasesAndNetUnmatchedRefunds` test could not compile without shared category accounting | The shared total excludes blacklisted purchases and reconciles an unmatched refund by category |
| Know whether system inference actually ran | Existing emulator-free tests treated deterministic fallback as an AI result | The fallback still categorizes valid messages and explicitly reports local rules |
| Read foreign transactions in the chosen display currency | `ExchangeRateTest` could not compile without a conversion path | The tests cover preserving original values, pending conversion, and switching display currencies without compounding conversions. Room migration tests cover versions 1 through 8 |
| Save a manual transfer on Android | The audit device suite missed the submission callback once | The stabilized test checks both inputs and waits for submission. All 26 device tests passed |
| Release with the expected signing certificate | The previous workflow checked that an APK file existed | The local signed build verified against the pinned SHA-256 certificate. A mismatch probe was rejected |

## Verification

- `./gradlew testDebugUnitTest lintDebug verifyRoborazziDebug assembleDebug` passed. The test run reported 155 tests, zero failures, and zero skips.
- `./gradlew assembleDebugAndroidTest` built the test APK. Running both debug APKs through AndroidJUnitRunner on an isolated Android 16 emulator passed 26 tests.
- `./gradlew --no-configuration-cache assembleRelease` succeeded with the local v3 upload key. `apksigner verify --print-certs` verified the release APK.
- The published v2.5 APK exported a SAV1 vault containing 40 sample transactions. After installing the signed v3 APK and removing only its default sample entries, the v3 app restored all 40 transactions through the Android document picker on the isolated emulator.
- A Frankfurter historical request for USD to INR returned a matching rate. The application retains the original money in the database and portable vault.
- `bash .githooks/pre-commit` and `git diff --check` passed.

The Gradle `createDebugUnitTestCoverageReport` task reported 4% app-wide instruction coverage and 7% branch coverage. The report covers the unit run. Combined unit and device coverage was unmeasured, and the 80% goal remains unverified. The new GitHub Actions emulator job and tag publishing workflow have yet to run on this branch.
