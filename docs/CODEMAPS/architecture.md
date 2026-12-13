<!-- Generated: 2026-12-14 | Files scanned: 93 | Token estimate: ~930 -->
# Architecture Codemap

Single-module local-first Android app (`app/`, API 24-36, Jetpack Compose, Room DB v15, v3.1.6 / `versionCode = 48`).

## Data Flow

```text
Live: SmsReceiver -> IncomingSmsWorker       Inbox: SmsCatchUpWorker -> ExpenseRepository.syncInbox -> SmsReader
  -> SmsParser.isCandidateFinancialSms screens out OTPs, personal messages and loan promotions. Loan payments can qualify.
  -> ExpenseProcessingHelper.processRawSms
       Opt-in Cloud: OpenRouterCategorizer (when user configures API key, 8.5 s live timeout, circuit-breaker guarded)
       On-device AI: AiCoreCategorizer (enabled and supported, after cloud fallback or without a key)
       Offline fallback: SmsParser + MerchantRuleDao + remembered category
       Missing or unknown labels trigger fallback. isValidAiAmount checks amounts against the SMS. Refunds need local confirmation.
  -> ExpenseDao -> Room (AppDatabase v15) -> ExpenseRepository.allExpenses
  -> LedgerProjection -> ExpenseViewModel -> Dashboard and Analytics
Alerts: SpendAlertManager / LiveExpenditureNotificationService / WeeklySpendDigestWorker
```

## Entry Points and Boundaries

- `SpendTrackerApplication.kt`: Initializes Room, `ExpensePreferences`, `ExpenseRepository`, notification channels, and deferred WorkManager schedules.
- `MainActivity.kt` (`exported=true`): Applies `FLAG_SECURE` and `AppSecurityManager.onAppForegrounded()` before `setContent`; unmounts `Scaffold` and modals when locked.
- `InternalNotificationRouterActivity.kt` (`exported=false`): Trampoline for notification `PendingIntent`s; signs forwarded intents with a per-process `SecureRandom` token.
- `SmsReceiver.kt` (`exported=true`, `permission=BROADCAST_SMS`): Groups multi-part PDUs, filters financial candidates, and enqueues `IncomingSmsWorker`. It retries the inbox lookup briefly and checks the SMS sent time when available.
- `SmsCatchUpWorker.kt` runs inbox sync, currency conversion and notification refresh independently. Bill reminders can run even if inbox sync fails.
- `BootReceiver.kt` (`exported=true`) refreshes the Live bar after boot or an app update if enabled.
- `CategoryActionReceiver.kt` (`exported=false`): Assigns categories from notifications and routes conflicting rules to review.
- `LiveExpenditureNotificationService.kt` (`exported=false`) queues `NotificationRefreshWorker`. `DueTransactionWorker` requests a refresh when a future entry falls due. Both use `runLedgerWork` in `service/NotificationRefreshWorker.kt`.

Hold Scan Inbox to open Reset & Rescan. It stages parsed messages, then replaces the selected month in one transaction. Erasing rows with an empty rebuild takes a second confirmation. A completed rebuild supersedes earlier deletions for that month.

Manual entry and Parse SMS both reach `ExpenseRepository`. Pasted text can reach OpenRouter at Review when configured. `data/ExchangeRates.kt` can request dated rates independently of AI.

## Core Engines

- `engine/SpendLedger.kt`: Single source of truth for `Net Spend`, refund offsets, blacklist exclusions, and `classifyBudgetPacing`.
- `engine/LedgerAnalyticsCalculator.kt`: Pure month-pacing, daily burn-down, and 12-month analytics calculator extracted from `ExpenseViewModel`.
- `engine/RecurringDetectionEngine.kt`: Builds paid and unpaid bills from eligible marks. Explicit links take priority over inferred merchant and account matches.
- `util/InstrumentResolver.kt`: Normalizes card/account strings and matches `InstrumentRuleEntity` with safe-regex checks.
- `util/InputValidation.kt`: Safe amount parsing, surrogate-safe text sanitization, and ReDoS-safe regex validation.
