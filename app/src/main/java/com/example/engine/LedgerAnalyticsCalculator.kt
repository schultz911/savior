package com.example.engine

import com.example.data.ExpenseEntity
import com.example.ui.SafeSpendPacing
import com.example.ui.models.DailyBurnDownData
import com.example.ui.models.DaySpendPoint
import com.example.ui.models.MonthAnalytics
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pure analytics and budget-pacing computations extracted from ExpenseViewModel
 * so month-boundary math, burn-down curves, and 12-month history are independently testable.
 */
object LedgerAnalyticsCalculator {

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

        val upcomingRecurring = recurring.filter { !it.isPaidThisMonth }.sumOf { it.expectedAmount }
        val remainingDiscretionary = (budget - currentSpent - upcomingRecurring).coerceAtLeast(0.0)
        val safeDaily = if (budget > 0) remainingDiscretionary / daysRemaining else 0.0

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
        nowMillis: Long = System.currentTimeMillis()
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
            expCal.timeInMillis = exp.timestamp
            val day = expCal.get(Calendar.DAY_OF_MONTH)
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
        val overPaced = budget > 0 && clampedCumulative > (targetDailySlope * currentDay)

        return DailyBurnDownData(
            points = points,
            currentDay = currentDay,
            daysInMonth = daysInMonth,
            currentCumulativeSpend = clampedCumulative,
            monthlyBudget = budget,
            projectedMonthEndSpend = projected,
            isOverPaced = overPaced,
            currentBurnRatePerDay = burnRate
        )
    }

    fun computeLast12MonthsAnalytics(
        expenses: List<ExpenseEntity>,
        salary: Double,
        blacklisted: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<MonthAnalytics> {
        val calendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val sdfKey = SimpleDateFormat("yyyy-MM", Locale.US)
        val sdfFull = SimpleDateFormat("MMM yyyy", Locale.US)
        val sdfShort = SimpleDateFormat("MMM", Locale.US)

        val spendByMonth = mutableMapOf<String, Double>()
        val hasDataMonthKeys = mutableSetOf<String>()
        val normalizedBlacklist = SpendLedger.normalizeBlacklist(blacklisted)

        for (exp in expenses) {
            hasDataMonthKeys.add(exp.monthKey)
            if (exp.isExcluded || exp.isSelfTransfer || exp.isCreditCardBill ||
                SpendLedger.isBlacklisted(exp.merchantOrRecipient, normalizedBlacklist)
            ) continue
            spendByMonth[exp.monthKey] = (spendByMonth[exp.monthKey] ?: 0.0) + exp.effectiveSpendAmount
        }

        val months = mutableListOf<MonthAnalytics>()
        val loopCal = Calendar.getInstance()
        for (i in 11 downTo 0) {
            loopCal.time = calendar.time
            loopCal.add(Calendar.MONTH, -i)
            val monthKey = sdfKey.format(loopCal.time)
            val fullLabel = sdfFull.format(loopCal.time)
            val shortLabel = sdfShort.format(loopCal.time)
            val year = loopCal.get(Calendar.YEAR)
            val monthNum = loopCal.get(Calendar.MONTH) + 1

            val totalSpent = (spendByMonth[monthKey] ?: 0.0).coerceAtLeast(0.0)
            val savedAmount = salary - totalSpent
            val isOverspent = totalSpent > salary
            val rate = if (salary > 0) (savedAmount / salary) * 100.0 else 0.0

            months.add(
                MonthAnalytics(
                    monthKey = monthKey,
                    monthLabel = fullLabel,
                    shortLabel = shortLabel,
                    year = year,
                    monthNumber = monthNum,
                    totalSpent = totalSpent,
                    salary = salary,
                    savedAmount = savedAmount,
                    isOverspent = isOverspent,
                    savingsRate = rate
                )
            )
        }
        val monthsWithData = months.filter { m ->
            m.totalSpent > 0.0 || hasDataMonthKeys.contains(m.monthKey)
        }
        return if (monthsWithData.isNotEmpty()) monthsWithData else months.takeLast(1)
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
