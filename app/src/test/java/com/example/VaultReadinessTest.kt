package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.util.DatabaseBackupHelper
import com.example.util.VaultSmsIndex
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
    @Test fun unsafeRuleCannotReplaceASnapshotAndLegacyRuleNeedsApprovalToSkip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val prefs = ExpensePreferences(context)
            val dao = db.expenseDao()
            val rules = db.merchantRuleDao()
            val id = rules.insertRule(MerchantRuleEntity(merchantPattern = "Metro", assignedCategory = "Reimbursement"))
            val out = ByteArrayOutputStream()
            assertTrue(DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out, rules)
                .exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException)
            assertEquals(0, out.size())
            val before = DatabaseBackupHelper.listLocalSnapshots(context)
            assertTrue(DatabaseBackupHelper.createLocalRollingSnapshot(context, dao, prefs, rules, "portable", 1)
                .exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException)
            assertEquals(before, DatabaseBackupHelper.listLocalSnapshots(context))
            rules.deleteRule(id)
            val legacy = """{"expenses":[{"amount":8,"timestamp":50,"merchantOrRecipient":"Store"}],"merchantRules":[{"merchantPattern":"Market","assignedCategory":" Refund "}]}"""
            DatabaseBackupHelper.encryptPayload(legacy.toByteArray(), "portable", out)
            suspend fun restore(accept: Boolean) = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs, rules, confirmChanges = {
                    assertTrue(it.changes.any { line -> "Skip unsupported" in line && "Market" in line })
                    accept
                })
            assertTrue(restore(false).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertTrue(dao.getAllExpensesSync().isEmpty())
            assertEquals(1, restore(true).getOrThrow())
            assertTrue(rules.getAllRulesSync().isEmpty())
        } finally { db.close() }
    }

    @Test fun restoreMergesMarkersAndReconciledSmsOnlyAfterReview() = runBlocking(kotlinx.coroutines.Dispatchers.IO) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val rules = db.instrumentRuleDao()
            val wallet = InstrumentRuleEntity(bankName = "HDFC", cardOrAccountName = "Travel", markers = "BLUECARD")
            val bill = ExpenseEntity(amount = 850.0, sender = "BANK", rawBody = "Spent INR 850 at Metro",
                merchantOrRecipient = "Metro", smsId = 1, timestamp = 1000, monthKey = "2026-01", accountInfo = "HDFC", isRecurring = true)
            val payment = bill.copy(portableId = "remotePayment", smsId = 2, rawBody = "Paid INR 850 at QuickPay",
                timestamp = 3000000000L, monthKey = "2026-02", accountInfo = "ICICI", reconciledBillId = bill.portableId)
            dao.insertExpenses(listOf(bill, payment))
            rules.insertInstrument(wallet)
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out, instrumentRuleDao = rules).getOrThrow()
            dao.clearAll()
            rules.clearAll()
            rules.insertInstrument(wallet.copy(markers = "REDCARD"))
            dao.insertExpenses(listOf(bill.copy(portableId = "localBill", isRecurring = false),
                payment.copy(portableId = "localPayment", merchantOrRecipient = "QuickPay", isRecurring = false, reconciledBillId = null)))
            suspend fun restore(approve: Boolean) = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs, instrumentRuleDao = rules, confirmChanges = {
                    assertTrue(it.changes.any { line -> "BLUECARD" in line })
                    assertTrue(it.changes.any { line -> "Link to recurring bill" in line && "QuickPay" in line })
                    approve
                })
            assertTrue(restore(false).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertEquals("REDCARD", rules.getAllInstrumentsSync().single().markers)
            assertFalse(dao.getAllExpensesSync().any { it.isRecurring })
            assertEquals(0, restore(true).getOrThrow())
            assertEquals("REDCARD\nBLUECARD", rules.getAllInstrumentsSync().single().markers)
            assertEquals("localBill", dao.getExpenseByPortableId("localPayment")!!.reconciledBillId)
            assertEquals("Metro", dao.getExpenseByPortableId("localPayment")!!.merchantOrRecipient)
            val radar = com.example.engine.RecurringDetectionEngine.detectRecurringBills(dao.getAllExpensesSync(), "2026-02", emptySet())
            assertTrue(radar.single().isPaidThisMonth)
            assertTrue(restore(false).isSuccess)
        } finally { db.close() }
    }

    @Test fun restoreStreamsLargeAliasAndDeletionHistories() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val compressed = ByteArrayOutputStream()
            val count = 10_000
            java.util.zip.GZIPOutputStream(compressed).bufferedWriter().use { out ->
                out.write("""{"expenses":[],"aliases":[""")
                repeat(count) { i ->
                    if (i > 0) out.write(",")
                    out.write("""["r$i","l$i"]""")
                }
                out.write("""],"ledgerDeletions":[""")
                repeat(count) { i ->
                    if (i > 0) out.write(",")
                    out.write("""{"key":"r$i","month":"2026-01","changedAt":10,"deleted":true,"smsFingerprint":"","smsTimestamp":20}""")
                }
                out.write("""]}""")
            }
            val vault = ByteArrayOutputStream()
            DatabaseBackupHelper.encryptPayload(compressed.toByteArray(), "portable", vault)
            DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(vault.toByteArray()),
                "portable", dao, ExpensePreferences(context)).getOrThrow()
            assertEquals(count, dao.getVaultAliases().size)
            assertEquals(count, dao.getLedgerDeletions().size)
        } finally { db.close() }
    }


    @Test fun smsIndexChecksBothMinuteBoundariesAndOriginalCurrency() {
        val row = ExpenseEntity(sender = "Bank", rawBody = "Debit 20", timestamp = 119_999,
            amount = 1600.0, sourceAmount = 20.0, sourceCurrency = "USD")
        val first = row.copy(timestamp = row.timestamp - 60_000)
        val last = row.copy(timestamp = row.timestamp + 60_000)
        val index = VaultSmsIndex(listOf(first, last, row.copy(timestamp = last.timestamp + 1)))
        assertEquals(setOf(first, last), index.nearby(row).toSet())
        assertEquals(listOf(last), VaultSmsIndex(listOf(last)).nearby(row.copy(amount = 1700.0)))
        assertTrue(index.nearby(row.copy(sourceCurrency = "CAD")).isEmpty())
        assertTrue(VaultSmsIndex(listOf(last.copy(timestamp = last.timestamp + 1))).nearby(row).isEmpty())
        val manual = row.copy(sender = "Manual")
        assertTrue(VaultSmsIndex(listOf(manual)).nearby(manual).isEmpty())
    }

    @Test fun restoreRejectsConflictingLinkedAmountsAndCurrencies() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val purchase = ExpenseEntity(amount = 1000.0, refundedAmount = 200.0)
            val refund = ExpenseEntity(amount = 200.0, isExcluded = true, isReversal = true,
                refundPurchaseId = purchase.portableId)
            for (credit in listOf(refund.copy(currency = "USD"), refund.copy(amount = 201.0))) {
                dao.insertExpenses(listOf(purchase, credit))
                val out = ByteArrayOutputStream()
                DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).getOrThrow()
                dao.clearAll()
                val result = DatabaseBackupHelper.restoreEncryptedBackup(
                    ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs)
                assertTrue(result.isFailure)
                assertTrue(dao.getAllExpensesSync().isEmpty())
            }
        } finally { db.close() }
    }

    @Test fun restoringAfterRescanPreservesTheReimportedRowsLocalValues() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val row = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK",
                smsId = 1, timestamp = 1000, isExcluded = true, isUserEdited = true)
            dao.insertExpense(row)
            val output = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", output).getOrThrow()
            dao.saveLedgerDeletions(listOf(LedgerDeletion.reset(row.monthKey, 2000)))
            dao.wipeMonth(row.monthKey)
            dao.insertExpense(row.copy(portableId = "reimported", isExcluded = false, isUserEdited = false))
            val added = DatabaseBackupHelper.restoreEncryptedBackup(output.toByteArray().inputStream(),
                "portable", dao, prefs, confirmChanges = { true }).getOrThrow()
            assertEquals(0, added)
            assertFalse(dao.getAllExpensesSync().single().isExcluded)
        } finally { db.close() }
    }

    @Test fun nearbySmsRequiresReviewAndExactMatchHonorsLocalDeletion() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val row = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK", smsId = 1, timestamp = 1000)
            dao.insertExpense(row)
            val output = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", output).getOrThrow()
            suspend fun restore() = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(output.toByteArray()), "portable", dao, prefs)
            dao.clearAll()
            val local = row.copy(portableId = "local", smsId = 2)
            dao.insertExpense(local.copy(timestamp = 31000))
            assertTrue(restore().exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException)
            dao.clearAll()
            dao.insertExpense(local)
            assertEquals(0, restore().getOrThrow())
            dao.clearAll()
            dao.saveLedgerDeletions(listOf(LedgerDeletion.forRow(local, true, 40000)))
            assertEquals(0, restore().getOrThrow())
            assertTrue(dao.getAllExpensesSync().isEmpty())
        } finally { db.close() }
    }

    @Test fun matchedSmsFollowsRemoteDeleteAndUndoAcrossVaultRoundTrip() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val third = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val from = source.expenseDao()
            val to = target.expenseDao()
            val next = third.expenseDao()
            val row = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK", smsId = 1, timestamp = 1000)
            val local = row.copy(portableId = "local", smsId = 2)
            suspend fun transfer(a: ExpenseDao, b: ExpenseDao, confirm: Boolean = false): Result<Int> {
                val output = ByteArrayOutputStream()
                DatabaseBackupHelper.createEncryptedBackup(a, prefs, "portable", output).getOrThrow()
                return DatabaseBackupHelper.restoreEncryptedBackup(
                    ByteArrayInputStream(output.toByteArray()), "portable", b, prefs,
                    confirmChanges = {
                        assertEquals(local.portableId, it.rows.single().portableId)
                        confirm
                    })
            }
            from.insertExpense(row)
            to.insertExpense(local)
            assertEquals(0, transfer(from, to).getOrThrow())
            assertEquals(1, transfer(to, next).getOrThrow())
            from.clearAll()
            from.saveLedgerDeletions(listOf(LedgerDeletion.forRow(row, true, 2000)))
            assertTrue(transfer(from, next).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertNotNull(next.getExpenseByPortableId(local.portableId))
            transfer(from, next, true).getOrThrow()
            assertTrue(next.getAllExpensesSync().isEmpty())
            from.insertExpense(row)
            from.saveLedgerDeletions(listOf(LedgerDeletion.forRow(row, false, 3000)))
            assertEquals(1, transfer(from, next).getOrThrow())
            assertEquals(0, transfer(to, next).getOrThrow())
            assertEquals(1, next.getAllExpensesSync().size)
        } finally {
            source.close()
            target.close()
            third.close()
        }
    }

    @Test fun firstMergeReviewsUniqueIncomingDeletionAndProtectsIdenticalSiblings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val from = source.expenseDao()
            val to = target.expenseDao()
            val deleted = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK", smsId = 1, timestamp = 1000)
            val local = deleted.copy(portableId = "local", smsId = 2)
            val sibling = local.copy(portableId = "other", smsId = 3)
            from.saveVaultAliases(listOf(VaultAlias("prior-device", deleted.portableId)))
            from.saveLedgerDeletions(listOf(
                LedgerDeletion.forRow(deleted.copy(portableId = "prior-device"), true, 1500),
                LedgerDeletion.forRow(deleted, true, 2000)
            ))
            val output = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(from, prefs, "portable", output).getOrThrow()
            to.insertExpense(local)
            suspend fun restore(accept: Boolean) = DatabaseBackupHelper.restoreEncryptedBackup(
                output.toByteArray().inputStream(), "portable", to, prefs,
                confirmChanges = { preview ->
                    assertEquals(local.portableId, preview.rows.single().portableId)
                    accept
                })
            assertTrue(restore(false).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertTrue(to.getVaultAliases().isEmpty())
            assertEquals(1, to.getAllExpensesSync().size)
            restore(true).getOrThrow()
            assertTrue(to.getAllExpensesSync().isEmpty())
            assertTrue(to.getVaultAliases().any { it.localId == local.portableId })

            val other = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
            try {
                val ledger = other.expenseDao()
                ledger.insertExpense(local)
                ledger.insertExpense(sibling)
                DatabaseBackupHelper.restoreEncryptedBackup(output.toByteArray().inputStream(), "portable", ledger, prefs).getOrThrow()
                assertEquals(2, ledger.getAllExpensesSync().size)
            } finally {
                other.close()
            }
        } finally {
            source.close()
            target.close()
        }
    }

    @Test fun deletingOneOfTwoIdenticalAlertsKeepsTheOtherOnRestore() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val deleted = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK", smsId = 1, timestamp = 1000)
            val kept = deleted.copy(portableId = "kept", smsId = 2)
            dao.insertExpense(kept)
            dao.saveLedgerDeletions(listOf(LedgerDeletion.forRow(deleted, true, 40000)))
            val output = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", output).getOrThrow()
            suspend fun restore() = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(output.toByteArray()), "portable", dao, prefs,
                confirmChanges = { error("Survivor should never be removed") }
            ).getOrThrow()
            assertEquals(0, restore())
            dao.clearAll()
            assertEquals(1, restore())
            assertEquals(kept.portableId, dao.getAllExpensesSync().single().portableId)
        } finally {
            db.close()
        }
    }


    @Test fun deletedParentAndLargeImportsRoundTripWithoutRelabelingLimits() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val from = source.expenseDao()
            val to = target.expenseDao()
            val parent = ExpenseEntity(amount = 800.0)
            from.saveLedgerDeletions(listOf(LedgerDeletion.forRow(parent, true, 100)))
            from.insertExpense(ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
                refundPurchaseId = parent.portableId))
            val amounts = listOf(999999999.99, 1000000000.0, 1000000000.01)
            amounts.forEach { from.insertExpense(ExpenseEntity(amount = it)) }
            val output = ByteArrayOutputStream()
            prefs.currency = "USD"
            DatabaseBackupHelper.createEncryptedBackup(from, prefs, "portable", output).getOrThrow()
            suspend fun restore() = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(output.toByteArray()), "portable", to, prefs)
            prefs.currency = "INR"
            prefs.setCategoryLimit("Books", 500.0)
            assertTrue(restore().exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException)
            assertTrue(to.getAllExpensesSync().isEmpty())
            assertEquals("INR", prefs.currency)
            prefs.currency = "USD"
            assertEquals(4, restore().getOrThrow())
            val rows = to.getAllExpensesSync()
            assertEquals(amounts, rows.filterNot { it.isReversal }.map { it.amount }.sorted())
            assertNull(rows.single { it.isReversal }.refundPurchaseId)
            assertFalse(rows.single { it.isReversal }.isExcluded)
        } finally {
            source.close()
            target.close()
        }
    }

    @Test fun streamingRestoreAcceptsNearLimitLedgerAndRejectsRefundRules() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val prefs = ExpensePreferences(context)
            suspend fun restore(payload: ByteArray): Result<Int> {
                val vault = ByteArrayOutputStream()
                DatabaseBackupHelper.encryptPayload(payload, "portable", vault)
                return DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(vault.toByteArray()),
                    "portable", db.expenseDao(), prefs, db.merchantRuleDao())
            }
            val unsafe = """{"expenses":[],"merchantRules":[{"merchantPattern":"Market","assignedCategory":" Refund "}]}"""
            assertTrue(restore(unsafe.toByteArray()).isFailure)
            assertTrue(db.merchantRuleDao().getAllRulesSync().isEmpty())
            val compressed = ByteArrayOutputStream()
            java.util.zip.GZIPOutputStream(compressed).bufferedWriter().use { out ->
                out.write("""{"expenses":[""")
                val body = "x".repeat(98 * 1024)
                repeat(500) { i ->
                    if (i > 0) out.write(",")
                    out.write("""{"amount":1,"timestamp":${1000+i},"merchantOrRecipient":"Store","rawBody":"$body"}""")
                }
                out.write("""]}""")
            }
            assertEquals(500, restore(compressed.toByteArray()).getOrThrow())
        } finally { db.close() }
    }

    @Test fun oversizedVaultPayloadFailsBeforeWritingOutput() {
        val output = ByteArrayOutputStream()
        assertThrows(DatabaseBackupHelper.VaultTooLargeException::class.java) {
            DatabaseBackupHelper.encryptPayload(
                ByteArray(DatabaseBackupHelper.MAX_VAULT_FILE_BYTES),
                "portable",
                output
            )
        }
        assertEquals(0, output.size())
    }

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
                    ByteArrayInputStream(output.toByteArray()), "portable", to, prefs, confirmChanges = { approve(it.rows) }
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

            from.insertExpense(row)
            val older = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(from, prefs, "portable", older).getOrThrow()
            var counts: DatabaseBackupHelper.RestoreCounts? = null
            DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(older.toByteArray()), "portable", to, prefs,
                onCounts = { counts = it }
            ).getOrThrow()
            assertEquals(DatabaseBackupHelper.RestoreCounts(0, 1), counts)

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
            val legacyJson = """{"version":2,"expenses":[{"smsId":733,"amount":1234.56,"currency":"₹","type":"SELF_TRANSFER","merchantOrRecipient":"Café \"店\" & Co","accountInfo":"Card ••4821","category":"Food & Dining","rawBody":"line1\nline2\\test\t₹","sender":"BANK","timestamp":1725700000000,"isRecurring":true,"refundedAmount":34.56,"isReversal":true,"isExcluded":true,"originalMerchant":"Original café"}]}"""
            val legacyOut = ByteArrayOutputStream()
            DatabaseBackupHelper.encryptPayload(legacyJson.toByteArray(Charsets.UTF_8), "portable", legacyOut, useV2 = false)
            val legacyBytes = legacyOut.toByteArray()
            assertArrayEquals(DatabaseBackupHelper.MAGIC_HEADER, legacyBytes.copyOfRange(0, 4))
            assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(legacyBytes), "portable", dao, prefs).isSuccess)
            assertEquals(original.copy(smsId = -1L, isUserEdited = true, type = ExpenseType.SELF), dao.getAllExpensesSync().single().copy(id = 0L, portableId = original.portableId))
            dao.clearAll()
            assertTrue(DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(legacyBytes.copyOfRange(4, legacyBytes.size)), "portable", dao, prefs).isSuccess)
            assertEquals(original.copy(smsId = -1L, isUserEdited = true, type = ExpenseType.SELF), dao.getAllExpensesSync().single().copy(id = 0L, portableId = original.portableId))
        } finally { db.close() }
    }

    @Test fun futureRefundPreviewKeepsExistingScheduledCreditsOutOfTodaysBalance() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val due = System.currentTimeMillis() + 86_400_000L
            val purchase = ExpenseEntity(smsId = 1, amount = 800.0, refundedAmount = 150.0)
            val credit = ExpenseEntity(smsId = 2, amount = 150.0, timestamp = due, isReversal = true,
                isExcluded = true, refundPurchaseId = purchase.portableId)
            dao.insertExpenses(listOf(purchase, credit))
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).getOrThrow()
            dao.clearAll()
            dao.insertExpenses(listOf(purchase.copy(refundedAmount = 50.0),
                credit.copy(amount = 50.0, portableId = "existing", smsId = 3)))
            DatabaseBackupHelper.restoreEncryptedBackup(ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs,
                confirmChanges = { preview ->
                    val item = preview.adjustments.single()
                    assertEquals(800.0, item.before, 0.0)
                    assertEquals(due, item.scheduledAt)
                    val notice = com.example.ui.components.incomingRefundNotice(preview.adjustments)!!
                    assertTrue("scheduled" in notice && "800" in notice && "650" !in notice)
                    val batch = com.example.ui.components.incomingRefundNotice(listOf(item, item.copy(scheduledAt = null)))!!
                    assertTrue("scheduled" in batch && "reduced" in batch)
                    true
                }).getOrThrow()
            val rows = dao.getAllExpensesSync()
            val removed = rows.single { it.portableId == credit.portableId }
            assertTrue("scheduled" in com.example.ui.components.linkedRefundNotice(rows, setOf(removed.id))!!)
            assertEquals(800.0, withDueRefunds(rows, due - 1).single { !it.isReversal }.netAmount, 0.0)
            assertEquals(600.0, withDueRefunds(rows, due).single { !it.isReversal }.netAmount, 0.0)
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
            val canceled = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs,
                confirmChanges = { preview ->
                    val adjustment = preview.adjustments.single()
                    assertEquals(1000.0, adjustment.before, 0.0)
                    assertEquals(200.0, adjustment.amount, 0.0)
                    assertEquals(0.0, dao.getAllExpensesSync().single().refundedAmount, 0.0)
                    false
                }
            )
            assertTrue(canceled.exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            repeat(2) { attempt ->
                var adjustments = 0
                val restored = DatabaseBackupHelper.restoreEncryptedBackup(
                    ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs,
                    onCounts = { assertEquals(DatabaseBackupHelper.RestoreCounts(1 + attempt, 0), it) },
                    confirmChanges = { adjustments += it.adjustments.size; true }
                )
                assertEquals(1 - attempt, adjustments)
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

    @Test fun restoredLegacyLinkUsesOnlyTheUnallocatedRefundAdjustment() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            val purchase = ExpenseEntity(smsId = 1, amount = 1000.0, refundedAmount = 250.0)
            val refund = ExpenseEntity(smsId = 2, amount = 200.0, isExcluded = true, isReversal = true,
                refundPurchaseId = purchase.portableId)
            val prior = refund.copy(smsId = 3, portableId = "prior", amount = 50.0)
            dao.insertExpenses(listOf(purchase, refund, prior))
            val out = ByteArrayOutputStream()
            DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "portable", out).getOrThrow()
            suspend fun restore() = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(out.toByteArray()), "portable", dao, prefs)
            for (adjusted in listOf(200.0, 250.0)) {
                dao.clearAll()
                dao.insertExpenses(listOf(purchase.copy(refundedAmount = adjusted), refund.copy(refundPurchaseId = null), prior))
                if (adjusted == 200.0) {
                    assertTrue(restore().exceptionOrNull() is DatabaseBackupHelper.VaultOverlapException)
                    assertNull(dao.getExpenseByPortableId(refund.portableId)!!.refundPurchaseId)
                } else {
                    repeat(2) { assertEquals(0, restore().getOrThrow()) }
                    assertEquals(purchase.portableId, dao.getExpenseByPortableId(refund.portableId)!!.refundPurchaseId)
                    assertEquals(750.0, dao.getExpenseByPortableId(purchase.portableId)!!.netAmount, 0.0)
                }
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

    @Test fun settingsOnlyRestoreRequiresApprovalBeforeWriting() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val prefs = ExpensePreferences(context)
        val original = prefs.monthlyBudget
        try {
            val bytes = ByteArrayOutputStream()
            prefs.monthlyBudget = 800.25
            DatabaseBackupHelper.createEncryptedBackup(db.expenseDao(), prefs, "portable", bytes).getOrThrow()
            prefs.monthlyBudget = 100.0
            suspend fun restore(approve: Boolean) = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(bytes.toByteArray()), "portable", db.expenseDao(), prefs,
                confirmChanges = { preview ->
                    assertTrue(preview.rows.isEmpty())
                    assertTrue(preview.changes.any { it.contains("Monthly budget") })
                    assertEquals(100.0, prefs.monthlyBudget, 0.0)
                    approve
                }
            )
            assertTrue(restore(false).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertEquals(100.0, prefs.monthlyBudget, 0.0)
            assertEquals(0, restore(true).getOrThrow())
            assertEquals(800.25, prefs.monthlyBudget, 0.0)
        } finally {
            prefs.monthlyBudget = original
            db.close()
        }
    }

    @Test fun restorePreviewsEffectiveRulesAndLimitsBeforeApproval() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val prefs = ExpensePreferences(context)
        val rules = db.merchantRuleDao()
        try {
            val bytes = ByteArrayOutputStream()
            prefs.setCategoryLimit("books", 900.0)
            val id = rules.insertRule(com.example.data.MerchantRuleEntity(
                merchantPattern = "*metro*", assignedCategory = "Travel", normalizedAlias = "South"))
            DatabaseBackupHelper.createEncryptedBackup(db.expenseDao(), prefs, "portable", bytes, rules).getOrThrow()
            rules.deleteRule(id)
            rules.insertRule(com.example.data.MerchantRuleEntity(
                merchantPattern = "METRO", assignedCategory = "Shopping", normalizedAlias = "North", createdAt = 1L))
            prefs.setCategoryLimit("Books", 500.0)
            suspend fun restore(approve: Boolean) = DatabaseBackupHelper.restoreEncryptedBackup(
                ByteArrayInputStream(bytes.toByteArray()), "portable", db.expenseDao(), prefs, rules,
                confirmChanges = { preview ->
                    assertTrue(preview.changes.any { "500" in it && "900" in it && "lower limit" in it })
                    assertTrue(preview.changes.any { "Active rule · Word or phrase · metro · South · Travel" in it &&
                        "Inactive · Word or phrase · METRO · North · Shopping" in it })
                    approve
                }
            )
            assertTrue(restore(false).exceptionOrNull() is DatabaseBackupHelper.RestoreCancelled)
            assertEquals("North", rules.getAllRulesSync().single().normalizedAlias)
            restore(true).getOrThrow()
            assertEquals("South", rules.getAllRulesSync().first().normalizedAlias)
            assertEquals(500.0, prefs.getCategoryLimit("books"), 0.0)
        } finally {
            prefs.setCategoryLimit("Books", 0.0)
            db.close()
        }
    }
}
