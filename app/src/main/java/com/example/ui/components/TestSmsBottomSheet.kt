package com.example.ui.components

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ExpenseType
import com.example.sms.ParsedSms
import com.example.sms.SampleSmsData
import com.example.sms.SmsParser
import com.example.ui.theme.GlassBackground
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.GlassCardBorderSubtle
import com.example.ui.theme.GlassSurfaceTranslucent
import com.example.ui.theme.SavioCreditViolet
import com.example.ui.theme.SavioEmeraldBorder
import com.example.ui.theme.SavioEmeraldContainer
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioGoldNotes
import com.example.ui.theme.SavioGoldNotesBg
import com.example.ui.theme.SavioGoldNotesBorder
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSheetShape
import com.example.ui.theme.SavioSlateBody
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSlateSubtle
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.SavioTransferIndigo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestSmsBottomSheet(
    onDismiss: () -> Unit,
    onLog: suspend (String, String, SampleSmsData.SampleSms?) -> String?,
    modifier: Modifier = Modifier
) {
    val initialSample = SampleSmsData.SAMPLE_LIST.firstOrNull()
    var selectedSample by remember { mutableStateOf(initialSample) }
    var customSender by remember { mutableStateOf(initialSample?.sender ?: "HDFCBK") }
    var customSmsBody by remember { mutableStateOf(initialSample?.body ?: "") }

    val scope = rememberCoroutineScope()
    ProtectNotificationDraft(customSender != (initialSample?.sender ?: "HDFCBK") ||
        customSmsBody != initialSample?.body.orEmpty())
    var logging by remember { mutableStateOf(false) }
    var logError by remember { mutableStateOf<String?>(null) }

    val parsedPreview = remember(customSmsBody, customSender) {
        if (customSmsBody.isBlank()) null
        else SmsParser.parse(customSmsBody.trim(), customSender.trim())
    }

    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as? com.example.SpendTrackerApplication
    val previewCategory by androidx.compose.runtime.produceState<String?>(null, parsedPreview) {
        value = null
        if (app != null && parsedPreview != null) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                com.example.service.ExpenseProcessingHelper.previewCategory(
                    parsedPreview, app.repository.getAllMerchantRulesSync(), app.preferences, app
                )
            }
        }
    }

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        tonalElevation = 0.dp,
        modifier = modifier
            .navigationBarsPadding()
            .imePadding()
            .testTag("test_sms_bottom_sheet")
    ) {
        val scroll = rememberScrollState()
        var logAttempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
                // Header (icon-free, crisp close button)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMS Parser & Simulator",
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = SavioSlateDark
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Paste a bank alert or load a preset to preview live",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = SavioSlateMuted
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        shape = CircleShape,
                        color = GlassBackground,
                        border = BorderStroke(1.dp, GlassCardBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onDismiss() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = SavioSlateMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Quick Bank Presets Horizontal Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Quick bank presets",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        ),
                        color = SavioSlateMuted
                    )
                    Text(
                        text = "Tap to load & edit",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = SavioSlateMuted
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val choicesScroll = rememberScrollState()
                if (choicesScroll.canScrollForward) {
                    Text("Swipe to see more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
                }
    Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(choicesScroll),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SampleSmsData.SAMPLE_LIST.forEachIndexed { idx, sample ->
                        val isSelected = selectedSample == sample
                        val shortLabel = remember(sample.description) {
                            sample.description.substringBefore(" (").trim()
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) SavioForestBg else GlassSurfaceTranslucent,
                            border = BorderStroke(1.dp, if (isSelected) SavioForestBg else GlassCardBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !logging) {
                                    selectedSample = sample
                                    customSender = sample.sender
                                    logError = null
                                    customSmsBody = sample.body
                                }
                                .testTag("sample_sms_preset_$idx")
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isSelected) SavioForestInk else SavioSlateDark,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val messagePosition = remember { BringIntoViewRequester() }
                androidx.compose.runtime.LaunchedEffect(logAttempt, logError) {
                    if (logError != null) messagePosition.bringIntoView()
                }
                // Unified Workbench Composer (Inline Sender Bar + Multi-Line SMS Body)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassBackground,
                    border = BorderStroke(1.dp, GlassCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(GlassSurfaceTranslucent)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "FROM",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = SavioSlateMuted
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(Icons.Default.Edit, null, modifier = Modifier.size(14.dp), tint = SavioSlateMuted)
                                Spacer(Modifier.width(4.dp))
                                BasicTextField(
                                    value = customSender,
                                    enabled = !logging,
                                    onValueChange = {
                                        logError = null
                                        customSender = it
                                        selectedSample = null
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = com.example.ui.theme.SavioAccentText
                                    ),
                                    decorationBox = { innerTextField ->
                                        Box {
                                            if (customSender.isEmpty()) {
                                                Text(
                                                    text = "HDFCBK",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 12.5.sp
                                                    ),
                                                    color = SavioSlateSubtle
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { contentDescription = "From" }
                                        .testTag("custom_sms_sender_input")
                                )
                            }

                            if (customSmsBody.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = SavioSlateMuted,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = !logging) {
                                            logError = null
                                            customSmsBody = ""
                                            selectedSample = null
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)

                        BasicTextField(
                            value = customSmsBody,
                            enabled = !logging,
                            onValueChange = {
                                logError = null
                                customSmsBody = it
                                selectedSample = null
                            },
                            minLines = 3,
                            maxLines = 5,
                            cursorBrush = SolidColor(com.example.ui.theme.SavioAccentText),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = SavioSlateDark,
                                textDirection = TextDirection.Content
                            ),
                            decorationBox = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    if (customSmsBody.isEmpty()) {
                                        Text(
                                            text = "e.g. INR 450.00 debited at Metro Market",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp
                                            ),
                                            color = SavioSlateSubtle
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "SMS message" }
                                                .testTag("custom_sms_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val amountError = remember(customSmsBody) { SmsParser.reviewAmountError(customSmsBody) }
                (logError ?: amountError)?.let { message ->
                    Text(
                        message,
                        color = com.example.ui.theme.SavioSpendRose,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.bringIntoViewRequester(messagePosition).semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Live Split-Ticket Parse Preview powered by production SmsParser
                if (amountError == null && (logError == null || parsedPreview != null)) LiveParsedPreviewBlock(
                    eligible = SmsParser.isCandidateFinancialSms(customSmsBody, customSender.trim().ifBlank { "BankAlert" }) &&
                        !SmsParser.isRefundIntimationOrPending(customSmsBody) &&
                        SmsParser.reviewTimestampError(customSmsBody) == null,
                    parsed = parsedPreview?.let { it.copy(category = previewCategory ?: "Checking category…") },
                    rawBodyBlank = customSmsBody.isBlank(),
                    sender = customSender.trim().ifBlank { "BankAlert" }
                )

                Spacer(modifier = Modifier.height(16.dp))

            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall, color = SavioSlateMuted)
            }
            Button(
                onClick = {
                    if (logging) return@Button
                    val body = customSmsBody.trim()
                    if (body.isEmpty()) {
                        logError = "Paste a bank SMS or choose a preset."
                        logAttempt++
                        return@Button
                    }
                    val sender = customSender.trim()
                    val sample = selectedSample?.takeIf { it.body == body && it.sender == sender }
                    logging = true
                    logError = null
                    scope.launch {
                        try {
                            val error = onLog(body, sender.ifBlank { "BankAlert" }, sample)
                            if (error == null) onDismiss() else logError = error
                        } finally {
                            logging = false
                        }
                    }
                },
                enabled = !logging,
                shape = SavioInputShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SavioForestBg,
                    contentColor = SavioForestInk,
                    disabledContainerColor = SavioForestBg.copy(alpha = 0.35f),
                    disabledContentColor = SavioForestInk.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("parse_custom_sms_button")
            ) {
                Text(
                    text = if (logging) "Logging…" else "Log to Ledger",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp
                    )
                )
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun LiveParsedPreviewBlock(
    eligible: Boolean,
    parsed: ParsedSms?,
    rawBodyBlank: Boolean,
    sender: String
) {
    when {
        rawBodyBlank -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GlassBackground,
                border = BorderStroke(1.dp, GlassCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Amount, merchant and account will appear here.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                    color = SavioSlateMuted,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
        parsed == null -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SavioGoldNotesBg,
                border = BorderStroke(1.dp, SavioGoldNotesBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sms_live_preview_unmatched")
            ) {
                Text(
                    text = if (eligible) "No local match. If enabled, AI may recognize this transaction when you log it."
                    else "Paste a bank transaction alert that includes an amount.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = SavioGoldNotes,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        else -> {
            val typeLabel = when {
                parsed.isRefund -> "Refund / Reversal"
                parsed.type == ExpenseType.P2P -> "P2P Transfer"
                parsed.type == ExpenseType.SELF -> "Self Transfer"
                parsed.type == ExpenseType.CREDIT_CARD -> "Credit Card Bill"
                else -> "Merchant Spend"
            }
            val amountColor = when {
                parsed.isRefund -> com.example.ui.theme.SavioAccentText
                parsed.type == ExpenseType.P2P -> SavioTransferIndigo
                parsed.type == ExpenseType.SELF -> com.example.ui.theme.SavioAccentText
                parsed.type == ExpenseType.CREDIT_CARD -> SavioCreditViolet
                else -> SavioSpendRose
            }
            val sign = if (parsed.isRefund) "+" else "-"
            val sym = parsed.currency.ifBlank { "₹" }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GlassCardBg,
                border = BorderStroke(1.dp, SavioEmeraldBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sms_live_preview_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SavioEmeraldContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Parse Preview",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = com.example.ui.theme.SavioAccentText
                        )
                        Text(
                            text = typeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = com.example.ui.theme.SavioAccentText
                        )
                    }

                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = parsed.title.ifBlank { "Parsed Merchant" },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 14.5.sp, fontWeight = FontWeight.Bold
                                ),
                                color = SavioSlateDark
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "From $sender",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                color = SavioSlateMuted
                            )
                        }
                        Text(
                            text = "$sign$sym${sharedTransactionNumberFormatter.format(parsed.amount)}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDirection = TextDirection.Ltr,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = amountColor
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = GlassCardBorderSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GlassSurfaceTranslucent)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = parsed.accountInfo.ifBlank { "Account detected on save" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = SavioSlateBody,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = parsed.category.ifBlank { "Auto-Categorized" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = SavioSlateMuted,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}
