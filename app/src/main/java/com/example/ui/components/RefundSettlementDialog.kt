package com.example.ui.components

import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioSpendRoseBg
import com.example.ui.theme.SavioSpendRoseBorder
import com.example.ui.theme.savioOutlinedTextFieldColors
import java.util.Locale


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefundSettlementDialog(
    expense: ExpenseEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmSettlement: (Double) -> Unit
) {
    val effectiveCurrency = if (currency.isNotBlank()) currency else expense.currency
    val numberFormatter = sharedTransactionNumberFormatter

    var settlementInput by remember(expense.id, expense.refundedAmount) {
        mutableStateOf(
            if (expense.refundedAmount > 0.0) {
                String.format(Locale.US, "%.2f", expense.refundedAmount)
            } else ""
        )
    }

    var attemptedApply by remember(expense.id, expense.refundedAmount) { mutableStateOf(false) }
    val rawParsedSettlement = com.example.util.InputValidation.parseSafeAmount(settlementInput)
    val isSettlementInputInvalid = settlementInput.isNotBlank() &&
        (rawParsedSettlement == null || rawParsedSettlement > expense.amount.coerceAtLeast(0.0))
    val parsedSettlement = (rawParsedSettlement ?: 0.0)
        .coerceIn(0.0, expense.amount.coerceAtLeast(0.0))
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
                        text = "Log Refund or Split",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp
                        ),
                        color = SavioSlateDark
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${expense.merchantOrRecipient} · Original $effectiveCurrency${numberFormatter.format(expense.amount)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = SavioSlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = GlassSurfaceTranslucent,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassCardBorder),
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

            Spacer(modifier = Modifier.height(16.dp))

            // Refunded Amount Input
            Text(
                text = "TOTAL REFUND / SETTLEMENT",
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
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) {
                        settlementInput = filtered
                        if (filtered.isBlank()) attemptedApply = false
                    }
                },
                placeholder = { Text("0.00", color = SavioSlateMuted) },
                isError = attemptedApply && isSettlementInputInvalid,
                supportingText = if (attemptedApply && isSettlementInputInvalid) {
                    { Text("Enter an amount from ${effectiveCurrency}0 to $effectiveCurrency${numberFormatter.format(expense.amount)}.") }
                } else null,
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
                    .semantics { contentDescription = "Total refund or settlement amount ($effectiveCurrency)" }
                    .testTag("refund_amount_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 4-Up Quick Split Tiles (Action Grid twin)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "100%" to expense.amount,
                    "50%" to expense.amount / 2.0,
                    "33%" to expense.amount / 3.0,
                    "25%" to expense.amount / 4.0
                ).forEach { (pctLabel, amt) ->
                    val isSelectedPreset = !isSettlementInputInvalid && settlementInput.isNotBlank() && kotlin.math.abs(parsedSettlement - amt) < 0.05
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
                                settlementInput = String.format(Locale.US, "%.2f", amt)
                            }
                            .testTag("refund_preset_$pctLabel")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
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
                                text = "$effectiveCurrency${Math.round(amt)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = if (isSelectedPreset) com.example.ui.theme.SavioAccentText else SavioSlateMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // The preview represents only amounts that can be applied.
            if (!isSettlementInputInvalid) Surface(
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
                            text = "Original Charge",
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
                            text = "Excluded Refund / Split",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateMuted
                        )
                        Text(
                            text = "-$effectiveCurrency${numberFormatter.format(parsedSettlement)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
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
                            text = "Net Spend Counted",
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
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Footer CTA Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (settlementInput.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            settlementInput = ""
                            attemptedApply = false
                        },
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, SavioSpendRoseBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = SavioSpendRoseBg,
                            contentColor = SavioSpendRose
                        ),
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
                    onClick = {
                        if (isSettlementInputInvalid) {
                            attemptedApply = true
                        } else {
                            onConfirmSettlement(parsedSettlement)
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
                        text = "Apply Settlement",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

