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

    fun categoryBreakdown(
        expenses: List<ExpenseEntity>,
        normalizedBlacklist: Set<String>
    ): Map<String, Pair<Double, Int>> {
        val eligible = expenses.filter {
            !it.isExcluded && it.refundPurchaseId == null && !it.isSelfTransfer && !it.isCreditCardBill &&
                !isBlacklisted(it.merchantOrRecipient, normalizedBlacklist)
        }
        val purchaseCategories = eligible.filter { !it.isRefundOrReversal && it.category.isNotBlank() }
            .associate { it.merchantOrRecipient.trim().lowercase(Locale.US) to it.category }
        return eligible.groupBy { entry ->
            val category = entry.category.ifBlank { "Uncategorized" }
            if (entry.isRefundOrReversal && (entry.category.isBlank() ||
                    category.equals("Refund", true) || category.equals("Reimbursement", true))) {
                purchaseCategories[entry.merchantOrRecipient.trim().lowercase(Locale.US)] ?: category
            } else category
        }.mapValues { (_, entries) -> entries.sumOf { it.effectiveSpendAmount } to entries.size }
    }

    data class SpendBreakdown(
        val monthlyTotal: Double,
        val transfersTotal: Double,
        val spendsTotal: Double,
        val creditCardsTotal: Double,
        val selfTotal: Double
    )

    /**
     * Single-pass breakdown of monthly totals across spends, P2P transfers, credit card bills,
     * and self transfers, with consistent refund deduction across both merchant and P2P types.
     */
    fun summarizeBreakdown(
        expenses: List<ExpenseEntity>,
        normalizedBlacklist: Set<String> = emptySet()
    ): SpendBreakdown {
        var monthlyTotal = 0.0
        var transfersTotal = 0.0
        var spendsTotal = 0.0
        var creditCardsTotal = 0.0
        var selfTotal = 0.0

        for (exp in expenses) {
            if (exp.isExcluded || exp.refundPurchaseId != null) continue
            if (isBlacklisted(exp.merchantOrRecipient, normalizedBlacklist)) continue

            when {
                exp.isSelfTransfer -> selfTotal += exp.netAmount
                exp.isCreditCardBill -> creditCardsTotal += exp.netAmount
                exp.isRefundOrReversal -> {
                    if (exp.type == com.example.data.ExpenseType.P2P) {
                        transfersTotal -= exp.amount
                    } else {
                        spendsTotal -= exp.amount
                    }
                    monthlyTotal -= exp.amount
                }
                exp.type == com.example.data.ExpenseType.P2P -> {
                    transfersTotal += exp.netAmount
                    monthlyTotal += exp.netAmount
                }
                else -> {
                    spendsTotal += exp.netAmount
                    monthlyTotal += exp.netAmount
                }
            }
        }

        return SpendBreakdown(
            monthlyTotal = monthlyTotal.coerceAtLeast(0.0),
            transfersTotal = transfersTotal.coerceAtLeast(0.0),
            spendsTotal = spendsTotal.coerceAtLeast(0.0),
            creditCardsTotal = creditCardsTotal.coerceAtLeast(0.0),
            selfTotal = selfTotal.coerceAtLeast(0.0)
        )
    }

    /**
     * Computes net spend across a list of expenses, excluding ignored/self/credit-card/blacklisted
     * entries and deducting refunds without premature in-loop clamping.
     */
    fun summarizeNetSpend(
        expenses: List<ExpenseEntity>,
        normalizedBlacklist: Set<String> = emptySet()
    ): Double = summarizeBreakdown(expenses, normalizedBlacklist).monthlyTotal

    /**
     * Computes net spend using a caller-supplied blacklist predicate (for Compose UIs
     * holding a pre-normalized matcher lambda).
     */
    fun summarizeNetSpend(
        expenses: List<ExpenseEntity>,
        isBlacklisted: (String) -> Boolean
    ): Double {
        var total = 0.0
        for (exp in expenses) {
            if (exp.isExcluded || exp.refundPurchaseId != null || exp.isSelfTransfer || exp.isCreditCardBill) continue
            if (isBlacklisted(exp.merchantOrRecipient)) continue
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
