package com.example.ui.components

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualAddExpenseDialog(
    currency: String,
    onAddExpense: (amount: Double, merchant: String, category: String, type: ExpenseType, accountInfo: String) -> Unit,
    onDismiss: () -> Unit,
    parsed: com.example.sms.ParsedSms? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var amountInput by remember { mutableStateOf(parsed?.amount?.toBigDecimal()?.toPlainString().orEmpty()) }
    var merchantInput by remember { mutableStateOf(parsed?.title.orEmpty()) }
    var selectedCategory by remember { mutableStateOf(parsed?.category ?: "Food & Dining") }
    var selectedType by remember { mutableStateOf(parsed?.type ?: ExpenseType.MERCHANT) }
    var accountInfoInput by remember { mutableStateOf(parsed?.accountInfo?.ifBlank { "Cash / Manual" } ?: "Cash / Manual") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val paymentMethods = remember {
        listOf("Cash / Manual", "UPI", "Credit Card", "Debit Card", "Bank Account")
    }
    val typeOptions = remember {
        listOf(
            ExpenseType.MERCHANT to "Spend",
            ExpenseType.P2P to "Transfer",
            ExpenseType.CREDIT_CARD to "Card Bill",
            ExpenseType.SELF to "Self"
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                .verticalScroll(rememberScrollState())
        ) {
            // Action-Sheet Stack Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (parsed == null) "Add Transaction" else "Review Transaction",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Log a manual spend, transfer, or card bill",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = SavioSlateMuted
                    )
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
                            }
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
                                    text = "0.00",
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
                                    val filtered = input.filter { it.isDigit() || it == '.' }
                                    if (filtered.count { it == '.' } <= 1) {
                                        amountInput = filtered
                                        errorMessage = null
                                    }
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
                                    .testTag("manual_amount_input")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(GlassCardBorderSubtle)
                    )

                    // Row 2: Merchant / Payee
                    ActionSheetInlineFieldRow(
                        label = "Merchant / Payee",
                        value = merchantInput,
                        placeholder = "e.g. Swiggy, Rahul…",
                        onValueChange = {
                            merchantInput = it
                            errorMessage = null
                        },
                        fieldTestTag = "manual_merchant_input"
                    )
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
                OpenRouterCategorizer.KNOWN_CATEGORIES.forEach { cat ->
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
                            .clickable { selectedCategory = cat }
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
                            .clickable { accountInfoInput = method }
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

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SavioSpendRoseBg,
                    border = BorderStroke(1.dp, SavioSpendRoseBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = SavioSpendRose,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Save Transaction CTA
            Button(
                enabled = !isSubmitting,
                onClick = {
                    if (isSubmitting) return@Button
                    val amt = com.example.util.InputValidation.parseSafeAmount(amountInput)
                    if (amt == null || amt <= 0.0) {
                        errorMessage = "Enter a valid amount between 1 and 100 Cr."
                        return@Button
                    }
                    val cleanMerchant = com.example.util.InputValidation.sanitizeUserText(merchantInput, 80)
                    if (cleanMerchant.isBlank()) {
                        errorMessage = "Specify a merchant or payee name."
                        return@Button
                    }
                    isSubmitting = true
                    onAddExpense(
                        amt,
                        cleanMerchant,
                        selectedCategory,
                        selectedType,
                        com.example.util.InputValidation.sanitizeUserText(accountInfoInput, 48)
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
                    text = "Save Transaction",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                )
            }
        }
    }
}
