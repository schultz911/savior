package com.example

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.data.AppDatabase
import com.example.service.ExpenseProcessingHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProductionAuditFixesTest {

    @Test
    fun roomMigrations1Through9ExecuteCleanlyOnRealSqliteAndPreserveRows() {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_verify_test_${System.nanoTime()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expenses (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            smsId INTEGER NOT NULL,
                            amount REAL NOT NULL,
                            currency TEXT NOT NULL,
                            type TEXT NOT NULL,
                            merchantOrRecipient TEXT NOT NULL,
                            accountInfo TEXT NOT NULL,
                            category TEXT NOT NULL,
                            rawBody TEXT NOT NULL,
                            sender TEXT NOT NULL,
                            timestamp INTEGER NOT NULL,
                            monthKey TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO expenses (
                            smsId, amount, currency, type, merchantOrRecipient,
                            accountInfo, category, rawBody, sender, timestamp, monthKey
                        ) VALUES (
                            101, 450.0, '₹', 'MERCHANT', 'Swiggy',
                            'Card XX4821', 'Food & Dining', 'Paid 450 at Swiggy',
                            'VM-HDFCBK', 1725408000000, '2024-09'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase
            val migrations = listOf(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9
            )
            for (migration in migrations) {
                migration.migrate(db)
            }

            // Verify v1 row survived with backfilled originalMerchant and defaults
            db.query("SELECT merchantOrRecipient, originalMerchant, isRecurring, refundedAmount, isExcluded, isUserEdited FROM expenses WHERE smsId = 101").use { c ->
                assertTrue("Expected migrated v1 expense row", c.moveToFirst())
                assertEquals("Swiggy", c.getString(0))
                assertEquals("Swiggy", c.getString(1))
                assertEquals(0, c.getInt(2))
                assertEquals(0.0, c.getDouble(3), 0.001)
                assertEquals(0, c.getInt(4))
                assertEquals(1, c.getInt(5))
            }

            // Verify merchant_rules and instrument_rules tables exist and accept inserts
            db.execSQL("INSERT INTO merchant_rules (merchantPattern, assignedCategory, normalizedAlias, isRegex, createdAt) VALUES ('swiggy', 'Food & Dining', 'Swiggy', 0, 1)")
            db.execSQL("INSERT INTO instrument_rules (bankName, cardOrAccountName, last4, markers, createdAt) VALUES ('HDFC', 'Millennia', '4821', '', 1)")
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun loanDisbursalSpamRejectedByCandidateFilterAndLocalParser() {
        val fakeLoans = listOf(
            "Your personal loan of Rs 5,00,000 has been disbursed to your A/c XX4821. Tap to claim now.",
            "Instant loan of Rs 2,50,000 approved for transfer to your bank account. Avail now!",
            "Congratulations! Loan sanctioned up to Rs 3,00,000 with zero processing fee. Paid directly to A/c.",
            "Personal loan of Rs 1,00,000 paid to your A/c today.",
            "Instant loan of Rs 2,50,000 paid directly to your bank account."
        )
        for (sms in fakeLoans) {
            org.junit.Assert.assertFalse(
                "Candidate filter must reject loan disbursal spam: $sms",
                com.example.sms.SmsParser.isCandidateFinancialSms(sms, "AX-LOANIN")
            )
            org.junit.Assert.assertNull(
                "Local parser must reject loan disbursal spam: $sms",
                com.example.sms.SmsParser.parse(sms, "AX-LOANIN")
            )
        }
    }

    @Test
    fun offlineKeylessSmsResolvesLocallyWithoutCloudKey() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication
        app.preferences.openRouterApiKey = ""
        val parsed = ExpenseProcessingHelper.processRawSms(
            context = context,
            rawText = "Debited Rs 450.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 04-Sep.",
            sender = "VM-HDFCBK",
            timestamp = System.currentTimeMillis(),
            smsId = 99887766L,
            isBatchSync = true
        )
        assertNotNull("Local deterministic parser must handle clear merchant SMS when offline/keyless", parsed)
        assertEquals(450.0, parsed!!.amount, 0.01)
        assertEquals("Food & Dining", parsed.category)
    }

    @Test
    fun darkModeSemanticChipColorPairsMeetWcagAaContrast() {
        fun contrastRatio(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color): Double {
            fun linearize(c: Float): Double =
                if (c <= 0.03928f) c / 12.92 else Math.pow(((c + 0.055) / 1.055), 2.4)
            fun lum(col: androidx.compose.ui.graphics.Color): Double =
                0.2126 * linearize(col.red) + 0.7152 * linearize(col.green) + 0.0722 * linearize(col.blue)
            val l1 = lum(fg)
            val l2 = lum(bg)
            return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
        }

        val dark = com.example.ui.theme.DarkSavioColors
        val pairs = listOf(
            "accentText on emeraldContainer" to (dark.accentText to dark.emeraldContainer),
            "accentText on cardBg" to (dark.accentText to dark.cardBg),
            "goldNotes on goldNotesBg" to (dark.goldNotes to dark.goldNotesBg),
            "goldNotes on cardBg" to (dark.goldNotes to dark.cardBg),
            "creditViolet on creditVioletBg" to (dark.creditViolet to dark.creditVioletBg),
            "creditViolet on cardBg" to (dark.creditViolet to dark.cardBg),
            "blacklistRed on blacklistBg" to (dark.blacklistRed to dark.blacklistBg),
            "spendRose on spendRoseBg" to (dark.spendRose to dark.spendRoseBg),
            "transferIndigo on transferIndigoBg" to (dark.transferIndigo to dark.transferIndigoBg),
            "statusActiveGreen on cardBg" to (dark.statusActiveGreen to dark.cardBg)
        )
        for ((label, pair) in pairs) {
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("Dark mode $label contrast $ratio must be >= 4.5:1 (WCAG AA)", ratio >= 4.5)
        }
    }

    @Test
    fun legitimatePersonalLoanEmiAndCreditLineRepaymentDebitsAreAllowed() {
        val realDebits = listOf(
            "Rs 14,500.00 debited from A/c XX4821 towards HDFC Personal Loan EMI on 05-Dec.",
            "Paid Rs 5,000.00 from A/c XX4821 for Credit Line repayment on 05-Dec."
        )
        for (sms in realDebits) {
            assertTrue(
                "Candidate filter must allow real loan/credit-line debit: $sms",
                com.example.sms.SmsParser.isCandidateFinancialSms(sms, "VM-HDFCBK")
            )
            val parsed = com.example.sms.SmsParser.parse(sms, "VM-HDFCBK")
            assertNotNull("Local parser must parse real loan/credit-line debit: $sms", parsed)
            assertTrue("Parsed transaction must be marked as expense: $sms", parsed!!.isExpense)
        }
    }

    @Test
    fun flattenLedgerGroupsSetsGroupBoundaryFlagsCorrectly() {
        assertTrue(com.example.ui.components.flattenLedgerGroups(emptyList()).isEmpty())

        val e1 = com.example.data.ExpenseEntity(id = 1L, amount = 100.0, merchantOrRecipient = "Swiggy", category = "Food & Dining", timestamp = 1_700_000_000_000L)
        val e2 = com.example.data.ExpenseEntity(id = 2L, amount = 250.0, merchantOrRecipient = "Uber", category = "Transport", timestamp = 1_700_000_060_000L)
        val e3 = com.example.data.ExpenseEntity(id = 3L, amount = 500.0, merchantOrRecipient = "Amazon", category = "Shopping", timestamp = 1_699_900_000_000L)

        val groups = listOf(
            com.example.ui.components.LedgerDateGroup(dateKey = 2026340, label = "TODAY", netSpend = 350.0, expenses = listOf(e1, e2)),
            com.example.ui.components.LedgerDateGroup(dateKey = 2026339, label = "YESTERDAY", netSpend = 500.0, expenses = listOf(e3))
        )

        val flat = com.example.ui.components.flattenLedgerGroups(groups)
        assertEquals(5, flat.size)
        assertTrue(flat[0] is com.example.ui.components.LedgerFlatEntry.Header)
        val row1 = flat[1] as com.example.ui.components.LedgerFlatEntry.RowItem
        val row2 = flat[2] as com.example.ui.components.LedgerFlatEntry.RowItem
        assertTrue(flat[3] is com.example.ui.components.LedgerFlatEntry.Header)
        val row3 = flat[4] as com.example.ui.components.LedgerFlatEntry.RowItem

        assertTrue(row1.isFirstInGroup && !row1.isLastInGroup)
        assertTrue(!row2.isFirstInGroup && row2.isLastInGroup)
        assertTrue(row3.isFirstInGroup && row3.isLastInGroup)
    }

    @Test
    fun filterExpensesSyncHandlesFastPathTextDigitAndCombinedFilters() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val e1 = com.example.data.ExpenseEntity(id = 1L, amount = 320.0, merchantOrRecipient = "Swiggy", category = "Food & Dining", isRecurring = false, monthKey = "2026-12")
        val e2 = com.example.data.ExpenseEntity(id = 2L, amount = 1499.0, merchantOrRecipient = "Netflix", category = "Subscriptions", isRecurring = true, monthKey = "2026-12")
        val e3 = com.example.data.ExpenseEntity(id = 3L, amount = 4500.0, merchantOrRecipient = "Airtel Fiber", category = "Bills & Utilities", isRecurring = true, monthKey = "2026-12")
        val all = listOf(e1, e2, e3)

        // Fast path returns exact same list instance when no filters are active
        val fastPath = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "", null, com.example.ui.AmountRange.ALL, false)
        assertTrue(fastPath === all)

        // Digit query matches amount
        val digitMatch = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "1499", null, com.example.ui.AmountRange.ALL, false)
        assertEquals(listOf(2L), digitMatch.map { it.id })

        // Text query matches merchant case-insensitively
        val textMatch = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "swiggy", null, com.example.ui.AmountRange.ALL, false)
        assertEquals(listOf(1L), textMatch.map { it.id })

        // Combined recurring + amount range + category filter
        val combined = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "", "Bills & Utilities", com.example.ui.AmountRange.OVER_2000, true)
        assertEquals(listOf(3L), combined.map { it.id })
    }

    @Test
    fun openRouterMisclassifiedRefundFallsBackToConfirmedLocalRefund() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication
        val prevKey = app.preferences.openRouterApiKey
        try {
            app.preferences.openRouterApiKey = "sk-or-test-key"
            ExpenseProcessingHelper.cloudParserOverride = { raw, _, _, _ ->
                com.example.ai.AiParsedTransaction(
                    isExpense = false,
                    isRefund = false,
                    classification = "credit",
                    amount = 499.0,
                    currency = "₹",
                    merchant = "Swiggy",
                    accountInfo = "XX4821",
                    category = "Other",
                    type = com.example.data.ExpenseType.MERCHANT,
                    isAiClassified = true,
                    rawText = raw
                )
            }
            val result = ExpenseProcessingHelper.processRawSms(
                context = context,
                rawText = "Rs 499.00 credited back to A/c XX4821 towards refund from Swiggy on 05-Dec.",
                sender = "VM-HDFCBK",
                timestamp = System.currentTimeMillis(),
                smsId = 88776655L,
                isBatchSync = true
            )
            assertNotNull("Confirmed local refund must not be dropped when OpenRouter labels it credit", result)
            assertTrue("Result must be recorded as a refund/reversal", result!!.isRefundOrReversal)
            assertEquals(499.0, result.amount, 0.01)
        } finally {
            ExpenseProcessingHelper.cloudParserOverride = null
            app.preferences.openRouterApiKey = prevKey
        }
    }

    @Test
    fun liveOpenRouterTimeoutFallsBackToLocalParserWithinBroadcastBudget() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication
        val prevKey = app.preferences.openRouterApiKey
        val prevTimeout = ExpenseProcessingHelper.liveCloudTimeoutMs
        try {
            app.preferences.openRouterApiKey = "sk-or-test-key"
            ExpenseProcessingHelper.liveCloudTimeoutMs = 50L
            ExpenseProcessingHelper.cloudParserOverride = { _, _, _, _ ->
                kotlinx.coroutines.delay(500L)
                null
            }
            val result = ExpenseProcessingHelper.processRawSms(
                context = context,
                rawText = "Debited Rs 620.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 06-Dec.",
                sender = "VM-HDFCBK",
                timestamp = System.currentTimeMillis(),
                smsId = 77665544L,
                isBatchSync = false
            )
            assertNotNull("Live SMS must fall back to local parser when OpenRouter exceeds broadcast timeout", result)
            assertEquals(620.0, result!!.amount, 0.01)
            assertEquals("Food & Dining", result.category)
        } finally {
            ExpenseProcessingHelper.cloudParserOverride = null
            ExpenseProcessingHelper.liveCloudTimeoutMs = prevTimeout
            app.preferences.openRouterApiKey = prevKey
        }
    }
}
