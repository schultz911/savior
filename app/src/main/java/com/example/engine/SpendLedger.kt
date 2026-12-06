package com.example.engine

import com.example.data.ExpenseEntity
import com.example.ui.PacingStatus
import java.util.Locale

/**
 * Deep in-process spend accounting and pacing module.
 * Single source of truth for blacklist matching, net spend summation (with order-independent
 * refund deduction), trailing median, and budget pacing classification across UI, notifications,
 * digests, and alerts.
 */
object SpendLedger {
    const val CAUTION_PACE_MULTIPLIER = 1.25
    const val DEFAULT_MEDIAN_FALLBACK = 500.0

    fun normalizeBlacklist(raw: Collection<String>): Set<String> =
        raw.asSequence()
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }
            .toSet()

    fun isBlacklisted(merchant: String, normalizedBlacklist: Set<String>): Boolean {
        if (normalizedBlacklist.isEmpty()) return false
        val norm = merchant.trim().lowercase(Locale.US)
        if (norm.isBlank()) return false
        return normalizedBlacklist.any { norm.contains(it) || it.contains(norm) }
    }

    /**
     * Computes net spend across a list of expenses, excluding ignored/self/credit-card/blacklisted
     * entries and deducting refunds without premature in-loop clamping.
     */
    fun summarizeNetSpend(
        expenses: List<ExpenseEntity>,
        normalizedBlacklist: Set<String> = emptySet()
    ): Double {
        var total = 0.0
        for (exp in expenses) {
            if (exp.isExcluded || exp.isSelfTransfer || exp.isCreditCardBill) continue
            if (isBlacklisted(exp.merchantOrRecipient, normalizedBlacklist)) continue
            total += if (exp.isRefundOrReversal) -exp.amount else exp.netAmount
        }
        return total.coerceAtLeast(0.0)
    }

    /**
     * Unified budget pacing classification (replaces divergent 1.15x vs 1.25x thresholds).
     */
    fun classifyBudgetPacing(
        totalSpend: Double,
        monthlyBudget: Double,
        safeDailySpend: Double,
        currentDay: Int,
        daysInMonth: Int
    ): PacingStatus {
        if (monthlyBudget <= 0.0) return PacingStatus.ON_TRACK
        val safeDays = daysInMonth.coerceAtLeast(1)
        val idealToDate = (monthlyBudget / safeDays) * currentDay.coerceAtLeast(1)
        return when {
            totalSpend > monthlyBudget -> PacingStatus.OVER_PACED
            safeDailySpend <= 0.0 || totalSpend > idealToDate * CAUTION_PACE_MULTIPLIER -> PacingStatus.CAUTION
            else -> PacingStatus.ON_TRACK
        }
    }

    /**
     * Computes median of a sorted (or unsorted) list of positive spend amounts.
     */
    fun trailingMedian(amounts: List<Double>, fallback: Double = DEFAULT_MEDIAN_FALLBACK): Double {
        if (amounts.isEmpty()) return fallback
        val sorted = amounts.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        } else {
            sorted[mid]
        }
    }
}
