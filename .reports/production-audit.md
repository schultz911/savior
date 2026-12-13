# Savior production audit · 14 December 2026

**84/100 · Launchable with caveats.** No confirmed release blocker remained in the local checks. The score is capped because the hosted CI matrix has yet to run against this working tree.

## Release under review

Savior 3.1.6 (48), Room 15, Android API 24–36. The audit covered the working tree on top of `e8fbce0`, including staged, unstaged and untracked files. The [codemap report](codemap-diff.txt) records the production Kotlin digest. The scan covered 93 production Kotlin files plus tests, resources, schemas, dependency locks, build configuration, hooks, release scripts and workflows.

The app stores the ledger locally. I reviewed startup and lock handling, notification routing, SMS permissions and parsing, AI and rate requests, transactions, refunds, bills, worker retries, migrations, exports, vault restore, and the [forward recovery plan](../docs/RUNBOOK.md). Savior records payments. It has no payment processor, server endpoints or fulfillment webhooks to test.

## Findings and fixes

| Finding | Change and evidence |
| --- | --- |
| A missing or unknown model label could suppress a debit. A refund label could override a local debit. | Both classifiers reject malformed labels. Automatic refunds need local support. Review keeps a local debit when the model calls it a refund. The malformed-label and conflicting-refund regression tests failed before the fix and passed afterward. |
| Leading or trailing whitespace could produce a second ledger entry. | Room now compares the trimmed message during lookup and when assigning inbox IDs. The regression test checks that a second distinct inbox ID still counts. |
| Two identical debits arriving seconds apart appeared as one until the next inbox scan. | The Android 16 emulator reproduced this with two distinct provider IDs. The worker checks the sent timestamp and retries briefly while Android saves the SMS. The test provider covers a stale row followed by the current row. |
| An inbox exception skipped conversion and reminders. | The catch-up worker attempts each step independently, preserves cancellation and bounds retries. Worker tests cover failures on the first and last attempts. |
| SMS decoding and a legacy Live bar refresh could bypass existing error handling. | Decoding runs inside the protected broadcast lifetime. The service isolates refresh errors and still stops itself. These were code review findings. No device crash was reproduced. |
| UI checks raced dialog and validation transitions. | Picker, refund and manual-entry tests wait for the relevant UI state. The first full run failed on the payee error. The second timed out on the refund error while the keyboard moved the sheet. The validation tests now invoke the enabled button through Compose semantics. Separate tests still exercise touch input. |

## Local verification

| Check | Final result |
| --- | --- |
| JVM and Roborazzi | 354 passed, including 11 screenshot tests |
| Android 16 emulator | 57 passed, none skipped |
| Live SMS replay | Both identical synthetic charges appeared before a scan. The OTP added no entry. Two scans advanced the sync timestamp and kept exactly two charges. |
| Optimized Android 16 smoke test | Launch and encrypted Vault restore passed |
| Build and release | Debug and minified release APKs built. Packaged manifest and version checks passed. The version guard rejected the older tag. |
| Repository | Local pre-commit checks and Git whitespace checks passed |

Android lint reported 82 existing warnings and zero errors. The warnings concern library versions, Kotlin and Compose conventions, API 25 shortcuts and vector drawing costs. No warnings were suppressed. One focused JVM run failed before the test body while Robolectric loaded fonts. The focused rerun and full suite passed.

## Before publishing

Include the untracked emulator script, Room 15 schema and optimized test sources and rules in the release revision. Run hosted CI for API 24, 30, 33 and 36. Verify upgrade and SMS permissions on a physical phone with the production signer. The regular release APK was unsigned. The optimized test used the separate debug-signed smoke package. Live OpenRouter, AICore and exchange-rate service responses were outside this local audit.
