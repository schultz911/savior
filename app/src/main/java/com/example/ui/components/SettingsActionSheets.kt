package com.example.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.heading
import com.example.util.InputValidation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.OpenRouterCategorizer
import com.example.data.InstrumentRuleEntity
import com.example.data.ExpenseEntity
import com.example.data.MerchantRuleEntity
import com.example.data.matchKey
import com.example.util.ExcelExportHelper.ExportFailure
import com.example.ui.AiEngineTier
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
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
import com.example.util.Formatters
import java.util.Locale
import com.example.util.DatabaseBackupHelper
import kotlinx.coroutines.launch


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsActionSheetScaffold(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    sheetTestTag: String,
    subtitleContent: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag(sheetTestTag)
    ) {
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(scroll),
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
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = SavioSlateDark
                        )
                        if (subtitleContent != null) {
                            Spacer(Modifier.height(3.dp))
                            subtitleContent()
                        } else if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = SavioSlateMuted
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SavioSheetCloseButton(onDismiss)
                }
                content()
            }
            if (footer != null) {
                if (scroll.canScrollForward) {
                    Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                }
                footer()
            }
        }
    }
}

@Composable
private fun SettingsNumericInlineRow(
    label: String,
    prefix: String,
    value: String,
    onValueChange: (String) -> Unit,
    submitAttempt: Int,
    placeholder: String = "0",
    error: String? = null
) {
    val errorPosition = remember { BringIntoViewRequester() }
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(error, submitAttempt) {
        if (error != null) errorPosition.bringIntoView()
    }

    Column(
        modifier = Modifier.bringIntoViewRequester(errorPosition).semantics {
            liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    amountFocus.requestFocus()
                    keyboard?.show()
                }.minimumInteractiveComponentSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = SavioSlateMuted,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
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
                Box(
                    modifier = Modifier.widthIn(min = 110.dp)
                        .border(1.dp, if (error == null) SavioSlateMuted else SavioSpendRose, SavioInputShape)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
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
                        onValueChange = onValueChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum",
                            color = SavioSlateDark,
                            textAlign = TextAlign.End
                        ),
                        modifier = Modifier.width(94.dp)
                            .focusRequester(amountFocus)
                            .semantics { contentDescription = label }
                    )
                }
            }
        }
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.labelSmall,
                color = SavioSpendRose,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
            )
        }
    }
}

// ==================== ACTION-SHEET IMPLEMENTATIONS ====================

internal class IncomeTargetsDraft(currency: String, salary: Double, goal: Double, budget: Double) {
    private fun initial(value: Double) = if (value > 0) InputValidation.formatEnteredAmount(value) else ""
    val selectedCurrency = mutableStateOf(currency)
    val salaryText = mutableStateOf(initial(salary))
    val goalText = mutableStateOf(initial(goal))
    val capText = mutableStateOf(initial(budget))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IncomeTargetsActionSheet(
    draft: IncomeTargetsDraft,
    onSave: (String, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCurrency by draft.selectedCurrency
    var salaryText by draft.salaryText
    var goalText by draft.goalText
    var capText by draft.capText
    val currencies = remember { listOf("₹", "$", "€", "£", "CA$", "AU$") }

    var submitAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var invalidTarget by remember { mutableStateOf<String?>(null) }
    val targetHint = "Enter an amount from 0 to ${com.example.util.InputValidation.maximumLabel(selectedCurrency)} with up to two decimal places, such as ${InputValidation.formatEnteredAmount(12.34)}."

    SettingsActionSheetScaffold(
        title = "Income & Savings Targets",
        subtitle = "Savings = salary minus net monthly spend. Example amount: ${com.example.util.InputValidation.formatEnteredAmount(12.34)}.",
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
                        .clickable { selectedCurrency = curr }.minimumInteractiveComponentSize()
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
                    label = "Monthly take-home salary",
                    prefix = selectedCurrency,
                    value = salaryText,
                    onValueChange = {
                        salaryText = it
                        invalidTarget = null
                    },
                    submitAttempt = submitAttempt,
                    error = targetHint.takeIf { invalidTarget == "Monthly take-home salary" }
                )
                SettingsHairline()
                SettingsNumericInlineRow(
                    label = "Monthly savings goal",
                    prefix = selectedCurrency,
                    value = goalText,
                    onValueChange = {
                        goalText = it
                        invalidTarget = null
                    },
                    submitAttempt = submitAttempt,
                    error = targetHint.takeIf { invalidTarget == "Monthly savings goal" }
                )
                SettingsHairline()
                SettingsNumericInlineRow(
                    label = "Monthly budget",
                    prefix = selectedCurrency,
                    value = capText,
                    onValueChange = {
                        capText = it
                        invalidTarget = null
                    },
                    submitAttempt = submitAttempt,
                    error = targetHint.takeIf { invalidTarget == "Monthly budget" }
                )
            }
        }

        Button(
            onClick = {
                val salary = if (salaryText.isBlank()) 0.0 else InputValidation.parseEnteredAmount(salaryText)
                val goal = if (goalText.isBlank()) 0.0 else InputValidation.parseEnteredAmount(goalText)
                val cap = if (capText.isBlank()) 0.0 else InputValidation.parseEnteredAmount(capText)
                if (salary == null || goal == null || cap == null) {
                    submitAttempt++
                    invalidTarget = when {
                        salary == null -> "Monthly take-home salary"
                        goal == null -> "Monthly savings goal"
                        else -> "Monthly budget"
                    }
                    return@Button
                }
                invalidTarget = null
                onSave(selectedCurrency, salary, goal, cap)
            },
            shape = RoundedCornerShape(13.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Save targets", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
    }
}

internal class CategoryLimitsDraft(limits: Map<String, Double>) {
    val entries = mutableStateMapOf<String, String>().apply {
        for ((category, amount) in com.example.data.effectiveCategoryLimits(limits)) {
            if (amount > 0) put(category, InputValidation.formatEnteredAmount(amount))
        }
    }
    var invalidCategory by mutableStateOf<String?>(null)
}

@Composable
internal fun CategoryLimitsActionSheet(
    alertsAllowed: Boolean = true,
    draft: CategoryLimitsDraft,
    currency: String,
    categoryLimits: Map<String, Double>,
    onSave: (Map<String, Double>) -> Unit,
    onClearInactiveLimit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val (activeLimits, inactiveLimits) = remember(categoryLimits) {
        val effective = com.example.data.effectiveCategoryLimits(categoryLimits)
        val active = effective.filterKeys(ExpenseEntity.Companion::isSpendCategory)
        val inactive = effective.filter { (category, limit) ->
            limit > 0.0 && !ExpenseEntity.isSpendCategory(category)
        }
        active to inactive
    }
    val displayedCategories = remember(activeLimits) {
        val standard = OpenRouterCategorizer.KNOWN_CATEGORIES.filter(ExpenseEntity.Companion::isSpendCategory)
        standard + activeLimits.filter { (category, value) -> value > 0.0 && category !in standard }
            .keys.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
    var submitAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val localLimits = draft.entries
    val limitHint = "Enter a limit from 0 to ${com.example.util.InputValidation.maximumLabel(currency)} with up to two decimal places, such as ${InputValidation.formatEnteredAmount(12.34)}."

    SettingsActionSheetScaffold(
        title = "Category Spend Limits",
        subtitle = categoryAlertHint(alertsAllowed),
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_limits",
        footer = {
            Button(
                onClick = {
                    val cleaned = mutableMapOf<String, Double>()
                    for (cat in displayedCategories) {
                        val raw = localLimits[cat].orEmpty()
                        val v = if (raw.isBlank()) 0.0 else InputValidation.parseEnteredAmount(raw)
                        if (v == null) {
                            submitAttempt++
                            draft.invalidCategory = cat
                            return@Button
                        }
                        cleaned[cat] = v
                    }
                    draft.invalidCategory = null
                    onSave(cleaned)
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save category limits", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
        }
    ) {
        Text("Leave blank or enter 0 to remove a limit. Example amount: ${com.example.util.InputValidation.formatEnteredAmount(12.34)}.", style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GlassCardBg,
            border = BorderStroke(1.dp, GlassCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                displayedCategories.forEachIndexed { idx, cat ->
                    if (idx > 0) SettingsHairline()
                    SettingsNumericInlineRow(
                        label = cat,
                        prefix = currency,
                        value = localLimits[cat] ?: "",
                        onValueChange = {
                            localLimits[cat] = it
                            draft.invalidCategory = null
                        },
                        placeholder = "No limit",
                        submitAttempt = submitAttempt,
                        error = limitHint.takeIf { draft.invalidCategory == cat }
                    )
                    val prior = categoryLimits.filterKeys { it.trim().equals(cat, true) }
                        .values.filter { it > 0 }.distinct().sorted()
                    if (prior.size > 1) {
                        val amounts = com.example.util.Formatters.formatList(prior.map { com.example.util.Formatters.formatCurrency(it, currency) })
                        Text("Previous limits were $amounts. The lowest applies until you save.",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                    }
                }
            }
        }

        if (inactiveLimits.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Inactive limits",
                    style = MaterialTheme.typography.titleSmall,
                    color = SavioSlateDark,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    "These categories are excluded from spend alerts. You can clear their saved limits here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SavioSlateMuted
                )
                inactiveLimits.entries.sortedBy { it.key.lowercase(Locale.ROOT) }.forEach { (category, limit) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$category · ${Formatters.formatCurrency(limit, currency)}",
                            modifier = Modifier.weight(1f),
                            color = SavioSlateDark,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(
                            onClick = { onClearInactiveLimit(category) },
                            modifier = Modifier.semantics { contentDescription = "Clear $category limit" }
                        ) { Text("Clear") }
                    }
                }
            }
        }

    }
}

private fun InstrumentRuleEntity.deletionName(): String =
    if (bankName.isBlank() && cardOrAccountName.isBlank() && last4.isBlank()) {
        getMarkerList().firstOrNull()?.let { "Instrument matching $it" } ?: canonicalName
    } else canonicalName

@Composable
internal fun InstrumentDeleteConfirmation(rule: InstrumentRuleEntity, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SavioDeleteConfirmation(
        title = "Delete instrument?",
        message = "Delete ${rule.deletionName()} and its SMS matching rules? Existing transactions stay in your Ledger.",
        confirmLabel = "Delete instrument",
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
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
    instrumentRules.firstOrNull { it.id == pendingDeleteId }?.let { rule ->
        InstrumentDeleteConfirmation(
            rule = rule,
            onDismiss = { pendingDeleteId = null },
            onConfirm = {
                pendingDeleteId = null
                onDeleteRule(rule.id)
            }
        )
    }

    SettingsActionSheetScaffold(
        title = "Payment Instruments",
        subtitle = "Tap any card or account to edit last 4 digits & SMS markers",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_instruments",
        footer = {
            Button(
                onClick = onAddRule,
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("+ Add instrument rule", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
        }
    ) {
        Text(
            text = "Tip: Match card SMS by last 4 digits (e.g. 4242) or bank phrase (e.g. HDFC Regalia).",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = SavioSlateMuted
        )
        if (instrumentRules.isEmpty()) {
            Text(
                text = "No custom instruments configured yet. Add one below or tap Register in Ledger or Analytics.",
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
                                    text = rule.deletionName(),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark
                                )
                                if (markers.isNotEmpty()) Text(
                                    text = androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.marker_count, markers.size, markers.size),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = SavioSlateMuted
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteId = rule.id },
                                modifier = Modifier.size(48.dp).testTag("settings_delete_instrument_${rule.id}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete ${rule.deletionName()}",
                                    tint = SavioSpendRose,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
internal class MerchantRulesSession : androidx.lifecycle.ViewModel() {
    var draft by mutableStateOf<MerchantRuleDraft?>(null)
}

internal class MerchantRuleDraft {
    val pattern = mutableStateOf("")
    val alias = mutableStateOf("")
    val category = mutableStateOf("Food & Dining")
    val error = mutableStateOf(false)
}

@Composable
internal fun MerchantRulesActionSheet(
    draft: MerchantRuleDraft,
    merchantRules: List<MerchantRuleEntity>,
    onAddRule: (pattern: String, category: String, alias: String, reviewed: com.example.data.ReviewedRule?) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val review = rememberRuleReview()
    var patternInput by draft.pattern
    val patternRequired = "Enter a word or phrase to match."
    var submitAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var patternError by draft.error
    val patternErrorPosition = remember { BringIntoViewRequester() }
    LaunchedEffect(patternError, submitAttempt) {
        if (patternError) patternErrorPosition.bringIntoView()
    }
    var aliasInput by draft.alias
    var selectedCategory by draft.category
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    merchantRules.firstOrNull { it.id == pendingDeleteId }?.let { rule ->
        val name = com.example.data.MerchantRenameRule.label(rule.merchantPattern)
        val description = rule.normalizedAlias.ifBlank { name }
        val equivalent = merchantRules.filter { it.matchKey() == rule.matchKey() }
        val next = equivalent.firstOrNull { it.id != rule.id }
        val effect = when {
            next == null -> "Future SMS matching “$name” will stop using the rule for “$description”."
            equivalent.first().id != rule.id -> "“$description” is already overridden. The active rule for “$name” will stay the same."
            else -> {
                val alias = next.normalizedAlias.ifBlank { com.example.data.MerchantRenameRule.label(next.merchantPattern) }
                "Deleting “$description” will reactivate the older rule for “$name”. Future matches will use “$alias” in “${next.assignedCategory}”."
            }
        }
        SavioDeleteConfirmation(
            title = "Delete merchant rule?",
            message = "${com.example.data.MerchantRenameRule.describe(rule.merchantPattern, rule.isRegex)} · $description · ${rule.assignedCategory}\n\n$effect",
            confirmLabel = "Delete rule",
            onDismiss = { pendingDeleteId = null },
            onConfirm = {
                pendingDeleteId = null
                onDeleteRule(rule.id)
            }
        )
    }

    SettingsActionSheetScaffold(
        title = "Merchant Rules & Aliases",
        subtitle = "Rules match on this device after any enabled cloud processing.",
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_rules",
        footer = {
            Button(
                onClick = {
                    val p = patternInput.trim()
                    if (com.example.data.literalPattern(p).isEmpty()) {
                        submitAttempt++
                        patternError = true
                    } else {
                        patternError = false
                        val category = selectedCategory
                        val alias = aliasInput.trim()
                        review.merchant(p, category, alias) { reviewed ->
                            onAddRule(p, category, alias, reviewed)
                            patternInput = ""
                            aliasInput = ""
                        }
                    }
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("+ Save rule for $selectedCategory", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    ) {
        Text(
            text = "Match a whole word or phrase in the merchant name or SMS. For example, enter XX9999 to match that full reference.",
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
                    label = "SMS pattern",
                    value = patternInput,
                    placeholder = "e.g. SWIGGY",
                    onValueChange = {
                        patternInput = it
                        patternError = false
                    },
                    isMonospace = true,
                    errorMessage = patternRequired.takeIf { patternError }
                )
                if (patternError) {
                    Text(
                        patternRequired,
                        color = SavioSpendRose,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .bringIntoViewRequester(patternErrorPosition)
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                SettingsHairline()
                ActionSheetInlineFieldRow(
                    label = "Display alias (optional)",
                    value = aliasInput,
                    placeholder = "e.g. Metro Market",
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
                        .clickable { selectedCategory = cat }.minimumInteractiveComponentSize()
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


        if (merchantRules.isNotEmpty()) {
            val effectiveIds = merchantRules.distinctBy { it.matchKey() }.mapTo(mutableSetOf()) { it.id }
            Text(
                text = "SAVED RULES (${merchantRules.size})",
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
                                        append(com.example.data.MerchantRenameRule.describe(rule.merchantPattern, rule.isRegex))
                                        if (rule.normalizedAlias.isNotBlank()) {
                                            append(" → ")
                                            append(rule.normalizedAlias)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = SavioSlateDark
                                )
                                Text(
                                    text = if (rule.id in effectiveIds) rule.assignedCategory
                                        else "${rule.assignedCategory} · Overridden by a newer rule",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = com.example.ui.theme.SavioAccentText
                                )
                            }
                            IconButton(
                                onClick = { pendingDeleteId = rule.id },
                                modifier = Modifier.size(48.dp).testTag("settings_delete_rule_${rule.id}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Delete rule for ${com.example.data.MerchantRenameRule.label(rule.merchantPattern)}",
                                    tint = SavioSpendRose,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
    ProtectNotificationDraft(input.isNotEmpty())
    var missingName by remember { mutableStateOf(false) }

    SettingsActionSheetScaffold(
        title = "Blacklisted Merchants",
        subtitle = "Only full merchant names match. Capitalization and spaces at either end are ignored. Matching transactions are hidden and excluded from totals.",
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
                onValueChange = {
                    input = it
                    if (it.isNotBlank()) missingName = false
                },
                isError = missingName,
                label = { Text("Merchant name") },
                placeholder = { Text("e.g. Swiggy") },
                singleLine = true,
                shape = SavioInputShape,
                colors = savioOutlinedTextFieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val m = input.trim()
                    missingName = m.isEmpty()
                    if (!missingName) {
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

        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (missingName) {
                Text("Enter a merchant name", color = SavioSpendRose, style = MaterialTheme.typography.bodySmall)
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
    alertsAllowed: Boolean = true,
    currency: String,
    trailingMedianSpend: Double?,
    spikeThreshold: Double,
    isVelocityEnabled: Boolean,
    onToggleVelocity: (Boolean) -> Unit,
    isAnomalyEnabled: Boolean,
    onToggleAnomaly: (Boolean) -> Unit,
    isWeeklyDigestEnabled: Boolean,
    onToggleWeeklyDigest: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    SettingsActionSheetScaffold(
        title = "Spending alerts and weekly digest",
        subtitleContent = {
            Column {
                AlertAmounts(trailingMedianSpend, spikeThreshold, currency, "30-day median")
                if (!alertsAllowed) Text("Notifications off in Android", style = MaterialTheme.typography.bodySmall)
            }
        },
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
                    title = "Budget pace alerts",
                    subtitle = "From day 4, alert me when spending is over 30% ahead of budget pace. At most once every four days within the month.",
                    checked = isVelocityEnabled,
                    onCheckedChange = onToggleVelocity
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Spike alerts",
                    subtitle = "Alerts at 4× your 30-day median or ${com.example.util.Formatters.formatCurrency(com.example.engine.SpendLedger.MIN_HIGH_VALUE_ALERT, currency)}, whichever is higher",
                    checked = isAnomalyEnabled,
                    onCheckedChange = onToggleAnomaly
                )
                SettingsHairline()
                SettingsSwitchRow(
                    title = "Weekly digest",
                    subtitle = "Sunday evening · Weekly spending summary",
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
    onUpdateApiKey: (String) -> Boolean,
    onToggleOnDeviceAi: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val lastParser by com.example.ai.CloudRetryControl.lastParser.collectAsState()
    var keyError by remember { mutableStateOf(false) }
    val keyPosition = remember { BringIntoViewRequester() }
    var keyAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(keyAttempt) { if (keyAttempt > 0 && keyError) keyPosition.bringIntoView() }
    var apiKeyInput by remember(currentApiKey) { mutableStateOf(currentApiKey) }
    ProtectNotificationDraft(apiKeyInput != currentApiKey)
    var showKey by remember(androidx.compose.ui.platform.LocalConfiguration.current.orientation) { mutableStateOf(false) }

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
        AiEngineTier.CLOUD_OPENROUTER -> if (cloudFailureMessage == null) "CLOUD CONFIGURED" else "CLOUD UNAVAILABLE"
        AiEngineTier.ON_DEVICE_AICORE -> "ON-DEVICE AI"
        AiEngineTier.LOCAL_RULES -> "LOCAL RULES"
    }

    SettingsActionSheetScaffold(
        title = "AI Transaction Intelligence",
        subtitle = if (isOnDeviceAiSupported && onDeviceAiEnabled) {
            "OpenRouter may retry with another cloud model. If cloud processing is unavailable, Savior tries on-device AI before using local rules."
        } else {
            "OpenRouter may retry with another cloud model. If cloud processing is unavailable, Savior uses local rules."
        },
        onDismiss = onDismiss,
        sheetTestTag = "settings_sheet_ai",
        footer = {
            Button(
                onClick = {
                    keyAttempt++
                    if (currentApiKey.isBlank() && apiKeyInput.isBlank()) {
                        keyError = true
                    } else if (onUpdateApiKey(apiKeyInput)) onDismiss() else {
                        showKey = false
                        keyError = true
                    }
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(if (currentApiKey.isNotBlank() && apiKeyInput.isBlank()) "Remove key" else "Save key", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
        }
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

        lastParser?.let {
            Text("Last SMS processed by $it", style = MaterialTheme.typography.bodySmall, color = SavioSlateBody)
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
            isError = keyError,
            supportingText = if (keyError) {
                { Text(if (currentApiKey.isBlank() && apiKeyInput.isBlank()) "Enter an API key."
                    else "Couldn’t save your key securely. Try again.") }
            } else null,
            onValueChange = { keyError = false; apiKeyInput = it.trim() },
            label = { Text("OpenRouter API key (optional)") },
            placeholder = { Text("sk-or-v1-…") },
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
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
                .bringIntoViewRequester(keyPosition).testTag("openrouter_api_key_input")
        )

        Text(
            text = "Review may send pasted text, including account details, to OpenRouter. Automatic capture sends eligible bank alerts to OpenRouter for classification. Requests include the sender and full SMS, including any account details or payment references in the message.",
            style = MaterialTheme.typography.bodySmall,
            color = SavioSlateBody
        )

        cloudFailureMessage?.let { msg ->
            Column {
                Text(text = msg, style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                TextButton(onClick = { com.example.ai.CloudRetryControl.retry() }) {
                    Text("Retry cloud AI on next SMS", color = com.example.ui.theme.SavioAccentText, fontWeight = FontWeight.Bold)
                }
            }
        }

    }
}

@Composable
internal fun VaultDataActionSheet(
    isExcelExporting: Boolean,
    excelExportFailure: ExportFailure?,
    onDismissExcelFailure: () -> Unit,
    onExportExcel: () -> Unit,
    onTriggerBackupExport: (String) -> Unit,
    onTriggerBackupRestore: (String) -> Unit,
    vaultRestoreFailure: String?,
    isVaultRestoreBusy: Boolean,
    onDismissVaultRestoreFailure: () -> Unit,
    onCreateSnapshot: (suspend () -> Result<Unit>)?,
    onRestoreSnapshot: (suspend (String) -> Result<Unit>)?,
    legacySnapshotNeedsPassphrase: () -> Boolean,
    onDismiss: () -> Unit
) {
    var vaultMode by remember { mutableStateOf<String?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember(androidx.compose.ui.platform.LocalConfiguration.current.orientation) { mutableStateOf(false) }
    var confirmRestoreSnapshot by remember { mutableStateOf(false) }
    var snapshotBusy by remember { mutableStateOf(false) }
    var snapshotFailure by remember { mutableStateOf<String?>(null) }
    var retrySnapshot by remember { mutableStateOf<(() -> Unit)?>(null) }
    val snapshotScope = rememberCoroutineScope()
    val snapshotErrorPosition = remember { BringIntoViewRequester() }
    val snapshotConfirmationPosition = remember { BringIntoViewRequester() }

    fun runSnapshotAction(restore: Boolean) {
        if (snapshotBusy) return
        snapshotBusy = true
        snapshotFailure = null
        retrySnapshot = null
        val restorePassphrase = passphrase.takeIf { vaultMode == "legacySnapshot" }.orEmpty()
        showPassphrase = false
        snapshotScope.launch {
            try {
                val result = if (restore) onRestoreSnapshot?.invoke(restorePassphrase) else onCreateSnapshot?.invoke()
                when (result?.exceptionOrNull()) {
                    null -> if (result != null) onDismiss()
                    is DatabaseBackupHelper.RestoreCancelled -> Unit
                    is DatabaseBackupHelper.VaultOverlapException, is DatabaseBackupHelper.RestoreSizeException -> snapshotFailure = result.exceptionOrNull()?.message
                    is DatabaseBackupHelper.VaultSaveException ->
                        snapshotFailure = "Could not finish restoring. Free up storage and restart Savior."
                    is DatabaseBackupHelper.NoLocalSnapshot -> {
                        snapshotFailure = "No local snapshot is available. Restore a portable Vault if you have one."
                    }
                    else -> {
                        snapshotFailure = when {
                            !restore -> "Could not save the local snapshot. Check device storage and try again."
                            vaultMode == "legacySnapshot" -> "Could not restore the local snapshot. Check your passphrase and try again."
                            else -> "Could not restore the local snapshot. Try again or restore a portable Vault."
                        }
                        retrySnapshot = { runSnapshotAction(restore) }
                    }
                }
            } finally {
                snapshotBusy = false
            }
        }
    }

    LaunchedEffect(confirmRestoreSnapshot) {
        if (confirmRestoreSnapshot) snapshotConfirmationPosition.bringIntoView()
    }
    LaunchedEffect(snapshotFailure) {
        if (snapshotFailure != null) snapshotErrorPosition.bringIntoView()
    }

    val isExport = vaultMode == "export"
    val isLegacySnapshot = vaultMode == "legacySnapshot"
    var confirmPassphrase by remember(vaultMode) { mutableStateOf("") }
    ProtectNotificationDraft(passphrase.isNotEmpty() || confirmPassphrase.isNotEmpty())
    var attempt by remember(vaultMode) { androidx.compose.runtime.mutableIntStateOf(0) }
    val firstField = remember { BringIntoViewRequester() }
    val secondField = remember { BringIntoViewRequester() }
    val passphrasesMatch = !isExport || passphrase == confirmPassphrase
    val isPassphraseValid = if (isExport) {
        passphrase.isNotBlank() && passphrase.length >= 8 && passphrasesMatch
    } else {
        passphrase.isNotEmpty()
    }

    val vaultActions: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    vaultMode = null
                    passphrase = ""
                    showPassphrase = false
                    onDismissVaultRestoreFailure()
                    snapshotFailure = null
                    retrySnapshot = null
                },
                enabled = !isVaultRestoreBusy && !snapshotBusy,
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
                    if (!isPassphraseValid) attempt++ else {
                        if (isExport) onTriggerBackupExport(passphrase)
                        else if (isLegacySnapshot) {
                            runSnapshotAction(restore = true)
                        } else {
                            showPassphrase = false
                            onTriggerBackupRestore(passphrase)
                        }
                    }
                },
                enabled = !isVaultRestoreBusy && !snapshotBusy,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                modifier = Modifier
                    .weight(1.4f)
                    .height(46.dp)
                    .testTag("vault_submit_button")
            ) {
                Text(
                    text = when {
                        isExport -> "Export Vault"
                        isLegacySnapshot -> "Restore snapshot"
                        isVaultRestoreBusy -> "Restoring…"
                        else -> "Select file and restore"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    SettingsActionSheetScaffold(
        title = "Encrypted Vault & Excel Export",
        subtitle = "Encrypted Vaults and local snapshots include all transactions, currency, salary, budget, savings goal, limits, rules, instruments, blocked names and deletion history. Vaults use your passphrase. New snapshots use this device’s key. Older snapshots may need their original passphrase.\n\nExcel files are unencrypted and include all transactions, even hidden ones, account details and saved messages.",
        onDismiss = { if (!isVaultRestoreBusy && !snapshotBusy) onDismiss() },
        sheetTestTag = "settings_sheet_vault",
        footer = if (vaultMode != null) vaultActions else null
    ) {
        if (vaultMode != null) {
            val passError = when {
                passphrase.isEmpty() && attempt > 0 -> "Enter your passphrase."
                isExport && passphrase.isNotEmpty() && passphrase.isBlank() -> "Include at least one character that isn’t a space."
                isExport && passphrase.isNotEmpty() && passphrase.length < 8 -> "Use at least 8 characters."
                else -> null
            }
            val confirmError = when {
                !isExport || passError != null -> null
                confirmPassphrase.isEmpty() && attempt > 0 -> "Enter the passphrase again to confirm it."
                confirmPassphrase.isNotEmpty() && !passphrasesMatch -> "Enter the same passphrase in both fields."
                else -> null
            }
            LaunchedEffect(attempt) {
                if (attempt > 0) (if (passError != null) firstField else secondField).bringIntoView()
            }
            Text(
                text = if (isExport) "Create a passphrase (at least 8 characters) to encrypt your .savior Vault." else if (isLegacySnapshot) "Enter the passphrase used to create this local snapshot."
                    else "Enter the passphrase used to create your .savior Vault. Restore merges matching transactions and honors newer deletions.",
                style = MaterialTheme.typography.bodySmall,
                color = SavioSlateMuted
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                enabled = !isVaultRestoreBusy && !snapshotBusy,
                label = { Text(if (isLegacySnapshot) "Snapshot passphrase" else "Vault passphrase") },
                isError = passError != null,
                supportingText = if (passError != null) {
                    { Text(passError, color = SavioSpendRose) }
                } else null,
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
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
                    .bringIntoViewRequester(firstField).testTag("vault_passphrase_input")
            )
            if (isExport) {
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it },
                    label = { Text("Confirm passphrase") },
                    isError = confirmError != null,
                    supportingText = if (confirmError != null) {
                        { Text(confirmError, color = SavioSpendRose) }
                    } else null,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    singleLine = true,
                    shape = SavioInputShape,
                    colors = savioOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(secondField).testTag("vault_confirm_passphrase_input")
                )
            }
            if (!isExport && !isLegacySnapshot) {
                val restoreErrorPosition = remember { BringIntoViewRequester() }
                LaunchedEffect(vaultRestoreFailure) {
                    if (vaultRestoreFailure != null) restoreErrorPosition.bringIntoView()
                }
                Column(
                    modifier = Modifier.bringIntoViewRequester(restoreErrorPosition)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    if (vaultRestoreFailure != null) {
                        Text(vaultRestoreFailure, color = SavioSpendRose, style = MaterialTheme.typography.bodySmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = {
                                    showPassphrase = false
                                    onTriggerBackupRestore(passphrase)
                                },
                                enabled = isPassphraseValid && !isVaultRestoreBusy && !snapshotBusy
                            ) { Text("Retry") }
                            TextButton(onClick = onDismissVaultRestoreFailure) { Text("Dismiss") }
                        }
                    }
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
                        onClick = { if (!isExcelExporting && !snapshotBusy) onExportExcel() }
                    )
                    val exportErrorPosition = remember { BringIntoViewRequester() }
                    LaunchedEffect(excelExportFailure) {
                        if (excelExportFailure != null) exportErrorPosition.bringIntoView()
                    }
                    Column(
                        modifier = Modifier.bringIntoViewRequester(exportErrorPosition)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        if (excelExportFailure != null) {
                            Text(
                                text = when (excelExportFailure) {
                                    ExportFailure.WRITE_FILE -> "Could not create the Excel file. Check device storage and try again."
                                    ExportFailure.OPEN_SHARESHEET -> "Could not open Android sharing. Try exporting again."
                                },
                                color = SavioSpendRose,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onExportExcel, enabled = !isExcelExporting) { Text("Retry") }
                                TextButton(onClick = onDismissExcelFailure) { Text("Dismiss") }
                            }
                        }
                    }
                    SettingsHairline()
                    SettingsNavRow(
                        title = "Export Vault",
                        subtitle = "Transactions, rules and instruments in .savior",
                        trailingBadge = "AES-256",
                        trailingBadgePositive = true,
                        onClick = { if (!snapshotBusy) vaultMode = "export" }
                    )
                    SettingsHairline()
                    SettingsNavRow(
                        title = "Restore from Vault",
                        subtitle = "Import an encrypted .savior backup",
                        trailingText = "Restore",
                        onClick = { if (!snapshotBusy) vaultMode = "restore" }
                    )
                    if (onCreateSnapshot != null || onRestoreSnapshot != null) {
                        SettingsHairline()
                        Column(
                            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(snapshotConfirmationPosition)
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Local Snapshots", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (confirmRestoreSnapshot) {
                                    "Merge transactions from the latest readable snapshot and restore rules, instruments and settings. Newer deletions still apply. You’ll review any transactions that would be removed."
                                } else {
                                    "Tap Save to keep up to 3 recovery points on this device."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = SavioSlateMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                            ) {
                                if (confirmRestoreSnapshot) {
                                    TextButton(
                                        enabled = !snapshotBusy,
                                        onClick = { confirmRestoreSnapshot = false }
                                    ) { Text("Cancel") }
                                    Button(
                                        enabled = !snapshotBusy,
                                        onClick = {
                                            confirmRestoreSnapshot = false
                                            if (legacySnapshotNeedsPassphrase()) {
                                                vaultMode = "legacySnapshot"
                                                passphrase = ""
                                            } else {
                                                runSnapshotAction(restore = true)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = SavioEmerald, contentColor = SavioOnAccent),
                                        modifier = Modifier.testTag("local_snapshot_confirm_restore")
                                    ) { Text("Restore latest snapshot") }
                                } else {
                                    if (onCreateSnapshot != null) {
                                        OutlinedButton(
                                            enabled = !snapshotBusy,
                                            onClick = { runSnapshotAction(restore = false) },
                                            modifier = Modifier.testTag("local_snapshot_save")
                                        ) { Text("Save") }
                                    }
                                    if (onRestoreSnapshot != null) {
                                        OutlinedButton(
                                            enabled = !snapshotBusy,
                                            onClick = {
                                                snapshotFailure = null
                                                retrySnapshot = null
                                                confirmRestoreSnapshot = true
                                            },
                                            modifier = Modifier.testTag("local_snapshot_restore")
                                        ) { Text("Restore") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (vaultMode == null || vaultMode == "legacySnapshot") {
            Column(
                modifier = Modifier.bringIntoViewRequester(snapshotErrorPosition)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                if (snapshotBusy) {
                    Text("Working on local snapshot…", style = MaterialTheme.typography.bodySmall)
                }
                snapshotFailure?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = SavioSpendRose)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        retrySnapshot?.let { retry -> TextButton(onClick = retry) { Text("Retry") } }
                        TextButton(onClick = {
                            snapshotFailure = null
                            retrySnapshot = null
                        }) { Text("Dismiss") }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AlertAmounts(median: Double?, threshold: Double, currency: String, medianLabel: String = "Median") {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontFeatureSettings = "tnum")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AdaptiveAmount(
            label = if (median == null) "Default" else "30-day median", amount = median ?: com.example.engine.SpendLedger.DEFAULT_MEDIAN_FALLBACK, currency = currency, style = style,
            ink = SavioSlateMuted, chipBackground = com.example.ui.theme.SavioEmeraldContainer,
            displayPrefix = if (median == null) "Default " else "$medianLabel "
        )
        AdaptiveAmount(
            label = "Spike threshold", amount = threshold, currency = currency, style = style,
            ink = SavioSlateMuted, chipBackground = com.example.ui.theme.SavioEmeraldContainer,
            displayPrefix = "Spike ≥"
        )
    }
}


internal fun categoryAlertHint(allowed: Boolean) =
    if (allowed) "Alerts at 80%, at the limit and over it" else "Limits are saved locally. Notifications are off in Android."
