package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassCardBg
import com.example.ui.theme.GlassCardBorder
import com.example.ui.theme.SavioAccentText
import com.example.ui.theme.SavioCardShape
import com.example.ui.theme.SavioInputShape
import com.example.ui.theme.SavioSlateDark
import com.example.ui.theme.SavioSlateMuted
import com.example.ui.theme.savioOutlinedTextFieldColors

@Composable
internal fun SavioPicker(
    selected: String?,
    options: List<String>,
    enabled: Boolean = true,
    onSelect: (String?) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = { expanded = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = SavioInputShape,
        border = BorderStroke(1.dp, GlassCardBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = SavioAccentText)
    ) {
        Text(
            if (selected == null) "Choose instrument" else "Instrument: $selected",
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.Default.ExpandMore, contentDescription = null)
    }

    if (expanded && enabled) {
        var query by rememberSaveable { mutableStateOf("") }
        val filtered = options.filter { it.contains(query.trim(), ignoreCase = true) }
        val listState = rememberLazyListState()
        var resultAnnouncement by rememberSaveable { mutableStateOf("") }
        LaunchedEffect(query, filtered.size) {
            delay(250)
            resultAnnouncement = when (filtered.size) {
                0 -> "No matching instruments"
                1 -> "1 instrument"
                else -> "${filtered.size} instruments"
            }
        }
        AlertDialog(
            onDismissRequest = { expanded = false },
            properties = androidx.compose.ui.window.DialogProperties(decorFitsSystemWindows = false),
            modifier = Modifier.imePadding().widthIn(max = 420.dp).border(1.dp, GlassCardBorder, SavioCardShape),
            shape = SavioCardShape,
            containerColor = GlassCardBg,
            tonalElevation = 0.dp,
            title = { Text("Choose instrument", style = MaterialTheme.typography.titleLarge, color = SavioSlateDark) },
            text = {
                Column(
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = resultAnnouncement
                    },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (options.size > 5 || query.isNotBlank()) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search instruments") },
                            singleLine = true,
                            shape = SavioInputShape,
                            colors = savioOutlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (filtered.isNotEmpty() && (listState.canScrollForward || listState.canScrollBackward)) {
                        Text(
                            androidx.compose.ui.res.pluralStringResource(com.example.R.plurals.browse_instruments, filtered.size, filtered.size),
                            color = SavioSlateMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (filtered.isEmpty()) {
                        Text("No instruments match “${query.trim()}”", color = SavioSlateMuted, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 240.dp).selectableGroup(),
                            state = listState
                        ) {
                            items(filtered) { option ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .selectable(selected = option == selected, role = Role.RadioButton) {
                                            expanded = false
                                            onSelect(option)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(option, color = SavioSlateDark, modifier = Modifier.weight(1f))
                                    if (option == selected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = SavioAccentText)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (selected != null) {
                    TextButton(onClick = {
                        expanded = false
                        onSelect(null)
                    }) { Text("Use instrument from SMS", color = SavioAccentText) }
                }
            },
            dismissButton = {
                if (filtered.isEmpty() && query.isNotBlank()) {
                    TextButton(onClick = { query = "" }) { Text("Clear search", color = SavioAccentText) }
                }
                TextButton(onClick = { expanded = false }) { Text("Cancel", color = SavioSlateDark) }
            }
        )
    }
}
