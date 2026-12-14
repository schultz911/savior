package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@androidx.compose.runtime.Immutable
@Entity(
    tableName = "expenses",
    indices = [
        Index(value = ["portableId"], unique = true), Index(value = ["monthKey", "timestamp"]),
        Index(value = ["isRecurring", "timestamp"]),
        Index(value = ["timestamp"]),
        Index(value = ["smsId"]),
        Index(value = ["refundPurchaseId"]),
        Index(value = ["sender", "timestamp", "amount", "smsId"], unique = true)
    ]
)
@TypeConverters(ExpenseTypeConverter::class)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val smsId: Long = 0L,
    val amount: Double,
    val currency: String = "₹",
    val type: ExpenseType = ExpenseType.MERCHANT,
    val merchantOrRecipient: String = "Unknown",
    val accountInfo: String = "",
    val category: String = "General",
    val rawBody: String = "",
    val sender: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val monthKey: String = formatMonthKey(timestamp),
    @ColumnInfo(name = "isRecurring", defaultValue = "0")
    val isRecurring: Boolean = false,
    @ColumnInfo(name = "refundedAmount", defaultValue = "0.0")
    val refundedAmount: Double = 0.0,
    @ColumnInfo(name = "isReversal", defaultValue = "0")
    val isReversal: Boolean = false,
    @ColumnInfo(name = "isExcluded", defaultValue = "0")
    val isExcluded: Boolean = false,
    @ColumnInfo(name = "originalMerchant", defaultValue = "")
    val originalMerchant: String = "",
    val sourceAmount: Double? = null,
    val sourceCurrency: String? = null,
    val sourceRefundedAmount: Double? = null,
    @ColumnInfo(defaultValue = "1")
    val isUserEdited: Boolean = false,
    @ColumnInfo(defaultValue = "''")
    val portableId: String = java.util.UUID.randomUUID().toString(),
    val refundPurchaseId: String? = null,
    val reconciledBillId: String? = null
) {
    val isConversionPending: Boolean
        get() = amount == 0.0 && (sourceAmount ?: 0.0) > 0.0

    fun hasDisplayAmount(displayCurrency: String): Boolean =
        !isConversionPending && ExchangeRates.code(currency) == ExchangeRates.code(displayCurrency)

    val netAmount: Double
        get() = (amount - refundedAmount).coerceAtLeast(0.0)

    val isFullyRefunded: Boolean
        get() = refundedAmount >= amount && amount > 0.0

    val isPartiallyRefunded: Boolean
        get() = refundedAmount > 0.0 && refundedAmount < amount

    val canEditSpendExclusion: Boolean
        get() = refundPurchaseId == null && (isExcluded || (!isSelfTransfer && !isCreditCardBill))

    val isRefundOrReversal: Boolean
        get() = isReversal || isRefundCategory(category)

    val effectiveSpendAmount: Double
        get() = when {
            refundPurchaseId != null -> 0.0
            isRefundOrReversal -> -amount
            else -> netAmount
        }

    val isSelfTransfer: Boolean
        get() = type == ExpenseType.SELF || isSelfCategory(category)

    val isCreditCardBill: Boolean
        get() = type == ExpenseType.CREDIT_CARD || isCreditCardBillCategory(category)

    /** True when this transaction counts toward net monthly spending (not excluded, refund, self, or credit card bill). */
    val isCountableSpend: Boolean
        get() = !isExcluded && refundPurchaseId == null && !isRefundOrReversal && !isSelfTransfer && !isCreditCardBill

    val supportsRecurring: Boolean
        get() = isCountableSpend && !category.contains("Credit Card", ignoreCase = true) &&
            !merchantOrRecipient.contains("Credit Card", ignoreCase = true)

    fun canStartRecurring(displayCurrency: String) =
        supportsRecurring && hasPositiveNetSpend && hasDisplayAmount(displayCurrency)

    val hasPositiveNetSpend: Boolean
        get() = com.example.util.Formatters.currencyDifference(amount, refundedAmount) > 0.0

    fun canReconcile(displayCurrency: String) =
        !isRecurring && canStartRecurring(displayCurrency)

    companion object {
        fun canAutoTag(name: String): Boolean = name.trim().let {
            it.isNotEmpty() && !it.equals("Unknown", true) && !it.equals("Unknown Merchant", true) &&
                !it.equals("Merchant / Payee", true) && !it.equals("Transfer Recipient", true) &&
                !it.equals("Refund / Reversal", true)
        }


        internal fun categoryDisplayName(category: String): String {
            val name = category.trim()
            return com.example.ai.OpenRouterCategorizer.KNOWN_CATEGORIES.firstOrNull {
                it.equals(name, ignoreCase = true)
            } ?: name
        }

        fun isRefundCategory(category: String) =
            category.trim().equals("Refund", true) || category.trim().equals("Reimbursement", true)

        private fun isSelfCategory(category: String) = category.trim().equals("Self", ignoreCase = true)
        private fun isCreditCardBillCategory(category: String) = category.trim().equals("Credit Card Bill", ignoreCase = true)

        internal fun isSpendCategory(category: String): Boolean =
            !isSelfCategory(category) && !isCreditCardBillCategory(category)

        private val monthDisplayCache = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun formatMonthKey(epochMillis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            return sdf.format(Date(epochMillis))
        }

        fun shortMonthName(month: Int, locale: Locale = Locale.getDefault()): String =
            java.text.DateFormatSymbols.getInstance(locale).shortMonths[month - 1]

        fun fullMonthName(month: Int, locale: Locale = Locale.getDefault()): String =
            java.text.DateFormatSymbols.getInstance(locale).months[month - 1]

        fun formatMonthDisplay(monthKey: String): String {
            return monthDisplayCache.computeIfAbsent("${Locale.getDefault()}:$monthKey") {
                val key = monthKey
                try {
                    val parser = SimpleDateFormat("yyyy-MM", Locale.US)
                    val formatter = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
                    val date = parser.parse(key)
                    if (date != null) formatter.format(date) else key
                } catch (e: Exception) {
                    key
                }
            }
        }
    }
}

class ExpenseTypeConverter {
    @TypeConverter
    fun fromExpenseType(type: ExpenseType): String = type.name

    @TypeConverter
    fun toExpenseType(name: String): ExpenseType = ExpenseType.fromString(name)
}

// Storage keeps the full linked adjustment for restore and undo. Until a credit is due,
// remove only that credit from the displayed purchase, using the purchase's exchange rate.
internal fun withDueRefunds(
    rows: List<ExpenseEntity>, now: Long, future: List<ExpenseEntity> = rows
): List<ExpenseEntity> {
    val pending = mutableMapOf<String, Double>()
    for (credit in future) {
        val parent = credit.refundPurchaseId ?: continue
        if (credit.timestamp > now) pending[parent] = (pending[parent] ?: 0.0) + (credit.sourceAmount ?: credit.amount)
    }
    if (pending.isEmpty()) return rows
    return rows.map { row ->
        val later = pending[row.portableId] ?: return@map row
        val due = ((row.sourceRefundedAmount ?: row.refundedAmount) - later).coerceAtLeast(0.0)
        val original = row.sourceAmount ?: row.amount
        row.copy(
            refundedAmount = if (original > 0 && original != row.amount) due * row.amount / original else due,
            sourceRefundedAmount = due.takeIf { row.sourceAmount != null }
        )
    }
}
