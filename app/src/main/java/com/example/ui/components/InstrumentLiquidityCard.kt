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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InstrumentLiquidityCard(
    instruments: List<InstrumentSpendSummary>,
    selectedAccount: String?,
    onSelectAccount: (String?) -> Unit,
    currency: String,
    onEditInstrument: ((String) -> Unit)? = null,
    registeredInstrumentNames: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    if (instruments.isEmpty()) return

    val haptic = LocalHapticFeedback.current

    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }

    val selectedSummary = remember(instruments, selectedAccount) {
        if (selectedAccount == null) null
        else instruments.firstOrNull { it.accountInfo == selectedAccount }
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
            // Header (icon-free, crisp hierarchy + "+ Add" button)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Payment Instruments",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tap to filter · hold to edit rules",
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
                                contentDescription = "Add Rule",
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

            // Active Account Filter Banner with explicit Clear pill
            AnimatedVisibility(
                visible = selectedAccount != null,
                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(160))
            ) {
                selectedAccount?.let { activeName ->
                    val countSuffix = selectedSummary?.let {
                        " (${it.transactionCount} ${if (it.transactionCount == 1) "txn" else "txns"})"
                    } ?: ""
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
                                    fontFeatureSettings = "tnum"
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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

            Spacer(modifier = Modifier.height(14.dp))

            // Horizontal Tactile Wallet Deck
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                instruments.forEach { item ->
                    val isSelected = selectedAccount == item.accountInfo
                    val isDarkCard = item.instrumentType == InstrumentType.CARD
                    val kindLabel = when (item.instrumentType) {
                        InstrumentType.CARD -> "CARD"
                        InstrumentType.UPI -> "UPI"
                        InstrumentType.BANK_ACCOUNT -> "BANK"
                        InstrumentType.OTHER -> "CASH"
                    }
                    val isRegistered = registeredInstrumentNames.any {
                        it.equals(item.accountInfo, ignoreCase = true)
                    }
                    val isCashBucket = item.accountInfo.equals("Cash", ignoreCase = true) ||
                        item.accountInfo.equals("Cash / Manual", ignoreCase = true) ||
                        item.accountInfo.equals("Other / Cash", ignoreCase = true)
                    val showRegisterAction = !isRegistered && onEditInstrument != null && !isCashBucket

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
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClickLabel = "Filter by instrument",
                                onLongClickLabel = "Edit instrument",
                                onClick = {
                                    onSelectAccount(if (isSelected) null else item.accountInfo)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onEditInstrument?.invoke(item.accountInfo)
                                }
                            )
                            .testTag("instrument_chip_${item.accountInfo}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // Top row: Instrument kind + share % pill
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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

                                Surface(
                                    shape = CircleShape,
                                    color = pctBg
                                ) {
                                    Text(
                                        text = "${item.percentageOfTotal.toInt()}%",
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
                                color = primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = "$currency${numberFormatter.format(item.totalSpent)}",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.4).sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = primaryInk,
                                maxLines = 1
                            )

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(thickness = 1.dp, color = dividerColor)
                            Spacer(modifier = Modifier.height(8.dp))

                            // Bottom strip: txn count + Register action or Saved rule label
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.transactionCount} ${if (item.transactionCount == 1) "txn" else "txns"}",
                                    style = MaterialTheme.typography.labelSmall.copy(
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
                                        text = if (isCashBucket) "Manual" else "Saved rule",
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
