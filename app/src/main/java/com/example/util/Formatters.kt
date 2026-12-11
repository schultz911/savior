package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object Formatters {
    private val twoDecimalFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }

    private val zeroDecimalFormatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 0
    }

    private val dateFormatters = ConcurrentHashMap<String, SimpleDateFormat>()

    fun formatNumber(amount: Double, decimals: Int = 2): String =
        if (decimals == 0) {
            synchronized(zeroDecimalFormatter) { zeroDecimalFormatter.format(amount) }
        } else {
            synchronized(twoDecimalFormatter) { twoDecimalFormatter.format(amount) }
        }

    fun formatCurrency(amount: Double, currency: String, decimals: Int = 2): String =
        "$currency${formatNumber(amount, decimals)}"

    fun formatCompactCurrency(amount: Double, currency: String): String {
        val (divisor, suffix) = when {
            currency == "₹" && amount >= 1e7 -> 1e7 to "Cr"
            currency == "₹" && amount >= 1e5 -> 1e5 to "L"
            amount >= 1e9 -> 1e9 to "B"
            amount >= 1e6 -> 1e6 to "M"
            else -> 1e3 to "K"
        }
        val scaled = String.format(Locale.US, "%.2f", amount / divisor).trimEnd('0').trimEnd('.')
        return "$currency$scaled$suffix"
    }

    fun formatDate(timestamp: Long, pattern: String): String {
        val sdf = dateFormatters.computeIfAbsent(pattern) { SimpleDateFormat(it, Locale.US) }
        return synchronized(sdf) {
            sdf.timeZone = java.util.TimeZone.getDefault()
            sdf.format(Date(timestamp))
        }
    }

    fun formatIsoDate(timestamp: Long): String = formatDate(timestamp, "yyyy-MM-dd")
}
