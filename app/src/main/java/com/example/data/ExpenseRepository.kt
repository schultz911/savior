package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.example.service.LiveExpenditureNotificationService
import com.example.sms.SmsReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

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

    suspend fun insertMerchantRule(rule: MerchantRuleEntity): Long = withContext(Dispatchers.IO) {
        merchantRuleDao?.insertRule(rule) ?: -1L
    }

    suspend fun deleteMerchantRule(id: Long) = withContext(Dispatchers.IO) {
        merchantRuleDao?.deleteRule(id)
    }

    suspend fun getAllMerchantRulesSync(): List<MerchantRuleEntity> = withContext(Dispatchers.IO) {
        merchantRuleDao?.getAllRulesSync() ?: emptyList()
    }

    suspend fun getAllInstrumentRulesSync(): List<InstrumentRuleEntity> = withContext(Dispatchers.IO) {
        instrumentRuleDao?.getAllInstrumentsSync() ?: emptyList()
    }

    /**
     * Saves a user-defined instrument rule.
     * If two instruments have the same last 4 digits, they are automatically clubbed
     * into a single instrument by appending the markers and consolidating details.
     */
    suspend fun saveAndClubInstrumentRule(rule: InstrumentRuleEntity): InstrumentRuleEntity = withContext(Dispatchers.IO) {
        val dao = instrumentRuleDao ?: return@withContext rule
        val cleanLast4 = rule.last4.trim().uppercase(java.util.Locale.US)

        suspend fun persist(): InstrumentRuleEntity {
            if (cleanLast4.isNotBlank()) {
                val existingMatches = dao.getInstrumentsByLast4(cleanLast4)
                    .filter { it.id != rule.id }

                if (existingMatches.isNotEmpty()) {
                    val mergedMarkers = (existingMatches.flatMap { it.getMarkerList() } + rule.getMarkerList()).distinct()
                    val mergedBank = if (rule.bankName.isNotBlank()) rule.bankName.trim() else existingMatches.map { it.bankName.trim() }.firstOrNull { it.isNotBlank() } ?: ""
                    val mergedCard = if (rule.cardOrAccountName.isNotBlank()) rule.cardOrAccountName.trim() else existingMatches.map { it.cardOrAccountName.trim() }.firstOrNull { it.isNotBlank() } ?: ""

                    val primaryId = if (rule.id != 0L) rule.id else existingMatches.first().id
                    val consolidated = InstrumentRuleEntity(
                        id = primaryId,
                        bankName = mergedBank,
                        cardOrAccountName = mergedCard,
                        last4 = cleanLast4,
                        markers = InstrumentRuleEntity.markersToString(mergedMarkers),
                        createdAt = rule.createdAt
                    )

                    // Delete any other redundant records with same last 4
                    for (match in existingMatches) {
                        if (match.id != primaryId) {
                            dao.deleteInstrumentById(match.id)
                        }
                    }

                    dao.updateInstrument(consolidated)
                    return consolidated
                }
            }

            val cleanRule = rule.copy(
                bankName = rule.bankName.trim(),
                cardOrAccountName = rule.cardOrAccountName.trim(),
                last4 = cleanLast4,
                markers = InstrumentRuleEntity.markersToString(rule.getMarkerList())
            )
            return if (cleanRule.id == 0L) {
                val newId = dao.insertInstrument(cleanRule)
                cleanRule.copy(id = newId)
            } else {
                dao.updateInstrument(cleanRule)
                cleanRule
            }
        }

        val app = context.applicationContext as? com.example.SpendTrackerApplication
        if (app != null) app.database.withTransaction { persist() } else persist()
    }

    suspend fun deleteInstrumentRule(id: Long) = withContext(Dispatchers.IO) {
        instrumentRuleDao?.deleteInstrumentById(id)
    }

    suspend fun assignCategory(
        expenseId: Long,
        category: String,
        alias: String? = null,
        saveAsRule: Boolean = true
    ): String? = withContext(Dispatchers.IO) {
        val target = expenseDao.getExpenseById(expenseId)
        val newType = when {
            category.equals("Self", ignoreCase = true) -> ExpenseType.SELF
            category.equals("Credit Card Bill", ignoreCase = true) -> ExpenseType.CREDIT_CARD
            category.equals("Transfers", ignoreCase = true) -> ExpenseType.P2P
            else -> ExpenseType.MERCHANT
        }
        val merchant = target?.merchantOrRecipient?.trim().orEmpty()
        val effectiveAlias = if (!alias.isNullOrBlank()) alias.trim() else ""
        val isGenericMerchant = merchant.isBlank() ||
            merchant.equals("Unknown", ignoreCase = true) ||
            merchant.equals("Unknown Merchant", ignoreCase = true)

        expenseDao.restoreVaultRows {
            expenseDao.updateCategoryAndType(expenseId, category, newType)
            if (effectiveAlias.isNotBlank() && !effectiveAlias.equals(merchant, ignoreCase = true)) {
                expenseDao.updateMerchantName(expenseId, effectiveAlias)
            }
            if (saveAsRule && !isGenericMerchant) {
                merchantRuleDao?.insertRule(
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
        val matchedMerchant = if (saveAsRule && !isGenericMerchant) {
            preferences.saveMerchantCategory(merchant, category)
            merchant
        } else if (!isGenericMerchant) {
            merchant
        } else {
            null
        }

        val updatedExpense = expenseDao.getExpenseById(expenseId)
        if (updatedExpense != null) {
            com.example.service.ExpenseProcessingHelper.checkCategoryLimitAlert(context, updatedExpense)
        }
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
        matchedMerchant
    }

    suspend fun addManualExpense(
        amount: Double,
        merchant: String,
        category: String,
        type: ExpenseType,
        accountInfo: String,
        timestamp: Long = System.currentTimeMillis(),
        currency: String = preferences.currency
    ): ExpenseEntity = withContext(Dispatchers.IO) {
        val effectiveCategory = if (category.isNotBlank() && !category.equals("Uncategorized", ignoreCase = true)) {
            category
        } else {
            preferences.getMerchantCategory(merchant) ?: "General Spend"
        }
        if (merchant.isNotBlank() && effectiveCategory.isNotBlank()) {
            preferences.saveMerchantCategory(merchant, effectiveCategory)
        }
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
        val id = expenseDao.insertExpense(entity)
        val inserted = entity.copy(id = id)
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
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    internal suspend fun previewMerchantRename(id: Long): Pair<String, Set<Long>>? = withContext(Dispatchers.IO) {
        val row = expenseDao.getExpenseById(id) ?: return@withContext null
        val pattern = MerchantRenameRule.pattern(row) ?: return@withContext null
        pattern to expenseDao.getAllExpensesSync().filter { it.id == id || MerchantRenameRule.matches(pattern, it) }
            .mapTo(linkedSetOf()) { it.id }
    }

    internal suspend fun applyMerchantRename(id: Long, alias: String, category: String, preview: Pair<String, Set<Long>>): Boolean =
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
                rules.insertRule(MerchantRuleEntity(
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

    suspend fun setRefundedAmount(id: Long, refundAmount: Double) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as com.example.SpendTrackerApplication
        app.database.withTransaction {
            val purchase = expenseDao.getExpenseById(id) ?: return@withTransaction
            val linkedSource = expenseDao.getLinkedRefunds(purchase.portableId).sumOf { it.sourceAmount ?: it.amount }
            val original = purchase.sourceAmount ?: purchase.amount
            val requestedSource = if (purchase.amount > 0) refundAmount * original / purchase.amount else 0.0
            val combined = maxOf(linkedSource, requestedSource).coerceAtMost(original)
            val display = if (original > 0) combined * purchase.amount / original else 0.0
            expenseDao.setRefundedAmount(id, display, combined.takeIf { purchase.sourceAmount != null })
        }
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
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

    suspend fun updateIsExcluded(id: Long, isExcluded: Boolean) = withContext(Dispatchers.IO) {
        expenseDao.updateIsExcluded(id, isExcluded)
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    suspend fun updateIsRecurringForMerchant(merchant: String, isRecurring: Boolean) = withContext(Dispatchers.IO) {
        expenseDao.updateIsRecurringForMerchant(merchant, isRecurring)
    }

    suspend fun getExpensesByIds(ids: List<Long>): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) emptyList()
        else ids.chunked(500).flatMap { expenseDao.getExpensesByIds(it) }.sortedByDescending { it.timestamp }
    }

    suspend fun getLegacyRefundPurchases(refund: ExpenseEntity): List<ExpenseEntity> = withContext(Dispatchers.IO) {
        val refundCurrency = ExchangeRates.code(refund.sourceCurrency ?: refund.currency)
        val refundAmount = refund.sourceAmount ?: refund.amount
        expenseDao.getExpensesSinceSync(refund.timestamp - 30L * 24 * 60 * 60 * 1000).filter {
            !it.isRefundOrReversal && it.timestamp <= refund.timestamp + 3_600_000L &&
                ExchangeRates.code(it.sourceCurrency ?: it.currency) == refundCurrency &&
                (it.sourceRefundedAmount ?: it.refundedAmount) + 0.000001 >= refundAmount
        }
    }

    suspend fun deleteExpenses(ids: List<Long>, legacyPurchase: ExpenseEntity? = null): List<ExpenseEntity> =
        withContext(Dispatchers.IO) {
            val deleted = expenseDao.deleteLedgerRows {
                val expenses = getExpensesByIds(ids)
                val deletingIds = expenses.mapTo(mutableSetOf()) { it.id }
                val undoRows = expenses.map { expense ->
                    if (!expense.isRefundOrReversal || (!expense.isExcluded && expense.refundPurchaseId == null)) return@map expense
                    val purchaseId = expense.refundPurchaseId ?: run {
                        val selected = checkNotNull(legacyPurchase?.takeIf { expenses.size == 1 }) {
                            "Choose the purchase from the refund’s transaction details before deleting it."
                        }
                        check(getLegacyRefundPurchases(expense).any { it.id == selected.id }) {
                            "The selected purchase no longer has this refund adjustment."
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
                undoRows
            }
            if (preferences.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }
            deleted
        }

    suspend fun insertExpenses(expenses: List<ExpenseEntity>) = withContext(Dispatchers.IO) {
        if (expenses.isEmpty()) return@withContext
        expenseDao.restoreVaultRows {
            val inserted = expenseDao.insertExpenses(expenses)
            val now = System.currentTimeMillis()
            expenseDao.saveLedgerDeletions(expenses.zip(inserted).filter { it.second > 0 }
                .map { LedgerDeletion.forRow(it.first, false, now) })
            val restoredIds = expenses.zip(inserted).filter { it.second > 0 }.mapTo(mutableSetOf()) { it.first.portableId }
            for ((expense, id) in expenses.zip(inserted)) {
                val purchaseId = expense.refundPurchaseId ?: continue
                if (id > 0 && purchaseId !in restoredIds) {
                    val purchase = expenseDao.getExpenseByPortableId(purchaseId)
                    if (purchase != null) expenseDao.applyRefund(purchase.id, expense.sourceAmount ?: expense.amount)
                }
            }
            inserted
        }
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    suspend fun resolveUnknownTransfer(
        expenseId: Long,
        isSelf: Boolean,
        displayName: String,
        matchPattern: String,
        saveRule: Boolean
    ) = withContext(Dispatchers.IO) {
        val targetType = if (isSelf) ExpenseType.SELF else ExpenseType.P2P
        val targetCategory = if (isSelf) "Self" else "Transfers"
        val cleanName = displayName.trim().ifBlank { if (isSelf) "Self Transfer" else "Transfer Recipient" }
        val cleanPattern = matchPattern.trim()

        expenseDao.updateCategoryAndType(expenseId, targetCategory, targetType)
        expenseDao.updateMerchantName(expenseId, cleanName)

        if (saveRule && cleanPattern.length >= 4) {
            merchantRuleDao?.insertRule(
                MerchantRuleEntity(
                    merchantPattern = cleanPattern,
                    assignedCategory = targetCategory,
                    normalizedAlias = cleanName,
                    isRegex = false,
                    createdAt = System.currentTimeMillis()
                )
            )
            // Retroactively update only matching P2P/transfer expenses (never overwrite merchant/card spends)
            val all = expenseDao.getAllExpensesSync()
            for (exp in all) {
                if (exp.id == expenseId || exp.isRefundOrReversal) continue
                val isTransfer = exp.type == ExpenseType.P2P || exp.category.equals("Transfers", ignoreCase = true)
                if (!isTransfer) continue
                if (exp.rawBody.contains(cleanPattern, ignoreCase = true) ||
                    exp.merchantOrRecipient.contains(cleanPattern, ignoreCase = true)
                ) {
                    expenseDao.updateCategoryAndType(exp.id, targetCategory, targetType)
                    expenseDao.updateMerchantName(exp.id, cleanName)
                }
            }
        }

        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    suspend fun reconcileRecurringBill(
        billMerchant: String,
        billCategory: String,
        expense: ExpenseEntity,
        saveAliasRule: Boolean
    ) = withContext(Dispatchers.IO) {
        val cleanBillMerchant = billMerchant.trim()
        if (cleanBillMerchant.isBlank()) return@withContext

        expenseDao.updateIsRecurring(expense.id, true)
        if (!expense.merchantOrRecipient.equals(cleanBillMerchant, ignoreCase = true)) {
            expenseDao.updateMerchantName(expense.id, cleanBillMerchant)
            if (saveAliasRule) {
                val pattern = expense.originalMerchant.ifBlank { expense.merchantOrRecipient }.trim()
                if (pattern.isNotBlank() && !pattern.equals(cleanBillMerchant, ignoreCase = true)) {
                    merchantRuleDao?.insertRule(
                        MerchantRuleEntity(
                            merchantPattern = pattern,
                            assignedCategory = billCategory.ifBlank { expense.category },
                            normalizedAlias = cleanBillMerchant,
                            isRegex = false,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

    fun getExpensesForMonth(monthKey: String): Flow<List<ExpenseEntity>> =
        expenseDao.getExpensesForMonth(monthKey)

    suspend fun deleteExpense(id: Long) = deleteExpenses(listOf(id))

    suspend fun deleteExpensesForMonth(monthKey: String): Int = withContext(Dispatchers.IO) {
        deleteExpenses(expenseDao.getExpensesForMonthSync(monthKey).map { it.id }).size
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        syncMutex.lock()
        try {
            expenseDao.deleteLedgerRows {
                val rows = expenseDao.getAllExpensesSync()
                val now = System.currentTimeMillis()
                expenseDao.saveLedgerDeletions(rows.map { LedgerDeletion.forRow(it, true, now) })
                expenseDao.clearAll()
                emptyList()
            }
            preferences.lastSyncTimestamp = System.currentTimeMillis() + 60_000L
        } finally {
            syncMutex.unlock()
        }
        if (preferences.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }
    }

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
        onProgress: ((current: Int, total: Int) -> Unit)? = null
    ): InboxScanResult = checkNotNull(scanInbox(resetMonth = monthKey, allowEmpty = allowEmpty, onProgress = onProgress))

    data class InboxScanResult(val checked: Int, val added: Int, val removed: Int = 0, val confirmEmpty: Boolean = false)

    private class EmptyRescan : RuntimeException()

    private suspend fun scanInbox(
        resetMonth: String? = null,
        allowEmpty: Boolean = false,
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
            val messages = SmsReader.readCandidateSmsMessages(context, sinceTimestamp, untilTimestamp = untilTimestamp)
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
                        val oldRows = expenseDao.getExpensesForMonthSync(resetMonth)
                        for (refund in oldRows) {
                            val purchase = refund.refundPurchaseId?.let { expenseDao.getExpenseByPortableId(it) }
                            if (purchase != null && purchase.monthKey != resetMonth) {
                                expenseDao.applyRefund(purchase.id, -(refund.sourceAmount ?: refund.amount))
                            }
                        }
                        expenseDao.saveLedgerDeletions(listOf(LedgerDeletion.reset(resetMonth, System.currentTimeMillis())))
                        val removed = expenseDao.wipeMonth(resetMonth)
                        val added = rebuild.writes.count { it() != null }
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
