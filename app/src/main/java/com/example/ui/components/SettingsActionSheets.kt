package com.example.ui.components

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.OpenRouterCategorizer
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleEntity
import com.example.ui.AiEngineTier
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioTransferIndigo
import com.example.ui.theme.SavioTransferIndigoBg
import com.example.ui.theme.SavioTransferIndigoBorder
import com.example.ui.theme.savioOutlinedTextFieldColors
import java.text.NumberFormat
import java.util.Locale


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsActionSheetScaffold(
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
                    cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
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
internal fun IncomeTargetsActionSheet(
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

        var targetError by remember { mutableStateOf<String?>(null) }

        Box(
            modifier = Modifier.semantics {
                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
            }
        ) {
            targetError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = SavioSpendRose
                )
            }
        }

        Button(
            onClick = {
                val salary = if (salaryText.isBlank()) 0.0 else com.example.util.InputValidation.parseSafeAmount(salaryText)
                val goal = if (goalText.isBlank()) 0.0 else com.example.util.InputValidation.parseSafeAmount(goalText)
                val cap = if (capText.isBlank()) 0.0 else com.example.util.InputValidation.parseSafeAmount(capText)
                if (salary == null || goal == null || cap == null) {
                    targetError = "Enter valid non-negative amounts (up to 100 Cr)."
                    return@Button
                }
                targetError = null
                onSave(selectedCurrency, salary, goal, cap)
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
internal fun CategoryLimitsActionSheet(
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

        var limitError by remember { mutableStateOf<String?>(null) }

        Box(
            modifier = Modifier.semantics {
                liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
            }
        ) {
            limitError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = SavioSpendRose
                )
            }
        }

        Button(
            onClick = {
                val cleaned = mutableMapOf<String, Double>()
                for ((cat, raw) in localLimits) {
                    if (raw.isBlank()) continue
                    val v = com.example.util.InputValidation.parseSafeAmount(raw)
                    if (v == null) {
                        limitError = "Enter a valid non-negative limit for $cat (up to 100 Cr)."
                        return@Button
                    }
                    if (v > 0.0) cleaned[cat] = v
                }
                limitError = null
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
            color = MaterialTheme.colorScheme.error,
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
                color = MaterialTheme.colorScheme.onError,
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
internal fun InstrumentRulesActionSheet(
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
internal fun MerchantRulesActionSheet(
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
                                        append(com.example.data.MerchantRenameRule.label(rule.merchantPattern))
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
internal fun BlacklistActionSheet(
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
                                color = SavioSlateDark,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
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
internal fun GuardrailsActionSheet(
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
internal fun AiEngineActionSheet(
    currentApiKey: String,
    aiEngineTier: AiEngineTier,
    onDeviceAiEnabled: Boolean,
    isOnDeviceAiSupported: Boolean,
    cloudFailureMessage: String?,
    onUpdateApiKey: (String) -> Unit,
    onToggleOnDeviceAi: (Boolean) -> Unit,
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
        AiEngineTier.CLOUD_OPENROUTER -> com.example.ui.theme.SavioAccentText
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

        if (isOnDeviceAiSupported) {
            SettingsSwitchRow(
                title = "Use on-device AI",
                subtitle = "Classifies transactions locally when cloud AI is unavailable",
                checked = onDeviceAiEnabled,
                onCheckedChange = onToggleOnDeviceAi,
                switchTestTag = "toggle_on_device_ai"
            )
        } else {
            Text("On-device AI is unavailable on this device.", style = MaterialTheme.typography.bodySmall)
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

        Text(
            text = "Adding a key sends eligible bank alerts to OpenRouter for classification. Requests include the sender and full SMS, including any account details or payment references in the message.",
            style = MaterialTheme.typography.bodySmall,
            color = SavioSlateBody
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
internal fun VaultDataActionSheet(
    isExcelExporting: Boolean,
    onExportExcel: () -> Unit,
    onTriggerBackupExport: (String) -> Unit,
    onTriggerBackupRestore: (String) -> Unit,
    onCreateSnapshot: (() -> Unit)?,
    onRestoreSnapshot: ((String) -> Unit)?,
    legacySnapshotNeedsPassphrase: () -> Boolean,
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
            val isLegacySnapshot = vaultMode == "legacySnapshot"
            var confirmPassphrase by remember(vaultMode) { mutableStateOf("") }
            val passphrasesMatch = !isExport || passphrase == confirmPassphrase
            val isPassphraseValid = if (isExport) {
                passphrase.isNotBlank() && passphrase.length >= 8 && passphrasesMatch
            } else {
                passphrase.isNotEmpty()
            }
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
            if (isExport) {
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it },
                    label = { Text("Confirm Passphrase") },
                    isError = confirmPassphrase.isNotEmpty() && !passphrasesMatch,
                    supportingText = if (confirmPassphrase.isNotEmpty() && !passphrasesMatch) {
                        { Text("Passphrases do not match.", color = SavioSpendRose) }
                    } else null,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = SavioInputShape,
                    colors = savioOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_confirm_passphrase_input")
                )
            }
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
                            else if (isLegacySnapshot) {
                                onRestoreSnapshot?.invoke(passphrase)
                                onDismiss()
                            } else onTriggerBackupRestore(passphrase)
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
                        text = if (isExport) "Export Vault" else if (isLegacySnapshot) "Restore Snapshot" else "Select File & Restore",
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
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Save", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = SavioSlateDark)
                                    }
                                }
                                if (onRestoreSnapshot != null) {
                                    var confirmRestoreSnapshot by remember { mutableStateOf(false) }
                                    OutlinedButton(
                                        onClick = {
                                            if (confirmRestoreSnapshot) {
                                                confirmRestoreSnapshot = false
                                                if (legacySnapshotNeedsPassphrase()) {
                                                    vaultMode = "legacySnapshot"
                                                } else {
                                                    onRestoreSnapshot("")
                                                    onDismiss()
                                                }
                                            } else {
                                                confirmRestoreSnapshot = true
                                            }
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        border = BorderStroke(1.dp, if (confirmRestoreSnapshot) MaterialTheme.colorScheme.error else SavioEmeraldBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (confirmRestoreSnapshot) MaterialTheme.colorScheme.error else SavioEmeraldContainer
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = if (confirmRestoreSnapshot) "Confirm?" else "Restore",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (confirmRestoreSnapshot) MaterialTheme.colorScheme.onError else com.example.ui.theme.SavioAccentText
                                        )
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
