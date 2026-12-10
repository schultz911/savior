# AGENTS.md: Savior (Savio₹) navigation index

Historical optimization and sanitization logs (114 KB) are archived in [docs/OPTIMIZATION_LOG.md](docs/OPTIMIZATION_LOG.md).

## Source-of-truth docs
- Product and constraints: [PRODUCT.md](PRODUCT.md) (local-first Android personal finance tracker, API 24 to 36, Jetpack Compose, Material 3, Room DB v11, AES-256-GCM `.savior` vault, no cloud lock-in).
- Domain vocabulary and decisions: [GLOSSARY.md](GLOSSARY.md) (canonical terms for `Transaction`, `Spend`, `Net Spend`, `Instrument`, `Vault`, `Local Snapshot`) and [docs/adr/](docs/adr/).
- Design system and tokens: [DESIGN.md](DESIGN.md) (Banknote Forest Split Light `#0D3B2E` + `#FAF9F5` and Deep Forest-Charcoal Dark `#0A1410` + `#12211B` via `LocalSavioColors`, `Host Grotesk`, `tnum` tabular numerals, Flat-By-Default, Action-Sheet Stack, Icon-Free Ledger Ticker notifications).
- Theme tokens: `app/src/main/java/com/example/ui/theme/Color.kt`, `Type.kt`, `Theme.kt`.

## Codebase map
- Architecture codemaps: [docs/CODEMAPS/architecture.md](docs/CODEMAPS/architecture.md), [ui.md](docs/CODEMAPS/ui.md), [data.md](docs/CODEMAPS/data.md), [dependencies.md](docs/CODEMAPS/dependencies.md).
- Entry and navigation: `app/src/main/java/com/example/MainActivity.kt`, `InternalNotificationRouterActivity.kt`, `app/src/main/java/com/example/ui/components/SavioFloatingBottomBar.kt`.
- Ledger and modals: `TransactionItemCard.kt`, `TransactionDetailSheet.kt`, `RefundSettlementDialog.kt`, `AssignCategoryDialog.kt`, `MerchantDetailSheet.kt`, `InstrumentEditorSheet.kt`, `ManualAddExpenseDialog.kt`, `TestSmsBottomSheet.kt`.
- Shared interactions: `SavioModalBottomSheet.kt` (drag distance), `AssignCategoryDialog.kt` (`CategoryPills`), and `PermissionsBanner.kt` (Scan Inbox and Reset & Rescan).
- Analytics: `CalendarAnalyticsTab.kt`, `AnalyticsBarGraphs.kt`, `SpendBreakupPieChartCard.kt`, `DailyBurnDownChart.kt`, `InstrumentLiquidityCard.kt`.
- Settings: `SettingsScreen.kt`, `SettingsActionSheets.kt` (Status Cockpit, Grouped Ledger Index, 9 Action-Sheet sub-sheets including Help & FAQ).
- Notifications: `service/SpendAlertManager.kt`, `service/LiveExpenditureNotificationService.kt`, `service/WeeklySpendDigestWorker.kt`, `receiver/CategoryActionReceiver.kt`.
- SMS and ledger engine: `sms/SmsParser.kt`, `engine/SpendLedger.kt`, `engine/RecurringDetectionEngine.kt`, `util/InstrumentResolver.kt`, `util/InputValidation.kt`, `util/DatabaseBackupHelper.kt`.

## Verification commands
```bash
# Env pointers (macOS): ADB="$HOME/Library/Android/sdk/platform-tools/adb" PKG="com.aistudio.spendtracker.spndtr"

# Unit + Lint + Instrumented E2E + Debug APK
ANDROID_HOME="$HOME/Library/Android/sdk" JAVA_HOME="/opt/homebrew/opt/openjdk@21" \
  bash ./gradlew testDebugUnitTest verifyRoborazziDebug lintDebug connectedDebugAndroidTest assembleDebug

# Local pre-commit guardrails (Zero-Hex, Zero-Emoji, Markdown links)
bash .githooks/pre-commit
```

## Non-negotiable guardrails
1. Zero-Hex rule: never put `Color(0x...)` literals in Compose UI files outside `Color.kt`.
2. Shared card callbacks: wire `TransactionCardActions` identically in Dashboard (`MainActivity.kt`) and Analytics (`CalendarAnalyticsTab.kt`).
3. Notifications: no `setLargeIcon` bitmaps, no unicode emojis, concise Android-16 single-line collapsed titles, and `InboxStyle` expanded rows.
4. Tests: `testDebugUnitTest` and `lintDebug` are enforced in `.github/workflows/ci.yml`; run `connectedDebugAndroidTest` locally on an emulator or device before merging UI changes.
