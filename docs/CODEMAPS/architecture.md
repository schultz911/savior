<!-- Generated: 2026-12-10 | Files scanned: 79 | Token estimate: ~770 -->
# Architecture Codemap

Single-module local-first Android app (`app/`, API 24-36, Jetpack Compose, Room DB v11, v3.1.5 / `versionCode = 47`).

## Data Flow

```text
SMS Broadcast (SmsReceiver -> IncomingSmsWorker) / Inbox Sync (SmsCatchUpWorker -> SmsReader)
  -> SmsParser.isCandidateFinancialSms (drops OTPs, personal SMS, and loan-disbursal spam via isPromoOrLoanSpam while allowing real loan EMI debits)
  -> ExpenseProcessingHelper.processRawSms
       Opt-in Cloud: OpenRouterCategorizer (when user configures API key, 8.5 s live timeout, circuit-breaker guarded)
       On-device AI: AiCoreCategorizer (when OpenRouter is unconfigured or unavailable)
       Offline fallback: SmsParser + MerchantRuleDao + remembered category (<1 ms offline)
       Guards: isValidAiAmount (token-grounded) + local refund corroboration and fallback
  -> ExpenseRepository -> Room (AppDatabase v11)
  -> ExpenseViewModel (blacklist-aware ledger filters + Dispatchers.Default aggregations) -> Compose UI
  -> SpendAlertManager / LiveExpenditureNotificationService / WeeklySpendDigestWorker
```

## Entry Points and Boundaries

- `SpendTrackerApplication.kt`: Initializes Room, `ExpensePreferences`, `ExpenseRepository`, notification channels, and deferred WorkManager schedules.
- `MainActivity.kt` (`exported=true`): Applies `FLAG_SECURE` and `AppSecurityManager.onAppForegrounded()` before `setContent`; unmounts `Scaffold` and modals when locked.
- `InternalNotificationRouterActivity.kt` (`exported=false`): Trampoline for notification `PendingIntent`s; signs forwarded intents with a per-process `SecureRandom` token.
- `SmsReceiver.kt` (`exported=true`, `permission=BROADCAST_SMS`): Groups multi-part PDUs, filters financial candidates, and enqueues `IncomingSmsWorker`.
- `BootReceiver.kt` (`exported=true`): Restores Live HUD on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`.
- `CategoryActionReceiver.kt` (`exported=false`): Handles 1-tap notification category actions and saves merchant rules.
- `LiveExpenditureNotificationService.kt` (`exported=false`): Renders the ongoing Live HUD via `NotificationRefreshWorker`.

The Scan Inbox hold opens confirmation on completion. Once confirmed, Reset & Rescan stages parsed messages before replacing the selected month in one database transaction. An empty rebuild that would erase rows requires a second confirmation. A completed rebuild supersedes earlier deletions for that month.

## Core Engines

- `engine/SpendLedger.kt`: Single source of truth for `Net Spend`, refund offsets, blacklist exclusions, and `classifyBudgetPacing`.
- `engine/LedgerAnalyticsCalculator.kt`: Pure month-pacing, daily burn-down, and 12-month analytics calculator extracted from `ExpenseViewModel`.
- `engine/RecurringDetectionEngine.kt`: Predicts monthly `RecurringCommitment` rows from manually flagged transactions.
- `util/InstrumentResolver.kt`: Normalizes card/account strings and matches `InstrumentRuleEntity` with safe-regex checks.
- `util/InputValidation.kt`: Safe amount parsing, surrogate-safe text sanitization, and ReDoS-safe regex validation.
