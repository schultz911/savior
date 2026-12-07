package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @androidx.room.Transaction
    suspend fun restoreVaultRows(writeRows: suspend () -> List<Long>): List<Long> = writeRows()

    @androidx.room.Transaction
    suspend fun deleteLedgerRows(writeRows: suspend () -> List<ExpenseEntity>): List<ExpenseEntity> = writeRows()

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC")
    suspend fun getAllExpensesSync(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE monthKey = :monthKey ORDER BY timestamp DESC")
    fun getExpensesForMonth(monthKey: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE monthKey = :monthKey ORDER BY timestamp DESC")
    suspend fun getExpensesForMonthSync(monthKey: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE currency != :displayCurrency OR (amount = 0 AND sourceAmount > 0) OR (sourceCurrency IS NULL AND smsId > 0)")
    suspend fun getExpensesNeedingConversion(displayCurrency: String): List<ExpenseEntity>

    @Query("""
        UPDATE expenses SET currency = :newCurrency, amount = :newAmount, refundedAmount = :newRefund,
            sourceAmount = :sourceAmount, sourceCurrency = :sourceCurrency, sourceRefundedAmount = :sourceRefund
        WHERE id = :id AND currency = :previousCurrency AND amount = :previousAmount AND refundedAmount = :previousRefund
    """)
    suspend fun updateConversion(
        id: Long, previousCurrency: String, previousAmount: Double, previousRefund: Double,
        newCurrency: String, newAmount: Double, newRefund: Double,
        sourceAmount: Double, sourceCurrency: String, sourceRefund: Double
    )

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

    @Query("UPDATE expenses SET isUserEdited = 1, category = :newCategory, type = :newType WHERE id = :id")
    suspend fun updateCategoryAndType(id: Long, newCategory: String, newType: ExpenseType)

    @Query("UPDATE expenses SET isUserEdited = 1, category = :newCategory, type = :newType WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchant))")
    suspend fun updateCategoryAndTypeForMerchant(merchant: String, newCategory: String, newType: ExpenseType)

    @Query("UPDATE expenses SET isUserEdited = 1, merchantOrRecipient = :newMerchant WHERE id = :id")
    suspend fun updateMerchantName(id: Long, newMerchant: String)

    @Query("UPDATE expenses SET isUserEdited = 1, merchantOrRecipient = :newMerchant WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:oldMerchant))")
    suspend fun updateMerchantNameForMatching(oldMerchant: String, newMerchant: String)

    @Query("""
        SELECT * FROM expenses 
        WHERE timestamp >= :minTimestamp 
        AND timestamp <= :maxTimestamp 
        AND isReversal = 0 AND isExcluded = 0 AND COALESCE(sourceAmount, amount) - COALESCE(sourceRefundedAmount, refundedAmount) >= :amount
        AND LOWER(category) NOT IN ('refund', 'reimbursement', 'self', 'credit card bill')
        AND type != 'SELF'
        AND type != 'CREDIT_CARD'
        AND (:currencies IS NULL OR INSTR(:currencies, '|' || UPPER(COALESCE(sourceCurrency, currency)) || '|') > 0)
        AND (LENGTH(:merchantKeyword) >= 2 AND (
            LOWER(merchantOrRecipient) LIKE '%' || LOWER(:merchantKeyword) || '%'
            OR LOWER(:merchantKeyword) LIKE '%' || LOWER(merchantOrRecipient) || '%'
        ))
        ORDER BY 
        CASE WHEN ABS(COALESCE(sourceAmount, amount) - :amount) < 0.01 THEN 0 ELSE 1 END,
        timestamp DESC 
    """)
    suspend fun getRefundCandidatesByMerchant(
        merchantKeyword: String,
        amount: Double,
        minTimestamp: Long,
        maxTimestamp: Long,
        currencies: String?
    ): List<ExpenseEntity>

    @Query("""
        SELECT * FROM expenses 
        WHERE timestamp >= :minTimestamp 
          AND timestamp <= :maxTimestamp 
          AND isReversal = 0 AND isExcluded = 0 AND COALESCE(sourceAmount, amount) - COALESCE(sourceRefundedAmount, refundedAmount) >= :amount
          AND LOWER(category) NOT IN ('refund', 'reimbursement', 'self', 'credit card bill')
          AND type != 'SELF'
          AND type != 'CREDIT_CARD'
        AND (:currencies IS NULL OR INSTR(:currencies, '|' || UPPER(COALESCE(sourceCurrency, currency)) || '|') > 0)
          AND ABS(COALESCE(sourceAmount, amount) - :amount) < 0.01
        ORDER BY timestamp DESC 
    """)
    suspend fun getRefundCandidatesByAmount(
        amount: Double,
        minTimestamp: Long,
        maxTimestamp: Long,
        currencies: String?
    ): List<ExpenseEntity>

    suspend fun findMatchingDebitByMerchant(
        merchantKeyword: String, amount: Double, minTimestamp: Long, maxTimestamp: Long,
        currencies: String? = null
    ): ExpenseEntity? {
        val candidates = getRefundCandidatesByMerchant(merchantKeyword, amount, minTimestamp, maxTimestamp, currencies)
        val first = candidates.firstOrNull() ?: return null
        val second = candidates.getOrNull(1) ?: return first
        val firstExact = kotlin.math.abs((first.sourceAmount ?: first.amount) - amount) < 0.01
        val secondExact = kotlin.math.abs((second.sourceAmount ?: second.amount) - amount) < 0.01
        return first.takeIf { firstExact && !secondExact }
    }

    suspend fun findMatchingDebitByAmount(
        amount: Double, minTimestamp: Long, maxTimestamp: Long, currencies: String? = null
    ): ExpenseEntity? = getRefundCandidatesByAmount(amount, minTimestamp, maxTimestamp, currencies).singleOrNull()

    @Query("""
        SELECT COUNT(*) > 0 FROM expenses 
        WHERE isReversal = 1 
          AND ABS(COALESCE(sourceAmount, amount) - :amount) < 0.01
          AND (
            rawBody = :rawBody AND LENGTH(:rawBody) > 5
            AND timestamp BETWEEN :minTimestamp AND :maxTimestamp
            AND (sender = :sender OR LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchant)))
          )
    """)
    suspend fun existsRefundDuplicate(
        amount: Double,
        rawBody: String,
        sender: String,
        merchant: String,
        minTimestamp: Long,
        maxTimestamp: Long
    ): Boolean

    @Query("UPDATE expenses SET refundedAmount = MAX(0, MIN(amount, refundedAmount + CASE WHEN sourceAmount > 0 THEN :refundAmount * amount / sourceAmount ELSE :refundAmount END)), sourceRefundedAmount = CASE WHEN sourceAmount IS NULL THEN NULL ELSE MAX(0, MIN(sourceAmount, COALESCE(sourceRefundedAmount, 0) + :refundAmount)) END WHERE id = :id")
    suspend fun applyRefund(id: Long, refundAmount: Double)

    @Query("UPDATE expenses SET isUserEdited = 1, refundedAmount = :refundAmount, sourceRefundedAmount = CASE WHEN sourceAmount > 0 AND amount > 0 THEN :refundAmount * sourceAmount / amount ELSE sourceRefundedAmount END WHERE id = :id")
    suspend fun setRefundedAmount(id: Long, refundAmount: Double)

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

    @Query("SELECT MIN(smsId) FROM expenses WHERE smsId < 0")
    suspend fun getLowestRestoredSmsId(): Long?

    @Query("SELECT COUNT(*) > 0 FROM expenses WHERE smsId = :smsId AND smsId > 0 AND id != :excludeId")
    suspend fun existsBySmsId(smsId: Long, excludeId: Long = 0): Boolean

    @Query("SELECT COUNT(*) > 0 FROM expenses WHERE rawBody = :rawBody AND sender = :sender AND timestamp >= :minTimestamp AND timestamp <= :maxTimestamp AND (:smsId <= 0 OR smsId <= 0) AND id != :excludeId")
    suspend fun existsByRawBody(rawBody: String, sender: String, minTimestamp: Long, maxTimestamp: Long, smsId: Long = 0, excludeId: Long = 0): Boolean

    @Query("UPDATE expenses SET isUserEdited = 1, isRecurring = :isRecurring WHERE id = :id")
    suspend fun updateIsRecurring(id: Long, isRecurring: Boolean)

    @Query("UPDATE expenses SET isUserEdited = 1, isExcluded = :isExcluded WHERE id = :id")
    suspend fun updateIsExcluded(id: Long, isExcluded: Boolean)

    @Query("UPDATE expenses SET isUserEdited = 1, isRecurring = :isRecurring WHERE LOWER(TRIM(merchantOrRecipient)) = LOWER(TRIM(:merchant))")
    suspend fun updateIsRecurringForMerchant(merchant: String, isRecurring: Boolean)

    @Query("SELECT * FROM expenses WHERE isRecurring = 1 ORDER BY timestamp DESC")
    suspend fun getRecurringExpensesSync(): List<ExpenseEntity>

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses WHERE monthKey = :monthKey")
    suspend fun deleteExpensesForMonth(monthKey: String): Int

    @Query("SELECT * FROM expenses WHERE monthKey = :monthKey AND (smsId > 0 OR (rawBody != '' AND rawBody NOT LIKE 'Manual Entry:%')) AND isUserEdited = 0 AND isReversal = 0 AND COALESCE(sourceRefundedAmount, refundedAmount) = 0 AND LOWER(category) NOT IN ('refund', 'reimbursement')")
    suspend fun getUntouchedInboxExpensesForMonth(monthKey: String): List<ExpenseEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM expenses WHERE id = :id AND (smsId > 0 OR (rawBody != '' AND rawBody NOT LIKE 'Manual Entry:%')) AND isUserEdited = 0 AND isReversal = 0 AND COALESCE(sourceRefundedAmount, refundedAmount) = 0 AND LOWER(category) NOT IN ('refund', 'reimbursement'))")
    suspend fun isUntouchedInboxExpense(id: Long): Boolean

    @Query("DELETE FROM expenses")
    suspend fun clearAll()

    @Query("""
        SELECT CASE WHEN amount > refundedAmount THEN amount - refundedAmount ELSE 0.0 END FROM expenses
        WHERE timestamp >= :sinceTimestamp 
          AND isReversal = 0 
          AND isExcluded = 0 
          AND type != 'SELF' 
          AND type != 'CREDIT_CARD' 
          AND category NOT IN ('Self', 'Credit Card Bill')
        ORDER BY amount ASC
    """)
    suspend fun getRecentDebitAmounts(sinceTimestamp: Long): List<Double>
}
