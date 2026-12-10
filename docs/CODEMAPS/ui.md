<!-- Generated: 2026-12-10 | Files scanned: 78 | Token estimate: ~690.0 -->
# UI Codemap

Jetpack Compose + Material 3 with adaptive phone (`SavioFloatingBottomBar`) and tablet (`NavigationRail` at `>=600dp`, side-by-side charts at `>=768dp`) layouts.

## State and Navigation

- `ui/ExpenseViewModel.kt`: Owns `StateFlow` pipelines (`currentTab`, `selectedMonthKey`, `filteredExpenses` via synchronous `filterExpensesSync` for same-frame 120Hz filter taps; `monthlyTotal`, `safeSpendPacing`, `predictedRecurringBills`, `last12MonthsAnalytics` off the main thread via `.flowOn(Dispatchers.Default)`).
- `MainActivity.kt`: Hosts `SpendTrackerScreen` with three tabs (`DASHBOARD`, `ANALYTICS`, `SETTINGS`), `BiometricLockOverlay`, `SavioSplashOverlay`, and top-level modals (all unmounted when `isVaultLocked` is true).
- `ui/components/SavioFloatingBottomBar.kt`: Floating navigation pill and anchored `+` menu for manual transaction entry and SMS parsing. The bulk action bar serves Dashboard and Analytics. `SelectableLedgerRow` rebuilds the row visuals when selection changes, keeping the lazy item key and skipping the swipe graphics layer in selection mode.

## Screen Modules (`app/src/main/java/com/example/ui/components/`)

- **Dashboard**: `ExpenditureHeroCard.kt`, `MonthSelector.kt`, `SearchFilterBar.kt`, `PermissionsBanner.kt`, `TransactionItemCard.kt` (`LedgerDateHeader`, `LedgerGroupedRow`, `flattenLedgerGroups` per-row recycling, optimistic swipe actions, shared `TransactionCardActions`), `TransactionDetailSheet.kt`, `RefundSettlementDialog.kt`.
- **Analytics**: `CalendarAnalyticsTab.kt` (month-over-month ledger), `AnalyticsBarGraphs.kt` (category bars + 12-month diverging salary vs spend), `SpendBreakupPieChartCard.kt`, `DailyBurnDownChart.kt`, `InstrumentLiquidityCard.kt`.
- **Settings**: `SettingsScreen.kt` (Status Cockpit + Grouped Ledger Index), `SettingsActionSheets.kt` (9 `ModalBottomSheet` flows: security, AI classifier, budget/limits, rules, local snapshots, vault export/restore, Excel export, appearance, Help & FAQ).
- **Resolution & Utility Sheets**: `AssignCategoryDialog.kt`, `DuplicateSpendResolutionSheet.kt`, `UnknownTransferSheet.kt`, `MerchantDetailSheet.kt`, `RecurringCommitmentsSheet.kt`, `InstrumentEditorSheet.kt`, `ManualAddExpenseDialog.kt`, `ManualSmsSheet.kt` and merchant rename share `SavioPicker.kt`; `TestSmsBottomSheet.kt` (debug top-bar gated).

## Theme Tokens (`app/src/main/java/com/example/ui/theme/`)

- `Color.kt`: Sole home for `Color(0x...)` literals (`LocalSavioColors` Light `#0D3B2E`/`#FAF9F5` and Dark `#0A1410`/`#12211B`).
- `Type.kt`: `Host Grotesk` typography with tabular numerals (`tnum`).
- `Theme.kt`: `MyApplicationTheme` (`SYSTEM`, `LIGHT`, `DARK`) and reduced-motion helper.
