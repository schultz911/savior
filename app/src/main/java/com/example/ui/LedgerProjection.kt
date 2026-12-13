package com.example.ui

import com.example.data.ExpenseEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Share one ledger subscription and a single due-time clock between both tabs. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class LedgerProjection(
    scope: CoroutineScope,
    storedExpenses: Flow<List<ExpenseEntity>>,
    selectedMonth: StateFlow<String>
) {
    // Project both lists at the same instant, including linked credits in another month.
    private val timedLedger = storedExpenses.flatMapLatest { rows ->
        kotlinx.coroutines.flow.flow {
            while (true) {
                val now = System.currentTimeMillis()
                val visible = com.example.data.withDueRefunds(rows, now)
                emit(visible to visible.filter { it.timestamp <= now })
                val next = rows.asSequence().map { it.timestamp }.filter { it > now }.minOrNull() ?: break
                kotlinx.coroutines.delay((next - System.currentTimeMillis()).coerceAtLeast(1L))
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList<ExpenseEntity>() to emptyList())

    val allExpenses = timedLedger.map { it.first }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentMonthExpenses = combine(allExpenses, selectedMonth) { rows, month ->
        rows.filter { it.monthKey == month }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actualExpenses = timedLedger.map { it.second }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val monthActuals = combine(actualExpenses, selectedMonth) { rows, month ->
        rows.filter { it.monthKey == month }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
}
