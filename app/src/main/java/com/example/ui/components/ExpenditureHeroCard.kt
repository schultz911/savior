package com.example.ui.components

import com.example.engine.SpendLedger.Subtotal
import com.example.engine.SpendLedger.ConversionCoverage
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioPistachio

@Composable
fun ExpenditureHeroCard(
    monthDisplay: String,
    totalExpenditure: Double,
    transfersTotal: Double,
    spendsTotal: Double,
    creditCardsTotal: Double = 0.0,
    selfTotal: Double = 0.0,
    currency: String,
    monthlySalary: Double = 0.0,
    monthlySavings: Double = 0.0,
    monthlyBudget: Double = 0.0,
    isNotificationActive: Boolean,
    onToggleNotification: (Boolean) -> Unit,
    notificationsAllowed: Boolean = true,
    onSetSalary: (() -> Unit)? = null,
    safeSpendPacing: com.example.ui.SafeSpendPacing? = null,
    upcomingCommitmentsCount: Int = 0,
    onUpcomingCommitmentsClick: (() -> Unit)? = null,
    queuedActionLabel: String? = null,
    onQueuedActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trackingNotice: String? = null,
    emptyCurrent: Boolean = false,
    missingHistory: Boolean = false,
    futureMonth: Boolean = false,
    excessRefunds: Double = 0.0,
    conversionCoverage: ConversionCoverage = ConversionCoverage.COMPLETE,
    subtotalCoverage: Map<Subtotal, ConversionCoverage> = emptyMap()
) {
    fun Subtotal.caption() = if (subtotalCoverage[this] == ConversionCoverage.PARTIAL) "$label · Provisional" else label
    fun Subtotal.visibleAmount(value: Double) = value.takeUnless { subtotalCoverage[this] == ConversionCoverage.UNAVAILABLE }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SavioForestBg)
            .testTag("hero_expenditure_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val spendLabel = when (conversionCoverage) {
            ConversionCoverage.COMPLETE -> "Net monthly spend"
            ConversionCoverage.PARTIAL -> "Converted spend"
            ConversionCoverage.UNAVAILABLE -> "Spend unavailable"
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spendLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = SavioForestMuted
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SavioForestSurface,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onToggleNotification(!isNotificationActive) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isNotificationActive && notificationsAllowed) {
                        LivePulseDot()
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Live bar",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = SavioForestInk
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.NotificationsOff,
                            contentDescription = null,
                            tint = com.example.ui.theme.SavioForestDanger,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isNotificationActive && !notificationsAllowed) "Notifications off" else "Bar off",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = com.example.ui.theme.SavioForestDanger
                        )
                    }
                }
            }
        }

        if (futureMonth) {
            Text("Spending and savings tracking starts in $monthDisplay.", color = SavioForestInk)
            BillRadarRow(upcomingCommitmentsCount, onUpcomingCommitmentsClick)
            return@Column
        }
        if (missingHistory) {
            Text("No transactions recorded for $monthDisplay.", color = SavioForestInk)
            BillRadarRow(upcomingCommitmentsCount, onUpcomingCommitmentsClick)
            return@Column
        }

        if (trackingNotice != null) Text(trackingNotice, color = SavioForestInk)
        else if (emptyCurrent) Text("No spending recorded yet", color = SavioForestInk)

        // Open, effortless warm-cream tabular ₹ figure directly on Deep Banknote Forest
        if (conversionCoverage != ConversionCoverage.UNAVAILABLE) AdaptiveAmount(
            label = spendLabel,
            amount = totalExpenditure,
            currency = currency,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = "tnum"
            ),
            ink = SavioForestInk,
            chipBackground = SavioForestSurface
        )

        // Slim hairline budget bar (only if budget is configured)
        if (conversionCoverage != ConversionCoverage.COMPLETE && (monthlyBudget > 0 || monthlySalary > 0)) {
            Text(
                if (conversionCoverage == ConversionCoverage.UNAVAILABLE)
                    "Budget and savings figures need converted amounts."
                else "Budget and savings figures are provisional.",
                style = MaterialTheme.typography.labelMedium,
                color = SavioForestMuted
            )
        }
        if (monthlyBudget > 0 && conversionCoverage != ConversionCoverage.UNAVAILABLE) {
            val progress = (totalExpenditure / monthlyBudget).toFloat().coerceIn(0f, 1f)
            val budgetUsage = com.example.util.Formatters.usageLabel(totalExpenditure, monthlyBudget)
            val remaining = com.example.util.Formatters.currencyDifference(monthlyBudget, totalExpenditure)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (remaining < 0.0) com.example.ui.theme.SavioForestDanger else SavioPistachio,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(0.42f)) {
                        AdaptiveAmount(
                            label = "Monthly budget",
                            amount = monthlyBudget,
                            currency = currency,
                            style = MaterialTheme.typography.labelSmall,
                            ink = SavioForestMuted,
                            chipBackground = SavioForestSurface,
                            displayPrefix = "Budget "
                        )
                    }
                    val overBudget = remaining < 0.0
                    Box(modifier = Modifier.weight(0.58f), contentAlignment = Alignment.CenterEnd) {
                        AdaptiveAmount(
                            label = if (overBudget) "Amount over budget" else "Budget remaining",
                            amount = kotlin.math.abs(remaining),
                            currency = currency,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            ink = if (overBudget) com.example.ui.theme.SavioForestDanger else SavioPistachio,
                            chipBackground = SavioForestSurface,
                            displayPrefix = if (overBudget) "Over by " else "",
                            displaySuffix = if (overBudget) "" else " left · $budgetUsage used",
                            exactSuffix = ""
                        )
                    }
                }
            }
        }

        if (monthlyBudget > 0 && conversionCoverage == ConversionCoverage.UNAVAILABLE) {
            AdaptiveAmount(
                label = "Monthly budget", amount = monthlyBudget, currency = currency,
                style = MaterialTheme.typography.labelSmall, ink = SavioForestMuted,
                chipBackground = SavioForestSurface, displayPrefix = "Budget "
            )
        }

        // Signature 3-tile Banknote Forest summary strip: Saved | Safe/Day | Action or Bills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (monthlySalary > 0 && trackingNotice == null) {
                ForestStatTile(
                    label = if (emptyCurrent) "Salary remaining" else if (conversionCoverage == ConversionCoverage.UNAVAILABLE || monthlySavings >= 0) "Saved" else "Deficit",
                    value = "Unavailable",
                    amount = monthlySavings.takeUnless { conversionCoverage == ConversionCoverage.UNAVAILABLE },
                    showPositiveSign = true,
                    currency = currency,
                    valueColor = when {
                        conversionCoverage == ConversionCoverage.UNAVAILABLE -> SavioForestMuted
                        monthlySavings >= 0 -> SavioPistachio
                        else -> com.example.ui.theme.SavioForestDanger
                    },
                    modifier = Modifier.weight(1f)
                )
            } else if (monthlySalary <= 0 && onSetSalary != null) {
                ForestStatTile(
                    label = "Salary",
                    value = "Set monthly salary",
                    valueColor = SavioPistachio,
                    onClick = onSetSalary,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ForestStatTile(
                    label = Subtotal.MERCHANT.caption(),
                    value = "—",
                    amount = Subtotal.MERCHANT.visibleAmount(spendsTotal),
                    currency = currency,
                    valueColor = SavioForestInk,
                    modifier = Modifier.weight(1f)
                )
            }

            if (safeSpendPacing != null && monthlyBudget > 0) {
                ForestStatTile(
                    label = "Safe daily spend",
                    value = if (safeSpendPacing.reservePending) "Bill conversion pending" else "Unavailable",
                    amount = safeSpendPacing.safeDailySpend.takeUnless {
                        safeSpendPacing.reservePending || conversionCoverage == ConversionCoverage.UNAVAILABLE
                    },
                    currency = currency,
                    valueColor = SavioForestInk,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ForestStatTile(
                    label = Subtotal.TRANSFER.caption(),
                    value = "—",
                    amount = Subtotal.TRANSFER.visibleAmount(transfersTotal),
                    currency = currency,
                    valueColor = com.example.ui.theme.SavioForestSky,
                    modifier = Modifier.weight(1f)
                )
            }

            // Third tile prioritizes queued action (unknown transfer / new card), else upcoming bills, else Self
            if (!queuedActionLabel.isNullOrBlank() && onQueuedActionClick != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = com.example.ui.theme.SavioForestAmberBg,
                    border = BorderStroke(1.dp, com.example.ui.theme.SavioForestAmberBorder),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onQueuedActionClick() }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = queuedActionLabel,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDirection = TextDirection.Ltr
                                ),
                                color = com.example.ui.theme.SavioForestAmberValue,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = com.example.ui.theme.SavioForestAmberValue,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            } else {
                ForestStatTile(
                    label = Subtotal.SELF.caption(),
                    value = "—",
                    amount = Subtotal.SELF.visibleAmount(selfTotal),
                    currency = currency,
                    valueColor = SavioPistachio,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        BillRadarRow(upcomingCommitmentsCount, onUpcomingCommitmentsClick)

        @Composable
        fun RowScope.SubtotalCell(group: Subtotal, value: Double) {
            val label = group.caption()
            val amount = group.visibleAmount(value)
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = SavioForestMuted)
                if (amount == null) {
                    Text("—", style = MaterialTheme.typography.titleMedium, color = SavioForestInk)
                } else {
                    AdaptiveAmount(
                        label = label, amount = amount, currency = currency,
                        style = MaterialTheme.typography.titleMedium,
                        ink = SavioForestInk, chipBackground = SavioForestSurface
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom) {
                SubtotalCell(Subtotal.MERCHANT, spendsTotal)
                SubtotalCell(Subtotal.TRANSFER, transfersTotal)
            }
            if (excessRefunds >= 0.005) {
                AdaptiveAmount(
                    label = "Excess refunds", amount = -excessRefunds, currency = currency,
                    style = MaterialTheme.typography.labelSmall, ink = SavioForestMuted,
                    chipBackground = SavioForestSurface, displayPrefix = "Excess refunds "
                )
            }
            HorizontalDivider(color = SavioForestInk.copy(alpha = 0.16f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Bottom) {
                SubtotalCell(Subtotal.CARD, creditCardsTotal)
                SubtotalCell(Subtotal.SELF, selfTotal)
            }
        }
    }
}

@Composable
private fun BillRadarRow(upcomingCommitmentsCount: Int, onUpcomingCommitmentsClick: (() -> Unit)?) {
    if (onUpcomingCommitmentsClick != null) {
        Surface(
            onClick = onUpcomingCommitmentsClick,
            shape = RoundedCornerShape(16.dp),
            color = SavioForestSurface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Subscription & Bill Radar",
                    style = MaterialTheme.typography.labelLarge,
                    color = SavioForestInk,
                    modifier = Modifier.weight(1f)
                )
                if (upcomingCommitmentsCount > 0) {
                    Text(
                        text = "$upcomingCommitmentsCount unpaid",
                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                        color = SavioForestMuted
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = SavioForestMuted,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun LivePulseDot() {
    val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
    val alphaState = if (isReducedMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
    }
    // Read animated alpha inside draw-phase graphicsLayer so parent hero never recomposes at 60fps
    Box(
        modifier = Modifier
            .size(7.dp)
            .graphicsLayer { alpha = alphaState?.value ?: 1f }
            .clip(CircleShape)
            .background(SavioPistachio)
    )
}

@Composable
private fun ForestStatTile(
    label: String,
    value: String,
    valueColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    amount: Double? = null,
    currency: String = "",
    showPositiveSign: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SavioForestSurface,
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable { onClick() } else Modifier
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SavioForestMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (amount != null) {
                AdaptiveAmount(
                    label = label,
                    amount = amount,
                    currency = currency,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    ink = valueColor,
                    chipBackground = SavioForestBg,
                    showPositiveSign = showPositiveSign
                )
            } else {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        textDirection = TextDirection.Ltr
                    ),
                    color = valueColor,
                    maxLines = if (onClick != null) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
