# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
Indian Android users managing personal finances day to day who want automatic visibility into bank, UPI, and credit-card spending without sharing bank credentials or syncing financial history to third-party clouds.

## Product Purpose
Savior (Savio₹) parses transactional SMS messages locally on the user's phone, pairs refunds and reversals, tracks payment instruments and recurring bills, and surfaces budget pacing and anomaly alerts. Success means accurate, low-friction spend awareness and savings pacing with no manual ledger entry and no cloud lock-in.

## Positioning
100% local-first personal finance engine on Android: local SMS screening, optional bring-your-own-key OpenRouter parsing, and on-device AICore or deterministic regex fallback. User-defined merchant rules take precedence when saving transactions. There is no cloud sync, no third-party analytics or tracking SDK, and backups export as portable AES-256-GCM encrypted vaults.

## Operating Context
- Real-time SMS ingestion via `SmsReceiver` and `WorkManager` inbox catch-up (`SmsCatchUpWorker`) for Indian banks (HDFC, SBI, ICICI, Axis, Kotak, Amex, PNB, IndusInd, Federal Bank) and UPI/card apps (Google Pay, PhonePe, Paytm, CRED).
- Persistent status-bar Live Expenditure HUD with one-tap category actions, plus proactive alerts (80%/100% category limits, velocity pacing, anomaly spikes, upcoming recurring bills, unknown-account transfers, unseen payment instruments, and duplicate spend resolution).
- Monthly and 12-month analytics, daily budget burndown, instrument liquidity breakdown, biometric app lock, and off-main-thread Excel (`.xls`) and encrypted vault export.

## Capabilities and Constraints
- Native Android (API 24 to 36), Jetpack Compose, Material 3, Room SQLite DB v11 (preserve schema migrations and `SAV1` vault backward compatibility).
- `android:allowBackup="false"`, hardware-backed Android Keystore encryption for local snapshots and OpenRouter API key, no broad Android package visibility queries (Play Store compliance), and no raw SMS logging in release builds.
- Open-source under Apache 2.0; no Play Store monetization, ads, or telemetry SDKs.

## Brand Commitments
- Product name: Savior (Savio₹).
- Launcher and notification assets live at `app/src/main/res/mipmap-*/ic_savio_launcher.png` and `app/src/main/res/drawable/ic_savio_logo.xml`.

## Evidence on Hand
- Savior 3.1.5 passed 177 JVM tests and 31 Android 16 instrumented tests, plus screenshot verification and Android Lint.
- Project documentation in `README.md`, navigation index in `AGENTS.md`, design system in `DESIGN.md`, and archived optimization log in `docs/OPTIMIZATION_LOG.md`.
- No user testimonials, external reviews, or benchmark claims are on hand; future copy must not fabricate them.

## Product Principles
- Privacy by architecture: financial data stays on-device by default, and any external call requires explicit user opt-in with their own API key.
- Deterministic before probabilistic: user rules, aliases, and instrument rules always outrank AI guesses.
- One source of truth for money: spend totals, refund deductions, blacklist exclusions, and budget pacing stay numerically identical across Dashboard, Analytics, HUD, digests, and alerts.
- Merchant blacklisting is reversible. It hides matching ledger rows from the Dashboard, search, and Analytics and excludes them from Net Spend. Settings lists the blacklisted merchants and lets users restore their rows.
- Fast resolution over passive logging: ambiguous events (unknown transfers, unseen instruments, duplicate spends, mismatched recurring bills) offer direct one-tap resolution flows that teach future runs.

## Accessibility & Inclusion
- Meet standard Android accessibility expectations: WCAG 2.2 AA contrast in Light and Dark themes, minimum 48dp touch targets, reduced-motion fallbacks, and clear TalkBack content descriptions across controls and financial summaries.
