package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ==========================================
// Savio₹ Option 5 — Banknote Forest Split
// Deep Indian ₹500 Forest (#0D3B2E) + Warm Ivory Ledger (#FAF9F5)
// ==========================================

// Core Warm Ivory Canvas & Elevated White Surfaces
val GlassBackground = Color(0xFFFAF9F5)           // Warm crisp ivory ledger canvas
val GlassBackgroundMesh = Color(0xFFF3F1EA)       // Soft warm stone deck
val GlassSurface = Color(0xFFFFFFFF)              // Pure alabaster card
val GlassSurfaceTranslucent = Color(0xFFF5F3EC)   // Subtle tinted ivory well
val GlassCardBg = Color(0xFFFFFFFF)               // Primary card surface
val GlassCardBorder = Color(0xFFEAE7DF)           // Warm sand hairline border
val GlassCardBorderSubtle = Color(0xFFF0EDE6)     // Ultra-subtle divider
val GlassPillBg = Color(0xFFE6F3EC)               // Soft botanical pill tint

// Split-Canvas Deep Banknote Forest Top Tokens
val SavioForestBg = Color(0xFF0D3B2E)             // Deep banknote forest canvas (top half)
val SavioForestSurface = Color(0xFF164A3B)        // Elevated tile on forest
val SavioForestInk = Color(0xFFFAF8F0)            // Warm cream ink on forest
val SavioForestMuted = Color(0xFFA7D7C5)          // Soft sage label on forest
val SavioPistachio = Color(0xFF86EFAC)            // Signature pistachio ₹ & positive savings on forest

// Typography & Text Tokens (WCAG AAA on #FAF9F5 / #FFFFFF)
val SavioSlateDark = Color(0xFF14231C)            // Deep forest-ink headings & titles
val SavioSlateBody = Color(0xFF334139)            // High-contrast readable body
val SavioSlateMuted = Color(0xFF6B7770)           // Secondary labels & timestamps
val SavioSlateSubtle = Color(0xFF949F98)          // Placeholders & subtle captions
val SavioOnAccent = Color(0xFFFAF8F0)             // Warm cream ink on Deep Forest (#0D3B2E)

// Primary Brand & Savings Accent: Deep Banknote Forest
val SavioEmerald = Color(0xFF0D3B2E)              // Primary brand & active CTA
val SavioEmeraldLight = Color(0xFF166534)         // Mid botanical green
val SavioEmeraldContainer = Color(0xFFE8F4EE)     // Soft sage-mint container
val SavioEmeraldBorder = Color(0xFFBBDDC9)        // Refined sage border

// Financial Transaction Semantics (Restrained, High Contrast on Ivory)
val SavioSpendRose = Color(0xFFB91C1C)            // Refined crimson-terracotta for debits
val SavioSpendRoseBg = Color(0xFFFEF2F2)          // Soft rose-tinted well
val SavioSpendRoseBorder = Color(0xFFFECACA)      // Hairline rose border

val SavioTransferIndigo = Color(0xFF1D4ED8)       // Crisp royal cobalt for P2P transfers
val SavioTransferIndigoBg = Color(0xFFEFF6FF)     // Soft cobalt well
val SavioTransferIndigoBorder = Color(0xFFBFDBFE) // Hairline cobalt border

val SavioGoldNotes = Color(0xFFB45309)            // Warm saffron-amber for bills & actions
val SavioGoldNotesBg = Color(0xFFFFFBEB)          // Soft warm amber well
val SavioGoldNotesBorder = Color(0xFFFDE68A)      // Warm amber hairline border

val SavioCreditViolet = Color(0xFF6D28D9)         // Deep royal violet for credit card bills
val SavioCreditVioletBg = Color(0xFFF5F3FF)       // Soft lavender well

// Translucent semantic accents for Deep Forest surfaces
val SavioForestDanger = Color(0xFFFCA5A5)         // Muted coral on deep forest
val SavioForestSky = Color(0xFFBAE6FD)            // Muted sky blue on deep forest
val SavioForestAmberBg = Color(0x3DD97706)        // Warm translucent amber tile on forest
val SavioForestAmberBorder = Color(0x73FBBF24)    // Soft gold hairline on forest
val SavioForestAmberInk = Color(0xFFFDE68A)       // Warm cream-gold label on forest
val SavioForestAmberValue = Color(0xFFFEF3C7)     // High-contrast gold value on forest

// Banknote Botanical & Mineral Chart Palette (harmonized with #0D3B2E & #FAF9F5)
val SavioChartPalette = listOf(
    Color(0xFF0D3B2E), // Deep Banknote Forest
    Color(0xFF2B7A62), // Verdigris Sage
    Color(0xFFB45309), // Ochre Saffron
    Color(0xFF1D4ED8), // Royal Cobalt
    Color(0xFF9F3A3A), // Terracotta Clay
    Color(0xFF5B4B8A), // Muted Indigo Slate
    Color(0xFF786B59), // Warm Sandstone
    Color(0xFF15803D), // Botanical Leaf
    Color(0xFFA16207), // Antique Brass
    Color(0xFF6B7770)  // Forest Slate
)

// Blacklisted / Excluded Merchant States
val SavioBlacklistRed = Color(0xFFB91C1C)
val SavioBlacklistBg = Color(0xFFFEF2F2)
val SavioBlacklistMuted = Color(0xFF78827C)

// Status & Positive Savings
val StatusActiveGreen = Color(0xFF15803D)         // Positive savings on ivory

// ==========================================
// Aliases for Smooth Compatibility
// ==========================================
val BentoPurplePrimary = SavioEmerald
val BentoPurpleDark = SavioSlateDark
val BentoLavenderCard = GlassCardBg
val BentoLavenderContainer = SavioEmeraldContainer
val BentoLavenderLight = GlassBackgroundMesh
val BentoCardBg = GlassCardBg
val BentoCardBorder = GlassCardBorder
val BentoBorderLight = GlassCardBorderSubtle
val BentoDarkTile = SavioForestBg

val BentoDebitRed = SavioSpendRose
val BentoDebitRedBg = SavioSpendRoseBg
val BentoTransferPurple = SavioTransferIndigo
val BentoTransferPurpleBg = SavioTransferIndigoBg
val BentoSpendPlum = SavioSpendRose
val BentoSpendPlumBg = SavioSpendRoseBg

val BentoBackgroundLight = GlassBackground
val BentoSurfaceLight = GlassSurface
val BentoTextPrimary = SavioSlateDark
val BentoTextSecondary = SavioSlateBody
val BentoTextTertiary = SavioSlateMuted
val BentoPillDark = SavioEmerald

val BentoBackgroundDark = GlassBackground
val BentoSurfaceDark = GlassSurface
val BentoSurfaceVariantDark = GlassCardBg
val BentoTextDarkPrimary = SavioSlateDark
val BentoTextDarkSecondary = SavioSlateBody

val SavioLogoAccent = SavioEmerald
val SavioSavingsGreen = StatusActiveGreen
val SavioSavingsGreenBg = SavioEmeraldContainer
val SavioSpendRed = SavioSpendRose
val SavioSpendRedBg = SavioSpendRoseBg
