package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ==========================================
// Savio₹ Option 5 — Banknote Forest Split
// Deep Indian ₹500 Forest (#0D3B2E) + Warm Ivory Ledger (#FAF9F5)
// ==========================================

// Core Warm Ivory Light Palette Constants
internal val LightGlassBackground = Color(0xFFFAF9F5)           // Warm crisp ivory ledger canvas
internal val LightGlassBackgroundMesh = Color(0xFFF3F1EA)       // Soft warm stone deck
internal val LightGlassSurface = Color(0xFFFFFFFF)              // Pure alabaster card
internal val LightGlassSurfaceTranslucent = Color(0xFFF5F3EC)   // Subtle tinted ivory well
internal val LightGlassCardBg = Color(0xFFFFFFFF)               // Primary card surface
internal val LightGlassCardBorder = Color(0xFFEAE7DF)           // Warm sand hairline border
internal val LightGlassCardBorderSubtle = Color(0xFFF0EDE6)     // Ultra-subtle divider
internal val LightGlassPillBg = Color(0xFFE6F3EC)                // Soft botanical pill tint

// Split-Canvas Deep Banknote Forest Top Tokens
val SavioForestBg = Color(0xFF0D3B2E)             // Deep banknote forest canvas (top half)
val SavioForestSurface = Color(0xFF164A3B)        // Elevated tile on forest
val SavioForestInk = Color(0xFFFAF8F0)            // Warm cream ink on forest
val SavioForestMuted = Color(0xFFA7D7C5)          // Soft sage label on forest
val SavioPistachio = Color(0xFF86EFAC)            // Signature pistachio ₹ & positive savings on forest

// Typography & Text Light Constants (WCAG AA/AAA on #FAF9F5 / #FFFFFF)
internal val LightSavioSlateDark = Color(0xFF14231C)            // Deep forest-ink headings & titles
internal val LightSavioSlateBody = Color(0xFF334139)            // High-contrast readable body
internal val LightSavioSlateMuted = Color(0xFF59655E)           // Secondary labels & timestamps (5.7:1 on Ivory)
internal val LightSavioSlateSubtle = Color(0xFF626E67)          // Placeholders & subtle captions (4.8:1 on Ivory)
val SavioOnAccent = Color(0xFFFAF8F0)             // Warm cream ink on Deep Forest (#0D3B2E)

// Primary Brand & Savings Accent: Deep Banknote Forest
val SavioEmerald = Color(0xFF0D3B2E)              // Primary brand & filled CTA background
val SavioEmeraldLight = Color(0xFF166534)         // Mid botanical green
internal val LightSavioEmeraldContainer = Color(0xFFE8F4EE) // Soft sage-mint container
internal val LightSavioEmeraldBorder = Color(0xFFBBDDC9)    // Refined sage border

// Financial Transaction Semantics (Light Constants)
internal val LightSavioSpendRose = Color(0xFFB91C1C)            // Refined crimson-terracotta for debits
internal val LightSavioSpendRoseBg = Color(0xFFFEF2F2)          // Soft rose-tinted well
internal val LightSavioSpendRoseBorder = Color(0xFFFECACA)      // Hairline rose border

internal val LightSavioTransferIndigo = Color(0xFF1D4ED8)       // Crisp royal cobalt for P2P transfers
internal val LightSavioTransferIndigoBg = Color(0xFFEFF6FF)     // Soft cobalt well
internal val LightSavioTransferIndigoBorder = Color(0xFFBFDBFE) // Hairline cobalt border

internal val LightSavioGoldNotes = Color(0xFFB45309)            // Warm saffron-amber for bills & actions
internal val LightSavioGoldNotesBg = Color(0xFFFFFBEB)          // Soft warm amber well
internal val LightSavioGoldNotesBorder = Color(0xFFFDE68A)      // Warm amber hairline border

internal val LightSavioCreditViolet = Color(0xFF6D28D9)         // Deep royal violet for credit card bills
internal val LightSavioCreditVioletBg = Color(0xFFF5F3FF)       // Soft lavender well

// Translucent semantic accents for Deep Forest surfaces
val SavioForestDanger = Color(0xFFFCA5A5)         // Muted coral on deep forest
val SavioForestSky = Color(0xFFBAE6FD)            // Muted sky blue on deep forest
val SavioForestAmberBg = Color(0x3DD97706)        // Warm translucent amber tile on forest
val SavioForestAmberBorder = Color(0x73FBBF24)    // Soft gold hairline on forest
val SavioForestAmberInk = Color(0xFFFDE68A)       // Warm cream-gold label on forest
val SavioForestAmberValue = Color(0xFFFEF3C7)     // High-contrast gold value on forest

// Banknote Botanical & Mineral Chart Palette (Light & Dark accessible >=3:1)
internal val LightSavioChartPalette = listOf(
    Color(0xFF0D3B2E), // Deep Banknote Forest
    Color(0xFF2B7A62), // Verdigris Sage
    Color(0xFFB45309), // Ochre Saffron
    Color(0xFF1D4ED8), // Royal Cobalt
    Color(0xFF9F3A3A), // Terracotta Clay
    Color(0xFF5B4B8A), // Muted Indigo Slate
    Color(0xFF786B59), // Warm Sandstone
    Color(0xFF15803D), // Botanical Leaf
    Color(0xFFA16207), // Antique Brass
    Color(0xFF59655E)  // Forest Slate
)

internal val DarkSavioChartPalette = listOf(
    Color(0xFF34D399), // Emerald Mint (>=8.5:1 on #12211B)
    Color(0xFF2DD4BF), // Verdigris Teal
    Color(0xFFF59E0B), // Warm Amber
    Color(0xFF60A5FA), // Sky Cobalt
    Color(0xFFF87171), // Terracotta Coral
    Color(0xFFA78BFA), // Soft Violet
    Color(0xFFD6B98C), // Warm Sandstone
    Color(0xFF4ADE80), // Botanical Pistachio
    Color(0xFFFBBF24), // Antique Gold
    Color(0xFF94AEA0)  // Sage Slate
)

// Blacklisted / Excluded Merchant States (Light Constants)
internal val LightSavioBlacklistRed = Color(0xFFB91C1C)
internal val LightSavioBlacklistBg = Color(0xFFFEF2F2)
internal val LightSavioBlacklistMuted = Color(0xFF5D6861)       // 5.3:1 on Ivory

// Status & Positive Savings (Light Constant)
internal val LightStatusActiveGreen = Color(0xFF146C32)         // Positive savings on ivory & emerald container (5.6:1)

// Deep Forest-Charcoal Dark Theme Tokens (preserves #0D3B2E Banknote Forest identity)
val SavioDarkBackground = Color(0xFF0A1410)       // Deep pine-charcoal ledger canvas
val SavioDarkSurface = Color(0xFF12211B)          // Elevated forest-charcoal card
val SavioDarkSurfaceVariant = Color(0xFF192D25)   // Subtle recessed dark well
val SavioDarkBorder = Color(0xFF253E34)           // Forest hairline border
val SavioDarkBorderSubtle = Color(0xFF1D3229)     // Ultra-subtle dark divider
val SavioDarkInk = Color(0xFFF3F7F4)              // Primary crisp off-white ink
val SavioDarkBody = Color(0xFFC9D8D0)             // High-contrast dark body ink
val SavioDarkMuted = Color(0xFF94AEA0)            // Secondary labels on dark (>=5.4:1)
val SavioDarkEmeraldContainer = Color(0xFF143C2E) // Active pill / highlight container on dark
val SavioDarkEmeraldBorder = Color(0xFF265C47)    // Crisp sage hairline on dark
val SavioDarkSpendRose = Color(0xFFFCA5A5)        // Accessible debit coral on dark
val SavioDarkSpendRoseBg = Color(0xFF3B1517)      // Recessed debit well on dark
val SavioDarkSpendRoseBorder = Color(0xFF7F1D1D)  // Dark rose hairline
val SavioDarkTransferCobalt = Color(0xFF93C5FD)   // Accessible transfer blue on dark
val SavioDarkTransferCobaltBg = Color(0xFF152946) // Recessed transfer well on dark
val SavioDarkTransferCobaltBorder = Color(0xFF1E40AF) // Dark cobalt hairline
val SavioDarkGoldNotes = Color(0xFFFCD34D)        // Accessible warm gold on dark (>=10:1)
val SavioDarkGoldNotesBg = Color(0xFF332409)      // Recessed dark amber well
val SavioDarkGoldNotesBorder = Color(0xFF6B4C11)  // Dark amber hairline
val SavioDarkCreditViolet = Color(0xFFC4B5FD)     // Accessible soft violet on dark (>=8.5:1)
val SavioDarkCreditVioletBg = Color(0xFF24193D)   // Recessed dark violet well

// ==========================================
// Theme-Aware Dynamic Surface & Ink Tokens
// Automatically switch between Warm Ivory Light and Deep Forest-Charcoal Dark
// ==========================================
@androidx.compose.runtime.Immutable
data class SavioColors(
    val background: Color,
    val backgroundMesh: Color,
    val surface: Color,
    val surfaceTranslucent: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val cardBorderSubtle: Color,
    val pillBg: Color,
    val slateDark: Color,
    val slateBody: Color,
    val slateMuted: Color,
    val slateSubtle: Color,
    val accentText: Color,
    val emeraldContainer: Color,
    val emeraldBorder: Color,
    val spendRose: Color,
    val spendRoseBg: Color,
    val spendRoseBorder: Color,
    val transferIndigo: Color,
    val transferIndigoBg: Color,
    val transferIndigoBorder: Color,
    val goldNotes: Color,
    val goldNotesBg: Color,
    val goldNotesBorder: Color,
    val creditViolet: Color,
    val creditVioletBg: Color,
    val blacklistRed: Color,
    val blacklistBg: Color,
    val blacklistMuted: Color,
    val statusActiveGreen: Color,
    val chartPalette: List<Color>
)

val LightSavioColors = SavioColors(
    background = LightGlassBackground,
    backgroundMesh = LightGlassBackgroundMesh,
    surface = LightGlassSurface,
    surfaceTranslucent = LightGlassSurfaceTranslucent,
    cardBg = LightGlassCardBg,
    cardBorder = LightGlassCardBorder,
    cardBorderSubtle = LightGlassCardBorderSubtle,
    pillBg = LightGlassPillBg,
    slateDark = LightSavioSlateDark,
    slateBody = LightSavioSlateBody,
    slateMuted = LightSavioSlateMuted,
    slateSubtle = LightSavioSlateSubtle,
    accentText = SavioEmerald,
    emeraldContainer = LightSavioEmeraldContainer,
    emeraldBorder = LightSavioEmeraldBorder,
    spendRose = LightSavioSpendRose,
    spendRoseBg = LightSavioSpendRoseBg,
    spendRoseBorder = LightSavioSpendRoseBorder,
    transferIndigo = LightSavioTransferIndigo,
    transferIndigoBg = LightSavioTransferIndigoBg,
    transferIndigoBorder = LightSavioTransferIndigoBorder,
    goldNotes = LightSavioGoldNotes,
    goldNotesBg = LightSavioGoldNotesBg,
    goldNotesBorder = LightSavioGoldNotesBorder,
    creditViolet = LightSavioCreditViolet,
    creditVioletBg = LightSavioCreditVioletBg,
    blacklistRed = LightSavioBlacklistRed,
    blacklistBg = LightSavioBlacklistBg,
    blacklistMuted = LightSavioBlacklistMuted,
    statusActiveGreen = LightStatusActiveGreen,
    chartPalette = LightSavioChartPalette
)

val DarkSavioColors = SavioColors(
    background = SavioDarkBackground,
    backgroundMesh = SavioDarkSurface,
    surface = SavioDarkSurface,
    surfaceTranslucent = SavioDarkSurfaceVariant,
    cardBg = SavioDarkSurface,
    cardBorder = SavioDarkBorder,
    cardBorderSubtle = SavioDarkBorderSubtle,
    pillBg = SavioDarkEmeraldContainer,
    slateDark = SavioDarkInk,
    slateBody = SavioDarkBody,
    slateMuted = SavioDarkMuted,
    slateSubtle = SavioDarkMuted,
    accentText = SavioPistachio,
    emeraldContainer = SavioDarkEmeraldContainer,
    emeraldBorder = SavioDarkEmeraldBorder,
    spendRose = SavioDarkSpendRose,
    spendRoseBg = SavioDarkSpendRoseBg,
    spendRoseBorder = SavioDarkSpendRoseBorder,
    transferIndigo = SavioDarkTransferCobalt,
    transferIndigoBg = SavioDarkTransferCobaltBg,
    transferIndigoBorder = SavioDarkTransferCobaltBorder,
    goldNotes = SavioDarkGoldNotes,
    goldNotesBg = SavioDarkGoldNotesBg,
    goldNotesBorder = SavioDarkGoldNotesBorder,
    creditViolet = SavioDarkCreditViolet,
    creditVioletBg = SavioDarkCreditVioletBg,
    blacklistRed = SavioDarkSpendRose,
    blacklistBg = SavioDarkSpendRoseBg,
    blacklistMuted = SavioDarkMuted,
    statusActiveGreen = SavioPistachio,
    chartPalette = DarkSavioChartPalette
)

val LocalSavioColors = androidx.compose.runtime.staticCompositionLocalOf { LightSavioColors }

val GlassBackground: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.background
val GlassBackgroundMesh: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.backgroundMesh
val GlassSurface: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.surface
val GlassSurfaceTranslucent: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.surfaceTranslucent
val GlassCardBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.cardBg
val GlassCardBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.cardBorder
val GlassCardBorderSubtle: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.cardBorderSubtle
val GlassPillBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.pillBg
val SavioSlateDark: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.slateDark
val SavioSlateBody: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.slateBody
val SavioSlateMuted: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.slateMuted
val SavioSlateSubtle: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.slateSubtle
val SavioAccentText: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.accentText
val SavioEmeraldContainer: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.emeraldContainer
val SavioEmeraldBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.emeraldBorder
val SavioSpendRose: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.spendRose
val SavioSpendRoseBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.spendRoseBg
val SavioSpendRoseBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.spendRoseBorder
val SavioTransferIndigo: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.transferIndigo
val SavioTransferIndigoBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.transferIndigoBg
val SavioTransferIndigoBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.transferIndigoBorder
val SavioGoldNotes: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.goldNotes
val SavioGoldNotesBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.goldNotesBg
val SavioGoldNotesBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.goldNotesBorder
val SavioCreditViolet: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.creditViolet
val SavioCreditVioletBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.creditVioletBg
val SavioBlacklistRed: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.blacklistRed
val SavioBlacklistBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.blacklistBg
val SavioBlacklistMuted: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.blacklistMuted
val StatusActiveGreen: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.statusActiveGreen
val SavioChartPalette: List<Color> @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalSavioColors.current.chartPalette

// ==========================================
// Aliases for Smooth Compatibility
// ==========================================
val BentoPurplePrimary = SavioEmerald
val BentoPurpleDark: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSlateDark
val BentoLavenderCard: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassCardBg
val BentoLavenderContainer: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioEmeraldContainer
val BentoLavenderLight: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassBackgroundMesh
val BentoCardBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassCardBg
val BentoCardBorder: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassCardBorder
val BentoBorderLight: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassCardBorderSubtle
val BentoDarkTile = SavioForestBg

val BentoDebitRed: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRose
val BentoDebitRedBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRoseBg
val BentoTransferPurple: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioTransferIndigo
val BentoTransferPurpleBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioTransferIndigoBg
val BentoSpendPlum: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRose
val BentoSpendPlumBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRoseBg

val BentoBackgroundLight: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassBackground
val BentoSurfaceLight: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = GlassSurface
val BentoTextPrimary: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSlateDark
val BentoTextSecondary: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSlateBody
val BentoTextTertiary: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSlateMuted
val BentoPillDark = SavioEmerald

val BentoBackgroundDark = SavioDarkBackground
val BentoSurfaceDark = SavioDarkSurface
val BentoSurfaceVariantDark = SavioDarkSurfaceVariant
val BentoTextDarkPrimary = SavioDarkInk
val BentoTextDarkSecondary = SavioDarkBody

val SavioLogoAccent = SavioEmerald
val SavioSavingsGreen: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = StatusActiveGreen
val SavioSavingsGreenBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioEmeraldContainer
val SavioSpendRed: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRose
val SavioSpendRedBg: Color @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = SavioSpendRoseBg
