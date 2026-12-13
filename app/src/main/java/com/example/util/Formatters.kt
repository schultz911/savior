package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object Formatters {
    private val numberFormats = ConcurrentHashMap<Pair<Locale, Int>, NumberFormat>()
    private val dateFormatters = ConcurrentHashMap<String, SimpleDateFormat>()

    internal fun currencyValue(amount: Double) =
        amount.toBigDecimal().setScale(2, java.math.RoundingMode.HALF_EVEN)

    fun formatNumber(amount: Double, decimals: Int = 2): String {
        val formatter = numberFormats.computeIfAbsent(Locale.getDefault() to decimals) { (locale, digits) ->
            NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = digits
                maximumFractionDigits = digits
            }
        }
        // Round from the decimal value, as filters and budget thresholds do.
        val value = if (decimals == 2 && amount.isFinite()) {
            currencyValue(amount)
        } else amount
        return synchronized(formatter) { formatter.format(value) }
    }

    fun changeMagnitude(percent: Double): String {
        val magnitude = kotlin.math.abs(percent)
        return if (magnitude > 0 && magnitude < 0.1) "<${formatNumber(0.1, 1)}"
        else formatNumber(magnitude, 1)
    }

    fun percentLabel(percent: Number): String =
        when {
            percent.toDouble() > 0 && percent.toDouble() < 1 -> "<1%"
            percent.toDouble() > 99 && percent.toDouble() < 100 -> ">99%"
            else -> "${percent.toInt()}%"
        }

    fun formatList(values: List<String>): String =
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            android.icu.text.ListFormatter.getInstance(Locale.getDefault()).format(values)
        } else values.joinToString(" · ")

    fun nearLimitLabel(amount: Double, limit: Double): String {
        val spent = currencyValue(amount)
        val target = currencyValue(limit)
        return if (spent < target && spent.movePointRight(2) > target * 99.toBigDecimal()) ">99%"
        else usageLabel(amount, limit)
    }

    fun usageLabel(amount: Double, target: Double): String {
        val spent = currencyValue(amount)
        val base = currencyValue(target)
        if (base.signum() <= 0) return "0%"
        val whole = spent.movePointRight(2).divideToIntegralValue(base)
        return when {
            whole.signum() == 0 && spent.signum() > 0 -> "<1%"
            spent > base && whole.compareTo(100.toBigDecimal()) == 0 -> ">100%"
            else -> NumberFormat.getIntegerInstance(Locale.getDefault()).format(whole) + "%"
        }
    }

    fun percentUsed(amount: Double, target: Double): Int {
        val base = currencyValue(target)
        if (base.signum() <= 0) return 0
        return currencyValue(amount)
            .movePointRight(2).divideToIntegralValue(base).toDouble().toInt()
    }

    fun currencyDifference(current: Double, previous: Double): Double =
        currencyValue(current)
            .subtract(currencyValue(previous))
            .toDouble()

    fun formatCurrency(amount: Double, currency: String, decimals: Int = 2): String =
        "$currency${formatNumber(amount, decimals)}"

    fun formatCompactCurrency(amount: Double, currency: String, precision: Int = 2): String {
        val (divisor, suffix) = when {
            currency == "₹" && amount >= 1e7 -> 1e7 to "Cr"
            currency == "₹" && amount >= 1e5 -> 1e5 to "L"
            amount >= 1e9 -> 1e9 to "B"
            amount >= 1e6 -> 1e6 to "M"
            else -> 1e3 to "K"
        }
        val formatted = String.format(Locale.getDefault(), "%.${precision}f", amount / divisor)
        val scaled = if (precision == 0) formatted else formatted.trimEnd(java.text.DecimalFormatSymbols.getInstance().zeroDigit).trimEnd(java.text.DecimalFormatSymbols.getInstance().decimalSeparator)
        return "$currency$scaled$suffix"
    }

    fun displayDateFormatter(skeleton: String): SimpleDateFormat {
        val locale = Locale.getDefault()
        return SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }

    fun formatDate(timestamp: Long, pattern: String): String {
        val locale = if (pattern.startsWith("yyyy")) Locale.US else Locale.getDefault()
        val sdf = dateFormatters.computeIfAbsent("$locale:$pattern") {
            if (pattern.startsWith("yyyy")) SimpleDateFormat(pattern, locale) else displayDateFormatter(pattern)
        }
        return synchronized(sdf) {
            sdf.timeZone = java.util.TimeZone.getDefault()
            sdf.format(Date(timestamp))
        }
    }

    fun formatIsoDate(timestamp: Long): String = formatDate(timestamp, "yyyy-MM-dd")
}
