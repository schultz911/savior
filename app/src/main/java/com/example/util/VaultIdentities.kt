package com.example.util

import com.example.data.ExpenseEntity
import com.example.data.LedgerDeletion

/** Per-merge identity graph. All links are scoped to the current restore attempt. */
internal class VaultIdentities {
    // Different devices can import the same SMS under different portable IDs.
    // Follow only proven aliases, including chains from a third device.
    val aliases = mutableMapOf<String, String>()
    fun identity(id: String): String {
        var root = id
        while (root in aliases) root = aliases.getValue(root)
        if (root != id) aliases[id] = root
        return root
    }
    fun linkIds(remote: String, local: String) {
        require(listOf(remote, local).all { it.isNotBlank() && it.length <= 150 && !it.startsWith("reset:") })
        val remoteRoot = identity(remote)
        val localRoot = identity(local)
        if (remoteRoot != localRoot) aliases[remoteRoot] = localRoot
    }
    private val order = compareBy<LedgerDeletion> { it.changedAt }.thenBy { it.deleted }
    fun latestEvents(events: Sequence<LedgerDeletion>): Map<String, LedgerDeletion> {
        val latest = mutableMapOf<String, LedgerDeletion>()
        for (event in events) {
            val key = identity(event.key)
            val previous = latest[key]
            if (previous == null || order.compare(event, previous) > 0) latest[key] = event
        }
        return latest
    }
    // Before the first merge, a deleted SMS and its surviving copy may have
    // different IDs. Never infer an alias if either ledger knows both records.
    fun matchDeletedSms(
        deletions: List<LedgerDeletion>, survivors: List<ExpenseEntity>,
        otherEvents: List<LedgerDeletion>, otherRows: List<ExpenseEntity>
    ) {
        if (deletions.isEmpty() || otherRows.isEmpty()) return
        val latest = latestEvents(deletions.asSequence())
        val deleted = latest.values.filter {
            it.deleted && it.smsFingerprint.isNotEmpty() &&
                it.changedAt > (latest["reset:${it.month}"]?.changedAt ?: 0L)
        }.groupBy { it.smsFingerprint to it.recordedTime }
        if (deleted.isEmpty()) return
        val times = deleted.keys.mapTo(hashSetOf()) { it.second }
        fun smsKey(row: ExpenseEntity) = LedgerDeletion.fingerprint(row) to row.timestamp
        val siblings = survivors.filter { it.timestamp in times }.mapTo(hashSetOf(), ::smsKey)
        val known = latest.keys.toMutableSet()
        known += survivors.map { identity(it.portableId) }
        val otherKnown = otherEvents.mapTo(hashSetOf()) { identity(it.key) }
        otherKnown += otherRows.map { identity(it.portableId) }
        for ((key, rows) in otherRows.filter { it.timestamp in times }.groupBy(::smsKey)) {
            val row = rows.singleOrNull() ?: continue
            val event = deleted[key]?.singleOrNull() ?: continue
            if (key in siblings || identity(row.portableId) in known || identity(event.key) in otherKnown) continue
            linkIds(event.key, row.portableId)
        }
    }
}
