package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.util.DatabaseBackupHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultReadinessTest {
    @Test fun vaultDeletionPreviewRollsBackUntilApprovedAndHonorsNewerReset() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val row = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK")
            val from = source.expenseDao()
            val to = target.expenseDao()
            val prefs = ExpensePreferences(context)
            from.saveLedgerDeletions(listOf(LedgerDeletion.forRow(row, true, 100)))
            val output = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(from, prefs, "portable", output).getOrThrow()
            to.insertExpense(row)
            suspend fun restore(approve: suspend (List<ExpenseEntity>) -> Boolean) =
                DatabaseBackupHelper.restoreEncryptedBackup(
                    ByteArrayInputStream(output.toByteArray()), "portable", to, prefs, confirmRemovals = approve
                )

            assertTrue(restore { rows ->
                assertEquals(row.portableId, rows.single().portableId)
                assertNotNull(to.getExpenseByPortableId(row.portableId))
                false
            }.exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertTrue(to.getLedgerDeletions().isEmpty())
            assertEquals(0, restore { true }.getOrThrow())
            assertNull(to.getExpenseByPortableId(row.portableId))
            assertEquals(1, to.getLedgerDeletions().size)

            to.saveLedgerDeletions(listOf(LedgerDeletion.reset(row.monthKey, 101)))
            to.insertExpense(row)
            assertEquals(0, restore { error("Newer reset should prevent a removal prompt") }.getOrThrow())
            assertNotNull(to.getExpenseByPortableId(row.portableId))
        } finally {
            source.close()
            target.close()
        }
    }

    @Test fun databaseFailureRollsBackPreviouslyWrittenMerchantRules() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val rules = db.merchantRuleDao()
            val prefs = ExpensePreferences(context)
            rules.insertRule(MerchantRuleEntity(merchantPattern = "Store", assignedCategory = "Shopping"))
            dao.insertExpense(ExpenseEntity(amount = 30.0))
            val backup = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", backup, rules).getOrThrow()
            rules.insertRule(MerchantRuleEntity(merchantPattern = "Store", assignedCategory = "Groceries"))
            dao.clearAll()
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER disk_failure BEFORE INSERT ON expenses BEGIN SELECT RAISE(ABORT, 'insert failed'); END"
            )
            val result = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(backup.toByteArray()), "portable", dao, prefs, rules
            )
            assertTrue(result.isFailure)
            assertEquals("Groceries", rules.getAllRulesSync().single().assignedCategory)
        } finally { db.close() }
    }

    @Test fun streamingVaultPreservesUnicodeEscapingAndEveryTransactionField() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val original = ExpenseEntity(smsId = 733L, amount = 1234.56, currency = "₹",
                merchantOrRecipient = "Café \"店\" & Co", accountInfo = "Card ••4821",
                category = "Food & Dining", rawBody = "line1\nline2\\test\t₹", sender = "BANK",
                timestamp = 1725700000000L, isRecurring = true, refundedAmount = 34.56,
                isReversal = true, isExcluded = true, originalMerchant = "Original café")
            dao.insertExpense(original)
            val out = ByteArrayOutputStream()
            assertTrue(DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).isSuccess)
            val bytes = out.toByteArray()
            assertArrayEquals("New exports must use SAV2 (120k PBKDF2)", DatabaseBackupHelper.MAGIC_HEADER_V2, bytes.copyOfRange(0, 4))
            dao.clearAll()
            assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(bytes), "portable", dao, prefs).isSuccess)
            assertEquals(original.copy(smsId = -1L, isUserEdited = true), dao.getAllExpensesSync().single().copy(id = 0L))
            dao.clearAll()
            // Legacy SAV1 (10k PBKDF2) and un-headered envelopes remain backward-compatible.
            val legacyJson = """{"version":2,"expenses":[{"smsId":733,"amount":1234.56,"currency":"₹","type":"MERCHANT","merchantOrRecipient":"Café \"店\" & Co","accountInfo":"Card ••4821","category":"Food & Dining","rawBody":"line1\nline2\\test\t₹","sender":"BANK","timestamp":1725700000000,"isRecurring":true,"refundedAmount":34.56,"isReversal":true,"isExcluded":true,"originalMerchant":"Original café"}]}"""
            val legacyOut = ByteArrayOutputStream()
            DatabaseBackupHelper.encryptPayload(legacyJson.toByteArray(Charsets.UTF_8), "portable", legacyOut, useV2 = false)
            val legacyBytes = legacyOut.toByteArray()
            assertArrayEquals(DatabaseBackupHelper.MAGIC_HEADER, legacyBytes.copyOfRange(0, 4))
            assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(legacyBytes), "portable", dao, prefs).isSuccess)
            assertEquals(original.copy(smsId = -1L, isUserEdited = true), dao.getAllExpensesSync().single().copy(id = 0L, portableId = original.portableId))
            dao.clearAll()
            assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(legacyBytes.copyOfRange(4, legacyBytes.size)), "portable", dao, prefs).isSuccess)
            assertEquals(original.copy(smsId = -1L, isUserEdited = true), dao.getAllExpensesSync().single().copy(id = 0L, portableId = original.portableId))
        } finally { db.close() }
    }

    @Test fun restoreMatchesInboxOverlapAndAppliesLinkedRefundOnlyOnce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val purchase = ExpenseEntity(smsId = 5, amount = 1000.0, refundedAmount = 200.0,
                timestamp = 1000, sender = "BANK", rawBody = "Card purchase INR 1000")
            val refund = ExpenseEntity(smsId = 6, amount = 200.0, timestamp = 2000, sender = "BANK",
                rawBody = "Card refund INR 200", isExcluded = true, isReversal = true, refundPurchaseId = purchase.portableId)
            dao.insertExpenses(listOf(purchase, refund))
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).getOrThrow()
            dao.clearAll()
            val local = purchase.copy(smsId = 77, portableId = "local-purchase", refundedAmount = 0.0)
            dao.insertExpense(local)
            repeat(2) { attempt ->
                val restored = DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs)
                assertEquals(1 - attempt, restored.getOrThrow())
                val rows = dao.getAllExpensesSync()
                assertEquals(2, rows.size)
                assertEquals(200.0, rows.single { !it.isReversal }.refundedAmount, 0.0)
                assertEquals(local.portableId, rows.single { it.isReversal }.refundPurchaseId)
            }
        } finally { db.close() }
    }

    @Test fun restoreLinksAnExistingStandaloneRefundToAnExistingPurchase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val purchase = ExpenseEntity(smsId = 5, amount = 1000.0, refundedAmount = 200.0,
                timestamp = 1000, sender = "BANK", rawBody = "Card purchase INR 1000")
            val refund = ExpenseEntity(smsId = 6, amount = 200.0, timestamp = 2000, sender = "BANK",
                rawBody = "Card refund INR 200", isExcluded = true, isReversal = true, refundPurchaseId = purchase.portableId)
            dao.insertExpenses(listOf(purchase, refund))
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).getOrThrow()
            dao.clearAll()
            val localPurchase = purchase.copy(smsId = 77, portableId = "local-purchase", refundedAmount = 0.0)
            dao.insertExpenses(listOf(localPurchase, refund.copy(smsId = 78, portableId = "local-refund",
                isExcluded = false, refundPurchaseId = null)))
            repeat(2) {
                assertEquals(0, DatabaseBackupHelper.restoreEncryptedBackup(
                    ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs
                ).getOrThrow())
                val rows = dao.getAllExpensesSync()
                assertEquals(localPurchase.portableId, rows.single { it.isReversal }.refundPurchaseId)
                assertEquals(800.0, com.example.engine.SpendLedger.summarizeNetSpend(rows), 0.0)
            }
        } finally { db.close() }
    }

    @Test fun unauthenticatedVaultNeverChangesPreferencesOrTransactions() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            prefs.currency = "USD"
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "correct", out).getOrThrow()
            prefs.currency = "INR"
            val damaged = out.toByteArray().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
            for ((bytes, password) in listOf(damaged to "correct", out.toByteArray() to "wrong")) {
                assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(bytes), password, dao, prefs).isFailure)
                assertEquals("INR", prefs.currency)
                assertTrue(dao.getAllExpensesSync().isEmpty())
            }
        } finally { db.close() }
    }
}
