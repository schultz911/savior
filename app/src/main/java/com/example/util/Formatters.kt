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

    fun formatDate(timestamp: Long, pattern: String): String {
        val sdf = dateFormatters.computeIfAbsent(pattern) { SimpleDateFormat(it, Locale.US) }
        return synchronized(sdf) {
            sdf.timeZone = java.util.TimeZone.getDefault()
            sdf.format(Date(timestamp))
        }
    }

    fun formatIsoDate(timestamp: Long): String = formatDate(timestamp, "yyyy-MM-dd")
}
