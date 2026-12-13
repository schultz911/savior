package com.example.ui.components

import androidx.compose.ui.semantics.heading
import com.example.util.InputValidation

import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseEntity
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioEmerald
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioOnAccent
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.savioOutlinedTextFieldColors


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefundSettlementDialog(
    expense: ExpenseEntity,
    currency: String,
    onDismiss: () -> Unit,
    linkedRefundMinimum: suspend (ExpenseEntity) -> Double = { 0.0 },
    onConfirmSettlement: (Double, Double) -> Unit
) {
    val minimum by androidx.compose.runtime.produceState<Double?>(null, expense) {
        value = linkedRefundMinimum(expense)
    }
    val effectiveCurrency = if (currency.isNotBlank()) currency else expense.currency
    val numberFormatter = sharedTransactionNumberFormatter

    var settlementInput by remember(expense.id, expense.refundedAmount) {
        mutableStateOf(
            if (expense.refundedAmount > 0.0) {
                InputValidation.formatEnteredAmount(expense.refundedAmount)
            } else ""
        )
    }

    val initialSettlement = remember(expense.id, expense.refundedAmount) { settlementInput }
    ProtectNotificationDraft(settlementInput != initialSettlement)
    var invalidAttempts by remember(expense.id, expense.refundedAmount) { mutableIntStateOf(0) }
    val attemptedApply = invalidAttempts > 0
    val amountPosition = remember { BringIntoViewRequester() }
    LaunchedEffect(invalidAttempts) {
        if (attemptedApply) amountPosition.bringIntoView()
    }
    val originalCharge = expense.amount.coerceAtLeast(0.0)
    // Check the purchase-specific range after parsing so an overage gets a range error.
    val rawParsedSettlement = InputValidation.parseEnteredAmount(settlementInput, maxAmount = Double.MAX_VALUE,
        exactAmounts = listOfNotNull(originalCharge, expense.refundedAmount, minimum))
    val hasNegativeAmount = '-' in settlementInput || '−' in settlementInput
    val floor = minimum ?: 0.0
    val belowMinimum = if (rawParsedSettlement == null) settlementInput.isBlank() && floor > 0
        else currencyPrecisionChange(rawParsedSettlement, floor) < 0
    val missingRefund = expense.refundedAmount == 0.0 && floor == 0.0 &&
        (settlementInput.isBlank() || rawParsedSettlement == 0.0)
    val isSettlementInputInvalid = belowMinimum || hasNegativeAmount || (settlementInput.isNotBlank() &&
        (rawParsedSettlement == null || rawParsedSettlement > originalCharge))
    val parsedSettlement = (rawParsedSettlement ?: 0.0)
        .coerceIn(0.0, originalCharge)
    val netRemaining = (expense.amount - parsedSettlement).coerceAtLeast(0.0)

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("refund_settlement_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                // Action-Sheet Stack Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (expense.refundedAmount > 0) "Edit refund" else "Refund",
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
                            text = expense.merchantOrRecipient,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = SavioSlateMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    SavioSheetCloseButton(onDismiss)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Refunded Amount Input
                Text(
                    text = "Refund amount",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = SavioSlateMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = settlementInput,
                    onValueChange = { input ->
                        settlementInput = input
                        if (input.isBlank()) invalidAttempts = 0
                    },
                    placeholder = { Text(InputValidation.formatEnteredAmount(0.0, minimumFractionDigits = 2), color = SavioSlateMuted) },
                    isError = hasNegativeAmount || (attemptedApply && (isSettlementInputInvalid || missingRefund)),
                    supportingText = when {
                        hasNegativeAmount && floor <= 0 -> { { Text(if (expense.refundedAmount > 0) "Enter a refund amount of zero or more." else "Enter a refund amount above zero.") } }
                        floor > 0 && (hasNegativeAmount || belowMinimum || !isSettlementInputInvalid) -> {
                            { Text("Minimum $effectiveCurrency${numberFormatter.format(floor)} from linked refunds. Review the refund transactions in Ledger to change it.") }
                        }
                        attemptedApply && missingRefund -> { { Text("Enter a refund amount above zero.") } }
                        attemptedApply && rawParsedSettlement == null -> {
                            { Text("Enter an amount with up to two decimal places, such as ${InputValidation.formatEnteredAmount(12.34)}.") }
                        }
                        attemptedApply && isSettlementInputInvalid -> {
                            { Text(if (expense.refundedAmount == 0.0 && floor == 0.0) "Enter a positive amount up to $effectiveCurrency${numberFormatter.format(expense.amount)}." else "Enter an amount from $effectiveCurrency${if (floor > 0) numberFormatter.format(floor) else "0"} to $effectiveCurrency${numberFormatter.format(expense.amount)}.") }
                        }
                        else -> { { Text(if (expense.refundedAmount > 0) "Clear the amount or enter 0 to remove the refund." else "Enter a positive amount, such as ${InputValidation.formatEnteredAmount(12.34)}.") } }
                    },
                    prefix = {
                        Text(
                            text = "$effectiveCurrency ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = com.example.ui.theme.SavioAccentText
                            )
                        )
                    },
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                        color = SavioSlateDark
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = SavioInputShape,
                    colors = savioOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Refund amount ($effectiveCurrency)" }
                        .bringIntoViewRequester(amountPosition)
                        .testTag("refund_amount_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                val presets = listOf(
                    "100%" to expense.amount,
                    "50%" to expense.amount / 2.0,
                    "⅓" to expense.amount / 3.0,
                    "25%" to expense.amount / 4.0
                ).map { (label, amount) ->
                    val input = if (label == "100%") {
                        InputValidation.formatEnteredAmount(amount, minimumFractionDigits = 2)
                    } else {
                        InputValidation.formatEnteredAmount(com.example.util.Formatters.currencyValue(amount).toDouble(), minimumFractionDigits = 2)
                    }
                    label to input
                }
                val presetAmountStyle = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    textDirection = TextDirection.Ltr
                )
                val presetGap = 8.dp
                val presetPadding = 4.dp
                val textMeasurer = rememberTextMeasurer()
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val availableWidth = with(LocalDensity.current) {
                        (constraints.maxWidth - presetGap.roundToPx() * 3) / 4 - presetPadding.roundToPx() * 2
                    }
                    val columns = if (presets.all { (_, input) ->
                            textMeasurer.measure("$effectiveCurrency$input", presetAmountStyle, maxLines = 1)
                                .size.width <= availableWidth
                        }) 4 else 2
                    Column(verticalArrangement = Arrangement.spacedBy(presetGap)) {
                        presets.chunked(columns).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(presetGap)
                            ) {
                                row.forEach { (pctLabel, presetInput) ->
                                    val isSelectedPreset = !isSettlementInputInvalid && settlementInput.isNotBlank() &&
                                        rawParsedSettlement == InputValidation.parseEnteredAmount(presetInput, maxAmount = originalCharge, exactAmounts = listOf(originalCharge))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelectedPreset) SavioEmeraldContainer else GlassSurfaceTranslucent,
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (isSelectedPreset) SavioEmerald else GlassCardBorder
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                settlementInput = presetInput
                                            }
                                            .testTag("refund_preset_$pctLabel")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 9.dp, horizontal = presetPadding),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = pctLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 12.sp
                                                ),
                                                color = if (isSelectedPreset) com.example.ui.theme.SavioAccentText else SavioSlateDark,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "$effectiveCurrency$presetInput",
                                                style = presetAmountStyle,
                                                softWrap = false,
                                                color = if (isSelectedPreset) com.example.ui.theme.SavioAccentText else SavioSlateMuted,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // The preview represents only amounts that can be applied.
                if (minimum != null && !isSettlementInputInvalid) Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassCardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Original charge",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Text(
                                text = "$effectiveCurrency${numberFormatter.format(expense.amount)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = SavioSlateDark
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Refund deducted",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = SavioSlateMuted
                            )
                            Text(
                                text = (if (parsedSettlement > 0.0) "−" else "") +
                                    "$effectiveCurrency${numberFormatter.format(parsedSettlement)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    textDirection = TextDirection.Ltr
                                ),
                                color = com.example.ui.theme.SavioAccentText
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(GlassCardBorderSubtle)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GlassSurfaceTranslucent)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (expense.isCountableSpend) "Net spend counted" else "Remaining payment",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = SavioSlateDark
                            )
                            Text(
                                text = "$effectiveCurrency${numberFormatter.format(netRemaining)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (netRemaining == 0.0) com.example.ui.theme.SavioAccentText else SavioSlateDark
                            )
                        }
                        if (!expense.isCountableSpend) {
                            Text(when {
                                expense.isCreditCardBill -> "Card statement payments are excluded from spend."
                                expense.isSelfTransfer -> "Self transfers are excluded from spend."
                                else -> "This transaction is excluded from spend."
                            },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall, color = SavioSlateBody)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall)
            }
            // Footer CTA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (settlementInput.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            settlementInput = ""
                            invalidAttempts = 0
                        },
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SavioSlateDark),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("refund_clear_button")
                    ) {
                        Text(
                            text = "Clear amount",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Button(
                    enabled = minimum != null,
                    onClick = {
                        if (isSettlementInputInvalid || missingRefund) {
                            invalidAttempts++
                        } else {
                            onConfirmSettlement(parsedSettlement, floor)
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SavioEmerald,
                        contentColor = SavioOnAccent
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("refund_apply_button")
                ) {
                    Text(
                        text = "Apply changes",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

