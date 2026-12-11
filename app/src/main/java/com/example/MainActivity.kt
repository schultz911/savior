package com.example

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.text.style.TextDirection
import com.example.ui.theme.SavioAccentText
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.SnackbarResult
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.MainActivity.Companion.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_DUPLICATE_EXPENSE_IDS
import com.example.MainActivity.Companion.EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID
import com.example.MainActivity.Companion.EXTRA_LEDGER_CATEGORY
import com.example.MainActivity.Companion.EXTRA_LEDGER_MONTH
import com.example.MainActivity.Companion.EXTRA_NAVIGATE_TAB
import com.example.MainActivity.Companion.EXTRA_OPEN_TRANSACTION_ID
import com.example.MainActivity.Companion.EXTRA_SHOW_MANUAL_ADD
import com.example.MainActivity.Companion.EXTRA_SHOW_RECURRING_COMMITMENTS
import com.example.MainActivity.Companion.EXTRA_TRIGGER_SYNC
import com.example.MainActivity.Companion.TAB_ANALYTICS
import com.example.data.ExpenseEntity
import com.example.data.InstrumentRuleEntity
import com.example.ui.components.InstrumentEditorSheet
import com.example.service.LiveExpenditureNotificationService
import com.example.ui.ExpenseFilter
import com.example.ui.ExpenseViewModel
import com.example.ui.SavioScreenTab
import com.example.ui.components.AssignCategoryDialog
import com.example.ui.components.CalendarAnalyticsTab
import com.example.ui.components.ExpenditureHeroCard
import com.example.ui.components.ManualAddExpenseDialog
import com.example.ui.components.MonthSelector
import com.example.ui.components.PermissionsBanner
import com.example.ui.components.RecurringCommitmentsSheet
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SpendBreakupPieChartCard
import com.example.ui.components.TestSmsBottomSheet
import com.example.ui.components.LedgerDateHeader
import com.example.ui.components.LedgerFlatEntry
import com.example.ui.components.LedgerGroupedRow
import com.example.ui.components.TransactionCardActions
import com.example.ui.components.TransactionDetailActionsSheet
import com.example.ui.components.TransactionItemCard
import com.example.ui.components.flattenLedgerGroups
import com.example.ui.components.groupExpensesByDate
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioTransferIndigo

import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import com.example.security.AppSecurityManager
import com.example.util.DatabaseBackupHelper
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.SelectableLedgerRow
import com.example.ui.components.SavioFloatingBottomBar
import com.example.ui.components.SavioSplashOverlay
import com.example.ui.components.MerchantDetailSheet
import com.example.ui.components.SearchFilterBar
import com.example.ai.OpenRouterCategorizer

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )

        val app = application as SpendTrackerApplication
        // Fail-closed: apply Privacy Shield FLAG_SECURE and evaluate biometric lock before setContent/handleIntent
        if (app.preferences.isPrivacyShieldEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        AppSecurityManager.onAppForegrounded(
            app.preferences.isBiometricLockEnabled,
            app.preferences.lockTimeoutSeconds
        )
        if (savedInstanceState == null) {
            handleIntent(intent)
        }

        setContent {
            val viewModel: ExpenseViewModel = viewModel(
                factory = ExpenseViewModel.Factory(
                    application = app,
                    repository = app.repository,
                    preferences = app.preferences
                )
            )
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                com.example.ui.theme.SavioThemeMode.SYSTEM -> systemDark
                com.example.ui.theme.SavioThemeMode.DARK -> true
                com.example.ui.theme.SavioThemeMode.LIGHT -> false
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                SpendTrackerScreen(
                    viewModel = viewModel,
                    manualAddTrigger = manualAddTrigger,
                    syncTrigger = syncTrigger,
                    notificationIntent = notificationIntent,
                    onNotificationHandled = { handled ->
                        if (notificationIntent === handled) notificationIntent = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        val app = application as SpendTrackerApplication
        AppSecurityManager.onAppForegrounded(
            app.preferences.isBiometricLockEnabled,
            app.preferences.lockTimeoutSeconds
        )
    }

    override fun onResume() {
        super.onResume()
        val app = application as SpendTrackerApplication
        if (app.preferences.isPrivacyShieldEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            AppSecurityManager.onAppBackgrounded()
        }
    }

    private var manualAddTrigger by mutableStateOf(0L)
    private var syncTrigger by mutableStateOf(0L)
    private var notificationIntent by mutableStateOf<android.content.Intent?>(null)

    private fun handleIntent(intent: android.content.Intent?) {
        if (intent == null) return
        if (AppSecurityManager.isTrustedInternalIntent(intent)) {
            notificationIntent = intent
        } else if (intent.action == ACTION_ADD_SPEND || intent.action == ACTION_ADD_CASH) {
            manualAddTrigger = System.currentTimeMillis()
        } else if (intent.action == ACTION_SYNC_SMS) {
            syncTrigger = System.currentTimeMillis()
        }
    }

    companion object {
        const val ACTION_ADD_SPEND = "com.example.savior.ACTION_ADD_SPEND"
        const val ACTION_ADD_CASH = "com.example.savior.ACTION_ADD_CASH"
        const val ACTION_SYNC_SMS = "com.example.savior.ACTION_SYNC_SMS"
        const val EXTRA_TRIGGER_SYNC = "extra_trigger_sync"
        const val EXTRA_SHOW_MANUAL_ADD = "extra_show_manual_add"
        const val EXTRA_OPEN_TRANSACTION_ID = "extra_open_transaction_id"
        const val EXTRA_LEDGER_CATEGORY = "extra_ledger_category"
        const val EXTRA_LEDGER_MONTH = "extra_ledger_month"
        const val EXTRA_SHOW_RECURRING_COMMITMENTS = "extra_show_recurring_commitments"
        const val EXTRA_ASSIGN_CATEGORY_EXPENSE_ID = "extra_assign_category_expense_id"
        const val EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID = "extra_identify_instrument_expense_id"
        const val EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID = "extra_identify_transfer_expense_id"
        const val EXTRA_DUPLICATE_EXPENSE_IDS = "extra_duplicate_expense_ids"
        const val EXTRA_NAVIGATE_TAB = "extra_navigate_tab"
        const val TAB_DASHBOARD = "tab_dashboard"
        const val TAB_ANALYTICS = "tab_analytics"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendTrackerScreen(
    viewModel: ExpenseViewModel,
    manualAddTrigger: Long = 0L,
    syncTrigger: Long = 0L,
    notificationIntent: android.content.Intent? = null,
    onNotificationHandled: (android.content.Intent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // State collected safely with lifecycle
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val availableMonthKeys by viewModel.allMonthKeys.collectAsStateWithLifecycle()
    val currentMonthExpenses by viewModel.currentMonthExpenses.collectAsStateWithLifecycle()
    val filteredExpenses by viewModel.filteredExpenses.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refreshCurrentMonth()
    }

    val monthlySummary by viewModel.monthlyTotalsSummary.collectAsStateWithLifecycle()
    val (monthlyTotal, transfersTotal, spendsTotal, creditCardsTotal, selfTotal) = monthlySummary
    val blacklistedMerchants by viewModel.blacklistedMerchants.collectAsStateWithLifecycle()
    val normalizedBlacklist = remember(blacklistedMerchants) {
        com.example.engine.SpendLedger.normalizeBlacklist(blacklistedMerchants)
    }
    val isBlacklistedLookup = remember(normalizedBlacklist) {
        { merchant: String -> com.example.engine.SpendLedger.isBlacklisted(merchant, normalizedBlacklist) }
    }
    val currentMonthLedgerExpenses = remember(currentMonthExpenses, isBlacklistedLookup) {
        currentMonthExpenses.filterNot { isBlacklistedLookup(it.merchantOrRecipient) }
    }
    val monthlySavings by viewModel.monthlySavings.collectAsStateWithLifecycle()
    val monthlySalary by viewModel.monthlySalary.collectAsStateWithLifecycle()
    val savingsGoal by viewModel.savingsGoal.collectAsStateWithLifecycle()

    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val monthlyBudget by viewModel.monthlyBudget.collectAsStateWithLifecycle()
    val isNotificationActive by viewModel.isPersistentNotificationEnabled.collectAsStateWithLifecycle()
    val hasCompletedInboxScan by viewModel.hasCompletedInboxScan.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val syncFeedback by viewModel.syncFeedback.collectAsStateWithLifecycle()

    val isBiometricLockEnabled by viewModel.isBiometricLockEnabled.collectAsStateWithLifecycle()
    val isPrivacyShieldEnabled by viewModel.isPrivacyShieldEnabled.collectAsStateWithLifecycle()
    val categoryLimits by viewModel.categoryLimits.collectAsStateWithLifecycle()
    val isAppLocked by AppSecurityManager.isLocked.collectAsStateWithLifecycle()
    var biometricErrorMessage by remember { mutableStateOf<String?>(null) }
    var openIncomeTargets by rememberSaveable { mutableStateOf(false) }
    fun openSalarySettings() {
        openIncomeTargets = true
        viewModel.setTab(SavioScreenTab.SETTINGS)
    }
    LaunchedEffect(currentTab) {
        if (currentTab != SavioScreenTab.SETTINGS) openIncomeTargets = false
    }

    var showLaunchSplash by rememberSaveable { mutableStateOf(true) }
    val isVaultLocked = isAppLocked && isBiometricLockEnabled && !AppSecurityManager.isAwaitingActivityResult
    val isBiometricOverlayVisible = isVaultLocked && !showLaunchSplash

    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val selectedAmountRange by viewModel.selectedAmountRange.collectAsStateWithLifecycle()
    val onlyRecurringFilter by viewModel.onlyRecurringFilter.collectAsStateWithLifecycle()
    val isSearchExpanded by viewModel.isSearchExpanded.collectAsStateWithLifecycle()
    val isGlobalSearch by viewModel.isGlobalSearch.collectAsStateWithLifecycle()
    val predictedRecurringBills by viewModel.predictedRecurringBills.collectAsStateWithLifecycle()
    val pendingRecurringCount by viewModel.pendingRecurringCount.collectAsStateWithLifecycle()
    val safeSpendPacing by viewModel.safeSpendPacing.collectAsStateWithLifecycle()

    var selectedMerchantForSheet by remember { mutableStateOf<String?>(null) }
    var showRecurringCommitmentsSheet by remember { mutableStateOf(false) }

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        AppSecurityManager.onActivityResultCompleted()
        val passphrase = viewModel.pendingBackupPassphrase
        if (uri != null && passphrase.isNotEmpty()) {
            coroutineScope.launch {
                try {
                    val outputStream = context.contentResolver.openOutputStream(uri)
                    if (outputStream != null) {
                        val app = context.applicationContext as SpendTrackerApplication
                        val res = DatabaseBackupHelper.createEncryptedBackup(
                            dao = app.database.expenseDao(),
                            preferences = app.preferences,
                            passphrase = passphrase,
                            outputStream = outputStream,
                            ruleDao = app.database.merchantRuleDao(),
                            instrumentRuleDao = app.database.instrumentRuleDao()
                        )
                        if (res.isSuccess) {
                            snackbarHostState.showSnackbar("Vault backup saved (${res.getOrNull()} transactions encrypted).")
                        } else {
                            val error = res.exceptionOrNull()
                            snackbarHostState.showSnackbar(
                                if (error is IllegalArgumentException) error.message ?: "Unable to export this vault."
                                else "Could not create vault backup. Check storage space and try again."
                            )
                        }
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Could not save backup file. Choose another folder and try again.")
                } finally {
                    viewModel.pendingBackupPassphrase = ""
                }
            }
        } else {
            viewModel.pendingBackupPassphrase = ""
        }
    }

    var restoreRemovalPreview by remember {
        mutableStateOf<Pair<List<ExpenseEntity>, kotlinx.coroutines.CompletableDeferred<Boolean>>?>(null)
    }
    val confirmRestoreRemovals: suspend (List<ExpenseEntity>) -> Boolean = { rows ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
            val answer = kotlinx.coroutines.CompletableDeferred<Boolean>()
            restoreRemovalPreview = rows to answer
            try { answer.await() } finally { restoreRemovalPreview = null }
        }
    }
    restoreRemovalPreview?.let { (rows, answer) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { answer.complete(false) },
            title = { Text("Restore and remove ${rows.size} transactions?") },
            text = {
                androidx.compose.foundation.lazy.LazyColumn {
                    items(rows.size) { index ->
                        val row = rows[index]
                        Text("${row.merchantOrRecipient} · ${com.example.util.Formatters.formatCurrency(row.amount, row.currency)} · ${com.example.util.Formatters.formatDate(row.timestamp, "d MMM yyyy")}")
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { answer.complete(true) }) { Text("Restore and remove") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { answer.complete(false) }) { Text("Cancel") } }
        )
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        AppSecurityManager.onActivityResultCompleted()
        val passphrase = viewModel.pendingRestorePassphrase
        if (uri != null && passphrase.isNotEmpty()) {
            coroutineScope.launch {
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val app = context.applicationContext as SpendTrackerApplication
                        val res = DatabaseBackupHelper.restoreEncryptedBackup(
                            inputStream = inputStream,
                            passphrase = passphrase,
                            dao = app.database.expenseDao(),
                            preferences = app.preferences,
                            ruleDao = app.database.merchantRuleDao(),
                            instrumentRuleDao = app.database.instrumentRuleDao(),
                            confirmRemovals = confirmRestoreRemovals
                        )
                        if (res.isSuccess) {
                            viewModel.refreshPreferencesFromStore()
                            app.refreshDisplayAmounts()
                            if (app.preferences.isPersistentNotificationEnabled) {
                                LiveExpenditureNotificationService.updateLiveExpenditure(app)
                            }
                            snackbarHostState.showSnackbar("Restored ${res.getOrNull()} transactions from vault.")
                        } else if (res.exceptionOrNull() !is DatabaseBackupHelper.RestoreCancelled) {
                            val message = if (res.exceptionOrNull() is DatabaseBackupHelper.VaultSaveException) {
                                "Could not save restored data. Check device storage and try again."
                            } else if (res.exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException) {
                                res.exceptionOrNull()?.message.orEmpty()
                            } else "Could not unlock vault. Check your passphrase and file, then try again."
                            snackbarHostState.showSnackbar(message)
                        }
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Could not read backup file. Pick a valid .savior vault and try again.")
                } finally {
                    viewModel.pendingRestorePassphrase = ""
                }
            }
        } else {
            viewModel.pendingRestorePassphrase = ""
        }
    }

    val activity = context as? androidx.fragment.app.FragmentActivity

    LaunchedEffect(isAppLocked, isBiometricLockEnabled, showLaunchSplash) {
        if (!showLaunchSplash && isAppLocked && isBiometricLockEnabled && !AppSecurityManager.isAwaitingActivityResult && activity != null) {
            AppSecurityManager.promptBiometric(
                activity = activity,
                onSuccess = { biometricErrorMessage = null },
                onError = { biometricErrorMessage = it }
            )
        }
    }

    LaunchedEffect(isPrivacyShieldEnabled) {
        if (activity != null) {
            if (isPrivacyShieldEnabled) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    var showTestSmsSheet by remember { mutableStateOf(false) }
    var showManualSms by remember { mutableStateOf(false) }
    var parsedManualSms by remember { mutableStateOf<com.example.sms.ParsedSms?>(null) }
    var showManualAddDialog by remember { mutableStateOf(false) }
    var pendingCurrency by remember { mutableStateOf<String?>(null) }
    var resetRescanMonth by remember { mutableStateOf<String?>(null) }
    var confirmEmptyReset by remember { mutableStateOf(false) }
    var notificationDetailExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var notificationRefundExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var assignCategoryTargetExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var editingInstrumentRule by remember { mutableStateOf<InstrumentRuleEntity?>(null) }
    var identifyTransferTargetExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var duplicateResolutionExpenses by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }
    val selectionMode = remember { mutableStateOf(false) }
    val selectionIds = remember { androidx.compose.runtime.mutableStateMapOf<Long, Unit>() }
    var isSelectionMode by selectionMode
    var analyticsVisibleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkDeleteConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentTab, selectedMonthKey) {
        if (isSelectionMode) {
            isSelectionMode = false
            selectionIds.clear()
        }
    }

    val dashboardSelectableIds = remember(filteredExpenses) {
        filteredExpenses.mapTo(mutableSetOf()) { it.id }
    }
    val selectableIds = if (currentTab == SavioScreenTab.ANALYTICS) analyticsVisibleIds else dashboardSelectableIds
    val toggleSelection: (Long) -> Unit = remember {
        { id ->
            if (selectionIds.remove(id) == null) selectionIds[id] = Unit
        }
    }
    val enterSelection: (Long?) -> Unit = remember {
        { id ->
            selectionMode.value = true
            selectionIds.clear()
            if (id != null) selectionIds[id] = Unit
        }
    }

    LaunchedEffect(selectableIds, currentTab) {
        if (isSelectionMode) {
            val hiddenIds = selectionIds.keys.filterNot { it in selectableIds }
            if (hiddenIds.isNotEmpty()) {
                androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                    hiddenIds.forEach { selectionIds.remove(it) }
                }
            }
            if (selectionIds.isEmpty()) isSelectionMode = false
        }
    }

    BackHandler(enabled = !isVaultLocked && isSelectionMode) {
        isSelectionMode = false
        selectionIds.clear()
    }

    LaunchedEffect(manualAddTrigger, isVaultLocked) {
        if (!isVaultLocked && manualAddTrigger > 0L) {
            showManualAddDialog = true
            viewModel.setTab(SavioScreenTab.DASHBOARD)
        }
    }

    LaunchedEffect(syncTrigger, isVaultLocked) {
        if (!isVaultLocked && syncTrigger > 0L) {
            viewModel.syncSmsInbox()
        }
    }

    LaunchedEffect(notificationIntent, isVaultLocked) {
        val route = notificationIntent ?: return@LaunchedEffect
        if (isVaultLocked) return@LaunchedEffect

        showManualAddDialog = false
        parsedManualSms = null
        assignCategoryTargetExpense = null
        notificationDetailExpense = null
        notificationRefundExpense = null
        editingInstrumentRule = null
        identifyTransferTargetExpense = null
        duplicateResolutionExpenses = emptyList()
        showRecurringCommitmentsSheet = false

        val addSpend = route.action == MainActivity.ACTION_ADD_SPEND || route.getBooleanExtra(EXTRA_SHOW_MANUAL_ADD, false)
        val showAnalytics = route.getStringExtra(EXTRA_NAVIGATE_TAB) == TAB_ANALYTICS ||
            route.getIntExtra("extra_open_tab", -1) == 1 ||
            route.getStringExtra("extra_open_tab") == "ANALYTICS"
        viewModel.setTab(if (showAnalytics && !addSpend) SavioScreenTab.ANALYTICS else SavioScreenTab.DASHBOARD)
        route.getStringExtra(EXTRA_LEDGER_MONTH)?.let(viewModel::selectMonth)

        val expenseRoute = listOf(
            EXTRA_OPEN_TRANSACTION_ID, EXTRA_ASSIGN_CATEGORY_EXPENSE_ID,
            EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID, EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID
        ).firstOrNull(route::hasExtra)
        when {
            addSpend -> showManualAddDialog = true
            route.getBooleanExtra(EXTRA_TRIGGER_SYNC, false) -> viewModel.syncSmsInbox()
            expenseRoute != null -> {
                val id = route.getLongExtra(expenseRoute, -1L)
                val expense = if (id > 0) viewModel.getExpensesByIds(listOf(id))
                    .firstOrNull { !isBlacklistedLookup(it.merchantOrRecipient) } else null
                if (expense != null) {
                    when (expenseRoute) {
                        EXTRA_OPEN_TRANSACTION_ID -> notificationDetailExpense = expense
                        EXTRA_ASSIGN_CATEGORY_EXPENSE_ID -> assignCategoryTargetExpense = expense
                        EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID ->
                            editingInstrumentRule = com.example.util.InstrumentResolver.draftRuleFromExpense(expense)
                        EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID -> identifyTransferTargetExpense = expense
                    }
                }
            }
            route.hasExtra(EXTRA_DUPLICATE_EXPENSE_IDS) -> {
                val ids = route.getLongArrayExtra(EXTRA_DUPLICATE_EXPENSE_IDS)?.toList().orEmpty()
                if (ids.size >= 2) {
                    val visible = viewModel.getExpensesByIds(ids)
                        .filterNot { isBlacklistedLookup(it.merchantOrRecipient) }
                    if (visible.size >= 2) duplicateResolutionExpenses = visible
                }
            }
            route.hasExtra(EXTRA_LEDGER_CATEGORY) -> {
                viewModel.clearAllFilters()
                viewModel.setCategoryFilter(route.getStringExtra(EXTRA_LEDGER_CATEGORY))
            }
            route.getBooleanExtra(EXTRA_SHOW_RECURRING_COMMITMENTS, false) -> {
                showRecurringCommitmentsSheet = true
            }
        }
        onNotificationHandled(route)
    }

    // Check permissions
    fun checkHasSmsPermissions(): Boolean {
        val readGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val receiveGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        return readGranted && receiveGranted
    }

    fun checkHasNotificationPermission(): Boolean {
        val notifications = androidx.core.app.NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return notifications.getNotificationChannel(LiveExpenditureNotificationService.CHANNEL_ID)
            ?.importance != android.app.NotificationManager.IMPORTANCE_NONE
    }

    var hasSmsPermissions by remember { mutableStateOf(checkHasSmsPermissions()) }
    var hasNotificationPermission by remember { mutableStateOf(checkHasNotificationPermission()) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        hasSmsPermissions = checkHasSmsPermissions()
        hasNotificationPermission = checkHasNotificationPermission()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        AppSecurityManager.onActivityResultCompleted()
        hasSmsPermissions = checkHasSmsPermissions()
        hasNotificationPermission = checkHasNotificationPermission()

        if (hasSmsPermissions) {
            viewModel.syncSmsInbox()
        }
        if (hasNotificationPermission && isNotificationActive) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    fun requestRequiredPermissions() {
        val perms = mutableListOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        AppSecurityManager.markAwaitingActivityResult()
        try {
            permissionsLauncher.launch(perms.toTypedArray())
        } catch (e: Exception) {
            AppSecurityManager.onActivityResultCompleted()
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Could not open permission prompt. Grant SMS access in Android Settings.")
            }
        }
    }

    // React to feedback events
    LaunchedEffect(syncFeedback) {
        syncFeedback?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.clearFeedback()
        }
    }

    // Sync status bar icon luminance with the split-canvas top surface:
    // dark Banknote Forest on Splash, Privacy Unlock, Dashboard, and Settings -> light (white) status icons; Warm Ivory elsewhere -> dark status icons.
    val localView = androidx.compose.ui.platform.LocalView.current
    val isDarkTopSurface = currentTab == SavioScreenTab.DASHBOARD || currentTab == SavioScreenTab.SETTINGS
    val isDarkSystem = androidx.compose.foundation.isSystemInDarkTheme()
    val currentThemeModeForBars by viewModel.themeMode.collectAsStateWithLifecycle()
    val isAppDark = when (currentThemeModeForBars) {
        com.example.ui.theme.SavioThemeMode.SYSTEM -> isDarkSystem
        com.example.ui.theme.SavioThemeMode.DARK -> true
        com.example.ui.theme.SavioThemeMode.LIGHT -> false
    }
    androidx.compose.runtime.SideEffect {
        val window = (context as? android.app.Activity)?.window
        if (window != null && !localView.isInEditMode) {
            val controller = androidx.core.view.WindowCompat.getInsetsController(window, localView)
            controller.isAppearanceLightStatusBars =
                !isAppDark && !showLaunchSplash && !isBiometricOverlayVisible && !isDarkTopSurface
            controller.isAppearanceLightNavigationBars =
                !isAppDark && !showLaunchSplash && !isBiometricOverlayVisible
        }
    }

    var legacyRefundToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }
    var legacyRefundPurchases by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }

    fun deleteTransactions(ids: List<Long>, purchase: ExpenseEntity? = null) {
        viewModel.deleteExpenses(ids, purchase) { deleted ->
            if (deleted.isNotEmpty()) {
                coroutineScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = if (deleted.size == 1) "Transaction deleted" else "Deleted ${deleted.size} transactions",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.restoreExpenses(deleted)
                }
            }
        }
    }

    legacyRefundToDelete?.let { refund ->
        com.example.ui.components.SettingsActionSheetScaffold(
            title = "Choose the refunded purchase",
            subtitle = "Deleting this refund also removes its adjustment from the purchase.",
            onDismiss = { legacyRefundToDelete = null },
            sheetTestTag = "choose_refunded_purchase"
        ) {
            if (legacyRefundPurchases.isEmpty()) {
                Text("No purchase with a matching refund adjustment was found.")
            }
            for (purchase in legacyRefundPurchases) {
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        legacyRefundToDelete = null
                        deleteTransactions(listOf(refund.id), purchase)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("${purchase.merchantOrRecipient} · ${purchase.currency}${purchase.amount} · " +
                        com.example.util.Formatters.formatDate(purchase.timestamp, "d MMM yyyy") +
                        purchase.accountInfo.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty())
                }
            }
        }
    }

    // Shared TransactionItemCard callbacks across Dashboard and Analytics so neither tab drifts
    val sharedCardActions = remember(viewModel, coroutineScope, snackbarHostState) {
        TransactionCardActions(
            onDelete = { expenseId ->
                viewModel.getExpensesByIds(listOf(expenseId)) { deletedItems ->
                    val refund = deletedItems.singleOrNull()
                    if (refund != null && refund.isRefundOrReversal && refund.isExcluded && refund.refundPurchaseId == null) {
                        viewModel.getLegacyRefundPurchases(refund) { purchases ->
                            legacyRefundPurchases = purchases
                            legacyRefundToDelete = refund
                        }
                    } else {
                        deleteTransactions(listOf(expenseId))
                    }
                }
            },
            onAssignCategory = { target -> assignCategoryTargetExpense = target },
            onToggleBlacklist = { merchant -> viewModel.toggleBlacklistMerchant(merchant) },
            onToggleExclude = { id, isEx -> viewModel.toggleExcludeExpense(id, isEx) },
            onToggleRecurring = { id, isRec -> viewModel.toggleRecurring(id, isRec) },
            onOpenMerchantSheet = { merchant -> selectedMerchantForSheet = merchant },
            onEditMerchant = { id, newName -> viewModel.updateMerchantName(id, newName) },
            onUpdateRefundSettlement = { id, amount -> viewModel.updateRefundSettlement(id, amount) },
            onIdentifyTransfer = { target -> identifyTransferTargetExpense = target },
            onAddInstrument = { target ->
                editingInstrumentRule = com.example.util.InstrumentResolver.draftRuleFromExpense(target)
            }
        )
    }

    // Gesture back navigation: Swipe-back navigates to the main Dashboard instead of closing the app
    BackHandler(enabled = !isVaultLocked && currentTab != SavioScreenTab.DASHBOARD && !isSelectionMode) {
        viewModel.setTab(SavioScreenTab.DASHBOARD)
    }

    val isExpandedWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600

    // Do not compose financial screens, child modals, or accessibility nodes while the vault is locked
    if (!isVaultLocked) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .displayCutoutPadding(),
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val barContainerColor = if (isDarkTopSurface) com.example.ui.theme.SavioForestBg else MaterialTheme.colorScheme.background
            val barTextColor = if (isDarkTopSurface) com.example.ui.theme.SavioForestInk else MaterialTheme.colorScheme.onBackground
            val barAccentColor = if (isDarkTopSurface) com.example.ui.theme.SavioPistachio else MaterialTheme.colorScheme.primary

            CenterAlignedTopAppBar(
                navigationIcon = {
                    if (currentTab == SavioScreenTab.SETTINGS) {
                        IconButton(
                            onClick = { viewModel.setTab(SavioScreenTab.DASHBOARD) },
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = barTextColor
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = barTextColor,
                                    fontFamily = com.example.ui.theme.SavioDisplayFont,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    letterSpacing = (-0.4).sp
                                )
                            ) {
                                append("Savio")
                            }
                            withStyle(
                                SpanStyle(
                                    color = barAccentColor,
                                    fontFamily = com.example.ui.theme.SavioDisplayFont,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    letterSpacing = (-0.4).sp
                                )
                            ) {
                                append("₹")
                            }
                        },
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        modifier = Modifier.clickable {
                            if (currentTab == SavioScreenTab.SETTINGS) {
                                viewModel.setTab(SavioScreenTab.DASHBOARD)
                            }
                        }
                    )
                },
                actions = {
                    // Test SMS simulator button (debug builds only so production users cannot inject sample entries)
                    if (com.example.BuildConfig.DEBUG) {
                        IconButton(
                            onClick = { showTestSmsSheet = true },
                            modifier = Modifier.testTag("open_test_sms_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Test SMS Simulator",
                                tint = barAccentColor
                            )
                        }
                    }

                    // Settings Button in header (hidden when already on Settings; Back lives in navigationIcon)
                    if (currentTab != SavioScreenTab.SETTINGS) {
                        IconButton(
                            onClick = { viewModel.setTab(SavioScreenTab.SETTINGS) },
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = barTextColor
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = barContainerColor
                )
            )
        },
        bottomBar = {
            Column {
                if (!isVaultLocked && (currentTab == SavioScreenTab.DASHBOARD || currentTab == SavioScreenTab.ANALYTICS) && isSelectionMode) {
                    val allSelected = selectableIds.isNotEmpty() &&
                        selectionIds.size == selectableIds.size && selectableIds.all(selectionIds::containsKey)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = GlassCardBg,
                        border = BorderStroke(1.dp, SavioEmeraldBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("bulk_selection_bar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectionIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = SavioSlateDark,
                                modifier = Modifier.weight(1f).padding(start = 4.dp)
                            )
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                                        selectionIds.clear()
                                        if (!allSelected) selectionIds.putAll(selectableIds.associateWith { Unit })
                                    }
                                },
                                enabled = selectableIds.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text(if (allSelected) "Clear" else "Select All") }
                            androidx.compose.material3.TextButton(
                                onClick = { showBulkDeleteConfirmDialog = true },
                                enabled = selectionIds.isNotEmpty(),
                                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                                    contentColor = SavioSpendRose
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("Delete") }
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    isSelectionMode = false
                                    selectionIds.clear()
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("Done") }
                        }
                    }
                }
                if (!isExpandedWidth) {
                    SavioFloatingBottomBar(
                        currentTab = currentTab,
                        onSelectTab = { viewModel.setTab(it) },
                        onAddTransaction = { showManualAddDialog = true },
                        onParseSms = { showManualSms = true }
                    )
                }
            }
        }
    ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize()) {
            if (isExpandedWidth) {
                val railColors = NavigationRailItemDefaults.colors(
                    selectedIconColor = SavioAccentText,
                    selectedTextColor = SavioAccentText,
                    indicatorColor = SavioEmeraldContainer,
                    unselectedIconColor = SavioSlateMuted,
                    unselectedTextColor = SavioSlateMuted
                )
                androidx.compose.material3.NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding()),
                    header = {
                        com.example.ui.components.AddActionMenu(
                            onAddTransaction = { showManualAddDialog = true },
                            onParseSms = { showManualSms = true }
                        ) { openMenu ->
                            androidx.compose.material3.FloatingActionButton(
                                onClick = openMenu,
                                containerColor = SavioEmerald,
                                contentColor = com.example.ui.theme.SavioOnAccent,
                                modifier = Modifier.testTag("open_manual_add_fab")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add")
                            }
                        }
                    }
                ) {
                    androidx.compose.material3.NavigationRailItem(
                        colors = railColors,
                        selected = currentTab == SavioScreenTab.DASHBOARD,
                        onClick = { viewModel.setTab(SavioScreenTab.DASHBOARD) },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = "Ledger") },
                        label = { Text("Ledger") }
                    )
                    androidx.compose.material3.NavigationRailItem(
                        colors = railColors,
                        selected = currentTab == SavioScreenTab.ANALYTICS,
                        onClick = { viewModel.setTab(SavioScreenTab.ANALYTICS) },
                        icon = { Icon(Icons.Default.Insights, contentDescription = "Analytics") },
                        label = { Text("Analytics") }
                    )
                    androidx.compose.material3.NavigationRailItem(
                        colors = railColors,
                        selected = currentTab == SavioScreenTab.SETTINGS,
                        onClick = { viewModel.setTab(SavioScreenTab.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                val maxContentWidth = if (currentTab == SavioScreenTab.ANALYTICS) 960.dp else 720.dp
                val contentWidthMod = if (isExpandedWidth) Modifier.widthIn(max = maxContentWidth) else Modifier.fillMaxWidth()
                Box(modifier = contentWidthMod.fillMaxHeight()) {
        // Main view content switched by tab - cleanly below top app bar without overlap!
        when (currentTab) {
            SavioScreenTab.SETTINGS -> {
                val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
                val merchantRules by viewModel.merchantRules.collectAsStateWithLifecycle()
                val openRouterApiKey by viewModel.openRouterApiKey.collectAsStateWithLifecycle()
                val aiEngineTier by viewModel.aiEngineTier.collectAsStateWithLifecycle()
                val onDeviceAiEnabled by viewModel.onDeviceAiEnabled.collectAsStateWithLifecycle()
                val categoryLimits by viewModel.categoryLimits.collectAsStateWithLifecycle()
                val lockTimeoutSeconds by viewModel.lockTimeoutSeconds.collectAsStateWithLifecycle()
                val isVelocityAlertsEnabled by viewModel.isVelocityAlertsEnabled.collectAsStateWithLifecycle()
                val isAnomalyAlertsEnabled by viewModel.isAnomalyAlertsEnabled.collectAsStateWithLifecycle()
                val isWeeklyDigestEnabled by viewModel.isWeeklyDigestEnabled.collectAsStateWithLifecycle()
                val trailingMedianSpend by viewModel.trailingMedianSpend.collectAsStateWithLifecycle()
                val instrumentRules by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
                val currentThemeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    SettingsScreen(
                        openIncomeTargets = openIncomeTargets,
                        onIncomeTargetsOpened = { openIncomeTargets = false },
                        currentCurrency = currency,
                        currentThemeMode = currentThemeMode,
                        onUpdateThemeMode = { viewModel.setThemeMode(it) },
                        bottomContentPadding = innerPadding.calculateBottomPadding() + 20.dp,
                        currentSalary = monthlySalary,
                        currentSavingsGoal = savingsGoal,
                        currentBudget = monthlyBudget,
                        currentApiKey = openRouterApiKey,
                        aiEngineTier = aiEngineTier,
                        onDeviceAiEnabled = onDeviceAiEnabled,
                        isOnDeviceAiSupported = com.example.ai.AiCoreCategorizer.isSupportedDevice(context),
                        onToggleOnDeviceAi = { viewModel.toggleOnDeviceAi(it) },
                        categoryLimits = categoryLimits,
                        blacklistedMerchants = blacklistedMerchants,
                        isNotificationActive = isNotificationActive,
                        onUpdateCurrency = { if (it != currency) pendingCurrency = it },
                        onUpdateSalary = { viewModel.updateSalary(it) },
                        onUpdateSavingsGoal = { viewModel.updateSavingsGoal(it) },
                        onUpdateBudget = { viewModel.updateBudget(it) },
                        onUpdateApiKey = { viewModel.updateApiKey(it) },
                        onUpdateCategoryLimits = { viewModel.updateCategoryLimits(it) },
                        onAddBlacklistedMerchant = { viewModel.blacklistMerchant(it) },
                        onRemoveBlacklistedMerchant = { viewModel.unblacklistMerchant(it) },
                        onToggleNotification = { viewModel.togglePersistentNotification(it) },
                        onClearAll = { viewModel.clearAll() },
                        onRemoveSampleExpenses = { viewModel.deleteExpenses(it) },
                        onNavigateBack = { viewModel.setTab(SavioScreenTab.DASHBOARD) },
                        allExpenses = allExpenses,
                        isBiometricLockEnabled = isBiometricLockEnabled,
                        onToggleBiometricLock = { viewModel.setBiometricLockEnabled(it) },
                        isPrivacyShieldEnabled = isPrivacyShieldEnabled,
                        onTogglePrivacyShield = { viewModel.setPrivacyShieldEnabled(it) },
                        lockTimeoutSeconds = lockTimeoutSeconds,
                        onUpdateLockTimeout = { viewModel.setLockTimeoutSeconds(it) },
                        merchantRules = merchantRules,
                        onAddMerchantRule = { pattern, cat, alias -> viewModel.addMerchantRule(pattern, cat, alias) },
                        onDeleteMerchantRule = { id -> viewModel.deleteMerchantRule(id) },
                        instrumentRules = instrumentRules,
                        onEditInstrumentRule = { rule -> editingInstrumentRule = rule },
                        onDeleteInstrumentRule = { id -> viewModel.deleteInstrumentRule(id) },
                        isVelocityAlertsEnabled = isVelocityAlertsEnabled,
                        onToggleVelocityAlerts = { viewModel.toggleVelocityAlerts(it) },
                        isAnomalyAlertsEnabled = isAnomalyAlertsEnabled,
                        onToggleAnomalyAlerts = { viewModel.toggleAnomalyAlerts(it) },
                        isWeeklyDigestEnabled = isWeeklyDigestEnabled,
                        onToggleWeeklyDigest = { viewModel.toggleWeeklyDigest(it) },
                        trailingMedianSpend = trailingMedianSpend,
                        onTriggerBackupExport = { passphrase ->
                            viewModel.pendingBackupPassphrase = passphrase
                            AppSecurityManager.markAwaitingActivityResult()
                            try {
                                exportBackupLauncher.launch(DatabaseBackupHelper.generateDefaultFileName())
                            } catch (e: Exception) {
                                AppSecurityManager.onActivityResultCompleted()
                                viewModel.pendingBackupPassphrase = ""
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Could not open file picker. Check device file manager and try again.")
                                }
                            }
                        },
                        onTriggerBackupRestore = { passphrase ->
                            viewModel.pendingRestorePassphrase = passphrase
                            AppSecurityManager.markAwaitingActivityResult()
                            try {
                                restoreBackupLauncher.launch(arrayOf("*/*"))
                            } catch (e: Exception) {
                                AppSecurityManager.onActivityResultCompleted()
                                viewModel.pendingRestorePassphrase = ""
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Could not open file picker. Check device file manager and try again.")
                                }
                            }
                        },
                        onCreateSnapshot = {
                            coroutineScope.launch {
                                val app = context.applicationContext as SpendTrackerApplication
                                val res = DatabaseBackupHelper.createLocalRollingSnapshot(
                                    context = context,
                                    dao = app.database.expenseDao(),
                                    preferences = app.preferences,
                                    ruleDao = app.database.merchantRuleDao(),
                                    instrumentRuleDao = app.database.instrumentRuleDao()
                                )
                                if (res.isSuccess) {
                                    snackbarHostState.showSnackbar("Local snapshot saved.")
                                } else {
                                    snackbarHostState.showSnackbar("Could not create local snapshot. Check storage space and try again.")
                                }
                            }
                        },
                        legacySnapshotNeedsPassphrase = { DatabaseBackupHelper.legacySnapshotNeedsPassphrase(context) },
                        onRestoreSnapshot = { passphrase ->
                            coroutineScope.launch {
                                val app = context.applicationContext as SpendTrackerApplication
                                val res = DatabaseBackupHelper.restoreLatestLocalSnapshot(
                                    context = context,
                                    dao = app.database.expenseDao(),
                                    preferences = app.preferences,
                                    ruleDao = app.database.merchantRuleDao(),
                                    passphrase = passphrase,
                                    instrumentRuleDao = app.database.instrumentRuleDao(),
                                    confirmRemovals = confirmRestoreRemovals
                                )
                                if (res.isSuccess) {
                                    viewModel.refreshPreferencesFromStore()
                                    app.refreshDisplayAmounts()
                                    if (app.preferences.isPersistentNotificationEnabled) {
                                        LiveExpenditureNotificationService.updateLiveExpenditure(app)
                                    }
                                    val restored = res.getOrThrow()
                                    val date = com.example.util.Formatters.formatDate(restored.timestamp, "d MMM yyyy")
                                    snackbarHostState.showSnackbar("Restored ${restored.transactionCount} transactions from the snapshot dated $date.")
                                } else if (res.exceptionOrNull() !is DatabaseBackupHelper.RestoreCancelled) {
                                    snackbarHostState.showSnackbar("Could not restore local snapshot. Exported .savior vaults can still be restored.")
                                }
                            }
                        }
                    )
                }
            }

            SavioScreenTab.ANALYTICS -> {
                val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
                val last12MonthsAnalytics by viewModel.last12MonthsAnalytics.collectAsStateWithLifecycle()
                val dailyBurnDownData by viewModel.dailyBurnDownData.collectAsStateWithLifecycle()
                val instrumentSummaries by viewModel.instrumentSummaries.collectAsStateWithLifecycle()
                val instrumentRules by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
                val selectedAccountFilter by viewModel.selectedAccountFilter.collectAsStateWithLifecycle()
                val registeredInstrumentNames = remember(instrumentRules) {
                    instrumentRules.map { it.canonicalName }.toSet()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    CalendarAnalyticsTab(
                        currency = currency,
                        selectionMode = selectionMode,
                        selectionIds = selectionIds,
                        onDisplayedExpensesChanged = { analyticsVisibleIds = it },
                        onToggleSelection = toggleSelection,
                        onEnterSelection = enterSelection,
                        monthlySalary = monthlySalary,
                        savingsGoal = savingsGoal,
                        selectedMonthKey = selectedMonthKey,
                        last12Months = last12MonthsAnalytics,
                        currentMonthExpenses = currentMonthExpenses,
                        allExpenses = allExpenses,
                        burnDownData = dailyBurnDownData,
                        instruments = instrumentSummaries,
                        instrumentRules = instrumentRules,
                        selectedAccount = selectedAccountFilter,
                        onSelectAccount = { viewModel.selectAccountFilter(it) },
                        onEditInstrument = { accountInfo ->
                            val cleanSuffix = com.example.util.InstrumentResolver.extractSuffix(accountInfo) ?: ""
                            val existing = instrumentRules.find {
                                it.canonicalName.equals(accountInfo, ignoreCase = true) ||
                                (cleanSuffix.isNotBlank() && it.last4.equals(cleanSuffix, ignoreCase = true))
                            }
                            if (existing != null) {
                                editingInstrumentRule = existing
                            } else {
                                editingInstrumentRule = com.example.util.InstrumentResolver.draftRuleFromAccountInfo(accountInfo)
                            }
                        },
                        registeredInstrumentNames = registeredInstrumentNames,
                        onSelectMonth = { viewModel.selectMonth(it) },
                        onSetSalary = ::openSalarySettings,
                        onAddTransaction = { showManualAddDialog = true },
                        onNavigateToDashboard = { viewModel.setTab(SavioScreenTab.DASHBOARD) },
                        onDeleteMonth = { viewModel.deleteMonthData(it) },
                        cardActions = sharedCardActions,
                        isBlacklistedMerchant = isBlacklistedLookup
                    )
                }
            }

            SavioScreenTab.DASHBOARD -> {
                val allInstrumentRulesForDashboard by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
                val firstUnknownTransfer = remember(currentMonthLedgerExpenses) {
                    currentMonthLedgerExpenses.firstOrNull {
                        com.example.sms.SmsParser.isUnknownAccountTransfer(it)
                    }
                }
                val firstUnregisteredInstrument = remember(currentMonthLedgerExpenses, allInstrumentRulesForDashboard) {
                    currentMonthLedgerExpenses.firstOrNull {
                        com.example.util.InstrumentResolver.isUnidentified(it, allInstrumentRulesForDashboard)
                    }
                }
                val queuedActionLabel = remember(firstUnknownTransfer, firstUnregisteredInstrument) {
                    when {
                        firstUnknownTransfer != null -> "Transfer"
                        firstUnregisteredInstrument != null -> {
                            val sfx = com.example.util.InstrumentResolver.extractSuffix(
                                firstUnregisteredInstrument.accountInfo,
                                firstUnregisteredInstrument.rawBody
                            )
                            if (!sfx.isNullOrBlank()) "••$sfx" else "Card"
                        }
                        else -> null
                    }
                }

                val flatDashboardEntries = remember(filteredExpenses, normalizedBlacklist) {
                    flattenLedgerGroups(
                        groupExpensesByDate(filteredExpenses) { merchant ->
                            com.example.engine.SpendLedger.isBlacklisted(merchant, normalizedBlacklist)
                        }
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .background(GlassBackground),
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 16.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Split-Canvas Deep Banknote Forest Top Half + 28dp Rising Warm Ivory Sheet Lip
                    item(key = "forest_split_hero", contentType = "hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp)
                                .background(com.example.ui.theme.SavioForestBg)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                                    .padding(top = 4.dp, bottom = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                MonthSelector(
                                    selectedMonthKey = selectedMonthKey,
                                    availableMonthKeys = availableMonthKeys,
                                    onSelectMonth = { viewModel.selectMonth(it) },
                                    onForestSurface = true
                                )

                                if (monthlySummary.pendingCount > 0) {
                                    Text(
                                        "Subtotal · ${monthlySummary.pendingCount} pending conversion",
                                        color = com.example.ui.theme.SavioOnAccent,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                ExpenditureHeroCard(
                                    monthDisplay = ExpenseEntity.formatMonthDisplay(selectedMonthKey),
                                    totalExpenditure = monthlyTotal,
                                    transfersTotal = transfersTotal,
                                    spendsTotal = spendsTotal,
                                    creditCardsTotal = creditCardsTotal,
                                    selfTotal = selfTotal,
                                    currency = currency,
                                    monthlySalary = monthlySalary,
                                    monthlySavings = monthlySavings,
                                    savingsGoal = savingsGoal,
                                    monthlyBudget = monthlyBudget,
                                    isNotificationActive = isNotificationActive,
                                    onToggleNotification = { viewModel.togglePersistentNotification(it) },
                                    notificationsAllowed = hasNotificationPermission,
                                    onSetSalary = ::openSalarySettings,
                                    safeSpendPacing = safeSpendPacing,
                                    upcomingCommitmentsCount = predictedRecurringBills.count { !it.isPaidThisMonth },
                                    onUpcomingCommitmentsClick = { showRecurringCommitmentsSheet = true },
                                    queuedActionLabel = queuedActionLabel,
                                    onQueuedActionClick = {
                                        if (firstUnknownTransfer != null) {
                                            identifyTransferTargetExpense = firstUnknownTransfer
                                        } else if (firstUnregisteredInstrument != null) {
                                            editingInstrumentRule = com.example.util.InstrumentResolver.draftRuleFromExpense(firstUnregisteredInstrument)
                                        }
                                    }
                                )
                            }

                            // 28dp Warm Ivory Ledger Sheet Curve rising cleanly out of Forest
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                                    .background(GlassBackground)
                            )
                        }
                    }

                    // AI Category Spend Breakup Pie Chart & Limits Card
                    item(key = "spend_breakup_pie", contentType = "pie_chart") {
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            SpendBreakupPieChartCard(
                                expenses = currentMonthExpenses.filter { it.hasDisplayAmount(currency) },
                                currency = currency,
                                categoryLimits = categoryLimits,
                                blacklistedMerchants = blacklistedMerchants,
                                monthlyTotal = monthlyTotal,
                                selectedCategory = selectedCategoryFilter,
                                onCategoryClick = { categoryName ->
                                    viewModel.setCategoryFilter(categoryName.ifBlank { null })
                                },
                                onSetCategoryLimit = { category, limit ->
                                    viewModel.setCategoryLimit(category, limit)
                                }
                            )
                        }
                    }

                    // Permissions & Inbox Sync Banner
                    item(key = "permissions_banner", contentType = "banner") {
                        Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                            PermissionsBanner(
                                hasSmsPermissions = hasSmsPermissions,
                                hasNotificationPermission = hasNotificationPermission,
                                isSyncing = isSyncing,
                                onRequestPermissions = { requestRequiredPermissions() },
                                onSyncInbox = { viewModel.syncSmsInbox() },
                                onResetAndRescan = {
                                    confirmEmptyReset = false
                                    resetRescanMonth = selectedMonthKey
                                }
                            )
                        }
                    }

                    // In-Memory Search & Multi-Parametric Filter Bar
                    item(key = "search_filter_bar", contentType = "search_bar") {
                        SearchFilterBar(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { viewModel.setSearchQuery(it) },
                            isSearchExpanded = isSearchExpanded,
                            onToggleSearchExpanded = { viewModel.setSearchExpanded(it) },
                            selectedCategory = selectedCategoryFilter,
                            onSelectCategory = { viewModel.setCategoryFilter(it) },
                            availableCategories = OpenRouterCategorizer.KNOWN_CATEGORIES,
                            selectedAmountRange = selectedAmountRange,
                            onSelectAmountRange = { viewModel.setAmountRange(it) },
                            onlyRecurring = onlyRecurringFilter,
                            onToggleOnlyRecurring = { viewModel.setOnlyRecurringFilter(it) },
                            isGlobalSearch = isGlobalSearch,
                            onToggleGlobalSearch = { viewModel.toggleGlobalSearch(it) },
                            onClearAllFilters = { viewModel.clearAllFilters() },
                            currency = currency,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        )
                    }

                    // Transaction Type Filters (All, Spends, Transfers, Credit Cards, Self)
                    item(key = "type_filter_chips", contentType = "filter_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpenseFilter.entries.forEach { filter ->
                                val isSelected = selectedFilter == filter
                                val filterColor = when (filter) {
                                    ExpenseFilter.ALL -> SavioEmerald
                                    ExpenseFilter.SPENDS -> SavioSpendRose
                                    ExpenseFilter.TRANSFERS -> SavioTransferIndigo
                                    ExpenseFilter.CREDIT_CARDS -> com.example.ui.theme.SavioCreditViolet
                                    ExpenseFilter.SELF -> com.example.ui.theme.SavioAccentText
                                }

                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.setFilter(filter) },
                                    label = {
                                        Text(
                                            text = filter.label,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    shape = RoundedCornerShape(20.dp),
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
                                    modifier = Modifier.testTag("filter_${filter.name}")
                                )
                            }
                        }
                    }

                    // Transaction List Header
                    item(key = "tx_list_header", contentType = "list_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isGlobalSearch) "All-Time Results (${filteredExpenses.size})" else "Transactions (${filteredExpenses.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = SavioSlateDark
                                )
                                if (isGlobalSearch) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SavioEmeraldContainer,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioEmeraldBorder)
                                    ) {
                                        Text(
                                            text = "ALL-TIME",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                                            color = com.example.ui.theme.SavioAccentText,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (filteredExpenses.isNotEmpty() && !isSelectionMode) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = GlassCardBg,
                                        border = BorderStroke(1.dp, GlassCardBorder),
                                        modifier = Modifier.clickable { isSelectionMode = true }
                                    ) {
                                        Text(
                                            text = "Select",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = SavioSlateDark,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        isGlobalSearch -> "All months"
                                        !hasSmsPermissions -> "SMS access needed"
                                        isSyncing -> "Syncing…"
                                        hasCompletedInboxScan -> "SMS synced"
                                        else -> "Not synced yet"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SavioSlateMuted
                                )
                            }
                        }
                    }

                    // Empty State
                    if (filteredExpenses.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = GlassCardBg),
                                border = BorderStroke(1.dp, GlassCardBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = SavioSlateMuted,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val hasActiveSearchOrFilters = searchQuery.isNotEmpty() ||
                                        selectedFilter != ExpenseFilter.ALL ||
                                        selectedCategoryFilter != null ||
                                        selectedAmountRange != com.example.ui.AmountRange.ALL ||
                                        onlyRecurringFilter
                                    Text(
                                        text = if (hasActiveSearchOrFilters) "No matching transactions found"
                                        else "No transactions this month",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = SavioSlateDark
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (hasActiveSearchOrFilters) {
                                            "Try clearing your search query or active filters."
                                        } else {
                                            "Incoming bank messages will appear here live, or add one manually."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SavioSlateMuted
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    if (hasActiveSearchOrFilters) {
                                        androidx.compose.material3.OutlinedButton(
                                            onClick = {
                                                viewModel.setSearchQuery("")
                                                viewModel.setFilter(ExpenseFilter.ALL)
                                                viewModel.clearAllFilters()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(
                                                text = "Reset Filters",
                                                fontWeight = FontWeight.Bold,
                                                color = com.example.ui.theme.SavioAccentText
                                            )
                                        }
                                    } else {
                                        androidx.compose.material3.Button(
                                            onClick = { showManualAddDialog = true },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                                containerColor = SavioEmerald,
                                                contentColor = com.example.ui.theme.SavioOnAccent
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Add Transaction", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Transaction Items
                        items(
                            items = flatDashboardEntries,
                            key = { it.stableKey },
                            contentType = { if (it is LedgerFlatEntry.Header) "date_header" else "expense_row" }
                        ) { entry ->
                            when (entry) {
                                is LedgerFlatEntry.Header -> {
                                    LedgerDateHeader(
                                        label = entry.label,
                                        netSpend = entry.netSpend,
                                        currency = currency,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                                is LedgerFlatEntry.RowItem -> {
                                    val expense = entry.expense
                                    val isUnregisteredInstrument = remember(expense.id, expense.accountInfo, allInstrumentRulesForDashboard) {
                                        com.example.util.InstrumentResolver.isUnidentified(expense, allInstrumentRulesForDashboard)
                                    }
                                    val isRowBlacklisted = remember(expense.merchantOrRecipient, normalizedBlacklist) {
                                        com.example.engine.SpendLedger.isBlacklisted(expense.merchantOrRecipient, normalizedBlacklist)
                                    }
                                    SelectableLedgerRow(selectionMode, selectionIds, expense.id) { selecting, selected ->
                                        LedgerGroupedRow(
                                            isFirstInGroup = entry.isFirstInGroup,
                                            isLastInGroup = entry.isLastInGroup,
                                            isSelected = selected,
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        ) {
                                            TransactionItemCard(
                                                expense = expense,
                                                currency = currency,
                                                isBlacklisted = isRowBlacklisted,
                                                isSelectionMode = selecting,
                                                isSelected = selected,
                                                onToggleSelect = { toggleSelection(expense.id) },
                                                onEnterSelectionMode = { enterSelection(expense.id) },
                                                actions = sharedCardActions,
                                                isInstrumentUnregistered = isUnregisteredInstrument,
                                                inGroupedSheet = true
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Footer Spacer so items aren't covered by bottom bar
                    item {
                        Spacer(modifier = Modifier.height(80.dp))
                    }
                }
            }
        }
            }
            }
        }
    }
    }

    // Gate all separate-window Compose modals/dialogs behind !isVaultLocked so they can never render above BiometricLockOverlay
    if (!isVaultLocked) {
    // Test SMS Simulator Bottom Sheet
    if (showTestSmsSheet) {
        TestSmsBottomSheet(
            onDismiss = { showTestSmsSheet = false },
            onParseAndAdd = { body, sender ->
                viewModel.parseAndAddMessage(body, sender)
            },
            onSimulateSample = { sample ->
                viewModel.simulateSample(sample)
            }
        )
    }

    if (showManualSms) {
        val instruments by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
        com.example.ui.components.ManualSmsSheet(
            currency = currency,
            instruments = instruments.map { it.canonicalName }.distinct(),
            parse = viewModel::previewManualSms,
            onDismiss = { showManualSms = false },
            onReview = {
                parsedManualSms = it
                showManualSms = false
                showManualAddDialog = true
            }
        )
    }

    // Manual Add Expense Dialog (triggered from bottom overshoot FAB or notification action)
    if (showManualAddDialog) {
        ManualAddExpenseDialog(
            currency = parsedManualSms?.currency?.ifBlank { currency } ?: currency,
            parsed = parsedManualSms,
            onAddExpense = { amount, merchant, category, type, accountInfo ->
                viewModel.addManualExpense(
                    amount = amount,
                    merchant = merchant,
                    category = category,
                    type = type,
                    accountInfo = accountInfo,
                    parsed = parsedManualSms
                )
                parsedManualSms = null
                showManualAddDialog = false
            },
            onDismiss = {
                parsedManualSms = null
                showManualAddDialog = false
            }
        )
    }

    notificationDetailExpense?.let { target ->
        val ledger by viewModel.allExpenses.collectAsStateWithLifecycle()
        val rules by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
        val expense = ledger.firstOrNull { it.id == target.id } ?: target
        TransactionDetailActionsSheet(
            expense = expense,
            currency = currency,
            isBlacklisted = isBlacklistedLookup(expense.merchantOrRecipient),
            isInstrumentUnregistered = com.example.util.InstrumentResolver.isUnidentified(expense, rules),
            actions = sharedCardActions,
            onDismiss = { notificationDetailExpense = null },
            onOpenRefundSettlement = { notificationRefundExpense = expense }
        )
    }

    notificationRefundExpense?.let { expense ->
        com.example.ui.components.RefundSettlementDialog(
            expense = expense,
            currency = currency,
            onDismiss = { notificationRefundExpense = null },
            onConfirmSettlement = { amount -> sharedCardActions.onUpdateRefundSettlement?.invoke(expense.id, amount) }
        )
    }

    // Assign Category Dialog
    assignCategoryTargetExpense?.let { targetExpense ->
        AssignCategoryDialog(
            expense = targetExpense,
            currency = currency,
            onAssign = { id, newCategory, alias, saveAsRule ->
                viewModel.assignCategory(id, newCategory, alias, saveAsRule)
                assignCategoryTargetExpense = null
            },
            onDismiss = { assignCategoryTargetExpense = null }
        )
    }

    // Native Merchant Intelligence & Drilldown Sheet
    selectedMerchantForSheet?.takeUnless(isBlacklistedLookup)?.let { merchant ->
        val allExpensesForSheet by viewModel.allExpenses.collectAsStateWithLifecycle()
        val merchantExpenses = remember(merchant, allExpensesForSheet) {
            allExpensesForSheet.filter { it.merchantOrRecipient.equals(merchant, ignoreCase = true) }
        }
        MerchantDetailSheet(
            merchantName = merchant,
            currency = currency,
            isBlacklisted = viewModel.isBlacklistedMerchant(merchant, blacklistedMerchants),
            expenses = merchantExpenses,
            onDismiss = { selectedMerchantForSheet = null },
            onToggleBlacklist = {
                selectedMerchantForSheet = null
                viewModel.blacklistMerchant(it)
            },
            onToggleRecurring = { m, isRec -> viewModel.toggleRecurringForMerchant(m, isRec) }
        )
    }

    // Interactive Subscription Radar & Recurring Commitments Sheet
    if (showRecurringCommitmentsSheet) {
        RecurringCommitmentsSheet(
            bills = predictedRecurringBills,
            currency = currency,
            pendingCount = pendingRecurringCount,
            currentMonthExpenses = currentMonthLedgerExpenses,
            onDismiss = { showRecurringCommitmentsSheet = false },
            onToggleRecurring = { m, isRec -> viewModel.toggleRecurringForMerchant(m, isRec) },
            onRemoveRecurringBill = { viewModel.removeRecurringBill(it) },
            onReconcileBill = { bill, tx, saveRule ->
                viewModel.reconcileRecurringBill(bill.merchant, bill.category, tx, saveRule)
            }
        )
    }

    // Duplicate Spend Resolution Modal
    if (duplicateResolutionExpenses.isNotEmpty()) {
        com.example.ui.components.DuplicateSpendResolutionSheet(
            duplicates = duplicateResolutionExpenses,
            currency = currency,
            onKeepSelected = { _, deleteIds ->
                viewModel.deleteExpenses(deleteIds)
                duplicateResolutionExpenses = emptyList()
            },
            onKeepAll = { duplicateResolutionExpenses = emptyList() },
            onDismiss = { duplicateResolutionExpenses = emptyList() }
        )
    }

    // Unknown Account Transfer Resolution Sheet
    identifyTransferTargetExpense?.let { targetTransfer ->
        com.example.ui.components.UnknownTransferSheet(
            expense = targetTransfer,
            currency = currency,
            onResolve = { isSelf, displayName, matchPattern, saveRule ->
                viewModel.resolveUnknownTransfer(
                    expenseId = targetTransfer.id,
                    isSelf = isSelf,
                    displayName = displayName,
                    matchPattern = matchPattern,
                    saveRule = saveRule
                )
                identifyTransferTargetExpense = null
            },
            onDismiss = { identifyTransferTargetExpense = null }
        )
    }

    // Bulk Delete Confirmation Dialog
    if (showBulkDeleteConfirmDialog) {
        val count = selectionIds.size
        com.example.ui.components.SavioDeleteConfirmation(
            title = "Delete $count Transaction${if (count == 1) "" else "s"}?",
            message = "Remove the selected transaction${if (count == 1) "" else "s"} from your ledger.",
            onDismiss = { showBulkDeleteConfirmDialog = false },
            onConfirm = {
                val ids = selectionIds.keys.toList()
                showBulkDeleteConfirmDialog = false
                isSelectionMode = false
                selectionIds.clear()
                deleteTransactions(ids)
            }
        )
    }

    pendingCurrency?.let { target ->
        val limits by viewModel.categoryLimits.collectAsStateWithLifecycle()
        val labels = listOf("Monthly income", "Monthly budget", "Savings goal") + limits.keys.sorted()
        var enteringAmounts by remember(target) { mutableStateOf(false) }
        var saving by remember(target) { mutableStateOf(false) }
        val fields = remember(target, labels) { androidx.compose.runtime.mutableStateListOf<String>().apply {
            addAll(List(labels.size) { "" })
        } }
        val parsed = fields.map { com.example.util.InputValidation.parseSafeAmount(it) }
        com.example.ui.components.SettingsActionSheetScaffold(
            title = "Change currency",
            onDismiss = { if (!saving) pendingCurrency = null },
            sheetTestTag = "currency_change_sheet"
        ) {
            Text("Your income, budget, savings goal, and category limits are in $currency. Convert them to $target or enter new amounts.")
            if (enteringAmounts) {
                labels.forEachIndexed { index, label ->
                    androidx.compose.material3.OutlinedTextField(
                        value = fields[index],
                        onValueChange = { fields[index] = it },
                        label = { Text("$label ($target)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            androidx.compose.material3.Button(
                enabled = !saving && (!enteringAmounts || parsed.all { it != null }),
                onClick = {
                    saving = true
                    viewModel.updateCurrency(target, if (enteringAmounts) parsed.filterNotNull() else null) { changed ->
                        saving = false
                        if (changed) pendingCurrency = null
                    }
                }
            ) { Text(if (enteringAmounts) "Save new amounts" else "Convert amounts") }
            if (!enteringAmounts) {
                androidx.compose.material3.TextButton(enabled = !saving, onClick = { enteringAmounts = true }) {
                    Text("Enter new amounts")
                }
            }
            androidx.compose.material3.TextButton(enabled = !saving, onClick = { pendingCurrency = null }) { Text("Cancel") }
        }
    }

    resetRescanMonth?.let { monthKey ->
        val month = ExpenseEntity.formatMonthDisplay(monthKey)
        com.example.ui.components.SettingsActionSheetScaffold(
            title = if (confirmEmptyReset) "Erase $month?" else "Reset & Rescan Inbox",
            onDismiss = { resetRescanMonth = null },
            sheetTestTag = "reset_rescan_sheet"
        ) {
            Text(
                text = if (confirmEmptyReset) {
                    "No importable SMS were found for $month. Erasing it will leave the month empty."
                } else {
                    "Replace transactions for $month, including manual entries and edits, with transactions rebuilt from that month’s SMS. Other months and saved rules are kept."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = SavioSlateMuted
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { resetRescanMonth = null },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = com.example.ui.theme.SavioInputShape
                ) {
                    Text("Cancel", color = SavioSlateMuted)
                }
                androidx.compose.material3.Button(
                    onClick = {
                        resetRescanMonth = null
                        viewModel.resetAndRescanInbox(monthKey, allowEmpty = confirmEmptyReset) {
                            confirmEmptyReset = true
                            resetRescanMonth = monthKey
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = com.example.ui.theme.SavioInputShape,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = SavioSpendRose,
                        contentColor = com.example.ui.theme.SavioForestInk
                    )
                ) {
                    Text(if (confirmEmptyReset) "Erase month" else "Reset & Rescan")
                }
            }
        }
    }

    // Instrument Editor Bottom Sheet
    editingInstrumentRule?.let { rule ->
        InstrumentEditorSheet(
            initialRule = rule,
            onSave = { updatedRule ->
                viewModel.saveInstrumentRule(updatedRule)
                editingInstrumentRule = null
            },
            onDelete = { id ->
                viewModel.deleteInstrumentRule(id)
                editingInstrumentRule = null
            },
            onDismiss = {
                editingInstrumentRule = null
            }
        )
    }
    }

    // Biometric App Lock Overlay
    BiometricLockOverlay(
        isLocked = isBiometricOverlayVisible,
        errorMessage = biometricErrorMessage,
        onAuthenticateClick = {
            if (activity != null) {
                AppSecurityManager.promptBiometric(
                    activity = activity,
                    onSuccess = { biometricErrorMessage = null },
                    onError = { biometricErrorMessage = it }
                )
            }
        }
    )

    // Launch Splash Screen Overlay (plays once per cold start)
    SavioSplashOverlay(
        visible = showLaunchSplash,
        onFinished = { showLaunchSplash = false }
    )
}
