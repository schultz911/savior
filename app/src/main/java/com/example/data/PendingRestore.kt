package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

/** Only committed ledger changes may carry settings across a process interruption. */
@Entity(tableName = "pending_restore")
data class PendingRestore(
    val currency: String?,
    val salary: Double?,
    val budget: Double?,
    val savings: Double?,
    val blacklist: String,
    val limits: String,
    @PrimaryKey val id: Int = 1
)

internal suspend fun ExpensePreferences.finishPendingRestore(dao: ExpenseDao) {
    dao.restoreVaultRows {
        val pending = dao.pendingRestore()
        if (restorePending) {
            // If Room rolled back, only the flag survived. Clear it without changing settings.
            val names = JSONArray(pending?.blacklist ?: "[]")
            val amounts = JSONObject(pending?.limits ?: "{}")
            restoreVaultSettings(
                pending?.currency, pending?.salary, pending?.budget, pending?.savings,
                List(names.length()) { names.getString(it) },
                amounts.keys().asSequence().associateWith { amounts.getDouble(it) },
                finishRestore = true
            )
        }
        dao.clearPendingRestore()
        emptyList()
    }
}
