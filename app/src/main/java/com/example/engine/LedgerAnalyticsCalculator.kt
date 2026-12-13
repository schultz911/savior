package com.example.engine

import com.example.data.ExpenseEntity
import com.example.ui.SafeSpendPacing
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.DaySpendPoint
import java.util.Calendar

// Preserve the recorded month when travel shifts a transaction across midnight.
internal fun Calendar.recordedDay(timestamp: Long, monthKey: String): Int {
    timeInMillis = timestamp
    val day = get(Calendar.DAY_OF_MONTH)
    if (monthKey.length != 7) return day
    val year = monthKey.take(4).toIntOrNull() ?: return day
    val month = monthKey.takeLast(2).toIntOrNull() ?: return day
    val localMonth = get(Calendar.YEAR) * 12 + get(Calendar.MONTH)
    return when (year * 12 + month - 1) {
        localMonth + 1 -> 1
        localMonth - 1 -> {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -1)
            getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        else -> day
    }
}

/**
 * Pure analytics and budget-pacing computations extracted from ExpenseViewModel
 * so month-boundary math and burn-down curves are independently testable.
 */
object LedgerAnalyticsCalculator {

    data class Allowance(val daily: Double, val remaining: Double, val reserved: Double)

    fun safeDailyAllowance(
        budget: Double, spent: Double, bills: List<PredictedRecurringBill>, daysRemaining: Int
    ): Allowance {
        val reserved = bills.filterNot { it.isPaidThisMonth }.sumOf { it.expectedAmount }
        val remaining = com.example.util.Formatters.currencyDifference(budget, spent + reserved).coerceAtLeast(0.0)
        return Allowance(if (budget > 0) remaining / daysRemaining.coerceAtLeast(1) else 0.0, remaining, reserved)
    }

    fun computeSafeSpendPacing(
        expenses: List<ExpenseEntity>,
        budget: Double,
        recurring: List<PredictedRecurringBill>,
        blacklisted: Set<String>,
        selectedMonthKey: String,
        currentMonthKey: String,
        nowMillis: Long = System.currentTimeMillis()
    ): SafeSpendPacing {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isCurrentMonth = selectedMonthKey == currentMonthKey
        val (daysInMonth, currentDay) = resolveMonthDays(selectedMonthKey, isCurrentMonth, cal)
        val daysRemaining = if (isCurrentMonth) (daysInMonth - currentDay + 1).coerceAtLeast(1) else 1

        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val normalizedBlacklist = SpendLedger.normalizeBlacklist(blacklisted)
        val currentSpent = SpendLedger.summarizeNetSpend(expenses, normalizedBlacklist)
        val todaySpent = SpendLedger.summarizeNetSpend(
            expenses.filter { it.timestamp >= startOfToday },
            normalizedBlacklist
        )

        val (safeDaily, remainingDiscretionary, upcomingRecurring) = safeDailyAllowance(budget, currentSpent, recurring, daysRemaining)

        val status = SpendLedger.classifyBudgetPacing(
            totalSpend = currentSpent,
            monthlyBudget = budget,
            safeDailySpend = safeDaily,
            currentDay = currentDay,
            daysInMonth = daysInMonth
        )

        return SafeSpendPacing(
            safeDailySpend = safeDaily,
            todaySpent = todaySpent,
            daysRemaining = daysRemaining,
            daysInMonth = daysInMonth,
            currentDay = currentDay,
            status = status,
            remainingDiscretionary = remainingDiscretionary,
            upcomingRecurringTotal = upcomingRecurring
        )
    }

    fun computeDailyBurnDown(
        expenses: List<ExpenseEntity>,
        budget: Double,
        blacklisted: Set<String>,
        monthKey: String,
        currentMonthKey: String,
        nowMillis: Long = System.currentTimeMillis(),
        recurring: List<PredictedRecurringBill> = emptyList()
    ): DailyBurnDownData {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isCurrentMonth = monthKey == currentMonthKey
        val (daysInMonth, currentDay) = resolveMonthDays(monthKey, isCurrentMonth, cal)
        val normalizedBlacklist = SpendLedger.normalizeBlacklist(blacklisted)

        val daySpendMap = mutableMapOf<Int, Double>()
        val expCal = Calendar.getInstance()
        for (exp in expenses) {
            if (exp.isExcluded || exp.isSelfTransfer || exp.isCreditCardBill ||
                SpendLedger.isBlacklisted(exp.merchantOrRecipient, normalizedBlacklist)
            ) continue
            val day = expCal.recordedDay(exp.timestamp, monthKey)
            daySpendMap[day] = (daySpendMap[day] ?: 0.0) + exp.effectiveSpendAmount
        }

        val points = mutableListOf<DaySpendPoint>()
        var runningCumulative = 0.0
        val targetDailySlope = if (budget > 0) budget / daysInMonth else 0.0

        for (d in 1..currentDay) {
            val spentToday = daySpendMap[d] ?: 0.0
            runningCumulative += spentToday
            points.add(
                DaySpendPoint(
                    dayOfMonth = d,
                    daySpent = spentToday,
                    cumulativeSpend = runningCumulative.coerceAtLeast(0.0),
                    targetPacingSpend = targetDailySlope * d
                )
            )
        }

        val clampedCumulative = runningCumulative.coerceAtLeast(0.0)
        val burnRate = if (currentDay > 0) clampedCumulative / currentDay else 0.0
        val projected = burnRate * daysInMonth
        val spent = SpendLedger.summarizeNetSpend(expenses, normalizedBlacklist)
        val allowance = safeDailyAllowance(budget, spent, recurring, daysInMonth - currentDay + 1)
        val status = SpendLedger.classifyBudgetPacing(spent, budget, allowance.daily, currentDay, daysInMonth)

        return DailyBurnDownData(
            points = points,
            currentDay = currentDay,
            daysInMonth = daysInMonth,
            currentCumulativeSpend = clampedCumulative,
            monthlyBudget = budget,
            projectedMonthEndSpend = projected,
            pacingStatus = status,
            currentBurnRatePerDay = burnRate,
            monthKey = monthKey
        )
    }

    private fun resolveMonthDays(
        monthKey: String,
        isCurrentMonth: Boolean,
        nowCal: Calendar
    ): Pair<Int, Int> {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: nowCal.get(Calendar.YEAR)
        val month0 = (parts.getOrNull(1)?.toIntOrNull() ?: (nowCal.get(Calendar.MONTH) + 1)) - 1
        val monthCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDay = if (isCurrentMonth) nowCal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth) else daysInMonth
        return daysInMonth to currentDay
    }
}
