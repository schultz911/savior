package com.example.ui.components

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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.OpenRouterCategorizer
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
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioPistachio
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import com.example.ui.theme.savioOutlinedTextFieldColors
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
    isAiCoreForceEnabled: Boolean = false,
    onToggleAiCoreForce: (Boolean) -> Unit = {},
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
    isBiometricLockEnabled: Boolean = false,
    onToggleBiometricLock: (Boolean) -> Unit = {},
    isPrivacyShieldEnabled: Boolean = false,
    onTogglePrivacyShield: (Boolean) -> Unit = {},
    lockTimeoutSeconds: Int = 0,
    onUpdateLockTimeout: (Int) -> Unit = {},
    onTriggerBackupExport: (passphrase: String) -> Unit = {},
    onTriggerBackupRestore: (passphrase: String) -> Unit = {},
    onCreateSnapshot: (() -> Unit)? = null,
    onRestoreSnapshot: (() -> Unit)? = null,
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
    modifier: Modifier = Modifier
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
    var confirmClearAll by remember { mutableStateOf(false) }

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
                    subtitle = "Goal $currentCurrency${numberFmt.format(currentSavingsGoal)} · Cap $currentCurrency${numberFmt.format(currentBudget)}",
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
                                    containerColor = SavioSpendRose,
                                    contentColor = SavioForestInk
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
                isAiCoreForceEnabled = isAiCoreForceEnabled,
                cloudFailureMessage = cloudFailureMessage,
                onUpdateApiKey = onUpdateApiKey,
                onToggleAiCoreForce = onToggleAiCoreForce,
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
private fun SettingsGroupBlock(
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
private fun SettingsHairline() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(GlassCardBorderSubtle)
    )
}

@Composable
private fun SettingsNavRow(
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
                    trailingBadgePositive -> SavioEmerald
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
private fun SettingsSwitchRow(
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GlassCardBg,
                checkedTrackColor = SavioEmerald,
                uncheckedThumbColor = GlassCardBg,
                uncheckedTrackColor = GlassCardBorder,
                uncheckedBorderColor = GlassCardBorder
            ),
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsActionSheetScaffold(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    sheetTestTag: String,
    content: @Composable () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag(sheetTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = SavioSlateDark
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = SavioSlateMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = SavioSlateBody,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun SettingsNumericInlineRow(
    label: String,
    prefix: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "0"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = SavioSlateMuted
        )
        Spacer(modifier = Modifier.width(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = com.example.ui.theme.SavioAccentText
            )
            Spacer(modifier = Modifier.width(3.dp))
            Box(contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateSubtle,
                        textAlign = TextAlign.End
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = { input ->
                        onValueChange(input.filter { it.isDigit() })
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    cursorBrush = SolidColor(SavioEmerald),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                        color = SavioSlateDark,
                        textAlign = TextAlign.End
                    ),
                    modifier = Modifier.width(110.dp)
                )
            }
        }
    }
}

// ==================== ACTION-SHEET IMPLEMENTATIONS ====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomeTargetsActionSheet(
    currentCurrency: String,
    currentSalary: Double,
    currentSavingsGoal: Double,
    currentBudget: Double,
    onSave: (String, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCurrency by remember(currentCurrency) { mutableStateOf(currentCurrency) }
    var salaryText by remember(currentSalary) { mutableStateOf(if (currentSalary > 0) currentSalary.toInt().toString() else "") }
    var goalText by remember(currentSavingsGoal) { mutableStateOf(if (currentSavingsGoal > 0) currentSavingsGoal.toInt().toString() else "") }
    var capText by remember(currentBudget) { mutableStateOf(if (currentBudget > 0) currentBudget.toInt().toString() else "") }
    val currencies = remember { listOf("₹", "$", "€", "£", "CA$", "AU$") }

    SettingsActionSheetScaffold(
        title = "Income & Savings Targets",
        subtitle = "Savings = Salary minus Net Monthly Spends",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_income"
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            currencies.forEach { curr ->
                val isSelected = selectedCurrency == curr
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isSelected) SavioEmerald else GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, if (isSelected) SavioEmerald else GlassCardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { selectedCurrency = curr }
                ) {
                    Text(
                        text = curr,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) SavioOnAccent else SavioSlateDark,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsNumericInlineRow(
                    label = "Monthly Take-Home Salary",
                    prefix = selectedCurrency,
                    value = salaryText,
                    onValueChange = { salaryText = it }
                )
                SettingsHairline()
                SettingsNumericInlineRow(
                    label = "Monthly Savings Goal",
                    prefix = selectedCurrency,
                    value = goalText,
                    onValueChange = { goalText = it }
                )
                SettingsHairline()
                SettingsNumericInlineRow(
                    label = "Monthly Spend Cap",
                    prefix = selectedCurrency,
                    value = capText,
                    onValueChange = { capText = it }
                )
            }
        }

        Button(
            onClick = {
                onSave(
                    selectedCurrency,
                    salaryText.toDoubleOrNull() ?: 0.0,
                    goalText.toDoubleOrNull() ?: 0.0,
                    capText.toDoubleOrNull() ?: 0.0
                )
            },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save Targets", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun CategoryLimitsActionSheet(
    currency: String,
    categoryLimits: Map<String, Double>,
    onSave: (Map<String, Double>) -> Unit,
    onDismiss: () -> Unit
) {
    val localLimits = remember(categoryLimits) {
        mutableStateMapOf<String, String>().apply {
            for (cat in OpenRouterCategorizer.KNOWN_CATEGORIES) {
                val lim = categoryLimits[cat] ?: 0.0
                if (lim > 0) put(cat, lim.toInt().toString())
            }
        }
    }

    SettingsActionSheetScaffold(
        title = "Category Spend Limits",
        subtitle = "Alerts trigger at 80% usage and when overshooting",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_limits"
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenRouterCategorizer.KNOWN_CATEGORIES.forEachIndexed { idx, cat ->
                    if (idx > 0) SettingsHairline()
                    SettingsNumericInlineRow(
                        label = cat,
                        prefix = currency,
                        value = localLimits[cat] ?: "",
                        onValueChange = { localLimits[cat] = it },
                        placeholder = "No limit"
                    )
                }
            }
        }

        Button(
            onClick = {
                val cleaned = buildMap<String, Double> {
                    localLimits.forEach { (cat, raw) ->
                        val v = raw.toDoubleOrNull() ?: 0.0
                        if (v > 0.0) put(cat, v)
                    }
                }
                onSave(cleaned)
            },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save Category Limits", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun InlineConfirmDeleteControl(
    isPending: Boolean,
    contentDescription: String,
    deleteTag: String,
    confirmTag: String,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    if (isPending) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = SavioSpendRose,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onConfirmDelete)
                .testTag(confirmTag)
        ) {
            Text(
                text = "Delete?",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = SavioForestInk,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
            )
        }
    } else {
        IconButton(
            onClick = onRequestDelete,
            modifier = Modifier
                .size(48.dp)
                .testTag(deleteTag)
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = contentDescription,
                tint = SavioSpendRose,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun InstrumentRulesActionSheet(
    instrumentRules: List<InstrumentRuleEntity>,
    onEditRule: (InstrumentRuleEntity) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onAddRule: () -> Unit,
    onDismiss: () -> Unit
) {
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    SettingsActionSheetScaffold(
        title = "Payment Instruments",
        subtitle = "Tap any card or account to edit last 4 digits & SMS markers",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_instruments"
    ) {
        Text(
            text = "Tip: Match card SMS by last 4 digits (e.g. 4242) or bank phrase (e.g. HDFC Regalia).",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = SavioSlateMuted
        )
        if (instrumentRules.isEmpty()) {
            Text(
                text = "No custom instruments configured yet. Add one below or tap any unidentified instrument badge.",
                style = MaterialTheme.typography.bodySmall,
                color = SavioSlateMuted
            )
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    instrumentRules.forEachIndexed { idx, rule ->
                        if (idx > 0) SettingsHairline()
                        val markers = rule.getMarkerList()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditRule(rule) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.canonicalName.ifBlank { "${rule.bankName} ${rule.cardOrAccountName}".trim() },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (rule.last4.isNotBlank()) append("••${rule.last4}")
                                        if (markers.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append("${markers.size} marker${if (markers.size == 1) "" else "s"}")
                                        }
                                    }.ifBlank { "Tap to configure" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = SavioSlateMuted
                                )
                            }
                            InlineConfirmDeleteControl(
                                isPending = pendingDeleteId == rule.id,
                                contentDescription = "Delete instrument",
                                deleteTag = "settings_delete_instrument_${rule.id}",
                                confirmTag = "settings_confirm_delete_instrument_${rule.id}",
                                onRequestDelete = { pendingDeleteId = rule.id },
                                onConfirmDelete = {
                                    pendingDeleteId = null
                                    onDeleteRule(rule.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onAddRule,
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("+ Add Instrument Rule", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantRulesActionSheet(
    merchantRules: List<MerchantRuleEntity>,
    onAddRule: (pattern: String, category: String, alias: String) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var patternInput by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Food & Dining") }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    SettingsActionSheetScaffold(
        title = "Merchant Rules & Aliases",
        subtitle = "100% offline local SMS auto-categorization",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_rules"
    ) {
        Text(
            text = "Tip: Enter a keyword from the bank SMS (e.g. SWIGGY or UBER) to tag and rename future matches.",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = SavioSlateMuted
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ActionSheetInlineFieldRow(
                    label = "SMS Pattern",
                    value = patternInput,
                    placeholder = "e.g. SWIGGY",
                    onValueChange = { patternInput = it },
                    isMonospace = true
                )
                SettingsHairline()
                ActionSheetInlineFieldRow(
                    label = "Display Alias",
                    value = aliasInput,
                    placeholder = "Optional…",
                    onValueChange = { aliasInput = it }
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OpenRouterCategorizer.KNOWN_CATEGORIES.forEach { cat ->
                val active = selectedCategory == cat
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (active) SavioEmerald else GlassSurfaceTranslucent,
                    border = BorderStroke(1.dp, if (active) SavioEmerald else GlassCardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { selectedCategory = cat }
                ) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (active) SavioOnAccent else SavioSlateDark,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Button(
            onClick = {
                val p = patternInput.trim()
                if (p.isNotBlank()) {
                    onAddRule(p, selectedCategory, aliasInput.trim())
                    patternInput = ""
                    aliasInput = ""
                }
            },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Text("+ Save Rule for $selectedCategory", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }

        if (merchantRules.isNotEmpty()) {
            Text(
                text = "ACTIVE RULES (${merchantRules.size})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                ),
                color = SavioSlateMuted
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    merchantRules.forEachIndexed { idx, rule ->
                        if (idx > 0) SettingsHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append(rule.merchantPattern)
                                        if (rule.normalizedAlias.isNotBlank()) {
                                            append(" → ")
                                            append(rule.normalizedAlias)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = rule.assignedCategory,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = com.example.ui.theme.SavioAccentText
                                )
                            }
                            InlineConfirmDeleteControl(
                                isPending = pendingDeleteId == rule.id,
                                contentDescription = "Delete rule",
                                deleteTag = "settings_delete_rule_${rule.id}",
                                confirmTag = "settings_confirm_delete_rule_${rule.id}",
                                onRequestDelete = { pendingDeleteId = rule.id },
                                onConfirmDelete = {
                                    pendingDeleteId = null
                                    onDeleteRule(rule.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlacklistActionSheet(
    blacklistedMerchants: Set<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }

    SettingsActionSheetScaffold(
        title = "Blacklisted Merchants",
        subtitle = "Ignored from monthly spend and savings totals",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_blacklist"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Merchant name…") },
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val m = input.trim()
                    if (m.isNotBlank()) {
                        onAdd(m)
                        input = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.height(52.dp)
            ) {
                Text("+ Add", fontWeight = FontWeight.Bold, color = SavioSlateDark)
            }
        }

        if (blacklistedMerchants.isEmpty()) {
            Text(
                text = "No merchants blacklisted yet.",
                style = MaterialTheme.typography.bodySmall,
                color = SavioSlateMuted
            )
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    blacklistedMerchants.sorted().forEachIndexed { idx, merchant ->
                        if (idx > 0) SettingsHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = merchant,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SavioSlateDark
                            )
                            TextButton(onClick = { onRemove(merchant) }) {
                                Text("Remove", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = com.example.ui.theme.SavioAccentText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardrailsActionSheet(
    currency: String,
    trailingMedianSpend: Double,
    spikeThreshold: Double,
    isVelocityEnabled: Boolean,
    onToggleVelocity: (Boolean) -> Unit,
    isAnomalyEnabled: Boolean,
    onToggleAnomaly: (Boolean) -> Unit,
    isWeeklyDigestEnabled: Boolean,
    onToggleWeeklyDigest: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val numberFmt = remember { NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 } }
    SettingsActionSheetScaffold(
        title = "Velocity, Anomaly & Digest",
        subtitle = "30-day median $currency${numberFmt.format(trailingMedianSpend)} · Spike >$currency${numberFmt.format(spikeThreshold)}",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_guardrails"
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SettingsSwitchRow(
                    title = "Proactive Velocity Warnings",
                    subtitle = "Alerts when burn pace runs >30% ahead of budget",
                    checked = isVelocityEnabled,
                    onCheckedChange = onToggleVelocity
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "High-Value Anomaly Alerts",
                    subtitle = "Flags debits exceeding 4× your trailing median",
                    checked = isAnomalyEnabled,
                    onCheckedChange = onToggleAnomaly
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Sunday Evening Spend Digest",
                    subtitle = "Local 8:00 PM summary of 7-day spend & pacing",
                    checked = isWeeklyDigestEnabled,
                    onCheckedChange = onToggleWeeklyDigest
                )
            }
        }
    }
}

@Composable
private fun AiEngineActionSheet(
    currentApiKey: String,
    aiEngineTier: AiEngineTier,
    isAiCoreForceEnabled: Boolean,
    cloudFailureMessage: String?,
    onUpdateApiKey: (String) -> Unit,
    onToggleAiCoreForce: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var apiKeyInput by remember(currentApiKey) { mutableStateOf(currentApiKey) }
    var showKey by remember { mutableStateOf(false) }

    val badgeBg = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> SavioEmeraldContainer
        AiEngineTier.ON_DEVICE_AICORE -> SavioTransferIndigoBg
        AiEngineTier.LOCAL_RULES -> GlassSurfaceTranslucent
    }
    val badgeBorder = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> SavioEmeraldBorder
        AiEngineTier.ON_DEVICE_AICORE -> SavioTransferIndigoBorder
        AiEngineTier.LOCAL_RULES -> GlassCardBorder
    }
    val badgeFg = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> SavioEmerald
        AiEngineTier.ON_DEVICE_AICORE -> SavioTransferIndigo
        AiEngineTier.LOCAL_RULES -> SavioSlateBody
    }
    val badgeLabel = when (aiEngineTier) {
        AiEngineTier.CLOUD_OPENROUTER -> "CLOUD ACTIVE"
        AiEngineTier.ON_DEVICE_AICORE -> "AICORE NANO"
        AiEngineTier.LOCAL_RULES -> "OFFLINE RULES"
    }

    SettingsActionSheetScaffold(
        title = "AI Transaction Intelligence",
        subtitle = "Cloud Claude Haiku → On-Device Gemini Nano → Offline Regex",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_ai"
    ) {
        Surface(
            shape = RoundedCornerShape(9.dp),
            color = badgeBg,
            border = BorderStroke(1.dp, badgeBorder)
        ) {
            Text(
                text = "$badgeLabel · ${aiEngineTier.subtitle}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = badgeFg,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            SettingsSwitchRow(
                title = "On-Device Gemini Nano (AICore)",
                subtitle = "Zero network egress local NPU classification",
                checked = isAiCoreForceEnabled,
                onCheckedChange = onToggleAiCoreForce,
                switchTestTag = "toggle_aicore_force"
            )
        }

        OutlinedTextField(
            value = apiKeyInput,
            onValueChange = { apiKeyInput = it.trim() },
            label = { Text("OpenRouter API Key (Optional)") },
            placeholder = { Text("sk-or-v1-…") },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showKey = !showKey }) {
                    Text(if (showKey) "Hide" else "Show", fontSize = 12.sp, color = com.example.ui.theme.SavioAccentText)
                }
            },
            singleLine = true,
            shape = SavioInputShape,
            colors = savioOutlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("openrouter_api_key_input")
        )

        cloudFailureMessage?.let { msg ->
            Column {
                Text(text = msg, style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                TextButton(onClick = { com.example.ai.CloudRetryControl.retry() }) {
                    Text("Retry Cloud AI on next SMS", color = com.example.ui.theme.SavioAccentText, fontWeight = FontWeight.Bold)
                }
            }
        }

        Button(
            onClick = {
                onUpdateApiKey(apiKeyInput)
                onDismiss()
            },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save AI Settings", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
    }
}

@Composable
private fun VaultDataActionSheet(
    isExcelExporting: Boolean,
    onExportExcel: () -> Unit,
    onTriggerBackupExport: (String) -> Unit,
    onTriggerBackupRestore: (String) -> Unit,
    onCreateSnapshot: (() -> Unit)?,
    onRestoreSnapshot: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var vaultMode by remember { mutableStateOf<String?>(null) } // "export" | "restore"
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }

    SettingsActionSheetScaffold(
        title = "Encrypted Vault & Export",
        subtitle = "AES-256-GCM .savior containers & Excel workbooks",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_vault"
    ) {
        if (vaultMode != null) {
            val isExport = vaultMode == "export"
            val isPassphraseValid = if (isExport) passphrase.length >= 8 else passphrase.isNotBlank()
            Text(
                text = if (isExport) "Create a passphrase (at least 8 characters) to encrypt your .savior vault." else "Enter the passphrase used when creating your .savior vault.",
                style = MaterialTheme.typography.bodySmall,
                color = SavioSlateMuted
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("Vault Passphrase") },
                supportingText = if (isExport && passphrase.isNotEmpty() && passphrase.length < 8) {
                    { Text("Use at least 8 characters.", color = SavioSpendRose) }
                } else null,
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showPassphrase = !showPassphrase }) {
                        Text(if (showPassphrase) "Hide" else "Show", fontSize = 12.sp, color = com.example.ui.theme.SavioAccentText)
                    }
                },
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vault_passphrase_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        vaultMode = null
                        passphrase = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text("Back", fontWeight = FontWeight.Bold, color = SavioSlateBody)
                }
                Button(
                    onClick = {
                        if (isPassphraseValid) {
                            if (isExport) onTriggerBackupExport(passphrase)
                            else onTriggerBackupRestore(passphrase)
                        }
                    },
                    enabled = isPassphraseValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(46.dp)
                        .testTag("vault_submit_button")
                ) {
                    Text(
                        text = if (isExport) "Export Vault" else "Select File & Restore",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsNavRow(
                        title = if (isExcelExporting) "Exporting Excel…" else "Export to Excel (.xls)",
                        subtitle = "Multi-year transaction spreadsheet",
                        trailingText = "Export",
                        onClick = { if (!isExcelExporting) onExportExcel() }
                    )
                    SettingsHairline()
                    SettingsNavRow(
                        title = "Backup Encrypted Vault",
                        subtitle = "Expenses, rules & instruments in .savior",
                        trailingBadge = "AES-256",
                        trailingBadgePositive = true,
                        onClick = { vaultMode = "export" }
                    )
                    SettingsHairline()
                    SettingsNavRow(
                        title = "Restore from Vault",
                        subtitle = "Import an encrypted .savior backup",
                        trailingText = "Restore",
                        onClick = { vaultMode = "restore" }
                    )
                    if (onCreateSnapshot != null || onRestoreSnapshot != null) {
                        SettingsHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Snapshots",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark
                                )
                                Text(
                                    text = "Last 3 auto-rotated device recovery points",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = SavioSlateMuted
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (onCreateSnapshot != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onCreateSnapshot()
                                            onDismiss()
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        border = BorderStroke(1.dp, GlassCardBorder),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("Save", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = SavioSlateDark)
                                    }
                                }
                                if (onRestoreSnapshot != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onRestoreSnapshot()
                                            onDismiss()
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        border = BorderStroke(1.dp, SavioEmeraldBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SavioEmeraldContainer),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("Restore", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = com.example.ui.theme.SavioAccentText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
