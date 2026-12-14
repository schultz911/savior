package com.example.ui.components

import com.example.engine.SpendLedger.ConversionCoverage
import com.example.ui.theme.GlassBackgroundMesh
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import com.example.ai.OpenRouterCategorizer
import com.example.ui.AmountRange
import com.example.ui.ExpenseFilter
import com.example.ui.filterExpensesList
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioChartPalette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.models.MonthAnalytics
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarAnalyticsTab(
    currency: String,
    selectionMode: State<Boolean>? = null,
    selectionIds: androidx.compose.runtime.snapshots.SnapshotStateMap<Long, Unit>? = null,
    onDisplayedExpensesChanged: (Set<Long>) -> Unit = {},
    onToggleSelection: (Long) -> Unit = {},
    onEnterSelection: (Long?) -> Unit = {},
    onExitSelection: () -> Unit = {},
    monthlySalary: Double,
    selectedMonthKey: String,
    currentMonthExpenses: List<ExpenseEntity>,
    allExpenses: List<ExpenseEntity> = emptyList(),
    burnDownData: DailyBurnDownData? = null,
    instruments: List<InstrumentSpendSummary> = emptyList(),
    instrumentRules: List<InstrumentRuleEntity> = emptyList(),
    selectedAccount: String? = null,
    onSelectAccount: (String?) -> Unit = {},
    onEditInstrument: ((String) -> Unit)? = null,
    onSelectMonth: (String) -> Unit,
    onSetSalary: (() -> Unit)? = null,
    onAddTransaction: (() -> Unit)? = null,
    onDeleteMonth: ((String) -> Unit)? = null,
    cardActions: TransactionCardActions = TransactionCardActions(),
    isBlacklistedMerchant: ((String) -> Boolean)? = null,
    modifier: Modifier = Modifier,
    transactionRows: List<ExpenseEntity>? = null,
    trackingNotice: String? = null,
    canScanInbox: Boolean = false,
    dayMillis: Long = System.currentTimeMillis(),
    bottomContentPadding: Dp = 96.dp
) {
    var analyticsFilter by remember { mutableStateOf(ExpenseFilter.ALL) }
    var analyticsQuery by remember(selectedMonthKey) { mutableStateOf("") }
    var isAnalyticsSearchExpanded by remember(selectedMonthKey) { mutableStateOf(false) }
    var analyticsCategoryFilter by remember(selectedMonthKey) { mutableStateOf<String?>(null) }
    var analyticsAmountRange by remember(selectedMonthKey) { mutableStateOf(AmountRange.ALL) }
    var analyticsOnlyRecurring by remember(selectedMonthKey) { mutableStateOf(false) }

    val currentKey = ExpenseEntity.formatMonthKey(dayMillis)
    val currentYear = currentKey.substringBefore('-').toInt()

    val visibleExpenses = remember(allExpenses, isBlacklistedMerchant) {
        allExpenses.filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true }
    }
    val visibleByMonth = remember(visibleExpenses) { visibleExpenses.groupBy { it.monthKey } }
    val availableYears = remember(visibleByMonth, currentYear) {
        val yearsFromData = visibleByMonth.keys.mapNotNull { it.substringBefore("-").toIntOrNull() }
        (yearsFromData.filter { it <= currentYear } + listOf(currentYear - 1, currentYear)).distinct().sorted()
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

    val conversionByMonth = remember(allExpenses, selectedMonthExpenses, selectedMonthKey, currency, isBlacklistedMerchant) {
        (allExpenses.groupBy { it.monthKey } + (selectedMonthKey to selectedMonthExpenses)).mapValues { (_, rows) ->
            com.example.engine.SpendLedger.conversionCoverage(rows, currency) { isBlacklistedMerchant?.invoke(it) == true }
        }
    }
    val currentCoverage = conversionByMonth[selectedMonthKey] ?: ConversionCoverage.COMPLETE

    val monthsForYear = remember(selectedYear, selectedMonthKey, visibleByMonth, allExpenses.isEmpty(), currentMonthExpenses, monthlySalary, isBlacklistedMerchant, currency) {
        val sdfShort = SimpleDateFormat("MMM", Locale.getDefault())
        val sdfFull = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        val cal = Calendar.getInstance()
        (1..12).mapNotNull { monthNum ->
            cal.set(selectedYear, monthNum - 1, 1)
            val monthKey = String.format(Locale.US, "%04d-%02d", selectedYear, monthNum)
            val fullLabel = sdfFull.format(cal.time)
            val shortLabel = sdfShort.format(cal.time)

            val expensesForM = visibleByMonth[monthKey] ?: if (allExpenses.isEmpty() && monthKey == selectedMonthKey) {
                currentMonthExpenses.filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true }
            } else emptyList()

            if (expensesForM.isEmpty()) {
                null
            } else {
                val totalSpent = com.example.engine.SpendLedger.summarizeNetSpend(
                    expensesForM.filter { it.hasDisplayAmount(currency) }
                )
                val savedAmount = com.example.util.Formatters.currencyDifference(monthlySalary, totalSpent)
                val isOverspent = savedAmount < 0.0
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
    val futureMonth = selectedMonthKey > currentKey
    val emptyCurrent = selectedMonthKey == currentKey && currentSelectedAnalytics == null
    val missingHistory = selectedMonthKey < currentKey && currentSelectedAnalytics == null
    val hasSalary = monthlySalary > 0.0
    val selectedSavings = com.example.util.Formatters.currencyDifference(monthlySalary, selectedTotalSpend)

    // Month-over-Month (MoM) Delta Calculations
    val (prevMonthKey, prevMonthShortLabel, prevMonthFullLabel) = remember(selectedMonthKey) {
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
                val shortLabel = ExpenseEntity.shortMonthName(month)
                val fullLabel = ExpenseEntity.fullMonthName(month)
                Triple(prevKey, shortLabel, fullLabel)
            } else Triple(null, "last month", "last month")
        } catch (e: Exception) { Triple(null, "last month", "last month") }
    }

    val prevMonthExpenses = if (trackingNotice == null) visibleByMonth[prevMonthKey].orEmpty() else emptyList()

    val previousCoverage = conversionByMonth[prevMonthKey]?.takeIf { trackingNotice == null } ?: ConversionCoverage.COMPLETE
    val comparisonUnavailable = currentCoverage == ConversionCoverage.UNAVAILABLE || previousCoverage == ConversionCoverage.UNAVAILABLE
    val comparisonProvisional = currentCoverage == ConversionCoverage.PARTIAL || previousCoverage == ConversionCoverage.PARTIAL

    val prevTotalSpend = remember(prevMonthExpenses, currency) {
        com.example.engine.SpendLedger.summarizeNetSpend(prevMonthExpenses.filter { it.hasDisplayAmount(currency) })
    }

    val momDeltaSpend = currencyPrecisionChange(selectedTotalSpend, prevTotalSpend)
    val momDeltaPercent = if (trackingNotice == null && prevTotalSpend > 0) {
        (momDeltaSpend / prevTotalSpend) * 100.0
    } else null

    val crossLinkMap = remember(allExpenses, selectedMonthExpenses) {
        val sourceList = if (allExpenses.isNotEmpty()) allExpenses else selectedMonthExpenses
        com.example.util.InstrumentResolver.buildCrossLinkMap(sourceList)
    }

    val walletMatches = remember(transactionRows, selectedMonthExpenses, isBlacklistedMerchant, crossLinkMap, instrumentRules) {
        (transactionRows ?: selectedMonthExpenses).filter {
            isBlacklistedMerchant?.invoke(it.merchantOrRecipient) != true
        }.groupingBy { com.example.util.InstrumentResolver.walletKey(it, crossLinkMap, instrumentRules) }.eachCountTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER))
    }

    val walletPending = remember(selectedMonthExpenses, currency, isBlacklistedMerchant, crossLinkMap, instrumentRules) {
        selectedMonthExpenses.filter {
            !it.hasDisplayAmount(currency) && !it.isExcluded && it.refundPurchaseId == null &&
                !it.isSelfTransfer && isBlacklistedMerchant?.invoke(it.merchantOrRecipient) != true
        }.groupingBy { com.example.util.InstrumentResolver.walletKey(it, crossLinkMap, instrumentRules) }.eachCountTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER))
    }

    val displayedExpenses = remember(
        transactionRows,
        selectedMonthExpenses,
        analyticsFilter,
        analyticsQuery,
        analyticsCategoryFilter,
        analyticsAmountRange,
        analyticsOnlyRecurring,
        selectedAccount,
        instrumentRules,
        crossLinkMap,
        isBlacklistedMerchant,
        currency
    ) {
        val base = (transactionRows ?: selectedMonthExpenses).filter { item ->
            if (isBlacklistedMerchant?.invoke(item.merchantOrRecipient) == true) return@filter false
            if (selectedAccount == null) return@filter true
            com.example.util.InstrumentResolver.matchesInstrument(
                item,
                selectedAccount,
                crossLinkMap,
                instrumentRules
            )
        }
        filterExpensesList(
            expenses = base,
            filter = analyticsFilter,
            query = analyticsQuery,
            categoryFilter = analyticsCategoryFilter,
            amountRange = analyticsAmountRange,
            onlyRecurring = analyticsOnlyRecurring,
            displayCurrency = currency
        )
    }

    androidx.compose.runtime.LaunchedEffect(displayedExpenses) {
        onDisplayedExpensesChanged(displayedExpenses.mapTo(mutableSetOf()) { it.id })
    }

    val flatDisplayedEntries = remember(displayedExpenses, selectedMonthExpenses, isBlacklistedMerchant, currency, dayMillis) {
        flattenLedgerGroups(
            groupExpensesByDate(displayedExpenses, currency) { merchant ->
                isBlacklistedMerchant?.invoke(merchant) ?: false
            }
        )
    }

    val analyticsListState = rememberLazyListState()
    val analyticsScope = rememberCoroutineScope()
    val hasInstrumentsSection = instruments.isNotEmpty() || walletPending.isNotEmpty() || selectedAccount != null
    val txHeaderIndex = remember(futureMonth, missingHistory, hasInstrumentsSection) {
        var idx = 0
        if (futureMonth) idx++
        idx++ // analytics_12m_ledger
        if (!futureMonth && !missingHistory) {
            idx++ // analytics_month_summary
            idx++ // analytics_burndown_and_category
        }
        if (hasInstrumentsSection) idx++ // analytics_instruments
        idx
    }
    val defaultFling = ScrollableDefaults.flingBehavior()
    val fastDownwardFlingThresholdPx = with(LocalDensity.current) { 420.dp.toPx() }
    val analyticsFlingBehavior = remember(analyticsListState, defaultFling, txHeaderIndex, fastDownwardFlingThresholdPx) {
        AnalyticsDetentFlingBehavior(
            listState = analyticsListState,
            defaultFling = defaultFling,
            txHeaderIndexProvider = { txHeaderIndex },
            fastDownwardThresholdPxPerSec = fastDownwardFlingThresholdPx,
            onScrollToTop = {
                analyticsScope.launch {
                    analyticsListState.animateScrollToItem(0, 0)
                }
            }
        )
    }

    LazyColumn(
        state = analyticsListState,
        flingBehavior = analyticsFlingBehavior,
        modifier = modifier
            .fillMaxWidth()
            .testTag("analytics_tab"),
        verticalArrangement = Arrangement.Top,
        contentPadding = PaddingValues(bottom = bottomContentPadding)
    ) {
        // 1. Top Card: 12-Month Diverging Cash-Flow Ledger
        if (futureMonth) item(key = "future_month_notice") {
            Text("Spending and savings tracking starts in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)}.",
                color = SavioSlateDark, modifier = Modifier.padding(18.dp))
        }
        item(key = "analytics_12m_ledger", contentType = "analytics_card") {
            var yearMenuExpanded by remember { mutableStateOf(false) }
            val activeMonthsByYear = remember(visibleByMonth) {
                visibleByMonth.keys.groupBy { it.substringBefore("-").toIntOrNull() }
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
                        AnalyticsHeading(
                            title = if (hasSalary) "Monthly savings and deficits" else "Monthly net spend",
                            hint = if (onDeleteMonth != null) "Hold a month to delete" else null,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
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
                                    val monthCount = activeMonthsByYear[yr].orEmpty().size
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
                                                    text = if (monthCount > 0) androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.month_count, monthCount, monthCount) else "No data",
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
                                            val yearMonthsWithData = activeMonthsByYear[yr].orEmpty()
                                            val keyToSelect = if (yearMonthsWithData.contains(candidateKey)) {
                                                candidateKey
                                            } else {
                                                yearMonthsWithData.maxOrNull() ?: candidateKey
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
                        spendOnly = !hasSalary,
                        currentYearSelected = selectedYear == currentYear,
                        hasUpcomingEntries = trackingNotice != null || futureMonth,
                        canScanInbox = canScanInbox,
                        conversionByMonth = conversionByMonth
                    )
                }
            }
        }

        // 2. Selected Month Savings & Spend Summary Card
        if (!futureMonth && !missingHistory) item(key = "analytics_month_summary", contentType = "analytics_card") {
            val salaryPercent = com.example.util.Formatters.usageLabel(selectedTotalSpend, monthlySalary)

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
                        Text(androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.pending_subtotal, pendingCount, pendingCount), style = MaterialTheme.typography.bodySmall)
                    }
                    if (currentCoverage == ConversionCoverage.PARTIAL || (!comparisonUnavailable && comparisonProvisional)) {
                        Text("Figures are provisional", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                    }
                    if (emptyCurrent) {
                        Text(trackingNotice ?: "No spending recorded yet. Comparisons use recorded transactions only.",
                            style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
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
                            color = SavioSlateMuted,
                            modifier = Modifier.weight(1f)
                        )

                        if (comparisonUnavailable && prevMonthExpenses.isNotEmpty()) {
                            Text("Comparison unavailable", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                        } else if (momDeltaPercent != null) {
                            MonthComparison(
                                momDeltaSpend, momDeltaPercent, prevMonthShortLabel, currency,
                                modifier = Modifier.weight(1.65f, fill = false)
                            )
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
                            if (trackingNotice != null && hasSalary) {
                                Text("Savings pending", color = SavioSlateMuted, style = MaterialTheme.typography.bodySmall)
                            } else if (hasSalary) {
                                Text(
                                    text = if (emptyCurrent) "Salary remaining" else if (currentCoverage == ConversionCoverage.UNAVAILABLE || selectedSavings >= 0) "Net Saved" else "Overspent",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = SavioSlateMuted
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                if (currentCoverage == ConversionCoverage.UNAVAILABLE) {
                                    Text("Unavailable", style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                                } else AdaptiveAmount(
                                    label = if (emptyCurrent) "Salary remaining" else if (selectedSavings >= 0) "Net saved" else "Overspent",
                                    amount = selectedSavings,
                                    currency = currency,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.5).sp
                                    ),
                                    ink = if (selectedSavings >= 0) SavioSavingsGreen else SavioSpendRed,
                                    chipBackground = GlassBackgroundMesh,
                                    showPositiveSign = true
                                )
                            } else if (onSetSalary != null) {
                                TextButton(onClick = onSetSalary) {
                                    Text("Set monthly salary", color = com.example.ui.theme.SavioAccentText)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            val spendLabel = when (currentCoverage) {
                                ConversionCoverage.COMPLETE -> "Total spent"
                                ConversionCoverage.PARTIAL -> "Converted spend"
                                ConversionCoverage.UNAVAILABLE -> "Spend unavailable"
                            }
                            Text(
                                text = spendLabel,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = SavioSlateMuted
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            if (currentCoverage != ConversionCoverage.UNAVAILABLE) AdaptiveAmount(
                                label = spendLabel,
                                amount = selectedTotalSpend,
                                currency = currency,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp
                                ),
                                ink = SavioSpendRose,
                                chipBackground = GlassBackgroundMesh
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
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                val salaryStyle = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp, fontFeatureSettings = "tnum"
                                )
                                Text("Monthly salary ", style = salaryStyle, color = SavioSlateMuted)
                                AdaptiveAmount(
                                    label = "Monthly salary", amount = monthlySalary, currency = currency,
                                    style = salaryStyle, ink = SavioSlateMuted,
                                    chipBackground = com.example.ui.theme.SavioEmeraldContainer
                                )
                            }
                            Text(
                                text = when {
                                    currentCoverage == ConversionCoverage.UNAVAILABLE -> "Share spent unavailable"
                                    else -> "$salaryPercent of salary spent"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    textDirection = TextDirection.Ltr,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (selectedSavings < 0.0) SavioSpendRed else com.example.ui.theme.SavioAccentText
                            )
                        }
                    }
                }
            }
        }

        // 3 & 4. Daily Burn-Down Curve + Category-Wise Spends (2-column Row on >=768dp tablets, stacked on phones)
        if (!futureMonth && !missingHistory) item(key = "analytics_burndown_and_category", contentType = "analytics_card") {
            val isTabletWidth = LocalWindowInfo.current.containerSize.width >= with(LocalDensity.current) { 768.dp.roundToPx() }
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
                                text = if (hasPrevMonthData && prevMonthFullLabel.isNotBlank()) {
                                    "${ExpenseEntity.formatMonthDisplay(selectedMonthKey)} vs $prevMonthFullLabel"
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
                        currentCoverage = currentCoverage,
                        previousCoverage = previousCoverage,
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
                        modifier = Modifier.weight(1f),
                        revealMonth = selectedMonthKey,
                        conversionCoverage = currentCoverage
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
                            currency = currency,
                            revealMonth = selectedMonthKey,
                            conversionCoverage = currentCoverage
                        )
                    }
                    categoryCard(Modifier.fillMaxWidth())
                }
            }
        }

        // 5. Multi-Account & Instrument Liquidity Intelligence
        if (instruments.isNotEmpty() || walletPending.isNotEmpty() || selectedAccount != null) {
            item(key = "analytics_instruments", contentType = "analytics_card") {
                InstrumentLiquidityCard(
                    pendingByInstrument = walletPending,
                    matchesByInstrument = walletMatches,
                    gross = remember(selectedMonthExpenses, isBlacklistedMerchant, currency) {
                        com.example.engine.SpendLedger.grossSpend(
                            selectedMonthExpenses.filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true },
                            currency
                        )
                    },
                    matchingCount = displayedExpenses.size,
                    includedCount = if (selectedAccount != null) {
                        remember(displayedExpenses, selectedMonthExpenses, currency) {
                            com.example.engine.SpendLedger.matchingSpendCount(displayedExpenses, selectedMonthExpenses, currency)
                        }
                    } else null,
                    filterMonth = ExpenseEntity.formatMonthDisplay(selectedMonthKey),
                    instruments = instruments,
                    selectedAccount = selectedAccount,
                    onSelectAccount = onSelectAccount,
                    currency = currency,
                    onEditInstrument = onEditInstrument,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }

        // 4. Unified Transactions Section (Heading + Select chip + Slim Search + Single-row Filter Chips)
        item(key = "analytics_tx_header", contentType = "list_header") {
            val monthDisplay = ExpenseEntity.formatMonthDisplay(selectedMonthKey)
            val analyticsAvailableCategories = remember(transactionRows, selectedMonthExpenses, isBlacklistedMerchant) {
                val rows = transactionRows ?: selectedMonthExpenses
                val custom = rows.asSequence()
                    .filterNot { isBlacklistedMerchant?.invoke(it.merchantOrRecipient) == true }
                    .map { it.category.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                    .toList()
                (OpenRouterCategorizer.KNOWN_CATEGORIES + custom).distinctBy { it.lowercase() }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Transactions in $monthDisplay (${displayedExpenses.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark,
                        modifier = Modifier.weight(1f)
                    )
                    val isSelecting = selectionMode?.value == true
                    if (displayedExpenses.isNotEmpty() || isSelecting) {
                        Spacer(modifier = Modifier.width(8.dp))
                        TransactionSelectChip(
                            isSelectionMode = isSelecting,
                            onEnterSelection = { onEnterSelection(null) },
                            onCancelSelection = onExitSelection,
                            tagPrefix = "analytics_"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                SearchFilterBar(
                    searchQuery = analyticsQuery,
                    onSearchQueryChange = { analyticsQuery = it },
                    isSearchExpanded = isAnalyticsSearchExpanded,
                    onToggleSearchExpanded = { isAnalyticsSearchExpanded = it },
                    selectedCategory = analyticsCategoryFilter,
                    onSelectCategory = { analyticsCategoryFilter = it },
                    availableCategories = analyticsAvailableCategories,
                    selectedAmountRange = analyticsAmountRange,
                    onSelectAmountRange = { analyticsAmountRange = it },
                    onlyRecurring = analyticsOnlyRecurring,
                    onToggleOnlyRecurring = { analyticsOnlyRecurring = it },
                    onClearAllFilters = {
                        analyticsQuery = ""
                        analyticsCategoryFilter = null
                        analyticsAmountRange = AmountRange.ALL
                        analyticsOnlyRecurring = false
                        isAnalyticsSearchExpanded = false
                    },
                    currency = currency,
                    bottomObstruction = bottomContentPadding,
                    showGlobalScope = false,
                    placeholderText = "Search $monthDisplay transactions…",
                    tagPrefix = "analytics_"
                )

                Spacer(modifier = Modifier.height(8.dp))

                TransactionTypeFilters(
                    analyticsFilter, { analyticsFilter = it }, tagPrefix = "analytics_"
                )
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
                        val isFiltered = analyticsFilter != ExpenseFilter.ALL ||
                            selectedAccount != null ||
                            analyticsQuery.isNotBlank() ||
                            analyticsCategoryFilter != null ||
                            analyticsAmountRange != AmountRange.ALL ||
                            analyticsOnlyRecurring
                        val month = ExpenseEntity.formatMonthDisplay(selectedMonthKey)
                        Text(
                            text = if (isFiltered) {
                                val filters = listOfNotNull(
                                    analyticsQuery.trim().takeIf { it.isNotEmpty() }?.let { "“$it”" },
                                    analyticsFilter.takeUnless { it == ExpenseFilter.ALL }?.label,
                                    analyticsCategoryFilter,
                                    analyticsAmountRange.takeUnless { it == AmountRange.ALL }?.label,
                                    "Recurring".takeIf { analyticsOnlyRecurring },
                                    selectedAccount?.let { key -> instruments.firstOrNull { it.selectionKey.equals(key, ignoreCase = true) }?.accountInfo ?: "Selected instrument" }
                                ).joinToString(" · ")
                                "No matches for $filters in $month"
                            }
                            else "No transactions in $month",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SavioSlateMuted,
                            textAlign = TextAlign.Center
                        )
                        if (isFiltered) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = {
                                    analyticsFilter = ExpenseFilter.ALL
                                    analyticsQuery = ""
                                    analyticsCategoryFilter = null
                                    analyticsAmountRange = AmountRange.ALL
                                    analyticsOnlyRecurring = false
                                    isAnalyticsSearchExpanded = false
                                    onSelectAccount(null)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset filters", fontWeight = FontWeight.Bold, color = com.example.ui.theme.SavioAccentText)
                            }
                        } else if (onAddTransaction != null) {
                            androidx.compose.material3.Button(onClick = onAddTransaction) {
                                Text(if (selectedMonthKey == currentKey) "Add transaction"
                                    else "Add to ${ExpenseEntity.formatMonthDisplay(currentKey)}")
                            }
                        }
                    }
                }
            }
        } else {
            ledgerEntries(
                flatDisplayedEntries, currency, instrumentRules, isBlacklistedMerchant,
                selectionMode, selectionIds, onToggleSelection, onEnterSelection, cardActions,
                keyPrefix = "analytics_"
            )
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun MonthComparison(
    momDeltaSpend: Double,
    momDeltaPercent: Double,
    prevMonthShortLabel: String,
    currency: String,
    modifier: Modifier = Modifier
) {
    val isLess = momDeltaSpend < 0
    val isSame = momDeltaSpend == 0.0
    val pctText = com.example.util.Formatters.changeMagnitude(momDeltaPercent)
    val ink = when {
        isSame -> SavioSlateMuted
        isLess -> SavioSavingsGreen
        else -> SavioSpendRose
    }
    val background = when {
        isSame -> GlassBackgroundMesh
        isLess -> SavioSavingsGreenBg
        else -> SavioSpendRoseBg
    }
    val comparisonStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 10.5.sp,
        textDirection = TextDirection.Ltr,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    )
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background,
        modifier = modifier
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isSame) "Same as $prevMonthShortLabel"
                    else "${if (isLess) "▼" else "▲"} $pctText% vs $prevMonthShortLabel",
                style = comparisonStyle,
                color = ink
            )
            if (!isSame) {
                AdaptiveAmount(
                    label = "Change from $prevMonthShortLabel",
                    amount = momDeltaSpend,
                    currency = currency,
                    style = comparisonStyle,
                    ink = ink,
                    chipBackground = background,
                    showPositiveSign = true
                )
            }
        }
    }
}

private class AnalyticsDetentFlingBehavior(
    private val listState: LazyListState,
    private val defaultFling: FlingBehavior,
    private val txHeaderIndexProvider: () -> Int,
    private val fastDownwardThresholdPxPerSec: Float,
    private val onScrollToTop: () -> Unit
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val txHeaderIndex = txHeaderIndexProvider()
        val startIndex = listState.firstVisibleItemIndex
        val startOffset = listState.firstVisibleItemScrollOffset

        // 1. Upward fling from above Transactions header:
        //    clamp so the fling stops with analytics_tx_header cleanly in view at the top.
        if (initialVelocity > 0f && startIndex < txHeaderIndex) {
            var hitTxBoundary = false
            val clampedScope = object : ScrollScope {
                override fun scrollBy(pixels: Float): Float {
                    if (pixels <= 0f) return 0f
                    val txInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == txHeaderIndex }
                    if (txInfo != null) {
                        val remaining = txInfo.offset.toFloat()
                        if (remaining <= 0f) {
                            hitTxBoundary = true
                            return 0f
                        }
                        if (pixels >= remaining) {
                            hitTxBoundary = true
                            return this@performFling.scrollBy(remaining)
                        }
                    } else if (listState.firstVisibleItemIndex >= txHeaderIndex) {
                        hitTxBoundary = true
                        return 0f
                    }
                    return this@performFling.scrollBy(pixels)
                }
            }
            val leftover = with(defaultFling) { clampedScope.performFling(initialVelocity) }
            return if (hitTxBoundary) 0f else leftover
        }

        // 2. Downward fling from inside Transactions (past analytics_tx_header):
        //    clamp so the first downward fling stops cleanly with analytics_tx_header at the top.
        val isPastTxHeader = startIndex > txHeaderIndex || (startIndex == txHeaderIndex && startOffset > 0)
        if (initialVelocity < 0f && isPastTxHeader) {
            var hitTxBoundary = false
            val clampedScope = object : ScrollScope {
                override fun scrollBy(pixels: Float): Float {
                    if (pixels >= 0f) return 0f
                    val txInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == txHeaderIndex }
                    if (txInfo != null) {
                        val remaining = txInfo.offset.toFloat()
                        if (remaining >= 0f) {
                            hitTxBoundary = true
                            return 0f
                        }
                        if (pixels <= remaining) {
                            hitTxBoundary = true
                            return this@performFling.scrollBy(remaining)
                        }
                    } else if (listState.firstVisibleItemIndex < txHeaderIndex) {
                        hitTxBoundary = true
                        return 0f
                    }
                    return this@performFling.scrollBy(pixels)
                }
            }
            val leftover = with(defaultFling) { clampedScope.performFling(initialVelocity) }
            return if (hitTxBoundary) 0f else leftover
        }

        // 3. Fast downward fling once already at or above Transactions header -> glide smoothly to top.
        //    Slow drags / low-velocity lifts still settle naturally on intermediate analytics cards.
        if (initialVelocity < -fastDownwardThresholdPxPerSec && !isPastTxHeader) {
            if (startIndex > 0 || startOffset > 0) {
                onScrollToTop()
            }
            return 0f
        }

        return with(defaultFling) { performFling(initialVelocity) }
    }
}
