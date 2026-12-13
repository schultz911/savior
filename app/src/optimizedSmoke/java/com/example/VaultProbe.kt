package com.example

import android.content.Context
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.util.DatabaseBackupHelper
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking

// Compiled with the app only during the smoke test. R8 can optimize all code under test.
fun verifyVault(app: Context) {
    check(app.packageName.endsWith(".smoke"))
    val preferences = ExpensePreferences(app)
    suspend fun withLedger(checkLedger: suspend (AppDatabase) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        try {
            checkLedger(db)
        } finally {
            db.close()
        }
    }
    runBlocking {
        val bytes = ByteArrayOutputStream()
        withLedger { source ->
            val dao = source.expenseDao()
            dao.insertExpense(ExpenseEntity(amount = 123.45, merchantOrRecipient = "Smoke test"))
            check(1 == DatabaseBackupHelper.createEncryptedBackup(
                dao, preferences, "test-only-passphrase", bytes
            ).getOrThrow())
        }
        withLedger { restored ->
            val dao = restored.expenseDao()
            check(1 == DatabaseBackupHelper.restoreEncryptedBackup(
                bytes.toByteArray().inputStream(), "test-only-passphrase", dao, preferences
            ).getOrThrow())
            val row = dao.getAllExpensesSync().single()
            check(row.merchantOrRecipient == "Smoke test")
            check(row.amount == 123.45)
        }
    }
}
