package com.example.util

import java.text.NumberFormat
import java.util.Locale

object Formatters {
    private val twoDecimalFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    private val zeroDecimalFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 0
    }

    fun formatCurrency(amount: Double, currency: String, decimals: Int = 2): String {
        val formatted = if (decimals == 0) {
            synchronized(zeroDecimalFormatter) { zeroDecimalFormatter.format(amount) }
        } else {
            synchronized(twoDecimalFormatter) { twoDecimalFormatter.format(amount) }
        }
        return "$currency$formatted"
    }
}
