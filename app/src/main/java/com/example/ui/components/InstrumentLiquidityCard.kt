package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.models.InstrumentSpendSummary
import com.example.ui.models.InstrumentType
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioGoldNotesBg
import com.example.ui.theme.SavioGoldNotesBorder
import com.example.ui.theme.SavioPistachio
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InstrumentLiquidityCard(
    instruments: List<InstrumentSpendSummary>,
    selectedAccount: String?,
    onSelectAccount: (String?) -> Unit,
    currency: String,
    onEditInstrument: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    matchingCount: Int? = null,
    includedCount: Int? = null,
    filterMonth: String? = null,
    gross: com.example.engine.SpendLedger.GrossSpend? = null,
    pendingByInstrument: Map<String, Int> = emptyMap(),
    matchesByInstrument: Map<String, Int> = emptyMap()
) {
    val pendingCount = pendingByInstrument.values.sum()
    if (instruments.isEmpty() && pendingCount == 0 && selectedAccount == null) return

    val haptic = LocalHapticFeedback.current

    val selectedSummary = remember(instruments, selectedAccount) {
        if (selectedAccount == null) null
        else instruments.firstOrNull { it.selectionKey.equals(selectedAccount, ignoreCase = true) }
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = GlassCardBg),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, GlassCardBorder, RoundedCornerShape(24.dp))
            .testTag("instrument_liquidity_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AnalyticsHeading(
                        title = "Payment Instruments",
                        hint = if (onEditInstrument != null) "Hold to edit rules" else null
                    )
                    Text(
                        text = when {
                            instruments.isNotEmpty() -> "Tap to filter"
                            pendingCount > 0 -> "Waiting for conversion"
                            else -> "No spending included"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = SavioSlateMuted
                    )
                }

                if (onEditInstrument != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SavioEmeraldContainer,
                        border = BorderStroke(1.dp, SavioEmeraldBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onEditInstrument("") }
                            .testTag("add_instrument_rule_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add rule",
                                tint = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp
                                ),
                                color = com.example.ui.theme.SavioAccentText
                            )
                        }
                    }
                }
            }
            ConversionNote(pendingCount, wallet = true)
            if (instruments.isNotEmpty()) gross?.let { RefundBreakdown(it, currency, showShares = instruments.any { item -> item.percentageOfTotal > 0 }) }

            // Active Account Filter Banner with explicit Clear pill
            AnimatedVisibility(
                visible = selectedAccount != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(160))
            ) {
                selectedAccount?.let {
                    val activeName = selectedSummary?.accountInfo ?: "Selected instrument"
                    val counts = matchingCount?.let { filterCountLabel(it, includedCount) }
                    val countSuffix = buildString {
                        if (filterMonth != null) append(" · $filterMonth")
                        if (counts != null) append("\n$counts")
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("instrument_filter_banner"),
                        shape = RoundedCornerShape(12.dp),
                        color = SavioEmeraldContainer,
                        border = BorderStroke(1.dp, SavioEmeraldBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Filtered: $activeName$countSuffix",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    textDirection = TextDirection.ContentOrLtr
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = SavioForestBg,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onSelectAccount(null) }
                                    .testTag("instrument_clear_filter")
                            ) {
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioForestInk,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (instruments.isEmpty()) return@Column
            Spacer(modifier = Modifier.height(14.dp))

            val badgeHeight = with(LocalDensity.current) {
                MaterialTheme.typography.labelSmall.lineHeight.toDp() + 4.dp
            }
            // Give the subcomposed AdaptiveAmount a known slot during intrinsic measurement.
            val amountHeight = with(LocalDensity.current) {
                maxOf(48.dp, MaterialTheme.typography.titleLarge.lineHeight.toDp())
            }
            InstrumentStrip {
                instruments.forEach { item ->
                    val isSelected = item.selectionKey.equals(selectedAccount, ignoreCase = true)
                    val isDarkCard = item.instrumentType == InstrumentType.CARD
                    val isCashBucket = item.accountInfo.equals("Cash", ignoreCase = true) ||
                        item.accountInfo.equals("Cash / Manual", ignoreCase = true) ||
                        item.accountInfo.equals("Other / Cash", ignoreCase = true)
                    val kindLabel = when (item.instrumentType) {
                        InstrumentType.CARD -> "CARD"
                        InstrumentType.UPI -> "UPI"
                        InstrumentType.BANK_ACCOUNT -> "BANK"
                        InstrumentType.OTHER -> if (isCashBucket) "CASH" else "OTHER"
                    }
                    val isBillsBucket = item.selectionKey == "Credit Card Bills"
                    val isRegistered = item.selectionKey != item.accountInfo
                    val editInstrument = onEditInstrument?.takeUnless { isCashBucket || isBillsBucket }
                    val showRegisterAction = !isRegistered && editInstrument != null

                    val cardBg = if (isDarkCard) SavioForestBg else GlassSurfaceTranslucent
                    val cardBorder = when {
                        isSelected && isDarkCard -> BorderStroke(2.dp, SavioPistachio)
                        isSelected -> BorderStroke(2.dp, com.example.ui.theme.SavioAccentText)
                        isDarkCard -> BorderStroke(1.dp, SavioForestBg)
                        else -> BorderStroke(1.dp, GlassCardBorder)
                    }
                    val primaryInk = if (isDarkCard) SavioForestInk else SavioSlateDark
                    val secondaryInk = if (isDarkCard) SavioForestMuted else SavioSlateMuted
                    val pctBg = if (isDarkCard) SavioForestSurface else SavioEmeraldContainer
                    val pctFg = if (isDarkCard) SavioPistachio else com.example.ui.theme.SavioAccentText
                    val dividerColor = if (isDarkCard) SavioForestInk.copy(alpha = 0.14f) else GlassCardBorderSubtle

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        border = cardBorder,
                        modifier = Modifier
                            .width(204.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClickLabel = "Filter by instrument",
                                onLongClickLabel = editInstrument?.let { "Edit instrument" },
                                onClick = {
                                    onSelectAccount(if (isSelected) null else item.selectionKey)
                                },
                                onLongClick = editInstrument?.let { edit ->
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        edit(item.selectionKey)
                                    }
                                }
                            )
                            .testTag("instrument_chip_${item.accountInfo}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // Top row: Instrument kind + share % pill
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = badgeHeight),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = kindLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp
                                    ),
                                    color = secondaryInk
                                )

                                if (!isBillsBucket) Surface(
                                    shape = CircleShape,
                                    color = pctBg
                                ) {
                                    Text(
                                        text = if (item.totalSpent < 0) "Refund" else com.example.util.Formatters.percentLabel(item.percentageOfTotal),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = pctFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Account / Card Name + Prominent Spend Amount
                            Text(
                                text = item.accountInfo,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = primaryInk
                            )

                            Box(Modifier.height(amountHeight), contentAlignment = Alignment.CenterStart) {
                                AdaptiveAmount(
                                    label = "Total for ${item.accountInfo}",
                                    amount = item.totalSpent,
                                    currency = currency,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.4).sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    ink = primaryInk,
                                    chipBackground = if (isDarkCard) SavioForestSurface else GlassCardBg,
                                    chipModifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = dividerColor)
                            Spacer(modifier = Modifier.height(8.dp))

                            val pending = pendingByInstrument[item.selectionKey] ?: 0
                            val matches = matchesByInstrument[item.selectionKey] ?: item.transactionCount
                            if (pending > 0) {
                                Text("${item.transactionCount} converted · $pending pending",
                                    style = MaterialTheme.typography.labelSmall, color = secondaryInk)
                            }
                            // Keep the transaction counts on the same baseline even without edit controls.
                            Spacer(Modifier.weight(1f))
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = badgeHeight),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    modifier = Modifier.weight(1f, fill = false),
                                    text = if (matches > item.transactionCount + pending) "${item.transactionCount} included of $matches"
                                        else androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.txn_count, matches, matches),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        textDirection = TextDirection.Ltr,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = secondaryInk
                                )

                                if (showRegisterAction) {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = SavioGoldNotesBg,
                                        border = BorderStroke(1.dp, SavioGoldNotesBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable { onEditInstrument?.invoke(item.accountInfo) }
                                            .testTag("register_instrument_${item.accountInfo}")
                                    ) {
                                        Text(
                                            text = "Register",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = SavioGoldNotes,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = if (isCashBucket) "Manual" else if (isBillsBucket) "Bills" else "Saved rule",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = secondaryInk
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstrumentStrip(content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(scroll).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
        // Draw hints in the card's side padding without covering the swipe targets.
        if (scroll.canScrollBackward || scroll.canScrollForward) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null,
                tint = if (scroll.canScrollBackward) SavioSlateMuted else GlassCardBorder,
                modifier = Modifier.align(Alignment.CenterStart).offset(x = (-18).dp).size(18.dp)
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = if (scroll.canScrollForward) SavioSlateMuted else GlassCardBorder,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = 18.dp).size(18.dp)
            )
        }
    }
}
