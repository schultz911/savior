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
    const val MIN_HIGH_VALUE_ALERT = 1500.0

    fun highValueAlertThreshold(median: Double): Double =
        (4 * (median.takeIf { it > 0.0 } ?: DEFAULT_MEDIAN_FALLBACK)).coerceAtLeast(MIN_HIGH_VALUE_ALERT)

    fun normalizeBlacklist(raw: Collection<String>): Set<String> =
        raw.asSequence()
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }
            .toSet()

    fun isBlacklisted(merchant: String, normalizedBlacklist: Set<String>): Boolean {
        if (normalizedBlacklist.isEmpty()) return false
        val norm = merchant.trim().lowercase(Locale.US)
        if (norm.isBlank()) return false
        return norm in normalizedBlacklist
    }

    fun eligibleDuplicate(row: ExpenseEntity, currency: String, blacklist: Set<String>): Boolean =
        !row.isExcluded && !row.isSelfTransfer && row.timestamp <= System.currentTimeMillis() && !row.isRefundOrReversal && row.amount.isFinite() && row.amount > 0 && row.hasDisplayAmount(currency) &&
            !isBlacklisted(row.merchantOrRecipient, blacklist)

    const val DUPLICATE_WINDOW_MS = 120_000L

    fun duplicateMatch(primary: ExpenseEntity, candidate: ExpenseEntity, currency: String, blacklist: Set<String>): Boolean {
        val merchant = primary.merchantOrRecipient.trim()
        return primary.id != candidate.id &&
            eligibleDuplicate(primary, currency, blacklist) && eligibleDuplicate(candidate, currency, blacklist) &&
            candidate.timestamp in (primary.timestamp - DUPLICATE_WINDOW_MS)..(primary.timestamp + DUPLICATE_WINDOW_MS) &&
            com.example.sms.SmsParser.isSpecificMerchant(merchant) &&
            candidate.merchantOrRecipient.trim().equals(merchant, true) &&
            candidate.amount.toBigDecimal() in (primary.amount.toBigDecimal() * 0.8.toBigDecimal())..(primary.amount.toBigDecimal() * 1.2.toBigDecimal())
    }

    fun validDuplicateGroup(rows: List<ExpenseEntity>, primaryId: Long, currency: String, blacklist: Set<String>): Boolean {
        val primary = rows.singleOrNull { it.id == primaryId } ?: return false
        return rows.size >= 2 && rows.all { it === primary || duplicateMatch(primary, it, currency, blacklist) }
    }

    const val MEDIAN_WINDOW_MS = 30L * 24 * 60 * 60 * 1000

    fun observedMedian(rows: List<ExpenseEntity>, currency: String, hidden: Set<String>, now: Long, excludeId: Long? = null): Double? {
        val blacklist = normalizeBlacklist(hidden)
        val amounts = rows.asSequence().filter {
            it.id != excludeId && it.timestamp in (now - MEDIAN_WINDOW_MS)..now && it.isCountableSpend &&
                it.hasDisplayAmount(currency) && !isBlacklisted(it.merchantOrRecipient, blacklist)
        }.map { com.example.util.Formatters.currencyDifference(it.amount, it.refundedAmount) }
            .filter { it > 0.0 }.toList()
        return if (amounts.isEmpty()) null else trailingMedian(amounts)
    }

    enum class ConversionCoverage { COMPLETE, PARTIAL, UNAVAILABLE }

    enum class Subtotal(val label: String) {
        MERCHANT("Merchant spend"), TRANSFER("Transfers"), CARD("Card bills"), SELF("Self")
    }

    fun subtotalCoverage(rows: List<ExpenseEntity>, currency: String, blacklist: Set<String>) =
        rows.asSequence().filter {
            !it.isExcluded && it.refundPurchaseId == null && !isBlacklisted(it.merchantOrRecipient, blacklist)
        }.groupBy {
            when {
                it.isSelfTransfer -> Subtotal.SELF
                it.isCreditCardBill -> Subtotal.CARD
                it.type == com.example.data.ExpenseType.P2P -> Subtotal.TRANSFER
                else -> Subtotal.MERCHANT
            }
        }.mapValues { (_, group) ->
            when (group.count { it.hasDisplayAmount(currency) }) {
                0 -> ConversionCoverage.UNAVAILABLE
                group.size -> ConversionCoverage.COMPLETE
                else -> ConversionCoverage.PARTIAL
            }
        }

    fun conversionCoverage(
        expenses: List<ExpenseEntity>,
        currency: String,
        isBlacklisted: (String) -> Boolean
    ): ConversionCoverage {
        var converted = false
        var pending = false
        for (expense in expenses) {
            if (expense.isExcluded || expense.refundPurchaseId != null || expense.isSelfTransfer ||
                expense.isCreditCardBill || isBlacklisted(expense.merchantOrRecipient)
            ) continue
            if (expense.hasDisplayAmount(currency)) converted = true else pending = true
            if (converted && pending) return ConversionCoverage.PARTIAL
        }
        return if (pending) ConversionCoverage.UNAVAILABLE else ConversionCoverage.COMPLETE
    }

    fun visiblePendingCount(
        expenses: List<ExpenseEntity>, currency: String, normalizedBlacklist: Set<String>
    ) = expenses.count {
        !it.hasDisplayAmount(currency) && !isBlacklisted(it.merchantOrRecipient, normalizedBlacklist)
    }

    // Matches are already filtered for merchant visibility. Actuals exclude future rows.
    fun matchingSpendCount(matches: List<ExpenseEntity>, actuals: List<ExpenseEntity>, currency: String): Int {
        val ids = matches.mapTo(hashSetOf()) { it.id }
        return actuals.count {
            it.id in ids && it.hasDisplayAmount(currency) && !it.isExcluded &&
                it.refundPurchaseId == null && !it.isSelfTransfer && !it.isCreditCardBill
        }
    }

    data class GrossSpend(val outgoing: Double, val refunds: Double) {
        val excessRefunds get() = com.example.util.Formatters.currencyDifference(refunds, outgoing).coerceAtLeast(0.0)
    }

    fun grossSpend(rows: List<ExpenseEntity>, currency: String, blacklist: Set<String> = emptySet()): GrossSpend {
        var outgoing = 0.0
        var refunds = 0.0
        for (row in rows) {
            if (!row.hasDisplayAmount(currency) || row.isExcluded || row.refundPurchaseId != null ||
                row.isSelfTransfer || row.isCreditCardBill || isBlacklisted(row.merchantOrRecipient, blacklist)) continue
            if (row.isRefundOrReversal) {
                refunds += row.amount
            } else {
                outgoing += row.amount
                // Linked credits are already reflected in the purchase settlement.
                refunds += row.refundedAmount.coerceIn(0.0, row.amount.coerceAtLeast(0.0))
            }
        }
        return GrossSpend(outgoing, refunds)
    }

    fun pendingByCategory(rows: List<ExpenseEntity>, currency: String, blacklist: Set<String>): Map<String, Int> {
        val pending = rows.filterNot { it.hasDisplayAmount(currency) }
        if (pending.isEmpty()) return emptyMap()
        return attributedCategories(pending, blacklist, rows.filter { it.hasDisplayAmount(currency) })
            .mapValuesTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER)) { it.value.size }
    }

    fun categoryBreakdown(
        expenses: List<ExpenseEntity>,
        normalizedBlacklist: Set<String>,
        referenceRows: List<ExpenseEntity> = expenses
    ): Map<String, Pair<Double, Int>> {
        return attributedCategories(expenses, normalizedBlacklist, referenceRows)
            .mapValuesTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER)) { (_, entries) -> entries.sumOf { it.effectiveSpendAmount } to entries.size }
    }

    fun attributedCategories(
        expenses: List<ExpenseEntity>, normalizedBlacklist: Set<String>,
        referenceRows: List<ExpenseEntity> = expenses
    ): Map<String, List<ExpenseEntity>> {
        fun eligible(row: ExpenseEntity) =
            !row.isExcluded && row.refundPurchaseId == null && !row.isSelfTransfer && !row.isCreditCardBill &&
                !isBlacklisted(row.merchantOrRecipient, normalizedBlacklist)
        fun key(entry: ExpenseEntity) = entry.monthKey to entry.merchantOrRecipient.trim().lowercase(Locale.US)
        val purchaseCategories = referenceRows.filter {
            eligible(it) && !it.isRefundOrReversal && it.category.isNotBlank() && it.merchantOrRecipient.isNotBlank()
        }.groupBy(::key) { ExpenseEntity.categoryDisplayName(it.category) }
            .mapValues { (_, categories) -> categories.distinctBy { it.lowercase(Locale.US) }.singleOrNull() }
        return expenses.filter(::eligible).groupByTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER)) { entry ->
            val category = ExpenseEntity.categoryDisplayName(entry.category).ifBlank { "Uncategorized" }
            if (entry.isRefundOrReversal && (entry.category.isBlank() ||
                    category.equals("Refund", true) || category.equals("Reimbursement", true))) {
                purchaseCategories[key(entry)] ?: category
            } else category
        }
    }

    data class SpendBreakdown(
        val monthlyTotal: Double,
        val transfersTotal: Double,
        val spendsTotal: Double,
        val creditCardsTotal: Double,
        val selfTotal: Double,
        val excessRefunds: Double = 0.0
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
            selfTotal = selfTotal.coerceAtLeast(0.0),
            excessRefunds = (-spendsTotal).coerceAtLeast(0.0) + (-transfersTotal).coerceAtLeast(0.0)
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
            com.example.util.Formatters.currencyDifference(totalSpend, monthlyBudget) > 0.0 -> PacingStatus.OVER_PACED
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
