package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val REFUND_CANDIDATES = """
    SELECT * FROM expenses
    WHERE timestamp BETWEEN :minTimestamp AND :maxTimestamp
      AND isReversal = 0 AND isExcluded = 0
      AND ROUND(COALESCE(sourceAmount, amount) - COALESCE(sourceRefundedAmount, refundedAmount), 2) >= ROUND(:amount, 2)
      AND LOWER(TRIM(category)) NOT IN ('refund', 'reimbursement', 'self', 'credit card bill')
      AND type != 'SELF' AND type != 'CREDIT_CARD'
"""

// Match Kotlin trim() at the edges only. SQLite's default TRIM removes just ASCII spaces.
private const val SMS_SPACE = "char(9,10,11,12,13,28,29,30,31,32,160,5760,8192,8193,8194,8195,8196,8197,8198,8199,8200,8201,8202,8232,8233,8239,8287,12288)"
private const val STORED_BODY = "TRIM(rawBody, $SMS_SPACE)"
private const val SAME_BODY = "$STORED_BODY = TRIM(:rawBody, $SMS_SPACE)"

// Negative IDs belong to restored rows. Only the exact original SMS can match one.
private const val SAME_SMS = """
    $SAME_BODY AND sender = :sender
      AND timestamp BETWEEN :timestamp - 60000 AND :timestamp + 60000
      AND ((smsId < 0 AND timestamp = :timestamp)
        OR (smsId >= 0 AND (:smsId = 0 OR smsId = 0)))
"""

@Dao
interface ExpenseDao {

    @Insert
    suspend fun stageRestore(settings: PendingRestore)

    @Query("SELECT * FROM pending_restore WHERE id = 1")
    suspend fun pendingRestore(): PendingRestore?

    @Query("DELETE FROM pending_restore")
    suspend fun clearPendingRestore()

    @androidx.room.Transaction
    suspend fun restoreVaultRows(writeRows: suspend () -> List<Long>): List<Long> = writeRows()

    @androidx.room.Transaction
    suspend fun deleteLedgerRows(writeRows: suspend () -> List<ExpenseEntity>): List<ExpenseEntity> = writeRows()

    @Query("SELECT * FROM vault_aliases")
    suspend fun getVaultAliases(): List<VaultAlias>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveVaultAliases(aliases: List<VaultAlias>)

    @Query("SELECT * FROM ledger_deletions")
    suspend fun getLedgerDeletions(): List<LedgerDeletion>

    @Query("SELECT * FROM ledger_deletions WHERE `key` = :portableId OR `key` = :resetKey OR (:fingerprint != '' AND smsFingerprint = :fingerprint)")
    suspend fun getRelevantDeletions(portableId: String, resetKey: String, fingerprint: String): List<LedgerDeletion>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLedgerDeletions(events: List<LedgerDeletion>)

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    suspend fun getAllExpensesSync(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE timestamp > :now AND refundPurchaseId IS NOT NULL")
    suspend fun futureLinkedRefunds(now: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE monthKey = :monthKey ORDER BY timestamp DESC")
    suspend fun getExpensesForMonthSync(monthKey: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE currency != :displayCurrency OR (amount = 0 AND sourceAmount > 0) OR (sourceCurrency IS NULL AND smsId > 0)")
    suspend fun getExpensesNeedingConversion(displayCurrency: String): List<ExpenseEntity>

    @Query("""
        UPDATE expenses SET smsId = CASE WHEN sender = 'Manual' AND smsId <= 0 AND EXISTS (
            SELECT 1 FROM expenses AS other WHERE other.id != :id AND other.sender = 'Manual'
              AND other.timestamp = expenses.timestamp AND other.smsId = expenses.smsId AND other.amount = :newAmount
        ) THEN (SELECT COALESCE(MIN(smsId), 0) - 1 FROM expenses WHERE smsId < 0) ELSE smsId END,
            currency = :newCurrency, amount = :newAmount, refundedAmount = :newRefund,
            sourceAmount = :sourceAmount, sourceCurrency = :sourceCurrency, sourceRefundedAmount = :sourceRefund
        WHERE id = :id AND currency = :previousCurrency AND amount = :previousAmount AND refundedAmount = :previousRefund
          AND sourceAmount IS :previousSourceAmount AND sourceCurrency IS :previousSourceCurrency
          AND sourceRefundedAmount IS :previousSourceRefund
    """)
    suspend fun updateConversion(
        id: Long, previousCurrency: String, previousAmount: Double, previousRefund: Double,
        previousSourceAmount: Double?, previousSourceCurrency: String?, previousSourceRefund: Double?,
        newCurrency: String, newAmount: Double, newRefund: Double,
        sourceAmount: Double, sourceCurrency: String, sourceRefund: Double
    ): Int

    @Query("SELECT MIN(timestamp) FROM expenses WHERE timestamp > :now")
    suspend fun nextTransactionTime(now: Long): Long?

    @Query("SELECT DISTINCT monthKey FROM expenses ORDER BY monthKey DESC")
    fun getAllMonthKeys(): Flow<List<String>>

    @Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun replaceExpense(expense: ExpenseEntity): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>): List<Long>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Long): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE id IN (:ids) ORDER BY timestamp DESC")
    suspend fun getExpensesByIds(ids: List<Long>): List<ExpenseEntity>

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    suspend fun deleteExpensesByIds(ids: List<Long>)

    @Query("UPDATE expenses SET isUserEdited = 1, isReversal = (isReversal OR LOWER(TRIM(category)) IN ('refund', 'reimbursement')), category = :newCategory, type = :newType WHERE id = :id")
    suspend fun updateCategoryAndType(id: Long, newCategory: String, newType: ExpenseType)

    @Query("UPDATE expenses SET isUserEdited = 1, isReversal = (isReversal OR LOWER(TRIM(category)) IN ('refund', 'reimbursement')), category = :newCategory, type = :newType WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchant))")
    suspend fun updateCategoryAndTypeForMerchant(merchant: String, newCategory: String, newType: ExpenseType)

    @Query("UPDATE expenses SET isUserEdited = 1, merchantOrRecipient = :newMerchant WHERE id = :id")
    suspend fun updateMerchantName(id: Long, newMerchant: String)

    @Query("SELECT * FROM expenses WHERE isUserEdited = 0 AND rawBody != '' AND LOWER(TRIM(merchantOrRecipient)) IN ('', 'unknown', 'merchant / payee', 'transfer recipient', 'report')")
    suspend fun getUnnamedSmsTransactions(): List<ExpenseEntity>

    @Query("UPDATE expenses SET merchantOrRecipient = :name WHERE id = :id AND portableId = :portableId AND merchantOrRecipient = :previous AND isUserEdited = 0")
    suspend fun repairSmsName(id: Long, portableId: String, previous: String, name: String)

    @Query("UPDATE expenses SET isUserEdited = 1, merchantOrRecipient = :newMerchant WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:oldMerchant))")
    suspend fun updateMerchantNameForMatching(oldMerchant: String, newMerchant: String)

    @Query("""
        $REFUND_CANDIDATES
        AND (LENGTH(:merchantKeyword) >= 2 AND (
            LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchantKeyword))
            OR LOWER(TRIM(originalMerchant)) = LOWER(TRIM(:merchantKeyword))
        ))
        ORDER BY 
        CASE WHEN ROUND(COALESCE(sourceAmount, amount), 2) = ROUND(:amount, 2) THEN 0 ELSE 1 END,
        timestamp DESC 
    """)
    suspend fun getRefundCandidatesByMerchant(
        merchantKeyword: String,
        amount: Double,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<ExpenseEntity>

    @Query("""
        $REFUND_CANDIDATES
          AND ROUND(COALESCE(sourceAmount, amount), 2) = ROUND(:amount, 2)
        ORDER BY timestamp DESC 
    """)
    suspend fun getRefundCandidatesByAmount(
        amount: Double,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<ExpenseEntity>

    @Query("""
        SELECT COUNT(*) > 0 FROM expenses 
        WHERE isReversal = 1 
          AND ROUND(COALESCE(sourceAmount, amount), 2) = ROUND(:amount, 2)
          AND LENGTH(:rawBody) > 5 AND $SAME_SMS
    """)
    suspend fun existsRefundDuplicate(
        amount: Double,
        rawBody: String,
        sender: String,
        timestamp: Long,
        smsId: Long = 0
    ): Boolean

    @Query("UPDATE expenses SET refundedAmount = MAX(0, MIN(amount, refundedAmount + CASE WHEN sourceAmount > 0 THEN :refundAmount * amount / sourceAmount ELSE :refundAmount END)), sourceRefundedAmount = CASE WHEN sourceAmount IS NULL THEN NULL ELSE MAX(0, MIN(sourceAmount, COALESCE(sourceRefundedAmount, 0) + :refundAmount)) END WHERE id = :id")
    suspend fun applyRefund(id: Long, refundAmount: Double)

    @Query("SELECT * FROM expenses WHERE refundPurchaseId IN (:purchaseIds)")
    suspend fun linkedRefundsFor(purchaseIds: List<String>): List<ExpenseEntity>

    @Query("UPDATE expenses SET refundPurchaseId = NULL, isExcluded = 0 WHERE refundPurchaseId IN (:purchaseIds)")
    suspend fun detachRefunds(purchaseIds: List<String>)

    @Query("SELECT * FROM expenses WHERE refundPurchaseId = :purchaseId")
    suspend fun getLinkedRefunds(purchaseId: String): List<ExpenseEntity>

    @Query("UPDATE expenses SET isExcluded = 1, refundPurchaseId = :purchaseId WHERE id = :refundId")
    suspend fun linkRestoredRefund(refundId: Long, purchaseId: String)

    @Query("UPDATE expenses SET isUserEdited = 1, isRecurring = 0, reconciledBillId = NULL WHERE id IN (:ids)")
    suspend fun stopRecurringBills(ids: List<Long>)

    @Query("UPDATE expenses SET isUserEdited = 1, refundedAmount = :refundAmount, sourceRefundedAmount = COALESCE(:sourceRefund, sourceRefundedAmount) WHERE id = :id")
    suspend fun setRefundedAmount(id: Long, refundAmount: Double, sourceRefund: Double? = null)

    @Query("SELECT * FROM expenses WHERE timestamp >= :sinceTimestamp ORDER BY timestamp DESC")
    suspend fun getExpensesSinceSync(sinceTimestamp: Long): List<ExpenseEntity>

    @Query("""
        SELECT * FROM expenses 
        WHERE timestamp >= :minTimestamp 
          AND timestamp <= :maxTimestamp 
          AND id != :excludeId 
          AND isReversal = 0 
          AND isExcluded = 0
          AND type != 'SELF'
        ORDER BY timestamp DESC
    """)
    suspend fun getExpensesInTimeWindowSync(minTimestamp: Long, maxTimestamp: Long, excludeId: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE portableId = :portableId")
    suspend fun getExpenseByPortableId(portableId: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE sender = 'Manual' AND timestamp = :timestamp AND smsId <= 0")
    suspend fun manualEntriesAt(timestamp: Long): List<ExpenseEntity>

    @Query("SELECT MIN(smsId) FROM expenses WHERE smsId < 0")
    suspend fun getLowestRestoredSmsId(): Long?

    @Query("SELECT COUNT(*) > 0 FROM expenses WHERE smsId = :smsId AND smsId > 0 AND id != :excludeId AND (:monthKey IS NULL OR monthKey = :monthKey)")
    suspend fun existsBySmsId(smsId: Long, excludeId: Long = 0, monthKey: String? = null): Boolean

    // Older rows may lack the body. Keep the same tolerance as broadcast-to-inbox matching.
    @Query("""SELECT EXISTS(SELECT 1 FROM expenses WHERE smsId = :smsId AND sender = :sender
        AND timestamp BETWEEN :timestamp - 60000 AND :timestamp + 60000
        AND ($STORED_BODY = :body OR $STORED_BODY = ''))""")
    suspend fun hasRecordedSms(smsId: Long, sender: String, timestamp: Long, body: String): Boolean

    // A broadcast can arrive before its inbox ID. Claim one provisional row once,
    // using the inbox date so later rescans and deletion records agree.
    @Query("""
        UPDATE expenses SET smsId = :smsId, timestamp = :timestamp, monthKey = :monthKey
        WHERE :smsId > 0 AND id = (
            SELECT id FROM expenses WHERE smsId = 0 AND sender = :sender AND $SAME_BODY
              AND timestamp BETWEEN :timestamp - 60000 AND :timestamp + 60000
            ORDER BY ABS(timestamp - :timestamp), id LIMIT 1
        ) AND NOT EXISTS (SELECT 1 FROM expenses WHERE smsId = :smsId AND sender = :sender
                          AND timestamp BETWEEN :timestamp - 60000 AND :timestamp + 60000 AND ($SAME_BODY OR $STORED_BODY = ''))
          AND NOT EXISTS (SELECT 1 FROM expenses WHERE smsId < 0 AND timestamp = :timestamp
                          AND sender = :sender AND $SAME_BODY)
    """)
    suspend fun claimInboxSms(rawBody: String, sender: String, timestamp: Long, smsId: Long,
        monthKey: String = ExpenseEntity.formatMonthKey(timestamp)): Int

    @Query("""
        SELECT monthKey FROM expenses WHERE $SAME_SMS
        ORDER BY timestamp DESC LIMIT 1
    """)
    suspend fun duplicateMonth(rawBody: String, sender: String, timestamp: Long, smsId: Long = 0): String?


    @Query("UPDATE expenses SET isUserEdited = 1, isRecurring = :isRecurring, reconciledBillId = CASE WHEN :isRecurring THEN reconciledBillId ELSE NULL END WHERE id = :id")
    suspend fun updateIsRecurring(id: Long, isRecurring: Boolean)

    @Query("""
        UPDATE expenses
        SET isRecurring = 1, isUserEdited = 1, reconciledBillId = :billId, merchantOrRecipient = :merchant
        WHERE id = :id AND isRecurring = 0
    """)
    suspend fun linkRecurringPayment(id: Long, billId: String, merchant: String): Int

    @Query("UPDATE expenses SET isUserEdited = 1, isExcluded = :isExcluded WHERE id = :id AND refundPurchaseId IS NULL")
    suspend fun updateIsExcluded(id: Long, isExcluded: Boolean)

    @Query("SELECT * FROM expenses WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchant))")
    suspend fun merchantTransactions(merchant: String): List<ExpenseEntity>

    @Query("UPDATE expenses SET accountInfo = :newName WHERE sender = 'Manual' AND TRIM(accountInfo) = :oldName COLLATE NOCASE")
    suspend fun renameManualInstrument(oldName: String, newName: String)

    @Query("SELECT * FROM expenses WHERE isRecurring = 1 ORDER BY timestamp DESC")
    suspend fun getRecurringExpensesSync(): List<ExpenseEntity>

    @Query("DELETE FROM expenses WHERE monthKey = :monthKey")
    suspend fun wipeMonth(monthKey: String): Int

    @Query("DELETE FROM expenses")
    suspend fun clearAll()
}
