package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.service.LiveExpenditureNotificationService
import com.example.sms.SmsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class TransactionChanged : IllegalStateException()

class ManualEntryConflict(val existing: ExpenseEntity, val draft: ExpenseEntity) : Exception()

class ExpenseRepository(
    private val context: Context,
    private val expenseDao: ExpenseDao,
    private val preferences: ExpensePreferences,
    private val merchantRuleDao: MerchantRuleDao? = null,
    private val instrumentRuleDao: InstrumentRuleDao? = null
) {
    private val syncMutex = Mutex()

    val allExpenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()
    val allMonthKeys: Flow<List<String>> = expenseDao.getAllMonthKeys()
    val allMerchantRules: Flow<List<MerchantRuleEntity>> =
        merchantRuleDao?.getAllRules() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    val allInstrumentRules: Flow<List<InstrumentRuleEntity>> =
        instrumentRuleDao?.getAllInstruments() ?: kotlinx.coroutines.flow.flowOf(emptyList())

    suspend fun insertMerchantRule(rule: MerchantRuleEntity, reviewed: ReviewedRule? = null): Long = withContext(Dispatchers.IO) {
        merchantRuleDao?.saveReviewedRule(rule, reviewed) ?: -1L
    }

    suspend fun deleteMerchantRule(id: Long) = withContext(Dispatchers.IO) {
        val rules = merchantRuleDao ?: return@withContext
        val rule = rules.getAllRulesSync().firstOrNull { it.id == id } ?: return@withContext
        rules.deleteRule(id)
        if (rule.matchKey().startsWith("plain:")) {
            preferences.clearLegacyRuleCategory(literalPattern(rule.merchantPattern), rule.assignedCategory)
        }
    }

    suspend fun getAllMerchantRulesSync(): List<MerchantRuleEntity> = withContext(Dispatchers.IO) {
        merchantRuleDao?.getAllRulesSync() ?: emptyList()
    }

    suspend fun getAllInstrumentRulesSync(): List<InstrumentRuleEntity> = withContext(Dispatchers.IO) {
        instrumentRuleDao?.getAllInstrumentsSync() ?: emptyList()
    }

    suspend fun saveAndClubInstrumentRule(
        rule: InstrumentRuleEntity,
        original: InstrumentRuleEntity = rule,
        reviewedMatches: List<InstrumentRuleEntity> = emptyList()
    ): InstrumentRuleEntity = withContext(Dispatchers.IO) {
        val dao = checkNotNull(instrumentRuleDao)
        suspend fun persist(): InstrumentRuleEntity {
            val before = dao.getAllInstrumentsSync()
            if (original.id != rule.id || (rule.id != 0L && original !in before)) throw RuleChanged()
            val matches = rule.mergeCandidates(before)
            if (matches != reviewedMatches) throw RuleChanged()
            val saved = rule.mergedWith(matches)
            if (saved.id == 0L) return saved.copy(id = dao.insertInstrument(saved))
            dao.updateInstrument(saved)
            for (match in matches) {
                if (match.id != saved.id) dao.deleteInstrumentById(match.id)
            }

            // Only move manual entries when both the old and new names identify one instrument.
            val affected = matches.mapTo(mutableSetOf()) { it.id }.apply { add(saved.id) }
            if (before.none { it.id !in affected && it.canonicalName.equals(saved.canonicalName, true) }) {
                for (old in before.filter { it.id in affected }) {
                    if (old.canonicalName != saved.canonicalName &&
                        before.count { it.canonicalName.equals(old.canonicalName, true) } == 1) {
                        expenseDao.renameManualInstrument(old.canonicalName, saved.canonicalName)
                    }
                }
            }
            return saved
        }

        val app = context.applicationContext as? com.example.SpendTrackerApplication
        if (app != null) app.database.withTransaction { persist() } else persist()
    }

    suspend fun deleteInstrumentRule(id: Long) = withContext(Dispatchers.IO) {
        instrumentRuleDao?.deleteInstrumentById(id)
    }

    private suspend fun reviewedTransaction(id: Long, expected: ExpenseEntity?): ExpenseEntity {
        val row = expenseDao.getExpenseById(id) ?: throw TransactionChanged()
        if (expected != null && row != expected) {
            val visible = withDueRefunds(listOf(row), System.currentTimeMillis(), expenseDao.getLinkedRefunds(row.portableId))
            if (visible.single() != expected) throw TransactionChanged()
        }
        return row
    }

    /** Returns the merchant only when a future rule was saved. */
    suspend fun assignCategory(
        expenseId: Long,
        category: String,
        alias: String? = null,
        saveAsRule: Boolean = true,
        reviewed: com.example.data.ReviewedRule? = null,
        expected: ExpenseEntity? = null
    ): String? = withContext(Dispatchers.IO) {
        var matchedMerchant: String? = null
        val newType = when {
            category.trim().equals("Self", ignoreCase = true) -> ExpenseType.SELF
            category.trim().equals("Credit Card Bill", ignoreCase = true) -> ExpenseType.CREDIT_CARD
            category.trim().equals("Transfers", ignoreCase = true) -> ExpenseType.P2P
            else -> ExpenseType.MERCHANT
        }
        val effectiveAlias = if (!alias.isNullOrBlank()) alias.trim() else ""
        expenseDao.restoreVaultRows {
            val target = reviewedTransaction(expenseId, expected)
            if (ExpenseEntity.isRefundCategory(category) && (saveAsRule || !target.isRefundOrReversal)) {
                if (expected != null) throw TransactionChanged()
                return@restoreVaultRows emptyList()
            }
            val merchant = target.merchantOrRecipient.trim()
            expenseDao.updateCategoryAndType(expenseId, category, newType)
            if (effectiveAlias.isNotBlank() && !effectiveAlias.equals(merchant, ignoreCase = true)) {
                expenseDao.updateMerchantName(expenseId, effectiveAlias)
            }
            if (saveAsRule && merchantRuleDao != null && ExpenseEntity.canAutoTag(merchant)) {
                matchedMerchant = merchant
                merchantRuleDao.saveReviewedRule(reviewed = reviewed, rule =
                    MerchantRuleEntity(
                        merchantPattern = merchant,
                        assignedCategory = category,
                        normalizedAlias = effectiveAlias,
                        isRegex = false,
                        createdAt = System.currentTimeMillis()
                    )
                )
                expenseDao.updateCategoryAndTypeForMerchant(merchant, category, newType)
                if (effectiveAlias.isNotBlank() && !effectiveAlias.equals(merchant, ignoreCase = true)) {
                    expenseDao.updateMerchantNameForMatching(merchant, effectiveAlias)
                }
            }
            emptyList()
        }

        val updatedExpense = expenseDao.getExpenseById(expenseId)
        if (updatedExpense != null) {
            com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlert(context, updatedExpense)
        }
        refreshAfterCommit()
        matchedMerchant
    }

    suspend fun addManualExpense(
        amount: Double,
        merchant: String,
        category: String,
        type: ExpenseType,
        accountInfo: String,
        timestamp: Long = System.currentTimeMillis(),
        currency: String = preferences.currency,
        confirmedConflict: ExpenseEntity? = null
    ): ExpenseEntity = withContext(Dispatchers.IO) {
        val effectiveCategory = if (category.isNotBlank()) {
            category
        } else {
            (merchantRuleDao?.getAllRulesSync()?.matchingRule(merchant)?.takeUnless { it.isRegex }?.assignedCategory
                ?.takeIf { it.isNotBlank() } ?: preferences.getMerchantCategory(merchant))?.takeUnless { ExpenseEntity.isRefundCategory(it.trim()) }
                ?: "General Spend"
        }
        require(!ExpenseEntity.isRefundCategory(effectiveCategory.trim()))
        val entity = ExpenseEntity(
            amount = amount,
            currency = currency,
            type = type,
            merchantOrRecipient = merchant,
            originalMerchant = merchant,
            accountInfo = accountInfo,
            category = effectiveCategory,
            rawBody = "Manual Entry: $merchant $effectiveCategory",
            sender = "Manual",
            timestamp = timestamp
        )
        val app = context.applicationContext as? com.example.SpendTrackerApplication
        val display = preferences.currency
        val projected = if (entity.hasDisplayAmount(display)) entity
            else app?.exchangeRates?.withCachedRate(entity, display) ?: entity
        suspend fun insert(): ExpenseEntity {
            val sameTime = expenseDao.manualEntriesAt(timestamp)
            val matches = sameTime.filter {
                (it.sourceAmount ?: it.amount) == amount &&
                    ExchangeRates.code(it.sourceCurrency ?: it.currency) == ExchangeRates.code(currency)
            }
            // Compare the recorded amount even when several pending conversions project to zero.
            val existing = matches.firstOrNull {
                it.merchantOrRecipient.equals(merchant, true) && it.accountInfo == accountInfo
            } ?: matches.firstOrNull()
            if (existing != null && existing != confirmedConflict) throw ManualEntryConflict(existing, entity)
            val needsId = sameTime.isNotEmpty()
            val row = if (needsId) {
                projected.copy(smsId = (expenseDao.getLowestRestoredSmsId() ?: 0L) - 1L)
            } else projected
            val id = expenseDao.insertExpense(row)
            check(id > 0)
            return row.copy(id = id)
        }
        val inserted = if (app != null) app.database.withTransaction { insert() } else insert()
        if (merchant.isNotBlank() && category == effectiveCategory && category.isNotBlank()) {
            preferences.saveMerchantCategory(merchant, effectiveCategory)
        }
        if (!inserted.hasDisplayAmount(display)) app?.refreshDisplayAmounts()
        com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlert(context, inserted)
        com.example.service.ExpenseProcessingHelper.checkPossibleDuplicateSpend(context, inserted)
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
        inserted
    }

    suspend fun updateMerchantName(id: Long, newMerchant: String) = withContext(Dispatchers.IO) {
        val cleanName = newMerchant.trim()
        if (cleanName.isBlank()) return@withContext
        expenseDao.updateMerchantName(id, cleanName)
        refreshAfterCommit()
    }

    internal suspend fun previewMerchantRename(id: Long): Pair<String, Set<Long>>? = withContext(Dispatchers.IO) {
        val row = expenseDao.getExpenseById(id) ?: return@withContext null
        val pattern = MerchantRenameRule.pattern(row) ?: return@withContext null
        pattern to expenseDao.getAllExpensesSync().filter { it.id == id || MerchantRenameRule.matches(pattern, it) }
            .mapTo(linkedSetOf()) { it.id }
    }

    internal suspend fun applyMerchantRename(id: Long, alias: String, category: String, preview: Pair<String, Set<Long>>, reviewed: ReviewedRule? = null): Boolean =
        withContext(Dispatchers.IO) {
            val rules = merchantRuleDao ?: return@withContext false
            if (alias.isBlank() || category.isBlank()) return@withContext false
            val app = context.applicationContext as com.example.SpendTrackerApplication
            val applied = app.database.withTransaction {
                if (previewMerchantRename(id) != preview) return@withTransaction false
                val type = when (category) {
                    "Self" -> ExpenseType.SELF
                    "Credit Card Bill" -> ExpenseType.CREDIT_CARD
                    "Transfers" -> ExpenseType.P2P
                    else -> ExpenseType.MERCHANT
                }
                rules.saveReviewedRule(reviewed = reviewed, rule = MerchantRuleEntity(
                    merchantPattern = preview.first, assignedCategory = category, normalizedAlias = alias.trim(),
                    isRegex = false, createdAt = System.currentTimeMillis()
                ))
                for (rowId in preview.second) {
                    expenseDao.updateMerchantName(rowId, alias.trim())
                    expenseDao.updateCategoryAndType(rowId, category, type)
                }
                true
            }
            if (applied && preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }
            applied
        }

    suspend fun repairUnnamedSmsTransactions() = withContext(Dispatchers.IO) {
        for (expense in expenseDao.getUnnamedSmsTransactions()) {
            val name = com.example.sms.SmsParser.parse(expense.rawBody, expense.sender)?.title ?: continue
            val parser = com.example.sms.SmsParser
            if (expense.merchantOrRecipient.equals("Report", true) && !parser.isUnknownAccountTransfer(expense)) continue
            val repairedName = if (parser.isUnknownAccountTransfer(expense)) {
                parser.transferPayee(name, expense.rawBody)
            } else name
            if (parser.isNamedPayee(repairedName) || repairedName.startsWith("a/c **")) {
                expenseDao.repairSmsName(expense.id, expense.portableId, expense.merchantOrRecipient, repairedName)
            }
        }
    }

    private suspend fun linkedSource(purchase: ExpenseEntity) =
        expenseDao.getLinkedRefunds(purchase.portableId).filter { it.timestamp <= System.currentTimeMillis() }.sumOf { it.sourceAmount ?: it.amount }

    suspend fun linkedRefundMinimum(purchase: ExpenseEntity) = linkedMinimum(purchase, linkedSource(purchase))

    private fun linkedMinimum(purchase: ExpenseEntity, source: Double): Double {
        val original = purchase.sourceAmount ?: purchase.amount
        if (original <= 0.0) return 0.0
        return (source / original).coerceIn(0.0, 1.0) * purchase.amount
    }

    suspend fun setRefundedAmount(reviewed: ExpenseEntity, refundAmount: Double, reviewedMinimum: Double): Double? = withContext(Dispatchers.IO) {
        val app = context.applicationContext as com.example.SpendTrackerApplication
        val saved = app.database.withTransaction {
            val id = reviewed.id
            val purchase = expenseDao.getExpenseById(id) ?: return@withTransaction null
            val now = System.currentTimeMillis()
            val credits = expenseDao.getLinkedRefunds(purchase.portableId)
            if (withDueRefunds(listOf(purchase), now, credits).single() != reviewed) return@withTransaction null
            val linkedSource = credits.filter { it.timestamp <= now }.sumOf { it.sourceAmount ?: it.amount }
            val future = credits.filter { it.timestamp > now }.sumOf { it.sourceAmount ?: it.amount }
            if (linkedMinimum(purchase, linkedSource) != reviewedMinimum) return@withTransaction null
            val original = purchase.sourceAmount ?: purchase.amount
            val requestedSource = when {
                purchase.amount <= 0 -> 0.0
                refundAmount >= purchase.amount -> original
                original == purchase.amount -> refundAmount
                else -> refundAmount * original / purchase.amount
            }
            val combined = (maxOf(linkedSource, requestedSource) + future).coerceAtMost(original)
            if (requestedSource + future > original + 0.000001) return@withTransaction null
            val display = when {
                original <= 0 -> 0.0
                combined >= original -> purchase.amount
                original == purchase.amount -> combined
                else -> combined * purchase.amount / original
            }
            expenseDao.setRefundedAmount(id, display, combined.takeIf { purchase.sourceAmount != null })
            if (future == 0.0) display else maxOf(reviewedMinimum, refundAmount)
        }
        refreshAfterCommit()
        saved
    }

    suspend fun getExpensesSince(sinceTimestamp: Long): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        expenseDao.getExpensesSinceSync(sinceTimestamp)
    }

    suspend fun updateIsRecurring(id: Long, isRecurring: Boolean) = withContext(Dispatchers.IO) {
        expenseDao.updateIsRecurring(id, isRecurring)
    }

    suspend fun stopRecurringBills(ids: List<Long>) = withContext(Dispatchers.IO) {
        expenseDao.restoreVaultRows {
            ids.chunked(500).forEach { expenseDao.stopRecurringBills(it) }
            emptyList()
        }
    }

    suspend fun resolveLegacyExclusion(refund: ExpenseEntity, purchase: ExpenseEntity?): Boolean {
        val app = context.applicationContext as com.example.SpendTrackerApplication
        return app.database.withTransaction {
            if (!refund.isExcluded || !refund.isRefundOrReversal || refund.refundPurchaseId != null ||
                expenseDao.getExpenseById(refund.id) != refund) return@withTransaction false
            if (purchase == null) expenseDao.updateIsExcluded(refund.id, false)
            else {
                if (purchase !in getLegacyRefundPurchases(refund)) return@withTransaction false
                expenseDao.linkRestoredRefund(refund.id, purchase.portableId)
            }
            true
        }
    }

    suspend fun updateIsExcluded(id: Long, isExcluded: Boolean) = withContext(Dispatchers.IO) {
        expenseDao.updateIsExcluded(id, isExcluded)
        refreshAfterCommit()
    }

    suspend fun updateIsRecurringForMerchant(merchant: String, isRecurring: Boolean) = withContext(Dispatchers.IO) {
        val currency = preferences.currency
        (context.applicationContext as com.example.SpendTrackerApplication).database.withTransaction {
            val now = System.currentTimeMillis()
            val matches = withDueRefunds(expenseDao.merchantTransactions(merchant), now, expenseDao.futureLinkedRefunds(now)).filter {
                if (isRecurring) it.canStartRecurring(currency) && !it.isRecurring else it.isRecurring
            }
            matches.forEach { expenseDao.updateIsRecurring(it.id, isRecurring) }
            matches.size
        }
    }

    suspend fun getExpensesByIds(ids: List<Long>): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        withDueRefunds(storedExpensesByIds(ids), now, expenseDao.futureLinkedRefunds(now))
    }

    private suspend fun storedExpensesByIds(ids: List<Long>): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) emptyList()
        else ids.chunked(500).flatMap { expenseDao.getExpensesByIds(it) }.sortedByDescending { it.timestamp }
    }

    suspend fun getLegacyRefundPurchases(refund: ExpenseEntity): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        val refundCurrency = ExchangeRates.code(refund.sourceCurrency ?: refund.currency)
        val refundAmount = refund.sourceAmount ?: refund.amount
        val candidates = expenseDao.getExpensesSinceSync(refund.timestamp - 30L * 24 * 60 * 60 * 1000).filter {
            !it.isRefundOrReversal && it.timestamp <= refund.timestamp + 3_600_000L &&
                ExchangeRates.code(it.sourceCurrency ?: it.currency) == refundCurrency &&
                (it.sourceRefundedAmount ?: it.refundedAmount) + 0.000001 >= refundAmount
        }
        val linked = candidates.map { it.portableId }.chunked(500).flatMap { expenseDao.linkedRefundsFor(it) }
            .groupBy { it.refundPurchaseId }
        candidates.filter { purchase ->
            val applied = linked[purchase.portableId].orEmpty().sumOf { it.sourceAmount ?: it.amount }
            (purchase.sourceRefundedAmount ?: purchase.refundedAmount) - applied + 0.000001 >= refundAmount
        }
    }

    // Keep detached links only for the lifetime of the Undo action.
    private class DeletedRows(rows: List<ExpenseEntity>, val detached: List<ExpenseEntity>) : List<ExpenseEntity> by rows

    // Room serializes these transactions. A queued parent Undo may outlive a separate refund Undo.
    private val pendingUndos = java.util.WeakHashMap<DeletedRows, MutableMap<String, ExpenseEntity>>()

    class RefundPurchaseRequired(val refund: ExpenseEntity) : IllegalStateException()

    data class MonthRemoval(val monthKey: String, val rows: Set<ExpenseEntity>, val hidden: Int, val future: Int)
    class MonthChanged(val latest: MonthRemoval) : IllegalStateException()

    suspend fun previewMonthRemoval(monthKey: String): MonthRemoval {
        val rows = expenseDao.getExpensesForMonthSync(monthKey).toSet()
        val blacklist = com.example.engine.SpendLedger.normalizeBlacklist(preferences.getBlacklistedMerchants())
        val now = System.currentTimeMillis()
        return MonthRemoval(monthKey, rows,
            rows.count { com.example.engine.SpendLedger.isBlacklisted(it.merchantOrRecipient, blacklist) },
            rows.count { it.timestamp > now })
    }

    suspend fun deleteExpenses(
        ids: List<Long>,
        legacyPurchase: ExpenseEntity? = null,
        duplicateKeepId: Long? = null,
        expectedMonth: MonthRemoval? = null,
        duplicatePrimaryId: Long? = duplicateKeepId,
        reviewedRefund: ExpenseEntity? = null
    ): List<ExpenseEntity> =
        withContext(Dispatchers.IO) {
            val deleted = expenseDao.deleteLedgerRows {
                if (expectedMonth != null) {
                    val latest = previewMonthRemoval(expectedMonth.monthKey)
                    if (latest != expectedMonth) throw MonthChanged(latest)
                    check(ids.toSet() == latest.rows.map { it.id }.toSet())
                }
                val expenses = storedExpensesByIds(ids)
                if (reviewedRefund != null) check(expenses.singleOrNull() == reviewedRefund)
                if (duplicateKeepId != null) {
                    val blacklist = com.example.engine.SpendLedger.normalizeBlacklist(preferences.getBlacklistedMerchants())
                    val kept = storedExpensesByIds(listOf(duplicateKeepId)).singleOrNull()
                    check(kept != null && duplicateKeepId !in ids && expenses.size == ids.size &&
                        duplicatePrimaryId != null && com.example.engine.SpendLedger.validDuplicateGroup(
                            expenses + kept, duplicatePrimaryId, preferences.currency, blacklist))
                }
                val deletingIds = expenses.mapTo(mutableSetOf()) { it.id }
                val undoRows = expenses.map { expense ->
                    if (!expense.isRefundOrReversal || (!expense.isExcluded && expense.refundPurchaseId == null)) return@map expense
                    if (legacyPurchase == null && expense == reviewedRefund && expense.refundPurchaseId == null) return@map expense
                    val purchaseId = expense.refundPurchaseId ?: run {
                        val selected = legacyPurchase?.takeIf { expenses.size == 1 }
                            ?: throw RefundPurchaseRequired(expense)
                        if (selected !in getLegacyRefundPurchases(expense)) {
                            throw RefundPurchaseRequired(expense)
                        }
                        selected.portableId
                    }
                    val purchase = expenseDao.getExpenseByPortableId(purchaseId)
                    if (purchase != null && purchase.id !in deletingIds) {
                        expenseDao.applyRefund(purchase.id, -(expense.sourceAmount ?: expense.amount))
                    }
                    expense.copy(refundPurchaseId = purchaseId)
                }
                val now = System.currentTimeMillis()
                expenseDao.saveLedgerDeletions(expenses.map { LedgerDeletion.forRow(it, true, now) })
                ids.chunked(500).forEach { expenseDao.deleteExpensesByIds(it) }
                val detached = expenses.map { it.portableId }.chunked(500).flatMap { keys ->
                    val survivors = expenseDao.linkedRefundsFor(keys)
                    if (survivors.isNotEmpty()) expenseDao.detachRefunds(keys)
                    survivors
                }
                DeletedRows(undoRows, detached).also { pendingUndos[it] = mutableMapOf() }
            }
            refreshAfterCommit()
            deleted
        }

    // A notification failure cannot roll back a committed ledger change.
    private suspend fun refreshAfterCommit() {
        com.example.runAppTask("Live bar refresh after ledger change") {
            if (preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }
        }
    }

    class UndoRefundConflict : IllegalStateException()

    private suspend fun restoreCredit(purchase: ExpenseEntity, credit: ExpenseEntity) {
        val amount = credit.sourceAmount ?: credit.amount
        val remaining = (purchase.sourceAmount ?: purchase.amount) -
            (purchase.sourceRefundedAmount ?: purchase.refundedAmount)
        if (purchase.isRefundOrReversal || remaining + 0.000001 < amount ||
            ExchangeRates.code(purchase.sourceCurrency ?: purchase.currency) !=
            ExchangeRates.code(credit.sourceCurrency ?: credit.currency)) throw UndoRefundConflict()
        expenseDao.applyRefund(purchase.id, amount)
    }

    suspend fun insertExpenses(expenses: List<ExpenseEntity>) = withContext(Dispatchers.IO) {
        if (expenses.isEmpty()) return@withContext 0
        val restored = expenseDao.restoreVaultRows {
            val inserted = expenseDao.insertExpenses(expenses)
            val now = System.currentTimeMillis()
            expenseDao.saveLedgerDeletions(expenses.zip(inserted).filter { it.second > 0 }
                .map { LedgerDeletion.forRow(it.first, false, now) })
            val restoredIds = expenses.zip(inserted).filter { it.second > 0 }.mapTo(mutableSetOf()) { it.first.portableId }
            // A skipped credit in the same batch also left its adjustment on the restored parent.
            val skippedCredits = expenses.filterIndexed { index, row ->
                inserted[index] <= 0 && row.refundPurchaseId in restoredIds
            }
            for (refund in (expenses as? DeletedRows)?.detached.orEmpty() + skippedCredits) {
                val parent = refund.refundPurchaseId ?: continue
                if (parent !in restoredIds) continue
                val current = expenseDao.getExpenseByPortableId(refund.portableId)
                val source = refund.sourceAmount ?: refund.amount
                if (current != null && current.refundPurchaseId == null && !current.isExcluded &&
                    current.isRefundOrReversal && (current.sourceAmount ?: current.amount) == source &&
                    (current.sourceCurrency ?: current.currency) == (refund.sourceCurrency ?: refund.currency)) {
                    expenseDao.linkRestoredRefund(current.id, parent)
                } else if (current?.refundPurchaseId != parent) {
                    expenseDao.getExpenseByPortableId(parent)?.let { expenseDao.applyRefund(it.id, -source) }
                }
            }
            if (expenses is DeletedRows) {
                for (credit in pendingUndos[expenses].orEmpty().values) {
                    val parent = credit.refundPurchaseId ?: continue
                    if (parent !in restoredIds) continue
                    val current = expenseDao.getExpenseByPortableId(credit.portableId) ?: continue
                    if (current.refundPurchaseId != null || current.isExcluded || !current.isRefundOrReversal ||
                        (current.sourceAmount ?: current.amount) != (credit.sourceAmount ?: credit.amount) ||
                        (current.sourceCurrency ?: current.currency) != (credit.sourceCurrency ?: credit.currency)) continue
                    expenseDao.linkRestoredRefund(current.id, parent)
                    val purchase = checkNotNull(expenseDao.getExpenseByPortableId(parent))
                    restoreCredit(purchase, credit)
                }
            }
            for ((expense, id) in expenses.zip(inserted)) {
                val purchaseId = expense.refundPurchaseId ?: continue
                if (id > 0 && purchaseId !in restoredIds) {
                    val purchase = expenseDao.getExpenseByPortableId(purchaseId)
                    if (purchase != null) {
                        restoreCredit(purchase, expense)
                    } else {
                        expenseDao.detachRefunds(listOf(purchaseId))
                        pendingUndos.forEach { (batch, credits) ->
                            if (batch.any { it.portableId == purchaseId }) credits[expense.portableId] = expense
                        }
                    }
                }
            }
            inserted
        }
        refreshAfterCommit()
        restored.count { it > 0 }
    }

    suspend fun resolveUnknownTransfer(
        expenseId: Long,
        isSelf: Boolean,
        displayName: String,
        matchPattern: String,
        saveRule: Boolean,
        reviewed: com.example.data.ReviewedRule? = null,
        expected: ExpenseEntity? = null
    ) = withContext(Dispatchers.IO) {
        val targetType = if (isSelf) ExpenseType.SELF else ExpenseType.P2P
        val targetCategory = if (isSelf) "Self" else "Transfers"
        val cleanName = displayName.trim().ifBlank { if (isSelf) "Self Transfer" else "Transfer Recipient" }
        val cleanPattern = matchPattern.trim()

        val app = context.applicationContext as com.example.SpendTrackerApplication
        val ruleSaved = app.database.withTransaction {
            reviewedTransaction(expenseId, expected)
            expenseDao.updateCategoryAndType(expenseId, targetCategory, targetType)
            expenseDao.updateMerchantName(expenseId, cleanName)

            val rules = merchantRuleDao
            if (saveRule && rules != null &&
                literalPattern(cleanPattern).isNotEmpty() && cleanPattern.length >= com.example.util.InputValidation.MIN_TRANSFER_RULE_LENGTH
            ) {
                rules.saveReviewedRule(reviewed = reviewed, rule =
                    MerchantRuleEntity(
                        merchantPattern = cleanPattern,
                        assignedCategory = targetCategory,
                        normalizedAlias = cleanName,
                        isRegex = false,
                        createdAt = System.currentTimeMillis()
                    )
                )
                // Retroactively update only matching P2P/transfer expenses (never overwrite merchant/card spends)
                val word = literalWord(literalPattern(cleanPattern))
                val all = expenseDao.getAllExpensesSync()
                for (exp in all) {
                    if (exp.id == expenseId || exp.isRefundOrReversal) continue
                    val isTransfer = exp.type == ExpenseType.P2P || exp.category.trim().equals("Transfers", ignoreCase = true)
                    if (!isTransfer) continue
                    if (word.containsMatchIn(exp.merchantOrRecipient) || word.containsMatchIn(exp.rawBody)) {
                        expenseDao.updateCategoryAndType(exp.id, targetCategory, targetType)
                        expenseDao.updateMerchantName(exp.id, cleanName)
                    }
                }
                true
            } else false
        }

        refreshAfterCommit()
        ruleSaved
    }

    suspend fun reconcileRecurringBill(
        billExpenseId: Long,
        expense: ExpenseEntity,
        saveAliasRule: Boolean,
        reviewed: com.example.data.ReviewedRule? = null,
        reviewedBill: com.example.engine.PredictedRecurringBill? = null
    ): Boolean = withContext(Dispatchers.IO) {
        suspend fun reconcile(): Boolean {
            val bill = expenseDao.getExpenseById(billExpenseId) ?: return false
            val now = System.currentTimeMillis()
            val future = expenseDao.futureLinkedRefunds(now)
            val payment = withDueRefunds(listOf(expenseDao.getExpenseById(expense.id) ?: return false), now, future).single()
            val ledger = com.example.engine.SpendLedger
            val blacklist = ledger.normalizeBlacklist(preferences.getBlacklistedMerchants())
            val merchant = bill.merchantOrRecipient.trim()
            if (payment != expense || merchant.isBlank() || !bill.isRecurring || bill.monthKey >= payment.monthKey ||
                !bill.supportsRecurring || !bill.hasDisplayAmount(preferences.currency) ||
                payment.timestamp > System.currentTimeMillis() || !payment.canReconcile(preferences.currency) ||
                ledger.isBlacklisted(merchant, blacklist) ||
                ledger.isBlacklisted(payment.merchantOrRecipient, blacklist)
            ) return false

            // A fully refunded link no longer settles the bill. Check Radar inside this transaction.
            val recurring = com.example.engine.RecurringDetectionEngine.currentBills(
                withDueRefunds(expenseDao.getRecurringExpensesSync(), now, future), payment.monthKey, preferences.getIgnoredRecurringMerchants(),
                preferences.currency, blacklist, System.currentTimeMillis()
            )
            if (recurring.bills.none { it.expenseId == bill.id && !it.isPaidThisMonth && (reviewedBill == null || reviewedBill == it) }) return false
            val sameMerchant = payment.merchantOrRecipient.equals(merchant, ignoreCase = true)
            val displayName = if (sameMerchant) payment.merchantOrRecipient else merchant
            if (expenseDao.linkRecurringPayment(payment.id, bill.portableId, displayName) == 0) return false

            if (saveAliasRule && !sameMerchant) {
                val pattern = payment.originalMerchant.ifBlank { payment.merchantOrRecipient }.trim()
                if (ExpenseEntity.canAutoTag(pattern) && !pattern.equals(merchant, ignoreCase = true)) {
                    merchantRuleDao?.saveReviewedRule(reviewed = reviewed, rule =
                        MerchantRuleEntity(
                            merchantPattern = pattern,
                            assignedCategory = bill.category.ifBlank { payment.category },
                            normalizedAlias = merchant,
                            isRegex = false,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            return true
        }

        val app = context.applicationContext as? com.example.SpendTrackerApplication
        val reconciled = if (app != null) app.database.withTransaction { reconcile() } else reconcile()
        if (reconciled) refreshAfterCommit()
        reconciled
    }

    suspend fun clearAll(approved: Set<String>): Boolean = withContext(Dispatchers.IO) {
        var erased = false
        syncMutex.lock()
        try {
            expenseDao.deleteLedgerRows {
                val rows = expenseDao.getAllExpensesSync()
                if (rows.size != approved.size || rows.any { it.portableId !in approved }) return@deleteLedgerRows emptyList()
                val now = System.currentTimeMillis()
                expenseDao.saveLedgerDeletions(rows.map { LedgerDeletion.forRow(it, true, now) })
                expenseDao.clearAll()
                erased = true
                emptyList()
            }
            if (!erased) return@withContext false
            preferences.lastSyncTimestamp = System.currentTimeMillis() + 60_000L
        } finally {
            syncMutex.unlock()
        }
        refreshAfterCommit()
        true
    }

    suspend fun duplicateSmsMonth(body: String, sender: String, timestamp: Long): String? =
        if (body.length <= 10) null else expenseDao.duplicateMonth(body, sender, timestamp)

    suspend fun parseAndAddMessage(rawBody: String, sender: String = "TestSMS"): Boolean =
        withContext(Dispatchers.IO) {
            val parsedTime = com.example.sms.SmsParser.extractDateTime(rawBody) ?: System.currentTimeMillis()
            val inserted = com.example.service.ExpenseProcessingHelper.processRawSms(
                context = context,
                rawText = rawBody,
                sender = sender,
                timestamp = parsedTime
            )
            inserted != null
        }

    suspend fun syncInbox(onProgress: ((current: Int, total: Int) -> Unit)? = null): Int? =
        scanInbox(onProgress = onProgress)?.added

    suspend fun rescanAllInbox(
        monthKey: String,
        allowEmpty: Boolean = false,
        reviewedRows: Set<ExpenseEntity>? = null,
        onProgress: ((current: Int, total: Int) -> Unit)? = null
    ): InboxScanResult = checkNotNull(scanInbox(resetMonth = monthKey, reviewedRows = reviewedRows ?: previewMonthRemoval(monthKey).rows, allowEmpty = allowEmpty, onProgress = onProgress))

    data class InboxScanResult(val checked: Int, val added: Int, val removed: Int = 0, val confirmEmpty: Boolean = false)

    private class EmptyRescan : RuntimeException()

    private suspend fun scanInbox(
        resetMonth: String? = null,
        allowEmpty: Boolean = false,
        reviewedRows: Set<ExpenseEntity>? = null,
        onProgress: ((current: Int, total: Int) -> Unit)?
    ): InboxScanResult? = withContext(Dispatchers.IO + com.example.ai.CloudRequestSession()) {
        check(SmsReader.hasReadSmsPermission(context)) { "SMS read permission is required." }
        if (resetMonth != null) syncMutex.lock()
        else if (!syncMutex.tryLock()) return@withContext null
        try {
            val scanStartedAt = System.currentTimeMillis()
            val calendar = java.util.Calendar.getInstance().apply {
                timeInMillis = scanStartedAt
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            if (resetMonth != null) {
                val monthFormat = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).apply {
                    isLenient = false
                }
                calendar.time = requireNotNull(monthFormat.parse(resetMonth)) { "Invalid month." }
                require(monthFormat.format(calendar.time) == resetMonth) { "Invalid month." }
            }
            val lastSync = preferences.lastSyncTimestamp
            val sinceTimestamp = if (resetMonth != null || lastSync == 0L) calendar.timeInMillis
                else (lastSync - 60_000L).coerceAtLeast(1L)
            val untilTimestamp = if (resetMonth != null) {
                calendar.add(java.util.Calendar.MONTH, 1)
                calendar.timeInMillis
            } else null
            // Include previously recorded boundary messages even after a time-zone change.
            val recordedIds = reviewedRows.orEmpty().filter { it.smsId > 0 }.groupBy { it.smsId }
            val boundary = recordedIds.values.flatten().filter {
                it.timestamp in (sinceTimestamp - 26 * 3600000L)..((untilTimestamp ?: sinceTimestamp) + 26 * 3600000L)
            }
            val start = minOf(sinceTimestamp, boundary.minOfOrNull { it.timestamp } ?: sinceTimestamp)
            val end = untilTimestamp?.let { maxOf(it, (boundary.maxOfOrNull { row -> row.timestamp } ?: 0L) + 1) }
            val messages = SmsReader.readCandidateSmsMessages(context, start, untilTimestamp = end)
                .filter { message ->
                    resetMonth == null || (message.timestamp >= sinceTimestamp && message.timestamp < requireNotNull(untilTimestamp)) ||
                        recordedIds[message.smsId]?.any { it.timestamp == message.timestamp && it.rawBody.trim() == message.body.trim() && it.sender == message.sender } == true
                }
                .sortedBy { it.timestamp }
            val rules = merchantRuleDao?.getAllRulesSync()
            val instruments = instrumentRuleDao?.getAllInstrumentsSync()

            suspend fun importMessages(): Int {
                var added = 0
                for ((index, message) in messages.withIndex()) {
                    onProgress?.invoke(index + 1, messages.size)
                    val result = com.example.service.ExpenseProcessingHelper.processRawSms(
                        context = context,
                        rawText = message.body,
                        sender = message.sender,
                        timestamp = message.timestamp,
                        smsId = message.smsId,
                        isBatchSync = true,
                        preloadedRules = rules,
                        preloadedInstrumentRules = instruments
                    )
                    if (result != null) added++
                }
                return added
            }

            val app = context.applicationContext as com.example.SpendTrackerApplication
            val result = if (resetMonth != null) {
                val rebuild = com.example.service.SmsRebuildWrites(resetMonth)
                withContext(rebuild) { importMessages() }
                try {
                    app.database.withTransaction {
                        val latest = previewMonthRemoval(resetMonth)
                        if (latest.rows != reviewedRows) throw MonthChanged(latest)
                        val oldRows = latest.rows
                        for (refund in oldRows) {
                            if (refund.isExcluded && refund.isRefundOrReversal && refund.refundPurchaseId == null &&
                                getLegacyRefundPurchases(refund).any { it.monthKey != resetMonth }) {
                                throw RefundPurchaseRequired(refund)
                            }
                            val purchase = refund.refundPurchaseId?.let { expenseDao.getExpenseByPortableId(it) }
                            if (purchase != null && purchase.monthKey != resetMonth) {
                                expenseDao.applyRefund(purchase.id, -(refund.sourceAmount ?: refund.amount))
                            }
                        }
                        expenseDao.saveLedgerDeletions(listOf(LedgerDeletion.reset(resetMonth, System.currentTimeMillis())))
                        val removed = expenseDao.wipeMonth(resetMonth)
                        val added = rebuild.writes.count { it() != null }
                        val parents = oldRows.associateBy { it.portableId }
                        val replacements = expenseDao.getExpensesForMonthSync(resetMonth).filter { it.smsId > 0 }
                        for (keys in parents.keys.chunked(500)) {
                            val surviving = expenseDao.linkedRefundsFor(keys)
                            if (surviving.isEmpty()) continue
                            expenseDao.detachRefunds(keys)
                            for (credit in surviving) {
                                val old = parents[credit.refundPurchaseId] ?: continue
                                fun matches(row: ExpenseEntity) = !row.isRefundOrReversal &&
                                    row.sender == old.sender && row.rawBody.trim() == old.rawBody.trim() &&
                                    (row.sourceAmount ?: row.amount) == (old.sourceAmount ?: old.amount) &&
                                    ExchangeRates.code(row.sourceCurrency ?: row.currency) ==
                                        ExchangeRates.code(old.sourceCurrency ?: old.currency) &&
                                    kotlin.math.abs(row.timestamp.toDouble() - old.timestamp) <= 60_000
                                val replacement = replacements.singleOrNull { it.smsId == old.smsId && matches(it) }
                                    ?: replacements.singleOrNull(::matches)?.takeIf { candidate ->
                                        parents.values.count { it.sender == candidate.sender &&
                                            it.rawBody.trim() == candidate.rawBody.trim() &&
                                            kotlin.math.abs(it.timestamp.toDouble() - candidate.timestamp) <= 60_000 } == 1
                                    } ?: continue
                                val latest = expenseDao.getExpenseById(replacement.id) ?: continue
                                if ((latest.sourceAmount ?: latest.amount) - (latest.sourceRefundedAmount ?: latest.refundedAmount) + 0.000001 <
                                    (credit.sourceAmount ?: credit.amount)) continue
                                expenseDao.linkRestoredRefund(credit.id, replacement.portableId)
                                expenseDao.applyRefund(replacement.id, credit.sourceAmount ?: credit.amount)
                            }
                        }
                        if (added == 0 && removed > 0 && !allowEmpty) throw EmptyRescan()
                        InboxScanResult(messages.size, added, removed)
                    }
                } catch (_: EmptyRescan) {
                    return@withContext InboxScanResult(messages.size, 0, confirmEmpty = true)
                }
            } else {
                val added = importMessages()
                preferences.lastSyncTimestamp = scanStartedAt
                InboxScanResult(messages.size, added)
            }
            preferences.markInboxScanCompleted()
            if (result.added > 0) app.refreshDisplayAmounts()
            if ((result.added > 0 || resetMonth != null) && preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }
            result
        } finally {
            syncMutex.unlock()
        }
    }
}
