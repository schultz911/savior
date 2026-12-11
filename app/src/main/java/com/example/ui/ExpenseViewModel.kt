package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.ExpenseRepository
import com.example.data.ExpenseType
import com.example.engine.SpendLedger
import com.example.service.LiveExpenditureNotificationService
import com.example.sms.SampleSmsData
import com.example.ui.models.MonthAnalytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import com.example.ai.AiCoreCategorizer

import com.example.engine.PredictedRecurringBill
import com.example.engine.RecurringDetectionEngine
import com.example.data.MerchantRuleEntity
import com.example.data.InstrumentRuleEntity
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.DaySpendPoint
import com.example.ui.models.InstrumentSpendSummary
import com.example.ui.models.InstrumentType

enum class ExpenseFilter(val label: String) {
    ALL("All"),
    SPENDS("Spends"),
    TRANSFERS("Transfers"),
    CREDIT_CARDS("Credit Cards"),
    SELF("Self")
}

enum class AmountRange(val label: String) {
    ALL("All"),
    UNDER_500("< ₹500"),
    MID_500_2000("₹500 - ₹2K"),
    OVER_2000("> ₹2K")
}

enum class PacingStatus(val label: String) {
    ON_TRACK("On Track"),
    CAUTION("Caution"),
    OVER_PACED("Over-Paced")
}

data class SafeSpendPacing(
    val safeDailySpend: Double = 0.0,
    val todaySpent: Double = 0.0,
    val daysRemaining: Int = 1,
    val daysInMonth: Int = 30,
    val currentDay: Int = 1,
    val status: PacingStatus = PacingStatus.ON_TRACK,
    val remainingDiscretionary: Double = 0.0,
    val upcomingRecurringTotal: Double = 0.0
)

data class MonthlyTotalsSummary(
    val monthlyTotal: Double = 0.0,
    val transfersTotal: Double = 0.0,
    val spendsTotal: Double = 0.0,
    val creditCardsTotal: Double = 0.0,
    val selfTotal: Double = 0.0,
    val pendingCount: Int = 0
)

data class FilterCriteria(
    val filter: ExpenseFilter = ExpenseFilter.ALL,
    val query: String = "",
    val categoryFilter: String? = null,
    val amountRange: AmountRange = AmountRange.ALL,
    val onlyRecurring: Boolean = false,
    val accountFilter: String? = null
)

enum class AiEngineTier(val label: String, val subtitle: String) {
    CLOUD_OPENROUTER("Cloud AI Active", "Claude Haiku 5.5 • Cloud Intelligence"),
    ON_DEVICE_AICORE("On-Device AI Active", "Gemini Nano • Local AICore NPU Inference"),
    LOCAL_RULES("Local Rules Active", "Deterministic Rule & Regex Engine • Low Power")
}

enum class SavioScreenTab {
    DASHBOARD,
    ANALYTICS,
    SETTINGS
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseViewModel(
    application: Application,
    private val repository: ExpenseRepository,
    private val preferences: ExpensePreferences
) : AndroidViewModel(application) {

    private val currentDefaultMonth = MutableStateFlow(ExpenseEntity.formatMonthKey(System.currentTimeMillis()))

    private val _currentTab = MutableStateFlow(SavioScreenTab.DASHBOARD)
    val currentTab: StateFlow<SavioScreenTab> = _currentTab.asStateFlow()

    private val _selectedMonthKey = MutableStateFlow(currentDefaultMonth.value)
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _selectedFilter = MutableStateFlow(ExpenseFilter.ALL)
    val selectedFilter: StateFlow<ExpenseFilter> = _selectedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<String?>(null)
    val selectedCategoryFilter: StateFlow<String?> = _selectedCategoryFilter.asStateFlow()

    private val _selectedAmountRange = MutableStateFlow(AmountRange.ALL)
    val selectedAmountRange: StateFlow<AmountRange> = _selectedAmountRange.asStateFlow()

    private val _onlyRecurringFilter = MutableStateFlow(false)
    val onlyRecurringFilter: StateFlow<Boolean> = _onlyRecurringFilter.asStateFlow()

    private val _selectedAccountFilter = MutableStateFlow<String?>(null)
    val selectedAccountFilter: StateFlow<String?> = _selectedAccountFilter.asStateFlow()

    private val _isGlobalSearch = MutableStateFlow(false)
    val isGlobalSearch: StateFlow<Boolean> = _isGlobalSearch.asStateFlow()

    private val _isVelocityAlertsEnabled = MutableStateFlow(preferences.isVelocityAlertsEnabled)
    val isVelocityAlertsEnabled: StateFlow<Boolean> = _isVelocityAlertsEnabled.asStateFlow()

    private val _isAnomalyAlertsEnabled = MutableStateFlow(preferences.isAnomalyAlertsEnabled)
    val isAnomalyAlertsEnabled: StateFlow<Boolean> = _isAnomalyAlertsEnabled.asStateFlow()

    private val _isWeeklyDigestEnabled = MutableStateFlow(preferences.isWeeklyDigestEnabled)
    val isWeeklyDigestEnabled: StateFlow<Boolean> = _isWeeklyDigestEnabled.asStateFlow()

    private val _isSearchExpanded = MutableStateFlow(false)
    val isSearchExpanded: StateFlow<Boolean> = _isSearchExpanded.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val hasCompletedInboxScan = preferences.hasCompletedInboxScan

    private val _syncFeedback = MutableStateFlow<String?>(null)
    val syncFeedback: StateFlow<String?> = _syncFeedback.asStateFlow()

    private val _currency = MutableStateFlow(preferences.currency)
    val currency: StateFlow<String> = _currency.asStateFlow()

    private val _monthlySalary = MutableStateFlow(preferences.monthlySalary)
    val monthlySalary: StateFlow<Double> = _monthlySalary.asStateFlow()

    private val _savingsGoal = MutableStateFlow(preferences.savingsGoal)
    val savingsGoal: StateFlow<Double> = _savingsGoal.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(preferences.monthlyBudget)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    private val _isPersistentNotificationEnabled =
        MutableStateFlow(preferences.isPersistentNotificationEnabled)
    val isPersistentNotificationEnabled: StateFlow<Boolean> =
        _isPersistentNotificationEnabled.asStateFlow()

    private val _openRouterApiKey = MutableStateFlow(preferences.openRouterApiKey)
    val openRouterApiKey: StateFlow<String> = _openRouterApiKey.asStateFlow()

    private val _onDeviceAiEnabled = MutableStateFlow(AiCoreCategorizer.isAiCoreAvailable(application))
    val onDeviceAiEnabled: StateFlow<Boolean> = _onDeviceAiEnabled.asStateFlow()

    fun toggleOnDeviceAi(enabled: Boolean) {
        preferences.useOnDeviceAi = enabled
        _onDeviceAiEnabled.value = enabled
    }

    val aiEngineTier: StateFlow<AiEngineTier> = combine(
        _openRouterApiKey,
        _onDeviceAiEnabled,
        AiCoreCategorizer.lastUsedSystemInference
    ) { key, _, usedSystem ->
        if (key.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (usedSystem && AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
            AiEngineTier.ON_DEVICE_AICORE
        } else {
            AiEngineTier.LOCAL_RULES
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = if (preferences.openRouterApiKey.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (AiCoreCategorizer.lastUsedSystemInference.value && AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
            AiEngineTier.ON_DEVICE_AICORE
        } else {
            AiEngineTier.LOCAL_RULES
        }
    )

    private val _categoryLimits = MutableStateFlow(preferences.getAllCategoryLimits())
    val categoryLimits: StateFlow<Map<String, Double>> = _categoryLimits.asStateFlow()

    // Blacklisted merchants set
    private val _blacklistedMerchants = MutableStateFlow(preferences.getBlacklistedMerchants())
    val blacklistedMerchants: StateFlow<Set<String>> = _blacklistedMerchants.asStateFlow()

    // Ignored recurring radar merchants set
    private val _ignoredRecurringMerchants = MutableStateFlow(preferences.getIgnoredRecurringMerchants())
    val ignoredRecurringMerchants: StateFlow<Set<String>> = _ignoredRecurringMerchants.asStateFlow()

    private val _isBiometricLockEnabled = MutableStateFlow(preferences.isBiometricLockEnabled)
    val isBiometricLockEnabled: StateFlow<Boolean> = _isBiometricLockEnabled.asStateFlow()

    private val _isPrivacyShieldEnabled = MutableStateFlow(preferences.isPrivacyShieldEnabled)
    val isPrivacyShieldEnabled: StateFlow<Boolean> = _isPrivacyShieldEnabled.asStateFlow()

    private val _lockTimeoutSeconds = MutableStateFlow(preferences.lockTimeoutSeconds)
    val lockTimeoutSeconds: StateFlow<Int> = _lockTimeoutSeconds.asStateFlow()

    private val _themeMode = MutableStateFlow(com.example.ui.theme.SavioThemeMode.fromPref(preferences.themeMode))
    val themeMode: StateFlow<com.example.ui.theme.SavioThemeMode> = _themeMode.asStateFlow()

    // In-memory only (never persisted to SavedStateHandle) so SAF picker survives rotation
    var pendingBackupPassphrase: String = ""
    var pendingRestorePassphrase: String = ""

    fun isSelf(item: ExpenseEntity): Boolean =
        item.type == ExpenseType.SELF || item.category.equals("Self", ignoreCase = true)

    fun isCreditCard(item: ExpenseEntity): Boolean = item.isCreditCardBill

    fun isTransfer(item: ExpenseEntity): Boolean =
        item.type == ExpenseType.P2P && !isSelf(item) && !isCreditCard(item)

    fun isMerchantSpend(item: ExpenseEntity): Boolean =
        !isTransfer(item) && !isSelf(item) && !isCreditCard(item)

    val allMonthKeys: StateFlow<List<String>> = combine(repository.allMonthKeys, currentDefaultMonth) { keys, month ->
            if (!keys.contains(month)) {
                (listOf(month) + keys).distinct()
            } else {
                keys
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = listOf(currentDefaultMonth.value)
        )

    val allExpenses: StateFlow<List<ExpenseEntity>> = repository.allExpenses
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val currentMonthExpenses: StateFlow<List<ExpenseEntity>> = _selectedMonthKey
        .flatMapLatest { monthKey ->
            repository.getExpensesForMonth(monthKey)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val filterCriteria = combine(
        combine(_selectedFilter, _searchQuery, _selectedCategoryFilter) { f, q, c -> Triple(f, q, c) },
        combine(_selectedAmountRange, _onlyRecurringFilter) { a, r -> Pair(a, r) }
    ) { (f, q, c), (a, r) ->
        FilterCriteria(f, q, c, a, r)
    }

    internal fun filterExpensesSync(
        expenses: List<ExpenseEntity>,
        filter: ExpenseFilter,
        query: String,
        categoryFilter: String?,
        amountRange: AmountRange,
        onlyRecurring: Boolean,
        normalizedBlacklist: Set<String> = emptySet()
    ): List<ExpenseEntity> {
        if (expenses.isEmpty()) return emptyList()
        val hasQuery = query.isNotBlank()
        val queryHasDigit = hasQuery && query.any { it.isDigit() }
        if (filter == ExpenseFilter.ALL &&
            !hasQuery &&
            categoryFilter == null &&
            amountRange == AmountRange.ALL &&
            !onlyRecurring &&
            normalizedBlacklist.isEmpty()
        ) {
            return expenses
        }
        return expenses.filter { item ->
            if (SpendLedger.isBlacklisted(item.merchantOrRecipient, normalizedBlacklist)) return@filter false
            val matchesFilter = when (filter) {
                ExpenseFilter.ALL -> true
                ExpenseFilter.SPENDS -> isMerchantSpend(item)
                ExpenseFilter.TRANSFERS -> isTransfer(item)
                ExpenseFilter.CREDIT_CARDS -> isCreditCard(item)
                ExpenseFilter.SELF -> isSelf(item)
            }
            if (!matchesFilter) return@filter false
            if (onlyRecurring && !item.isRecurring) return@filter false
            if (categoryFilter != null && !item.category.equals(categoryFilter, ignoreCase = true)) return@filter false
            val matchesAmount = when (amountRange) {
                AmountRange.ALL -> true
                AmountRange.UNDER_500 -> item.amount < 500.0
                AmountRange.MID_500_2000 -> item.amount in 500.0..2000.0
                AmountRange.OVER_2000 -> item.amount > 2000.0
            }
            if (!matchesAmount) return@filter false
            if (!hasQuery) return@filter true
            item.merchantOrRecipient.contains(query, ignoreCase = true) ||
                item.accountInfo.contains(query, ignoreCase = true) ||
                item.category.contains(query, ignoreCase = true) ||
                item.rawBody.contains(query, ignoreCase = true) ||
                (queryHasDigit && item.amount.toString().contains(query)) ||
                item.monthKey.contains(query, ignoreCase = true)
        }
    }

    // Runs without Dispatchers.Default thread-hop so filter chip taps update on the exact same 120Hz frame
    val filteredExpenses: StateFlow<List<ExpenseEntity>> = _isGlobalSearch
        .flatMapLatest { isGlobal ->
            if (isGlobal) allExpenses else currentMonthExpenses
        }
        .combine(combine(filterCriteria, _blacklistedMerchants) { criteria, merchants ->
            criteria to SpendLedger.normalizeBlacklist(merchants)
        }) { expenses, (criteria, normalizedBlacklist) ->
            filterExpensesSync(
                expenses = expenses,
                filter = criteria.filter,
                query = criteria.query,
                categoryFilter = criteria.categoryFilter,
                amountRange = criteria.amountRange,
                onlyRecurring = criteria.onlyRecurring,
                normalizedBlacklist = normalizedBlacklist
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Trailing 30-Day Median Transaction Spend for Anomaly Benchmarks (aligned with SpendLedger + ExpenseDao)
    val trailingMedianSpend: StateFlow<Double> = allExpenses.map { list ->
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        val recent = list
            .filter { it.timestamp >= thirtyDaysAgo && it.isCountableSpend }
            .map { it.netAmount }
        com.example.engine.SpendLedger.trailingMedian(recent)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 500.0
    )

    // Predicted Recurring Commitments & Subscriptions Flow
    val predictedRecurringBills: StateFlow<List<PredictedRecurringBill>> = combine(
        allExpenses,
        _selectedMonthKey,
        _ignoredRecurringMerchants,
        _currency,
        _blacklistedMerchants
    ) { allList, monthKey, ignored, currency, blacklisted ->
        val blacklist = SpendLedger.normalizeBlacklist(blacklisted)
        val eligible = allList.filter {
            it.hasDisplayAmount(currency) && !SpendLedger.isBlacklisted(it.merchantOrRecipient, blacklist)
        }
        RecurringDetectionEngine.detectRecurringBills(eligible, monthKey, ignored)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val pendingRecurringCount = combine(allExpenses, _selectedMonthKey, _currency, _blacklistedMerchants) { rows, month, currency, blacklisted ->
        val blacklist = SpendLedger.normalizeBlacklist(blacklisted)
        rows.count {
            it.monthKey == month && it.isRecurring && it.isCountableSpend &&
                !it.hasDisplayAmount(currency) && !SpendLedger.isBlacklisted(it.merchantOrRecipient, blacklist)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    // Adaptive Burn Rate & Safe Daily Spend Dynamic Pacing
    val safeSpendPacing: StateFlow<SafeSpendPacing> = combine(
        currentMonthExpenses,
        _monthlyBudget,
        predictedRecurringBills,
        _blacklistedMerchants,
        combine(_selectedMonthKey, currentDefaultMonth, _currency, ::Triple)
    ) { expenses, budget, recurring, blacklisted, (selectedMonthKey, month, currency) ->
        com.example.engine.LedgerAnalyticsCalculator.computeSafeSpendPacing(
            expenses = expenses.filter { it.hasDisplayAmount(currency) },
            budget = budget,
            recurring = recurring.filter { it.currency == currency },
            blacklisted = blacklisted,
            selectedMonthKey = selectedMonthKey,
            currentMonthKey = month
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SafeSpendPacing()
    )
    // Single-pass aggregated monthly totals via SpendLedger
    val monthlyTotalsSummary: StateFlow<MonthlyTotalsSummary> = combine(
        currentMonthExpenses,
        _blacklistedMerchants,
        _currency
    ) { list, blacklisted, currency ->
        val normalizedBlacklist = com.example.engine.SpendLedger.normalizeBlacklist(blacklisted)
        val converted = list.filter { it.hasDisplayAmount(currency) }
        val breakdown = com.example.engine.SpendLedger.summarizeBreakdown(converted, normalizedBlacklist)
        MonthlyTotalsSummary(
            monthlyTotal = breakdown.monthlyTotal,
            transfersTotal = breakdown.transfersTotal,
            spendsTotal = breakdown.spendsTotal,
            creditCardsTotal = breakdown.creditCardsTotal,
            selfTotal = breakdown.selfTotal,
            pendingCount = list.size - converted.size
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MonthlyTotalsSummary()
    )

    // Live savings for selected month = Monthly Salary - Net Spend
    val monthlySavings: StateFlow<Double> = combine(
        _monthlySalary,
        monthlyTotalsSummary
    ) { salary, summary ->
        (salary - summary.monthlyTotal)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    // Feature 2: Deterministic Auto-Rules flow
    val merchantRules: StateFlow<List<MerchantRuleEntity>> = repository.allMerchantRules
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Feature 4: Intra-Month Daily Spending Velocity & Burn-Down Curve
    val dailyBurnDownData: StateFlow<DailyBurnDownData> = combine(
        currentMonthExpenses,
        _monthlyBudget,
        _blacklistedMerchants,
        combine(_selectedMonthKey, currentDefaultMonth, _currency, ::Triple)
    ) { expenses, budget, blacklisted, (monthKey, month, currency) ->
        com.example.engine.LedgerAnalyticsCalculator.computeDailyBurnDown(
            expenses = expenses.filter { it.hasDisplayAmount(currency) },
            budget = budget,
            blacklisted = blacklisted,
            monthKey = monthKey,
            currentMonthKey = month
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DailyBurnDownData()
    )

    // User-Defined Instrument Rules Flow
    val allInstrumentRules: StateFlow<List<InstrumentRuleEntity>> = repository.allInstrumentRules
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Feature 5: Multi-Account & Instrument Liquidity Intelligence
    val instrumentSummaries: StateFlow<List<InstrumentSpendSummary>> = combine(
        currentMonthExpenses,
        allExpenses,
        repository.allInstrumentRules,
        _blacklistedMerchants,
        _currency
    ) { currentExpenses, allExpenses, rules, blacklisted, currency ->
        val valid = currentExpenses.filter {
            it.hasDisplayAmount(currency) && it.refundPurchaseId == null && !it.isExcluded && !isBlacklistedMerchant(it.merchantOrRecipient, blacklisted) && !isSelf(it)
        }
        val netMonthTotal = valid.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
        val crossLinkMap = com.example.util.InstrumentResolver.buildCrossLinkMap(allExpenses)

        val grouped = valid.groupBy { expense ->
            com.example.util.InstrumentResolver.resolveInstrument(expense, crossLinkMap, rules)
        }

        grouped.map { (account, list) ->
            val total = list.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
            val type = InstrumentType.fromAccountInfo(account)
            val pct = if (netMonthTotal > 0) (total / netMonthTotal) * 100.0 else 0.0
            InstrumentSpendSummary(
                accountInfo = account,
                instrumentType = type,
                totalSpent = total,
                transactionCount = list.size,
                percentageOfTotal = pct
            )
        }.sortedByDescending { it.totalSpent }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // 12-Month Historical Analytics Flow for the Spend vs Savings Graph (deducting blacklisted merchants, self, and credit cards)
    val last12MonthsAnalytics: StateFlow<List<MonthAnalytics>> = combine(
        allExpenses,
        _monthlySalary,
        _blacklistedMerchants,
        _currency
    ) { allExpensesList, salary, blacklisted, currency ->
        com.example.engine.LedgerAnalyticsCalculator.computeLast12MonthsAnalytics(allExpensesList.filter { it.hasDisplayAmount(currency) }, salary, blacklisted)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )


    // Pre-normalized lowercase set for instant O(1) blacklist lookups
    val normalizedBlacklistedMerchants: StateFlow<Set<String>> = _blacklistedMerchants
        .map { set -> set.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = preferences.getBlacklistedMerchants().map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toSet()
        )

    fun isBlacklistedMerchant(merchant: String, blacklisted: Set<String> = _blacklistedMerchants.value): Boolean {
        val normalizedSet = if (blacklisted === _blacklistedMerchants.value) {
            normalizedBlacklistedMerchants.value
        } else {
            com.example.engine.SpendLedger.normalizeBlacklist(blacklisted)
        }
        return com.example.engine.SpendLedger.isBlacklisted(merchant, normalizedSet)
    }

    fun blacklistMerchant(merchant: String) {
        val norm = merchant.trim()
        if (norm.isBlank()) return
        preferences.blacklistMerchant(norm)
        _blacklistedMerchants.value = preferences.getBlacklistedMerchants()
        _syncFeedback.value = "Merchant '$norm' blacklisted. Transactions hidden."
        LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
    }

    fun unblacklistMerchant(merchant: String) {
        val norm = merchant.trim()
        preferences.unblacklistMerchant(norm)
        _blacklistedMerchants.value = preferences.getBlacklistedMerchants()
        _syncFeedback.value = "Merchant '$norm' removed from blacklist."
        LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
    }

    fun toggleBlacklistMerchant(merchant: String) {
        if (isBlacklistedMerchant(merchant)) {
            unblacklistMerchant(merchant)
        } else {
            blacklistMerchant(merchant)
        }
    }

    fun toggleExcludeExpense(id: Long, isExcluded: Boolean) {
        viewModelScope.launch {
            repository.updateIsExcluded(id, isExcluded)
            val msg = if (isExcluded) "Transaction excluded from spend." else "Transaction included in spend."
            _syncFeedback.value = msg
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun setTab(tab: SavioScreenTab) {
        _currentTab.value = tab
    }

    fun refreshCurrentMonth() {
        val month = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
        val wasFollowingCurrentMonth = _selectedMonthKey.value == currentDefaultMonth.value
        currentDefaultMonth.value = month
        if (wasFollowingCurrentMonth && _selectedMonthKey.value != month) selectMonth(month)
    }

    fun selectMonth(monthKey: String) {
        _selectedMonthKey.value = monthKey
        _selectedAccountFilter.value = null
    }

    fun updateSalary(salary: Double) {
        preferences.monthlySalary = salary
        _monthlySalary.value = salary
        _syncFeedback.value = "Salary updated: ${currency.value}${String.format(Locale.US, "%,.0f", salary)}"
    }

    fun updateSavingsGoal(goal: Double) {
        preferences.savingsGoal = goal
        _savingsGoal.value = goal
        _syncFeedback.value = "Savings goal set: ${currency.value}${String.format(Locale.US, "%,.0f", goal)}"
    }

    fun setFilter(filter: ExpenseFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun syncSmsInbox() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _syncFeedback.value = "Scanning & AI-validating SMS messages..."
            try {
                val count = repository.syncInbox { current, total ->
                    _syncFeedback.value = "Validating transactions with AI ($current/$total)..."
                }
                _syncFeedback.value = if (count == null) {
                    "An inbox scan is already running."
                } else if (count > 0) {
                    "AI validated & synced $count new expenditure(s) from SMS"
                } else {
                    "SMS scan complete. No new expenditures detected."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _syncFeedback.value = "Could not scan SMS. Check SMS access and try again."
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun resetAndRescanInbox(monthKey: String, allowEmpty: Boolean = false, onConfirmEmpty: () -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val month = ExpenseEntity.formatMonthDisplay(monthKey)
            _syncFeedback.value = "Rescanning SMS for $month…"
            try {
                val result = repository.rescanAllInbox(monthKey, allowEmpty) { current, total ->
                    _syncFeedback.value = "Checking inbox messages ($current/$total)…"
                }
                if (result.confirmEmpty) {
                    _syncFeedback.value = null
                    onConfirmEmpty()
                } else {
                    _syncFeedback.value = "Removed ${result.removed} transactions and imported ${result.added} from SMS for $month."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncFeedback.value = "Rescan stopped: ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun clearFeedback() {
        _syncFeedback.value = null
    }

    fun parseAndAddMessage(rawBody: String, sender: String = "BankSMS") {
        viewModelScope.launch {
            val parsedTime = com.example.sms.SmsParser.extractDateTime(rawBody)
            val success = repository.parseAndAddMessage(rawBody, sender)
            if (success) {
                if (parsedTime != null) {
                    val targetMonth = ExpenseEntity.formatMonthKey(parsedTime)
                    if (_selectedMonthKey.value != targetMonth) {
                        _selectedMonthKey.value = targetMonth
                    }
                }
                _syncFeedback.value = "Message parsed & added live!"
            } else {
                _syncFeedback.value = "Could not detect debit/spend in this message."
            }
        }
    }

    fun simulateSample(sample: SampleSmsData.SampleSms) {
        viewModelScope.launch {
            val parsedTime = com.example.sms.SmsParser.extractDateTime(sample.body)
            val success = repository.parseAndAddMessage(sample.body, sample.sender)
            if (success) {
                if (parsedTime != null) {
                    val targetMonth = ExpenseEntity.formatMonthKey(parsedTime)
                    if (_selectedMonthKey.value != targetMonth) {
                        _selectedMonthKey.value = targetMonth
                    }
                }
                _syncFeedback.value = "Simulated: ${sample.description}"
            }
        }
    }

    fun togglePersistentNotification(enable: Boolean) {
        preferences.isPersistentNotificationEnabled = enable
        _isPersistentNotificationEnabled.value = enable
        val context = getApplication<Application>().applicationContext
        if (enable) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
            _syncFeedback.value = "Status bar notification enabled"
        } else {
            LiveExpenditureNotificationService.stopNotification(context)
            _syncFeedback.value = "Status bar notification stopped"
        }
    }

    fun updateBudget(budget: Double) {
        preferences.monthlyBudget = budget
        _monthlyBudget.value = budget
        val context = getApplication<Application>().applicationContext
        if (_isPersistentNotificationEnabled.value) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    fun updateCurrency(
        target: String,
        newAmounts: List<Double>? = null,
        onFinished: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val app = getApplication<com.example.SpendTrackerApplication>()
            val source = preferences.currency
            val limits = preferences.getAllCategoryLimits()
            val amounts = newAmounts ?: run {
                val rate = app.exchangeRates.currentRate(source, target)
                if (rate == null) {
                    _syncFeedback.value = "Could not load the exchange rate. Try again or enter new amounts."
                    onFinished(false)
                    return@launch
                }
                (listOf(_monthlySalary.value, _monthlyBudget.value, _savingsGoal.value) +
                    limits.toSortedMap().values).map { value -> kotlin.math.round(value * rate * 100) / 100 }
            }
            if (preferences.currency != source || amounts.size != 3 + limits.size ||
                amounts.any { !it.isFinite() || it < 0 || it > com.example.util.InputValidation.MAX_FINANCIAL_AMOUNT }) {
                _syncFeedback.value = "Currency settings changed or the new amounts are out of range. Try again."
                onFinished(false)
                return@launch
            }
            preferences.restoreVaultSettings(target, amounts[0], amounts[1], amounts[2], emptyList(),
                limits.keys.sorted().zip(amounts.drop(3)).toMap())
            refreshPreferencesFromStore()
            app.refreshDisplayAmounts()
            onFinished(true)
        }
    }

    fun updateApiKey(key: String) {
        com.example.ai.CloudRetryControl.retry()
        val trimmed = key.trim()
        preferences.openRouterApiKey = trimmed
        _openRouterApiKey.value = trimmed
        _syncFeedback.value = if (trimmed.isNotBlank()) "OpenRouter API Key saved" else "API Key cleared"
    }

    fun updateCategoryLimits(limits: Map<String, Double>) {
        for (cat in com.example.ai.OpenRouterCategorizer.KNOWN_CATEGORIES) {
            val limit = limits[cat] ?: 0.0
            preferences.setCategoryLimit(cat, limit)
        }
        _categoryLimits.value = preferences.getAllCategoryLimits()
        _syncFeedback.value = "Category spend limits updated"
    }

    fun setCategoryLimit(category: String, limit: Double) {
        val sanitized = limit.coerceAtLeast(0.0)
        preferences.setCategoryLimit(category, sanitized)
        _categoryLimits.value = preferences.getAllCategoryLimits()
        _syncFeedback.value = if (sanitized > 0.0) {
            "$category limit saved"
        } else {
            "$category limit removed"
        }
    }

    fun assignCategory(
        expenseId: Long,
        category: String,
        alias: String? = null,
        saveAsRule: Boolean = true
    ) {
        viewModelScope.launch {
            val matchedMerchant = repository.assignCategory(expenseId, category, alias, saveAsRule)
            _syncFeedback.value = if (matchedMerchant != null) {
                "Rule saved: '$matchedMerchant' categorized as '$category'"
            } else {
                "Category assigned: $category"
            }
        }
    }

    fun addMerchantRule(pattern: String, category: String, alias: String = "", isRegex: Boolean = false) {
        viewModelScope.launch {
            val rule = MerchantRuleEntity(
                merchantPattern = pattern.trim(),
                assignedCategory = category.trim(),
                normalizedAlias = alias.trim(),
                isRegex = isRegex,
                createdAt = System.currentTimeMillis()
            )
            repository.insertMerchantRule(rule)
            _syncFeedback.value = "Auto-rule added for '$pattern' -> $category"
        }
    }

    fun deleteMerchantRule(id: Long) {
        viewModelScope.launch {
            repository.deleteMerchantRule(id)
            _syncFeedback.value = "Rule deleted"
        }
    }

    fun updateMerchantName(expenseId: Long, newMerchant: String) {
        viewModelScope.launch {
            repository.updateMerchantName(expenseId, newMerchant)
            _syncFeedback.value = "Merchant updated to '$newMerchant'"
        }
    }

    fun selectAccountFilter(account: String?) {
        _selectedAccountFilter.value = if (_selectedAccountFilter.value == account) null else account
    }

    suspend fun previewManualSms(body: String): com.example.sms.ParsedSms? {
        val parser = com.example.sms.SmsParser
        if (parser.isSensitiveSms(body)) return null
        val key = preferences.openRouterApiKey
        val cloud = if (key.isBlank()) null else com.example.ai.OpenRouterCategorizer.parseSmsTransaction(
            body, apiKey = key, model = preferences.openRouterModel
        )
        if (cloud == null) return parser.parse(body)?.takeIf { it.isExpense }
        if (!cloud.isExpense || !cloud.amount.isFinite() || cloud.amount <= 0) return null
        val preferredName = parser.preferredPayee(cloud.merchant, parser.parse(body)?.title)
        val name = if (cloud.type == ExpenseType.P2P) parser.transferPayee(preferredName, body) else preferredName
        return com.example.sms.ParsedSms(
            cloud.amount, cloud.currency, cloud.type, name, cloud.accountInfo,
            cloud.category, true, body, parsedTimestamp = parser.extractDateTime(body)
        )
    }

    fun addManualExpense(
        amount: Double,
        merchant: String,
        category: String,
        type: ExpenseType,
        accountInfo: String,
        parsed: com.example.sms.ParsedSms? = null
    ) {
        viewModelScope.launch {
            repository.addManualExpense(
                amount, merchant, category, type, accountInfo,
                parsed?.parsedTimestamp ?: System.currentTimeMillis(),
                parsed?.currency?.ifBlank { preferences.currency } ?: preferences.currency
            )
            _syncFeedback.value = "Added $merchant (${preferences.currency}$amount)"
        }
    }

    fun getLegacyRefundPurchases(refund: ExpenseEntity, onResult: (List<ExpenseEntity>) -> Unit) {
        viewModelScope.launch { onResult(repository.getLegacyRefundPurchases(refund)) }
    }

    fun deleteExpenses(
        ids: List<Long>,
        legacyPurchase: ExpenseEntity? = null,
        onDeleted: ((List<ExpenseEntity>) -> Unit)? = null
    ) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val deleted = repository.deleteExpenses(ids, legacyPurchase)
                if (onDeleted != null) onDeleted(deleted)
                else _syncFeedback.value = "Deleted ${deleted.size} transaction(s)"
            } catch (e: IllegalStateException) {
                _syncFeedback.value = e.message ?: "Unable to delete transactions."
            }
        }
    }

    fun restoreExpenses(expenses: List<ExpenseEntity>) {
        if (expenses.isEmpty()) return
        viewModelScope.launch {
            repository.insertExpenses(expenses)
            _syncFeedback.value = "Restored ${expenses.size} transaction${if (expenses.size == 1) "" else "s"}"
        }
    }

    fun getExpensesByIds(ids: List<Long>, onResult: (List<ExpenseEntity>) -> Unit) {
        viewModelScope.launch {
            onResult(getExpensesByIds(ids))
        }
    }

    suspend fun getExpensesByIds(ids: List<Long>): List<ExpenseEntity> = repository.getExpensesByIds(ids)

    fun resolveUnknownTransfer(
        expenseId: Long,
        isSelf: Boolean,
        displayName: String,
        matchPattern: String,
        saveRule: Boolean
    ) {
        viewModelScope.launch {
            repository.resolveUnknownTransfer(expenseId, isSelf, displayName, matchPattern, saveRule)
            _syncFeedback.value = if (isSelf) {
                if (saveRule) "Marked as Self Transfer & saved rule" else "Marked as Self Transfer"
            } else {
                if (saveRule) "Saved '$displayName' & rule for future transfers" else "Updated recipient to '$displayName'"
            }
        }
    }

    fun reconcileRecurringBill(
        billMerchant: String,
        billCategory: String,
        expense: ExpenseEntity,
        saveAliasRule: Boolean
    ) {
        viewModelScope.launch {
            repository.reconcileRecurringBill(billMerchant, billCategory, expense, saveAliasRule)
            _syncFeedback.value = "Reconciled '$billMerchant' with transaction"
        }
    }

    fun updateRefundSettlement(expenseId: Long, settlementAmount: Double) {
        viewModelScope.launch {
            repository.setRefundedAmount(expenseId, settlementAmount.coerceAtLeast(0.0))
            _syncFeedback.value = if (settlementAmount > 0.0) {
                "Settlement/Refund of ${currency.value}${String.format(Locale.US, "%,.2f", settlementAmount)} recorded"
            } else {
                "Settlement/Refund cleared"
            }
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearAll()
            _syncFeedback.value = "All expenses cleared"
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        if (enabled && !com.example.security.AppSecurityManager.canAuthenticate(getApplication())) {
            _syncFeedback.value = "Set up a device screen lock or biometric and try again."
            return
        }
        preferences.isBiometricLockEnabled = enabled
        _isBiometricLockEnabled.value = enabled
        _syncFeedback.value = if (enabled) "Biometric Lock enabled" else "Biometric Lock disabled"
    }

    fun setPrivacyShieldEnabled(enabled: Boolean) {
        preferences.isPrivacyShieldEnabled = enabled
        _isPrivacyShieldEnabled.value = enabled
        _syncFeedback.value = if (enabled) "Privacy Shield enabled" else "Privacy Shield disabled"
    }

    fun setLockTimeoutSeconds(seconds: Int) {
        preferences.lockTimeoutSeconds = seconds
        _lockTimeoutSeconds.value = seconds
        val desc = when (seconds) {
            0 -> "Immediately"
            30 -> "After 30s"
            60 -> "After 1m"
            300 -> "After 5m"
            else -> "$seconds seconds"
        }
        _syncFeedback.value = "Lock timeout: $desc"
    }

    fun setThemeMode(mode: com.example.ui.theme.SavioThemeMode) {
        preferences.themeMode = mode.prefValue
        _themeMode.value = mode
        _syncFeedback.value = "Appearance set to ${mode.label}"
    }

    fun setCategoryFilter(category: String?) {
        _selectedCategoryFilter.value = category
    }

    fun setAmountRange(range: AmountRange) {
        _selectedAmountRange.value = range
    }

    fun setOnlyRecurringFilter(only: Boolean) {
        _onlyRecurringFilter.value = only
    }

    fun setSearchExpanded(expanded: Boolean) {
        _isSearchExpanded.value = expanded
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedFilter.value = ExpenseFilter.ALL
        _selectedCategoryFilter.value = null
        _selectedAmountRange.value = AmountRange.ALL
        _onlyRecurringFilter.value = false
        _selectedAccountFilter.value = null
        _isGlobalSearch.value = false
    }

    fun toggleGlobalSearch(enabled: Boolean) {
        _isGlobalSearch.value = enabled
    }

    fun toggleVelocityAlerts(enabled: Boolean) {
        preferences.isVelocityAlertsEnabled = enabled
        _isVelocityAlertsEnabled.value = enabled
        _syncFeedback.value = if (enabled) "Proactive spend velocity alerts enabled" else "Velocity alerts disabled"
    }

    fun toggleAnomalyAlerts(enabled: Boolean) {
        preferences.isAnomalyAlertsEnabled = enabled
        _isAnomalyAlertsEnabled.value = enabled
        _syncFeedback.value = if (enabled) "High-value spend anomaly alerts enabled" else "Anomaly alerts disabled"
    }

    fun toggleWeeklyDigest(enabled: Boolean) {
        preferences.isWeeklyDigestEnabled = enabled
        _isWeeklyDigestEnabled.value = enabled
        if (enabled) {
            com.example.service.WeeklySpendDigestWorker.schedule(getApplication())
            _syncFeedback.value = "Sunday evening spend digest enabled"
        } else {
            com.example.service.WeeklySpendDigestWorker.cancel(getApplication())
            _syncFeedback.value = "Sunday evening spend digest disabled"
        }
    }

    fun toggleRecurring(expenseId: Long, isRecurring: Boolean) {
        viewModelScope.launch {
            repository.updateIsRecurring(expenseId, isRecurring)
            if (isRecurring) {
                val expense = allExpenses.value.find { it.id == expenseId }
                expense?.let {
                    val m = it.merchantOrRecipient.trim()
                    if (_ignoredRecurringMerchants.value.any { ign -> ign.equals(m, ignoreCase = true) }) {
                        preferences.removeIgnoredRecurringMerchant(m)
                        _ignoredRecurringMerchants.value = preferences.getIgnoredRecurringMerchants()
                    }
                }
            }
            _syncFeedback.value = if (isRecurring) "Marked as recurring commitment" else "Removed recurring mark"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun toggleRecurringForMerchant(merchant: String, isRecurring: Boolean) {
        viewModelScope.launch {
            repository.updateIsRecurringForMerchant(merchant, isRecurring)
            if (isRecurring) {
                if (_ignoredRecurringMerchants.value.any { ign -> ign.equals(merchant.trim(), ignoreCase = true) }) {
                    preferences.removeIgnoredRecurringMerchant(merchant.trim())
                    _ignoredRecurringMerchants.value = preferences.getIgnoredRecurringMerchants()
                }
            }
            _syncFeedback.value = if (isRecurring) "Marked all '$merchant' recurring" else "Unmarked all '$merchant' recurring"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun removeRecurringBill(bill: PredictedRecurringBill) {
        viewModelScope.launch {
            repository.stopRecurringBills(bill.historyIds.ifEmpty { listOf(bill.expenseId) })
            _syncFeedback.value = "Stopped the recurring bill for '${bill.merchant}'"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun deleteMonthData(monthKey: String) {
        viewModelScope.launch {
            try {
                val count = repository.deleteExpensesForMonth(monthKey)
                _syncFeedback.value = "Deleted $count transactions for ${ExpenseEntity.formatMonthDisplay(monthKey)}"
                if (_selectedMonthKey.value == monthKey) {
                    _selectedMonthKey.value = currentDefaultMonth.value
                }
            } catch (e: IllegalStateException) {
                _syncFeedback.value = e.message ?: "Unable to delete transactions."
            }
        }
    }

    /** Refreshes all cached preference StateFlows after external writes (e.g., encrypted vault restore). */
    fun refreshPreferencesFromStore() {
        _currency.value = preferences.currency
        _monthlyBudget.value = preferences.monthlyBudget
        _monthlySalary.value = preferences.monthlySalary
        _savingsGoal.value = preferences.savingsGoal
        _openRouterApiKey.value = preferences.openRouterApiKey
        _onDeviceAiEnabled.value = AiCoreCategorizer.isAiCoreAvailable(getApplication())
        _isPersistentNotificationEnabled.value = preferences.isPersistentNotificationEnabled
        _isBiometricLockEnabled.value = preferences.isBiometricLockEnabled
        _isPrivacyShieldEnabled.value = preferences.isPrivacyShieldEnabled
        _lockTimeoutSeconds.value = preferences.lockTimeoutSeconds
        _categoryLimits.value = preferences.getAllCategoryLimits()
        _blacklistedMerchants.value = preferences.getBlacklistedMerchants()
        _ignoredRecurringMerchants.value = preferences.getIgnoredRecurringMerchants()
        _isVelocityAlertsEnabled.value = preferences.isVelocityAlertsEnabled
        _isAnomalyAlertsEnabled.value = preferences.isAnomalyAlertsEnabled
        _isWeeklyDigestEnabled.value = preferences.isWeeklyDigestEnabled
    }

    fun saveInstrumentRule(rule: InstrumentRuleEntity, onComplete: ((InstrumentRuleEntity) -> Unit)? = null) {
        viewModelScope.launch {
            val saved = repository.saveAndClubInstrumentRule(rule)
            _syncFeedback.value = "Instrument '${saved.canonicalName}' saved"
            onComplete?.invoke(saved)
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun deleteInstrumentRule(id: Long) {
        viewModelScope.launch {
            repository.deleteInstrumentRule(id)
            _syncFeedback.value = "Instrument rule deleted"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    class Factory(
        private val application: Application,
        private val repository: ExpenseRepository,
        private val preferences: ExpensePreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ExpenseViewModel::class.java)) {
                return ExpenseViewModel(application, repository, preferences) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
