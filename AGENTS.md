# AGENTS.md: Savior (Savio₹) navigation index

Historical optimization and sanitization logs (114 KB) are archived in [docs/OPTIMIZATION_LOG.md](docs/OPTIMIZATION_LOG.md).

## Source-of-truth docs
- Product and constraints: [PRODUCT.md](PRODUCT.md) (local-first Android personal finance tracker, API 24 to 36, Jetpack Compose, Material 3, Room DB v7, AES-256-GCM `.savior` vault, no cloud lock-in).
- Design system and tokens: [DESIGN.md](DESIGN.md) (Banknote Forest Split `#0D3B2E` + `#FAF9F5`, `Host Grotesk`, `tnum` tabular numerals, Flat-By-Default, Action-Sheet Stack, Icon-Free Ledger Ticker notifications).
- Theme tokens: `app/src/main/java/com/example/ui/theme/Color.kt`, `Type.kt`, `Theme.kt`.

## Codebase map
- Entry and navigation: `app/src/main/java/com/example/MainActivity.kt`, `app/src/main/java/com/example/ui/components/SavioFloatingBottomBar.kt`.
- Ledger and modals: `TransactionItemCard.kt` (Split Ticket, Action Grid, `RefundSettlementDialog`), `AssignCategoryDialog.kt`, `MerchantDetailSheet.kt`, `InstrumentEditorSheet.kt`, `ManualAddExpenseDialog.kt`, `TestSmsBottomSheet.kt`.
- Analytics: `CalendarAnalyticsTab.kt` (Diverging Ledger and Delta Table), `SpendBreakupPieChartCard.kt`, `DailyBurnDownChart.kt`, `InstrumentLiquidityCard.kt`.
- Settings: `SettingsScreen.kt` (Status Cockpit, Grouped Ledger Index, 8 Action-Sheet sub-sheets).
- Notifications: `service/SpendAlertManager.kt`, `service/LiveExpenditureNotificationService.kt`, `service/WeeklySpendDigestWorker.kt`, `receiver/CategoryActionReceiver.kt`.
- SMS and ledger engine: `sms/SmsParser.kt`, `engine/SpendLedger.kt`, `engine/RecurringDetectionEngine.kt`, `util/InstrumentResolver.kt`, `util/DatabaseBackupHelper.kt`.

## Verification commands
```bash
# Unit + Instrumented E2E + Debug APK
ANDROID_HOME="$HOME/Library/Android/sdk" JAVA_HOME="/opt/homebrew/opt/openjdk@21" \
  bash ./gradlew testDebugUnitTest connectedDebugAndroidTest assembleDebug

# Zero-Hex UI guardrail (must return zero matches)
grep -rn "Color(0x" app/src/main/java/com/example/ui/ app/src/main/java/com/example/MainActivity.kt | grep -v "Color.kt"

# Zero-emoji notification guardrail (must return zero matches)
grep -rnE "⚠️|⚡|💳|🔀|🔍" app/src/main/java/com/example/service/ app/src/main/java/com/example/receiver/
```

## Non-negotiable guardrails
1. Zero-Hex rule: never put `Color(0x...)` literals in Compose UI files outside `Color.kt`.
2. Shared card callbacks: wire `TransactionCardActions` identically in Dashboard (`MainActivity.kt`) and Analytics (`CalendarAnalyticsTab.kt`).
3. Notifications: no `setLargeIcon` bitmaps, no unicode emojis, concise Android-16 single-line collapsed titles, and `InboxStyle` expanded rows.
4. Tests: always verify `testDebugUnitTest` and `connectedDebugAndroidTest` (enforced in `.github/workflows/ci.yml`).
