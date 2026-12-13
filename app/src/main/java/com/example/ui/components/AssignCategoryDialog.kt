package com.example.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.OpenRouterCategorizer
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignCategoryDialog(
    expense: ExpenseEntity,
    currency: String,
    onAssign: (Long, String, String?, Boolean, com.example.data.ReviewedRule?) -> Unit,
    onDismiss: () -> Unit
) {
    val review = rememberRuleReview()
    var selectedCategory by remember(expense.id) { mutableStateOf(expense.category.ifBlank { "Transfers" }) }
    var customCategory by remember(expense.id) { mutableStateOf("") }
    var isCustom by remember(expense.id) { mutableStateOf(false) }
    var aliasInput by remember(expense.id) { mutableStateOf(expense.merchantOrRecipient) }
    val canAutoTag = ExpenseEntity.canAutoTag(expense.merchantOrRecipient)
    var saveAsRule by remember(expense.id, canAutoTag) { mutableStateOf(canAutoTag) }

    val numberFormatter = sharedTransactionNumberFormatter
    val formattedAmount = if (!expense.hasDisplayAmount(currency)) {
        formatTransactionAmount(expense, currency)
    } else "$currency${numberFormatter.format(expense.amount)}"
    ProtectNotificationDraft(
        selectedCategory != expense.category.ifBlank { "Transfers" } || customCategory.isNotEmpty() ||
            aliasInput != expense.merchantOrRecipient || saveAsRule != canAutoTag
    )
    val effectiveCategory = if (isCustom && customCategory.isNotBlank()) {
        customCategory.trim()
    } else {
        selectedCategory
    }

    val reserved = (!expense.isRefundOrReversal || saveAsRule) && com.example.data.ExpenseEntity.isRefundCategory(effectiveCategory)
    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("assign_category_bottom_drawer")
    ) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                // Action-Sheet Stack Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Assign Category",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = SavioSlateDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = expense.merchantOrRecipient,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = formattedAmount,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                                textDirection = TextDirection.Ltr
                            ),
                            color = SavioSlateMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = SavioEmeraldContainer,
                            border = BorderStroke(1.dp, SavioEmeraldBorder)
                        ) {
                            Text(
                                text = effectiveCategory,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = com.example.ui.theme.SavioAccentText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SavioSheetCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Category Pills Flow
                CategoryPills(
                    categories = OpenRouterCategorizer.KNOWN_CATEGORIES,
                    selected = selectedCategory.takeUnless { isCustom },
                    onSelect = {
                        isCustom = false
                        customCategory = ""
                        selectedCategory = it
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Hairline-Grouped Custom, Alias & Auto-Rule Sheet
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassCardBg,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Custom Category
                        ActionSheetInlineFieldRow(
                            label = "Custom category (optional)",
                            value = customCategory,
                            placeholder = "e.g. Books",
                            onValueChange = {
                                customCategory = it
                                isCustom = it.isNotBlank()
                            },
                            fieldTestTag = "assign_custom_category_input"
                        )
                        if (reserved) {
                            Text(if (expense.isRefundOrReversal) "Turn off Auto-tag to keep this refund category on this transaction only."
                                else "Choose another category. To record a refund, use Refund in Transaction Details.",
                                color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        // Row 2: Merchant Alias
                        ActionSheetInlineFieldRow(
                            label = "Merchant alias",
                            value = aliasInput,
                            placeholder = expense.merchantOrRecipient,
                            onValueChange = { aliasInput = it },
                            fieldTestTag = "assign_merchant_alias_input"
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        if (!canAutoTag) {
                            Text("This category applies to this transaction only.",
                                modifier = Modifier.padding(14.dp), color = SavioSlateMuted,
                                style = MaterialTheme.typography.bodySmall)
                        } else Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(
                                    value = saveAsRule,
                                    role = Role.Switch,
                                    onValueChange = { saveAsRule = it }
                                )
                                .testTag("assign_auto_rule_switch")
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-tag future SMS",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = SavioSlateDark
                                )
                                Text(
                                    text = "Match “${expense.merchantOrRecipient.trim()}” as a whole word or phrase in the merchant name or SMS.",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = SavioSlateMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = saveAsRule,
                                onCheckedChange = null,
                                colors = savioSwitchColors()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            }
            // Primary Save CTA
            Button(
                enabled = !reserved,
                onClick = {
                    val save = saveAsRule
                    val alias = aliasInput
                    review.merchant(expense.merchantOrRecipient.takeIf { save }, effectiveCategory, alias) { reviewed ->
                        onAssign(expense.id, effectiveCategory, alias.ifBlank { null }, save, reviewed)
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SavioEmerald,
                    contentColor = SavioOnAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_category_assignment_button")
            ) {
                Text(
                    text = "Save as $effectiveCategory",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPills(
    categories: List<String>,
    selected: String?,
    enabled: Boolean = true,
    onSelect: (String) -> Unit
) {
    val shape = RoundedCornerShape(99.dp)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        categories.forEach { category ->
            val isChosen = category.equals(selected, ignoreCase = true)
            Surface(
                shape = shape,
                color = if (isChosen) SavioEmerald else GlassSurfaceTranslucent,
                border = BorderStroke(1.dp, if (isChosen) SavioEmerald else GlassCardBorder),
                modifier = Modifier
                    .clip(shape)
                    .selectable(selected = isChosen, enabled = enabled, onClick = { onSelect(category) }).minimumInteractiveComponentSize()
                    .testTag("choose_cat_$category")
            ) {
                Text(
                    text = category,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.sp
                    ),
                    color = if (isChosen) SavioOnAccent else SavioSlateDark,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun ActionSheetInlineFieldRow(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    fieldTestTag: String? = null,
    isMonospace: Boolean = false,
    errorMessage: String? = null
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
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = if (isMonospace) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default
                    ),
                    color = SavioSlateSubtle,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SavioSlateDark,
                    textAlign = TextAlign.End,
                    fontFamily = if (isMonospace) androidx.compose.ui.text.font.FontFamily.Monospace else androidx.compose.ui.text.font.FontFamily.Default
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        if (errorMessage != null) error(errorMessage)
                    }
                    .then(if (fieldTestTag != null) Modifier.testTag(fieldTestTag) else Modifier)
            )
        }
    }
}
