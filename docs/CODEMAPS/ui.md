<!-- Generated: 2026-12-14 | Files scanned: 93 | Token estimate: ~950 -->
# UI Codemap

Jetpack Compose + Material 3 with adaptive phone (`SavioFloatingBottomBar`) and tablet (`NavigationRail` at `>=600dp`, side-by-side charts at `>=768dp`) layouts.

## State and Navigation

- `ui/ExpenseViewModel.kt` owns navigation and ledger flows. Dashboard search and `CalendarAnalyticsTab` hide blacklisted merchants. Both use `ExpenseFilter.matches` for transaction type. Matching rows can include excluded purchases and refunds.
- `ui/components/LedgerEntries.kt` provides `TransactionTypeFilters` and `LazyListScope.ledgerEntries`. Each tab supplies keys and selection state. Analytics filters by instrument separately.
- `MainActivity.kt`: Hosts `SpendTrackerScreen` with three tabs (`DASHBOARD`, `ANALYTICS`, `SETTINGS`), `BiometricLockOverlay`, `SavioSplashOverlay`, and modals. Lock hides financial screens and leaves the unlock overlay available.
- `InternalNotificationRouterActivity.kt` signs notification taps before forwarding them to `MainActivity.kt`. Routing waits for unlock. `NotificationDraftGuard.kt` protects registered edits before a destination replaces a sheet. Room resolves IDs across months.
- `SavioFloatingBottomBar.kt` opens manual entry and SMS parsing. Both tabs share bulk actions. `SelectableLedgerRow` preserves the item key and skips swipe graphics during selection.

The manifest keeps `MainActivity` alive across orientation and size changes. `ManualSmsSheet.kt`, `InstrumentEditorSheet.kt` and Settings hold session drafts in memory. `RuleReview.kt` checks conflicts before merchant replacement or instrument merge.

## Screen Modules (`app/src/main/java/com/example/ui/components/`)

- **Dashboard** uses `ExpenditureHeroCard.kt`, `MonthSelector.kt`, `SearchFilterBar.kt` and `PermissionsBanner.kt`. In `TransactionItemCard.kt`, `TransactionHeader` measures the amount and refund note before placing them. The Excluded badge takes precedence over Blacklisted.
- **Analytics**: `CalendarAnalyticsTab.kt` (month-over-month ledger), `AnalyticsBarGraphs.kt` (category comparisons, compact figures and annual bars for monthly net spend or savings and deficits), `SpendBreakupPieChartCard.kt`, `DailyBurnDownChart.kt`, `InstrumentLiquidityCard.kt`.
- **Settings**: `SettingsScreen.kt` (Status Cockpit + Grouped Ledger Index). `SettingsActionSheets.kt` hosts targets, limits, rules, blacklist, AI, alerts and backups. `MainActivity.kt` handles currency changes and export. `RestoreCoordinator.kt` owns the restore picker.
- **Sheets** share `TransactionCardActions`, `TransactionDetailSheet.kt` and `RefundSettlementDialog.kt`. `SelectorPills.kt` shares `CategoryPills` and the 8 dp selector gap across filters and editors. `SavioPicker.kt` enables search above five instruments. `SavioDeleteConfirmation.kt` handles single, bulk and month deletion.
- **Bills**: `RecurringCommitmentsSheet.kt` lists tracked payments and estimates for the selected month. Reconcile previews a payment before linking it.
- **Gestures**: `SavioModalBottomSheet.kt` uses distance-based dismissal at one-fifth of screen height, capped at 90% of sheet height. `PermissionsBanner.kt` requests Reset & Rescan confirmation as soon as the hold completes.

## Theme Tokens (`app/src/main/java/com/example/ui/theme/`)

- `Color.kt`: Sole home for `Color(0x...)` literals (`LocalSavioColors` Light `#0D3B2E`/`#FAF9F5` and Dark `#0A1410`/`#12211B`).
- `Type.kt`: `Host Grotesk` typography with tabular numerals (`tnum`).
- `Theme.kt`: `MyApplicationTheme` (`SYSTEM`, `LIGHT`, `DARK`) and reduced-motion helper.

`ui/LedgerProjection.kt` shares one clock across tabs. Future rows stay visible. Actuals exclude them until due. `MainActivity.kt` supplies both tabs with card actions. `TransactionSheets.kt` owns sheet targets. `NotificationNavigation.kt` checks drafts before routing.
