package com.example.ui.components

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioPistachio
import com.example.util.Formatters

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
    savingsGoal: Double = 0.0,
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
    modifier: Modifier = Modifier
) {
    val totalFormatted = remember(totalExpenditure, currency) { Formatters.formatCurrency(totalExpenditure, currency) }
    val spendsFormatted = remember(spendsTotal, currency) { Formatters.formatCurrency(spendsTotal, currency, 0) }
    val transfersFormatted = remember(transfersTotal, currency) { Formatters.formatCurrency(transfersTotal, currency, 0) }
    val creditCardsFormatted = remember(creditCardsTotal, currency) { Formatters.formatCurrency(creditCardsTotal, currency, 0) }
    val selfFormatted = remember(selfTotal, currency) { Formatters.formatCurrency(selfTotal, currency, 0) }
    val savingsFormatted = remember(monthlySavings, currency) {
        if (monthlySavings >= 0) {
            "+${Formatters.formatCurrency(monthlySavings, currency, 0)}"
        } else {
            "-${Formatters.formatCurrency(-monthlySavings, currency, 0)}"
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(SavioForestBg)
            .testTag("hero_expenditure_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top label row + subtle Live HUD toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Net monthly spend",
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

        // Open, effortless warm-cream tabular ₹ figure directly on Deep Banknote Forest
        Text(
            text = totalFormatted,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.0).sp,
                fontFeatureSettings = "tnum"
            ),
            color = SavioForestInk,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )

        // Slim hairline budget bar (only if budget is configured)
        if (monthlyBudget > 0) {
            val progress = (totalExpenditure / monthlyBudget).toFloat().coerceIn(0f, 1f)
            val percentInt = ((totalExpenditure / monthlyBudget) * 100).toInt()
            val remaining = (monthlyBudget - totalExpenditure).coerceAtLeast(0.0)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (totalExpenditure > monthlyBudget) com.example.ui.theme.SavioForestDanger else SavioPistachio,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Budget ${Formatters.formatCurrency(monthlyBudget, currency, 0)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SavioForestMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (totalExpenditure > monthlyBudget) {
                            "Over by ${Formatters.formatCurrency(totalExpenditure - monthlyBudget, currency, 0)}"
                        } else {
                            "${Formatters.formatCurrency(remaining, currency, 0)} left ($percentInt%)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (totalExpenditure > monthlyBudget) com.example.ui.theme.SavioForestDanger else SavioPistachio,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Signature 3-tile Banknote Forest summary strip: Saved | Safe/Day | Action or Bills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (monthlySalary > 0) {
                ForestStatTile(
                    label = if (monthlySavings >= 0) "Saved" else "Deficit",
                    value = savingsFormatted,
                    valueColor = if (monthlySavings >= 0) SavioPistachio else com.example.ui.theme.SavioForestDanger,
                    modifier = Modifier.weight(1f)
                )
            } else if (onSetSalary != null) {
                ForestStatTile(
                    label = "Salary",
                    value = "Set monthly salary",
                    valueColor = SavioPistachio,
                    onClick = onSetSalary,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ForestStatTile(
                    label = "Spends",
                    value = spendsFormatted,
                    valueColor = SavioForestInk,
                    modifier = Modifier.weight(1f)
                )
            }

            if (safeSpendPacing != null && monthlyBudget > 0) {
                ForestStatTile(
                    label = "Safe / day",
                    value = Formatters.formatCurrency(safeSpendPacing.safeDailySpend, currency, 0),
                    valueColor = SavioForestInk,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ForestStatTile(
                    label = "Transfers",
                    value = transfersFormatted,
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
                        Text(
                            text = "Action",
                            style = MaterialTheme.typography.labelSmall,
                            color = com.example.ui.theme.SavioForestAmberInk
                        )
                        Spacer(modifier = Modifier.height(2.dp))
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
            } else if (upcomingCommitmentsCount > 0 || (safeSpendPacing?.upcomingRecurringTotal ?: 0.0) > 0.0) {
                ForestStatTile(
                    label = "Bills ($upcomingCommitmentsCount)",
                    value = Formatters.formatCurrency(safeSpendPacing?.upcomingRecurringTotal ?: 0.0, currency, 0),
                    valueColor = com.example.ui.theme.SavioForestAmberInk,
                    onClick = onUpcomingCommitmentsClick,
                    modifier = Modifier.weight(1f)
                )
            } else {
                ForestStatTile(
                    label = "Self",
                    value = selfFormatted,
                    valueColor = SavioPistachio,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Compact 4-way flow breakdown line (scrolls gracefully on extreme crore amounts)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Spends $spendsFormatted",
                style = MaterialTheme.typography.labelSmall,
                color = SavioForestMuted,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "UPI $transfersFormatted",
                style = MaterialTheme.typography.labelSmall,
                color = SavioForestMuted,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "Cards $creditCardsFormatted",
                style = MaterialTheme.typography.labelSmall,
                color = SavioForestMuted,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "Self $selfFormatted",
                style = MaterialTheme.typography.labelSmall,
                color = SavioForestMuted,
                maxLines = 1,
                softWrap = false
            )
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
    modifier: Modifier = Modifier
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
                color = SavioForestMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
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
