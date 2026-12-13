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
            assertEquals(eligible, dao.getRefundCandidatesByMerchant("Store", 50.0, 0, 4000).single().id)
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 456", "BANK", 3000))
            assertTrue(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", 5000))
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", 36_003_000))
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 123", "OTHER", 3000))
            assertFalse(dao.existsRefundDuplicate(50.0, "Refund ref 123", "BANK", 3000, smsId = 5))
        } finally { db.close() }
    }

    @Test fun restoredMessagesMatchOnlyIdenticalBankAlertsAtTheOriginalTime() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val time = 1_700_000_000_000L
            val debit = "INR 50 paid at Store"
            val credit = "INR 50 refunded by Store"
            dao.insertExpense(ExpenseEntity(smsId = -1, amount = 50.0, sender = "BANK", rawBody = debit, timestamp = time))
            dao.insertExpense(ExpenseEntity(smsId = -2, amount = 50.0, sender = "BANK", rawBody = credit,
                merchantOrRecipient = "Store", isReversal = true, timestamp = time + 1))
            for (smsId in listOf(0L, 123L)) {
                assertNotNull(dao.duplicateMonth(debit, "BANK", time, smsId))
                assertNull(dao.duplicateMonth(debit, "BANK", time + 40_000L, smsId))
                assertTrue(dao.existsRefundDuplicate(50.0, credit, "BANK", time + 1, smsId))
                assertFalse(dao.existsRefundDuplicate(50.0, credit, "OTHER", time + 1, smsId))
                assertFalse(dao.existsRefundDuplicate(50.0, credit, "BANK", time + 36_000_000L, smsId))
            }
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
