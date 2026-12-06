---
name: Savior (Savio₹)
description: Local-first Android personal finance ledger in Banknote Forest Split with Host Grotesk typography.
colors:
  forest-bg: "#0D3B2E"
  forest-surface: "#164A3B"
  forest-ink: "#FAF8F0"
  forest-muted: "#A7D7C5"
  pistachio: "#86EFAC"
  forest-danger: "#FCA5A5"
  forest-sky: "#BAE6FD"
  forest-amber-value: "#FEF3C7"
  ivory-canvas: "#FAF9F5"
  stone-mesh: "#F3F1EA"
  alabaster-card: "#FFFFFF"
  ivory-well: "#F5F3EC"
  warm-sand-border: "#EAE7DF"
  warm-sand-subtle: "#F0EDE6"
  sage-container: "#E8F4EE"
  sage-border: "#BBDDC9"
  ink-primary: "#14231C"
  ink-body: "#334139"
  ink-muted: "#6B7770"
  ink-subtle: "#949F98"
  debit-crimson: "#B91C1C"
  debit-well: "#FEF2F2"
  debit-border: "#FECACA"
  transfer-cobalt: "#1D4ED8"
  transfer-well: "#EFF6FF"
  transfer-border: "#BFDBFE"
  credit-violet: "#6D28D9"
  credit-well: "#F5F3FF"
  amber-saffron: "#B45309"
  amber-well: "#FFFBEB"
  amber-border: "#FDE68A"
  savings-green: "#15803D"
  chart-forest: "#0D3B2E"
  chart-verdigris: "#2B7A62"
  chart-saffron: "#B45309"
  chart-cobalt: "#1D4ED8"
  chart-terracotta: "#9F3A3A"
  chart-indigo: "#5B4B8A"
  chart-sandstone: "#786B59"
  chart-leaf: "#15803D"
  chart-brass: "#A16207"
  chart-slate: "#6B7770"
typography:
  display:
    fontFamily: "Host Grotesk, sans-serif"
    fontSize: "36sp"
    fontWeight: 800
    lineHeight: "41sp"
    letterSpacing: "-0.8sp"
    fontFeature: "tnum"
  headline:
    fontFamily: "Host Grotesk, sans-serif"
    fontSize: "26sp"
    fontWeight: 700
    lineHeight: "32sp"
    letterSpacing: "-0.4sp"
    fontFeature: "tnum"
  title:
    fontFamily: "Host Grotesk, sans-serif"
    fontSize: "16sp"
    fontWeight: 700
    lineHeight: "22sp"
    letterSpacing: "-0.15sp"
    fontFeature: "tnum"
  body:
    fontFamily: "Host Grotesk, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "21sp"
    letterSpacing: "0sp"
  label:
    fontFamily: "Host Grotesk, sans-serif"
    fontSize: "12sp"
    fontWeight: 600
    lineHeight: "16sp"
    letterSpacing: "0.05sp"
    fontFeature: "tnum"
rounded:
  input: "14dp"
  group: "16dp"
  card-compact: "18dp"
  card: "20dp"
  pill: "20dp"
  sheet-top: "28dp"
spacing:
  xs: "6dp"
  sm: "8dp"
  md: "14dp"
  screen-x: "16dp"
  card-pad: "18dp"
  sheet-x: "20dp"
components:
  button-primary:
    backgroundColor: "{colors.forest-bg}"
    textColor: "{colors.forest-ink}"
    rounded: "{rounded.input}"
    height: "48dp"
    padding: "12dp 16dp"
  card-surface:
    backgroundColor: "{colors.alabaster-card}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.card}"
    padding: "18dp"
  action-sheet-group:
    backgroundColor: "{colors.alabaster-card}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.group}"
    padding: "12dp 14dp"
  input-field:
    backgroundColor: "{colors.ivory-canvas}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.input}"
  chip-selected:
    backgroundColor: "{colors.forest-bg}"
    textColor: "{colors.forest-ink}"
    rounded: "{rounded.pill}"
    padding: "7dp 12dp"
  chip-unselected:
    backgroundColor: "{colors.ivory-well}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.pill}"
    padding: "7dp 12dp"
  modal-sheet:
    backgroundColor: "{colors.alabaster-card}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.sheet-top}"
    padding: "20dp"
  floating-nav-pill:
    backgroundColor: "{colors.alabaster-card}"
    textColor: "{colors.ink-muted}"
    rounded: "{rounded.sheet-top}"
    height: "56dp"
    padding: "5dp"
  satellite-fab:
    backgroundColor: "{colors.forest-bg}"
    textColor: "{colors.forest-ink}"
    rounded: "{rounded.sheet-top}"
    size: "56dp"
  wallet-card-dark:
    backgroundColor: "{colors.forest-bg}"
    textColor: "{colors.forest-ink}"
    rounded: "{rounded.card-compact}"
    width: "204dp"
    padding: "14dp"
  wallet-card-stone:
    backgroundColor: "{colors.ivory-well}"
    textColor: "{colors.ink-primary}"
    rounded: "{rounded.card-compact}"
    width: "204dp"
    padding: "14dp"
---

# Design system: Savior (Savio₹)

## Overview

Savior (`Savio₹`) uses a Banknote Forest Split layout inspired by an Indian ₹500 banknote and a paper ledger. A full-bleed Deep Banknote Forest (`#0D3B2E`) header and hero anchor the top of the Dashboard and Settings Status Cockpit, transitioning through a `28dp` top curve into a Warm Ivory (`#FAF9F5`) ledger sheet below. Every transaction row, chart, bottom sheet, floating navigation pill, and Android notification is built for daily personal-finance use on Android (API 24 to 36, Jetpack Compose, Material 3) with no cloud dependency.

Visual anti-references: pitch-black dark neon (`#C8FF2E` acid mint / NeoPOP brutalism), rainbow Tailwind charts, cold blue permission banners, multi-pill transaction rows ("pill soup"), nested card-in-card borders, and unicode emojis in UI or notification titles.

Core traits:
- Split-canvas layout: Deep Banknote Forest (`#0D3B2E`) top half on Splash, Biometric Unlock, Dashboard, and Settings Status Cockpit; Warm Ivory (`#FAF9F5`) ledger and Analytics with tab-synced light/dark Android status-bar icons.
- Offline typography: self-hosted `Host Grotesk` (`400` to `800`, 270 KB total) with native `₹` (`U+20B9`) and `tnum` tabular numerals across every financial role.
- Flat hairline depth: pure alabaster (`#FFFFFF`) cards and grouped sheets defined by `1dp` Warm Sand (`#EAE7DF`) borders and `1dp` `#F0EDE6` internal hairlines, with no drop shadows on static cards.
- Action-sheet stack grammar: every modal (Transaction Details, Category, Refund, History, Instrument, Manual Add, Settings sub-sheets) shares one Alabaster bottom-sheet pattern with a typographic header, `32dp` circular close button, hairline-grouped inline rows, and 2-step inline destructive confirmation.
- Icon-free Ledger Ticker notifications: native Android `NotificationCompat` alerts with no right-side large icons, no emojis, concise Android-16-safe collapsed headers, `subText` tags, and `InboxStyle` expanded rows.

## Colors

Deep forest green and warm ivory paper form the base, paired with mineral accents for financial flows. Source of truth: `app/src/main/java/com/example/ui/theme/Color.kt`.

### Primary
- Deep Banknote Forest (`#0D3B2E`, `SavioForestBg` / `SavioEmerald`): Dashboard and Settings top bar, split-canvas hero and status cockpit, primary CTA buttons, selected filter pills, satellite `+` FAB, dark Wallet Deck cards, and splash/biometric vault veil.
- Forest Surface Tile (`#164A3B`, `SavioForestSurface`): translucent KPI tiles inside the Dashboard hero, Settings Status Cockpit, and biometric lock medallion.
- Signature Pistachio (`#86EFAC`, `SavioPistachio`): `₹` brand accent, live HUD dot, healthy status indicators, and positive savings figures on `#0D3B2E`.
- Sage Container / Border (`#E8F4EE` / `#BBDDC9`, `SavioEmeraldContainer` / `SavioEmeraldBorder`): sliding active bottom-nav indicator, active action tiles, and positive badges on ivory.

### Secondary
- Royal Cobalt (`#1D4ED8`, `SavioTransferIndigo`, well `#EFF6FF`, border `#BFDBFE`): P2P UPI/bank transfers, recurring bill indicators, and transfer notifications.
- Ochre Saffron (`#B45309`, `SavioGoldNotes`, well `#FFFBEB`, border `#FDE68A`, forest value `#FEF3C7`): pending actions, `Register` instrument pills, upcoming bills, velocity/80% warnings, and Doze attention states.

### Tertiary
- Crimson Terracotta (`#B91C1C`, `SavioSpendRose`, well `#FEF2F2`, border `#FECACA`): merchant debits, over-budget/overshot warnings, spike/duplicate alerts, and 2-step destructive confirmations.
- Royal Violet (`#6D28D9`, `SavioCreditViolet`, well `#F5F3FF`): non-spend credit card bill settlements.

### Neutral
- Warm Ivory Canvas (`#FAF9F5`, `GlassBackground`): primary ledger background, Analytics/Settings canvas, and unfocused input wells.
- Warm Stone Mesh / Ivory Well (`#F3F1EA` / `#F5F3EC`, `GlassBackgroundMesh` / `GlassSurfaceTranslucent`): chart track rings, UPI/Bank Wallet Deck cards, quick action tiles, SMS quote wells, and recessed surfaces.
- Pure Alabaster (`#FFFFFF`, `GlassCardBg`): cards, grouped ledger sheets, floating nav pill, and modal bottom sheets.
- Warm Sand Border / Subtle Divider (`#EAE7DF` / `#F0EDE6`, `GlassCardBorder` / `GlassCardBorderSubtle`): `1dp` card outlines and internal hairline row dividers.
- Deep Forest Ink / Body / Muted / Subtle (`#14231C` / `#334139` / `#6B7770` / `#949F98`): WCAG AAA/AA+ text hierarchy on ivory and alabaster.
- Warm Cream Ink (`#FAF8F0`, `SavioForestInk` / `SavioOnAccent`): display numerals and CTA text on `#0D3B2E` (>12:1 contrast).

### Chart palette (`SavioChartPalette`)
10 botanical and mineral tones: `#0D3B2E`, `#2B7A62`, `#B45309`, `#1D4ED8`, `#9F3A3A`, `#5B4B8A`, `#786B59`, `#15803D`, `#A16207`, `#6B7770`.

### Named rules
The Zero-Hex Rule: all Compose UI components consume semantic tokens from `Color.kt`. Raw `Color(0xFF...)` literals are prohibited outside `Color.kt`.

## Typography

Display and body font: `Host Grotesk` (self-hosted static offline TTFs in `app/src/main/res/font/host_grotesk_{regular,medium,semibold,bold,extrabold}.ttf`, 270 KB total, native `₹` `U+20B9` verified across all weights). Source of truth: `app/src/main/java/com/example/ui/theme/Type.kt`.

Monospace: `FontFamily.Monospace`, reserved for raw SMS excerpts, sender IDs, regex markers, and masked card/account suffixes (`••4821`).

### Hierarchy
- Display (`ExtraBold`, `36` to `48sp`, `41` to `54sp` line-height, `-0.8` to `-1.1sp` tracking, `tnum`): hero net monthly spend numeral.
- Headline (`Bold`, `22` to `30sp`, `28` to `36sp` line-height, `-0.3` to `-0.5sp` tracking, `tnum`): detail sheet amounts, biometric vault heading, summary callouts.
- Title (`ExtraBold` / `Bold`, `14` to `20sp`, `20` to `26sp` line-height, `tnum`): sheet headers (`19` to `20sp`), card headers (`16sp`), transaction merchant names and amounts (`14` to `15sp`).
- Body (`Normal` / `SemiBold`, `12` to `16sp`, `17` to `24sp` line-height, `0sp` tracking): descriptions, timestamps, inline form labels, and SMS excerpts.
- Label (`Bold` / `SemiBold`, `11` to `13sp`, `15` to `18sp` line-height, `0.05` to `0.6sp` tracking, `tnum`): section eyebrows, buttons, filter pills, KPI captions, percentages. Minimum functional size `11sp`.

### Named rules
The Tabular Rupee Rule: every changing or column-aligned currency figure, percentage, and KPI uses `fontFeatureSettings = "tnum"` so `₹` columns stay aligned without jitter.

## Layout

- Split-canvas rhythm: Dashboard and Settings `LazyColumn`s open with a full-bleed `SavioForestBg` item capped by a `22dp`-tall `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)` `GlassBackground` lip. Subsequent items use `16dp` horizontal padding and `14dp` vertical spacing.
- Edge-to-edge and insets: `enableEdgeToEdge` with tab-synced `WindowCompat.getInsetsController` (`isAppearanceLightStatusBars = !showLaunchSplash && !isBiometricOverlayVisible && !isDarkTopSurface`, where `isDarkTopSurface = DASHBOARD || SETTINGS`), `navigationBarsPadding()`, and `imePadding()` on all bottom sheets.
- Floating dock clearance: Ledger and Settings `LazyColumn`s apply `padding(top = innerPadding.calculateTopPadding())` and `contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 16..20.dp)` so content scrolls cleanly under the floating bottom bar.
- Touch targets: minimum `48dp` height on primary CTAs, bottom-bar slots, and interactive controls.

## Elevation and depth

Static cards and bottom sheets separate through tonal contrast between `#FAF9F5` Warm Ivory canvas and `#FFFFFF` Pure Alabaster surfaces bounded by `1dp` `#EAE7DF` Warm Sand borders (`CardDefaults.cardElevation(defaultElevation = 0.dp)`, `ModalBottomSheet(tonalElevation = 0.dp)`).

Single floating exception: `SavioFloatingBottomBar` uses neutral elevation (`6dp` on the detached nav pill, `8dp` on the circular satellite `+` FAB) over a `Color.Transparent` to `GlassBackground` vertical fade so it floats cleanly above scrollable ledger content.

### Named rules
The Flat-By-Default Rule: declare depth once via `1dp` Warm Sand borders and alabaster/ivory contrast. Do not stack drop shadows under bordered cards.

## Shapes

Source of truth: `app/src/main/java/com/example/ui/theme/Theme.kt`.
- Bottom sheets (`SavioSheetShape`): `RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)`.
- Primary cards (`SavioCardShape`): `RoundedCornerShape(20.dp)` (`18.dp` on compact cards and Wallet Deck).
- Hairline groups and inline sheets: `RoundedCornerShape(16.dp)`.
- Inputs and primary buttons (`SavioInputShape`): `RoundedCornerShape(13..14.dp)`.
- Filter chips and pills (`SavioPillShape`): `RoundedCornerShape(20.dp)` or `RoundedCornerShape(99.dp)`.
- Floating chrome and close buttons: `CircleShape` (`56dp` floating nav pill and satellite FAB, `32dp` sheet close button).

## Components

### Navigation
- Top bar: centered `Savio₹` wordmark (`Host Grotesk ExtraBold 22sp`), Sparkle button (SMS Live Workbench), and Settings/Back. Deep Forest `#0D3B2E` on Dashboard and Settings; Warm Ivory `#FAF9F5` on Analytics.
- Floating bottom bar (`SavioFloatingBottomBar`): detached two-piece dock. The left Alabaster `56dp` `CircleShape` pill (`Ledger` | `Analytics`) uses a GPU draw-phase sliding `SavioEmeraldContainer` indicator (`graphicsLayer { translationX }`, critically-damped `spring(DampingRatioNoBouncy, stiffness = 420f)`, `snap()` when Android `ANIMATOR_DURATION_SCALE == 0f`, alpha fade-out on Settings). The right piece is a detached `56dp` Deep Banknote Forest circular `+` satellite FAB.

### Buttons, chips, and inputs
- Primary CTA: `46` to `48dp` height, `RoundedCornerShape(13..14.dp)`, `SavioEmerald` fill with `SavioOnAccent` bold label.
- Destructive actions: soft-rose outlined button (`SavioSpendRoseBg` + `SavioSpendRoseBorder` + `SavioSpendRose`) switching inline to 2-step `Cancel` / solid `SavioSpendRose` `Confirm Delete` (or `Erase`).
- Inline grouped rows (`ActionSheetInlineFieldRow`): left muted label (`12.5sp` SemiBold) and right-aligned `BasicTextField` inside a `16dp` bordered Alabaster `Surface` with `1dp` `GlassCardBorderSubtle` hairlines.
- Outlined inputs: `savioOutlinedTextFieldColors()` with `SavioInputShape` (`14dp`).

### Signature screens and widgets
- Launch and privacy (`SavioSplashOverlay`, `BiometricLockOverlay`): dark forest shell with transparent banknote watermark (`ic_savio_watermark`) and native Android 12+ dark forest cold-start theme.
- Ledger sheet and Split Ticket (`LedgerDateSheet`, `TransactionItemCard`): date-grouped Alabaster sheets with `1dp` internal dividers and two-zone Split Ticket rows (merchant and timestamp left, tabular amount right, subtle footer strip for instrument and category).
- Spend Breakup donut (`SpendBreakupPieChartCard`): centered donut with spring-animated shortest-path orbital selector, ring tap hit-testing, flat `4dp` progress ribbons (`gapSize = 0.dp`, `drawStopIndicator = {}`), and inline `Set limit` dialog.
- 12-Month Diverging Ledger (`TwelveMonthStackedBarGraph`): zero-baseline `Salary - Spend` diverging bars (all 12 months visible without scroll), `2026` dropdown year pill, and compact YTD footer.
- Category Delta Table (`CalendarAnalyticsTab`): 3-column `CATEGORY | MONTH | VS PREV` table with `Sort: Spend` / `Sort: Spike` toggle and `2dp` proportional underline strips.
- Spend Velocity Trajectory Curve (`DailyBurnDownChart`): cumulative spend curve, dotted extrapolation to month-end, ringed markers, and 3-column footer (budget ceiling hidden when cap is 0 or less).
- Instrument Wallet Deck (`InstrumentLiquidityCard`): `204dp` horizontal payment cards (Deep Forest for Cards, Warm Stone for UPI/Bank/Cash) with Clear Filter banner and `Register` pill.
- SMS Live Workbench (`TestSmsBottomSheet`): bank presets, unified composer with inline monospace `FROM` sender bar, live `SmsParser.parse(...)` Split-Ticket preview, and single `Log to Ledger` CTA.
- Action Grid and Action-Sheet Stack modals (`TransactionDetailBottomSheet`, `AssignCategoryDialog`, `RefundSettlementDialog`, `MerchantDetailSheet`, `InstrumentEditorSheet`, `ManualAddExpenseDialog`): 4-up quick action tiles (`Category` / `Bill` / `Refund` / `History`), always-visible monospace SMS quote, `RefundSettlementDialog` bottom sheet, hairline 3-column KPI strip in History, and shared Action-Sheet Stack layout across all 5 child/entry modals.
- Settings Status Cockpit and Grouped Ledger Index (`SettingsScreen`): Deep Banknote Forest 2×2 live health cockpit (`SMS Capture`, `App Lock`, `Monthly Baseline`, `AI Classifier`) over 4 hairline-grouped blocks (`MONEY & LIMITS`, `AUTOMATION & RULES`, `CAPTURE, ALERTS & PRIVACY`, `VAULT & DATA`), 8 Action-Sheet Stack sub-sheets, and shared `InlineConfirmDeleteControl` for rule deletion.
- Icon-free Ledger Ticker notifications (`SpendAlertManager`, `LiveExpenditureNotificationService`, `WeeklySpendDigestWorker`, `CategoryActionReceiver`): no `setLargeIcon` bitmaps, no emojis, Banknote semantic `setColor` (`#0D3B2E`, `#B45309`, `#B91C1C`, `#1D4ED8`), concise Android-16-safe collapsed titles with `subText` tags, `InboxStyle` expanded rows, and native progress bars on quantitative alerts.

## Do's and don'ts

### Do
- Use semantic tokens from `Color.kt`, `Type.kt`, and `Theme.kt` (`savioOutlinedTextFieldColors()`, `SavioSheetShape`, `SavioCardShape`, `SavioInputShape`, `SavioPillShape`).
- Apply `fontFeatureSettings = "tnum"` on every currency amount, percentage, and KPI metric.
- Honor Android's `ANIMATOR_DURATION_SCALE == 0f` reduced-motion setting on custom animations (`snap()` fallback).
- Require 2-step inline confirmation on destructive actions (`Delete`, `Clear All`).
- Sync `isAppearanceLightStatusBars` whenever switching between `#0D3B2E` Forest (Dashboard, Settings, Splash, Biometric) and `#FAF9F5` Ivory (Analytics) top surfaces.

### Don't
- Add raw `Color(0xFF...)` hex literals in Compose UI files outside `Color.kt`.
- Nest rounded cards inside cards (use `1dp` `GlassCardBorderSubtle` hairlines for list rows inside a card or sheet).
- Add status pills to every ledger row; surface unregistered instruments via the hero `Action` tile, Wallet Deck, and `TransactionDetailBottomSheet`.
- Use unicode emoji (`⚠️`, `⚡`, `💳`, `🔀`, `🔍`) in UI labels or notification titles; use Material vector icons or plain copy.
- Attach `setLargeIcon` bitmaps to notifications; keep full-width Ledger Ticker typography.
