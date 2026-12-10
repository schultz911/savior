package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.security.MessageDigest
import java.util.Locale

@Entity(tableName = "ledger_deletions", indices = [Index("smsFingerprint")])
data class LedgerDeletion(
    @PrimaryKey val key: String,
    val month: String,
    val changedAt: Long,
    val deleted: Boolean,
    val smsFingerprint: String,
    val smsTimestamp: Long
) {
    fun matches(row: ExpenseEntity): Boolean =
        key == row.portableId || (smsFingerprint.isNotEmpty() &&
            smsFingerprint == fingerprint(row) &&
            kotlin.math.abs(smsTimestamp.toDouble() - row.timestamp) <= 60_000)

    companion object {
        fun fingerprint(row: ExpenseEntity): String {
            if (row.rawBody.isBlank() || row.sender.equals("Manual", true) ||
                row.rawBody.startsWith("Manual Entry:")) return ""
            val input = row.sender.trim().lowercase(Locale.ROOT) + "\u0000" + row.rawBody.trim()
            return MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
                .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
        }

        fun forRow(row: ExpenseEntity, deleted: Boolean, now: Long) =
            LedgerDeletion(row.portableId, row.monthKey, now, deleted, fingerprint(row), row.timestamp)

        fun reset(month: String, now: Long) =
            LedgerDeletion("reset:$month", month, now, false, "", 0)

        fun blocking(row: ExpenseEntity, events: List<LedgerDeletion>): Boolean {
            val resetAt = events.firstOrNull { it.key == "reset:${row.monthKey}" }?.changedAt ?: 0
            return events.asSequence().filter { it.changedAt > resetAt && it.matches(row) }
                .maxWithOrNull(compareBy<LedgerDeletion> { it.changedAt }.thenBy { it.deleted })?.deleted == true
        }
    }
}
