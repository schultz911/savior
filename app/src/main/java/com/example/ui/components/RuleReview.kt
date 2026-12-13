package com.example.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.SpendTrackerApplication
import com.example.data.ExpenseRepository
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRenameRule
import com.example.data.matchingRule
import com.example.data.mergeCandidates
import com.example.data.mergedWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import kotlinx.coroutines.launch

internal class RuleReview(private val repository: ExpenseRepository?, private val scope: CoroutineScope) {
    data class Prompt(val action: String, val message: String, val accept: () -> Unit)
    var prompt by mutableStateOf<Prompt?>(null)
    private var checking = false

    private fun check(action: String, save: () -> Unit, approved: String? = null, describe: suspend ExpenseRepository.() -> String?) {
        if (checking) return
        if (repository == null) return save()
        checking = true
        scope.launch {
            try {
                val message = try {
                    repository.describe()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    prompt = Prompt("Retry", "Couldn’t check saved rules. Your changes haven’t been saved.") {
                        check(action, save, describe = describe)
                    }
                    return@launch
                }
                if (message == null || message == approved) save()
                else prompt = Prompt(action, message) {
                    check(action, save, approved = message, describe = describe)
                }
            } finally {
                checking = false
            }
        }
    }

    fun merchant(pattern: String?, category: String, alias: String, save: (com.example.data.ReviewedRule?) -> Unit) {
        if (pattern.isNullOrBlank()) return save(null)
        var snapshot = com.example.data.ReviewedRule(pattern, null)
        check("Replace rule", { save(snapshot) }) {
            val existing = getAllMerchantRulesSync().matchingRule(pattern)
            snapshot = com.example.data.ReviewedRule(pattern, existing)
            if (existing == null) return@check null
            if (existing.assignedCategory == category && existing.normalizedAlias == alias.trim() && !existing.isRegex)
                return@check null
            val name = MerchantRenameRule.describe(pattern)
            val stored = MerchantRenameRule.describe(existing.merchantPattern, existing.isRegex)
            val current = stored +
                existing.normalizedAlias.takeIf { it.isNotBlank() }?.let { " → $it" }.orEmpty()
            val proposed = alias.trim().ifBlank { name }
            "Match · $name\nCurrent · $current · ${existing.assignedCategory}\nProposed · $proposed · $category"
        }
    }

    fun instrument(rule: InstrumentRuleEntity, save: (List<InstrumentRuleEntity>) -> Unit) {
        if (rule.last4.isBlank()) return save(emptyList())
        var matches = emptyList<InstrumentRuleEntity>()
        check("Merge instruments", { save(matches) }) {
            matches = rule.mergeCandidates(getAllInstrumentRulesSync())
            if (matches.isEmpty()) return@check null
            val merged = rule.mergedWith(matches)
            val current = matches.joinToString("\n") { (listOf(it.canonicalName) + it.getMarkerList()).joinToString(" · ") }
            "Saved instruments\n$current\n\nMerge into ${merged.canonicalName}\nMarkers · ${com.example.util.Formatters.formatList(merged.getMarkerList()).ifEmpty { "None" }}"
        }
    }
}

@Composable
internal fun rememberRuleReview(): RuleReview {
    val app = LocalContext.current.applicationContext as? SpendTrackerApplication
    val scope = rememberCoroutineScope()
    val review = remember(app, scope) { RuleReview(app?.repository, scope) }
    review.prompt?.let { prompt ->
        SavioDeleteConfirmation(
            icon = Icons.Default.Warning,
            title = if (prompt.action == "Retry") "Check saved rules" else "${prompt.action}?",
            message = prompt.message,
            confirmLabel = prompt.action,
            onDismiss = { review.prompt = null },
            onConfirm = {
                review.prompt = null
                prompt.accept()
            }
        )
    }
    return review
}
