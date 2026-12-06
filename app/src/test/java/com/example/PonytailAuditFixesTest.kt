package com.example

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiCoreCategorizer
import com.example.ai.OpenRouterCategorizer
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.data.MerchantRuleEntity
import com.example.engine.RecurringDetectionEngine
import com.example.engine.SpendLedger
import com.example.service.ExpenseProcessingHelper
import com.example.service.WeeklySpendDigestWorker
import com.example.util.DatabaseBackupHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PonytailAuditFixesTest {

    private lateinit var app: SpendTrackerApplication

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        app.database.expenseDao().clearAll()
        app.database.merchantRuleDao().getAllRulesSync().forEach {
            app.database.merchantRuleDao().deleteRule(it.id)
        }
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        app.getSharedPreferences("spend_tracker_anomaly_alerts", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("spend_tracker_velocity_alerts", Context.MODE_PRIVATE).edit().clear().commit()
        app.preferences.openRouterApiKey = ""
        app.preferences.monthlyBudget = 0.0
    }

    // Finding #1 & #13: Matched refund must NOT be double-deducted from monthly spend
    @Test
    fun categoryTotalsExcludeBlacklistedPurchasesAndNetUnmatchedRefunds() {
        val expenses = listOf(
            ExpenseEntity(amount = 900.0, category = "Shopping", merchantOrRecipient = "Ignored"),
            ExpenseEntity(amount = 500.0, category = "Shopping", merchantOrRecipient = "Store"),
            ExpenseEntity(amount = 50.0, category = "Refund", merchantOrRecipient = "Store")
        )
        val categories = SpendLedger.categoryBreakdown(expenses, setOf("ignored"))
        assertEquals(450.0, categories.getValue("Shopping").first, 0.001)
    }

    @Test
    fun `matched refund is deducted once not twice in SpendLedger`() = runBlocking {
        val dao = app.database.expenseDao()
        val now = System.currentTimeMillis()
        dao.insertExpense(
            ExpenseEntity(
                amount = 500.0,
                merchantOrRecipient = "Zomato",
                originalMerchant = "Zomato",
                category = "Food & Dining",
                sender = "HDFC",
                timestamp = now - 7_200_000L
            )
        )
        dao.insertExpense(
            ExpenseEntity(
                amount = 500.0,
                merchantOrRecipient = "Shell Petrol",
                originalMerchant = "Shell Petrol",
                category = "Travel & Commute",
                sender = "HDFC",
                timestamp = now - 3_600_000L
            )
        )

        val refundSms = "Dear SBI User, your A/c ending 1234 has been credited by Rs. 500.00 towards refund from Zomato."
        val refund = ExpenseProcessingHelper.processRawSms(
            context = app,
            rawText = refundSms,
            sender = "SBI",
            timestamp = now,
            smsId = 777111L
        )
        assertNotNull(refund)

        val all = dao.getAllExpensesSync()
        assertEquals(500.0, SpendLedger.summarizeNetSpend(all), 0.01)
    }

    // Finding #2 & #14: P2P refund must subtract from transfers and monthly total
    @Test
    fun `SpendLedger summarizeBreakdown subtracts P2P refunds instead of adding them`() {
        val expenses = listOf(
            ExpenseEntity(id = 1, amount = 2000.0, type = ExpenseType.P2P, merchantOrRecipient = "Rahul", category = "Transfers"),
            ExpenseEntity(id = 2, amount = 500.0, type = ExpenseType.P2P, merchantOrRecipient = "Rahul", category = "Transfers", isReversal = true)
        )
        val summary = SpendLedger.summarizeBreakdown(expenses)
        assertEquals(1500.0, summary.transfersTotal, 0.01)
        assertEquals(1500.0, summary.monthlyTotal, 0.01)
    }

    // Finding #3: Category limit SQL sum must ignore excluded and reversal rows
    @Test
    fun `getTotalForCategoryInMonthSync ignores excluded and reversal rows`() = runBlocking {
        val dao = app.database.expenseDao()
        val now = System.currentTimeMillis()
        val monthKey = ExpenseEntity.formatMonthKey(now)
        dao.insertExpense(
            ExpenseEntity(amount = 600.0, merchantOrRecipient = "Swiggy", category = "Food & Dining", sender = "A", timestamp = now - 3000)
        )
        dao.insertExpense(
            ExpenseEntity(amount = 500.0, merchantOrRecipient = "Excluded Cafe", category = "Food & Dining", sender = "B", timestamp = now - 2000, isExcluded = true)
        )
        dao.insertExpense(
            ExpenseEntity(amount = 400.0, merchantOrRecipient = "Swiggy", category = "Food & Dining", sender = "C", timestamp = now - 1000, isReversal = true)
        )

        val total = dao.getTotalForCategoryInMonthSync(monthKey, "Food & Dining") ?: 0.0
        assertEquals(600.0, total, 0.01)
    }

    // Finding #4: Two consecutive high-value spikes both fire anomaly alerts (not stuck on anomaly_0)
    @Test
    fun `consecutive high value anomalies both post alerts with real expense ids`() = runBlocking {
        app.preferences.isAnomalyAlertsEnabled = true
        val dao = app.database.expenseDao()
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val now = System.currentTimeMillis()
        // Seed normal baseline debits so trailing median is 300.0 (4x threshold = 1200.0)
        repeat(5) { idx ->
            dao.insertExpense(
                ExpenseEntity(
                    amount = 300.0,
                    merchantOrRecipient = "Baseline $idx",
                    category = "Food & Dining",
                    sender = "HDFC",
                    timestamp = now - (idx + 2) * 3_600_000L
                )
            )
        }

        val first = ExpenseProcessingHelper.processRawSms(
            context = app,
            rawText = "Rs 5000.00 debited from A/c XX4821 at APPLE STORE on 06-Dec.",
            sender = "HDFC",
            timestamp = now - 600_000L,
            smsId = 8001L
        )
        val second = ExpenseProcessingHelper.processRawSms(
            context = app,
            rawText = "Rs 6000.00 debited from A/c XX4821 at CROMA RETAIL on 06-Dec.",
            sender = "HDFC",
            timestamp = now,
            smsId = 8002L
        )
        assertNotNull(first)
        assertNotNull(second)

        val anomalyNotifications = nm.activeNotifications.filter {
            it.notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString() == "Spike"
        }
        assertEquals("Both high-value spikes must post separate notifications", 2, anomalyNotifications.size)
        assertNotEquals(anomalyNotifications[0].id, anomalyNotifications[1].id)
    }

    // Finding #5: AICore available on Pixel/Galaxy must not drop USD foreign-currency SMS
    @Test
    fun `AICore path preserves foreign currency USD SMS instead of dropping as OTHER`() = runBlocking {
        AiCoreCategorizer.testAvailabilityOverride = true
        AiCoreCategorizer.testInferenceProvider = null
        try {
            val sms = "USD 20.00 debited from Card ending 4821 at OPENAI on 06-Dec."
            val nanoParsed = AiCoreCategorizer.parseSmsTransaction(app, sms, "HDFC-CARD")
            assertNotNull("AICore parser must preserve USD SMS", nanoParsed)
            assertTrue(nanoParsed!!.isExpense)
            assertEquals("$", nanoParsed.currency)
            assertEquals(20.0, nanoParsed.amount, 0.01)

            val entity = ExpenseProcessingHelper.processRawSms(
                context = app,
                rawText = sms,
                sender = "HDFC-CARD",
                timestamp = System.currentTimeMillis(),
                smsId = 9001L,
                isBatchSync = true
            )
            assertNotNull("USD SMS must not be dropped when AICore is enabled", entity)
            assertEquals(20.0, entity!!.sourceAmount ?: 0.0, 0.01)
            assertEquals("$", entity.sourceCurrency)
            assertTrue(entity.isConversionPending)
        } finally {
            AiCoreCategorizer.testAvailabilityOverride = null
            AiCoreCategorizer.testInferenceProvider = null
        }
    }

    // Finding #6: User custom merchant rule must not be overwritten; friend HDFC transfer must not become Self
    @Test
    fun `custom merchant rule is preserved and friend bank transfer is not misclassified as Self`() = runBlocking {
        app.database.merchantRuleDao().insertRule(
            MerchantRuleEntity(
                merchantPattern = "Amazon",
                assignedCategory = "Education",
                normalizedAlias = "Amazon Textbooks",
                isRegex = false
            )
        )
        val now = System.currentTimeMillis()
        val bookPurchase = ExpenseProcessingHelper.processRawSms(
            context = app,
            rawText = "Rs 1200.00 spent on Card ending 4821 at AMAZON INDIA on 06-Dec.",
            sender = "HDFC",
            timestamp = now - 60_000L,
            smsId = 9101L
        )
        assertNotNull(bookPurchase)
        assertEquals("Education", bookPurchase!!.category)

        val friendTransfer = OpenRouterCategorizer.normalizeCategory(
            "Transfers",
            "Rahul",
            "Transferred Rs 5000 to HDFC A/c XX9999 - Rahul"
        )
        assertNotEquals("Self", friendTransfer)
    }

    // Finding #7: Recurring bill paid via Credit Card must not be dropped by RecurringDetectionEngine
    @Test
    fun `RecurringDetectionEngine keeps recurring subscriptions paid via credit card`() {
        val now = System.currentTimeMillis()
        val monthKey = ExpenseEntity.formatMonthKey(now)
        val netflix = ExpenseEntity(
            id = 10L,
            amount = 649.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Netflix",
            accountInfo = "HDFC Credit Card ••4821",
            category = "Entertainment",
            timestamp = now,
            monthKey = monthKey,
            isRecurring = true
        )
        val detected = RecurringDetectionEngine.detectRecurringBills(listOf(netflix), monthKey)
        assertEquals(1, detected.size)
        assertEquals("Netflix", detected.first().merchant)
    }

    // Finding #9: Corrupt backup missing expenses array must not mutate preferences
    @Test
    fun `restoreEncryptedBackup with missing expenses does not mutate preferences`() = runBlocking {
        app.preferences.currency = "₹"
        app.preferences.monthlyBudget = 25000.0

        val badJson = """{"version":2,"currency":"$","monthlyBudget":99999.0}"""
        val gzipped = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { it.write(badJson.toByteArray(Charsets.UTF_8)) }
            baos.toByteArray()
        }
        val passphrase = "test-passphrase-123"
        val salt = ByteArray(16) { 1 }
        val iv = ByteArray(12) { 2 }
        val key = SecretKeySpec(
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(passphrase.toCharArray(), salt, 10000, 256)).encoded,
            "AES"
        )
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        val payload = DatabaseBackupHelper.MAGIC_HEADER + salt + iv + cipher.doFinal(gzipped)

        val result = DatabaseBackupHelper.restoreEncryptedBackup(
            inputStream = ByteArrayInputStream(payload),
            passphrase = passphrase,
            dao = app.database.expenseDao(),
            preferences = app.preferences
        )
        assertTrue(result.isFailure)
        assertEquals("₹", app.preferences.currency)
        assertEquals(25000.0, app.preferences.monthlyBudget, 0.01)
    }

    // Finding #11: Past-month expense must not trigger current-month velocity pacing alert
    @Test
    fun `checkVelocityPacingAlert skips non-current-month expenses`() = runBlocking {
        app.preferences.monthlyBudget = 10000.0
        val dao = app.database.expenseDao()
        val oldTs = 1700000000000L // Nov 2023
        val oldExp = ExpenseEntity(
            amount = 9500.0,
            merchantOrRecipient = "Old Shop",
            category = "Shopping",
            sender = "HDFC",
            timestamp = oldTs
        )
        dao.insertExpense(oldExp)

        ExpenseProcessingHelper.checkVelocityPacingAlert(app, oldExp)

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val velocityAlerts = nm.activeNotifications.filter {
            it.notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString() == "Velocity"
        }
        assertTrue("Past-month expense must not fire velocity alert", velocityAlerts.isEmpty())
    }

    // Finding #16: Weekly digest notification ID must not collide with anomaly range 6000..6999
    @Test
    fun `weekly digest notification ID is outside anomaly notification range`() {
        assertFalse(WeeklySpendDigestWorker.NOTIF_ID_WEEKLY_DIGEST in 6000..6999)
    }

    // Pass-2 #2: Card nickname containing "Credit Card" must NOT be treated as a Credit Card Bill in ViewModel
    @Test
    fun `ExpenseViewModel isCreditCard does not misclassify regular spend on named Credit Card`() {
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val cardSpend = ExpenseEntity(
            amount = 1000.0,
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Swiggy",
            accountInfo = "HDFC Millennia Credit Card ••4821",
            category = "Food & Dining"
        )
        assertFalse("Merchant spend on a Credit Card must not be treated as a CC bill", vm.isCreditCard(cardSpend))
        assertTrue(vm.isMerchantSpend(cardSpend))
    }

    // Pass-2 #3: Bank SMS footer containing "yourself" must NOT be misclassified as Self Transfer
    @Test
    fun `SmsParser does not classify SMS containing yourself as Self Transfer`() {
        val sms = "Rs 1,250.00 spent on HDFC Card ending 4821 at SWIGGY on 06-Dec. If not done by yourself, report immediately."
        val parsed = com.example.sms.SmsParser.parse(sms, "HDFC")
        assertNotNull(parsed)
        assertEquals(ExpenseType.MERCHANT, parsed!!.type)
        assertNotEquals("Self", parsed.category)
        assertTrue(parsed.title.contains("Swiggy", ignoreCase = true))
    }

    // Pass-2 #4: Parsing a February date on March 31 must land in February, not roll over to March
    @Test
    fun `SmsParser extractDateTime on March 31 parses 15-Feb into February`() {
        val march31 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MARCH, 31, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val parsedTs = com.example.sms.SmsParser.extractDateTime("Rs 500 debited on 15-Feb at Swiggy", march31)
        assertNotNull(parsedTs)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = parsedTs!! }
        assertEquals(java.util.Calendar.FEBRUARY, cal.get(java.util.Calendar.MONTH))
        assertEquals(15, cal.get(java.util.Calendar.DAY_OF_MONTH))
    }

    // Pass-2 #5: Instrument filter must NOT pull in blank-account Cash/Manual entries
    @Test
    fun `InstrumentResolver matchesInstrument ignores blank accountInfo when filtering by a card`() {
        val cashExpense = ExpenseEntity(
            amount = 200.0,
            merchantOrRecipient = "Chai Stall",
            accountInfo = "",
            category = "Food & Dining"
        )
        assertFalse(
            com.example.util.InstrumentResolver.matchesInstrument(
                expense = cashExpense,
                selectedAccount = "HDFC Card ••4821"
            )
        )
    }

    // Pass-2 #6: Card product detection must NOT match "ace" inside "Palace" or "Facebook"
    @Test
    fun `InstrumentResolver detectCardProduct does not match ace inside Palace or Facebook`() {
        assertEquals(
            null,
            com.example.util.InstrumentResolver.detectCardProduct("Rs 2,500 spent on HDFC Card ending 4821 at GRAND PALACE HOTEL")
        )
        assertEquals(
            null,
            com.example.util.InstrumentResolver.detectCardProduct("Rs 500 spent on Card ending 4821 at FACEBOOK ADS")
        )
        assertEquals(
            "ACE",
            com.example.util.InstrumentResolver.detectCardProduct("Rs 500 spent on Axis ACE Credit Card ending 4821 at Swiggy")
        )
    }

    // Pass-2 #8: Date group header must exclude category="Self" even if type=MERCHANT
    @Test
    fun `groupExpensesByDate excludes Self category rows even when type is MERCHANT`() {
        val now = System.currentTimeMillis()
        val normal = ExpenseEntity(id = 1, amount = 400.0, type = ExpenseType.MERCHANT, merchantOrRecipient = "Swiggy", category = "Food & Dining", timestamp = now)
        val selfByCat = ExpenseEntity(id = 2, amount = 5000.0, type = ExpenseType.MERCHANT, merchantOrRecipient = "Own Bank", category = "Self", timestamp = now)
        val groups = com.example.ui.components.groupExpensesByDate(listOf(normal, selfByCat)) { false }
        assertEquals(1, groups.size)
        assertEquals(400.0, groups.first().netSpend, 0.01)
    }

    // Pass-3 #2: In-flight vault passphrases live on ViewModel so SAF picker survives rotation
    @Test
    fun `ExpenseViewModel holds in-flight vault passphrases in memory`() {
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        vm.pendingBackupPassphrase = "vault-export-pass"
        vm.pendingRestorePassphrase = "vault-restore-pass"
        assertEquals("vault-export-pass", vm.pendingBackupPassphrase)
        assertEquals("vault-restore-pass", vm.pendingRestorePassphrase)
    }

    // Pass-3 #3: FileProvider must not expose internal files/ directory (only cache exports/)
    @Test
    fun `file_paths xml does not expose internal files directory`() {
        val parser = app.resources.getXml(R.xml.file_paths)
        val tags = mutableListOf<String>()
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
                tags.add(parser.name)
            }
            event = parser.next()
        }
        assertTrue("Expected cache-path for exports", tags.contains("cache-path"))
        assertFalse("FileProvider must not expose internal files-path", tags.contains("files-path"))
    }

    // Tech-debt #3 & #5: Repository owns assignCategory/addManualExpense & SpendLedger lambda overload matches
    @Test
    fun `ExpenseRepository owns manual add and category assignment and SpendLedger predicate matches`() = runBlocking {
        val inserted = app.repository.addManualExpense(
            amount = 750.0,
            merchant = "Blue Tokai",
            category = "Uncategorized",
            type = ExpenseType.MERCHANT,
            accountInfo = "Cash"
        )
        assertTrue(inserted.id > 0L)

        val matched = app.repository.assignCategory(
            expenseId = inserted.id,
            category = "Food & Dining",
            alias = "Blue Tokai Coffee",
            saveAsRule = true
        )
        assertEquals("Blue Tokai", matched)

        val updated = app.database.expenseDao().getExpenseById(inserted.id)
        assertNotNull(updated)
        assertEquals("Food & Dining", updated!!.category)
        assertEquals("Blue Tokai Coffee", updated.merchantOrRecipient)

        val sumWithLambda = SpendLedger.summarizeNetSpend(listOf(updated)) { it.contains("ignored", ignoreCase = true) }
        assertEquals(750.0, sumWithLambda, 0.01)
    }
}
