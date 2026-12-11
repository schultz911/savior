<!-- Generated: 2026-12-10 | Files scanned: 79 | Token estimate: ~650 -->
# UI Codemap

Jetpack Compose + Material 3 with adaptive phone (`SavioFloatingBottomBar`) and tablet (`NavigationRail` at `>=600dp`, side-by-side charts at `>=768dp`) layouts.

## State and Navigation

- `ui/ExpenseViewModel.kt`: Owns navigation and ledger `StateFlow` pipelines. `filterExpensesSync` hides blacklisted rows in Dashboard and search. `CalendarAnalyticsTab` applies the same matcher before building ledger rows or selection IDs.
- `MainActivity.kt`: Hosts `SpendTrackerScreen` with three tabs (`DASHBOARD`, `ANALYTICS`, `SETTINGS`), `BiometricLockOverlay`, `SavioSplashOverlay`, and top-level modals (all unmounted when `isVaultLocked` is true).
- `InternalNotificationRouterActivity.kt` signs notification taps before forwarding them to `MainActivity.kt`. The destination waits for vault unlock, replaces the previous notification sheet, and looks up transaction IDs in Room independently of the selected month.
- `ui/components/SavioFloatingBottomBar.kt`: Floating navigation pill and anchored `+` menu for manual transaction entry and SMS parsing. The bulk action bar serves Dashboard and Analytics. `SelectableLedgerRow` rebuilds the row visuals when selection changes, keeping the lazy item key and skipping the swipe graphics layer in selection mode.

## Screen Modules (`app/src/main/java/com/example/ui/components/`)

- **Dashboard**: `ExpenditureHeroCard.kt`, `MonthSelector.kt`, `SearchFilterBar.kt`, `PermissionsBanner.kt`, `TransactionItemCard.kt` (`LedgerDateHeader`, `LedgerGroupedRow`, `flattenLedgerGroups` per-row recycling, optimistic swipe actions, shared `TransactionCardActions`), `TransactionDetailSheet.kt`, `RefundSettlementDialog.kt`.
- **Analytics**: `CalendarAnalyticsTab.kt` (month-over-month ledger), `AnalyticsBarGraphs.kt` (category bars with tappable compact deltas and a 12-month spending chart that adds salary comparison after setup), `SpendBreakupPieChartCard.kt`, `DailyBurnDownChart.kt`, `InstrumentLiquidityCard.kt`.
- **Settings**: `SettingsScreen.kt` (Status Cockpit + Grouped Ledger Index). `SettingsActionSheets.kt` contains the merchant-only blacklist list with removal.
- **Resolution & Utility Sheets**: `AssignCategoryDialog.kt` supplies `CategoryPills` to Assign Category and the merchant rename rule editor in `TransactionDetailSheet.kt`. `SavioPicker.kt` supplies the height-limited instrument picker for Parse SMS, with search above five choices. `SavioDeleteConfirmation.kt` supplies the shared centered confirmation for single, bulk, and month deletion. `TransactionDetailActionsSheet` shares transaction actions between ledger cards and high-value notification taps.
- **Gestures**: `SavioModalBottomSheet.kt` uses distance-based dismissal at one-third of screen height, capped at 90% of sheet height. `PermissionsBanner.kt` requests Reset & Rescan confirmation as soon as the hold completes.

## Theme Tokens (`app/src/main/java/com/example/ui/theme/`)

- `Color.kt`: Sole home for `Color(0x...)` literals (`LocalSavioColors` Light `#0D3B2E`/`#FAF9F5` and Dark `#0A1410`/`#12211B`).
- `Type.kt`: `Host Grotesk` typography with tabular numerals (`tnum`).
- `Theme.kt`: `MyApplicationTheme` (`SYSTEM`, `LIGHT`, `DARK`) and reduced-motion helper.
