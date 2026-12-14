package com.example.ui

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.ExpenseEntity
import com.example.data.finishPendingRestore
import com.example.data.ExpensePreferences
import com.example.data.ExpenseRepository
import com.example.data.ExpenseType
import com.example.engine.SpendLedger
import com.example.service.LiveExpenditureNotificationService
import com.example.sms.SampleSmsData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import com.example.ai.AiCoreCategorizer

import com.example.engine.PredictedRecurringBill
import com.example.engine.RecurringDetectionEngine
import com.example.data.MerchantRuleEntity
import com.example.data.InstrumentRuleEntity
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.InstrumentSpendSummary

enum class ExpenseFilter(val label: String) {
    ALL("All"),
    SPENDS("Merchants"),
    TRANSFERS("Transfers"),
    CREDIT_CARDS("Card bills"),
    SELF("Self");

    fun matches(item: ExpenseEntity): Boolean = when (this) {
        ALL -> true
        SPENDS -> item.type == ExpenseType.MERCHANT && !item.isSelfTransfer && !item.isCreditCardBill
        TRANSFERS -> item.type == ExpenseType.P2P && !item.isSelfTransfer && !item.isCreditCardBill
        CREDIT_CARDS -> item.isCreditCardBill
        SELF -> item.isSelfTransfer
    }
}

enum class AmountRange(val label: String) {
    ALL("All"),
    UNDER_500("< ₹500"),
    MID_500_2000("₹500 - ₹2K"),
    OVER_2000("> ₹2K")
}

enum class PacingStatus(val label: String) {
    ON_TRACK("On track"),
    CAUTION("Pacing fast"),
    OVER_PACED("Over budget")
}

data class SafeSpendPacing(
    val safeDailySpend: Double = 0.0,
    val todaySpent: Double = 0.0,
    val daysRemaining: Int = 1,
    val daysInMonth: Int = 30,
    val currentDay: Int = 1,
    val status: PacingStatus = PacingStatus.ON_TRACK,
    val remainingDiscretionary: Double = 0.0,
    val reservePending: Boolean = false,
    val upcomingRecurringTotal: Double = 0.0
)

data class MonthlyTotalsSummary(
    val monthlyTotal: Double = 0.0,
    val transfersTotal: Double = 0.0,
    val spendsTotal: Double = 0.0,
    val creditCardsTotal: Double = 0.0,
    val selfTotal: Double = 0.0,
    val pendingCount: Int = 0,
    val excessRefunds: Double = 0.0,
    val subtotalCoverage: Map<SpendLedger.Subtotal, SpendLedger.ConversionCoverage> = emptyMap()
)

data class FilterCriteria(
    val filter: ExpenseFilter = ExpenseFilter.ALL,
    val query: String = "",
    val categoryFilter: String? = null,
    val amountRange: AmountRange = AmountRange.ALL,
    val onlyRecurring: Boolean = false
)

enum class AiEngineTier(val label: String, val subtitle: String) {
    CLOUD_OPENROUTER("OpenRouter configured", "OpenRouter"),
    ON_DEVICE_AICORE("On-Device AI Active", "System inference confirmed"),
    LOCAL_RULES("Local Rules Active", "Matches messages on this device")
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

    private val day = MutableStateFlow(com.example.service.nextLocalMidnight(System.currentTimeMillis()))
    val currentDay: StateFlow<Long> = day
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

    enum class FeedbackAction { SCAN, EDIT_TRANSACTION, EDIT_RULE, DELETE_TRANSACTIONS, DELETE_MONTH, APP_LOCK, RECONCILE, REFUND, PERMISSION, MERCHANT_RECURRING, RESTORE }

    data class ActionError(
        val action: FeedbackAction,
        val message: String,
        val refund: ExpenseEntity? = null,
        val retryUndo: (() -> Unit)? = null
    )

    private val _actionError = MutableStateFlow<ActionError?>(
        if (preferences.restorePending) ActionError(FeedbackAction.RESTORE,
            "Restore is incomplete. Free up storage and retry before changing settings.") else null
    )
    val actionError = _actionError.asStateFlow()

    fun permissionPromptFailed() {
        _actionError.value = ActionError(FeedbackAction.PERMISSION,
            "Could not open permission prompt. Grant SMS access in Android Settings.")
    }

    fun clearActionError(action: FeedbackAction) {
        _actionError.update { if (it?.action == action) null else it }
    }

    fun dismissActionError(error: ActionError, retryUndo: Boolean = false) {
        if (_actionError.compareAndSet(error, null) && retryUndo) error.retryUndo?.invoke()
    }

    private suspend fun <T : Any> ledgerOperation(
        action: FeedbackAction,
        failure: String,
        retryUndo: (() -> Unit)? = null,
        operation: suspend () -> T
    ): T? = try {
        operation()
    } catch (e: SQLiteException) {
        _actionError.value = ActionError(action, failure, retryUndo = retryUndo)
        null
    }

    private fun launchLedgerEdit(
        action: FeedbackAction = FeedbackAction.EDIT_TRANSACTION,
        edit: suspend () -> Unit
    ) = viewModelScope.launch {
        clearActionError(action)
        val message = if (action == FeedbackAction.EDIT_RULE) {
            "Couldn’t confirm the change. Check your rules before trying again."
        } else {
            "Couldn’t confirm the change. Check Ledger before trying again."
        }
        ledgerOperation(action, message, operation = edit)
    }

    internal val manualEntry = com.example.ui.components.ManualEntrySession()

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
    ) { key, enabled, usedSystem ->
        if (key.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (enabled && usedSystem && AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
            AiEngineTier.ON_DEVICE_AICORE
        } else {
            AiEngineTier.LOCAL_RULES
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = if (preferences.openRouterApiKey.trim().isNotEmpty()) {
            AiEngineTier.CLOUD_OPENROUTER
        } else if (preferences.useOnDeviceAi != false && AiCoreCategorizer.lastUsedSystemInference.value && AiCoreCategorizer.isAiCoreAvailable(getApplication())) {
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

    val storedExpenses = repository.allExpenses

    private val ledger = LedgerProjection(viewModelScope, storedExpenses, selectedMonthKey)
    val allExpenses = ledger.allExpenses
    val currentMonthExpenses = ledger.currentMonthExpenses
    val actualExpenses = ledger.actualExpenses
    val monthActuals = ledger.monthActuals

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
        normalizedBlacklist: Set<String> = emptySet(),
        displayCurrency: String = expenses.firstOrNull()?.currency.orEmpty()
    ): List<ExpenseEntity> = filterExpensesList(
        expenses = expenses,
        filter = filter,
        query = query,
        categoryFilter = categoryFilter,
        amountRange = amountRange,
        onlyRecurring = onlyRecurring,
        normalizedBlacklist = normalizedBlacklist,
        displayCurrency = displayCurrency
    )

    val filteredExpenses: StateFlow<List<ExpenseEntity>> = _isGlobalSearch
        .flatMapLatest { isGlobal ->
            (if (isGlobal) allExpenses else currentMonthExpenses).combine(actualExpenses) { rows, _ -> rows }
        }
        .combine(combine(filterCriteria, _blacklistedMerchants, _currency) { criteria, merchants, currency ->
            Triple(criteria, SpendLedger.normalizeBlacklist(merchants), currency)
        }) { expenses, (criteria, normalizedBlacklist, currency) ->
            filterExpensesSync(
                expenses = expenses,
                filter = criteria.filter,
                query = criteria.query,
                categoryFilter = criteria.categoryFilter,
                amountRange = criteria.amountRange,
                onlyRecurring = criteria.onlyRecurring,
                normalizedBlacklist = normalizedBlacklist,
                displayCurrency = currency
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val trailingMedianSpend = combine(actualExpenses, _currency, _blacklistedMerchants) { rows, currency, hidden ->
        Triple(rows, currency, hidden)
    }.flatMapLatest { (rows, currency, hidden) ->
        kotlinx.coroutines.flow.flow {
            while (true) {
                val now = System.currentTimeMillis()
                emit(SpendLedger.observedMedian(rows, currency, hidden, now))
                val oldest = rows.asSequence().map { it.timestamp }
                    .filter { it in (now - SpendLedger.MEDIAN_WINDOW_MS)..now }.minOrNull() ?: break
                kotlinx.coroutines.delay((oldest + SpendLedger.MEDIAN_WINDOW_MS + 1 - System.currentTimeMillis()).coerceAtLeast(1L))
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Predicted Recurring Commitments & Subscriptions Flow
    val recurringSummary = combine(
        actualExpenses, _selectedMonthKey, _ignoredRecurringMerchants, _currency, _blacklistedMerchants
    ) { rows, month, ignored, currency, blacklisted ->
        RecurringDetectionEngine.currentBills(rows, month, ignored, currency,
            SpendLedger.normalizeBlacklist(blacklisted), System.currentTimeMillis())
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), RecurringDetectionEngine.BillSummary()
    )

    // Adaptive Burn Rate & Safe Daily Spend Dynamic Pacing
    val safeSpendPacing: StateFlow<SafeSpendPacing> = combine(
        monthActuals,
        _monthlyBudget,
        recurringSummary,
        _blacklistedMerchants,
        combine(_selectedMonthKey, currentDefaultMonth, _currency, day) { selected, current, currency, _ -> Triple(selected, current, currency) }
    ) { expenses, budget, recurring, blacklisted, (selectedMonthKey, month, currency) ->
        com.example.engine.LedgerAnalyticsCalculator.computeSafeSpendPacing(
            expenses = expenses.filter { it.hasDisplayAmount(currency) },
            budget = budget,
            recurring = recurring.bills,
            blacklisted = blacklisted,
            selectedMonthKey = selectedMonthKey,
            currentMonthKey = month
        ).copy(reservePending = recurring.reservePending)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SafeSpendPacing()
    )
    // Single-pass aggregated monthly totals via SpendLedger
    val monthlyTotalsSummary: StateFlow<MonthlyTotalsSummary> = combine(
        monthActuals,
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
            excessRefunds = breakdown.excessRefunds,
            creditCardsTotal = breakdown.creditCardsTotal,
            selfTotal = breakdown.selfTotal,
            subtotalCoverage = SpendLedger.subtotalCoverage(list, currency, normalizedBlacklist),
            pendingCount = SpendLedger.visiblePendingCount(list, currency, normalizedBlacklist)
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
        com.example.util.Formatters.currencyDifference(salary, summary.monthlyTotal)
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
        actualExpenses,
        _monthlyBudget,
        _blacklistedMerchants,
        combine(_selectedMonthKey, currentDefaultMonth, _currency, day) { selected, current, currency, _ -> Triple(selected, current, currency) },
        recurringSummary
    ) { expenses, budget, blacklisted, (monthKey, month, currency), recurring ->
        com.example.engine.LedgerAnalyticsCalculator.computeDailyBurnDown(
            recurring = recurring.bills,
            expenses = expenses.filter { it.monthKey == monthKey && it.hasDisplayAmount(currency) },
            budget = budget,
            blacklisted = blacklisted,
            monthKey = monthKey,
            currentMonthKey = month
        ).copy(reservePending = recurring.reservePending)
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
        monthActuals,
        actualExpenses,
        repository.allInstrumentRules,
        _blacklistedMerchants,
        _currency
    ) { currentExpenses, allExpenses, rules, blacklisted, currency ->
        val valid = currentExpenses.filter {
            it.hasDisplayAmount(currency) && it.refundPurchaseId == null && !it.isExcluded &&
                !isBlacklistedMerchant(it.merchantOrRecipient, blacklisted) && !ExpenseFilter.SELF.matches(it)
        }
        val crossLinkMap = com.example.util.InstrumentResolver.buildCrossLinkMap(allExpenses)

        val grouped = com.example.util.InstrumentResolver.walletGroups(valid, crossLinkMap, rules)

        val totals = grouped.mapValues { (_, rows) -> rows.sumOf { it.effectiveSpendAmount } }
        val outgoing = totals.filterKeys { it != "Credit Card Bills" }.values.sumOf { it.coerceAtLeast(0.0) }
        val rulesByKey = rules.associateBy { com.example.util.InstrumentResolver.ruleKey(it) }
        grouped.map { (key, list) ->
            val rule = rulesByKey[key]
            val account = rule?.canonicalName ?: key
            val total = totals.getValue(key)
            val type = com.example.util.InstrumentResolver.determineType(account)
            val pct = if (key != "Credit Card Bills" && outgoing > 0 && total > 0) (total / outgoing) * 100.0 else 0.0
            InstrumentSpendSummary(
                accountInfo = account,
                selectionKey = key,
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

    fun retryPendingRestore() {
        viewModelScope.launch {
            val app = getApplication<com.example.SpendTrackerApplication>()
            try {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    preferences.finishPendingRestore(app.database.expenseDao())
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _actionError.value = ActionError(FeedbackAction.RESTORE,
                    "Restore is incomplete. Free up storage and retry.")
                return@launch
            }
            refreshPreferencesFromStore()
            app.refreshDisplayAmounts()
            if (preferences.isPersistentNotificationEnabled) LiveExpenditureNotificationService.updateLiveExpenditure(app)
            _syncFeedback.value = "Restored settings saved."
        }
    }

    private fun settingsBlockedByRestore(): Boolean {
        if (!preferences.restorePending) return false
        _actionError.value = ActionError(FeedbackAction.RESTORE,
            "Settings unchanged. Free up storage and retry the restore.")
        return true
    }

    fun blacklistMerchant(merchant: String) {
        if (settingsBlockedByRestore()) return
        val norm = merchant.trim()
        if (norm.isBlank()) return
        preferences.blacklistMerchant(norm)
        _blacklistedMerchants.value = preferences.getBlacklistedMerchants()
        _syncFeedback.value = "Merchant '$norm' blacklisted. Transactions hidden."
        LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
    }

    fun unblacklistMerchant(merchant: String) {
        if (settingsBlockedByRestore()) return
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

    fun resolveLegacyExclusion(refund: ExpenseEntity, purchase: ExpenseEntity?) {
        launchLedgerEdit {
            _syncFeedback.value = when {
                !repository.resolveLegacyExclusion(refund, purchase) -> "Transaction changed. Review the refund again."
                purchase == null -> "Refund counted separately."
                else -> "Refund linked. Existing adjustment kept."
            }
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun toggleExcludeExpense(id: Long, isExcluded: Boolean) {
        launchLedgerEdit {
            repository.updateIsExcluded(id, isExcluded)
            val row = if (isExcluded) null else repository.getExpensesByIds(listOf(id)).singleOrNull()
            val msg = when {
                isExcluded -> "Transaction excluded from spend."
                row?.isCreditCardBill == true -> "Manual exclusion cleared. Credit card bills still don’t count toward spending."
                row?.isSelfTransfer == true -> "Manual exclusion cleared. Self-transfers stay outside spend."
                else -> "Transaction included in spend."
            }
            _syncFeedback.value = msg
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun setTab(tab: SavioScreenTab) {
        _currentTab.value = tab
    }

    init {
        viewModelScope.launch {
            // Resuming in a different time zone can move midnight earlier.
            day.collectLatest { midnight ->
                do {
                    kotlinx.coroutines.delay((midnight - System.currentTimeMillis()).coerceAtLeast(1L))
                    refreshCurrentMonth()
                } while (day.value == midnight)
            }
        }
    }

    fun refreshCurrentMonth() {
        day.value = com.example.service.nextLocalMidnight(System.currentTimeMillis())
        val month = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
        val wasFollowingCurrentMonth = _selectedMonthKey.value == currentDefaultMonth.value
        currentDefaultMonth.value = month
        if (wasFollowingCurrentMonth && _selectedMonthKey.value != month) selectMonth(month)
    }

    fun selectMonth(monthKey: String) {
        _selectedMonthKey.value = monthKey
        _selectedAccountFilter.value = null
    }

    fun updateTargets(salary: Double, savingsGoal: Double, budget: Double) {
        if (settingsBlockedByRestore()) return
        val changed = buildList {
            if (salary != _monthlySalary.value) add("Monthly salary")
            if (savingsGoal != _savingsGoal.value) add("Savings goal")
            if (budget != _monthlyBudget.value) add("Monthly budget")
        }
        if (changed.isEmpty()) return

        val budgetChanged = budget != _monthlyBudget.value
        preferences.updateTargets(salary, savingsGoal, budget)
        _monthlySalary.value = salary
        _savingsGoal.value = savingsGoal
        _monthlyBudget.value = budget
        _syncFeedback.value = changed.singleOrNull()?.let { "$it updated" } ?: "Targets saved"
        if (budgetChanged && _isPersistentNotificationEnabled.value) {
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication<Application>())
        }
    }

    fun setFilter(filter: ExpenseFilter) {
        _selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun syncSmsInbox() {
        if (_isSyncing.value) return
        clearActionError(FeedbackAction.SCAN)
        viewModelScope.launch {
            _isSyncing.value = true
            _syncFeedback.value = "Checking inbox messages…"
            try {
                val count = repository.syncInbox { current, total ->
                    _syncFeedback.value = "Checking inbox messages ($current/$total)…"
                }
                _syncFeedback.value = if (count == null) {
                    "An inbox scan is already running."
                } else if (count > 0) {
                    getApplication<Application>().resources.getQuantityString(R.plurals.imported_sms_transactions, count, count)
                } else {
                    "No new transactions found."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _actionError.value = ActionError(FeedbackAction.SCAN, "Could not scan SMS. Check SMS access and try again.")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun resetAndRescanInbox(monthKey: String, reviewedRows: Set<ExpenseEntity>, allowEmpty: Boolean = false, onConfirmEmpty: () -> Unit = {}) {
        if (_isSyncing.value) return
        clearActionError(FeedbackAction.SCAN)
        viewModelScope.launch {
            _isSyncing.value = true
            val month = ExpenseEntity.formatMonthDisplay(monthKey)
            _syncFeedback.value = "Rescanning SMS for $month…"
            try {
                val result = repository.rescanAllInbox(monthKey, allowEmpty, reviewedRows) { current, total ->
                    _syncFeedback.value = "Checking inbox messages ($current/$total)…"
                }
                if (result.confirmEmpty) {
                    _syncFeedback.value = null
                    onConfirmEmpty()
                } else {
                    _syncFeedback.value = getApplication<Application>().resources.getQuantityString(
                        R.plurals.rescan_result, result.removed, result.removed, result.added, month
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ExpenseRepository.RefundPurchaseRequired) {
                _syncFeedback.value = null
                _actionError.value = ActionError(FeedbackAction.SCAN,
                    "Review the refund dated ${com.example.util.Formatters.formatDate(e.refund.timestamp, "yMMMd")} before retrying Reset & Rescan. No transactions changed.", e.refund)
            } catch (_: ExpenseRepository.MonthChanged) {
                _syncFeedback.value = null
                _actionError.value = ActionError(FeedbackAction.SCAN, "$month changed. Review the month and start Reset & Rescan again.")
            } catch (_: Exception) {
                val message = if (!com.example.sms.SmsReader.hasReadSmsPermission(getApplication())) {
                    "Could not rescan SMS. Grant SMS access in Android Settings, then try Reset & Rescan again."
                } else {
                    "Could not rescan SMS. Try Reset & Rescan again."
                }
                _actionError.value = ActionError(FeedbackAction.SCAN, message)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun clearFeedback() {
        _syncFeedback.value = null
    }

    suspend fun logSimulatedSms(
        body: String,
        sender: String,
        sample: SampleSmsData.SampleSms?
    ): String? {
        com.example.sms.SmsParser.reviewAmountError(body)?.let { return it }
        com.example.sms.SmsParser.reviewTimestampError(body)?.let { return it }
        val parsedTime = com.example.sms.SmsParser.extractDateTime(body)
        val inserted = try {
            val timestamp = parsedTime ?: System.currentTimeMillis()
            repository.parseAndAddMessage(body, sender).also { logged ->
                if (!logged) repository.duplicateSmsMonth(body, sender, timestamp)?.let { month ->
                    return "Already logged. Check ${ExpenseEntity.formatMonthDisplay(month)} in Ledger."
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return "Could not log the message. Try Log to Ledger again."
        }
        if (!inserted) return "Check the amount or paste a bank transaction alert, then try again."

        if (parsedTime != null) {
            _selectedMonthKey.value = ExpenseEntity.formatMonthKey(parsedTime)
        }
        _syncFeedback.value = if (sample == null) "Transaction added to the ledger." else "Simulated: ${sample.description}"
        return null
    }

    fun togglePersistentNotification(enable: Boolean, notificationsAllowed: Boolean) {
        preferences.isPersistentNotificationEnabled = enable
        _isPersistentNotificationEnabled.value = enable
        val context = getApplication<Application>().applicationContext
        if (enable) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
            _syncFeedback.value = if (notificationsAllowed) "Live bar enabled"
            else "Preference saved. Notifications are off in Android."
        } else {
            LiveExpenditureNotificationService.stopNotification(context)
            _syncFeedback.value = "Live bar stopped"
        }
    }

    fun updateCurrency(
        target: String,
        newAmounts: List<Double>? = null,
        isCurrent: () -> Boolean,
        onFinished: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val app = getApplication<com.example.SpendTrackerApplication>()
            if (settingsBlockedByRestore()) {
                onFinished("Restart Savior to finish restoring settings before changing currency.")
                return@launch
            }
            val source = preferences.currency
            val storedLimits = preferences.getAllCategoryLimits()
            val limits = activeCurrencyLimits(storedLimits)
            val inactive = com.example.data.effectiveCategoryLimits(storedLimits).keys - limits.keys
            if (inactive.isNotEmpty()) {
                onFinished("Clear inactive limits in Category Spend Limits before changing currency. " +
                    com.example.util.Formatters.formatList(inactive.toList()))
                return@launch
            }
            val amounts = newAmounts ?: run {
                val rate = app.exchangeRates.currentRate(source, target)
                if (!isCurrent()) return@launch
                if (rate == null) {
                    onFinished("Couldn’t load the exchange rate. Check your connection and try again, or enter new amounts.")
                    return@launch
                }
                val originals = listOf(_monthlySalary.value, _monthlyBudget.value, _savingsGoal.value) +
                    limits.toSortedMap().values
                originals.map { value ->
                    val converted = kotlin.math.round(value * rate * 100) / 100
                    if (value > 0 && converted == 0.0) {
                        onFinished("A target or limit rounds to zero in $target. Choose Enter new amounts.")
                        return@launch
                    }
                    converted
                }
            }
            if (!isCurrent()) return@launch
            if (settingsBlockedByRestore() || preferences.currency != source || preferences.getAllCategoryLimits() != storedLimits ||
                amounts.size != 3 + limits.size) {
                onFinished("Your targets or limits changed. Cancel and reopen Change currency.")
                return@launch
            }
            if (amounts.any { !it.isFinite() || it < 0 || it > com.example.util.InputValidation.MAX_FINANCIAL_AMOUNT }) {
                val maximum = com.example.util.InputValidation.maximumLabel(target)
                onFinished(if (newAmounts == null) "Conversion is outside the range of 0 to $maximum. Choose Enter new amounts."
                    else "Enter amounts from 0 to $maximum and try again.")
                return@launch
            }
            preferences.restoreVaultSettings(target, amounts[0], amounts[1], amounts[2], emptyList(),
                limits.keys.sorted().zip(amounts.drop(3)).toMap(), replaceMatchingLimits = true)
            refreshPreferencesFromStore()
            app.refreshDisplayAmounts()
            onFinished(null)
        }
    }

    fun updateApiKey(key: String): Boolean {
        val trimmed = key.trim()
        preferences.openRouterApiKey = trimmed
        if (preferences.openRouterApiKey != trimmed) return false
        com.example.ai.CloudRetryControl.retry()
        _openRouterApiKey.value = trimmed
        _syncFeedback.value = if (trimmed.isNotBlank()) "OpenRouter API key saved" else "API key cleared"
        return true
    }

    private fun alertFeedback(allowed: Boolean, saved: String) =
        if (allowed) saved else "Preference saved. Notifications are off in Android."

    fun updateCategoryLimits(limits: Map<String, Double>, alertsAllowed: Boolean = true) {
        if (settingsBlockedByRestore()) return
        preferences.setCategoryLimits(limits)
        _categoryLimits.value = preferences.getAllCategoryLimits()
        _syncFeedback.value = alertFeedback(alertsAllowed, "Category spend limits updated")
    }

    fun setCategoryLimit(category: String, limit: Double, alertsAllowed: Boolean = true) {
        if (settingsBlockedByRestore()) return
        val sanitized = limit.coerceAtLeast(0.0)
        preferences.setCategoryLimit(category, sanitized)
        _categoryLimits.value = preferences.getAllCategoryLimits()
        _syncFeedback.value = if (sanitized > 0.0) {
            alertFeedback(alertsAllowed, "$category limit saved")
        } else {
            "$category limit removed"
        }
    }

    private fun launchRuleSave(action: FeedbackAction = FeedbackAction.EDIT_TRANSACTION, save: suspend () -> Unit) = launchLedgerEdit(action) {
        try { save() } catch (_: com.example.data.TransactionChanged) {
            _syncFeedback.value = "Transaction changed or removed. Nothing saved. Check Ledger and try again."
        } catch (_: com.example.data.RuleChanged) {
            _syncFeedback.value = "Rule changed. Nothing saved. Review the rule and try again."
        }
    }

    fun assignCategory(
        expenseId: Long,
        category: String,
        alias: String? = null,
        saveAsRule: Boolean = true,
        reviewed: com.example.data.ReviewedRule? = null,
        expected: ExpenseEntity? = null
    ) {
        launchRuleSave {
            val matchedMerchant = repository.assignCategory(expenseId, category, alias, saveAsRule, reviewed, expected)
            _syncFeedback.value = if (matchedMerchant != null) {
                "Rule saved: '$matchedMerchant' categorized as '$category'"
            } else {
                "Category assigned: $category"
            }
        }
    }

    fun addMerchantRule(pattern: String, category: String, alias: String = "", isRegex: Boolean = false, reviewed: com.example.data.ReviewedRule? = null) {
        launchRuleSave(FeedbackAction.EDIT_RULE) {
            val rule = MerchantRuleEntity(
                merchantPattern = pattern.trim(),
                assignedCategory = category.trim(),
                normalizedAlias = alias.trim(),
                isRegex = isRegex,
                createdAt = System.currentTimeMillis()
            )
            repository.insertMerchantRule(rule, reviewed)
            _syncFeedback.value = "Rule saved for $pattern · $category"
        }
    }

    fun deleteMerchantRule(id: Long) {
        launchLedgerEdit(FeedbackAction.EDIT_RULE) {
            repository.deleteMerchantRule(id)
            _syncFeedback.value = "Rule deleted"
        }
    }

    fun updateMerchantName(expenseId: Long, newMerchant: String) {
        launchLedgerEdit {
            repository.updateMerchantName(expenseId, newMerchant)
            _syncFeedback.value = "Merchant updated to '$newMerchant'"
        }
    }

    fun selectAccountFilter(account: String?) {
        _selectedAccountFilter.value = if (_selectedAccountFilter.value.equals(account, ignoreCase = true)) null else account
    }

    suspend fun previewManualSms(body: String): com.example.sms.ParsedSms? {
        val parser = com.example.sms.SmsParser
        if (parser.isSensitiveSms(body) || parser.rejectPayment(body) || parser.reviewAmountError(body) != null) return null
        val local = parser.parse(body)
        if (local?.isRefund == true) return local
        val key = preferences.openRouterApiKey
        val cloud = if (key.isBlank()) null else com.example.ai.OpenRouterCategorizer.parseSmsTransaction(
            body, apiKey = key, model = preferences.openRouterModel
        )
        if (cloud?.isRefund == true && local?.isExpense == true) return local
        if (cloud == null || !com.example.service.ExpenseProcessingHelper.isValidAiAmount(cloud.amount, body, cloud.currency)) return local?.takeIf { it.isExpense }
        if ((!cloud.isExpense && !cloud.isRefund) || !cloud.amount.isFinite() || cloud.amount <= 0) return null
        val preferredName = parser.preferredPayee(cloud.merchant, local?.title)
        val name = if (cloud.type == ExpenseType.P2P) parser.transferPayee(preferredName, body) else preferredName
        return com.example.sms.ParsedSms(
            cloud.amount, cloud.currency, cloud.type, name, cloud.accountInfo,
            cloud.category, cloud.isExpense, body, isRefund = cloud.isRefund, parsedTimestamp = parser.extractDateTime(body)
        )
    }

    fun addManualExpense(
        amount: Double,
        merchant: String,
        category: String,
        type: ExpenseType,
        accountInfo: String,
        parsed: com.example.sms.ParsedSms? = null,
        confirmation: com.example.data.ManualEntryConflict? = null
    ) {
        val fields = manualEntry.reviewFields ?: return
        fields.conflict = null
        fields.submitting = true
        viewModelScope.launch {
            val saved = try {
                repository.addManualExpense(
                    amount, merchant, category, type, accountInfo,
                    confirmation?.draft?.timestamp ?: parsed?.parsedTimestamp ?: System.currentTimeMillis(),
                    parsed?.currency?.ifBlank { preferences.currency } ?: preferences.currency,
                    confirmedConflict = confirmation?.existing
                )
            } catch (conflict: com.example.data.ManualEntryConflict) {
                fields.conflict = conflict
                return@launch
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fields.saveError = "Couldn’t confirm the save. Check Ledger before trying again."
                return@launch
            } finally {
                fields.submitting = false
            }
            if (manualEntry.reviewFields !== fields) return@launch
            if (parsed != null) manualEntry.smsDraft = null
            manualEntry.parsedManualSms = null
            manualEntry.reviewFields = null
            manualEntry.showManualAddDialog = false
            selectMonth(saved.monthKey)
            val pending = !saved.hasDisplayAmount(preferences.currency)
            val recordedCurrency = saved.sourceCurrency ?: saved.currency
            val label = if (pending) {
                com.example.data.ExchangeRates.code(recordedCurrency)
                    .takeIf { it.isNotEmpty() }?.plus(" ") ?: recordedCurrency
            } else recordedCurrency
            val recordedAmount = com.example.util.Formatters.formatCurrency(saved.sourceAmount ?: saved.amount, label)
            val conversionStatus = if (pending) " · Conversion pending" else ""
            _syncFeedback.value = "Added ${saved.merchantOrRecipient} ($recordedAmount)$conversionStatus"
        }
    }

    fun getLegacyRefundPurchases(refund: ExpenseEntity, onResult: (List<ExpenseEntity>) -> Unit) {
        viewModelScope.launch {
            ledgerOperation(FeedbackAction.DELETE_TRANSACTIONS, "Couldn’t load purchases. Reopen the refund and try again.") {
                repository.getLegacyRefundPurchases(refund)
            }?.let(onResult)
        }
    }

    fun deleteExpenses(
        ids: List<Long>,
        legacyPurchase: ExpenseEntity? = null,
        duplicateKeepId: Long? = null,
        duplicatePrimaryId: Long? = duplicateKeepId,
        reviewedRefund: ExpenseEntity? = null,
        onDeleted: ((List<ExpenseEntity>) -> Unit)? = null
    ) {
        if (ids.isEmpty()) return
        clearActionError(FeedbackAction.DELETE_TRANSACTIONS)
        viewModelScope.launch {
            try {
                val deleted = ledgerOperation(FeedbackAction.DELETE_TRANSACTIONS,
                    "Couldn’t delete the selected transactions. Check Ledger and try again.") {
                    repository.deleteExpenses(ids, legacyPurchase, duplicateKeepId,
                        duplicatePrimaryId = duplicatePrimaryId, reviewedRefund = reviewedRefund)
                } ?: return@launch
                if (onDeleted != null) onDeleted(deleted)
                else _syncFeedback.value = getApplication<Application>().resources.getQuantityString(
                    R.plurals.deleted_transactions, deleted.size, deleted.size
                )
            } catch (e: ExpenseRepository.RefundPurchaseRequired) {
                _actionError.value = ActionError(FeedbackAction.DELETE_TRANSACTIONS,
                    "Delete the refund dated ${com.example.util.Formatters.formatDate(e.refund.timestamp, "yMMMd")} separately. Tap Delete, choose its original purchase and confirm. Then retry this deletion.", e.refund)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _actionError.value = ActionError(FeedbackAction.DELETE_TRANSACTIONS, "Could not delete the selected transactions. Select them and try again.")
            }
        }
    }

    fun restoreExpenses(expenses: List<ExpenseEntity>) {
        if (expenses.isEmpty()) return
        viewModelScope.launch {
            val count = try {
                ledgerOperation(FeedbackAction.DELETE_TRANSACTIONS,
                    "Couldn’t undo the deletion. Check available storage and retry.",
                    retryUndo = { restoreExpenses(expenses) }) {
                    repository.insertExpenses(expenses)
                } ?: return@launch
            } catch (_: ExpenseRepository.UndoRefundConflict) {
                _actionError.value = ActionError(FeedbackAction.DELETE_TRANSACTIONS,
                    "Nothing restored. The purchase changed. Check its refund amount in Ledger.")
                return@launch
            }
            _syncFeedback.value = if (count == expenses.size) {
                getApplication<Application>().resources.getQuantityString(R.plurals.restored_selection, count, count)
            } else "Restored $count of ${expenses.size}. Check Ledger for missing transactions."
        }
    }

    fun getExpensesByIds(ids: List<Long>, onResult: (List<ExpenseEntity>) -> Unit) {
        viewModelScope.launch {
            readTransactions(ids)?.let(onResult)
        }
    }

    private suspend fun readTransactions(ids: List<Long>) =
        ledgerOperation(FeedbackAction.DELETE_TRANSACTIONS, "Couldn’t load the transactions. Check Ledger and try again.") {
            repository.getExpensesByIds(ids)
        }

    suspend fun getExpensesByIds(ids: List<Long>): List<ExpenseEntity> = readTransactions(ids).orEmpty()

    fun resolveUnknownTransfer(
        expenseId: Long,
        isSelf: Boolean,
        displayName: String,
        matchPattern: String,
        saveRule: Boolean,
        reviewed: com.example.data.ReviewedRule? = null,
        expected: ExpenseEntity? = null
    ) {
        launchRuleSave {
            val ruleSaved = repository.resolveUnknownTransfer(expenseId, isSelf, displayName, matchPattern, saveRule, reviewed, expected)
            _syncFeedback.value = if (isSelf) {
                if (ruleSaved) "Marked as Self and saved a rule for matching SMS" else "Marked as Self Transfer"
            } else {
                if (ruleSaved) "Saved $displayName and a rule for matching SMS" else "Updated recipient to '$displayName'"
            }
        }
    }

    fun reconcileRecurringBill(
        bill: PredictedRecurringBill,
        expense: ExpenseEntity,
        saveAliasRule: Boolean,
        reviewed: com.example.data.ReviewedRule? = null
    ) {
        launchRuleSave(FeedbackAction.RECONCILE) {
            if (repository.reconcileRecurringBill(bill.expenseId, expense, saveAliasRule, reviewed, bill)) {
                _syncFeedback.value = "Linked payment to ${bill.displayName} and marked it recurring"
            } else {
                _actionError.value = ActionError(FeedbackAction.RECONCILE,
                    "Could not reconcile '${bill.displayName}'. Reopen Reconcile and choose an available transaction.")
            }
        }
    }

    suspend fun linkedRefundMinimum(expense: ExpenseEntity) = repository.linkedRefundMinimum(expense)

    fun updateRefundSettlement(reviewed: ExpenseEntity, settlementAmount: Double, minimum: Double) {
        launchLedgerEdit(FeedbackAction.REFUND) {
            val saved = repository.setRefundedAmount(reviewed, settlementAmount.coerceAtLeast(0.0), minimum)
            if (saved == null) {
                _actionError.value = ActionError(FeedbackAction.REFUND, "The purchase or its refunds changed. Nothing saved. Reopen the purchase in Ledger to review the latest amounts.")
                return@launchLedgerEdit
            }
            _syncFeedback.value = if (saved > 0.0) {
                "Refund saved · ${com.example.util.Formatters.formatCurrency(saved, currency.value)}"
            } else {
                "Refund cleared"
            }
        }
    }

    fun clearAll(approved: Set<String>) {
        clearActionError(FeedbackAction.DELETE_TRANSACTIONS)
        viewModelScope.launch {
            val erased = ledgerOperation(FeedbackAction.DELETE_TRANSACTIONS,
                "Couldn’t erase all transactions. Check Ledger and try again.") {
                repository.clearAll(approved)
            } ?: return@launch
            _syncFeedback.value = if (erased) "All transactions erased"
                else "Transactions changed. Nothing erased. Review the new count and try again."
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        clearActionError(FeedbackAction.APP_LOCK)
        if (enabled && !com.example.security.AppSecurityManager.canAuthenticate(getApplication())) {
            _actionError.value = ActionError(FeedbackAction.APP_LOCK, "Set up a device screen lock or biometric and try again.")
            return
        }
        preferences.isBiometricLockEnabled = enabled
        _isBiometricLockEnabled.value = enabled
        _syncFeedback.value = if (enabled) "Vault Lock on" else "Vault Lock off"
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

    fun toggleVelocityAlerts(enabled: Boolean, alertsAllowed: Boolean = true) {
        preferences.isVelocityAlertsEnabled = enabled
        _isVelocityAlertsEnabled.value = enabled
        _syncFeedback.value = if (enabled) alertFeedback(alertsAllowed, "Budget pace alerts enabled") else "Budget pace alerts disabled"
    }

    fun toggleAnomalyAlerts(enabled: Boolean, alertsAllowed: Boolean = true) {
        preferences.isAnomalyAlertsEnabled = enabled
        _isAnomalyAlertsEnabled.value = enabled
        _syncFeedback.value = if (enabled) alertFeedback(alertsAllowed, "Spike alerts enabled") else "Spike alerts disabled"
    }

    fun toggleWeeklyDigest(enabled: Boolean, alertsAllowed: Boolean = true) {
        preferences.isWeeklyDigestEnabled = enabled
        _isWeeklyDigestEnabled.value = enabled
        if (enabled) {
            com.example.service.WeeklySpendDigestWorker.schedule(getApplication())
            _syncFeedback.value = alertFeedback(alertsAllowed, "Weekly digest enabled")
        } else {
            com.example.service.WeeklySpendDigestWorker.cancel(getApplication())
            _syncFeedback.value = "Weekly digest disabled"
        }
    }

    fun toggleRecurring(expenseId: Long, isRecurring: Boolean) {
        launchLedgerEdit {
            val expense = repository.getExpensesByIds(listOf(expenseId)).singleOrNull() ?: return@launchLedgerEdit
            if (isRecurring && !expense.canStartRecurring(_currency.value)) return@launchLedgerEdit
            repository.updateIsRecurring(expenseId, isRecurring)
            if (isRecurring) {
                expense.let {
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
        launchLedgerEdit(FeedbackAction.MERCHANT_RECURRING) {
            if (repository.updateIsRecurringForMerchant(merchant, isRecurring) == 0) {
                _actionError.value = ActionError(FeedbackAction.MERCHANT_RECURRING, "No eligible payments. Check the merchant’s transactions.")
                return@launchLedgerEdit
            }
            if (isRecurring) {
                if (_ignoredRecurringMerchants.value.any { ign -> ign.equals(merchant.trim(), ignoreCase = true) }) {
                    preferences.removeIgnoredRecurringMerchant(merchant.trim())
                    _ignoredRecurringMerchants.value = preferences.getIgnoredRecurringMerchants()
                }
            }
            _syncFeedback.value = if (isRecurring) "Marked eligible '$merchant' payments recurring" else "Unmarked all '$merchant' recurring"
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun removeRecurringBill(bill: PredictedRecurringBill, selectedMonthKey: String) {
        launchLedgerEdit {
            repository.stopRecurringBills(bill.historyIds.ifEmpty { listOf(bill.expenseId) })
            _syncFeedback.value = if (selectedMonthKey < currentDefaultMonth.value) {
                "Removed tracking for '${bill.displayName}' through ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)}"
            } else {
                "Stopped the recurring bill for '${bill.displayName}'"
            }
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    private val _monthRemoval = MutableStateFlow<ExpenseRepository.MonthRemoval?>(null)
    val monthRemoval = _monthRemoval.asStateFlow()

    fun requestMonthRemoval(monthKey: String) {
        viewModelScope.launch {
            _monthRemoval.value = ledgerOperation(FeedbackAction.DELETE_MONTH,
                "Couldn’t load this month. Select it and try again.") {
                repository.previewMonthRemoval(monthKey)
            }?.takeIf { it.rows.isNotEmpty() }
        }
    }

    fun dismissMonthRemoval() {
        _monthRemoval.value = null
    }

    fun deleteMonthData(preview: ExpenseRepository.MonthRemoval) {
        if (!_monthRemoval.compareAndSet(preview, null)) return
        val monthKey = preview.monthKey
        clearActionError(FeedbackAction.DELETE_MONTH)
        viewModelScope.launch {
            try {
                val count = ledgerOperation(FeedbackAction.DELETE_MONTH,
                    "Couldn’t delete this month. Check Ledger and try again.") {
                    repository.deleteExpenses(preview.rows.map { it.id }, expectedMonth = preview).size
                } ?: return@launch
                val deleted = getApplication<Application>().resources.getQuantityString(
                    R.plurals.deleted_transactions, count, count
                )
                _syncFeedback.value = "$deleted for ${ExpenseEntity.formatMonthDisplay(monthKey)}"
                if (_selectedMonthKey.value == monthKey) {
                    _selectedMonthKey.value = currentDefaultMonth.value
                }
            } catch (e: ExpenseRepository.MonthChanged) {
                _monthRemoval.value = e.latest.takeIf { it.rows.isNotEmpty() }
                _actionError.value = ActionError(FeedbackAction.DELETE_MONTH, "Transactions changed. Review the month again before deleting.")
            } catch (e: ExpenseRepository.RefundPurchaseRequired) {
                _actionError.value = ActionError(FeedbackAction.DELETE_MONTH,
                    "Delete the refund dated ${com.example.util.Formatters.formatDate(e.refund.timestamp, "yMMMd")} separately. Tap Delete, choose its original purchase and confirm. Then retry this deletion.", e.refund)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                _actionError.value = ActionError(FeedbackAction.DELETE_MONTH, "Could not delete this month. Select it and try again.")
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

    fun saveInstrumentRule(
        rule: InstrumentRuleEntity, original: InstrumentRuleEntity, matches: List<InstrumentRuleEntity>,
        onComplete: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val saved = try {
                repository.saveAndClubInstrumentRule(rule, original, matches)
            } catch (_: com.example.data.RuleChanged) {
                onComplete("Instrument rules changed. Reopen Payment Instruments and review the latest rules.")
                return@launch
            } catch (_: android.database.sqlite.SQLiteException) {
                onComplete("Couldn’t save the instrument. Try again.")
                return@launch
            }
            _syncFeedback.value = "Instrument '${saved.canonicalName}' saved"
            onComplete(null)
            LiveExpenditureNotificationService.updateLiveExpenditure(getApplication())
        }
    }

    fun deleteInstrumentRule(id: Long) {
        launchLedgerEdit(FeedbackAction.EDIT_RULE) {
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

internal fun activeCurrencyLimits(limits: Map<String, Double>) =
    com.example.data.effectiveCategoryLimits(limits).filterKeys(ExpenseEntity.Companion::isSpendCategory).toSortedMap()

internal fun filterExpensesList(
    expenses: List<ExpenseEntity>,
    filter: ExpenseFilter,
    query: String,
    categoryFilter: String?,
    amountRange: AmountRange,
    onlyRecurring: Boolean,
    normalizedBlacklist: Set<String> = emptySet(),
    displayCurrency: String = expenses.firstOrNull()?.currency.orEmpty()
): List<ExpenseEntity> {
    if (expenses.isEmpty()) return emptyList()
    val hasQuery = query.isNotBlank()
    val queryHasDigit = hasQuery && query.any { it.isDigit() }
    val grouping = java.text.DecimalFormatSymbols.getInstance().groupingSeparator.toString()
    val amountQuery = if (queryHasDigit) query.trim().replace(grouping, "").replace(" ", "") else ""
    if (filter == ExpenseFilter.ALL &&
        !hasQuery &&
        categoryFilter == null &&
        amountRange == AmountRange.ALL &&
        !onlyRecurring &&
        normalizedBlacklist.isEmpty()
    ) {
        return expenses
    }
    val now = System.currentTimeMillis()
    val categoryRows = categoryFilter?.let { selected ->
        SpendLedger.attributedCategories(
            expenses.filter { it.timestamp <= now }, normalizedBlacklist,
            expenses.filter { it.timestamp <= now && it.hasDisplayAmount(displayCurrency) }
        )[selected.trim()].orEmpty().toHashSet()
    }
    return expenses.filter { item ->
        if (SpendLedger.isBlacklisted(item.merchantOrRecipient, normalizedBlacklist)) return@filter false
        if (!filter.matches(item)) return@filter false
        if (onlyRecurring && !item.isRecurring) return@filter false
        if (categoryFilter != null && !item.category.trim().equals(categoryFilter.trim(), ignoreCase = true) &&
            categoryRows?.contains(item) != true
        ) return@filter false
        if (amountRange != AmountRange.ALL) {
            if (!item.hasDisplayAmount(displayCurrency)) return@filter false
            val amount = com.example.util.Formatters.currencyValue(item.amount).toDouble()
            val range = when {
                amount < 500.0 -> AmountRange.UNDER_500
                amount > 2000.0 -> AmountRange.OVER_2000
                else -> AmountRange.MID_500_2000
            }
            if (amountRange != range) return@filter false
        }
        if (!hasQuery) return@filter true
        item.merchantOrRecipient.contains(query, ignoreCase = true) ||
            item.accountInfo.contains(query, ignoreCase = true) ||
            item.category.contains(query, ignoreCase = true) ||
            item.rawBody.contains(query, ignoreCase = true) ||
            (queryHasDigit && run {
                val converted = item.hasDisplayAmount(displayCurrency)
                val amount = if (converted) item.amount else item.sourceAmount ?: item.amount
                val unit = if (converted) displayCurrency else item.sourceCurrency ?: item.currency
                val number = com.example.util.Formatters.formatNumber(amount).replace(grouping, "")
                val code = com.example.data.ExchangeRates.code(unit)
                number.contains(amountQuery) || "$unit$number".contains(amountQuery, true) ||
                    "$code$number".contains(amountQuery, true)
            }) ||
            item.monthKey.contains(query, ignoreCase = true)
    }
}
