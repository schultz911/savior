package com.example.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.heading
import com.example.util.InputValidation

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.OpenRouterCategorizer
import com.example.data.ExpenseType
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose

internal class ManualTransactionFields(parsed: com.example.sms.ParsedSms?) {
    var submitting by mutableStateOf(false)
    var conflict by mutableStateOf<com.example.data.ManualEntryConflict?>(null)
    var saveError by mutableStateOf<String?>(null)
    var amountInput by mutableStateOf(parsed?.amount?.let { InputValidation.formatEnteredAmount(it) }.orEmpty())
    var merchantInput by mutableStateOf(parsed?.title.orEmpty())
    var selectedCategory by mutableStateOf(parsed?.category ?: "Food & Dining")
    var selectedType by mutableStateOf(parsed?.type ?: ExpenseType.MERCHANT)
    var accountInfoInput by mutableStateOf(parsed?.accountInfo?.ifBlank { "Cash / Manual" } ?: "Cash / Manual")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ManualAddExpenseDialog(
    currency: String,
    onAddExpense: (amount: Double, merchant: String, category: String, type: ExpenseType, accountInfo: String) -> Unit,
    onDismiss: () -> Unit,
    parsed: com.example.sms.ParsedSms? = null,
    retainedFields: ManualTransactionFields? = null
) {
    val fields = retainedFields ?: remember(parsed) { ManualTransactionFields(parsed) }
    var amountInput by fields::amountInput
    var merchantInput by fields::merchantInput
    var selectedCategory by fields::selectedCategory
    var selectedType by fields::selectedType
    var accountInfoInput by fields::accountInfoInput
    val initial = remember(parsed) { ManualTransactionFields(parsed) }
    ProtectNotificationDraft(
        amountInput != initial.amountInput || merchantInput != initial.merchantInput ||
            selectedCategory != initial.selectedCategory || selectedType != initial.selectedType ||
            accountInfoInput != initial.accountInfoInput
    )
    val hasNegativeAmount = '-' in amountInput || '−' in amountInput
    var amountError by remember { mutableStateOf<String?>(null) }
    var blankMerchantError by remember { mutableStateOf(false) }
    val cleanMerchant = remember(merchantInput) { InputValidation.sanitizeUserText(merchantInput, Int.MAX_VALUE) }
    val merchantError = when {
        cleanMerchant.length > 80 -> "Shorten the merchant or payee name to 80 characters."
        blankMerchantError -> "Enter a merchant or payee name."
        else -> null
    }
    val amountCorrection = if (hasNegativeAmount) "Enter a positive amount." else amountError
    val amountPosition = remember { BringIntoViewRequester() }
    val merchantPosition = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    var isSubmitting by fields::submitting

    val standardPaymentMethods = listOf("Cash / Manual", "UPI", "Credit Card", "Debit Card", "Bank Account")
    val paymentMethods = (listOfNotNull(parsed?.accountInfo?.takeIf { it.isNotBlank() }) +
        standardPaymentMethods).distinct()
    val categories = (listOfNotNull(parsed?.category) + OpenRouterCategorizer.KNOWN_CATEGORIES).distinct()
    val typeOptions = remember {
        listOf(
            ExpenseType.MERCHANT to "Spend",
            ExpenseType.P2P to "Transfer",
            ExpenseType.CREDIT_CARD to "Card bill",
            ExpenseType.SELF to "Self"
        )
    }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("manual_add_expense_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            val formScroll = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(formScroll)) {
                // Action-Sheet Stack Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (parsed == null) "Add Transaction" else "Review Transaction",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = SavioSlateDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = parsed?.parsedTimestamp?.let { timestamp ->
                                val dateTime = java.text.DateFormat.getDateTimeInstance(
                                    java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT
                                ).format(java.util.Date(timestamp))
                                "Date & time · $dateTime\nOnly the transaction details will be saved. The original SMS won’t be kept."
                            } ?: "Log a manual spend, transfer, or card bill",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = SavioSlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SavioSheetCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 4-Up Transaction Type Strip (Action Grid twin)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    typeOptions.forEach { (type, shortLabel) ->
                        val isSel = selectedType == type
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) SavioEmeraldContainer else GlassSurfaceTranslucent,
                            border = BorderStroke(
                                1.dp,
                                if (isSel) SavioEmerald else GlassCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedType = type
                                    when (type) {
                                        ExpenseType.P2P -> selectedCategory = "Transfers"
                                        ExpenseType.CREDIT_CARD -> selectedCategory = "Credit Card Bill"
                                        ExpenseType.SELF -> selectedCategory = "Self"
                                        ExpenseType.MERCHANT -> {
                                            if (selectedCategory in listOf("Transfers", "Credit Card Bill", "Self")) {
                                                selectedCategory = "Food & Dining"
                                            }
                                        }
                                    }
                                }.minimumInteractiveComponentSize()
                                .testTag("manual_type_${type.name}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isSel) com.example.ui.theme.SavioAccentText else SavioSlateDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hairline-Grouped Amount & Merchant Sheet
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassCardBg,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Amount
                        Column(Modifier.bringIntoViewRequester(amountPosition)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Amount ($currency)",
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
                                    if (amountInput.isEmpty()) {
                                        Text(
                                            text = InputValidation.formatEnteredAmount(12.34, minimumFractionDigits = 2),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = SavioSlateSubtle,
                                            textAlign = TextAlign.End
                                        )
                                    }
                                    BasicTextField(
                                        value = amountInput,
                                        onValueChange = { input ->
                                            amountInput = input
                                            amountError = null
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                                        textStyle = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 20.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = "tnum",
                                            color = SavioSlateDark,
                                            textAlign = TextAlign.End
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .semantics {
                                                contentDescription = "Amount ($currency)"
                                                amountCorrection?.let { error(it) }
                                            }
                                            .testTag("manual_amount_input")
                                    )
                                }
                            }

                            if (parsed != null && amountCorrection == null && amountInput.isNotEmpty()) {
                                Text("Example amount: ${InputValidation.formatEnteredAmount(12.34)}",
                                    modifier = Modifier.padding(start = 14.dp, bottom = 8.dp),
                                    style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
                            }
                            ManualEntryCorrection(amountCorrection)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        // Row 2: Merchant / Payee
                        Column(Modifier.bringIntoViewRequester(merchantPosition)) {
                            ActionSheetInlineFieldRow(
                                label = "Merchant / Payee",
                                value = merchantInput,
                                placeholder = "e.g. Swiggy, Rahul…",
                                onValueChange = {
                                    merchantInput = it
                                    blankMerchantError = false
                                },
                                fieldTestTag = "manual_merchant_input",
                                errorMessage = merchantError
                            )
                            Text(
                                "${cleanMerchant.length}/80",
                                modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = SavioSlateMuted
                            )
                            ManualEntryCorrection(merchantError)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Category Pills
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    categories.forEach { cat ->
                        val isChosen = selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isChosen) SavioEmerald else GlassSurfaceTranslucent,
                            border = BorderStroke(
                                1.dp,
                                if (isChosen) SavioEmerald else GlassCardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable {
                                    selectedCategory = cat
                                    selectedType = when (cat) {
                                        "Transfers" -> ExpenseType.P2P
                                        "Credit Card Bill" -> ExpenseType.CREDIT_CARD
                                        "Self" -> ExpenseType.SELF
                                        else -> ExpenseType.MERCHANT
                                    }
                                }.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = cat,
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

                Spacer(modifier = Modifier.height(16.dp))

                // Payment Method Pills
                Text(
                    text = "PAYMENT METHOD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    paymentMethods.forEach { method ->
                        val isChosen = accountInfoInput == method
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isChosen) SavioEmerald else GlassSurfaceTranslucent,
                            border = BorderStroke(
                                1.dp,
                                if (isChosen) SavioEmerald else GlassCardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { accountInfoInput = method }.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = method,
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
            Box(Modifier.fillMaxWidth().height(18.dp), contentAlignment = Alignment.Center) {
                if (formScroll.canScrollForward) {
                    Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                }
            }

            val reserved = com.example.data.ExpenseEntity.isRefundCategory(selectedCategory.trim())
            ManualEntryCorrection(if (reserved) "Choose another category. Use Refund in Transaction Details to record a refund." else fields.saveError)
            // Save Transaction CTA
            Button(
                enabled = !isSubmitting && !reserved,
                onClick = {
                    if (isSubmitting) return@Button
                    val amt = InputValidation.parseEnteredAmount(amountInput)
                    if (amt == null || amt <= 0.0) {
                        amountError = "Enter a positive amount up to ${com.example.util.InputValidation.maximumLabel(currency)} with up to two decimal places, such as ${InputValidation.formatEnteredAmount(12.34)}."
                        scope.launch { amountPosition.bringIntoView() }
                        return@Button
                    }
                    if (cleanMerchant.isBlank() || cleanMerchant.length > 80) {
                        blankMerchantError = cleanMerchant.isBlank()
                        scope.launch { merchantPosition.bringIntoView() }
                        return@Button
                    }
                    fields.saveError = null
                    isSubmitting = true
                    onAddExpense(
                        amt,
                        cleanMerchant,
                        selectedCategory,
                        selectedType,
                        accountInfoInput
                    )
                },
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SavioEmerald,
                    contentColor = SavioOnAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_manual_expense_button")
            ) {
                Text(
                    text = "Save transaction",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                )
            }
        }
    }
}


@Composable
private fun ManualEntryCorrection(message: String?) {
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        if (message != null) {
            Text(
                message,
                color = SavioSpendRose,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
internal fun ManualConflictDialog(
    conflict: com.example.data.ManualEntryConflict,
    onCancel: () -> Unit,
    onKeepBoth: () -> Unit
) {
    fun describe(entry: com.example.data.ExpenseEntity): String {
        val amount = com.example.util.Formatters.formatCurrency(
            entry.sourceAmount ?: entry.amount, entry.sourceCurrency ?: entry.currency
        )
        return "${entry.merchantOrRecipient} · $amount\n${entry.accountInfo} · ${entry.category}"
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onCancel,
        shape = com.example.ui.theme.SavioCardShape,
        containerColor = GlassCardBg,
        title = { Text("Keep both transactions?", color = SavioSlateDark) },
        text = {
            ScrollableConfirmationBody {
                Text(com.example.util.Formatters.formatDate(conflict.draft.timestamp, "yMMMdjm"))
                Text("Already saved\n${describe(conflict.existing)}")
                Text("New entry\n${describe(conflict.draft)}")
                Text("Only keep both if these are separate transactions.")
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onCancel) { Text("Cancel") }
        },
        confirmButton = {
            Button(onClick = onKeepBoth, colors = ButtonDefaults.buttonColors(
                containerColor = SavioEmerald, contentColor = SavioOnAccent
            )) { Text("Keep both") }
        }
    )
}
