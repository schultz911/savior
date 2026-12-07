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
            dao.insertExpense(ExpenseEntity(smsId = 4, amount = 50.0, isReversal = true, sender = "BANK", rawBody = "Refund ref 123", timestamp = 3000))
            assertEquals(eligible, dao.getRefundCandidatesByMerchant("Store", 50.0, 0, 4000, null).single().id)
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 456", "BANK", "Other Store", 0, 4000))
            assertTrue(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", "Store", 0, 4000))
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", "Store", 0, 4000, smsId = 5))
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

    @Test fun staleConversionCannotOverwriteRefundOnPendingPurchase() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val id = dao.insertExpense(ExpenseEntity(amount = 0.0, sourceAmount = 100.0,
                sourceCurrency = "USD", sourceRefundedAmount = 0.0))
            dao.applyRefund(id, 20.0)
            assertEquals(0, dao.updateConversion(id, "₹", 0.0, 0.0, 100.0, "USD", 0.0,
                "₹", 8500.0, 0.0, 100.0, "USD", 0.0))
            assertEquals(20.0, dao.getExpenseById(id)?.sourceRefundedAmount)
        } finally { db.close() }
    }

    @Test fun inboxQueryWithoutAProviderFailsRatherThanReturningAnEmptyLedger() {
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(application).grantPermissions(android.Manifest.permission.READ_SMS)
        assertThrows(IllegalStateException::class.java) {
            com.example.sms.SmsReader.readCandidateSmsMessages(application)
        }
    }
}
