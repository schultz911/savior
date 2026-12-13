package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.example.R
import com.example.SpendTrackerApplication
import com.example.security.AppSecurityManager
import com.example.service.LiveExpenditureNotificationService
import com.example.ui.ExpenseViewModel
import com.example.util.DatabaseBackupHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

internal class RestoreState {
    var preview by mutableStateOf<Pair<DatabaseBackupHelper.RestorePreview, CompletableDeferred<Boolean>>?>(null)
    var failure by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var successCount by mutableIntStateOf(0)
}

internal class RestoreCoordinator(
    val state: RestoreState,
    val openVault: (String) -> Unit,
    val restoreSnapshot: suspend (String) -> Result<Unit>
)

@Composable
internal fun rememberRestoreCoordinator(viewModel: ExpenseViewModel, isVaultLocked: Boolean): RestoreCoordinator {
    val context = LocalContext.current
    val resources = LocalResources.current
    val coroutineScope = rememberCoroutineScope()
    val state = remember { RestoreState() }
    var restoreSummary by remember { mutableStateOf("") }
    var completedRestore by remember { mutableStateOf<String?>(null) }
    if (!isVaultLocked) completedRestore?.let { message ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { completedRestore = null },
            title = { Text("Restore complete") },
            text = { Text(message, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { completedRestore = null }) { Text("Done") }
            }
        )
    }
    val confirmRestoreChanges: suspend (DatabaseBackupHelper.RestorePreview) -> Boolean = { preview ->
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
            val answer = kotlinx.coroutines.CompletableDeferred<Boolean>()
            state.preview = preview to answer
            try { answer.await() } finally { state.preview = null }
        }
    }
    if (!isVaultLocked) state.preview?.let { (preview, answer) ->
        val rows = preview.rows
        val incoming = com.example.ui.components.incomingRefundNotice(preview.adjustments)
        val notice = com.example.ui.components.linkedRefundNotice(rows + preview.linkedPurchases, rows.map { it.id }.toSet())
        com.example.ui.components.SavioDeleteConfirmation(
            title = if (rows.isEmpty()) "Review restore changes" else androidx.compose.ui.res.pluralStringResource(R.plurals.restore_remove_title, rows.size, rows.size),
            message = (preview.changes + listOfNotNull(incoming, notice, "These transactions will be removed.".takeIf { rows.isNotEmpty() }))
                .joinToString("\n").ifEmpty { "The restore preview changed. Review before continuing." },
            confirmLabel = if (rows.isEmpty()) "Restore" else "Restore and remove",
            onDismiss = { answer.complete(false) },
            onConfirm = {
                restoreSummary = listOfNotNull(
                    incoming,
                    "Removed transactions · ${rows.size}".takeIf { rows.isNotEmpty() },
                    "Settings and rule changes · ${preview.changes.size}".takeIf { preview.changes.isNotEmpty() }
                ).joinToString(" ")
                answer.complete(true)
            },
            removalRows = rows
        )
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        AppSecurityManager.onActivityResultCompleted()
        val passphrase = viewModel.pendingRestorePassphrase
        viewModel.pendingRestorePassphrase = ""
        if (uri != null && passphrase.isNotEmpty()) {
            coroutineScope.launch {
                try {
                    val app = context.applicationContext as SpendTrackerApplication
                    restoreSummary = ""
                    lateinit var counts: DatabaseBackupHelper.RestoreCounts
                    val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { inputStream ->
                            DatabaseBackupHelper.restoreEncryptedBackup(
                                onCounts = { counts = it },
                                inputStream = inputStream,
                                passphrase = passphrase,
                                dao = app.database.expenseDao(),
                                preferences = app.preferences,
                                ruleDao = app.database.merchantRuleDao(),
                                instrumentRuleDao = app.database.instrumentRuleDao(),
                                confirmChanges = confirmRestoreChanges
                            )
                        }
                    }
                    if (res != null) {
                        if (res.isSuccess) {
                            viewModel.refreshPreferencesFromStore()
                            app.refreshDisplayAmounts()
                            if (app.preferences.isPersistentNotificationEnabled) {
                                LiveExpenditureNotificationService.updateLiveExpenditure(app)
                            }
                            state.successCount++
                            val count = res.getOrThrow()
                            completedRestore = resources.getQuantityString(R.plurals.vault_restored, count, count) +
                                counts.summary(restoreSummary)
                        } else if (res.exceptionOrNull() !is DatabaseBackupHelper.RestoreCancelled) {
                            state.failure = if (res.exceptionOrNull() is DatabaseBackupHelper.RestoreSizeException) {
                                res.exceptionOrNull()?.message
                            } else if (res.exceptionOrNull() is DatabaseBackupHelper.VaultSaveException) {
                                if (app.preferences.restorePending) "Restore is incomplete. Free up storage and restart Savior."
                                else "Could not save restored data. Check device storage and try again."
                            } else if (res.exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException) {
                                res.exceptionOrNull()?.message.orEmpty()
                            } else "Could not unlock Vault. Check your passphrase and file, then try again."
                        }
                    } else {
                        state.failure = "Could not read backup file. Pick a valid .savior Vault and try again."
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    state.failure = "Could not read backup file. Pick a valid .savior Vault and try again."
                } finally {
                    state.busy = false
                }
            }
        } else {
            state.busy = false
        }
    }

    val openVault: (String) -> Unit = restore@{ passphrase ->
        if (state.busy) return@restore
        state.failure = null
        state.busy = true
        viewModel.pendingRestorePassphrase = passphrase
        AppSecurityManager.markAwaitingActivityResult()
        try {
            restoreBackupLauncher.launch(arrayOf("*/*"))
        } catch (e: Exception) {
            AppSecurityManager.onActivityResultCompleted()
            viewModel.pendingRestorePassphrase = ""
            state.busy = false
            state.failure = "Could not open file picker. Check device file manager and try again."
        }
    }
    val restoreSnapshot: suspend (String) -> Result<Unit> = { passphrase: String ->
        val app = context.applicationContext as SpendTrackerApplication
        restoreSummary = ""
        lateinit var counts: DatabaseBackupHelper.RestoreCounts
        DatabaseBackupHelper.restoreLatestLocalSnapshot(
            onCounts = { counts = it },
            context = context,
            dao = app.database.expenseDao(),
            preferences = app.preferences,
            ruleDao = app.database.merchantRuleDao(),
            passphrase = passphrase,
            instrumentRuleDao = app.database.instrumentRuleDao(),
            confirmChanges = confirmRestoreChanges
        ).map { restored ->
            viewModel.refreshPreferencesFromStore()
            app.refreshDisplayAmounts()
            if (app.preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(app)
            }
            val date = com.example.util.Formatters.formatDate(restored.timestamp, "yMMMd")
            completedRestore = app.resources.getQuantityString(
                R.plurals.snapshot_restored, restored.transactionCount, restored.transactionCount, date
            ) + counts.summary(restoreSummary)
            Unit
        }
    }
    return RestoreCoordinator(state, openVault, restoreSnapshot)
}

private fun DatabaseBackupHelper.RestoreCounts.summary(changes: String) =
    "\nAlready present · $present\nSkipped because deleted · $deleted" +
        if (changes.isBlank()) "" else "\n$changes"
