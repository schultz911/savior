package com.example.ui.components

import com.example.ui.theme.LocalSavioColors
import com.example.ui.theme.DarkSavioColors
import com.example.ui.theme.SavioDarkInk
import com.example.ui.theme.SavioDarkSurface
import com.example.ui.theme.SavioDarkMuted
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ExpenseEntity
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleEntity
import com.example.ui.AiEngineTier
import com.example.ui.models.InstrumentType
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestAmberValue
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioForestMuted
import com.example.ui.theme.SavioForestSurface
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioGoldNotesBg
import com.example.ui.theme.SavioGoldNotesBorder
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioPistachio
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.util.ExcelExportHelper
import com.example.util.InstrumentResolver

internal class IncomeTargetsSession : androidx.lifecycle.ViewModel() {
    var limits by mutableStateOf<CategoryLimitsDraft?>(null)
    var draft by mutableStateOf<IncomeTargetsDraft?>(null)
    var currencyChange by mutableStateOf<CurrencyChangeDraft?>(null)
}

internal class CurrencyChangeDraft(val target: String, amounts: List<Double>, limits: List<String>) {
    val labels = listOf("Monthly income", "Monthly budget", "Savings goal") + limits
    val fields = androidx.compose.runtime.mutableStateListOf<String>().apply {
        labels.indices.forEach { index ->
            add(amounts.getOrNull(index)?.let { com.example.util.InputValidation.formatEnteredAmount(it) }.orEmpty())
        }
    }
    var enteringAmounts by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var invalidFields by mutableStateOf(emptySet<Int>())
    var currencyError by mutableStateOf<String?>(null)
}

private enum class SettingsSheetType {
    INSTRUMENTS,
    BLACKLIST,
    GUARDRAILS,
    AI,
    VAULT,
    HELP
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentCurrency: String,
    currentSalary: Double,
    currentSavingsGoal: Double,
    currentBudget: Double,
    currentApiKey: String,
    aiEngineTier: AiEngineTier = AiEngineTier.LOCAL_RULES,
    onDeviceAiEnabled: Boolean = false,
    isOnDeviceAiSupported: Boolean = true,
    onToggleOnDeviceAi: (Boolean) -> Unit = {},
    categoryLimits: Map<String, Double>,
    blacklistedMerchants: Set<String>,
    isNotificationActive: Boolean,
    onUpdateCurrency: (String, List<Double>) -> Unit,
    onUpdateTargets: (salary: Double, savingsGoal: Double, budget: Double) -> Unit,
    onUpdateApiKey: (String) -> Boolean,
    onUpdateCategoryLimits: (Map<String, Double>) -> Unit,
    onAddBlacklistedMerchant: (String) -> Unit,
    onRemoveBlacklistedMerchant: (String) -> Unit,
    onToggleNotification: (Boolean) -> Unit,
    onClearAll: (Set<String>) -> Unit,
    onNavigateBack: () -> Unit,
    allExpenses: List<ExpenseEntity> = emptyList(),
    onRemoveSampleExpenses: (List<Long>) -> Unit = {},
    isBiometricLockEnabled: Boolean = false,
    onToggleBiometricLock: (Boolean) -> Unit = {},
    isPrivacyShieldEnabled: Boolean = false,
    onTogglePrivacyShield: (Boolean) -> Unit = {},
    lockTimeoutSeconds: Int = 0,
    onUpdateLockTimeout: (Int) -> Unit = {},
    onTriggerBackupExport: (passphrase: String) -> Unit = {},
    onTriggerBackupRestore: (passphrase: String) -> Unit = {},
    vaultRestoreFailure: String? = null,
    isVaultRestoreBusy: Boolean = false,
    vaultRestoreSuccessCount: Int = 0,
    onDismissVaultRestoreFailure: () -> Unit = {},
    onCreateSnapshot: (suspend () -> Result<Unit>)? = null,
    onRestoreSnapshot: (suspend (String) -> Result<Unit>)? = null,
    legacySnapshotNeedsPassphrase: () -> Boolean = { false },
    merchantRules: List<MerchantRuleEntity> = emptyList(),
    onAddMerchantRule: (pattern: String, category: String, alias: String, reviewed: com.example.data.ReviewedRule?) -> Unit = { _, _, _, _ -> },
    onDeleteMerchantRule: (Long) -> Unit = {},
    instrumentRules: List<InstrumentRuleEntity> = emptyList(),
    onEditInstrumentRule: (InstrumentRuleEntity) -> Unit = {},
    onDeleteInstrumentRule: (Long) -> Unit = {},
    isVelocityAlertsEnabled: Boolean = true,
    onToggleVelocityAlerts: (Boolean) -> Unit = {},
    isAnomalyAlertsEnabled: Boolean = true,
    onToggleAnomalyAlerts: (Boolean) -> Unit = {},
    isWeeklyDigestEnabled: Boolean = true,
    onToggleWeeklyDigest: (Boolean) -> Unit = {},
    trailingMedianSpend: Double? = null,
    currentThemeMode: com.example.ui.theme.SavioThemeMode = com.example.ui.theme.SavioThemeMode.SYSTEM,
    onUpdateThemeMode: (com.example.ui.theme.SavioThemeMode) -> Unit = {},
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier,
    openIncomeTargets: Boolean = false,
    onIncomeTargetsOpened: () -> Unit = {},
    notificationsAllowed: Boolean = true,
    alertsAllowed: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isIgnoringBattery by remember {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        mutableStateOf(pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                isIgnoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cloudFailureMessage by com.example.ai.CloudRetryControl.message.collectAsStateWithLifecycle()
    val isExcelExporting by ExcelExportHelper.isExporting.collectAsStateWithLifecycle()
    val excelExportFailure by ExcelExportHelper.failure.collectAsStateWithLifecycle()

    val targets = androidx.lifecycle.viewmodel.compose.viewModel<IncomeTargetsSession>()
    fun openTargets() {
        if (targets.draft == null) targets.draft = IncomeTargetsDraft(
            currentCurrency, currentSalary, currentSavingsGoal, currentBudget
        )
    }
    val rulesSession = androidx.lifecycle.viewmodel.compose.viewModel<MerchantRulesSession>()
    var activeSheet by remember { mutableStateOf<SettingsSheetType?>(null) }
    LaunchedEffect(vaultRestoreSuccessCount) {
        if (vaultRestoreSuccessCount > 0 && activeSheet == SettingsSheetType.VAULT) activeSheet = null
    }
    LaunchedEffect(openIncomeTargets) {
        if (openIncomeTargets) {
            openTargets()
            onIncomeTargetsOpened()
        }
    }
    var confirmClearAll by remember { mutableStateOf(false) }
    if (confirmClearAll) {
        SavioDeleteConfirmation(
            title = "Erase all transactions?",
            message = pluralStringResource(R.plurals.erase_scope, allExpenses.size, allExpenses.size),
            confirmLabel = "Erase all transactions",
            onDismiss = { confirmClearAll = false },
            onConfirm = {
                confirmClearAll = false
                onClearAll(allExpenses.mapTo(mutableSetOf()) { it.portableId })
            }
        )
    }
    val sampleExpenses = remember(allExpenses) {
        com.example.sms.SampleSmsData.findLegacySamples(allExpenses)
    }
    var samplePreview by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }
    if (samplePreview.isNotEmpty()) {
        SavioDeleteConfirmation(
            title = "Remove demo transactions?",
            deletingIds = samplePreview.map { it.id }.toSet(),
            message = pluralStringResource(R.plurals.demo_scope, samplePreview.size, samplePreview.size),
            confirmLabel = "Remove demo transactions",
            onDismiss = { samplePreview = emptyList() },
            onConfirm = {
                onRemoveSampleExpenses(samplePreview.map { it.id })
                samplePreview = emptyList()
            },
            removalRows = samplePreview
        )
    }

    val spikeThreshold = com.example.engine.SpendLedger.highValueAlertThreshold(trailingMedianSpend ?: com.example.engine.SpendLedger.DEFAULT_MEDIAN_FALLBACK)
    val activeGuardrailCount = listOf(isVelocityAlertsEnabled, isAnomalyAlertsEnabled, isWeeklyDigestEnabled).count { it }
    val activeLimitCount = remember(categoryLimits) { com.example.ui.activeCurrencyLimits(categoryLimits).size }

    val aiShortLabel = if (cloudFailureMessage != null && currentApiKey.isNotBlank()) "Fallback" else when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> "Cloud"
        AiEngineTier.ON_DEVICE_AICORE -> "Device"
        AiEngineTier.LOCAL_RULES -> "Local rules"
    }
    val aiCockpitLabel = if (cloudFailureMessage != null && currentApiKey.isNotBlank()) "Cloud unavailable" else when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> "● OpenRouter configured"
        AiEngineTier.ON_DEVICE_AICORE -> "● On-device AI"
        AiEngineTier.LOCAL_RULES -> "● Local rules"
    }
    val timeoutLabel = when (lockTimeoutSeconds) {
        0 -> "immediately"
        30 -> "after 30s"
        60 -> "after 1m"
        300 -> "after 5m"
        else -> "after ${lockTimeoutSeconds}s"
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(GlassBackground)
            .testTag("settings_full_window"),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Deep Banknote Forest Status Cockpit + Rising 28dp Warm Ivory Lip
        item(key = "settings_status_cockpit") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SavioForestBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 2.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "System health & ledger preferences",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = SavioForestMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsCockpitTile(
                            label = "SMS Capture",
                            value = if (isIgnoringBattery) "● Background Active" else "▲ Battery Fix Needed",
                            valueColor = if (isIgnoringBattery) SavioPistachio else SavioForestAmberValue,
                            onClick = { launchDozeSettings(context) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("battery_optimization_card")
                        )
                        SettingsCockpitTile(
                            label = "Vault Lock",
                            value = if (isBiometricLockEnabled) "● On" else "○ Off",
                            valueColor = if (isBiometricLockEnabled) SavioPistachio else SavioForestInk,
                            onClick = { onToggleBiometricLock(!isBiometricLockEnabled) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsCockpitTile(
                            label = "Monthly Baseline",
                            value = "Set salary",
                            valueContent = if (currentSalary > 0) {
                                {
                                    AdaptiveAmount(
                                        label = "Monthly salary",
                                        amount = currentSalary,
                                        currency = currentCurrency,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold),
                                        ink = SavioForestInk,
                                        chipBackground = SavioForestSurface,
                                        displaySuffix = " / mo"
                                    )
                                }
                            } else null,
                            valueColor = SavioForestInk,
                            onClick = { openTargets() },
                            modifier = Modifier.weight(1f)
                        )
                        SettingsCockpitTile(
                            label = "AI Classifier",
                            value = aiCockpitLabel,
                            valueColor = SavioPistachio,
                            onClick = { activeSheet = SettingsSheetType.AI },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(GlassBackground)
                )
            }
        }

        // 2. Group 1 — MONEY & LIMITS
        item(key = "settings_group_money") {
            SettingsGroupBlock(
                title = "MONEY & LIMITS",
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                SettingsNavRow(
                    title = "Income & Savings Targets",
                    subtitle = "",
                    subtitleContent = {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsTargetSummary("Savings goal", "Goal ", currentSavingsGoal, currentCurrency, "No savings goal")
                            SettingsTargetSummary("Monthly budget", "Budget ", currentBudget, currentCurrency, "No monthly budget")
                        }
                    },
                    trailingText = if (currentSalary > 0) "" else "Set",
                    trailingContent = if (currentSalary > 0) {
                        {
                            Box(Modifier.widthIn(max = 116.dp)) {
                                SettingsTargetSummary("Monthly salary", "", currentSalary, currentCurrency, "")
                            }
                        }
                    } else null,
                    onClick = { openTargets() },
                    modifier = Modifier.testTag("settings_row_income")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Category Spend Limits",
                    subtitle = categoryAlertHint(alertsAllowed),
                    trailingText = "$activeLimitCount set",
                    onClick = { targets.limits = CategoryLimitsDraft(categoryLimits) },
                    modifier = Modifier.testTag("settings_row_limits")
                )
            }
        }

        // 3. Group 2 — AUTOMATION & RULES
        item(key = "settings_group_automation") {
            SettingsGroupBlock(
                title = "AUTOMATION & RULES",
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                val instrumentTypes = remember(instrumentRules) {
                    instrumentRules.groupingBy(InstrumentResolver::ruleType).eachCount()
                }
                val cardCount = instrumentTypes[InstrumentType.CARD] ?: 0
                val accountCount = instrumentTypes[InstrumentType.BANK_ACCOUNT] ?: 0
                val otherCount = instrumentRules.size - cardCount - accountCount
                SettingsNavRow(
                    title = "Payment Instruments",
                    subtitle = listOfNotNull(
                        pluralStringResource(R.plurals.settings_instrument_cards, cardCount, cardCount),
                        pluralStringResource(R.plurals.settings_instrument_accounts, accountCount, accountCount),
                        if (otherCount > 0) "$otherCount other" else null
                    ).joinToString(" · "),
                    onClick = { activeSheet = SettingsSheetType.INSTRUMENTS },
                    modifier = Modifier.testTag("instrument_rules_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Merchant Rules & Aliases",
                    subtitle = "Rules match on this device",
                    trailingText = pluralStringResource(R.plurals.rule_count, merchantRules.size, merchantRules.size),
                    onClick = { rulesSession.draft = MerchantRuleDraft() },
                    modifier = Modifier.testTag("merchant_rules_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Blacklisted Merchants",
                    subtitle = "Hide exact matches from Ledger and totals",
                    trailingText = "${blacklistedMerchants.size} ignored",
                    onClick = { activeSheet = SettingsSheetType.BLACKLIST },
                    modifier = Modifier.testTag("blacklisted_merchants_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "AI Transaction Intelligence",
                    subtitle = "Manage cloud and on-device processing",
                    trailingBadge = aiShortLabel,
                    trailingBadgePositive = aiEngineTier != AiEngineTier.LOCAL_RULES,
                    onClick = { activeSheet = SettingsSheetType.AI },
                    modifier = Modifier.testTag("settings_row_ai")
                )
            }
        }

        // 4. Group 3 — CAPTURE, ALERTS & PRIVACY
        item(key = "settings_group_capture_privacy") {
            SettingsGroupBlock(
                title = "CAPTURE, ALERTS & PRIVACY",
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                SettingsSwitchRow(
                    title = "Live bar",
                    subtitle = if (notificationsAllowed) {
                        "Ongoing monthly spend & budget pacing"
                    } else {
                        "Notifications off in Android"
                    },
                    checked = isNotificationActive,
                    onCheckedChange = onToggleNotification
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Background activity",
                    subtitle = if (isIgnoringBattery) "Battery optimization is off for Savior" else "Android may delay background checks. Select Savior in battery settings to review.",
                    showChevron = true,
                    onClick = { launchDozeSettings(context) }
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Spending alerts and weekly digest",
                    subtitle = "",
                    subtitleContent = {
                        Column {
                            AlertAmounts(trailingMedianSpend, spikeThreshold, currentCurrency)
                            if (!alertsAllowed) Text("Notifications off in Android", style = MaterialTheme.typography.bodySmall)
                        }
                    },
                    trailingText = if (alertsAllowed) "$activeGuardrailCount/3 ON" else "$activeGuardrailCount/3 saved",
                    onClick = { activeSheet = SettingsSheetType.GUARDRAILS },
                    modifier = Modifier.testTag("spend_guardrails_card")
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Vault Lock",
                    subtitle = if (isBiometricLockEnabled) "Locks $timeoutLabel" else "Require your device screen lock or biometrics",
                    checked = isBiometricLockEnabled,
                    onCheckedChange = onToggleBiometricLock
                )
                if (isBiometricLockEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Timeout",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, label) ->
                            val selected = lockTimeoutSeconds == sec
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (selected) SavioEmerald else GlassSurfaceTranslucent,
                                border = BorderStroke(1.dp, if (selected) SavioEmerald else GlassCardBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { onUpdateLockTimeout(sec) }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) SavioOnAccent else SavioSlateDark,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Recents Privacy Shield",
                    subtitle = "Hides Savior in Recents and blocks screenshots",
                    checked = isPrivacyShieldEnabled,
                    onCheckedChange = onTogglePrivacyShield
                )
                SettingsHairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioSlateDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.example.ui.theme.SavioThemeMode.entries.forEach { mode ->
                            val selected = currentThemeMode == mode
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (selected) SavioEmerald else GlassSurfaceTranslucent,
                                border = BorderStroke(1.dp, if (selected) SavioEmerald else GlassCardBorder),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { onUpdateThemeMode(mode) }
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) SavioOnAccent else SavioSlateDark,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Group 4 — VAULT & DATA
        item(key = "settings_group_vault") {
            SettingsGroupBlock(
                title = "VAULT & DATA",
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                SettingsNavRow(
                    title = "Encrypted Vault & Excel Export",
                    subtitle = "AES-256-GCM .savior · Excel · Local snapshots",
                    trailingText = if (isExcelExporting) "Exporting…" else "",
                    onClick = { activeSheet = SettingsSheetType.VAULT },
                    modifier = Modifier.testTag("settings_row_vault")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Help & FAQ",
                    subtitle = "How local SMS capture, refunds & vaults work",
                    trailingText = "Guide",
                    onClick = { activeSheet = SettingsSheetType.HELP },
                    modifier = Modifier.testTag("settings_row_help")
                )
                SettingsHairline()
                if (sampleExpenses.isNotEmpty()) {
                    SettingsNavRow(
                        title = "Review demo transactions",
                        subtitle = pluralStringResource(R.plurals.demo_transactions, sampleExpenses.size, sampleExpenses.size),
                        onClick = { samplePreview = sampleExpenses },
                        modifier = Modifier.testTag("settings_row_demo_transactions")
                    )
                    SettingsHairline()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmClearAll = true }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("settings_row_clear_all"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Erase all transactions",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSpendRose
                        )
                        Text(
                            text = "Permanently removes local transaction history",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                            color = SavioSlateMuted
                        )
                    }
                }
            }
        }

        // 6. Quiet Savio₹ Branding Footer
        item(key = "settings_branding_footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Savio₹ · \"Be the savior your money needs.\"",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = SavioSlateBody,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Developed by Kiran Saldanha · v${com.example.BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = SavioSlateMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // ==================== ACTION-SHEET STACK DETAIL DRAWERS ====================
    targets.draft?.takeIf { targets.currencyChange == null }?.let { draft ->
        IncomeTargetsActionSheet(
            draft = draft,
            onSave = { curr, sal, goal, cap ->
                if (curr != currentCurrency) {
                    onUpdateCurrency(curr, listOf(sal, cap, goal))
                } else {
                    onUpdateTargets(sal, goal, cap)
                    targets.draft = null
                }
            },
            onDismiss = { targets.draft = null }
        )
    }

    targets.limits?.let { draft ->
        CategoryLimitsActionSheet(
            alertsAllowed = alertsAllowed,
            currency = currentCurrency,
            categoryLimits = categoryLimits,
            draft = draft,
            onSave = { updated ->
                onUpdateCategoryLimits(updated)
                targets.limits = null
            },
            onClearInactiveLimit = { onUpdateCategoryLimits(mapOf(it to 0.0)) },
            onDismiss = { targets.limits = null }
        )
    }

    rulesSession.draft?.let { draft ->
        MerchantRulesActionSheet(
            draft = draft,
            merchantRules = merchantRules,
            onAddRule = onAddMerchantRule,
            onDeleteRule = onDeleteMerchantRule,
            onDismiss = { rulesSession.draft = null }
        )
    }
    when (activeSheet) {
        SettingsSheetType.INSTRUMENTS -> {
            InstrumentRulesActionSheet(
                instrumentRules = instrumentRules,
                onEditRule = { rule ->
                    activeSheet = null
                    onEditInstrumentRule(rule)
                },
                onDeleteRule = onDeleteInstrumentRule,
                onAddRule = {
                    activeSheet = null
                    onEditInstrumentRule(InstrumentRuleEntity())
                },
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.BLACKLIST -> {
            BlacklistActionSheet(
                blacklistedMerchants = blacklistedMerchants,
                onAdd = onAddBlacklistedMerchant,
                onRemove = onRemoveBlacklistedMerchant,
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.GUARDRAILS -> {
            GuardrailsActionSheet(
                alertsAllowed = alertsAllowed,
                currency = currentCurrency,
                trailingMedianSpend = trailingMedianSpend,
                spikeThreshold = spikeThreshold,
                isVelocityEnabled = isVelocityAlertsEnabled,
                onToggleVelocity = onToggleVelocityAlerts,
                isAnomalyEnabled = isAnomalyAlertsEnabled,
                onToggleAnomaly = onToggleAnomalyAlerts,
                isWeeklyDigestEnabled = isWeeklyDigestEnabled,
                onToggleWeeklyDigest = onToggleWeeklyDigest,
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.AI -> {
            AiEngineActionSheet(
                currentApiKey = currentApiKey,
                aiEngineTier = aiEngineTier,
                onDeviceAiEnabled = onDeviceAiEnabled,
                isOnDeviceAiSupported = isOnDeviceAiSupported,
                cloudFailureMessage = cloudFailureMessage,
                onUpdateApiKey = onUpdateApiKey,
                onToggleOnDeviceAi = onToggleOnDeviceAi,
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.VAULT -> {
            VaultDataActionSheet(
                isExcelExporting = isExcelExporting,
                excelExportFailure = excelExportFailure,
                onDismissExcelFailure = ExcelExportHelper::dismissFailure,
                onExportExcel = { ExcelExportHelper.exportExpensesToExcel(context, allExpenses) },
                onTriggerBackupExport = { pass ->
                    activeSheet = null
                    onTriggerBackupExport(pass)
                },
                onTriggerBackupRestore = onTriggerBackupRestore,
                vaultRestoreFailure = vaultRestoreFailure,
                isVaultRestoreBusy = isVaultRestoreBusy,
                onDismissVaultRestoreFailure = onDismissVaultRestoreFailure,
                onCreateSnapshot = onCreateSnapshot,
                onRestoreSnapshot = onRestoreSnapshot,
                legacySnapshotNeedsPassphrase = legacySnapshotNeedsPassphrase,
                onDismiss = {
                    onDismissVaultRestoreFailure()
                    activeSheet = null
                }
            )
        }

        SettingsSheetType.HELP -> {
            SettingsActionSheetScaffold(
                title = "Help & FAQ",
                subtitle = "Local-first personal finance, explained",
                sheetTestTag = "settings_sheet_help",
                onDismiss = { activeSheet = null }
            ) {
                Column(modifier = Modifier.widthIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "How automatic SMS capture works",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                    Text(
                        text = "Savior parses bank, UPI, and card SMS on your phone by default. Online exchange-rate lookups use the currency pair and transaction date. If you enable OpenRouter, Savior may send eligible bank SMS in full for classification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SavioSlateBody
                    )
                    SettingsHairline()
                    Text(
                        text = "How refunds and reversals are paired",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                    Text(
                        text = "Savior looks for a matching purchase for each confirmed refund. A linked refund reduces the original purchase. If there’s no clear match, the refund appears separately. Edit manual refunds in Transaction Details. To change a linked refund, review its separate transaction in Ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SavioSlateBody
                    )
                    SettingsHairline()
                    Text(
                        text = "Encrypted .savior vaults",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                    Text(
                        text = "Exported Vaults use your passphrase (at least 8 characters). New local snapshots use this device’s key. Older snapshots may need their original passphrase. Keep your passphrase safe—Savior cannot recover lost passphrases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SavioSlateBody
                    )
                }
            }
        }

        null -> Unit
    }
}

private fun launchDozeSettings(context: Context) {
    // Some Android builds only expose the general app settings page.
    for (intent in listOf(
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        Intent(Settings.ACTION_SETTINGS)
    )) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: android.content.ActivityNotFoundException) {
            continue
        } catch (_: SecurityException) {
            continue
        }
    }
}

// ==================== SHARED SETTINGS BUILDING BLOCKS ====================

@Composable
private fun SettingsCockpitTile(
    label: String,
    value: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueContent: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = SavioForestSurface,
        border = BorderStroke(1.dp, SavioForestInk.copy(alpha = 0.12f)),
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = SavioForestMuted,
                maxLines = 1
            )
            if (valueContent != null) valueContent() else Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SettingsGroupBlock(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp
            ),
            color = SavioSlateMuted,
            modifier = Modifier
                .padding(start = 4.dp, bottom = 6.dp)
                .semantics { heading() }
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
internal fun SettingsHairline() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(GlassCardBorderSubtle)
    )
}

@Composable
private fun SettingsTargetSummary(label: String, prefix: String, amount: Double, currency: String, emptyText: String) {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, fontFeatureSettings = "tnum")
    if (amount > 0) {
        AdaptiveAmount(
            label = label,
            amount = amount,
            currency = currency,
            style = style,
            ink = SavioSlateMuted,
            chipBackground = GlassCardBg,
            displayPrefix = prefix
        )
    } else {
        Text(emptyText, style = style, color = SavioSlateMuted)
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String = "",
    trailingBadge: String? = null,
    trailingBadgePositive: Boolean = false,
    trailingBadgeWarning: Boolean = false,
    showChevron: Boolean = true,
    subtitleContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = SavioSlateDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (subtitleContent != null) subtitleContent() else Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    textDirection = TextDirection.ContentOrLtr,
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = SavioSlateMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (trailingBadge != null) {
                val bg = when {
                    trailingBadgeWarning -> SavioGoldNotesBg
                    trailingBadgePositive -> SavioEmeraldContainer
                    else -> GlassSurfaceTranslucent
                }
                val border = when {
                    trailingBadgeWarning -> SavioGoldNotesBorder
                    trailingBadgePositive -> SavioEmeraldBorder
                    else -> GlassCardBorder
                }
                val fg = when {
                    trailingBadgeWarning -> SavioGoldNotes
                    trailingBadgePositive -> com.example.ui.theme.SavioAccentText
                    else -> SavioSlateBody
                }
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = bg,
                    border = BorderStroke(1.dp, border)
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = fg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else if (trailingContent != null) {
                trailingContent()
            } else if (trailingText.isNotBlank()) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        textDirection = TextDirection.ContentOrLtr,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = SavioSlateMuted
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SavioSlateSubtle,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    switchTestTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .let { base -> if (switchTestTag != null) base.testTag(switchTestTag) else base }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = SavioSlateDark
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = SavioSlateMuted
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = savioSwitchColors()
        )
    }
}

@Composable
internal fun savioSwitchColors(
    checkedTrack: Color = SavioEmerald,
    darkCheckedTrack: Color = SavioPistachio,
    checkedThumb: Color? = null
): SwitchColors {
    val isDark = LocalSavioColors.current === DarkSavioColors
    return SwitchDefaults.colors(
        checkedThumbColor = checkedThumb ?: if (isDark) SavioDarkSurface else GlassCardBg,
        checkedTrackColor = if (isDark) darkCheckedTrack else checkedTrack,
        uncheckedThumbColor = if (isDark) SavioDarkInk else SavioSlateMuted,
        uncheckedTrackColor = if (isDark) SavioDarkSurface else GlassCardBorder,
        uncheckedBorderColor = if (isDark) SavioDarkMuted else SavioSlateMuted
    )
}
