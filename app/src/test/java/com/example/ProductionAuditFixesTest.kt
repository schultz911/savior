package com.example

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.data.AppDatabase
import com.example.service.ExpenseProcessingHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProductionAuditFixesTest {

    @Test
    fun roomMigrations1Through10ExecuteCleanlyOnRealSqliteAndPreserveRows() {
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
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11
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

        val blacklist = com.example.engine.SpendLedger.normalizeBlacklist(setOf("  NETFLIX  "))
        val visible = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "", null, com.example.ui.AmountRange.ALL, false, blacklist)
        assertEquals(listOf(1L, 3L), visible.map { it.id })
        val search = vm.filterExpensesSync(all, com.example.ui.ExpenseFilter.ALL, "1499", null, com.example.ui.AmountRange.ALL, false, blacklist)
        assertTrue(search.isEmpty())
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

    @Test
    fun instrumentResolverPrefersExactSuffixOverLooseBodySubstring() {
        val rule4821 = com.example.data.InstrumentRuleEntity(id = 1L, bankName = "HDFC", cardOrAccountName = "Millennia", last4 = "4821")
        val rule1234 = com.example.data.InstrumentRuleEntity(id = 2L, bankName = "ICICI", cardOrAccountName = "Savings", last4 = "1234")
        val matched = com.example.util.InstrumentResolver.findMatchingRule(
            accountInfo = "A/c XX1234",
            rawBody = "Rs.4821.00 debited from A/c XX1234 at Amazon",
            sender = "VM-ICICIB",
            rules = listOf(rule4821, rule1234)
        )
        assertEquals(2L, matched?.id)
    }

    @Test
    fun recurringDetectionIgnoresFutureMonthsWhenViewingHistory() {
        val decBill = com.example.data.ExpenseEntity(
            id = 10L,
            amount = 649.0,
            merchantOrRecipient = "Netflix",
            category = "Subscriptions",
            monthKey = "2026-12",
            isRecurring = true,
            timestamp = 1_796_500_000_000L
        )
        val octPredictions = com.example.engine.RecurringDetectionEngine.detectRecurringBills(
            allExpenses = listOf(decBill),
            currentMonthKey = "2026-10"
        )
        assertTrue("Future month recurring bills must not appear as upcoming in earlier months", octPredictions.isEmpty())
    }

    @Test
    fun plainMerchantRuleUsesWholeWordMatching() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication
        app.preferences.openRouterApiKey = ""
        val olaRule = com.example.data.MerchantRuleEntity(
            merchantPattern = "Ola",
            assignedCategory = "Travel & Commute",
            normalizedAlias = "Ola Cabs",
            isRegex = false
        )
        val colaParsed = com.example.sms.ParsedSms(
            amount = 120.0,
            currency = "₹",
            type = com.example.data.ExpenseType.MERCHANT,
            title = "Coca-Cola Store",
            accountInfo = "Card ••4821",
            category = "Food & Dining",
            isExpense = true,
            rawText = "Spent Rs 120.00 at Coca-Cola Store on Card ending 4821"
        )
        val insertedCola = ExpenseProcessingHelper.processAndInsertExpense(
            context = context,
            parsed = colaParsed,
            sender = "VM-HDFCBK",
            timestamp = System.currentTimeMillis(),
            smsId = 66554433L,
            isBatchSync = true,
            preloadedRules = listOf(olaRule),
            preloadedInstrumentRules = emptyList()
        )
        assertNotNull(insertedCola)
        assertEquals("Coca-Cola Store", insertedCola!!.merchantOrRecipient)
        assertEquals("Food & Dining", insertedCola.category)

        // Plain rule ending with punctuation ("C++") must still match standalone token
        val cppRule = com.example.data.MerchantRuleEntity(
            merchantPattern = "C++",
            assignedCategory = "Education",
            normalizedAlias = "C++ Books",
            isRegex = false
        )
        val cppParsed = com.example.sms.ParsedSms(
            amount = 500.0,
            currency = "₹",
            type = com.example.data.ExpenseType.MERCHANT,
            title = "C++ Books",
            accountInfo = "Card ••4821",
            category = "General",
            isExpense = true,
            rawText = "Spent Rs 500.00 at C++ Books on Card ending 4821"
        )
        val insertedCpp = ExpenseProcessingHelper.processAndInsertExpense(
            context = context,
            parsed = cppParsed,
            sender = "VM-HDFCBK",
            timestamp = System.currentTimeMillis() + 5_000L,
            smsId = 66554434L,
            isBatchSync = true,
            preloadedRules = listOf(cppRule),
            preloadedInstrumentRules = emptyList()
        )
        assertNotNull(insertedCpp)
        assertEquals("Education", insertedCpp!!.category)
    }

    @Test
    fun getRecentDebitAmountsUsesNetAmountAfterRefund() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val now = System.currentTimeMillis()
        dao.insertExpense(
            com.example.data.ExpenseEntity(
                amount = 1000.0,
                refundedAmount = 400.0,
                merchantOrRecipient = "Zomato",
                category = "Food & Dining",
                sender = "VM-TEST",
                timestamp = now - 1000L
            )
        )
        val recent = dao.getRecentDebitAmounts(now - 60_000L)
        assertTrue("Expected net amount 600.0 in recent debits, got $recent", recent.any { kotlin.math.abs(it - 600.0) < 0.01 })
    }

    @Test
    fun weeklyDigestInitialDelayIsPositiveAndWithinSevenDays() {
        val delayMs = com.example.service.WeeklySpendDigestWorker.calculateInitialDelayToSundayEvening()
        val sevenDaysMs = java.util.concurrent.TimeUnit.DAYS.toMillis(7)
        assertTrue("Expected delay in (0, 7d], got $delayMs", delayMs in 1L..sevenDaysMs)
    }

    @Test
    fun spendAlertManagerPrunesAlertPrefsWhenOverCap() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("test_alert_prune_prefs", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        for (i in 1..15) {
            com.example.service.SpendAlertManager.recordAlertKey(prefs, "key_$i", maxKeys = 10)
        }
        assertTrue("Alert pref keys must be capped at 10, got ${prefs.all.size}", prefs.all.size <= 10)
        assertTrue("Most recent key must be retained", prefs.getBoolean("key_15", false))
    }

    @Test
    fun pastMonthUnderBudgetPacingIsOnTrackNotCaution() {
        val novExpense = com.example.data.ExpenseEntity(
            amount = 40_000.0,
            merchantOrRecipient = "Rent",
            category = "Bills & Utilities",
            monthKey = "2026-11",
            timestamp = 1_794_000_000_000L
        )
        val dec6Millis = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 6, 12, 0, 0)
        }.timeInMillis
        val pacing = com.example.engine.LedgerAnalyticsCalculator.computeSafeSpendPacing(
            expenses = listOf(novExpense),
            budget = 50_000.0,
            recurring = emptyList(),
            blacklisted = emptySet(),
            selectedMonthKey = "2026-11",
            currentMonthKey = "2026-12",
            nowMillis = dec6Millis
        )
        assertEquals(30, pacing.daysInMonth)
        assertEquals(30, pacing.currentDay)
        assertEquals(com.example.ui.PacingStatus.ON_TRACK, pacing.status)
    }

    @Test
    fun rescanReprocessesPreviouslyImportedSmsForSelectedMonth() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_SMS)
        app.preferences.openRouterApiKey = ""
        val dao = app.database.expenseDao()
        val timestamp = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.MONTH, -2)
            set(java.util.Calendar.DAY_OF_MONTH, 15)
        }.timeInMillis
        val targetMonth = com.example.data.ExpenseEntity.formatMonthKey(timestamp)
        val start = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.US).parse(targetMonth)!!.time
        val end = java.util.Calendar.getInstance().apply {
            timeInMillis = start
            add(java.util.Calendar.MONTH, 1)
        }.timeInMillis
        val sender = "VM-HDFCBK"
        val body = "Debited Rs 750.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 06-Dec."
        val old = com.example.data.ExpenseEntity(
            smsId = 11,
            amount = 750.0,
            merchantOrRecipient = "Old Generic",
            category = "Uncategorized",
            sender = sender,
            rawBody = body,
            timestamp = timestamp
        )
        val existingId = dao.insertExpense(old)
        val legacy = old.copy(portableId = java.util.UUID.randomUUID().toString(), smsId = 0, amount = 751.0, rawBody = body.replace("750", "751"))
        val legacyId = dao.insertExpense(legacy)
        val edited = old.copy(
            portableId = java.util.UUID.randomUUID().toString(), smsId = 13, amount = 752.0,
            rawBody = body.replace("750", "752"), isUserEdited = true,
            sourceAmount = 752.0, sourceCurrency = "₹", sourceRefundedAmount = 0.0
        )
        val editedId = dao.insertExpense(edited)
        val manualId = dao.insertExpense(com.example.data.ExpenseEntity(amount = 50.0, sender = "Manual", timestamp = timestamp))
        val older = com.example.data.ExpenseEntity(smsId = 14, amount = 60.0, sender = sender, timestamp = start - 1)
        val olderId = dao.insertExpense(older)
        val newer = com.example.data.ExpenseEntity(amount = 70.0, timestamp = end)
        val newerId = dao.insertExpense(newer)
        var emptyInbox = false
        val aiOnlyBody = "INR 753.00 credited to Sunshine Stores • VPA checkout reference 8832"
        val aiOnlySender = "TX-SHOPNT"
        assertTrue(com.example.sms.SmsParser.isCandidateFinancialSms(aiOnlyBody, aiOnlySender))
        assertNull(com.example.sms.SmsParser.parse(aiOnlyBody, aiOnlySender))

        val provider = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: android.net.Uri): String? = null
            override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
            override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun query(uri: android.net.Uri, projection: Array<out String>?, selection: String?,
                selectionArgs: Array<out String>?, sortOrder: String?
            ) = android.database.MatrixCursor(arrayOf("_id", "address", "body", "date")).apply {
                assertEquals("date >= ? AND date < ?", selection)
                assertEquals(listOf(start.toString(), end.toString()), selectionArgs?.toList())
                if (!emptyInbox) {
                addRow(arrayOf<Any>(11L, sender, " $body ", timestamp))
                addRow(arrayOf<Any>(12L, sender, legacy.rawBody, timestamp))
                addRow(arrayOf<Any>(13L, sender, edited.rawBody, timestamp))
                addRow(arrayOf<Any>(14L, aiOnlySender, aiOnlyBody, timestamp))
                addRow(arrayOf<Any>(15L, sender, "OTP 123456 for INR 999.00", timestamp))
                addRow(arrayOf<Any>(16L, sender, body, start - 1))
                addRow(arrayOf<Any>(17L, sender, body, end))
                }
            }
        }
        provider.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "sms" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("sms", provider)

        app.preferences.lastSyncTimestamp = timestamp - 86_400_000L
        app.preferences.openRouterApiKey = "sk-or-test-key"
        val seen = mutableListOf<String>()
        ExpenseProcessingHelper.cloudParserOverride = { raw, _, _, _ ->
            assertNotNull("The ledger must still exist while SMS are classified", dao.getExpenseById(existingId))
            seen.add(raw.trim())
            val amount = Regex("75[0-3]").find(raw)!!.value.toDouble()
            com.example.ai.AiParsedTransaction(
                isExpense = true, isRefund = false, classification = "expense", amount = amount,
                currency = "₹", merchant = "Swiggy", accountInfo = "XX4821", category = "Food & Dining",
                type = com.example.data.ExpenseType.MERCHANT, isAiClassified = true, rawText = raw
            )
        }
        val result = try {
            app.repository.rescanAllInbox(targetMonth)
        } finally {
            ExpenseProcessingHelper.cloudParserOverride = null
            app.preferences.openRouterApiKey = ""
        }
        assertEquals(4, seen.size)
        assertTrue(aiOnlyBody in seen)
        assertEquals(timestamp - 86_400_000L, app.preferences.lastSyncTimestamp)

        assertEquals(com.example.data.ExpenseRepository.InboxScanResult(4, 4, removed = 4), result)
        assertNull(dao.getExpenseById(existingId))
        assertNull(dao.getExpenseById(legacyId))
        assertNull(dao.getExpenseById(editedId))
        assertNull(dao.getExpenseById(manualId))
        assertEquals(6, dao.getAllExpensesSync().size)
        assertEquals(753.0, dao.getExpensesForMonthSync(targetMonth).single { it.smsId == 14L }.amount, 0.0)
        emptyInbox = true
        assertTrue(app.repository.rescanAllInbox(targetMonth).confirmEmpty)
        assertEquals(6, dao.getAllExpensesSync().size)
        assertEquals(4, app.repository.rescanAllInbox(targetMonth, allowEmpty = true).removed)
        assertEquals(setOf(olderId, newerId), dao.getAllExpensesSync().map { it.id }.toSet())
    }

    @Test
    fun openRouterNormalizeCategoryHonorsValidModelCategoryOverAvailableSubstring() {
        val normalized = com.example.ai.OpenRouterCategorizer.normalizeCategory(
            rawCat = "Shopping",
            merchant = "Amazon",
            rawText = "Rs 1299.00 debited on HDFC Card ending 4821 at AMAZON. Available balance Rs 50000."
        )
        assertEquals("Shopping", normalized)
    }

    @Test
    fun smsParserDoesNotParseHourAsTwoDigitYearInDateTime() {
        val refCal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.SEPTEMBER, 10, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val extractedTs = com.example.sms.SmsParser.extractDateTime(
            "Rs 500.00 debited from A/c XX4821 on 04-Sep 14:30 at SWIGGY BANGALORE.",
            referenceTimestamp = refCal.timeInMillis
        )
        assertNotNull("Valid date-time must extract", extractedTs)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = extractedTs!! }
        assertEquals(2026, cal.get(java.util.Calendar.YEAR))
    }

    @Test
    fun instrumentResolverOmitsSharedBankSenderWhenLast4PresentAndRejectsPlainBankWord() {
        assertEquals(null, com.example.util.InstrumentResolver.extractSuffix("HDFC Bank"))
        val expense = com.example.data.ExpenseEntity(
            amount = 450.0,
            merchantOrRecipient = "Swiggy",
            accountInfo = "HDFC Card XX4821",
            sender = "VM-HDFCBK"
        )
        val drafted = com.example.util.InstrumentResolver.draftRuleFromExpense(expense)
        assertEquals("4821", drafted.last4)
        assertTrue(
            "Shared bank sender must not be added to OR-markers when last4 is present",
            drafted.getMarkerList().none { it.equals("VM-HDFCBK", ignoreCase = true) }
        )
    }

    @Test
    fun pbkdf2FallbackMatchesPlatformSecretKeyFactoryByteForByte() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        val fallback = com.example.util.DatabaseBackupHelper.pbkdf2HmacSha256Fallback("test-passphrase-123", salt, 1000, 32)
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = javax.crypto.spec.PBEKeySpec("test-passphrase-123".toCharArray(), salt, 1000, 256)
        val expected = factory.generateSecret(spec).encoded
        assertTrue("PBKDF2 fallback must match JVM PBKDF2WithHmacSHA256", expected.contentEquals(fallback))
    }

    @Test
    fun smsParserDoesNotDropDebitWithTimingFooterOrMisclassifyCardDuesWithTimestamp() {
        val debitWithFooter = "Rs 1,450.00 debited from A/c **4821 at SWIGGY. If not done by you, report within 24 hours."
        org.junit.Assert.assertFalse(com.example.sms.SmsParser.isRefundIntimationOrPending(debitWithFooter))
        val parsedDebit = com.example.sms.SmsParser.parse(debitWithFooter, "VM-HDFCBK")
        assertNotNull("Debit SMS with timing footer must not be dropped", parsedDebit)
        assertEquals(1450.0, parsedDebit!!.amount, 0.01)

        val cardBillWithTime = "Rs 8,500.00 debited from A/c XX4821 on 05-Dec at 10:15 AM for Card Dues ending 4821."
        val parsedBill = com.example.sms.SmsParser.parse(cardBillWithTime, "VM-HDFCBK")
        assertNotNull(parsedBill)
        assertEquals(com.example.data.ExpenseType.CREDIT_CARD, parsedBill!!.type)

        val marketSms = "Rs 500.00 spent at MARKET 15 on 06/12/2026"
        val marketTs = com.example.sms.SmsParser.extractDateTime(marketSms)
        assertNotNull(marketTs)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = marketTs!! }
        assertEquals(java.util.Calendar.DECEMBER, cal.get(java.util.Calendar.MONTH))
    }

    @Test
    fun recurringDetectionDropsEarliestPaidBillNotLatest() {
        val nov5 = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.NOVEMBER, 5, 10, 0, 0) }.timeInMillis
        val nov25 = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.NOVEMBER, 25, 10, 0, 0) }.timeInMillis
        val dec5 = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 5, 10, 0, 0) }.timeInMillis
        val bills = listOf(
            com.example.data.ExpenseEntity(id = 1, amount = 1500.0, merchantOrRecipient = "Tata Power", monthKey = "2026-11", isRecurring = true, timestamp = nov5),
            com.example.data.ExpenseEntity(id = 2, amount = 8000.0, merchantOrRecipient = "Tata Power", monthKey = "2026-11", isRecurring = true, timestamp = nov25),
            com.example.data.ExpenseEntity(id = 3, amount = 1500.0, merchantOrRecipient = "Tata Power", monthKey = "2026-12", isRecurring = true, timestamp = dec5)
        )
        val detected = com.example.engine.RecurringDetectionEngine.detectRecurringBills(bills, "2026-12")
        val upcoming = detected.filter { !it.isPaidThisMonth }
        assertEquals(1, upcoming.size)
        assertEquals(8000.0, upcoming.first().expectedAmount, 0.01)
        val followingMonth = com.example.engine.RecurringDetectionEngine.detectRecurringBills(bills, "2027-01")
        assertEquals(listOf(1500.0, 8000.0), followingMonth.map { it.expectedAmount })
    }
}
