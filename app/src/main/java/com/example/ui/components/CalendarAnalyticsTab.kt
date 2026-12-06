package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.example.data.ExpenseType
import com.example.ui.ExpenseFilter
import com.example.ui.theme.GlassBackgroundMesh
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioChartPalette
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.models.MonthAnalytics
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSavingsGreen
import com.example.ui.theme.SavioSavingsGreenBg
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRed
import com.example.ui.theme.SavioSpendRedBg
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.models.DailyBurnDownData
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.DeleteOutline
import com.example.ui.models.InstrumentSpendSummary
import com.example.data.InstrumentRuleEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun CalendarAnalyticsTab(
    currency: String,
    monthlySalary: Double,
    savingsGoal: Double,
    selectedMonthKey: String,
    last12Months: List<MonthAnalytics>,
    currentMonthExpenses: List<ExpenseEntity>,
    allExpenses: List<ExpenseEntity> = emptyList(),
    burnDownData: DailyBurnDownData? = null,
    instruments: List<InstrumentSpendSummary> = emptyList(),
    instrumentRules: List<InstrumentRuleEntity> = emptyList(),
    selectedAccount: String? = null,
    onSelectAccount: (String?) -> Unit = {},
    onEditInstrument: ((String) -> Unit)? = null,
    registeredInstrumentNames: Set<String> = emptySet(),
    onSelectMonth: (String) -> Unit,
    onNavigateToDashboard: () -> Unit = {},
    onDeleteMonth: ((String) -> Unit)? = null,
    cardActions: TransactionCardActions = TransactionCardActions(),
    isBlacklistedMerchant: ((String) -> Boolean)? = null,
    modifier: Modifier = Modifier
) {
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }

    var selectedDrilldownMonthKey by remember { mutableStateOf<String?>(null) }
    var analyticsFilter by remember { mutableStateOf(ExpenseFilter.ALL) }

    val currentCal = remember { Calendar.getInstance() }
    val currentYear = currentCal.get(Calendar.YEAR)

    val availableYears = remember(allExpenses, currentYear) {
        val yearsFromData = allExpenses.mapNotNull { it.monthKey.split("-").firstOrNull()?.toIntOrNull() }
        (yearsFromData + listOf(currentYear - 1, currentYear, currentYear + 1)).distinct().sorted()
    }
    var selectedYear by remember {
        val initialYear = selectedMonthKey.split("-").firstOrNull()?.toIntOrNull() ?: currentYear
        mutableIntStateOf(initialYear)
    }

    val selectedMonthExpenses = remember(selectedMonthKey, allExpenses, currentMonthExpenses) {
        if (allExpenses.isNotEmpty()) {
            allExpenses.filter { it.monthKey == selectedMonthKey }
        } else {
            currentMonthExpenses
        }
    }

    val monthsForYear = remember(selectedYear, allExpenses, currentMonthExpenses, monthlySalary, last12Months, isBlacklistedMerchant) {
        val sdfShort = SimpleDateFormat("MMM", Locale.US)
        val sdfFull = SimpleDateFormat("MMM yyyy", Locale.US)
        val cal = Calendar.getInstance()
        val expensesByMonth = if (allExpenses.isNotEmpty()) allExpenses.groupBy { it.monthKey } else emptyMap()
        (1..12).mapNotNull { monthNum ->
            cal.set(selectedYear, monthNum - 1, 1)
            val monthKey = String.format(Locale.US, "%04d-%02d", selectedYear, monthNum)
            val fullLabel = sdfFull.format(cal.time)
            val shortLabel = sdfShort.format(cal.time)

            val expensesForM = expensesByMonth[monthKey] ?: if (monthKey == selectedMonthKey) {
                currentMonthExpenses
            } else emptyList()

            val cached = last12Months.firstOrNull { it.monthKey == monthKey }
            val hasData = expensesForM.isNotEmpty() || (cached != null && cached.totalSpent > 0.0)

            if (!hasData) {
                null
            } else {
                val totalSpent = if (expensesForM.isNotEmpty()) {
                    expensesForM.filter {
                        !it.isExcluded &&
                        (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
                        it.type != ExpenseType.SELF &&
                        !it.category.equals("Self", ignoreCase = true) &&
                        it.type != ExpenseType.CREDIT_CARD &&
                        !it.category.equals("Credit Card Bill", ignoreCase = true)
                    }.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
                } else {
                    cached?.totalSpent ?: 0.0
                }
                val savedAmount = monthlySalary - totalSpent
                val isOverspent = totalSpent > monthlySalary
                val rate = if (monthlySalary > 0) (savedAmount / monthlySalary) * 100.0 else 0.0

                MonthAnalytics(
                    monthKey = monthKey,
                    monthLabel = fullLabel,
                    shortLabel = shortLabel,
                    year = selectedYear,
                    monthNumber = monthNum,
                    totalSpent = totalSpent,
                    salary = monthlySalary,
                    savedAmount = savedAmount,
                    isOverspent = isOverspent,
                    savingsRate = rate
                )
            }
        }
    }

    val currentSelectedAnalytics = remember(selectedMonthKey, monthsForYear) {
        monthsForYear.firstOrNull { it.monthKey == selectedMonthKey }
    }

    val selectedTotalSpend = remember(selectedMonthExpenses, currentSelectedAnalytics, isBlacklistedMerchant) {
        currentSelectedAnalytics?.totalSpent
            ?: selectedMonthExpenses.filter {
                !it.isExcluded &&
                (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
                it.type != ExpenseType.SELF &&
                !it.category.equals("Self", ignoreCase = true) &&
                it.type != ExpenseType.CREDIT_CARD &&
                !it.category.equals("Credit Card Bill", ignoreCase = true)
            }.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
    }
    val selectedSavings = monthlySalary - selectedTotalSpend

    // Month-over-Month (MoM) Delta Calculations
    val (prevMonthKey, prevMonthShortLabel) = remember(selectedMonthKey) {
        try {
            val parts = selectedMonthKey.split("-")
            if (parts.size == 2) {
                var year = parts[0].toInt()
                var month = parts[1].toInt() // 1-based
                month -= 1
                if (month < 1) {
                    month = 12
                    year -= 1
                }
                val prevKey = "%04d-%02d".format(year, month)
                val monthNames = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val shortLabel = monthNames[month - 1]
                Pair(prevKey, shortLabel)
            } else Pair(null, "last month")
        } catch (e: Exception) { Pair(null, "last month") }
    }

    val prevMonthExpenses = remember(prevMonthKey, allExpenses) {
        if (prevMonthKey != null && allExpenses.isNotEmpty()) {
            allExpenses.filter { it.monthKey == prevMonthKey }
        } else emptyList()
    }

    val prevTotalSpend = remember(prevMonthExpenses, last12Months, prevMonthKey, isBlacklistedMerchant) {
        if (prevMonthExpenses.isNotEmpty()) {
            prevMonthExpenses.filter {
                !it.isExcluded &&
                (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
                it.type != ExpenseType.SELF &&
                !it.category.equals("Self", ignoreCase = true) &&
                it.type != ExpenseType.CREDIT_CARD &&
                !it.category.equals("Credit Card Bill", ignoreCase = true)
            }.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
        } else {
            last12Months.firstOrNull { it.monthKey == prevMonthKey }?.totalSpent ?: 0.0
        }
    }

    val momDeltaSpend = selectedTotalSpend - prevTotalSpend
    val momDeltaPercent = if (prevTotalSpend > 0) {
        ((selectedTotalSpend - prevTotalSpend) / prevTotalSpend) * 100.0
    } else null

    val crossLinkMap = remember(allExpenses, selectedMonthExpenses) {
        val sourceList = if (allExpenses.isNotEmpty()) allExpenses else selectedMonthExpenses
        com.example.util.InstrumentResolver.buildCrossLinkMap(sourceList)
    }

    val displayedExpenses = remember(selectedMonthExpenses, analyticsFilter, selectedAccount, instrumentRules, crossLinkMap) {
        selectedMonthExpenses.filter { item ->
            val matchesFilter = when (analyticsFilter) {
                ExpenseFilter.ALL -> true
                ExpenseFilter.SPENDS -> item.type == ExpenseType.MERCHANT &&
                        !item.category.equals("Self", ignoreCase = true) &&
                        !item.category.equals("Credit Card Bill", ignoreCase = true)
                ExpenseFilter.TRANSFERS -> item.type == ExpenseType.P2P &&
                        !item.category.equals("Self", ignoreCase = true) &&
                        !item.category.equals("Credit Card Bill", ignoreCase = true)
                ExpenseFilter.CREDIT_CARDS -> item.type == ExpenseType.CREDIT_CARD ||
                        item.category.equals("Credit Card Bill", ignoreCase = true)
                ExpenseFilter.SELF -> item.type == ExpenseType.SELF ||
                        item.category.equals("Self", ignoreCase = true)
            }
            val matchesAccount = com.example.util.InstrumentResolver.matchesInstrument(
                item,
                selectedAccount,
                crossLinkMap,
                instrumentRules
            )
            matchesFilter && matchesAccount
        }
    }

    val groupedDisplayedExpenses = remember(displayedExpenses, isBlacklistedMerchant) {
        groupExpensesByDate(displayedExpenses) { merchant ->
            isBlacklistedMerchant?.invoke(merchant) ?: false
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics_tab"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // 1. Top Card: 12-Month Diverging Cash-Flow Ledger
        item {
            var yearMenuExpanded by remember { mutableStateOf(false) }
            val activeMonthCountByYear = remember(allExpenses) {
                allExpenses
                    .groupBy { it.monthKey.split("-").firstOrNull()?.toIntOrNull() }
                    .mapValues { (_, list) -> list.map { it.monthKey }.distinct().size }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, GlassCardBorder, RoundedCornerShape(24.dp))
                    .testTag("spend_savings_graph_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Header + Accessible Year Dropdown Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "12-Month Spend",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                ),
                                color = SavioSlateDark
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Monthly saved vs overspent",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = SavioSlateMuted
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SavioEmeraldContainer,
                                border = BorderStroke(1.dp, SavioEmeraldBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { yearMenuExpanded = true }
                                    .testTag("analytics_year_dropdown")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = selectedYear.toString(),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = com.example.ui.theme.SavioAccentText
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Select year",
                                        tint = com.example.ui.theme.SavioAccentText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = yearMenuExpanded,
                                onDismissRequest = { yearMenuExpanded = false },
                                containerColor = GlassCardBg
                            ) {
                                availableYears.sortedDescending().forEach { yr ->
                                    val isSel = yr == selectedYear
                                    val monthCount = activeMonthCountByYear[yr] ?: 0
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = yr.toString(),
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = if (isSel) SavioEmerald else SavioSlateDark
                                                )
                                                Spacer(modifier = Modifier.width(14.dp))
                                                Text(
                                                    text = if (monthCount > 0) "$monthCount mo" else "No data",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = SavioSlateMuted
                                                )
                                            }
                                        },
                                        trailingIcon = if (isSel) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = com.example.ui.theme.SavioAccentText,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            yearMenuExpanded = false
                                            selectedYear = yr
                                            val monthPart = selectedMonthKey.split("-").getOrNull(1)?.toIntOrNull() ?: 1
                                            val candidateKey = String.format(Locale.US, "%04d-%02d", yr, monthPart)
                                            val yearMonthsWithData = allExpenses
                                                .filter { it.monthKey.startsWith("$yr-") }
                                                .map { it.monthKey }
                                                .distinct()
                                                .sorted()
                                            val keyToSelect = if (yearMonthsWithData.contains(candidateKey)) {
                                                candidateKey
                                            } else {
                                                yearMonthsWithData.lastOrNull() ?: candidateKey
                                            }
                                            onSelectMonth(keyToSelect)
                                        },
                                        modifier = Modifier.testTag("analytics_year_option_$yr")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Minimal Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(SavioChartPalette[1])
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Saved (above ${currency}0)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = SavioSlateMuted
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(SavioSpendRose)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Overspent (below ${currency}0)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = SavioSlateMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Diverging Cash-Flow Ledger Chart (zero-baseline: Saved up, Overspent down)
                    TwelveMonthStackedBarGraph(
                        months = monthsForYear,
                        selectedMonthKey = selectedMonthKey,
                        onSelectMonth = onSelectMonth,
                        onBarSelect = { onSelectMonth(it) },
                        onDeleteMonth = onDeleteMonth,
                        currency = currency
                    )
                }
            }
        }

        // 2. Selected Month Savings & Spend Summary Card
        item {
            val salaryPercent = if (monthlySalary > 0) {
                ((selectedTotalSpend / monthlySalary) * 100).toInt()
            } else 0

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selected_month_summary_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Header: Month eyebrow + Month-over-Month delta (no redundant SAVED IN chip)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ExpenseEntity.formatMonthDisplay(selectedMonthKey).uppercase(Locale.US),
                            style = MaterialTheme.typography.labelMedium.copy(
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSlateMuted
                        )

                        if (momDeltaPercent != null) {
                            val isLess = momDeltaSpend < 0
                            val deltaFormatted = "$currency${numberFormatter.format(kotlin.math.abs(momDeltaSpend))}"
                            val pctText = String.format(Locale.US, "%.1f", kotlin.math.abs(momDeltaPercent))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isLess) SavioSavingsGreenBg else SavioSpendRoseBg
                            ) {
                                Text(
                                    text = if (isLess) "▼ $pctText% vs $prevMonthShortLabel (-$deltaFormatted)"
                                           else "▲ $pctText% vs $prevMonthShortLabel (+$deltaFormatted)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (isLess) SavioSavingsGreen else SavioSpendRose,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Top-aligned 2-column metric pair
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (selectedSavings >= 0) "Net Saved" else "Overspent",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = SavioSlateMuted
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (selectedSavings >= 0) {
                                    "+$currency${numberFormatter.format(selectedSavings)}"
                                } else {
                                    "-$currency${numberFormatter.format(-selectedSavings)}"
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (selectedSavings >= 0) SavioSavingsGreen else SavioSpendRed
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Total Spent",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = SavioSlateMuted
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "$currency${numberFormatter.format(selectedTotalSpend)}",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSpendRose
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Monthly salary $currency${numberFormatter.format(monthlySalary)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = "$salaryPercent% of salary spent",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (selectedTotalSpend > monthlySalary) SavioSpendRed else SavioEmerald
                        )
                    }
                }
            }
        }

        // 3 & 4. Daily Burn-Down Curve + Category-Wise Spends (2-column Row on >=768dp tablets, stacked on phones)
        item {
            val isTabletWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 768
            var sortBySpike by remember { mutableStateOf(false) }
            val hasPrevMonthData = prevMonthExpenses.isNotEmpty()

            val categoryCard: @Composable (Modifier) -> Unit = { cardModifier ->
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                    modifier = cardModifier
                        .border(1.dp, GlassCardBorder, RoundedCornerShape(24.dp))
                        .testTag("category_wise_spends_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Category-Wise Spends",
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                ),
                                color = SavioSlateDark
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (hasPrevMonthData && prevMonthShortLabel.isNotBlank()) {
                                    "${ExpenseEntity.formatMonthDisplay(selectedMonthKey)} vs $prevMonthShortLabel"
                                } else {
                                    ExpenseEntity.formatMonthDisplay(selectedMonthKey)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = SavioSlateMuted
                            )
                        }

                        if (hasPrevMonthData) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = GlassSurfaceTranslucent,
                                border = BorderStroke(1.dp, GlassCardBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { sortBySpike = !sortBySpike }
                                    .testTag("category_spends_sort_toggle")
                            ) {
                                Text(
                                    text = if (sortBySpike) "Sort: Spike" else "Sort: Spend",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = SavioSlateBody,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    CategoryWiseBarGraph(
                        monthKey = selectedMonthKey,
                        expenses = selectedMonthExpenses,
                        currency = currency,
                        prevMonthExpenses = prevMonthExpenses,
                        prevMonthShortLabel = prevMonthShortLabel,
                        sortBySpike = sortBySpike,
                        isBlacklistedMerchant = isBlacklistedMerchant
                    )
                }
            }
            }

            if (isTabletWidth && burnDownData != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    DailyBurnDownChart(
                        burnDownData = burnDownData,
                        currency = currency,
                        modifier = Modifier.weight(1f)
                    )
                    categoryCard(Modifier.weight(1f))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (burnDownData != null) {
                        DailyBurnDownChart(
                            burnDownData = burnDownData,
                            currency = currency
                        )
                    }
                    categoryCard(Modifier.fillMaxWidth())
                }
            }
        }

        // 5. Multi-Account & Instrument Liquidity Intelligence
        if (instruments.isNotEmpty()) {
            item {
                InstrumentLiquidityCard(
                    instruments = instruments,
                    selectedAccount = selectedAccount,
                    onSelectAccount = onSelectAccount,
                    currency = currency,
                    onEditInstrument = onEditInstrument,
                    registeredInstrumentNames = registeredInstrumentNames
                )
            }
        }

        // 4. Transactions List Header with Filter Chips (Replaces Open Live Dashboard link)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = "Transactions in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)} (${displayedExpenses.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = SavioSlateDark
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Filters below header: All, Spends, Transfers, Credit Cards, Self
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpenseFilter.entries.forEach { filter ->
                        val isSelected = analyticsFilter == filter
                        val filterColor = when (filter) {
                            ExpenseFilter.ALL -> SavioEmerald
                            ExpenseFilter.SPENDS -> SavioSpendRose
                            ExpenseFilter.TRANSFERS -> SavioTransferIndigo
                            ExpenseFilter.CREDIT_CARDS -> com.example.ui.theme.SavioCreditViolet
                            ExpenseFilter.SELF -> SavioEmerald
                        }

                        FilterChip(
                            selected = isSelected,
                            onClick = { analyticsFilter = filter },
                            label = {
                                Text(
                                    text = filter.label,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            shape = com.example.ui.theme.SavioPillShape,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = GlassCardBg,
                                labelColor = SavioSlateBody,
                                selectedContainerColor = if (filter == ExpenseFilter.ALL) SavioEmerald else filterColor.copy(alpha = 0.12f),
                                selectedLabelColor = if (filter == ExpenseFilter.ALL) com.example.ui.theme.SavioOnAccent else filterColor
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = GlassCardBorder,
                                selectedBorderColor = if (filter == ExpenseFilter.ALL) SavioEmerald else filterColor.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag("analytics_filter_${filter.name}")
                        )
                    }
                }
            }
        }

        if (displayedExpenses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "No expenditures found for ${analyticsFilter.label} in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SavioSlateMuted,
                            textAlign = TextAlign.Center
                        )
                        if (analyticsFilter != ExpenseFilter.ALL) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = { analyticsFilter = ExpenseFilter.ALL },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset filter", fontWeight = FontWeight.Bold, color = com.example.ui.theme.SavioAccentText)
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = groupedDisplayedExpenses,
                key = { "analytics_group_${it.dateKey}" }
            ) { group ->
                LedgerDateSheet(
                    group = group,
                    currency = currency
                ) { expense ->
                    val isUnregisteredInstrument = remember(expense.id, expense.accountInfo, instrumentRules) {
                        com.example.util.InstrumentResolver.isUnidentified(expense, instrumentRules)
                    }
                    TransactionItemCard(
                        expense = expense,
                        currency = currency,
                        isBlacklisted = isBlacklistedMerchant?.invoke(expense.merchantOrRecipient) ?: false,
                        isInstrumentUnregistered = isUnregisteredInstrument,
                        actions = cardActions,
                        inGroupedSheet = true
                    )
                }
            }
        }
    }
}

/**
 * 12-Month Diverging Cash-Flow Ledger Chart:
 * Plots monthly outcome (Salary - Spend) around a crisp ₹0 break-even baseline:
 * surplus savings rise upward in Banknote Forest / Verdigris Sage, while overspent
 * months drop below the axis in crimson.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwelveMonthStackedBarGraph(
    months: List<MonthAnalytics>,
    selectedMonthKey: String,
    onSelectMonth: (String) -> Unit,
    currency: String,
    onBarSelect: (String) -> Unit = {},
    onDeleteMonth: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var monthPendingDeletion by remember { mutableStateOf<MonthAnalytics?>(null) }

    val numberFormat = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 0
        }
    }

    fun formatCompactAxis(value: Double, prefix: String): String {
        val absVal = kotlin.math.abs(value)
        return when {
            absVal >= 100000.0 -> "${prefix}${currency}${String.format(Locale.US, "%.1fL", absVal / 100000.0)}"
            absVal >= 1000.0 -> "${prefix}${currency}${kotlin.math.round(absVal / 1000.0).toInt()}k"
            absVal > 0.0 -> "${prefix}${currency}${absVal.toInt()}"
            else -> "${currency}0"
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (months.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Insights,
                        contentDescription = null,
                        tint = SavioSlateMuted,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No spend data for this year",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = SavioSlateMuted
                    )
                }
            }
        } else {
            val diffs = remember(months) { months.map { it.salary - it.totalSpent } }
            val hasPos = remember(diffs) { diffs.any { it > 0.0 } }
            val hasNeg = remember(diffs) { diffs.any { it < 0.0 } }
            val maxPos = remember(diffs) {
                (diffs.filter { it > 0.0 }.maxOrNull() ?: 0.0).coerceAtLeast(if (hasPos) 1000.0 else 0.0)
            }
            val maxNeg = remember(diffs) {
                (diffs.filter { it < 0.0 }.maxOfOrNull { kotlin.math.abs(it) } ?: 0.0).coerceAtLeast(if (hasNeg) 1000.0 else 0.0)
            }

            // Adaptive ₹0 break-even position so surplus-only, mixed, and deficit-only years all scale cleanly
            val zeroRatio = remember(hasPos, hasNeg, maxPos, maxNeg) {
                when {
                    hasPos && hasNeg -> (maxPos / (maxPos + maxNeg)).toFloat().coerceIn(0.26f, 0.78f)
                    hasPos -> 0.88f
                    else -> 0.14f
                }
            }

            val plotHeightDp = 156.dp
            val zeroOffsetDp = plotHeightDp * zeroRatio
            val posZoneDp = zeroOffsetDp
            val negZoneDp = plotHeightDp - zeroOffsetDp
            val useCompactColumns = months.size > 6

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Left Y-Axis ticks aligned with the diverging plot
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(plotHeightDp)
                        .padding(end = 6.dp)
                ) {
                    if (hasPos) {
                        Text(
                            text = formatCompactAxis(maxPos, "+"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSavingsGreen,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }

                    Text(
                        text = "${currency}0",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateDark,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(y = (zeroOffsetDp - 7.dp).coerceIn(0.dp, plotHeightDp - 14.dp))
                    )

                    if (hasNeg) {
                        Text(
                            text = formatCompactAxis(maxNeg, "-"),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSpendRose,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }

                // Diverging plot + Month labels
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(plotHeightDp)
                    ) {
                        // Subtle top & bottom boundary guides
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GlassCardBorderSubtle,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = GlassCardBorderSubtle,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        // Crisp ₹0 break-even baseline
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = zeroOffsetDp)
                                .height(1.5.dp)
                                .background(SavioSlateDark.copy(alpha = 0.30f))
                        )

                        // Diverging Bars Row
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = if (useCompactColumns) {
                                Arrangement.spacedBy(4.dp)
                            } else {
                                Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                            }
                        ) {
                            months.forEachIndexed { index, monthData ->
                                val diff = diffs[index]
                                val isPositive = diff >= 0.0
                                val isSelected = monthData.monthKey == selectedMonthKey
                                val rawFraction = if (isPositive && maxPos > 0.0) {
                                    (diff / maxPos).toFloat().coerceIn(0.05f, 1f)
                                } else if (!isPositive && maxNeg > 0.0) {
                                    (kotlin.math.abs(diff) / maxNeg).toFloat().coerceIn(0.08f, 1f)
                                } else {
                                    0.05f
                                }
                                val isReducedMotion = com.example.ui.theme.rememberIsReducedMotion()
                                val animatedFraction by animateFloatAsState(
                                    targetValue = rawFraction,
                                    animationSpec = if (isReducedMotion) {
                                        androidx.compose.animation.core.snap()
                                    } else {
                                        tween(durationMillis = 380, easing = FastOutSlowInEasing)
                                    },
                                    label = "div_bar_${monthData.monthKey}"
                                )

                                val barColor = if (isPositive) {
                                    if (isSelected) SavioForestBg else SavioChartPalette[1]
                                } else {
                                    if (isSelected) SavioSpendRose else SavioSpendRose.copy(alpha = 0.68f)
                                }
                                val barShape = if (isPositive) {
                                    RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 1.dp, bottomEnd = 1.dp)
                                } else {
                                    RoundedCornerShape(topStart = 1.dp, topEnd = 1.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
                                }
                                val barHeightDp = if (isPositive) {
                                    (posZoneDp - 4.dp).coerceAtLeast(8.dp) * animatedFraction
                                } else {
                                    (negZoneDp - 4.dp).coerceAtLeast(8.dp) * animatedFraction
                                }
                                val barTopOffset = if (isPositive) {
                                    (zeroOffsetDp - barHeightDp).coerceAtLeast(0.dp)
                                } else {
                                    zeroOffsetDp + 1.5.dp
                                }

                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (useCompactColumns) Modifier.weight(1f)
                                            else Modifier.width(48.dp)
                                        )
                                        .fillMaxHeight()
                                        .combinedClickable(
                                            onClick = {
                                                onSelectMonth(monthData.monthKey)
                                                onBarSelect(monthData.monthKey)
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                monthPendingDeletion = monthData
                                            }
                                        )
                                        .testTag("bar_${monthData.monthKey}"),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .offset(y = barTopOffset)
                                            .width(if (useCompactColumns) 18.dp else 26.dp)
                                            .height(barHeightDp.coerceAtLeast(4.dp))
                                            .clip(barShape)
                                            .background(barColor)
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(1.5.dp, SavioSlateDark, barShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Month Labels aligned directly under each bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = if (useCompactColumns) {
                            Arrangement.spacedBy(4.dp)
                        } else {
                            Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                        }
                    ) {
                        months.forEach { monthData ->
                            val isSelected = monthData.monthKey == selectedMonthKey
                            val label = if (months.size > 8) monthData.shortLabel.take(1) else monthData.shortLabel
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontSize = if (months.size > 8) 10.sp else 11.sp
                                ),
                                color = if (isSelected) SavioEmerald else SavioSlateMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .then(
                                        if (useCompactColumns) Modifier.weight(1f)
                                        else Modifier.width(36.dp)
                                    )
                                    .clickable {
                                        onSelectMonth(monthData.monthKey)
                                        onBarSelect(monthData.monthKey)
                                    }
                            )
                        }
                    }
                }
            }

            // Compact YTD Cash-Flow Footer (no duplicate monthly summary card)
            val surplusCount = remember(diffs) { diffs.count { it >= 0.0 } }
            val ytdNet = remember(diffs) { diffs.sum() }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$surplusCount/${months.size} surplus months",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SavioSlateMuted
                )
                Text(
                    text = if (ytdNet >= 0.0) {
                        "YTD net +${currency}${numberFormat.format(ytdNet)}"
                    } else {
                        "YTD net -${currency}${numberFormat.format(-ytdNet)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (ytdNet >= 0.0) SavioSavingsGreen else SavioSpendRose
                )
            }
        }

        if (monthPendingDeletion != null) {
            val targetMonth = monthPendingDeletion!!
            AlertDialog(
                onDismissRequest = { monthPendingDeletion = null },
                icon = {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = SavioSpendRose,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = {
                    Text(
                        text = "Delete Data for ${targetMonth.monthLabel}?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Are you sure you want to permanently delete all recorded expenses and transaction data for ${targetMonth.monthLabel}?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SavioSlateBody
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = SavioSpendRoseBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Total Spend: $currency${numberFormat.format(targetMonth.totalSpent)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = SavioSpendRose
                                )
                                Text(
                                    text = "This action cannot be undone.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SavioSpendRose
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val keyToDelete = targetMonth.monthKey
                            monthPendingDeletion = null
                            onDeleteMonth?.invoke(keyToDelete)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SavioSpendRose)
                    ) {
                        Text("Delete Month", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { monthPendingDeletion = null }) {
                        Text("Cancel", color = SavioSlateDark)
                    }
                },
                containerColor = GlassCardBg,
                shape = RoundedCornerShape(20.dp)
            )
        }
    }
}

data class CategorySpendBarItem(
    val category: String,
    val amount: Double,
    val count: Int
)

@Composable
fun CategoryWiseBarGraph(
    monthKey: String,
    expenses: List<ExpenseEntity>,
    currency: String,
    modifier: Modifier = Modifier,
    prevMonthExpenses: List<ExpenseEntity> = emptyList(),
    prevMonthShortLabel: String = "",
    sortBySpike: Boolean = false,
    isBlacklistedMerchant: ((String) -> Boolean)? = null
) {
    val numberFormatter = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }
    }

    val prevCategoryTotals = remember(prevMonthExpenses, isBlacklistedMerchant) {
        val nonExcluded = prevMonthExpenses.filter {
            !it.isExcluded &&
            (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
            it.type != ExpenseType.SELF &&
            !it.category.equals("Self", ignoreCase = true) &&
            it.type != ExpenseType.CREDIT_CARD &&
            !it.category.equals("Credit Card Bill", ignoreCase = true)
        }
        nonExcluded.groupBy { it.category.ifBlank { "General Spend" } }
            .mapValues { (_, list) -> list.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0) }
    }

    val baseCategories = remember(expenses, isBlacklistedMerchant) {
        val nonExcluded = expenses.filter {
            !it.isExcluded &&
            (isBlacklistedMerchant == null || !isBlacklistedMerchant(it.merchantOrRecipient)) &&
            it.type != ExpenseType.SELF &&
            !it.category.equals("Self", ignoreCase = true) &&
            it.type != ExpenseType.CREDIT_CARD &&
            !it.category.equals("Credit Card Bill", ignoreCase = true)
        }
        nonExcluded.groupBy { it.category.ifBlank { "General Spend" } }
            .map { (cat, list) ->
                CategorySpendBarItem(
                    category = cat,
                    amount = list.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0),
                    count = list.size
                )
            }
            .filter { it.amount > 0.0 }
            .sortedByDescending { it.amount }
    }

    // Assign stable palette colors by spend rank so sorting by Spike preserves each category's color
    val colorByCategory = remember(baseCategories) {
        baseCategories.mapIndexed { index, item ->
            item.category to SavioChartPalette[index % SavioChartPalette.size]
        }.toMap()
    }

    val categoryList = remember(baseCategories, prevCategoryTotals, sortBySpike) {
        if (sortBySpike) {
            baseCategories.sortedByDescending { it.amount - (prevCategoryTotals[it.category] ?: 0.0) }
        } else {
            baseCategories
        }
    }

    val totalMonthSpend = remember(baseCategories) {
        baseCategories.sumOf { it.amount }
    }

    val maxCategoryAmount = remember(baseCategories) {
        baseCategories.maxOfOrNull { it.amount } ?: 1.0
    }

    val currentMonthShort = remember(monthKey) {
        val parts = monthKey.split("-")
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        val names = arrayOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
        names[monthIdx]
    }
    val hasPrevMonth = prevMonthExpenses.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth()) {
        if (categoryList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No category spends recorded for ${ExpenseEntity.formatMonthDisplay(monthKey)}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SavioSlateMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // Compact 3-Column Financial Statement Header (Category | Month | vs Prev or Share)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = currentMonthShort,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(78.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hasPrevMonth && prevMonthShortLabel.isNotBlank()) {
                        "VS ${prevMonthShortLabel.uppercase(Locale.US)}"
                    } else if (hasPrevMonth) {
                        "DELTA"
                    } else {
                        "SHARE"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(78.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = GlassCardBorder)

            categoryList.forEachIndexed { index, item ->
                val fraction = if (maxCategoryAmount > 0.0) {
                    (item.amount / maxCategoryAmount).toFloat().coerceIn(0.05f, 1.0f)
                } else 0.05f
                val pct = if (totalMonthSpend > 0.0) {
                    ((item.amount / totalMonthSpend) * 100).toInt()
                } else 0
                val swatchColor = colorByCategory[item.category] ?: SavioEmerald

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Col 1: Swatch + Category + Txn count
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(swatchColor)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.count} ${if (item.count == 1) "txn" else "txns"}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = SavioSlateMuted
                                )
                            }
                        }

                        // Col 2: Current Month Amount + %
                        Column(
                            modifier = Modifier.width(78.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "$currency${numberFormatter.format(item.amount)}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateDark,
                                maxLines = 1
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateMuted
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Col 3: MoM Delta Pill (or Share pill if no prev month)
                        Box(
                            modifier = Modifier.width(78.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (hasPrevMonth) {
                                val prevCatSpend = prevCategoryTotals[item.category] ?: 0.0
                                val (pillText, pillBg, pillFg) = when {
                                    prevCatSpend <= 0.0 -> Triple("New", SavioTransferIndigoBg, SavioTransferIndigo)
                                    kotlin.math.abs(item.amount - prevCatSpend) < 1.0 -> Triple("Same", GlassBackgroundMesh, SavioSlateMuted)
                                    item.amount < prevCatSpend -> Triple(
                                        "▼ -$currency${numberFormatter.format(prevCatSpend - item.amount)}",
                                        SavioSavingsGreenBg,
                                        SavioSavingsGreen
                                    )
                                    else -> Triple(
                                        "▲ +$currency${numberFormatter.format(item.amount - prevCatSpend)}",
                                        SavioSpendRoseBg,
                                        SavioSpendRose
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = pillBg
                                ) {
                                    Text(
                                        text = pillText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = pillFg,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "$pct% share",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = swatchColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Subtle 2dp inline proportion strip anchored along the row hairline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    ) {
                        if (index < categoryList.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = GlassCardBorderSubtle,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(swatchColor.copy(alpha = 0.55f))
                        )
                    }
                }
            }
        }
    }
}

