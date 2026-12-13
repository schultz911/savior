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
    // A negative timestamp marks a live broadcast deleted before its inbox ID arrived.
    // This local hint never travels in a Vault.
    val recordedTime: Long get() = kotlin.math.abs(smsTimestamp)

    fun matches(row: ExpenseEntity): Boolean =
        key == row.portableId || (smsFingerprint.isNotEmpty() &&
            smsFingerprint == fingerprint(row) &&
            recordedTime == row.timestamp)

    companion object {
        fun fingerprint(row: ExpenseEntity): String {
            if (row.rawBody.isBlank() || row.sender.equals("Manual", true) ||
                row.rawBody.startsWith("Manual Entry:")) return ""
            val input = row.sender.trim().lowercase(Locale.ROOT) + "\u0000" + row.rawBody.trim()
            return MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
                .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
        }

        fun forRow(row: ExpenseEntity, deleted: Boolean, now: Long): LedgerDeletion {
            val hash = fingerprint(row)
            val provisional = deleted && row.smsId == 0L && hash.isNotEmpty() && row.timestamp > 0
            return LedgerDeletion(row.portableId, row.monthKey, now, deleted, hash,
                if (provisional) -row.timestamp else row.timestamp)
        }

        fun provisionalMatch(row: ExpenseEntity, events: List<LedgerDeletion>): LedgerDeletion? {
            if (row.smsId <= 0) return null
            val hash = fingerprint(row)
            return events.singleOrNull { event ->
                event.deleted && event.smsTimestamp < 0 && event.smsFingerprint == hash &&
                    event.recordedTime in (row.timestamp - 60_000)..(row.timestamp + 60_000) &&
                    events.none { it.changedAt >= event.changedAt &&
                        (it.key == "reset:${event.month}" || it.key == "reset:${row.monthKey}") }
            }
        }

        fun reset(month: String, now: Long) =
            LedgerDeletion("reset:$month", month, now, false, "", 0)

        fun blocking(row: ExpenseEntity, events: List<LedgerDeletion>): Boolean {
            val resetAt = events.firstOrNull { it.key == "reset:${row.monthKey}" }?.changedAt ?: 0
            return events.asSequence().filter { it.changedAt > resetAt && it.matches(row) }
                .maxWithOrNull(compareBy<LedgerDeletion> { it.changedAt }.thenBy { it.deleted })?.deleted == true
        }
    }
}
