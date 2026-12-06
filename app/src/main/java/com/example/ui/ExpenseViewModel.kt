package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.SpendTrackerApplication
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.ExpenseRepository
import com.example.data.ExpenseType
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

data class RecurringBillsSummary(
    val reservedAmount: Double = 0.0,
    val prevMonthBillsCount: Int = 0,
    val isBasedOnPreviousMonth: Boolean = false
)

data class MonthlyTotalsSummary(
    val monthlyTotal: Double = 0.0,
    val transfersTotal: Double = 0.0,
    val spendsTotal: Double = 0.0,
    val creditCardsTotal: Double = 0.0,
    val selfTotal: Double = 0.0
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

    private val currentDefaultMonth = ExpenseEntity.formatMonthKey(System.currentTimeMillis())

    private val _currentTab = MutableStateFlow(SavioScreenTab.DASHBOARD)
    val currentTab: StateFlow<SavioScreenTab> = _currentTab.asStateFlow()

    private val _selectedMonthKey = MutableStateFlow(currentDefaultMonth)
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

    private val _syncFeedback = MutableStateFlow<String?>(null)
    val syncFeedback: StateFlow<String?> = _syncFeedback.asStateFlow()

    private val _currency = MutableStateFlow(preferences.currency)
    val currency: StateFlow<String> = _currency.asStateFlow()

    private val _monthlySalary = MutableStateFlow(
        if (preferences.monthlySalary > 0) preferences.monthlySalary else 50000.0
    )
    val monthlySalary: StateFlow<Double> = _monthlySalary.asStateFlow()

    private val _savingsGoal = MutableStateFlow(
        if (preferences.savingsGoal > 0) preferences.savingsGoal else 15000.0
    )
    val savingsGoal: StateFlow<Double> = _savingsGoal.asStateFlow()

    private val _monthlyBudget = MutableStateFlow(preferences.monthlyBudget)
    val monthlyBudget: StateFlow<Double> = _monthlyBudget.asStateFlow()

    private val _isPersistentNotificationEnabled =
        MutableStateFlow(preferences.isPersistentNotificationEnabled)
    val isPersistentNotificationEnabled: StateFlow<Boolean> =
        _isPersistentNotificationEnabled.asStateFlow()

    private val _openRouterApiKey = MutableStateFlow(preferences.openRouterApiKey)
    val openRouterApiKey: StateFlow<String> = _openRouterApiKey.asStateFlow()

    private val _isAiCoreForceEnabled = MutableStateFlow(preferences.isAiCoreForceEnabled)
    val isAiCoreForceEnabled: StateFlow<Boolean> = _isAiCoreForceEnabled.asStateFlow()

    fun toggleAiCoreForce(enabled: Boolean) {
        preferences.isAiCoreForceEnabled = enabled
        _isAiCoreForceEnabled.value = enabled
    }

    val aiEngineTier: StateFlow<AiEngineTier> = combine(
        _openRouterApiKey,
        _isAiCoreForceEnabled
    ) { key, forceEnabled ->
        if (key.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (forceEnabled || AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
            AiEngineTier.ON_DEVICE_AICORE
        } else {
            AiEngineTier.LOCAL_RULES
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = if (preferences.openRouterApiKey.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (preferences.isAiCoreForceEnabled || AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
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

    fun isSelf(item: ExpenseEntity): Boolean =
        item.type == ExpenseType.SELF || item.category.equals("Self", ignoreCase = true)

    fun isCreditCard(item: ExpenseEntity): Boolean =
        item.type == ExpenseType.CREDIT_CARD ||
            item.category.equals("Credit Card Bill", ignoreCase = true) ||
            item.category.contains("Credit Card", ignoreCase = true) ||
            item.accountInfo.contains("Credit Card", ignoreCase = true) ||
            item.merchantOrRecipient.contains("Credit Card", ignoreCase = true)

    fun isTransfer(item: ExpenseEntity): Boolean =
        item.type == ExpenseType.P2P && !isSelf(item) && !isCreditCard(item)

    fun isMerchantSpend(item: ExpenseEntity): Boolean =
        !isTransfer(item) && !isSelf(item) && !isCreditCard(item)

    val allMonthKeys: StateFlow<List<String>> = repository.allMonthKeys
        .map { keys ->
            if (!keys.contains(currentDefaultMonth)) {
                (listOf(currentDefaultMonth) + keys).distinct()
            } else {
                keys
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = listOf(currentDefaultMonth)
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

    val filteredExpenses: StateFlow<List<ExpenseEntity>> = _isGlobalSearch
        .flatMapLatest { isGlobal ->
            if (isGlobal) allExpenses else currentMonthExpenses
        }
        .combine(filterCriteria) { expenses, criteria ->
        expenses.filter { item ->
            val matchesFilter = when (criteria.filter) {
                ExpenseFilter.ALL -> true
                ExpenseFilter.SPENDS -> isMerchantSpend(item)
                ExpenseFilter.TRANSFERS -> isTransfer(item)
                ExpenseFilter.CREDIT_CARDS -> isCreditCard(item)
                ExpenseFilter.SELF -> isSelf(item)
            }
            val matchesQuery = if (criteria.query.isBlank()) true else {
                item.merchantOrRecipient.contains(criteria.query, ignoreCase = true) ||
                        item.accountInfo.contains(criteria.query, ignoreCase = true) ||
                        item.category.contains(criteria.query, ignoreCase = true) ||
                        item.rawBody.contains(criteria.query, ignoreCase = true) ||
                        item.amount.toString().contains(criteria.query) ||
                        item.monthKey.contains(criteria.query, ignoreCase = true)
            }
            val matchesCategory = criteria.categoryFilter == null || item.category.equals(criteria.categoryFilter, ignoreCase = true)
            val matchesAmount = when (criteria.amountRange) {
                AmountRange.ALL -> true
                AmountRange.UNDER_500 -> item.amount < 500.0
                AmountRange.MID_500_2000 -> item.amount in 500.0..2000.0
                AmountRange.OVER_2000 -> item.amount > 2000.0
            }
            val matchesRecurring = !criteria.onlyRecurring || item.isRecurring

            matchesFilter && matchesQuery && matchesCategory && matchesAmount && matchesRecurring
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Trailing 30-Day Median Transaction Spend for Anomaly Benchmarks
    val trailingMedianSpend: StateFlow<Double> = allExpenses.map { list ->
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        val recent = list.filter {
            it.timestamp >= thirtyDaysAgo &&
            !it.isExcluded &&
            !it.isReversal &&
            it.type != ExpenseType.SELF &&
            !it.category.equals("Self", ignoreCase = true) &&
            !it.category.equals("Credit Card Bill", ignoreCase = true)
        }.map { (it.amount - it.refundedAmount).coerceAtLeast(0.0) }.sorted()

        if (recent.isEmpty()) 500.0 else {
            val mid = recent.size / 2
            if (recent.size % 2 == 0 && mid > 0) {
                (recent[mid - 1] + recent[mid]) / 2.0
            } else {
                recent[mid]
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 500.0
    )

    // Predicted Recurring Commitments & Subscriptions Flow
    val predictedRecurringBills: StateFlow<List<PredictedRecurringBill>> = combine(
        allExpenses,
        _selectedMonthKey,
        _ignoredRecurringMerchants
    ) { allList, monthKey, ignored ->
        RecurringDetectionEngine.detectRecurringBills(allList, monthKey, ignored)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Summary of recurring bills: total bill amount across all payments marked as bills in the previous month
    val recurringBillsSummary: StateFlow<RecurringBillsSummary> = combine(
        allExpenses,
        _selectedMonthKey
    ) { allList, selectedMonthKey ->
        val parts = selectedMonthKey.split("-")
        val prevMonthKey = if (parts.size == 2) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            if (y != null && m != null) {
                var prevM = m - 1
                var prevY = y
                if (prevM < 1) {
                    prevM = 12
                    prevY -= 1
                }
                "%04d-%02d".format(Locale.US, prevY, prevM)
            } else null
        } else null

        // Non-excluded, non-refund, non-self, non-credit-card candidates
        val candidates = allList.filter { exp ->
            !exp.isExcluded &&
            !exp.isRefundOrReversal &&
            !isSelf(exp) &&
            !isCreditCard(exp)
        }

        // Merchants with at least one manually tagged recurring transaction
        val recurringMerchants = candidates.filter { it.isRecurring }
            .map { it.merchantOrRecipient.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() && it != "unknown" && it != "merchant / payee" }
            .toSet()

        // Sum each payment marked as recurring/bill in the previous month
        val prevMonthBills = if (prevMonthKey != null) {
            candidates.filter { exp ->
                exp.monthKey == prevMonthKey &&
                (exp.isRecurring || recurringMerchants.contains(exp.merchantOrRecipient.trim().lowercase(Locale.US)))
            }
        } else emptyList()

        if (prevMonthBills.isNotEmpty()) {
            var sum = 0.0
            for (bill in prevMonthBills) {
                sum += bill.netAmount
            }
            RecurringBillsSummary(
                reservedAmount = sum,
                prevMonthBillsCount = prevMonthBills.size,
                isBasedOnPreviousMonth = true
            )
        } else {
            // Fallback: sum each payment marked as recurring/bill in the current month
            val currentMonthBills = candidates.filter { exp ->
                exp.monthKey == selectedMonthKey &&
                (exp.isRecurring || recurringMerchants.contains(exp.merchantOrRecipient.trim().lowercase(Locale.US)))
            }
            var sum = 0.0
            for (bill in currentMonthBills) {
                sum += bill.netAmount
            }
            RecurringBillsSummary(
                reservedAmount = sum,
                prevMonthBillsCount = currentMonthBills.size,
                isBasedOnPreviousMonth = false
            )
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RecurringBillsSummary()
    )

    // Adaptive Burn Rate & Safe Daily Spend Dynamic Pacing
    val safeSpendPacing: StateFlow<SafeSpendPacing> = combine(
        currentMonthExpenses,
        _monthlyBudget,
        predictedRecurringBills,
        _blacklistedMerchants
    ) { expenses, budget, recurring, blacklisted ->
        val cal = Calendar.getInstance()
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        val daysRemaining = (daysInMonth - currentDay + 1).coerceAtLeast(1)

        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        var currentSpent = 0.0
        var todaySpent = 0.0

        for (exp in expenses) {
            if (exp.isExcluded) continue
            if (isBlacklistedMerchant(exp.merchantOrRecipient, blacklisted)) continue
            if (isSelf(exp) || isCreditCard(exp)) continue

            if (exp.isRefundOrReversal) {
                currentSpent -= exp.amount
                if (exp.timestamp >= startOfToday) {
                    todaySpent -= exp.amount
                }
            } else {
                val net = (exp.amount - exp.refundedAmount).coerceAtLeast(0.0)
                currentSpent += net
                if (exp.timestamp >= startOfToday) {
                    todaySpent += net
                }
            }
        }

        currentSpent = currentSpent.coerceAtLeast(0.0)
        todaySpent = todaySpent.coerceAtLeast(0.0)

        val upcomingRecurring = recurring.filter { !it.isPaidThisMonth }.sumOf { it.expectedAmount }
        val remainingDiscretionary = (budget - currentSpent - upcomingRecurring).coerceAtLeast(0.0)

        val safeDaily = if (budget > 0) remainingDiscretionary / daysRemaining else 0.0

        val status = when {
            safeDaily <= 0.0 -> if (todaySpent > 0) PacingStatus.OVER_PACED else PacingStatus.ON_TRACK
            todaySpent <= safeDaily -> PacingStatus.ON_TRACK
            todaySpent <= safeDaily * 1.25 -> PacingStatus.CAUTION
            else -> PacingStatus.OVER_PACED
        }

        SafeSpendPacing(
            safeDailySpend = safeDaily,
            todaySpent = todaySpent,
            daysRemaining = daysRemaining,
            daysInMonth = daysInMonth,
            currentDay = currentDay,
            status = status,
            remainingDiscretionary = remainingDiscretionary,
            upcomingRecurringTotal = upcomingRecurring
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SafeSpendPacing()
    )
    // Single-pass aggregated monthly totals (80% reduction in loop passes and blacklist containment checks)
    val monthlyTotalsSummary: StateFlow<MonthlyTotalsSummary> = combine(
        currentMonthExpenses,
        _blacklistedMerchants
    ) { list, blacklisted ->
        var mTotal = 0.0
        var tTotal = 0.0
        var sTotal = 0.0
        var ccTotal = 0.0
        var selfTot = 0.0

        for (it in list) {
            if (it.isExcluded) continue
            if (isBlacklistedMerchant(it.merchantOrRecipient, blacklisted)) continue

            val isSelfItem = isSelf(it)
            val isCcItem = isCreditCard(it)
            val netAmount = (it.amount - it.refundedAmount).coerceAtLeast(0.0)

            if (isSelfItem) {
                selfTot += netAmount
            } else if (isCcItem) {
                ccTotal += netAmount
            } else if (it.type == ExpenseType.P2P) {
                tTotal += netAmount
                mTotal += netAmount
            } else {
                // Merchant spend
                if (it.isRefundOrReversal) {
                    sTotal -= it.amount
                    mTotal -= it.amount
                } else {
                    sTotal += netAmount
                    mTotal += netAmount
                }
            }
        }

        MonthlyTotalsSummary(
            monthlyTotal = mTotal.coerceAtLeast(0.0),
            transfersTotal = tTotal.coerceAtLeast(0.0),
            spendsTotal = sTotal.coerceAtLeast(0.0),
            creditCardsTotal = ccTotal.coerceAtLeast(0.0),
            selfTotal = selfTot.coerceAtLeast(0.0)
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MonthlyTotalsSummary()
    )

    val monthlyTotal: StateFlow<Double> = monthlyTotalsSummary.map { it.monthlyTotal }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val transfersTotal: StateFlow<Double> = monthlyTotalsSummary.map { it.transfersTotal }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val spendsTotal: StateFlow<Double> = monthlyTotalsSummary.map { it.spendsTotal }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val creditCardsTotal: StateFlow<Double> = monthlyTotalsSummary.map { it.creditCardsTotal }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    val selfTotal: StateFlow<Double> = monthlyTotalsSummary.map { it.selfTotal }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0.0
    )

    // Live savings for selected month = Monthly Salary - Net Spend
    val monthlySavings: StateFlow<Double> = combine(
        _monthlySalary,
        monthlyTotal
    ) { salary, spent ->
        (salary - spent)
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
        _selectedMonthKey
    ) { expenses, budget, blacklisted, monthKey ->
        val cal = Calendar.getInstance()
        val currentMonthKey = currentDefaultMonth
        val isCurrentMonth = monthKey == currentMonthKey

        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
        val month0 = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1

        val monthCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDay = if (isCurrentMonth) cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth) else daysInMonth

        val daySpendMap = mutableMapOf<Int, Double>()
        val expCal = Calendar.getInstance()
        for (exp in expenses) {
            if (exp.isExcluded || isBlacklistedMerchant(exp.merchantOrRecipient, blacklisted) || isSelf(exp) || isCreditCard(exp)) continue
            expCal.timeInMillis = exp.timestamp
            val day = expCal.get(Calendar.DAY_OF_MONTH)
            val netAmt = exp.effectiveSpendAmount
            daySpendMap[day] = (daySpendMap[day] ?: 0.0) + netAmt
        }

        val points = mutableListOf<DaySpendPoint>()
        var runningCumulative = 0.0
        val targetDailySlope = if (budget > 0) budget / daysInMonth else 0.0

        for (d in 1..currentDay) {
            val spentToday = daySpendMap[d] ?: 0.0
            runningCumulative += spentToday
            points.add(
                DaySpendPoint(
                    dayOfMonth = d,
                    daySpent = spentToday,
                    cumulativeSpend = runningCumulative,
                    targetPacingSpend = targetDailySlope * d
                )
            )
        }

        val burnRate = if (currentDay > 0) runningCumulative / currentDay else 0.0
        val projected = burnRate * daysInMonth
        val overPaced = budget > 0 && runningCumulative > (targetDailySlope * currentDay)

        DailyBurnDownData(
            points = points,
            currentDay = currentDay,
            daysInMonth = daysInMonth,
            currentCumulativeSpend = runningCumulative,
            monthlyBudget = budget,
            projectedMonthEndSpend = projected,
            isOverPaced = overPaced,
            currentBurnRatePerDay = burnRate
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
        repository.allExpenses,
        repository.allInstrumentRules,
        _blacklistedMerchants
    ) { currentExpenses, allExpenses, rules, blacklisted ->
        val valid = currentExpenses.filter {
            !it.isExcluded && !isBlacklistedMerchant(it.merchantOrRecipient, blacklisted) && !isSelf(it)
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
        repository.allExpenses,
        _monthlySalary,
        _blacklistedMerchants
    ) { allExpensesList, salary, blacklisted ->
        computeLast12MonthsAnalytics(allExpensesList, salary, blacklisted)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private fun computeLast12MonthsAnalytics(
        expenses: List<ExpenseEntity>,
        salary: Double,
        blacklisted: Set<String>
    ): List<MonthAnalytics> {
        val calendar = Calendar.getInstance()
        val sdfKey = SimpleDateFormat("yyyy-MM", Locale.US)
        val sdfFull = SimpleDateFormat("MMM yyyy", Locale.US)
        val sdfShort = SimpleDateFormat("MMM", Locale.US)

        val spendByMonth = mutableMapOf<String, Double>()
        val hasDataMonthKeys = mutableSetOf<String>()
        val normalizedBlacklist = normalizedBlacklistedMerchants.value

        for (exp in expenses) {
            hasDataMonthKeys.add(exp.monthKey)
            if (exp.isExcluded) continue
            val norm = exp.merchantOrRecipient.trim().lowercase(Locale.US)
            if (norm.isNotBlank() && normalizedBlacklist.isNotEmpty() && normalizedBlacklist.any { norm.contains(it) || it.contains(norm) }) continue
            if (isSelf(exp) || isCreditCard(exp)) continue

            val net = exp.effectiveSpendAmount
            spendByMonth[exp.monthKey] = (spendByMonth[exp.monthKey] ?: 0.0) + net
        }

        val months = mutableListOf<MonthAnalytics>()
        val loopCal = Calendar.getInstance()

        for (i in 11 downTo 0) {
            loopCal.time = calendar.time
            loopCal.add(Calendar.MONTH, -i)
            val monthKey = sdfKey.format(loopCal.time)
            val fullLabel = sdfFull.format(loopCal.time)
            val shortLabel = sdfShort.format(loopCal.time)
            val year = loopCal.get(Calendar.YEAR)
            val monthNum = loopCal.get(Calendar.MONTH) + 1

            val totalSpent = (spendByMonth[monthKey] ?: 0.0).coerceAtLeast(0.0)
            val savedAmount = salary - totalSpent
            val isOverspent = totalSpent > salary
            val rate = if (salary > 0) (savedAmount / salary) * 100.0 else 0.0

            months.add(
                MonthAnalytics(
                    monthKey = monthKey,
                    monthLabel = fullLabel,
                    shortLabel = shortLabel,
                    year = year,
                    monthNumber = monthNum,
                    totalSpent = totalSpent,
                    salary = salary,
                    savedAmount = savedAmount,
                    isOverspent = isOverspent,
                    savingsRate = rate
                )
            )
        }
        val monthsWithData = months.filter { m ->
            m.totalSpent > 0.0 || hasDataMonthKeys.contains(m.monthKey)
        }
        return if (monthsWithData.isNotEmpty()) monthsWithData else months.takeLast(1)
    }

    init {
        viewModelScope.launch {
            repository.importInitialSampleDataIfNeeded()
        }
    }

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
        _syncFeedback.value = "Merchant '$norm' blacklisted. Spends deducted."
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
        }
    }

    fun setTab(tab: SavioScreenTab) {
        _currentTab.value = tab
    }

    fun selectMonth(monthKey: String) {
        _selectedMonthKey.value = monthKey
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
        viewModelScope.launch {
            _isSyncing.value = true
            _syncFeedback.value = "Scanning & AI-validating SMS messages..."
            try {
                val count = repository.syncInbox { current, total ->
                    _syncFeedback.value = "Validating transactions with AI ($current/$total)..."
                }
                _syncFeedback.value = if (count > 0) {
                    "AI validated & synced $count new expenditure(s) from SMS"
                } else {
                    "SMS scan complete. No new expenditures detected."
                }
            } catch (e: Exception) {
                _syncFeedback.value = "Error scanning messages: ${e.localizedMessage}"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun resetAndRescanInbox() {
        viewModelScope.launch {
            _isSyncing.value = true
            _syncFeedback.value = "Resetting database & rescanning SMS inbox..."
            try {
                val count = repository.rescanAllInbox { current, total ->
                    _syncFeedback.value = "Validating transactions with AI ($current/$total)..."
                }
                _syncFeedback.value = "Reset complete! Synced $count transaction(s) from SMS."
            } catch (e: Exception) {
                _syncFeedback.value = "Error scanning messages: ${e.localizedMessage}"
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

    fun updateCurrency(currency: String) {
        preferences.currency = currency
        _currency.value = currency
        val context = getApplication<Application>().applicationContext
        if (_isPersistentNotificationEnabled.value) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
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
            val app = getApplication<Application>() as SpendTrackerApplication
            val dao = app.database.expenseDao()
            val ruleDao = app.database.merchantRuleDao()
            val target = dao.getExpenseById(expenseId)

            val newType = when {
                category.equals("Self", ignoreCase = true) -> ExpenseType.SELF
                category.equals("Credit Card Bill", ignoreCase = true) -> ExpenseType.CREDIT_CARD
                category.equals("Transfers", ignoreCase = true) -> ExpenseType.P2P
                else -> ExpenseType.MERCHANT
            }

            dao.updateCategoryAndType(expenseId, category, newType)

            if (target != null && target.merchantOrRecipient.isNotBlank()) {
                val merchant = target.merchantOrRecipient.trim()
                val effectiveAlias = if (!alias.isNullOrBlank()) alias.trim() else ""
                preferences.saveMerchantCategory(merchant, category)
                if (saveAsRule) {
                    ruleDao.insertRule(
                        MerchantRuleEntity(
                            merchantPattern = merchant,
                            assignedCategory = category,
                            normalizedAlias = effectiveAlias,
                            isRegex = false,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                dao.updateCategoryAndTypeForMerchant(merchant, category, newType)
                if (effectiveAlias.isNotBlank() && !effectiveAlias.equals(merchant, ignoreCase = true)) {
                    dao.updateMerchantName(expenseId, effectiveAlias)
                    dao.updateMerchantNameForMatching(merchant, effectiveAlias)
                }
                _syncFeedback.value = "Rule saved: '$merchant' categorized as '$category'"
            } else {
                _syncFeedback.value = "Category assigned: $category"
            }

            val updatedExpense = dao.getExpenseById(expenseId)
            if (updatedExpense != null) {
                com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlert(app, updatedExpense)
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

    fun updateMerchantName(expenseId: Long, oldMerchant: String, newMerchant: String, category: String) {
        viewModelScope.launch {
            repository.updateMerchantName(expenseId, oldMerchant, newMerchant, category)
            _syncFeedback.value = "Merchant updated to '$newMerchant' and auto-rule saved"
        }
    }

    fun selectAccountFilter(account: String?) {
        _selectedAccountFilter.value = if (_selectedAccountFilter.value == account) null else account
    }

    fun addManualExpense(
        amount: Double,
        merchant: String,
        category: String,
        type: ExpenseType,
        accountInfo: String
    ) {
        viewModelScope.launch {
            val context = getApplication<Application>().applicationContext
            val app = context as SpendTrackerApplication
            val dao = app.database.expenseDao()

            val effectiveCategory = if (category.isNotBlank() && !category.equals("Uncategorized", ignoreCase = true)) {
                category
            } else {
                preferences.getMerchantCategory(merchant) ?: "General Spend"
            }

            if (merchant.isNotBlank() && effectiveCategory.isNotBlank()) {
                preferences.saveMerchantCategory(merchant, effectiveCategory)
            }

            val entity = ExpenseEntity(
                amount = amount,
                currency = preferences.currency,
                type = type,
                merchantOrRecipient = merchant,
                originalMerchant = merchant,
                accountInfo = accountInfo,
                category = effectiveCategory,
                rawBody = "Manual Entry: $merchant $effectiveCategory",
                sender = "Manual",
                timestamp = System.currentTimeMillis()
            )
            val id = dao.insertExpense(entity)
            _syncFeedback.value = "Added $merchant (${preferences.currency}$amount)"

            val inserted = entity.copy(id = id)
            com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlert(context, inserted)
            com.example.service.ExpenseProcessingHelper.checkPossibleDuplicateSpend(context, inserted)

            if (preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch {
            repository.deleteExpense(id)
            _syncFeedback.value = "Expense removed"
        }
    }

    fun deleteExpenses(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.deleteExpenses(ids)
            _syncFeedback.value = "Deleted ${ids.size} transaction${if (ids.size == 1) "" else "s"}"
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
            onResult(repository.getExpensesByIds(ids))
        }
    }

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
        if (!expanded) {
            _searchQuery.value = ""
        }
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

    fun removeRecurringBill(merchant: String) {
        viewModelScope.launch {
            preferences.addIgnoredRecurringMerchant(merchant)
            _ignoredRecurringMerchants.value = preferences.getIgnoredRecurringMerchants()
            repository.updateIsRecurringForMerchant(merchant, false)
            _syncFeedback.value = "Removed '$merchant' from recurring radar"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun deleteMonthData(monthKey: String) {
        viewModelScope.launch {
            val count = repository.deleteExpensesForMonth(monthKey)
            _syncFeedback.value = "Deleted $count transactions for ${ExpenseEntity.formatMonthDisplay(monthKey)}"
            if (_selectedMonthKey.value == monthKey) {
                _selectedMonthKey.value = currentDefaultMonth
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
        _isAiCoreForceEnabled.value = preferences.isAiCoreForceEnabled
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
