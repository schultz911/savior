package com.example.ui.components

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.example.data.ExpenseType
import com.example.ui.ExpenseFilter
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioChartPalette
import com.example.ui.theme.SavioTransferIndigo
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.models.MonthAnalytics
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
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.InstrumentSpendSummary
import com.example.data.InstrumentRuleEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun CalendarAnalyticsTab(
    currency: String,
    selectionMode: State<Boolean>? = null,
    selectionIds: androidx.compose.runtime.snapshots.SnapshotStateMap<Long, Unit>? = null,
    onDisplayedExpensesChanged: (Set<Long>) -> Unit = {},
    onToggleSelection: (Long) -> Unit = {},
    onEnterSelection: (Long?) -> Unit = {},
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
    onSetSalary: (() -> Unit)? = null,
    onAddTransaction: (() -> Unit)? = null,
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
    androidx.compose.runtime.LaunchedEffect(selectedMonthKey) {
        val targetYear = selectedMonthKey.split("-").firstOrNull()?.toIntOrNull()
        if (targetYear != null && targetYear != selectedYear) {
            selectedYear = targetYear
        }
    }

    val selectedMonthExpenses = remember(selectedMonthKey, allExpenses, currentMonthExpenses) {
        if (allExpenses.isNotEmpty()) {
            allExpenses.filter { it.monthKey == selectedMonthKey }
        } else {
            currentMonthExpenses
        }
    }

    val monthsForYear = remember(selectedYear, allExpenses, currentMonthExpenses, monthlySalary, last12Months, isBlacklistedMerchant, currency) {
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
                    com.example.engine.SpendLedger.summarizeNetSpend(expensesForM.filter { it.hasDisplayAmount(currency) }) {
                        isBlacklistedMerchant?.invoke(it) == true
                    }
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

    val selectedTotalSpend = remember(selectedMonthExpenses, currentSelectedAnalytics, isBlacklistedMerchant, currency) {
        currentSelectedAnalytics?.totalSpent
            ?: com.example.engine.SpendLedger.summarizeNetSpend(selectedMonthExpenses.filter { it.hasDisplayAmount(currency) }) {
                isBlacklistedMerchant?.invoke(it) == true
            }
    }
    val hasSalary = monthlySalary > 0.0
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
                val prevKey = "%04d-%02d".format(Locale.US, year, month)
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

    val prevTotalSpend = remember(prevMonthExpenses, last12Months, prevMonthKey, isBlacklistedMerchant, currency) {
        if (prevMonthExpenses.isNotEmpty()) {
            com.example.engine.SpendLedger.summarizeNetSpend(prevMonthExpenses.filter { it.hasDisplayAmount(currency) }) {
                isBlacklistedMerchant?.invoke(it) == true
            }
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

    val displayedExpenses = remember(selectedMonthExpenses, analyticsFilter, selectedAccount, instrumentRules, crossLinkMap, isBlacklistedMerchant) {
        selectedMonthExpenses.filter { item ->
            if (isBlacklistedMerchant?.invoke(item.merchantOrRecipient) == true) return@filter false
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
            if (!matchesFilter) return@filter false
            if (selectedAccount == null) return@filter true
            com.example.util.InstrumentResolver.matchesInstrument(
                item,
                selectedAccount,
                crossLinkMap,
                instrumentRules
            )
        }
    }

    androidx.compose.runtime.LaunchedEffect(displayedExpenses) {
        onDisplayedExpensesChanged(displayedExpenses.mapTo(mutableSetOf()) { it.id })
    }

    val flatDisplayedEntries = remember(displayedExpenses, isBlacklistedMerchant) {
        flattenLedgerGroups(
            groupExpensesByDate(displayedExpenses) { merchant ->
                isBlacklistedMerchant?.invoke(merchant) ?: false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics_tab"),
        verticalArrangement = Arrangement.Top,
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // 1. Top Card: 12-Month Diverging Cash-Flow Ledger
        item(key = "analytics_12m_ledger", contentType = "analytics_card") {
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
                                text = if (hasSalary) "Monthly saved vs overspent" else "Monthly net spend",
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
                                                    color = if (isSel) com.example.ui.theme.SavioAccentText else SavioSlateDark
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

                    // Savings and deficit legend applies only with a salary.
                    if (hasSalary) Row(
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
                        currency = currency,
                        spendOnly = !hasSalary
                    )
                }
            }
        }

        // 2. Selected Month Savings & Spend Summary Card
        item(key = "analytics_month_summary", contentType = "analytics_card") {
            val salaryPercent = if (monthlySalary > 0) {
                ((selectedTotalSpend / monthlySalary) * 100).toInt()
            } else 0

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .testTag("selected_month_summary_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    val pendingCount = selectedMonthExpenses.count {
                        !it.hasDisplayAmount(currency) && isBlacklistedMerchant?.invoke(it.merchantOrRecipient) != true
                    }
                    if (pendingCount > 0) {
                        Text("Subtotal · $pendingCount pending conversion", style = MaterialTheme.typography.bodySmall)
                    }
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
                            if (hasSalary) {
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
                                        textDirection = TextDirection.Ltr,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = if (selectedSavings >= 0) SavioSavingsGreen else SavioSpendRed
                                )
                            } else if (onSetSalary != null) {
                                TextButton(onClick = onSetSalary) {
                                    Text("Set monthly salary", color = com.example.ui.theme.SavioAccentText)
                                }
                            }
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
                    if (hasSalary) {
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
                                color = if (selectedTotalSpend > monthlySalary) SavioSpendRed else com.example.ui.theme.SavioAccentText
                            )
                        }
                    }
                }
            }
        }

        // 3 & 4. Daily Burn-Down Curve + Category-Wise Spends (2-column Row on >=768dp tablets, stacked on phones)
        item(key = "analytics_burndown_and_category", contentType = "analytics_card") {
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
                        expenses = selectedMonthExpenses.filter { it.hasDisplayAmount(currency) },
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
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
            item(key = "analytics_instruments", contentType = "analytics_card") {
                InstrumentLiquidityCard(
                    instruments = instruments,
                    selectedAccount = selectedAccount,
                    onSelectAccount = onSelectAccount,
                    currency = currency,
                    onEditInstrument = onEditInstrument,
                    registeredInstrumentNames = registeredInstrumentNames,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }

        // 4. Transactions List Header with Filter Chips (Replaces Open Live Dashboard link)
        item(key = "analytics_tx_header", contentType = "list_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Transactions in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)} (${displayedExpenses.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    if (displayedExpenses.isNotEmpty() && selectionMode?.value == false) {
                        androidx.compose.material3.TextButton(onClick = { onEnterSelection(null) }) {
                            Text("Select", color = com.example.ui.theme.SavioAccentText)
                        }
                    }
                }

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
                            ExpenseFilter.SELF -> com.example.ui.theme.SavioAccentText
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
                        val isFiltered = analyticsFilter != ExpenseFilter.ALL || selectedAccount != null
                        val month = ExpenseEntity.formatMonthDisplay(selectedMonthKey)
                        Text(
                            text = if (isFiltered) "No matching transactions in $month"
                            else "No transactions in $month",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SavioSlateMuted,
                            textAlign = TextAlign.Center
                        )
                        if (isFiltered) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    analyticsFilter = ExpenseFilter.ALL
                                    onSelectAccount(null)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset Filters", fontWeight = FontWeight.Bold, color = com.example.ui.theme.SavioAccentText)
                            }
                        } else if (onAddTransaction != null) {
                            androidx.compose.material3.Button(onClick = onAddTransaction) {
                                Text("Add Transaction")
                            }
                        }
                    }
                }
            }
        } else {
            items(
                items = flatDisplayedEntries,
                key = { "analytics_${it.stableKey}" },
                contentType = { if (it is LedgerFlatEntry.Header) "date_header" else "expense_row" }
            ) { entry ->
                when (entry) {
                    is LedgerFlatEntry.Header -> {
                        LedgerDateHeader(
                            label = entry.label,
                            netSpend = entry.netSpend,
                            currency = currency
                        )
                    }
                    is LedgerFlatEntry.RowItem -> {
                        val expense = entry.expense
                        val isUnregisteredInstrument = remember(expense.id, expense.accountInfo, instrumentRules) {
                            com.example.util.InstrumentResolver.isUnidentified(expense, instrumentRules)
                        }
                        val isRowBlacklisted = remember(expense.merchantOrRecipient, isBlacklistedMerchant) {
                            isBlacklistedMerchant?.invoke(expense.merchantOrRecipient) ?: false
                        }
                        SelectableLedgerRow(selectionMode, selectionIds, expense.id) { selecting, selected ->
                            LedgerGroupedRow(
                                isFirstInGroup = entry.isFirstInGroup,
                                isLastInGroup = entry.isLastInGroup,
                                isSelected = selected
                            ) {
                                TransactionItemCard(
                                    expense = expense,
                                    currency = currency,
                                    isBlacklisted = isRowBlacklisted,
                                    isSelectionMode = selecting,
                                    isSelected = selected,
                                    onToggleSelect = { onToggleSelection(expense.id) },
                                    onEnterSelectionMode = if (selectionMode == null) null else { { onEnterSelection(expense.id) } },
                                    isInstrumentUnregistered = isUnregisteredInstrument,
                                    actions = cardActions,
                                    inGroupedSheet = true
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
