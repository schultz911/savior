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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.sms.ParsedSms
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.SavioSheetShape
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualSmsSheet(
    currency: String,
    instruments: List<String>,
    parse: suspend (String) -> ParsedSms?,
    onDismiss: () -> Unit,
    onReview: (ParsedSms) -> Unit
) {
    val instrumentPlaceholder = "[Instrument]"
    var selectedInstrument by remember { mutableStateOf<String?>(null) }
    var body by remember {
        val now = SimpleDateFormat("dd/MM/yyyy 'at' HH:mm", Locale.US).format(Date())
        mutableStateOf("$instrumentPlaceholder spent $currency [Amount] at [Merchant] on $now.")
    }
    var selecting by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = SavioSheetShape,
        containerColor = GlassCardBg,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Parse SMS", style = MaterialTheme.typography.titleLarge)
            Text("Fill in the amount, merchant, instrument, date and time, or paste a bank SMS.")
            if (instruments.isNotEmpty()) {
                Box {
                    OutlinedButton(onClick = { selecting = true }, enabled = !working) {
                        Text(selectedInstrument ?: "Choose instrument")
                    }
                    DropdownMenu(expanded = selecting, onDismissRequest = { selecting = false }) {
                        instruments.forEach { instrument ->
                            DropdownMenuItem(text = { Text(instrument) }, onClick = {
                                body = body.replaceFirst(selectedInstrument ?: instrumentPlaceholder, instrument)
                                selectedInstrument = instrument
                                selecting = false
                            })
                        }
                    }
                }
            }
            OutlinedTextField(
                value = body,
                onValueChange = {
                    if (selectedInstrument?.let { instrument -> !it.contains(instrument) } == true) {
                        selectedInstrument = null
                    }
                    body = it
                    error = false
                },
                label = { Text("SMS message") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !working,
                minLines = 3,
                maxLines = 6
            )
            Text("Uses OpenRouter when configured. Otherwise, parsing runs on this device.")
            if (error) Text("No spending transaction found. Check the message and try again.")
            Button(
                enabled = !working && body.isNotBlank() && !body.contains("[Amount]") && !body.contains("[Merchant]"),
                onClick = {
                    working = true
                    error = false
                    scope.launch {
                        try {
                            val result = parse(body.replace(instrumentPlaceholder, "").trim())
                            if (result == null) error = true
                            else onReview(result.copy(accountInfo = selectedInstrument ?: result.accountInfo))
                        } finally {
                            working = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (working) "Parsing…" else "Review Transaction") }
        }
    }
}
