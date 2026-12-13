package com.example.util

import com.example.data.ExpenseEntity
import com.example.data.ExchangeRates
import kotlin.math.abs

private const val WINDOW_MS = 60_000L

/** A repeated bank alert only needs to be compared with its own minute and the two adjacent minutes. */
internal class VaultSmsIndex(rows: List<ExpenseEntity>) {
    private data class Key(val sender: String, val body: String, val amount: Double, val currency: String, val minute: Long)

    private fun key(row: ExpenseEntity) = Key(
        row.sender, row.rawBody.trim(), row.sourceAmount ?: row.amount,
        ExchangeRates.code(row.sourceCurrency ?: row.currency), row.timestamp / WINDOW_MS
    )

    private fun isInboxRow(row: ExpenseEntity) = row.rawBody.isNotBlank() &&
        row.sender != "Manual" && !row.rawBody.startsWith("Manual Entry:")

    private val buckets = rows.asSequence().filter(::isInboxRow).groupBy(::key)

    // Restore only distinguishes missing, unique and ambiguous matches.
    fun nearby(row: ExpenseEntity): List<ExpenseEntity> {
        if (!isInboxRow(row)) return emptyList()
        val key = key(row)
        return (key.minute - 1..key.minute + 1).asSequence()
            .flatMap { buckets[key.copy(minute = it)].orEmpty() }
            .filter { abs(it.timestamp - row.timestamp) <= WINDOW_MS }
            .take(2)
            .toList()
    }
}
