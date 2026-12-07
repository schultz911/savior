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
        Index(value = ["portableId"], unique = true), Index(value = ["monthKey"]),
        Index(value = ["timestamp"]),
        Index(value = ["smsId"]),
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
    val refundPurchaseId: String? = null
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

    val isRefundOrReversal: Boolean
        get() = isReversal || category.equals("Refund", ignoreCase = true) || category.equals("Reimbursement", ignoreCase = true)

    val effectiveSpendAmount: Double
        get() = when {
            refundPurchaseId != null -> 0.0
            isRefundOrReversal -> -amount
            else -> netAmount
        }

    val isSelfTransfer: Boolean
        get() = type == ExpenseType.SELF || category.equals("Self", ignoreCase = true)

    val isCreditCardBill: Boolean
        get() = type == ExpenseType.CREDIT_CARD || category.equals("Credit Card Bill", ignoreCase = true)

    /** True when this transaction counts toward net monthly spending (not excluded, refund, self, or credit card bill). */
    val isCountableSpend: Boolean
        get() = !isExcluded && refundPurchaseId == null && !isRefundOrReversal && !isSelfTransfer && !isCreditCardBill

    companion object {
        private val monthDisplayCache = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun formatMonthKey(epochMillis: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            return sdf.format(Date(epochMillis))
        }

        fun formatMonthDisplay(monthKey: String): String {
            return monthDisplayCache.computeIfAbsent(monthKey) { key ->
                try {
                    val parser = SimpleDateFormat("yyyy-MM", Locale.US)
                    val formatter = SimpleDateFormat("MMMM yyyy", Locale.US)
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
