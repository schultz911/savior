# Savior (Savio₹)

![Savior Logo](app/src/main/res/mipmap-xxxhdpi/ic_savio_launcher.png)

Local-first SMS expense tracker for Android.

[![Platform](https://img.shields.io/badge/Platform-Android_7.0+_(API_24--36)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Room](https://img.shields.io/badge/Room_DB-v11_(KSP)-4285F4?logo=sqlite&logoColor=white)](https://developer.android.com/training/data-storage/room)
[![Encryption](https://img.shields.io/badge/Security-AES--256--GCM_+_Android_Keystore-success)](#security-and-cryptography)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)
[![Android CI & Guardrails](https://github.com/schultz911/savior/actions/workflows/ci.yml/badge.svg?branch=main)](#building-and-testing)

[Features](#features) |
[Architecture](#architecture) |
[AI categorization](#ai-categorization) |
[Security](#security-and-cryptography) |
[Getting started](#getting-started) |
[Building and testing](#building-and-testing) |
[Project structure](#project-structure)

## Overview

Savior (Savio₹) is a local-first personal finance tracker for Android, built with Jetpack Compose and Material 3.

Savior stores your ledger on your device. Savior reads transactional SMS messages from Indian banks, UPI apps, and credit card issuers, parses debits and refunds locally, and tracks spending without bank logins or cloud sync.

Categorization runs in three tiers: optional OpenRouter classification with your own API key, then on-device AICore when available and local rules as fallback. OpenRouter receives eligible bank alerts in full, including the sender and any account details or payment references in the message.

## Features

### Real-time SMS processing

- Regex parser tuned for Indian banks (HDFC, SBI, ICICI, Axis, Kotak, Amex, PNB, IndusInd, Federal Bank) and UPI/card apps (Google Pay, PhonePe, Paytm, CRED).
- Classifies transactions into `MERCHANT`, `P2P` (transfers), `SELF` (transfers between your own accounts), and `CREDIT_CARD` (bill payments).
- Pairs credits and refunds (`isRefundOrReversal`) against original merchant debits and deducts refunded amounts with non-negative clamping.
- Flags duplicate spends within 120 seconds and ±20% amount; tapping the alert opens a side-by-side sheet to keep one entry and delete the rest, or keep all.
- Detects transfers to unlabeled accounts or VPAs, lets you name the recipient or mark it as `Self`, and saves a directional rule for future messages.
- Supports bulk selection and deletion from the pinned action bar. Enter selection with a long press or **Select** in the Transactions header.
- The **+** menu offers **Add Transaction** and **Parse SMS**. Parse SMS offers a scrollable instrument picker with search when more than five instruments are available. Choosing an instrument updates the draft, and the review form opens before saving.
- Hold **Scan Inbox** until the confirmation opens. **Reset & Rescan** rebuilds the selected month from eligible SMS, including previously processed messages. The rebuild replaces that month’s transactions, including manual entries. If no transactions can be imported, clearing the month requires a second confirmation.
- `WorkManager` inbox catch-up (`SmsCatchUpWorker`) imports historical SMS messages off the main thread without triggering notification floods.

### Hybrid AI categorization

- Tier 1 (local deterministic engine): classifies messages using compiled regexes, merchant memory, and custom user rules. Runs offline in under 1 ms.
- Tier 2 (on-device AICore): uses hardware NPU models (`com.google.android.aicore` or `com.samsung.android.rubin.app`) on compatible Pixel and Samsung devices.
- Tier 3 (cloud LLM via OpenRouter): opt-in first parser for eligible financial SMS using `anthropic/claude-haiku-5.5` (or a model you pick). Includes circuit breakers, rate-limit cooldowns, and saved merchant rules that take precedence on insertion.

### Instruments and liquidity

- Collapses fragmented SMS formats (`A/CXXXX`, `A/cXXXX`, `Card ••4821`, `Millennia Card`) into canonical payment instruments.
- Clubs transactions sharing the same last 4 digits into one account.
- Alerts once when an SMS uses an unseen account number or last-4 suffix, and surfaces registration prompts on unregistered chips and cards to save bank names, nicknames, and markers. Long-press any instrument chip to edit it.
- Groups spending balances across Credit Cards, Savings/Current Accounts, Cash, and Wallets.

### Analytics and charts

- Spend breakup donut chart with category slices, totals, percentages, and inline category budget limits.
- Daily burndown velocity chart comparing cumulative spend against an ideal budget slope, with month-end extrapolation.
- Month-by-month calendar ledger with integer-arithmetic month-over-month deltas.
- 12-month chart with year switching. It shows spending immediately and adds the salary comparison after monthly salary is set.
- Blacklisting a merchant hides its transactions from the Dashboard, search, and Analytics and excludes them from Net Spend. Remove the merchant from **Settings > Blacklisted Merchants** to see its transactions again.
- Merchant detail sheet showing transaction history, frequency, recurring status, and custom category rules.

### Spend radar and notifications

All notifications use an icon-free Ledger Ticker layout: no right-side large icons, no unicode emojis, concise single-line collapsed headers, and `InboxStyle` expanded rows.

- Category limit alerts at 80% and 100% open the Ledger filtered to the alerted category and month.
- Velocity alerts and the weekly digest open Analytics.
- Anomaly spike alerts open the exact transaction. Uncategorized-spend alerts open Assign Category, and their Dining, Groceries, and Shopping actions apply the category directly.
- Instrument and transfer alerts open Configure Instrument and Identify Unknown Transfer.
- Recurring bill radar with upcoming reminders and reconciliation against mismatched current-month transactions, plus optional alias rules for future months.
- Bill reminders open Recurring Commitments. The weekly digest arrives on Sunday evenings.

### Live expenditure HUD

- Persistent status-bar notification showing today's spend, month-to-date total, remaining daily allowance, and budget pace.
- Tapping the Live HUD or **Open Ledger** opens the Ledger. **Add Spend** opens Add Transaction. Budget pace is unavailable until a monthly budget is set.
- App launcher shortcuts for "Log Cash" and "Sync SMS".

### Appearance and adaptive layout

- Light (Banknote Forest Split) and Dark (Deep Forest-Charcoal) themes selectable under Settings > Appearance (`System`, `Light`, `Dark`), with WCAG 2.2 AA contrast and reduced-motion fallbacks.
- Adaptive layouts across phones and tablets: floating bottom bar on phones, `NavigationRail` and width-capped content on `>=600dp` screens, and side-by-side burndown and category charts on `>=768dp` tablets.
- Nine Settings action sheets covering security, AI classifier, income and category limits, recurring rules, exports, and an in-app Help & FAQ guide.
- Drag a bottom sheet down about one-third of the screen to close it. Drag a shorter sheet nearly its full height. **Assign Category** and **Edit Merchant Name** use the same compact category pills.

### Privacy, security, and exports

- Local database snapshots use device-bound AES-256 keys stored in Android Keystore (`SnapshotSecretStore`).
- Biometric app lock via `BiometricPrompt` (Fingerprint, Face Unlock, or Device PIN/Pattern) with configurable timeouts (Immediate, 30s, 1m, 5m).
- Portable `.savior` backup vaults compressed with GZIP and encrypted with AES-256-GCM using `SAV2` PBKDF2-HMAC-SHA256 key derivation (120,000 iterations, with `SAV1` backward-compatible restore). Exports require a passphrase of at least 8 characters; restores verify magic headers, payload bounds, and authentication tags.
- Off-main-thread multi-tab Excel export (`.xls`) shared via Android `FileProvider`.
- No analytics SDKs, no ads, and `allowBackup="false"`. When conversion is needed, Savior requests public [Frankfurter reference rates](https://frankfurter.dev/) using only the currency pair and transaction date. Foreign amounts stay pending until a rate is available. OpenRouter requires an API key.

## Architecture

Savior uses MVVM with a Repository layer and unidirectional data flow powered by Kotlin Coroutines and `StateFlow`.

```mermaid
graph TD
    subgraph Ingestion ["1. INGESTION & PARSING"]
        SMS[Incoming SMS / Inbox Sync] --> Receiver[SmsReceiver / SmsCatchUpWorker]
        Receiver --> Gate[Local financial SMS filter]
        Manual[Manual Transaction] --> Repo[ExpenseRepository]
    end

    subgraph Intelligence ["2. AI & CATEGORIZATION PIPELINE"]
        Gate --> CloudAI[OpenRouter when configured]
        Gate -- No key --> AICore[On-device AICore when available]
        CloudAI -- Fallback --> AICore
        AICore -- Fallback --> Parser[Local regex parser]
        CloudAI --> Rules[Validation and merchant rules]
        AICore --> Rules
        Parser --> Rules
    end

    subgraph DataLayer ["3. STORAGE & SECURITY"]
        Rules --> Repo
        Repo --> RoomDB[(Room SQLite DB v11)]
        Repo --> Prefs[ExpensePreferences]
        RoomDB -. Keystore .- SnapSec[SnapshotSecretStore]
        RoomDB -. Backup/Restore .- Vault[AES-256-GCM Backup Vault]
    end

    subgraph DomainUI ["4. REACTIVE STATE & PRESENTATION"]
        RoomDB --> Flow[ExpenseViewModel StateFlows]
        Prefs --> Flow
        Flow --> Dashboard[SavioScreenTab: DASHBOARD]
        Flow --> Analytics[SavioScreenTab: ANALYTICS]
        Flow --> Settings[SavioScreenTab: SETTINGS]
    end

    subgraph Services ["5. BACKGROUND & ALERTS"]
        Repo --> AlertMgr[SpendAlertManager]
        Repo --> NotifService[LiveExpenditureNotificationService]
        AlertMgr --> SysNotif[System Notifications & Category Actions]
        Repo --> DigestWorker[WeeklySpendDigestWorker]
    end
```

Root screens in `MainActivity.kt` isolate high-frequency `allExpenses` updates from the Dashboard so Analytics and Settings `StateFlow`s stay scoped to their own tabs. Multi-parameter searches, aggregates, burndown curves, and 12-month trend calculations run on `Dispatchers.Default` via `.flowOn()`. Date formatters and calendar instances inside list rows are cached to limit allocation churn during scrolling.

## AI categorization

| Tier | Engine | Latency | Network | Behavior |
| :--- | :--- | :--- | :--- | :--- |
| Tier 1 | Deterministic local engine | `< 1 ms` | None | Matches compiled regexes, custom merchant rules, and saved category memory. |
| Tier 2 | On-device AICore | `~ 150 ms` | None | Runs NPU models (`com.google.android.aicore` or `com.samsung.android.rubin.app`) on supported hardware. |
| Tier 3 | Cloud OpenRouter LLM | `~ 600 ms` | HTTPS | Sends the full text and sender of eligible bank SMS to `anthropic/claude-haiku-5.5` (or your chosen model) via OpenRouter. |

Cloud requests stop on invalid API keys or repeated 4xx/5xx responses during batch scans, enforce cooldown timers on rate limits, and cache resolved merchants in SQLite so future messages stay on Tier 1.

## Security and cryptography

```text
┌─────────────────────────────────────────────────────────────┐
│                    User Interface / Jetpack Compose         │
├─────────────────────────────────────────────────────────────┤
│   [ Biometric Lock Screen: Fingerprint / Face / PIN ]       │
├─────────────────────────────────────────────────────────────┤
│   Room Database (v11)  │   Device Snapshot Secret            │
│   (SQLite on Flash)   │   (Android Keystore Hardware Key)   │
├───────────────────────┴─────────────────────────────────────┤
│   Encrypted Vault Export:                                   │
│   JSON Payload -> GZIP Stream -> AES-256-GCM (PBKDF2 Key)   │
└─────────────────────────────────────────────────────────────┘
```

1. Local database snapshots are sealed with AES-256 keys generated inside Android Keystore so keys cannot be extracted from app storage. Once a device-bound snapshot exists internally, shared external storage is no longer scanned.
2. Biometric lock evaluates lock state before initial composition, unmounts financial screens and modals while locked, and clears session state on timeout or backgrounding.
3. Portable vault exports derive keys with `SAV2` PBKDF2-HMAC-SHA256 (120,000 iterations, random salt; `SAV1` backward-compatible on restore) and encrypt GZIP-compressed JSON with AES-256-GCM and bounded decompression limits.
4. All notifications set `VISIBILITY_PRIVATE` with redacted lock-screen summaries, and internal notification taps route through a non-exported trampoline activity.
5. The manifest declares `allowBackup="false"`, `usesCleartextTraffic="false"`, and no advertising IDs, analytics services, or location permissions.

## Project structure

<!-- AUTO-GENERATED: project-structure -->
```text
savior/
├── .github/workflows/ci.yml               # CI guardrails, unit tests, lint, Roborazzi, APKs
├── .github/workflows/release.yml          # Tag-triggered signed GitHub Release + SHA256SUMS
├── .githooks/pre-commit                   # Local Zero-Hex, Zero-Emoji, and link guardrails
├── app/
│   ├── schemas/                           # Exported Room DB schemas (v11)
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml        # Permissions, services, receivers, queries
│   │   │   ├── java/com/example/
│   │   │   │   ├── MainActivity.kt        # Compose host, fail-closed lock, navigation, modals
│   │   │   │   ├── InternalNotificationRouterActivity.kt # Non-exported notification trampoline
│   │   │   │   ├── SpendTrackerApplication.kt # App lifecycle and WorkManager setup
│   │   │   │   ├── ai/                    # AICore, OpenRouter client/categorizer, session guard
│   │   │   │   ├── data/                  # Room v11 DB, entities, DAOs, repository, prefs
│   │   │   │   ├── engine/                # SpendLedger and RecurringDetectionEngine
│   │   │   │   ├── receiver/              # BootReceiver, CategoryActionReceiver, SmsReceiver
│   │   │   │   ├── security/              # AppSecurityManager and SnapshotSecretStore
│   │   │   │   ├── service/               # Alerts, HUD service, WorkManager workers
│   │   │   │   ├── sms/                   # SmsParser, SmsReader, ParsedSms, sample data
│   │   │   │   ├── ui/
│   │   │   │   │   ├── ExpenseViewModel.kt
│   │   │   │   │   ├── components/        # Cards, charts, analytics, settings & action sheets
│   │   │   │   │   └── theme/             # Color.kt (Light/Dark LocalSavioColors), Type.kt, Theme.kt
│   │   │   │   └── util/                  # Backup vaults, Excel export, Formatters, InputValidation, InstrumentResolver
│   │   │   └── res/                       # Fonts (Host Grotesk), drawables, mipmaps, themes
│   │   ├── test/                          # JVM, Robolectric, and Roborazzi tests
│   │   └── androidTest/                   # Android and Compose instrumented tests
│   └── build.gradle.kts                   # App module build config (v3.1.5 / versionCode 47)
├── docs/
│   ├── CODEMAPS/                          # Token-lean architecture, UI, data, dependency maps
│   ├── adr/                               # Architecture Decision Records (0001-0003)
│   └── OPTIMIZATION_LOG.md                # Archived optimization and sanitization log
├── gradle/libs.versions.toml              # Dependency version catalog
├── AGENTS.md                              # Repo navigation index and guardrails
├── DESIGN.md                              # Banknote Forest Split design tokens and patterns
├── GLOSSARY.md                            # Canonical domain vocabulary
├── PRODUCT.md                             # Product scope, principles, and constraints
├── build.gradle.kts                       # Root Gradle config
└── settings.gradle.kts                    # Gradle settings
```
<!-- END AUTO-GENERATED: project-structure -->

## Getting started

### Prerequisites

- Android Studio Ladybug (2024.2.1+) or newer
- JDK 21 (Gradle and CI run on JDK 21; bytecode targets Java 11)
- Android SDK 36.1, `minSdk = 24` (Android 7.0 to Android 16)
- Physical Android device or emulator (the app includes a built-in SMS workbench with mock bank presets for emulator testing)

### Clone the repository

```bash
git clone https://github.com/schultz911/savior.git
cd savior
```

### Environment variables (optional)

<!-- AUTO-GENERATED: env-vars -->
| Variable | Required | Description | Example |
| --- | --- | --- | --- |
| `KEYSTORE_PATH` | For a locally signed release | Absolute path to the release upload keystore. | `/absolute/path/to/my-upload-key.jks` |
| `STORE_PASSWORD` | When `KEYSTORE_PATH` is set | Password for the release upload keystore. | `your-keystore-password` |
| `KEY_PASSWORD` | When `KEYSTORE_PATH` is set | Password for the `upload` key alias. | `your-upload-key-password` |
<!-- END AUTO-GENERATED: env-vars -->

To create a local signing configuration, copy the template, fill in the values, and export them from your shell before running Gradle.

```bash
cp .env.example .env
```

OpenRouter API keys can be entered directly inside the app under Settings > AI Classifier without rebuilding.

## Building and testing

<!-- AUTO-GENERATED: commands -->
| Command | Purpose |
| --- | --- |
| `./gradlew testDebugUnitTest` | Run JVM and Robolectric tests in `app/src/test/`. |
| `./gradlew verifyRoborazziDebug` | Compare Compose screenshot baselines. |
| `./gradlew lintDebug` | Run Android Lint. |
| `./gradlew assembleDebug` | Build the debug APK in `app/build/outputs/apk/debug/`. |
| `./gradlew assembleRelease` | Build the optimized release APK in `app/build/outputs/apk/release/`. Defaults to unsigned without signing configuration. |
| `./gradlew connectedDebugAndroidTest` | Run instrumented tests in `app/src/androidTest/` on a device or emulator. |
<!-- END AUTO-GENERATED: commands -->

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat`.

See the [contributing guide](docs/CONTRIBUTING.md) and [release and recovery runbook](docs/RUNBOOK.md).

### CI guardrails

`.github/workflows/ci.yml` runs on every push and pull request to `main`/`master` using JDK 21:

```bash
# Zero-Hex UI guardrail (must return zero matches)
grep -rn "Color(0x" app/src/main/java/com/example/ui/ app/src/main/java/com/example/MainActivity.kt | grep -v "Color.kt"

# Zero-emoji notification guardrail (must return zero matches)
grep -rnE "⚠️|⚡|💳|🔀|🔍" app/src/main/java/com/example/service/ app/src/main/java/com/example/receiver/
```

## Pre-built APKs

Signed release APKs are published automatically on [GitHub Releases](https://github.com/schultz911/savior/releases) via [`.github/workflows/release.yml`](.github/workflows/release.yml) whenever a `v*` tag is pushed.

#### Move your ledger from v2.5 to v3

Android requires a fresh installation because v3 uses a new signing certificate.

1. In v2.5, open Settings and export a portable encrypted vault. Save it in Downloads or another folder outside Savior, and keep the passphrase. Verify the file is present before uninstalling. A device-bound snapshot will be lost when you uninstall.
2. Uninstall v2.5 and install the signed v3 APK.
3. On the fresh v3 installation, open Settings before scanning the SMS inbox. Fresh installs start empty. If you previously installed a version that added starter examples, use **Review demo transactions** in Settings to preview and remove identifiable examples.
4. Open **Encrypted Vault & Excel Export**, choose **Restore from Vault**, and select the saved file. Confirm your transactions and rules are present before deleting the vault.

Install a downloaded release APK via ADB:

```bash
adb install -r app-release.apk
```

## Permissions

| Permission | Purpose | Details |
| :--- | :--- | :--- |
| `RECEIVE_SMS` | Core | Reads incoming bank and UPI SMS alerts in real time. |
| `READ_SMS` | Core | Imports historical transactions during first launch or manual sync. |
| `POST_NOTIFICATIONS` | Alerts and HUD | Shows budget alerts, duplicate warnings, and the live expenditure HUD. |
| `RECEIVE_BOOT_COMPLETED` | Background sync | Restores the live HUD and recurring bill checks after reboot. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Optional | Prevents OEM battery managers from stopping real-time alerts. |
| `INTERNET` | Optional | Used for reference exchange rates and OpenRouter parsing when configured. |

Savior does not request contacts, broad external storage, microphone, location, or broad package visibility queries.

## Contributing

1. Fork the repository and create a branch (`git checkout -b feature/my-change`).
2. Follow the design tokens in [`DESIGN.md`](DESIGN.md) and repo guardrails in [`AGENTS.md`](AGENTS.md).
3. Run `./gradlew testDebugUnitTest connectedDebugAndroidTest assembleDebug` and the Zero-Hex / zero-emoji checks before opening a pull request.

## License

Apache License 2.0.
