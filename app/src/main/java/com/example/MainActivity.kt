package com.example

import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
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
import com.example.data.ExpenseEntity
import com.example.ui.components.InstrumentEditorSheet
import com.example.service.LiveExpenditureNotificationService
import com.example.ui.ExpenseFilter
import com.example.ui.ExpenseViewModel
import com.example.ui.activeCurrencyLimits
import com.example.ui.SavioScreenTab
import com.example.ui.components.CalendarAnalyticsTab
import com.example.ui.components.ExpenditureHeroCard
import com.example.ui.components.ManualAddExpenseDialog
import com.example.ui.components.MonthSelector
import com.example.ui.components.PermissionsBanner
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SpendBreakupPieChartCard
import com.example.ui.components.TestSmsBottomSheet
import com.example.ui.components.ledgerEntries
import com.example.ui.components.TransactionSelectChip
import com.example.ui.components.TransactionTypeFilters
import com.example.ui.components.TransactionCardActions
import com.example.ui.components.flattenLedgerGroups
import com.example.ui.components.groupExpensesByDate
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose

import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import com.example.security.AppSecurityManager
import com.example.util.DatabaseBackupHelper
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.SavioFloatingBottomBar
import com.example.ui.components.SavioSplashOverlay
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

    private var manualAddTrigger by mutableLongStateOf(0L)
    private var syncTrigger by mutableLongStateOf(0L)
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
    val resources = androidx.compose.ui.platform.LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }

    // State collected safely with lifecycle
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val today by viewModel.currentDay.collectAsStateWithLifecycle()
    val todayMonth = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
    val addLabel = if (selectedMonthKey == todayMonth) "Add transaction"
        else "Add to ${ExpenseEntity.formatMonthDisplay(todayMonth)}"
    val availableMonthKeys by viewModel.allMonthKeys.collectAsStateWithLifecycle()
    val currentMonthExpenses by viewModel.currentMonthExpenses.collectAsStateWithLifecycle()
    val monthActuals by viewModel.monthActuals.collectAsStateWithLifecycle()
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
    val firstFutureEntry = remember(selectedMonthKey, todayMonth, currentMonthLedgerExpenses, monthActuals, isBlacklistedLookup) {
        if (selectedMonthKey == todayMonth && monthActuals.none { it.monthKey == todayMonth && !isBlacklistedLookup(it.merchantOrRecipient) })
            currentMonthLedgerExpenses.filter { it.monthKey == todayMonth }.minOfOrNull { it.timestamp }
        else null
    }
    val trackingNotice = firstFutureEntry?.let {
        "Savings tracking starts when the first transaction is due on ${com.example.util.Formatters.formatDate(it, "MMMdjm")}."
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
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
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
    val recurringSummary by viewModel.recurringSummary.collectAsStateWithLifecycle()
    val predictedRecurringBills = recurringSummary.bills
    val safeSpendPacing by viewModel.safeSpendPacing.collectAsStateWithLifecycle()

    val sheets = remember { com.example.ui.components.TransactionSheetsState() }

    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        AppSecurityManager.onActivityResultCompleted()
        val passphrase = viewModel.pendingBackupPassphrase
        viewModel.pendingBackupPassphrase = ""
        if (uri != null && passphrase.isNotEmpty()) {
            coroutineScope.launch {
                try {
                    val app = context.applicationContext as SpendTrackerApplication
                    val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                            DatabaseBackupHelper.createEncryptedBackup(
                                dao = app.database.expenseDao(),
                                preferences = app.preferences,
                                passphrase = passphrase,
                                outputStream = outputStream,
                                ruleDao = app.database.merchantRuleDao(),
                                instrumentRuleDao = app.database.instrumentRuleDao()
                            )
                        }
                    }
                    if (res == null) {
                        snackbarHostState.showSnackbar("Could not save backup file. Choose another folder and try again.")
                    } else {
                        if (res.isSuccess) {
                            val count = res.getOrThrow()
                            snackbarHostState.showSnackbar(resources.getQuantityString(R.plurals.vault_saved, count, count))
                        } else {
                            val error = res.exceptionOrNull()
                            snackbarHostState.showSnackbar(
                                if (error is DatabaseBackupHelper.VaultOverlapException) {
                                    error.message.orEmpty()
                                } else if (error is DatabaseBackupHelper.VaultTooLargeException) {
                                    "This ledger is too large for a portable Vault. Open Encrypted Vault & Excel Export and choose Export to Excel for a copy of your transactions."
                                } else {
                                    "Could not create Vault backup. Check storage space and try again."
                                }
                            )
                        }
                    }
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar("Could not save backup file. Choose another folder and try again.")
                }
            }
        }
    }

    val restore = com.example.ui.components.rememberRestoreCoordinator(viewModel, isVaultLocked)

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
    val manualEntry = viewModel.manualEntry
    val openParseSms = {
        if (manualEntry.smsDraft == null) {
            manualEntry.editingSmsDraft = null
            manualEntry.showManualSms = true
        } else {
            manualEntry.showSmsDraftChoice = true
        }
    }
    val targets = androidx.lifecycle.viewmodel.compose.viewModel<com.example.ui.components.IncomeTargetsSession>()
    var clearingLegacy by remember { mutableStateOf(false) }
    var legacyRefundToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }
    var legacyRefundPurchases by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }

    var resetRescanMonth by remember { mutableStateOf<String?>(null) }
    var confirmEmptyReset by remember { mutableStateOf(false) }
    val instrumentSession = androidx.lifecycle.viewmodel.compose.viewModel<com.example.ui.components.InstrumentSession>()
    val selectionMode = remember { mutableStateOf(false) }
    val selectionIds = remember { androidx.compose.runtime.mutableStateMapOf<Long, Unit>() }
    var isSelectionMode by selectionMode
    var analyticsVisibleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkDeleteConfirmDialog by remember { mutableStateOf(false) }
    LaunchedEffect(isSelectionMode) {
        if (!isSelectionMode) showBulkDeleteConfirmDialog = false
    }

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

    var handledAdd by remember { mutableLongStateOf(0L) }
    var handledSync by remember { mutableLongStateOf(0L) }
    LaunchedEffect(manualAddTrigger, isVaultLocked) {
        if (!isVaultLocked && manualAddTrigger > 0L && manualAddTrigger != handledAdd) {
            handledAdd = manualAddTrigger
            manualEntry.openManualAdd()
            viewModel.setTab(SavioScreenTab.DASHBOARD)
        }
    }

    LaunchedEffect(syncTrigger, isVaultLocked) {
        if (!isVaultLocked && syncTrigger > 0L && syncTrigger != handledSync) {
            handledSync = syncTrigger
            viewModel.syncSmsInbox()
        }
    }

    val draftGuard = remember { com.example.ui.components.NotificationDraftGuard() }
    com.example.ui.components.NotificationNavigation(
        notificationIntent, isVaultLocked, draftGuard, viewModel, sheets, instrumentSession,
        normalizedBlacklist, currency, onNotificationHandled
    ) {
        showTestSmsSheet = false
        resetRescanMonth = null
        confirmEmptyReset = false
        viewModel.dismissMonthRemoval()
        legacyRefundToDelete = null
        legacyRefundPurchases = emptyList()
        restore.state.preview?.second?.complete(false)

        showBulkDeleteConfirmDialog = false
        isSelectionMode = false
        selectionIds.clear()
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

    fun checkHasNotificationPermission(channel: String = LiveExpenditureNotificationService.CHANNEL_ID): Boolean {
        val notifications = androidx.core.app.NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        return notifications.getNotificationChannel(channel)
            ?.importance != android.app.NotificationManager.IMPORTANCE_NONE
    }

    var hasSmsPermissions by remember { mutableStateOf(checkHasSmsPermissions()) }
    fun alertsAllowed() = checkHasNotificationPermission(com.example.service.SpendAlertManager.CHANNEL_ALERTS)
    var canDeliverAlerts by remember { mutableStateOf(alertsAllowed()) }
    var hasNotificationPermission by remember { mutableStateOf(checkHasNotificationPermission()) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        hasSmsPermissions = checkHasSmsPermissions()
        hasNotificationPermission = checkHasNotificationPermission()
        canDeliverAlerts = alertsAllowed()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        AppSecurityManager.onActivityResultCompleted()
        hasSmsPermissions = checkHasSmsPermissions()
        hasNotificationPermission = checkHasNotificationPermission()
        canDeliverAlerts = alertsAllowed()

        if (hasSmsPermissions) {
            viewModel.syncSmsInbox()
        }
        if (hasNotificationPermission && isNotificationActive) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    fun requestRequiredPermissions() {
        viewModel.clearActionError(ExpenseViewModel.FeedbackAction.PERMISSION)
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
            viewModel.permissionPromptFailed()
        }
    }

    // React to feedback events
    LaunchedEffect(actionError) {
        actionError?.let { error ->
            snackbarHostState.currentSnackbarData?.takeIf { it.visuals.duration == SnackbarDuration.Short }?.dismiss()
            val retryRestore = error.action == ExpenseViewModel.FeedbackAction.RESTORE
            val result = snackbarHostState.showSnackbar(
                message = error.message,
                actionLabel = when {
                    retryRestore || error.retryUndo != null -> "Retry"
                    error.refund != null -> "Review refund"
                    else -> "Dismiss"
                },
                withDismissAction = retryRestore || error.retryUndo != null || error.refund != null,
                duration = SnackbarDuration.Indefinite
            )
            if (result == SnackbarResult.ActionPerformed) error.refund?.let { refund ->
                if (error.action == ExpenseViewModel.FeedbackAction.SCAN) {
                    viewModel.getLegacyRefundPurchases(refund) {
                        clearingLegacy = true
                        legacyRefundPurchases = it
                        legacyRefundToDelete = refund
                    }
                } else {
                    sheets.detailTargetExpense = viewModel.getExpensesByIds(listOf(refund.id))
                        .singleOrNull { it.portableId == refund.portableId }
                }
            }
            viewModel.dismissActionError(error, retryUndo = result == SnackbarResult.ActionPerformed)
            if (retryRestore && result == SnackbarResult.ActionPerformed) viewModel.retryPendingRestore()
        }
    }
    LaunchedEffect(syncFeedback) {
        syncFeedback?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.clearFeedback()
        }
    }

    // System UI animates tint independently, so the status-bar inset always uses forest with light icons.
    val statusBarInsets = WindowInsets.statusBars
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
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars =
                !isAppDark && !showLaunchSplash && !isBiometricOverlayVisible
        }
    }

    fun deleteTransactions(ids: List<Long>, purchase: ExpenseEntity? = null, reviewedRefund: ExpenseEntity? = null) {
        viewModel.deleteExpenses(ids, purchase, reviewedRefund = reviewedRefund) { deleted ->
            if (deleted.isNotEmpty()) {
                coroutineScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getQuantityString(R.plurals.deleted_transactions, deleted.size, deleted.size),
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.restoreExpenses(deleted)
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
                            clearingLegacy = false
                            legacyRefundPurchases = purchases
                            legacyRefundToDelete = refund
                        }
                    } else {
                        deleteTransactions(listOf(expenseId))
                    }
                }
            },
            // A resized LazyColumn can dispose the originating row while its editor is open.
            onOpenDetail = { sheets.detailTargetExpense = it },
            onOpenRefund = { sheets.refundTargetExpense = it },
            onAssignCategory = { target -> sheets.assignCategoryTargetExpense = target },
            onToggleBlacklist = { merchant -> viewModel.toggleBlacklistMerchant(merchant) },
            onToggleExclude = { id, isEx ->
                if (isEx) viewModel.toggleExcludeExpense(id, true)
                else viewModel.getExpensesByIds(listOf(id)) { rows ->
                    val row = rows.singleOrNull()
                    if (row != null && row.isRefundOrReversal && row.isExcluded && row.refundPurchaseId == null) {
                        viewModel.getLegacyRefundPurchases(row) {
                            sheets.detailTargetExpense = null
                            clearingLegacy = true
                            legacyRefundPurchases = it
                            legacyRefundToDelete = row
                        }
                    } else viewModel.toggleExcludeExpense(id, false)
                }
            },
            onToggleRecurring = { id, isRec -> viewModel.toggleRecurring(id, isRec) },
            onOpenMerchantSheet = { merchant -> sheets.selectedMerchantForSheet = merchant },
            onEditMerchant = { id, newName -> viewModel.updateMerchantName(id, newName) },
            linkedRefundMinimum = viewModel::linkedRefundMinimum,
            onUpdateRefundSettlement = viewModel::updateRefundSettlement,
            onIdentifyTransfer = { target -> sheets.identifyTransferTargetExpense = target },
            onAddInstrument = { target ->
                instrumentSession.rule = com.example.util.InstrumentResolver.draftRuleFromExpense(target)
            }
        )
    }

    // Gesture back navigation: Swipe-back navigates to the main Dashboard instead of closing the app
    BackHandler(enabled = !isVaultLocked && currentTab != SavioScreenTab.DASHBOARD && !isSelectionMode) {
        viewModel.setTab(SavioScreenTab.DASHBOARD)
    }

    val isExpandedWidth = LocalWindowInfo.current.containerSize.width >= with(LocalDensity.current) { 600.dp.roundToPx() }

    CompositionLocalProvider(
        com.example.ui.components.LocalSavioLightStatusBars provides false,
        com.example.ui.components.LocalDeletionLedger provides viewModel.allExpenses.collectAsStateWithLifecycle(),
        com.example.ui.components.LocalNotificationDraftGuard provides draftGuard
    ) {
    legacyRefundToDelete?.let { refund ->
        val hasPurchase = legacyRefundPurchases.isNotEmpty()
        var selectedPurchase by remember(refund.id) { mutableStateOf<ExpenseEntity?>(null) }
        var confirmStandalone by remember(refund.id) { mutableStateOf(false) }
        if (isVaultLocked) return@let
        if (confirmStandalone) {
            com.example.ui.components.SavioDeleteConfirmation(
                title = if (clearingLegacy) "Count this refund separately?" else "Delete only this refund?",
                message = "No purchase will change. Choose this only if you excluded this refund yourself and it did not adjust a purchase.",
                confirmLabel = if (clearingLegacy) "Count separately" else "Delete refund only",
                onDismiss = { confirmStandalone = false },
                onConfirm = {
                    legacyRefundToDelete = null
                    if (clearingLegacy) viewModel.resolveLegacyExclusion(refund, null) else deleteTransactions(listOf(refund.id), reviewedRefund = refund)
                }
            )
        }
        val purchaseLabels = remember(legacyRefundPurchases, normalizedBlacklist, currency) {
            val labels = legacyRefundPurchases.associateWith { purchase ->
                val amount = com.example.ui.components.formatTransactionAmount(purchase, currency)
                val time = com.example.util.Formatters.formatDate(purchase.timestamp, "yMMMdjm")
                listOf(if (isBlacklistedLookup(purchase.merchantOrRecipient)) "Hidden merchant #${purchase.id}" else purchase.merchantOrRecipient, amount, time, purchase.accountInfo)
                    .filter { it.isNotBlank() }.joinToString(" · ")
            }
            val counts = labels.values.groupingBy { it }.eachCount()
            labels.mapValues { (purchase, label) ->
                if (counts[label] == 1) label else "$label · Transaction #${purchase.id}"
            }
        }
        selectedPurchase?.let { purchase ->
            val amount = com.example.ui.components.formatTransactionAmount(refund, currency)
            com.example.ui.components.SavioDeleteConfirmation(
                title = if (clearingLegacy) "Link this refund?" else "Delete this refund?",
                message = if (clearingLegacy) "Keep the existing adjustment and count this refund only once.\n\n${purchaseLabels.getValue(purchase)}" else "Delete the $amount refund and remove its adjustment from this purchase?\n\n${purchaseLabels.getValue(purchase)}",
                confirmLabel = if (clearingLegacy) "Link refund" else "Delete refund",
                onDismiss = { selectedPurchase = null },
                onConfirm = {
                    legacyRefundToDelete = null
                    if (clearingLegacy) viewModel.resolveLegacyExclusion(refund, purchase) else deleteTransactions(listOf(refund.id), purchase, refund)
                }
            )
        }
        com.example.ui.components.SettingsActionSheetScaffold(
            title = if (hasPurchase) "Choose the refunded purchase" else "No matching purchase adjustment",
            subtitle = if (clearingLegacy) "Choose the purchase already adjusted, or count separately only if no purchase was adjusted." else if (hasPurchase) {
                "Choose a purchase to remove its adjustment, or delete only a manually excluded refund."
            } else {
                "Check the original purchase in Ledger. Delete only the refund if you excluded it yourself."
            },
            onDismiss = { legacyRefundToDelete = null },
            sheetTestTag = "choose_refunded_purchase"
        ) {
            if (!hasPurchase) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { legacyRefundToDelete = null },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Keep refund")
                }
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { confirmStandalone = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) { Text(if (clearingLegacy) "Count separately" else "Delete manually excluded refund only") }
            for (purchase in legacyRefundPurchases) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { selectedPurchase = purchase },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(purchaseLabels.getValue(purchase))
                }
            }
        }
    }

    // Do not compose financial screens, child modals, or accessibility nodes while the vault is locked
    if (!isVaultLocked) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawWithContent {
                drawContent()
                drawRect(
                    color = com.example.ui.theme.SavioForestBg,
                    size = Size(size.width, statusBarInsets.getTop(this).toFloat())
                )
            }
            .displayCutoutPadding(),
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val barContainerColor = if (isDarkTopSurface) com.example.ui.theme.SavioForestBg else MaterialTheme.colorScheme.background
            val barTextColor = if (isDarkTopSurface) com.example.ui.theme.SavioForestInk else MaterialTheme.colorScheme.onBackground
            val barAccentColor = if (isDarkTopSurface) com.example.ui.theme.SavioPistachio else MaterialTheme.colorScheme.primary

            CenterAlignedTopAppBar(
                modifier = Modifier.background(barContainerColor),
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
                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr)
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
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
                            ) { Text(if (allSelected) "Clear" else "Select all") }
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
                        addLabel = addLabel,
                        onAddTransaction = { manualEntry.openManualAdd() },
                        onParseSms = openParseSms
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
                            addLabel = addLabel,
                            onAddTransaction = { manualEntry.openManualAdd() },
                            onParseSms = openParseSms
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
                        notificationsAllowed = hasNotificationPermission,
                        alertsAllowed = canDeliverAlerts,
                        onUpdateCurrency = { target, amounts ->
                            targets.currencyChange = com.example.ui.components.CurrencyChangeDraft(
                                target, amounts, activeCurrencyLimits(categoryLimits).keys.toList()
                            )
                        },
                        onUpdateTargets = viewModel::updateTargets,
                        onUpdateApiKey = { viewModel.updateApiKey(it) },
                        onUpdateCategoryLimits = { viewModel.updateCategoryLimits(it, alertsAllowed()) },
                        onAddBlacklistedMerchant = { viewModel.blacklistMerchant(it) },
                        onRemoveBlacklistedMerchant = { viewModel.unblacklistMerchant(it) },
                        onToggleNotification = { viewModel.togglePersistentNotification(it, checkHasNotificationPermission()) },
                        onClearAll = { viewModel.clearAll(it) },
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
                        onAddMerchantRule = { pattern, cat, alias, reviewed -> viewModel.addMerchantRule(pattern, cat, alias, reviewed = reviewed) },
                        onDeleteMerchantRule = { id -> viewModel.deleteMerchantRule(id) },
                        instrumentRules = instrumentRules,
                        onEditInstrumentRule = { rule -> instrumentSession.rule = rule },
                        onDeleteInstrumentRule = { id -> viewModel.deleteInstrumentRule(id) },
                        isVelocityAlertsEnabled = isVelocityAlertsEnabled,
                        onToggleVelocityAlerts = { viewModel.toggleVelocityAlerts(it, alertsAllowed()) },
                        isAnomalyAlertsEnabled = isAnomalyAlertsEnabled,
                        onToggleAnomalyAlerts = { viewModel.toggleAnomalyAlerts(it, alertsAllowed()) },
                        isWeeklyDigestEnabled = isWeeklyDigestEnabled,
                        onToggleWeeklyDigest = { viewModel.toggleWeeklyDigest(it, alertsAllowed()) },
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
                        vaultRestoreFailure = restore.state.failure,
                        isVaultRestoreBusy = restore.state.busy,
                        vaultRestoreSuccessCount = restore.state.successCount,
                        onDismissVaultRestoreFailure = { restore.state.failure = null },
                        onTriggerBackupRestore = restore.openVault,
                        onCreateSnapshot = {
                            val app = context.applicationContext as SpendTrackerApplication
                            DatabaseBackupHelper.createLocalRollingSnapshot(
                                context = context,
                                dao = app.database.expenseDao(),
                                preferences = app.preferences,
                                ruleDao = app.database.merchantRuleDao(),
                                instrumentRuleDao = app.database.instrumentRuleDao()
                            ).map {
                                coroutineScope.launch { snackbarHostState.showSnackbar("Local snapshot saved.") }
                                Unit
                            }
                        },
                        legacySnapshotNeedsPassphrase = { DatabaseBackupHelper.legacySnapshotNeedsPassphrase(context) },
                        onRestoreSnapshot = restore.restoreSnapshot
                    )
                }
            }

            SavioScreenTab.ANALYTICS -> {
                val removal by viewModel.monthRemoval.collectAsStateWithLifecycle()
                removal?.let { preview ->
                    val count = preview.rows.size
                    com.example.ui.components.SavioDeleteConfirmation(
                        title = "Delete data for ${ExpenseEntity.formatMonthDisplay(preview.monthKey)}?",
                        message = buildString {
                            append(resources.getQuantityString(R.plurals.delete_month_scope, count, count))
                            if (preview.hidden > 0) append("\nHidden by blacklist: ${preview.hidden}")
                            if (preview.future > 0) append("\nFuture dated: ${preview.future}")
                        },
                        deletingIds = preview.rows.map { it.id }.toSet(),
                        confirmLabel = "Delete month",
                        onDismiss = viewModel::dismissMonthRemoval,
                        onConfirm = { viewModel.deleteMonthData(preview) }
                    )
                }
                val allExpenses by viewModel.actualExpenses.collectAsStateWithLifecycle()
                val dailyBurnDownData by viewModel.dailyBurnDownData.collectAsStateWithLifecycle()
                val instrumentSummaries by viewModel.instrumentSummaries.collectAsStateWithLifecycle()
                val instrumentRules by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
                val selectedAccountFilter by viewModel.selectedAccountFilter.collectAsStateWithLifecycle()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding() + 8.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    CalendarAnalyticsTab(
                        bottomContentPadding = innerPadding.calculateBottomPadding() + 16.dp,
                        dayMillis = today - 1L,
                        trackingNotice = trackingNotice,
                        canScanInbox = hasSmsPermissions,
                        currency = currency,
                        selectionMode = selectionMode,
                        selectionIds = selectionIds,
                        onDisplayedExpensesChanged = { analyticsVisibleIds = it },
                        onToggleSelection = toggleSelection,
                        onEnterSelection = enterSelection,
                        onExitSelection = {
                            isSelectionMode = false
                            selectionIds.clear()
                        },
                        monthlySalary = monthlySalary,
                        selectedMonthKey = selectedMonthKey,
                        currentMonthExpenses = monthActuals,
                        transactionRows = currentMonthExpenses,
                        allExpenses = allExpenses,
                        burnDownData = dailyBurnDownData.takeIf { it.monthKey == selectedMonthKey },
                        instruments = instrumentSummaries,
                        instrumentRules = instrumentRules,
                        selectedAccount = selectedAccountFilter,
                        onSelectAccount = { viewModel.selectAccountFilter(it) },
                        onEditInstrument = { accountInfo ->
                            val existing = instrumentRules.firstOrNull {
                                com.example.util.InstrumentResolver.ruleKey(it) == accountInfo
                            }
                            if (existing != null) {
                                instrumentSession.rule = existing
                            } else {
                                instrumentSession.rule = com.example.util.InstrumentResolver.draftRuleFromAccountInfo(accountInfo)
                            }
                        },
                        onSelectMonth = { viewModel.selectMonth(it) },
                        onSetSalary = ::openSalarySettings,
                        onAddTransaction = { manualEntry.openManualAdd() },
                        onDeleteMonth = viewModel::requestMonthRemoval,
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
                        firstUnknownTransfer != null -> "Identify transfer"
                        firstUnregisteredInstrument != null -> {
                            val sfx = com.example.util.InstrumentResolver.extractSuffix(
                                firstUnregisteredInstrument.accountInfo,
                                firstUnregisteredInstrument.rawBody
                            )
                            com.example.util.InstrumentResolver.registrationLabel(firstUnregisteredInstrument.accountInfo, sfx)
                        }
                        else -> null
                    }
                }

                val groupingActuals = if (isGlobalSearch) viewModel.actualExpenses.collectAsStateWithLifecycle().value else monthActuals
                val hasSpendBreakupContent = remember(monthActuals, normalizedBlacklist, currency) {
                    val converted = monthActuals.filter { it.hasDisplayAmount(currency) }
                    val hasCategories = com.example.engine.SpendLedger
                        .categoryBreakdown(converted, normalizedBlacklist)
                        .values.any { it.first > 0.0 }
                    val hasRefunds = com.example.engine.SpendLedger
                        .grossSpend(monthActuals, currency, normalizedBlacklist).refunds > 0.0
                    hasCategories || hasRefunds
                }
                val flatDashboardEntries = remember(filteredExpenses, normalizedBlacklist, currency, groupingActuals, today) {
                    flattenLedgerGroups(
                        groupExpensesByDate(filteredExpenses, currency) { merchant ->
                            com.example.engine.SpendLedger.isBlacklisted(merchant, normalizedBlacklist)
                        }
                    )
                }

                val ledgerListState = rememberLazyListState()
                val sheetTopIndex = 1
                val transactionsHeaderIndex = if (hasSpendBreakupContent) 3 else 2
                val defaultFling = ScrollableDefaults.flingBehavior()
                val ledgerFlingBehavior = remember(ledgerListState, defaultFling, hasSpendBreakupContent) {
                    LedgerDetentFlingBehavior(
                        listState = ledgerListState,
                        defaultFling = defaultFling,
                        sheetTopIndexProvider = { sheetTopIndex },
                        transactionsHeaderIndexProvider = { transactionsHeaderIndex }
                    )
                }
                val homePeekThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
                LaunchedEffect(ledgerListState, sheetTopIndex, homePeekThresholdPx) {
                    var lastIndex = ledgerListState.firstVisibleItemIndex
                    var lastOffset = ledgerListState.firstVisibleItemScrollOffset
                    var scrollingDownward = false
                    var wasScrolling = false

                    snapshotFlow {
                        Triple(
                            ledgerListState.isScrollInProgress,
                            ledgerListState.firstVisibleItemIndex,
                            ledgerListState.firstVisibleItemScrollOffset
                        )
                    }.collect { (inProgress, idx, off) ->
                        if (inProgress) {
                            if (idx < lastIndex || (idx == lastIndex && off < lastOffset)) {
                                scrollingDownward = true
                            } else if (idx > lastIndex || (idx == lastIndex && off > lastOffset)) {
                                scrollingDownward = false
                            }
                            lastIndex = idx
                            lastOffset = off
                            wasScrolling = true
                        } else if (wasScrolling) {
                            wasScrolling = false
                            if (scrollingDownward && idx == 0 && off > 0) {
                                val heroInfo = ledgerListState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { it.index == 0 }
                                if (heroInfo != null) {
                                    val peekPx = (heroInfo.offset + heroInfo.size).coerceAtLeast(0)
                                    if (peekPx >= homePeekThresholdPx) {
                                        ledgerListState.animateScrollToItem(0, 0)
                                    } else if (peekPx > 0) {
                                        ledgerListState.animateScrollToItem(sheetTopIndex, 0)
                                    }
                                }
                            }
                            lastIndex = ledgerListState.firstVisibleItemIndex
                            lastOffset = ledgerListState.firstVisibleItemScrollOffset
                        }
                    }
                }

                LazyColumn(
                    state = ledgerListState,
                    flingBehavior = ledgerFlingBehavior,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .imePadding()
                        .background(GlassBackground),
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 16.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Split-Canvas Deep Banknote Forest Top Half + 28dp Rising Warm Ivory Sheet Lip
                    item(key = "forest_split_hero", contentType = "hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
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
                                        androidx.compose.ui.res.pluralStringResource(R.plurals.pending_subtotal, monthlySummary.pendingCount, monthlySummary.pendingCount),
                                        color = com.example.ui.theme.SavioOnAccent,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                ExpenditureHeroCard(
                                    trackingNotice = trackingNotice,
                                    monthDisplay = ExpenseEntity.formatMonthDisplay(selectedMonthKey),
                                    emptyCurrent = selectedMonthKey == todayMonth && currentMonthLedgerExpenses.isEmpty(),
                                    missingHistory = selectedMonthKey < todayMonth && currentMonthLedgerExpenses.isEmpty(),
                                    totalExpenditure = monthlyTotal,
                                    transfersTotal = transfersTotal,
                                    spendsTotal = spendsTotal,
                                    excessRefunds = monthlySummary.excessRefunds,
                                    subtotalCoverage = monthlySummary.subtotalCoverage,
                                    futureMonth = selectedMonthKey > todayMonth,
                                    creditCardsTotal = creditCardsTotal,
                                    selfTotal = selfTotal,
                                    currency = currency,
                                    monthlySalary = monthlySalary,
                                    monthlySavings = monthlySavings,
                                    monthlyBudget = monthlyBudget,
                                    isNotificationActive = isNotificationActive,
                                    onToggleNotification = { viewModel.togglePersistentNotification(it, checkHasNotificationPermission()) },
                                    notificationsAllowed = hasNotificationPermission,
                                    onSetSalary = ::openSalarySettings,
                                    safeSpendPacing = safeSpendPacing.takeIf {
                                        selectedMonthKey == ExpenseEntity.formatMonthKey(System.currentTimeMillis())
                                    },
                                    conversionCoverage = com.example.engine.SpendLedger.conversionCoverage(
                                        monthActuals, currency, isBlacklistedLookup
                                    ),
                                    upcomingCommitmentsCount = predictedRecurringBills.count { !it.isPaidThisMonth },
                                    onUpcomingCommitmentsClick = { sheets.showRecurringCommitmentsSheet = true },
                                    queuedActionLabel = queuedActionLabel,
                                    onQueuedActionClick = {
                                        if (firstUnknownTransfer != null) {
                                            sheets.identifyTransferTargetExpense = firstUnknownTransfer
                                        } else if (firstUnregisteredInstrument != null) {
                                            instrumentSession.rule = com.example.util.InstrumentResolver.draftRuleFromExpense(firstUnregisteredInstrument)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // AI Category Spend Breakup Pie Chart & Limits Card (rises in the 28dp sheet cap with symmetric 16dp inset)
                    if (hasSpendBreakupContent) {
                        item(key = "spend_breakup_pie", contentType = "pie_chart") {
                            LedgerRisingSheetCap {
                                SpendBreakupPieChartCard(
                                    matchingCount = filteredExpenses.size,
                                    includedCount = if (selectedCategoryFilter != null) {
                                        val actuals = if (isGlobalSearch) viewModel.actualExpenses.collectAsStateWithLifecycle().value else monthActuals
                                        remember(filteredExpenses, actuals, currency) {
                                            com.example.engine.SpendLedger.matchingSpendCount(filteredExpenses, actuals, currency)
                                        }
                                    } else null,
                                    filterMonth = ExpenseEntity.formatMonthDisplay(selectedMonthKey),
                                    expenses = monthActuals,
                                    currency = currency,
                                    categoryLimits = categoryLimits,
                                    blacklistedMerchants = blacklistedMerchants,
                                    monthlyTotal = monthlyTotal,
                                    selectedCategory = selectedCategoryFilter,
                                    onCategoryClick = { categoryName ->
                                        viewModel.setCategoryFilter(categoryName.ifBlank { null })
                                    },
                                    onSetCategoryLimit = { category, limit ->
                                        viewModel.setCategoryLimit(category, limit, alertsAllowed())
                                    }
                                )
                            }
                        }
                    }

                    // Permissions & Inbox Sync Banner
                    item(key = "permissions_banner", contentType = "banner") {
                        val bannerContent: @Composable () -> Unit = {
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
                        if (hasSpendBreakupContent) {
                            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                                bannerContent()
                            }
                        } else {
                            LedgerRisingSheetCap { bannerContent() }
                        }
                    }

                    // Transactions Section Header (matches Analytics Transactions section)
                    item(key = "tx_list_header", contentType = "list_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isGlobalSearch) "All-time results (${filteredExpenses.size})" else "Transactions (${filteredExpenses.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = SavioSlateDark,
                                modifier = Modifier.weight(1f)
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isGlobalSearch) {
                                    Text(
                                        text = when {
                                            !hasSmsPermissions -> "SMS access needed"
                                            isSyncing -> "Syncing…"
                                            hasCompletedInboxScan -> "SMS synced"
                                            else -> "Not synced yet"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SavioSlateMuted,
                                        maxLines = 1
                                    )
                                }
                                if (filteredExpenses.isNotEmpty() || isSelectionMode) {
                                    TransactionSelectChip(
                                        isSelectionMode = isSelectionMode,
                                        onEnterSelection = { isSelectionMode = true },
                                        onCancelSelection = {
                                            isSelectionMode = false
                                            selectionIds.clear()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Slim Search & Multi-Parametric Filter Bar inside Transactions section
                    item(key = "search_filter_bar", contentType = "search_bar") {
                        val scopeRows = if (isGlobalSearch) viewModel.allExpenses.collectAsStateWithLifecycle().value else currentMonthLedgerExpenses
                        SearchFilterBar(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { viewModel.setSearchQuery(it) },
                            isSearchExpanded = isSearchExpanded,
                            onToggleSearchExpanded = { viewModel.setSearchExpanded(it) },
                            selectedCategory = selectedCategoryFilter,
                            onSelectCategory = { viewModel.setCategoryFilter(it) },
                            availableCategories = remember(scopeRows, isBlacklistedLookup) {
                                val custom = scopeRows.asSequence()
                                    .filterNot { isBlacklistedLookup(it.merchantOrRecipient) }
                                    .map { it.category.trim() }.filter { it.isNotBlank() }.distinct().sorted().toList()
                                (OpenRouterCategorizer.KNOWN_CATEGORIES + custom).distinctBy { it.lowercase() }
                            },
                            selectedAmountRange = selectedAmountRange,
                            onSelectAmountRange = { viewModel.setAmountRange(it) },
                            onlyRecurring = onlyRecurringFilter,
                            onToggleOnlyRecurring = { viewModel.setOnlyRecurringFilter(it) },
                            isGlobalSearch = isGlobalSearch,
                            onToggleGlobalSearch = { viewModel.toggleGlobalSearch(it) },
                            onClearAllFilters = { viewModel.clearAllFilters() },
                            currency = currency,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            bottomObstruction = innerPadding.calculateBottomPadding()
                        )
                    }

                    item(key = "type_filter_chips", contentType = "filter_chips") {
                        TransactionTypeFilters(
                            selectedFilter, viewModel::setFilter,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                        )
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
                                        text = if (hasActiveSearchOrFilters) {
                                            val scopeName = if (isGlobalSearch) "across all months" else "in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)}"
                                            val filters = listOfNotNull(
                                                searchQuery.takeIf { it.isNotBlank() }?.let { "“$it”" },
                                                selectedFilter.takeUnless { it == ExpenseFilter.ALL }?.label,
                                                selectedCategoryFilter,
                                                selectedAmountRange.takeUnless { it == com.example.ui.AmountRange.ALL }?.label?.replace("₹", currency),
                                                "Recurring only".takeIf { onlyRecurringFilter }
                                            ).joinToString(" · ")
                                            "No matches for $filters $scopeName"
                                        }
                                        else if (isGlobalSearch) "No transactions yet"
                                        else "No transactions in ${ExpenseEntity.formatMonthDisplay(selectedMonthKey)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = SavioSlateDark
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (hasActiveSearchOrFilters) {
                                            "Try clearing your search query or active filters."
                                        } else if (hasSmsPermissions && (isGlobalSearch || selectedMonthKey == todayMonth)) {
                                            "Incoming bank messages will appear here live, or add one manually."
                                        } else if (selectedMonthKey != todayMonth && !isGlobalSearch) {
                                            "Choose another month or add a transaction for ${ExpenseEntity.formatMonthDisplay(todayMonth)}."
                                        } else "Add a transaction manually or grant SMS access to import bank alerts.",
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
                                                text = "Reset filters",
                                                fontWeight = FontWeight.Bold,
                                                color = com.example.ui.theme.SavioAccentText
                                            )
                                        }
                                    } else {
                                        androidx.compose.material3.Button(
                                            onClick = { manualEntry.openManualAdd() },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                                containerColor = SavioEmerald,
                                                contentColor = com.example.ui.theme.SavioOnAccent
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(addLabel, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        ledgerEntries(
                            flatDashboardEntries, currency, allInstrumentRulesForDashboard, isBlacklistedLookup,
                            selectionMode, selectionIds, toggleSelection, enterSelection, sharedCardActions,
                            rowModifier = Modifier.padding(horizontal = 16.dp)
                        )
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
            onLog = viewModel::logSimulatedSms
        )
    }

    if (manualEntry.showSmsDraftChoice) {
        com.example.ui.components.SettingsActionSheetScaffold(
            title = "Resume SMS draft?",
            onDismiss = { manualEntry.showSmsDraftChoice = false },
            sheetTestTag = "resume_sms_draft_sheet"
        ) {
            androidx.compose.material3.Button(onClick = {
                manualEntry.showSmsDraftChoice = false
                manualEntry.editingSmsDraft = manualEntry.smsDraft
                manualEntry.showManualSms = true
            }) { Text("Resume draft") }
            androidx.compose.material3.TextButton(onClick = {
                manualEntry.smsDraft = null
                manualEntry.editingSmsDraft = null
                manualEntry.showSmsDraftChoice = false
                manualEntry.showManualSms = true
            }) { Text("Start fresh") }
        }
    }

    if (manualEntry.showManualSms) {
        com.example.ui.components.ProtectNotificationDraft(manualEntry.editingSmsDraft != null)
        val instruments by viewModel.allInstrumentRules.collectAsStateWithLifecycle()
        com.example.ui.components.ManualSmsSheet(
            currency = currency,
            instruments = instruments.map { it.canonicalName }.distinct(),
            markerOnlyInstruments = instruments.filter { it.isMarkerOnly }.map { it.canonicalName }.toSet(),
            parse = viewModel::previewManualSms,
            cloudConfigured = viewModel.openRouterApiKey.collectAsStateWithLifecycle().value.isNotBlank(),
            initialDraft = manualEntry.editingSmsDraft,
            onDraftChanged = { manualEntry.editingSmsDraft = it },
            onDraftReviewed = { manualEntry.smsDraft = it },
            onDismiss = {
                manualEntry.editingSmsDraft = null
                manualEntry.showManualSms = false
            },
            onReview = {
                manualEntry.parsedManualSms = it
                manualEntry.reviewFields = com.example.ui.components.ManualTransactionFields(it)
                manualEntry.editingSmsDraft = null
                manualEntry.showManualSms = false
                manualEntry.showManualAddDialog = true
            }
        )
    }

    // Manual Add Expense Dialog (triggered from bottom overshoot FAB or notification action)
    if (manualEntry.showManualAddDialog) {
        ManualAddExpenseDialog(
            currency = manualEntry.parsedManualSms?.currency?.ifBlank { currency } ?: currency,
            parsed = manualEntry.parsedManualSms,
            retainedFields = manualEntry.reviewFields,
            onAddExpense = { amount, merchant, category, type, accountInfo ->
                viewModel.addManualExpense(
                    amount = amount,
                    merchant = merchant,
                    category = category,
                    type = type,
                    accountInfo = accountInfo,
                    parsed = manualEntry.parsedManualSms
                )
            },
            onDismiss = {
                if (manualEntry.reviewFields?.submitting != true) {
                    manualEntry.parsedManualSms = null
                    manualEntry.reviewFields = null
                    manualEntry.showManualAddDialog = false
                }
            }
        )
        manualEntry.reviewFields?.let { fields ->
            fields.conflict?.let { conflict ->
                com.example.ui.components.ManualConflictDialog(
                    conflict,
                    onCancel = { fields.conflict = null },
                    onKeepBoth = {
                        val draft = conflict.draft
                        viewModel.addManualExpense(
                            draft.amount, draft.merchantOrRecipient, draft.category, draft.type, draft.accountInfo,
                            manualEntry.parsedManualSms,
                            confirmation = conflict
                        )
                    }
                )
            }
        }
    }

    com.example.ui.components.TransactionSheets(
        sheets, viewModel, sharedCardActions, currency, today, selectedMonthKey,
        recurringSummary, monthActuals, blacklistedMerchants, isBlacklistedLookup
    )

    // Bulk Delete Confirmation Dialog
    if (showBulkDeleteConfirmDialog && selectionIds.isNotEmpty()) {
        val count = selectionIds.size
        com.example.ui.components.SavioDeleteConfirmation(
            title = resources.getQuantityString(R.plurals.delete_selection, count, count),
            message = resources.getQuantityString(R.plurals.remove_selection, count),
            confirmLabel = resources.getQuantityString(R.plurals.delete_action, count, count),
            deletingIds = selectionIds.keys.toSet(),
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

    CurrencyChangeSheet(targets, currency, viewModel)

    resetRescanMonth?.let { monthKey ->
        val month = ExpenseEntity.formatMonthDisplay(monthKey)
        val ledger by viewModel.storedExpenses.collectAsStateWithLifecycle(initialValue = emptyList())
        val reviewedRows = ledger.filter { it.monthKey == monthKey }.toSet()
        val count = reviewedRows.size
        val scope = androidx.compose.ui.res.pluralStringResource(R.plurals.rescan_scope, count, month, count)
        com.example.ui.components.SettingsActionSheetScaffold(
            title = if (confirmEmptyReset) "Erase $month?" else "Reset & Rescan Inbox",
            onDismiss = { resetRescanMonth = null },
            sheetTestTag = "reset_rescan_sheet"
        ) {
            Text(
                text = "$scope This includes any hidden and future entries. SMS cannot recover manual entries or edits. " + if (confirmEmptyReset) {
                    "No SMS could be imported. Erasing this month will leave it empty and undo any linked refunds on purchases in other months."
                } else {
                    "Replace all entries with transactions rebuilt from this month’s SMS. Saved rules stay in place. Linked refunds may change purchase totals in other months."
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
                        viewModel.resetAndRescanInbox(monthKey, reviewedRows, allowEmpty = confirmEmptyReset) {
                            confirmEmptyReset = true
                            resetRescanMonth = monthKey
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = com.example.ui.theme.SavioInputShape,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(if (confirmEmptyReset) "Erase month" else "Reset & Rescan")
                }
            }
        }
    }

    // Instrument Editor Bottom Sheet
    instrumentSession.draft?.let { draft ->
        InstrumentEditorSheet(
            initialRule = draft.initialRule,
            draft = draft,
            onSave = { updatedRule, matches ->
                viewModel.saveInstrumentRule(updatedRule, draft.initialRule, matches) { error ->
                    draft.saving = false
                    draft.errorMessage.value = error
                    if (error == null && instrumentSession.draft === draft) instrumentSession.rule = null
                }
            },
            onDelete = { id ->
                viewModel.deleteInstrumentRule(id)
                instrumentSession.rule = null
            },
            onDismiss = {
                instrumentSession.rule = null
            }
        )
    }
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

@Composable
private fun CurrencyChangeSheet(
    targets: com.example.ui.components.IncomeTargetsSession,
    currency: String,
    viewModel: ExpenseViewModel
) {
    targets.currencyChange?.apply {
        val activeDraft = this
        com.example.ui.components.ProtectNotificationDraft(true) {
            targets.currencyChange = null
            targets.draft = null
        }
        val positions = remember(labels) { labels.map { BringIntoViewRequester() } }
        var submitAttempt by remember { mutableIntStateOf(0) }
        LaunchedEffect(submitAttempt) {
            if (submitAttempt > 0) invalidFields.minOrNull()?.let { positions[it].bringIntoView() }
        }
        val cancelCurrencyChange = {
            if (!saving) {
                targets.currencyChange = null
            }
        }
        com.example.ui.components.SettingsActionSheetScaffold(
            title = "Change currency",
            onDismiss = cancelCurrencyChange,
            sheetTestTag = "currency_change_sheet",
            footer = {
                androidx.compose.material3.Button(
                    enabled = !saving,
                    onClick = changeCurrency@{
                        val amounts = if (enteringAmounts) {
                            val parsed = fields.map { com.example.util.InputValidation.parseEnteredAmount(it) }
                            invalidFields = parsed.indices.filter { parsed[it] == null }.toSet()
                            if (invalidFields.isNotEmpty()) {
                                submitAttempt++
                                return@changeCurrency
                            }
                            parsed.filterNotNull()
                        } else null
                        currencyError = null
                        saving = true
                        viewModel.updateCurrency(target, amounts, { targets.currencyChange === activeDraft }) { error ->
                            saving = false
                            currencyError = error
                            if (error == null) {
                                targets.currencyChange = null
                                targets.draft = null
                            }
                        }
                    }
                ) {
                    Text(when {
                        saving && enteringAmounts -> "Saving…"
                        saving -> "Converting…"
                        enteringAmounts -> "Save new amounts"
                        else -> "Convert amounts"
                    })
                }
                currencyError?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
                if (!enteringAmounts) {
                    androidx.compose.material3.TextButton(enabled = !saving, onClick = {
                        currencyError = null
                        enteringAmounts = true
                    }) {
                        Text("Enter new amounts")
                    }
                }
                androidx.compose.material3.TextButton(enabled = !saving, onClick = cancelCurrencyChange) { Text("Cancel") }
            }
        ) {
            Text(if (enteringAmounts) "These values haven’t been converted. Check each amount in $target before saving. Example: ${com.example.util.InputValidation.formatEnteredAmount(12.34)}."
                else "Convert your saved amounts from $currency to $target, or enter new amounts in $target.")
            if (enteringAmounts) {
                labels.forEachIndexed { index, label ->
                    androidx.compose.material3.OutlinedTextField(
                        value = fields[index],
                        onValueChange = {
                            fields[index] = it
                            invalidFields = invalidFields - index
                            currencyError = null
                        },
                        label = { Text("$label ($target)") },
                        isError = index in invalidFields,
                        supportingText = if (index in invalidFields) {
                            {
                                val example = com.example.util.InputValidation.formatEnteredAmount(12.34)
                                Text("Enter an amount from 0 to ${com.example.util.InputValidation.maximumLabel(target)} with up to two decimal places, such as $example.")
                            }
                        } else null,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(positions[index])
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerRisingSheetCap(
    content: @Composable () -> Unit
) {
    val forestBg = com.example.ui.theme.SavioForestBg
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    color = forestBg,
                    size = Size(
                        width = size.width,
                        height = minOf(size.height, 32.dp.toPx())
                    )
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(com.example.ui.theme.SavioSheetShape)
                .background(GlassBackground)
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 14.dp)
        ) {
            content()
        }
    }
}

private class LedgerDetentFlingBehavior(
    private val listState: LazyListState,
    private val defaultFling: FlingBehavior,
    private val sheetTopIndexProvider: () -> Int,
    private val transactionsHeaderIndexProvider: () -> Int
) : FlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val sheetTopIndex = sheetTopIndexProvider()
        val txHeaderIndex = transactionsHeaderIndexProvider()
        val startIndex = listState.firstVisibleItemIndex

        // Upward free scroll (scrolling down from above Transactions header):
        // clamp so the fling stops with Transactions header cleanly in view at the top.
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

        // Downward free scroll (scrolling up from Transactions / Spend Breakup):
        // clamp at Spend Breakup / sheet top (index 1) so the Forest summary does not auto-appear.
        if (initialVelocity < 0f && startIndex >= sheetTopIndex) {
            var hitSheetTopBoundary = false
            val clampedScope = object : ScrollScope {
                override fun scrollBy(pixels: Float): Float {
                    if (pixels >= 0f) return 0f
                    val sheetInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == sheetTopIndex }
                    if (sheetInfo != null) {
                        val remaining = sheetInfo.offset.toFloat()
                        if (remaining >= 0f) {
                            hitSheetTopBoundary = true
                            return 0f
                        }
                        if (pixels <= remaining) {
                            hitSheetTopBoundary = true
                            return this@performFling.scrollBy(remaining)
                        }
                    } else if (listState.firstVisibleItemIndex < sheetTopIndex) {
                        hitSheetTopBoundary = true
                        return 0f
                    }
                    return this@performFling.scrollBy(pixels)
                }
            }
            val leftover = with(defaultFling) { clampedScope.performFling(initialVelocity) }
            return if (hitSheetTopBoundary) 0f else leftover
        }

        // Downward fling while the Forest summary is already peeking at top -> return cleanly to Home.
        if (initialVelocity < 0f && startIndex == 0) {
            val remainingToTop = listState.firstVisibleItemScrollOffset.toFloat()
            if (remainingToTop > 0f) {
                var prev = 0f
                androidx.compose.animation.core.animate(
                    initialValue = 0f,
                    targetValue = -remainingToTop,
                    initialVelocity = initialVelocity.coerceAtMost(0f),
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 260)
                ) { value, _ ->
                    val delta = value - prev
                    prev = value
                    this@performFling.scrollBy(delta)
                }
            }
            return 0f
        }

        return with(defaultFling) { performFling(initialVelocity) }
    }
}
