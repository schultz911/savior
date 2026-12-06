package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ExpenseEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QueryReadinessTest {
    @Test fun refundSkipsExhaustedDebitsAndKeepsDistinctBankMessages() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val eligible = dao.insertExpense(ExpenseEntity(amount = 500.0, merchantOrRecipient = "Store", timestamp = 1000))
            dao.insertExpense(ExpenseEntity(amount = 200.0, refundedAmount = 200.0, merchantOrRecipient = "Store", timestamp = 2000))
            dao.insertExpense(ExpenseEntity(amount = 50.0, isReversal = true, sender = "BANK", rawBody = "Refund ref 123", timestamp = 3000))
            assertEquals(eligible, dao.findMatchingDebitByMerchant("Store", 50.0, 0, 4000)?.id)
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 456", "BANK", "Other Store", 0, 4000))
            assertTrue(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", "Store", 0, 4000))
        } finally { db.close() }
    }

    @Test fun rescanReplacementKeepsHistoryManualRowsAndSettlements() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            dao.insertExpenses(listOf(
                ExpenseEntity(smsId = 1, amount = 100.0, monthKey = "2026-11", timestamp = 1),
                ExpenseEntity(smsId = 2, amount = 200.0, monthKey = "2026-12", timestamp = 2),
                ExpenseEntity(amount = 300.0, monthKey = "2026-12", timestamp = 3),
                ExpenseEntity(smsId = 4, amount = 400.0, refundedAmount = 40.0, monthKey = "2026-12", timestamp = 4),
                ExpenseEntity(smsId = 5, amount = 40.0, isReversal = true, monthKey = "2026-12", timestamp = 5)
            ))
            assertEquals(listOf(2L), dao.getUntouchedInboxExpensesForMonth("2026-12").map { it.smsId })
            val untouched = dao.getAllExpensesSync().single { it.smsId == 2L }
            dao.updateMerchantName(untouched.id, "Edited")
            assertTrue(dao.getUntouchedInboxExpensesForMonth("2026-12").isEmpty())
        } finally { db.close() }
    }

    @Test fun inboxQueryWithoutAProviderFailsRatherThanReturningAnEmptyLedger() {
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(application).grantPermissions(android.Manifest.permission.READ_SMS)
        assertThrows(IllegalStateException::class.java) {
            com.example.sms.SmsReader.readCandidateSmsMessages(application)
        }
    }

    @Test fun contentDeduplicationRetainsInclusiveWindowAmountToleranceAndSender() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val timestamp = 1725700000000L
            val dao = db.expenseDao()
            dao.insertExpense(ExpenseEntity(amount = 500.0, sender = "BANK", timestamp = timestamp))
            for (offset in listOf(-5001L, -5000L, -1L, 0L, 1L, 5000L, 5001L)) {
                assertEquals(kotlin.math.abs(offset) <= 5000, dao.existsByContent("BANK", timestamp + offset, 500.0))
            }
            assertTrue(dao.existsByContent("BANK", timestamp, 500.009))
            assertFalse(dao.existsByContent("BANK", timestamp, 500.011))
            assertFalse(dao.existsByContent("OTHER", timestamp, 500.0))
            db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN SELECT COUNT(*) > 0 FROM expenses WHERE sender = 'BANK' AND timestamp BETWEEN 1725699995000 AND 1725700005000 AND ABS(amount - 500.0) < 0.01").use {
                assertTrue(it.moveToFirst())
                val plan = it.getString(3)
                assertTrue(plan, plan.contains("sender=?") && plan.contains("timestamp>?") && plan.contains("timestamp<?"))
            }
        } finally { db.close() }
    }
}
