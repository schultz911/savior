package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sms.ParsedSms
import com.example.ui.theme.GlassCardBg
import androidx.compose.material3.ButtonDefaults
import com.example.ui.theme.SavioForestBg
import com.example.ui.theme.SavioForestInk
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.SavioSpendRose
import com.example.ui.theme.savioOutlinedTextFieldColors
import com.example.ui.theme.SavioSheetShape
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ManualSmsDraft(
    val body: String,
    val selectedInstrument: String?,
    val templateInstrument: String?
)

internal class ManualEntrySession {
    var showManualSms by mutableStateOf(false)
    var showSmsDraftChoice by mutableStateOf(false)
    var showManualAddDialog by mutableStateOf(false)
    fun openManualAdd() {
        if (showManualAddDialog) return
        reviewFields = ManualTransactionFields(null)
        showManualAddDialog = true
    }
    var smsDraft by mutableStateOf<ManualSmsDraft?>(null)
    var editingSmsDraft by mutableStateOf<ManualSmsDraft?>(null)
    var parsedManualSms by mutableStateOf<ParsedSms?>(null)
    var reviewFields by mutableStateOf<ManualTransactionFields?>(null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSmsSheet(
    currency: String,
    instruments: List<String>,
    parse: suspend (String) -> ParsedSms?,
    onDismiss: () -> Unit,
    initialDraft: ManualSmsDraft? = null,
    markerOnlyInstruments: Set<String> = emptySet(),
    onDraftChanged: (ManualSmsDraft) -> Unit = {},
    onDraftReviewed: (ManualSmsDraft) -> Unit = {},
    cloudConfigured: Boolean = false,
    onReview: (ParsedSms) -> Unit
) {
    val instrumentPlaceholder = "[Instrument]"
    var selectedInstrument by remember { mutableStateOf(initialDraft?.selectedInstrument) }
    var templateInstrument by remember { mutableStateOf(initialDraft?.templateInstrument) }
    var body by remember {
        val now = SimpleDateFormat("dd/MM/yyyy 'at' HH:mm", Locale.US).format(Date())
        mutableStateOf(initialDraft?.body ?: "$instrumentPlaceholder spent $currency [Amount] at [Merchant] on $now.")
    }
    var working by remember { mutableStateOf(false) }
    var correction by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    SavioModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Parse SMS", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = SavioSlateDark)
                Text("Fill in the template using DD/MM/YYYY for the date, or paste a bank SMS.",
                    style = MaterialTheme.typography.bodyMedium, color = SavioSlateMuted)
                if (instruments.isNotEmpty()) {
                    SavioPicker(selectedInstrument, instruments, enabled = !working) { instrument ->
                        val templatePrefix = templateInstrument ?: instrumentPlaceholder
                        if (body.startsWith("$templatePrefix spent ")) {
                            // A private matching pattern is not part of the bank message.
                            templateInstrument = instrument?.takeUnless { it in markerOnlyInstruments }
                            body = (templateInstrument ?: instrumentPlaceholder) + body.removePrefix(templatePrefix)
                        }
                        selectedInstrument = instrument
                        onDraftChanged(ManualSmsDraft(body, selectedInstrument, templateInstrument))
                        correction = null
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { input ->
                        if (templateInstrument?.let { !input.startsWith("$it spent ") } == true) {
                            templateInstrument = null
                        }
                        body = input
                        onDraftChanged(ManualSmsDraft(body, selectedInstrument, templateInstrument))
                        correction = null
                    },
                    label = { Text("SMS message") },
                    modifier = Modifier.fillMaxWidth().semantics {
                        correction?.let { error(it) }
                    },
                    supportingText = {
                        Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                            correction?.let { Text(it, color = SavioSpendRose) }
                        }
                    },
                    enabled = !working,
                    shape = SavioInputShape,
                    colors = savioOutlinedTextFieldColors(),
                    isError = correction != null,
                    minLines = 3,
                    maxLines = 6
                )
            }
            if (scroll.canScrollForward) {
                Text("Scroll for more", style = MaterialTheme.typography.labelSmall)
            }
            Text(if (cloudConfigured) "Review may send the text you enter to OpenRouter, including account details." else "Parsed on this device.",
                style = MaterialTheme.typography.bodySmall, color = SavioSlateMuted)
            Button(
                enabled = !working,
                onClick = {
                    correction = when {
                        body.isBlank() -> "Paste a bank SMS or fill in the template."
                        "[Amount]" in body && "[Merchant]" in body -> "Replace [Amount] and [Merchant] with the transaction details."
                        "[Amount]" in body -> "Replace [Amount] with the transaction amount."
                        "[Merchant]" in body -> "Replace [Merchant] with the merchant name."
                        else -> com.example.sms.SmsParser.reviewAmountError(body)
                            ?: com.example.sms.SmsParser.reviewTimestampError(body)
                    }
                    if (working || correction != null) return@Button
                    working = true
                    scope.launch {
                        try {
                            val result = parse(body.replace(instrumentPlaceholder, "").trim())
                            if (result == null) correction = "No spending transaction found. Check the message and try again."
                            else if (result.isRefund) {
                                correction = "This is a refund. Open the original purchase in Transaction Details and tap Refund or Edit refund."
                            } else {
                                onDraftReviewed(ManualSmsDraft(body, selectedInstrument, templateInstrument))
                                onReview(result.copy(
                                    accountInfo = selectedInstrument ?: result.accountInfo,
                                    parsedTimestamp = result.parsedTimestamp ?: System.currentTimeMillis()
                                ))
                            }
                        } finally {
                            working = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = SavioInputShape,
                colors = ButtonDefaults.buttonColors(containerColor = SavioForestBg, contentColor = SavioForestInk)
            ) { Text(if (working) "Parsing…" else "Review transaction") }
        }
    }
}
