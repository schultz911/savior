package com.example.ui.components

import com.example.ui.theme.LocalSavioColors
import com.example.ui.theme.DarkSavioColors
import com.example.ui.theme.SavioDarkInk
import com.example.ui.theme.SavioDarkSurface
import com.example.ui.theme.SavioDarkMuted
import android.content.ComponentName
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ExpenseEntity
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleEntity
import com.example.ui.AiEngineTier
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
import com.example.ui.theme.SavioSpendRoseBg
import com.example.util.ExcelExportHelper
import java.text.NumberFormat
import java.util.Locale

private enum class SettingsSheetType {
    INCOME,
    LIMITS,
    INSTRUMENTS,
    RULES,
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
    onUpdateCurrency: (String) -> Unit,
    onUpdateSalary: (Double) -> Unit,
    onUpdateSavingsGoal: (Double) -> Unit,
    onUpdateBudget: (Double) -> Unit,
    onUpdateApiKey: (String) -> Unit,
    onUpdateCategoryLimits: (Map<String, Double>) -> Unit,
    onAddBlacklistedMerchant: (String) -> Unit,
    onRemoveBlacklistedMerchant: (String) -> Unit,
    onToggleNotification: (Boolean) -> Unit,
    onClearAll: () -> Unit,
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
    onCreateSnapshot: (() -> Unit)? = null,
    onRestoreSnapshot: ((String) -> Unit)? = null,
    legacySnapshotNeedsPassphrase: () -> Boolean = { false },
    merchantRules: List<MerchantRuleEntity> = emptyList(),
    onAddMerchantRule: (pattern: String, category: String, alias: String) -> Unit = { _, _, _ -> },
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
    trailingMedianSpend: Double = 500.0,
    currentThemeMode: com.example.ui.theme.SavioThemeMode = com.example.ui.theme.SavioThemeMode.SYSTEM,
    onUpdateThemeMode: (com.example.ui.theme.SavioThemeMode) -> Unit = {},
    bottomContentPadding: Dp = 24.dp,
    modifier: Modifier = Modifier,
    openIncomeTargets: Boolean = false,
    onIncomeTargetsOpened: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val numberFmt = remember {
        NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 0
        }
    }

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

    var activeSheet by remember { mutableStateOf<SettingsSheetType?>(null) }
    LaunchedEffect(openIncomeTargets) {
        if (openIncomeTargets) {
            activeSheet = SettingsSheetType.INCOME
            onIncomeTargetsOpened()
        }
    }
    var confirmClearAll by remember { mutableStateOf(false) }
    val sampleExpenses = remember(allExpenses) {
        com.example.sms.SampleSmsData.findLegacySamples(allExpenses)
    }
    var samplePreview by remember { mutableStateOf<List<ExpenseEntity>>(emptyList()) }
    if (samplePreview.isNotEmpty()) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { samplePreview = emptyList() },
            title = { Text("Remove demo transactions?") },
            text = {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(samplePreview.size) { index ->
                        val expense = samplePreview[index]
                        Text("${expense.merchantOrRecipient} · ${expense.currency}${expense.amount} · ${expense.monthKey}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveSampleExpenses(samplePreview.map { it.id })
                    samplePreview = emptyList()
                }) { Text("Remove demo transactions") }
            },
            dismissButton = {
                TextButton(onClick = { samplePreview = emptyList() }) { Text("Cancel") }
            }
        )
    }

    val spikeThreshold = (trailingMedianSpend * 4.0).coerceAtLeast(1500.0)
    val activeGuardrailCount = listOf(isVelocityAlertsEnabled, isAnomalyAlertsEnabled, isWeeklyDigestEnabled).count { it }
    val activeLimitCount = remember(categoryLimits) { categoryLimits.count { it.value > 0.0 } }

    val aiShortLabel = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> "Cloud"
        AiEngineTier.ON_DEVICE_AICORE -> "Nano"
        AiEngineTier.LOCAL_RULES -> "Regex"
    }
    val aiCockpitLabel = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> "● Cloud Claude"
        AiEngineTier.ON_DEVICE_AICORE -> "● Gemini Nano"
        AiEngineTier.LOCAL_RULES -> "● Offline Regex"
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
                            label = "App Lock",
                            value = if (isBiometricLockEnabled) "● Biometric ON" else "○ Unlocked",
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
                            value = if (currentSalary > 0) "$currentCurrency${numberFmt.format(currentSalary)} / mo" else "Set salary",
                            valueColor = SavioForestInk,
                            onClick = { activeSheet = SettingsSheetType.INCOME },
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
                    subtitle = listOf(
                        if (currentSavingsGoal > 0) "Goal $currentCurrency${numberFmt.format(currentSavingsGoal)}" else "No savings goal",
                        if (currentBudget > 0) "Cap $currentCurrency${numberFmt.format(currentBudget)}" else "No spend cap"
                    ).joinToString(" · "),
                    trailingText = if (currentSalary > 0) "$currentCurrency${numberFmt.format(currentSalary)}" else "Set",
                    onClick = { activeSheet = SettingsSheetType.INCOME },
                    modifier = Modifier.testTag("settings_row_income")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Category Spend Limits",
                    subtitle = "Alerts at 80% usage and overshoot",
                    trailingText = "$activeLimitCount set",
                    onClick = { activeSheet = SettingsSheetType.LIMITS },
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
                SettingsNavRow(
                    title = "Payment Instruments",
                    subtitle = "Card names, last 4 digits & SMS markers",
                    trailingText = "${instrumentRules.size} ${if (instrumentRules.size == 1) "card" else "cards"}",
                    onClick = { activeSheet = SettingsSheetType.INSTRUMENTS },
                    modifier = Modifier.testTag("instrument_rules_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Merchant Rules & Aliases",
                    subtitle = "100% offline local tagging rules",
                    trailingText = "${merchantRules.size} ${if (merchantRules.size == 1) "rule" else "rules"}",
                    onClick = { activeSheet = SettingsSheetType.RULES },
                    modifier = Modifier.testTag("merchant_rules_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Blacklisted Merchants",
                    subtitle = "Ignored from spend & savings totals",
                    trailingText = "${blacklistedMerchants.size} ignored",
                    onClick = { activeSheet = SettingsSheetType.BLACKLIST },
                    modifier = Modifier.testTag("blacklisted_merchants_card")
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "AI Transaction Intelligence",
                    subtitle = "Cloud AI → On-device AI → Local rules",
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
                    title = "Live Status Bar",
                    subtitle = "Ongoing monthly spend & budget pacing",
                    checked = isNotificationActive,
                    onCheckedChange = onToggleNotification
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Background SMS Capture",
                    subtitle = if (isIgnoringBattery) "Unrestricted background SMS capture" else "Prevent battery saver from delaying bank SMS alerts",
                    trailingBadge = if (isIgnoringBattery) "Active" else "Fix",
                    trailingBadgePositive = isIgnoringBattery,
                    trailingBadgeWarning = !isIgnoringBattery,
                    showChevron = !isIgnoringBattery,
                    onClick = { launchDozeSettings(context) }
                )
                SettingsHairline()
                SettingsNavRow(
                    title = "Velocity, Anomaly & Digest",
                    subtitle = "Median $currentCurrency${numberFmt.format(trailingMedianSpend)} · Spike >$currentCurrency${numberFmt.format(spikeThreshold)}",
                    trailingText = "$activeGuardrailCount/3 ON",
                    onClick = { activeSheet = SettingsSheetType.GUARDRAILS },
                    modifier = Modifier.testTag("spend_guardrails_card")
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Biometric App Lock",
                    subtitle = if (isBiometricLockEnabled) "Locks $timeoutLabel" else "Require fingerprint or PIN on launch",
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
                    subtitle = "Hides preview in Android recent apps switcher",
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
                    subtitle = "AES-256-GCM .savior · Excel · 3 local snapshots",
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
                        subtitle = "${sampleExpenses.size} transactions from earlier versions",
                        onClick = { samplePreview = sampleExpenses },
                        modifier = Modifier.testTag("settings_row_demo_transactions")
                    )
                    SettingsHairline()
                }
                if (confirmClearAll) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SavioSpendRoseBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Erase all transactions?",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSpendRose
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { confirmClearAll = false },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, GlassCardBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SavioSlateBody)
                            }
                            Button(
                                onClick = {
                                    confirmClearAll = false
                                    onClearAll()
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_confirm_clear_all")
                            ) {
                                Text("Erase", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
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
                                text = "Clear All Expenditures",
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
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SavioSpendRose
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
    when (activeSheet) {
        SettingsSheetType.INCOME -> {
            IncomeTargetsActionSheet(
                currentCurrency = currentCurrency,
                currentSalary = currentSalary,
                currentSavingsGoal = currentSavingsGoal,
                currentBudget = currentBudget,
                onSave = { curr, sal, goal, cap ->
                    onUpdateCurrency(curr)
                    onUpdateSalary(sal)
                    onUpdateSavingsGoal(goal)
                    onUpdateBudget(cap)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.LIMITS -> {
            CategoryLimitsActionSheet(
                currency = currentCurrency,
                categoryLimits = categoryLimits,
                onSave = { updated ->
                    onUpdateCategoryLimits(updated)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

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

        SettingsSheetType.RULES -> {
            MerchantRulesActionSheet(
                merchantRules = merchantRules,
                onAddRule = onAddMerchantRule,
                onDeleteRule = onDeleteMerchantRule,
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
                onExportExcel = { ExcelExportHelper.exportExpensesToExcel(context, allExpenses) },
                onTriggerBackupExport = { pass ->
                    activeSheet = null
                    onTriggerBackupExport(pass)
                },
                onTriggerBackupRestore = { pass ->
                    activeSheet = null
                    onTriggerBackupRestore(pass)
                },
                onCreateSnapshot = onCreateSnapshot,
                onRestoreSnapshot = onRestoreSnapshot,
                legacySnapshotNeedsPassphrase = legacySnapshotNeedsPassphrase,
                onDismiss = { activeSheet = null }
            )
        }

        SettingsSheetType.HELP -> {
            SettingsActionSheetScaffold(
                title = "Help & FAQ",
                subtitle = "Local-first personal finance, explained",
                sheetTestTag = "settings_sheet_help",
                onDismiss = { activeSheet = null }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "How automatic SMS capture works",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = SavioSlateDark
                    )
                    Text(
                        text = "Savior reads bank, UPI, and card SMS messages directly on your phone. Nothing leaves your device unless you opt into an external AI key.",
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
                        text = "Credit SMS messages from merchants are matched to recent debits and deducted from net monthly spend. You can also settle or adjust any refund from a transaction's detail sheet.",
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
                        text = "Backups are encrypted with AES-256-GCM using your passphrase (minimum 8 characters). Keep your passphrase safe—Savior cannot recover lost passphrases.",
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
    var launched = false
    val oemIntents = listOf(
        Intent().apply {
            component = ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            putExtra("package_name", context.packageName)
            putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager))
        },
        Intent().apply {
            component = ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity")
        }
    )
    for (oemIntent in oemIntents) {
        try {
            oemIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (context.packageManager.resolveActivity(oemIntent, 0) != null) {
                context.startActivity(oemIntent)
                launched = true
                break
            }
        } catch (_: Exception) {
        }
    }
    if (!launched) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            launched = true
        } catch (_: Exception) {
        }
    }
    if (!launched) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            launched = true
        } catch (_: Exception) {
        }
    }
    if (!launched) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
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
    modifier: Modifier = Modifier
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
            Text(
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
internal fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String = "",
    trailingBadge: String? = null,
    trailingBadgePositive: Boolean = false,
    trailingBadgeWarning: Boolean = false,
    showChevron: Boolean = true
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
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = SavioSlateMuted,
                maxLines = 1,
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
            } else if (trailingText.isNotBlank()) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelMedium.copy(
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
            .clickable { onCheckedChange(!checked) }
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
        val isDark = LocalSavioColors.current === DarkSavioColors
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (isDark) SavioDarkSurface else GlassCardBg,
                checkedTrackColor = if (isDark) SavioPistachio else SavioEmerald,
                uncheckedThumbColor = if (isDark) SavioDarkInk else GlassCardBg,
                uncheckedTrackColor = if (isDark) SavioDarkSurface else GlassCardBorder,
                uncheckedBorderColor = if (isDark) SavioDarkMuted else GlassCardBorder
            ),
            modifier = Modifier
                .semantics { contentDescription = title }
                .let { base -> if (switchTestTag != null) base.testTag(switchTestTag) else base }
        )
    }
}

