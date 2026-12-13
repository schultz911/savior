package com.example

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.data.AppDatabase
import com.example.data.ExpenseEntity
import com.example.data.InstrumentRuleEntity
import com.example.engine.SpendLedger
import com.example.ui.AmountRange
import com.example.ui.ExpenseFilter
import com.example.ui.ExpenseViewModel
import com.example.ui.components.groupExpensesByDate
import com.example.ui.components.velocityAxisCeiling
import com.example.util.InstrumentResolver
import com.example.service.ExpenseProcessingHelper
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.LooperMode
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class ProductionAuditFixesTest {
    @Test fun unconfirmedCloudRefundDoesNotEraseLocalDebit() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val prevKey = app.preferences.openRouterApiKey
        try {
            app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("key_openrouter_api_key", "sk-or-test-key").apply()
            ExpenseProcessingHelper.cloudParserOverride = { raw, _, _, _ ->
                com.example.ai.AiParsedTransaction(
                    classification = "REFUND", isExpense = false, isRefund = true,
                    type = com.example.data.ExpenseType.MERCHANT, amount = 620.0, currency = "₹",
                    merchant = "Swiggy", accountInfo = "", category = "Refund",
                    isAiClassified = true, rawText = raw
                )
            }
            val result = ExpenseProcessingHelper.processRawSms(
                app, "Debited Rs 620.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 06-Dec.",
                "VM-HDFCBK", System.currentTimeMillis(), 77665544L, true
            )
            assertNotNull(result)
            assertFalse(result!!.isRefundOrReversal)
            assertEquals(620.0, result.amount, 0.0)
        } finally {
            ExpenseProcessingHelper.cloudParserOverride = null
            app.preferences.openRouterApiKey = prevKey
        }
    }

    @Test fun smsAdmissionRejectsPersonalIncomingAndUnsettledMessages() {
        val parser = com.example.sms.SmsParser
        assertTrue(!parser.isCandidateFinancialSms("I paid INR 500 for the tickets. Ref 12345. See you later", "9876543210"))
        for (body in listOf(
            "A/c XX1234 credited INR 500.00 via UPI from Amit. Ref 52345678",
            "Your A/c XX1234 credited by INR 700 via IMPS from Sam.",
            "You have received INR 300 via UPI to A/c XX0022 from Sam.",
            "Transaction of Rs.900 on your card ending 4321 was declined.",
            "Your UPI Autopay mandate for INR 850.00 will be debited tomorrow.",
            "Your payment of Rs 500 at Shop failed. No amount was debited.",
            "Your one-time code is 000000 for a payment of INR 500 on card XX2222.",
            "Your INR 99 refund from METRO has not been credited to your A/c XX1234.",
            "INR 100 debited at METRO. Payment failed, reversal pending.",
            "HDFC Bank: Rs 500 to be debited on 15/12/2026 from A/c XX1234 for Netflix.",
            "Your credit card XX1234 payment of INR 1200 is due tomorrow",
            "Your card XX1234 payment of INR 1200 is due in 2 days.",
            "Your card XX1234 payment of INR 1200 is overdue.",
            "Payment of INR 1500 from A/c XX1234 is pending approval.",
            "HDFC Bank: UPI mandate for INR 5000 created successfully for Netflix on account XX1234.",
            "Your card XX1234 payment of INR 500 has been cancelled.",
            "Your UPI payment of INR 500 was cancelled. Your A/c XX1234 will not be debited.",
            "Your UPI payment of INR 500 was canceled. Your A/c XX1234 will not be charged.",
            "Your UPI payment of INR 500 was cancelled. Your A/c XX1234 will not be deducted.",
            "Your INR 99 refund from METRO will not be credited to your A/c XX1234.",
            "INR 500 will not be refunded to your card XX1234.",
            "Payment of INR 500 for Metro was rejected on card XX1234.",
            "Your payment of INR 1000 could not be processed on card XX1234.",
            "Card payment of INR 900 not authorized on card XX1234.",
            "Your payment of INR 500 has not been debited from A/c XX1234",
            "INR 1000 will be paid to Metro from A/c XX1234 tomorrow.",
            "Reversal of INR 500 on card XX1234 was declined.",
            "Your payment of INR 1000 failed. Reversal of INR 1000 on card XX1234 has been initiated.",
            "Refund of INR 100 from METRO is yet to be credited to your A/c XX2222.",
            "Your credit card ending 1234 bill of Rs.4000 is due on 12 Dec."
        )) {
            assertTrue(body, !parser.isCandidateFinancialSms(body, "VM-HDFCBK"))
            assertNull(body, parser.parse(body, "VM-HDFCBK"))
        }
    }

    @Test fun credentialsStayOutOfCloudAndLedger() = runBlocking {
        val parser = com.example.sms.SmsParser
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val previous = app.preferences.openRouterApiKey
        try {
            app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("key_openrouter_api_key", "sk-or-test-key").apply()
            assertTrue(app.preferences.openRouterApiKey.isNotBlank())
            var calls = 0
            ExpenseProcessingHelper.cloudParserOverride = { _, _, _, _ -> calls++; null }
            for (sms in listOf(
                "Your one-time PIN is 000000 for payment of INR 500 on card XX1234.",
                "000000 is your code for payment of INR 500 on card XX1234.",
                "Use 000000 for payment of INR 500. Do not share it with anyone.",
                "Verification number 000000 for payment of INR 800 on card XX8888.",
                "For payment of INR 800 at Metro on card XX8888, enter 000000.",
                "Your transaction code is 000000 for payment of INR 500 on card XX1234.",
                "Use 000000 to authorize payment of INR 500 on card XX1234. Do not share this code."
            )) {
                assertTrue(parser.isSensitiveSms(sms))
                assertNull(parser.parse(sms, "VM-HDFCBK"))
                assertNull(ExpenseProcessingHelper.processRawSms(app, sms, "VM-HDFCBK", isBatchSync = true))
            }
            assertEquals(0, calls)
        } finally {
            ExpenseProcessingHelper.cloudParserOverride = null
            app.preferences.openRouterApiKey = previous
        }
    }

    @Test fun confirmedReversalAndConditionalAdviceHaveDifferentEffects() {
        val parser = com.example.sms.SmsParser
        val debit = "INR 300 debited at METRO from A/c XX2222"
        for (suffix in listOf(" has been reversed.", ". The transaction has been reversed.")) {
            val reversal = requireNotNull(parser.parse(debit + suffix, "HDFC"))
            assertTrue(reversal.isRefund)
            assertEquals(300.0, reversal.amount, 0.0)
        }
        assertNull(parser.parse("$debit and INR 100 debited at SHOP have been reversed.", "HDFC"))
        val sms = "$debit. If payment failed, refund will be credited in 3 days."
        assertTrue(parser.isCandidateFinancialSms(sms, "VM-HDFCBK"))
        val purchase = requireNotNull(parser.parse(sms, "HDFC"))
        assertTrue(purchase.isExpense)
        assertEquals(300.0, purchase.amount, 0.0)
        assertEquals(sms, purchase.rawText)
        val advice = "$debit. If payment failed, money will be credited to your account in 3 days."
        assertEquals(purchase.copy(rawText = advice), parser.parse(advice, "HDFC"))
        val withContact = "$sms Call us at 1900."
        assertEquals(purchase.copy(rawText = withContact), parser.parse(withContact, "HDFC"))
    }

    @Test fun provisionalDeletionSpansMidnightUnlessEitherMonthWasReset() {
        val time = java.time.Instant.parse("2026-04-30T23:59:58Z").toEpochMilli()
        val row = ExpenseEntity(rawBody = "INR 300 debited at METRO", amount = 300.0,
            sender = "BANK", timestamp = time, monthKey = "2026-04")
        val inbox = row.copy(smsId = 42, timestamp = time + 5000, monthKey = "2026-05", portableId = "new")
        val deletion = com.example.data.LedgerDeletion.forRow(row, true, time + 1000)
        assertEquals(deletion, com.example.data.LedgerDeletion.provisionalMatch(inbox, listOf(deletion)))
        for (month in listOf(row.monthKey, inbox.monthKey)) {
            val reset = com.example.data.LedgerDeletion.reset(month, time + 6000)
            assertNull(com.example.data.LedgerDeletion.provisionalMatch(inbox, listOf(deletion, reset)))
        }
    }

    @Test fun refundAmountComesFromSettledClause() {
        val sms = "A/c XX2222 debited INR 300 at ABC. Refund of INR 75 credited to your A/c."
        val refund = requireNotNull(com.example.sms.SmsParser.parse(sms, "HDFC"))
        assertTrue(refund.isRefund)
        assertEquals(75.0, refund.amount, 0.0)
        assertTrue(!ExpenseProcessingHelper.isValidAiAmount(300.0, sms))
        assertTrue(ExpenseProcessingHelper.isValidAiAmount(75.0, sms))
    }

    @Test fun boundarySpendStaysInRecordedMonthAfterTravel() {
        val original = java.util.TimeZone.getDefault()
        try {
            val row = ExpenseEntity(amount = 500.0, timestamp = java.time.Instant.parse("2026-04-30T18:45:00Z").toEpochMilli(),
                monthKey = "2026-05")
            for (zone in listOf("Asia/Kolkata", "UTC")) {
                java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(zone))
                val data = com.example.engine.LedgerAnalyticsCalculator.computeDailyBurnDown(
                    listOf(row), 5000.0, emptySet(), "2026-05", "2026-05",
                    java.time.Instant.parse("2026-05-02T12:00:00Z").toEpochMilli())
                assertEquals(500.0, data.currentCumulativeSpend, 0.0)
            }
        } finally { java.util.TimeZone.setDefault(original) }
    }

    @Test fun onlyUnresolvedBroadcastDeletionsCanClaimALaterInboxTime() {
        val row = ExpenseEntity(amount = 30.0, rawBody = "INR 30 spent at Shop", sender = "BANK", timestamp = 100000)
        val event = com.example.data.LedgerDeletion.forRow(row, true, 120000)
        val inbox = row.copy(smsId = 42, timestamp = 105000, portableId = "new")
        fun match(vararg events: com.example.data.LedgerDeletion) =
            com.example.data.LedgerDeletion.provisionalMatch(inbox, events.toList())
        assertEquals(event, match(event))
        assertNull(match(event, event.copy(key = "other")))
        assertNull(match(event.copy(smsTimestamp = row.timestamp)))
        assertNull(match(event, com.example.data.LedgerDeletion.reset(row.monthKey, 140000)))
    }

    @Test fun principalDebitSurvivesFeeSecurityInstructionsAndMerchantPrefixes() {
        val parser = com.example.sms.SmsParser
        val fee = "INR 5 charged as a fee. INR 1500 debited from your A/c XX1234 at Shop."
        assertTrue(ExpenseProcessingHelper.isValidAiAmount(1500.0, fee))
        val debit = "Your A/c XX1234 debited for INR 500 via UPI to Metro. Ref 1234. If not you, please send STOP to 55555."
        assertTrue(parser.isCandidateFinancialSms(debit, "VM-HDFCBK"))
        assertEquals(500.0, parser.parse(debit)!!.amount, 0.0)
        for (payee in listOf("Credit Suisse", "CreditBee", "CRED")) {
            val row = parser.parse("INR 900 debited from HDFC a/c XX1234 paid to $payee.")!!
            assertEquals(payee == "CRED", row.type == com.example.data.ExpenseType.CREDIT_CARD)
        }
    }

    @Test fun categoryChangesPreserveLegacyCreditsAndRejectStaleSettlements() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val row = ExpenseEntity(amount = 500.0, category = "Refund", merchantOrRecipient = "Metro")
        val id = dao.insertExpense(row)
        val other = dao.insertExpense(ExpenseEntity(amount = 200.0, category = "Reimbursement", merchantOrRecipient = "Metro"))
        app.repository.assignCategory(id, "Shopping")
        assertEquals(-500.0, dao.getExpenseById(id)!!.effectiveSpendAmount, 0.0)
        assertEquals(-200.0, dao.getExpenseById(other)!!.effectiveSpendAmount, 0.0)
        val purchase = ExpenseEntity(amount = 1000.0)
        val reviewed = dao.getExpenseById(dao.insertExpense(purchase))!!
        dao.insertExpense(ExpenseEntity(amount = 150.0, refundPurchaseId = purchase.portableId, isReversal = true, isExcluded = true))
        assertNull(app.repository.setRefundedAmount(reviewed, 100.0, 0.0))
        dao.setRefundedAmount(reviewed.id, 150.0)
        assertNull(app.repository.setRefundedAmount(reviewed, 200.0, 150.0))
        assertEquals(150.0, dao.getExpenseById(reviewed.id)!!.refundedAmount, 0.0)
    }

    @Test fun liveInboxIdentityAndFallbackSurviveDeletionAndRescan() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val sender = "VM-HDFCBK"
        val body = "Rs 450.00 debited from A/c **1234 on 06-Sep at Swiggy."
        var secondDelivered = false
        val provider = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: android.net.Uri): String? = null
            override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
            override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun delete(uri: android.net.Uri, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun query(uri: android.net.Uri, projection: Array<out String>?, selection: String?,
                selectionArgs: Array<out String>?, sortOrder: String?) =
                android.database.MatrixCursor(arrayOf("_id", "body", "date", "date_sent")).apply {
                    addRow(arrayOf<Any>(21L, body, 3000L, 1000L))
                    if (secondDelivered) addRow(arrayOf<Any>(22L, body, 8000L, 7000L))
                }
        }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("sms", provider)
        val receiver = com.example.receiver.SmsReceiver()
        assertNull(receiver.resolveInboxMatch(app, sender, body, 7000L))
        secondDelivered = true
        assertEquals(22L, receiver.resolveInboxMatch(app, sender, body, 7000L)!!.id)
        val match = receiver.resolveInboxMatch(app, sender, body, 1000L)!!
        assertEquals(3000L, match.timestamp)
        val ai = com.example.ai.AiCoreCategorizer
        try {
            ai.testAvailabilityOverride = true
            val row = ExpenseProcessingHelper.processRawSms(app, body, sender, match.timestamp, match.id, true)!!
            assertEquals("Local rules", com.example.ai.CloudRetryControl.lastParser.value)
            app.repository.deleteExpenses(listOf(row.id))
            assertNull(ExpenseProcessingHelper.processRawSms(app, body, sender, 3000L, 21L, true))
            assertTrue(app.database.expenseDao().getAllExpensesSync().isEmpty())
        } finally {
            ai.testAvailabilityOverride = null
        }
    }

    @Test fun collidingCategoryNamesHaveIndependentNotifications() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val alerts = com.example.service.SpendAlertManager
        alerts.createNotificationChannels(app)
        for (name in listOf("Aa", "BB")) alerts.checkAndNotifyCategoryLimit(app, name, 100.0, 100.0, "₹")
        val manager = app.getSystemService(android.app.NotificationManager::class.java)
        val posts = manager.activeNotifications.filter { it.tag in listOf("aa", "bb") }
        assertEquals(2, posts.size)
        assertEquals(2, posts.map { it.notification.contentIntent }.distinct().size)
    }

    @Test fun personalRequestsAndIncidentalFeesCannotBecomePurchases() {
        val parser = com.example.sms.SmsParser
        for (body in listOf("Can you send ₹200 via UPI for lunch?", "Please pay me ₹50 via UPI", "Lunch ₹200 via UPI", "I paid ₹200 by card for lunch")) {
            assertTrue(!parser.isCandidateFinancialSms(body, "9876543210"))
        }
        val debit = "100 INR debited at Metro. Fee INR 5"
        assertEquals(100.0, parser.parse(debit)!!.amount, 0.0)
        assertEquals(100.0, parser.parse("100 INR debited at Metro. INR 5 fee")!!.amount, 0.0)
        assertTrue(ExpenseProcessingHelper.isValidAiAmount(100.0, debit))
        assertTrue(!ExpenseProcessingHelper.isValidAiAmount(5.0, debit))
        listOf("Merchant / Payee", "Transfer Recipient", "Refund / Reversal").forEach {
            assertTrue(!ExpenseEntity.canAutoTag(it))
        }
    }

    @Test fun duplicateToleranceIsRelativeToIncomingCharge() {
        var primary = ExpenseEntity(id = 1, amount = 100.0, merchantOrRecipient = "Metro", timestamp = 1)
        fun match(amount: Double) = SpendLedger.duplicateMatch(primary, primary.copy(id = 2, amount = amount), "₹", emptySet())
        assertTrue(match(80.0) && match(120.0))
        assertTrue(!match(79.99) && !match(120.01) && !match(125.0))
        primary = primary.copy(amount = 3.0)
        assertTrue(!match(2.39) && match(2.40) && match(3.60) && !match(3.61))
    }

    @Test fun accountIdentityAndMarkerMatchingSurviveIncidentalWordsAndCacheCapacity() {
        val rule = InstrumentRuleEntity(bankName = "HDFC", cardOrAccountName = "Savings Account", last4 = "1234")
        for (body in listOf("UPI: A/c XX1234 debited by INR 90", "A/c XX1234 credited with INR 90")) {
            assertEquals(rule, InstrumentResolver.findMatchingRule("A/c ••1234", body, "VM-HDFCBK", listOf(rule)))
        }
        repeat(260) { index ->
            val marker = InstrumentRuleEntity(markers = "Z$index[AB]")
            assertEquals(marker, InstrumentResolver.findMatchingRule("", "Z${index}A", rules = listOf(marker)))
        }
    }

    @Test fun staleEraseAndReconcileCannotMutateNewLedgerState() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val bill = ExpenseEntity(amount = 850.0, merchantOrRecipient = "Metro", isRecurring = true,
            timestamp = 1000, monthKey = "2026-11", currency = app.preferences.currency)
        val billId = dao.insertExpense(bill)
        val draft = bill.copy(isRecurring = false, timestamp = 2000, monthKey = "2026-12", portableId = "payment")
        val payment = draft.copy(id = dao.insertExpense(draft))
        assertTrue(!app.repository.clearAll(setOf(bill.portableId)))
        assertEquals(2, dao.getAllExpensesSync().size)
        assertTrue(dao.getLedgerDeletions().isEmpty())
        dao.applyRefund(payment.id, 800.0)
        assertTrue(!app.repository.reconcileRecurringBill(billId, payment, false))
        assertTrue(app.repository.reconcileRecurringBill(billId, dao.getExpenseById(payment.id)!!, false))
        dao.updateIsRecurring(payment.id, false)
        assertNull(dao.getExpenseById(payment.id)!!.reconciledBillId)
        assertTrue(app.repository.clearAll(setOf(bill.portableId, payment.portableId)))
    }


    @Test fun failedSecureStorageNeverCreatesPlaintextKey() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        app.preferences.openRouterApiKey = "synthetic-test-key"
        val prefs = app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
        assertTrue(!prefs.contains("key_openrouter_api_key"))
        app.preferences.openRouterApiKey = ""
    }

    @Test fun pendingRestoreGuardsNewSettingsWrites() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val before = app.preferences.vaultSettings()
        app.preferences.markRestorePending()
        try {
            vm.updateTargets(98765.0, 100.0, 200.0)
            vm.setCategoryLimit("Groceries", 345.0)
            vm.blacklistMerchant("Synthetic Market")
            assertEquals(before, app.preferences.vaultSettings())
            assertEquals(com.example.ui.ExpenseViewModel.FeedbackAction.RESTORE, vm.actionError.value?.action)
        } finally {
            app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().remove("restore_pending").apply()
        }
    }

    @LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
    @Test fun tinyConvertedLimitRequiresManualEntry() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        app.preferences.currency = "₹"
        app.preferences.setCategoryLimit("Groceries", 0.10)
        val date = com.example.util.Formatters.formatIsoDate(System.currentTimeMillis())
        app.getSharedPreferences("reference_exchange_rates", android.content.Context.MODE_PRIVATE)
            .edit().putLong("$date/INR/USD", 0.012.toBits()).apply()
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val completion = CompletableFuture<String?>()
        vm.updateCurrency("$", null, { true }) { completion.complete(it) }
        val error = completion.get(10, TimeUnit.SECONDS)
        assertNotNull("The conversion unexpectedly succeeded", error)
        assertTrue(error!!.contains("rounds to zero"))
        assertEquals("₹", app.preferences.currency)
        assertEquals(0.10, app.preferences.getCategoryLimit("Groceries"), 0.0)
    }

    @Test fun currencyWriteRequiresAnActiveDraftAndNoInactiveLimits() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val original = app.preferences.currency
        val amounts = listOf(500.0, 300.0, 100.0)
        app.preferences.setCategoryLimit("Self", 500.0)
        var error: String? = null
        vm.updateCurrency("$", amounts, { true }) { error = it }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(error.orEmpty().contains("Self"))
        app.preferences.setCategoryLimit("Self", 0.0)
        vm.updateCurrency("$", amounts, { false }) { throw AssertionError("Discarded draft completed") }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(original, app.preferences.currency)
    }

    @Test fun deletedForeignCreditUsesPurchaseRateOnRestore() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val purchase = ExpenseEntity(amount = 8000.0, sourceAmount = 100.0, sourceCurrency = "$",
            refundedAmount = 1600.0, sourceRefundedAmount = 20.0)
        val credit = ExpenseEntity(amount = 1500.0, sourceAmount = 20.0, sourceCurrency = "$",
            isReversal = true, isExcluded = true, refundPurchaseId = purchase.portableId)
        val ids = dao.insertExpenses(listOf(purchase, credit))
        val stream = java.io.ByteArrayOutputStream()
        val helper = com.example.util.DatabaseBackupHelper
        helper.createEncryptedBackup(dao, app.preferences, "test-password", stream).getOrThrow()
        dao.deleteExpensesByIds(ids)
        dao.saveLedgerDeletions(listOf(com.example.data.LedgerDeletion.forRow(credit, true, System.currentTimeMillis())))
        helper.restoreEncryptedBackup(stream.toByteArray().inputStream(), "test-password", dao, app.preferences).getOrThrow()
        val restored = dao.getExpenseByPortableId(purchase.portableId)!!
        assertEquals(0.0, restored.refundedAmount, 0.0)
        assertEquals(0.0, restored.sourceRefundedAmount!!, 0.0)
    }

    @Test fun restoringSnapshotKeepsManualCollisionsAndUnchangedRulePriority() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val rules = app.database.merchantRuleDao()
        val row = ExpenseEntity(amount = 800.0, sender = "Manual", merchantOrRecipient = "Metro", timestamp = 1000)
        val oldId = dao.insertExpense(row)
        rules.insertRule(com.example.data.MerchantRuleEntity(merchantPattern = "Metro", assignedCategory = "Travel", createdAt = 1))
        val bytes = java.io.ByteArrayOutputStream()
        val helper = com.example.util.DatabaseBackupHelper
        helper.createEncryptedBackup(dao, app.preferences, "test-password", bytes, rules).getOrThrow()
        dao.deleteExpensesByIds(listOf(oldId))
        dao.insertExpense(row.copy(portableId = "another", merchantOrRecipient = "Cinema"))
        rules.insertRule(com.example.data.MerchantRuleEntity(merchantPattern = "Metro West", assignedCategory = "Food", createdAt = 2))
        assertEquals(1, helper.restoreEncryptedBackup(bytes.toByteArray().inputStream(), "test-password", dao,
            app.preferences, rules, preserveDeviceSmsIds = true).getOrThrow())
        assertEquals("Food", rules.getAllRulesSync().first().assignedCategory)
        assertEquals(2, dao.manualEntriesAt(1000).map { it.smsId }.distinct().size)
    }

    @Test fun existingPendingManualCanConvertToSameTimeAmount() = runBlocking {
        val dao = (RuntimeEnvironment.getApplication() as SpendTrackerApplication).database.expenseDao()
        dao.insertExpense(ExpenseEntity(amount = 800.0, timestamp = 1000, sender = "Manual"))
        val id = dao.insertExpense(ExpenseEntity(amount = 0.0, timestamp = 1000, sender = "Manual",
            currency = "₹", sourceCurrency = "USD", sourceAmount = 10.0, sourceRefundedAmount = 0.0))
        assertEquals(1, dao.updateConversion(id, "₹", 0.0, 0.0, 10.0, "USD", 0.0,
            "₹", 800.0, 0.0, 10.0, "USD", 0.0))
        assertEquals(2, dao.manualEntriesAt(1000).count { it.amount == 800.0 })
    }

    @Test fun deletingAutoTagPreservesIndependentCategoryOnly() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val id = app.database.expenseDao().insertExpense(ExpenseEntity(amount = 100.0, merchantOrRecipient = "Metro"))
        app.repository.assignCategory(id, "Travel")
        app.repository.deleteMerchantRule(app.database.merchantRuleDao().getAllRulesSync().single().id)
        assertNull(app.preferences.getMerchantCategory("Metro"))
        app.preferences.saveMerchantCategory("Metro", "Food")
        app.repository.assignCategory(id, "Travel")
        app.repository.deleteMerchantRule(app.database.merchantRuleDao().getAllRulesSync().single().id)
        assertEquals("Food", app.preferences.getMerchantCategory("Metro"))
    }

    @Test fun refundMatchesCurrencyAliasesButNotOtherCurrencies() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val parent = ExpenseEntity(amount = 100.0, currency = "US$", merchantOrRecipient = "Metro", timestamp = 100)
        dao.insertExpenses(listOf(parent, parent.copy(currency = "CA$", timestamp = 101, portableId = "cad")))
        val refund = com.example.sms.ParsedSms(50.0, "$", com.example.data.ExpenseType.MERCHANT,
            "Metro", "", "Refund", false, "Refund USD 50 at Metro", isRefund = true)
        assertEquals(parent.portableId, ExpenseProcessingHelper.handleRefund(app, refund, "BANK", 1000, 21, true)?.refundPurchaseId)
    }

    @Test fun successfulRefundUpdatesLastParserOnlyOnce() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val refund = com.example.sms.ParsedSms(50.0, "₹", com.example.data.ExpenseType.MERCHANT,
            "Metro", "", "Refund", false, "Refund INR 50 at Metro", isRefund = true)
        assertNotNull(ExpenseProcessingHelper.handleRefund(app, refund, "BANK", 1000, 21, true, parserName = "OpenRouter"))
        assertNull(ExpenseProcessingHelper.handleRefund(app, refund, "BANK", 1000, 21, true))
        assertEquals("OpenRouter", com.example.ai.CloudRetryControl.lastParser.value)
    }

    @LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
    @Test fun failedEditsKeepStoredValuesAndNeverReportSuccess() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = ExpenseViewModel(app, app.repository, app.preferences)
        val db = app.database
        val dao = db.expenseDao()
        val id = dao.insertExpense(ExpenseEntity(merchantOrRecipient = "Test", amount = 100.0))
        val before = dao.getExpenseById(id)!!
        val merchant = db.merchantRuleDao().insertRule(
            com.example.data.MerchantRuleEntity(merchantPattern = "Train", assignedCategory = "Travel")
        )
        val instrument = db.instrumentRuleDao().insertInstrument(InstrumentRuleEntity(last4 = "1234"))
        val sql = db.openHelper.writableDatabase
        suspend fun rejected(action: ExpenseViewModel.FeedbackAction, edit: () -> Unit) {
            edit()
            val error = withTimeout(10_000) { vm.actionError.filterNotNull().first() }
            assertEquals(action, error.action)
            assertNull(vm.syncFeedback.value)
            vm.dismissActionError(error)
        }
        val failures = mapOf("expenses" to "UPDATE", "merchant_rules" to "DELETE", "instrument_rules" to "DELETE")
        try {
            failures.forEach { (table, change) ->
                sql.execSQL("CREATE TRIGGER abort_$table BEFORE $change ON $table BEGIN SELECT RAISE(ABORT, 'edit failed'); END")
            }
            val edit = ExpenseViewModel.FeedbackAction.EDIT_TRANSACTION
            rejected(ExpenseViewModel.FeedbackAction.REFUND) { vm.updateRefundSettlement(before, 10.0, 0.0) }
            rejected(edit) { vm.toggleRecurring(id, true) }
            rejected(edit) { vm.assignCategory(id, "Travel", saveAsRule = false) }
            rejected(edit) { vm.updateMerchantName(id, "Test 2") }
            rejected(edit) { vm.toggleExcludeExpense(id, true) }
            rejected(ExpenseViewModel.FeedbackAction.EDIT_RULE) { vm.deleteMerchantRule(merchant) }
            rejected(ExpenseViewModel.FeedbackAction.EDIT_RULE) { vm.deleteInstrumentRule(instrument) }
            assertEquals(before, dao.getExpenseById(id))
            assertTrue(db.merchantRuleDao().getAllRulesSync().any { it.id == merchant })
            assertTrue(db.instrumentRuleDao().getAllInstruments().first().any { it.id == instrument })
        } finally {
            failures.keys.forEach { sql.execSQL("DROP TRIGGER IF EXISTS abort_$it") }
        }
        vm.updateMerchantName(id, "Test 2")
        withTimeout(10_000) { vm.syncFeedback.filterNotNull().first() }
        assertEquals("Test 2", dao.getExpenseById(id)?.merchantOrRecipient)
        assertNull(vm.actionError.value)
    }

    @LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
    @Test fun failedDeletesReportRollbackWithoutOfferingUndo() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = ExpenseViewModel(app, app.repository, app.preferences)
        val dao = app.database.expenseDao()
        val row = ExpenseEntity(merchantOrRecipient = "Test", amount = 12.0)
        val id = dao.insertExpense(row)
        suspend fun checkFailure(action: ExpenseViewModel.FeedbackAction) {
            val error = withTimeout(10_000) { vm.actionError.filterNotNull().first() }
            assertEquals(action, error.action)
            assertNull(error.retryUndo)
            assertNull(vm.syncFeedback.value)
            assertNotNull(dao.getExpenseById(id))
            assertTrue(dao.getLedgerDeletions().none { it.key == row.portableId })
            vm.dismissActionError(error)
        }
        val db = app.database.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER abort_delete BEFORE DELETE ON expenses BEGIN SELECT RAISE(ABORT, 'delete failed'); END")
        try {
            vm.deleteExpenses(listOf(id)) { throw AssertionError("Deletion callback after rollback") }
            checkFailure(ExpenseViewModel.FeedbackAction.DELETE_TRANSACTIONS)
            vm.requestMonthRemoval(row.monthKey)
            val preview = withTimeout(10_000) { vm.monthRemoval.filterNotNull().first() }
            vm.deleteMonthData(preview)
            checkFailure(ExpenseViewModel.FeedbackAction.DELETE_MONTH)
            vm.clearAll(setOf(row.portableId))
            checkFailure(ExpenseViewModel.FeedbackAction.DELETE_TRANSACTIONS)
        } finally {
            db.execSQL("DROP TRIGGER abort_delete")
        }
    }

    @LooperMode(LooperMode.Mode.INSTRUMENTATION_TEST)
    @Test fun failedUndoCanRetryTheSameLinkedRefundOnce() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = ExpenseViewModel(app, app.repository, app.preferences)
        val dao = app.database.expenseDao()
        val parent = ExpenseEntity(amount = 800.0, refundedAmount = 150.0)
        val id = dao.insertExpense(parent)
        val credit = dao.insertExpense(ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
            refundPurchaseId = parent.portableId))
        val deleted = app.repository.deleteExpenses(listOf(credit))
        val db = app.database.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER abort_undo BEFORE INSERT ON expenses BEGIN SELECT RAISE(ABORT, 'undo failed'); END")
        val failure = try {
            vm.restoreExpenses(deleted)
            withTimeout(10_000) { vm.actionError.filterNotNull().first() }
        } finally {
            db.execSQL("DROP TRIGGER abort_undo")
        }
        assertNotNull(failure.retryUndo)
        assertNull(dao.getExpenseById(credit))
        assertEquals(0.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
        vm.dismissActionError(failure, retryUndo = true)
        vm.dismissActionError(failure, retryUndo = true)
        val result = withTimeout(10_000) { vm.syncFeedback.filterNotNull().first() }
        assertTrue(result.contains("1 transaction"))
        assertEquals(parent.portableId, dao.getExpenseById(credit)!!.refundPurchaseId)
        assertEquals(150.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
        assertNull(vm.actionError.value)
    }

    @Test fun failedLiveBarLookupDoesNotMaskCommittedChanges() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val context = object : android.content.ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences {
                val prefs = super.getSharedPreferences(name, mode)
                return object : android.content.SharedPreferences by prefs {
                    override fun getBoolean(key: String?, defValue: Boolean): Boolean {
                        if (key == "key_notification_enabled") throw android.database.sqlite.SQLiteException()
                        return prefs.getBoolean(key, defValue)
                    }
                }
            }
        }
        val dao = app.database.expenseDao()
        val repo = com.example.data.ExpenseRepository(app, dao, com.example.data.ExpensePreferences(context))
        val row = ExpenseEntity(amount = 23.0)
        val id = dao.insertExpense(row)
        repo.updateMerchantName(id, "Renamed")
        assertEquals("Renamed", dao.getExpenseById(id)?.merchantOrRecipient)
        val deleted = repo.deleteExpenses(listOf(id))
        assertNull(dao.getExpenseById(id))
        assertEquals(1, repo.insertExpenses(deleted))
        assertNotNull(dao.getExpenseById(id))
        assertTrue(repo.clearAll(setOf(row.portableId)))
        assertNull(dao.getExpenseById(id))
    }

    @Test fun undoCannotOverwriteANewerRefund() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val parent = ExpenseEntity(amount = 800.0, refundedAmount = 150.0)
        val id = dao.insertExpense(parent)
        val credit = dao.insertExpense(ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
            refundPurchaseId = parent.portableId))
        val removed = app.repository.deleteExpenses(listOf(credit))
        dao.setRefundedAmount(id, 700.0)
        val error = runCatching { app.repository.insertExpenses(removed) }.exceptionOrNull()
        assertTrue(error is com.example.data.ExpenseRepository.UndoRefundConflict)
        assertNull(dao.getExpenseById(credit))
        assertEquals(700.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
        dao.setRefundedAmount(id, 650.0)
        assertEquals(1, app.repository.insertExpenses(removed))
        assertEquals(800.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
    }

    @Test fun consecutiveUndoRestoresLinkedCreditExactlyOnce() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val parent = ExpenseEntity(amount = 800.0, refundedAmount = 150.0)
        val id = dao.insertExpense(parent)
        val credit = dao.insertExpense(ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
            refundPurchaseId = parent.portableId))
        val first = app.repository.deleteExpenses(listOf(credit))
        val second = app.repository.deleteExpenses(listOf(id))
        app.repository.insertExpenses(first)
        assertNull(dao.getExpenseById(credit)!!.refundPurchaseId)
        app.repository.insertExpenses(second)
        assertEquals(parent.portableId, dao.getExpenseById(credit)!!.refundPurchaseId)
        assertEquals(650.0, dao.getExpenseById(id)!!.netAmount, 0.0)
    }

    @Test fun missingCreditIsRemovedWhenUndoRestoresThePurchase() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val purchase = ExpenseEntity(amount = 800.0, refundedAmount = 200.0)
        val id = dao.insertExpense(purchase)
        val credit = dao.insertExpense(ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true,
            refundPurchaseId = purchase.portableId))
        val removed = app.repository.deleteExpenses(listOf(id))
        dao.deleteExpensesByIds(listOf(credit))
        app.repository.insertExpenses(removed)
        assertEquals(50.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
    }

    @Test fun refundBoundariesMatchInCents() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val id = dao.insertExpense(ExpenseEntity(amount = 100.05))
        app.repository.setRefundedAmount(dao.getExpenseById(id)!!, 100.05, 0.0)
        assertTrue(dao.getExpenseById(id)!!.isFullyRefunded)
        dao.insertExpense(ExpenseEntity(amount = 0.30, refundedAmount = 0.10, merchantOrRecipient = "Metro", timestamp = 1))
        dao.insertExpense(ExpenseEntity(amount = 10.01, timestamp = 2))
        assertEquals(1, dao.getRefundCandidatesByMerchant("Metro", 0.20, 0, 10).size)
        assertTrue(dao.getRefundCandidatesByAmount(10.00, 0, 10).isEmpty())
    }

    @Test fun restorePreservesOverlappingRulePriority() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val rules = app.database.merchantRuleDao()
        val dao = app.database.expenseDao()
        rules.insertRule(com.example.data.MerchantRuleEntity(merchantPattern = "METRO", assignedCategory = "Shopping"))
        rules.insertRule(com.example.data.MerchantRuleEntity(merchantPattern = "*metro*", assignedCategory = "Travel"))
        val stream = java.io.ByteArrayOutputStream()
        val helper = com.example.util.DatabaseBackupHelper
        helper.createEncryptedBackup(dao, app.preferences, "test-password", stream, rules).getOrThrow()
        rules.getAllRulesSync().forEach { rules.deleteRule(it.id) }
        helper.restoreEncryptedBackup(stream.toByteArray().inputStream(), "test-password", dao, app.preferences, rules).getOrThrow()
        assertEquals("Travel", rules.getAllRulesSync().first().assignedCategory)
    }

    @Test fun detachedRefundSurvivesUndoAndStandaloneDelete() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val purchase = ExpenseEntity(amount = 800.0, refundedAmount = 150.0, timestamp = 1000)
        val id = dao.insertExpense(purchase)
        val credit = ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true, timestamp = 2000)
        val linked = dao.insertExpense(credit.copy(refundPurchaseId = purchase.portableId))
        val removed = app.repository.deleteExpenses(listOf(id))
        assertNull(dao.getExpenseById(linked)!!.refundPurchaseId)
        assertTrue(!dao.getExpenseById(linked)!!.isExcluded)
        dao.updateMerchantName(linked, "Renamed")
        app.repository.insertExpenses(removed)
        assertEquals("Renamed", dao.getExpenseById(linked)!!.merchantOrRecipient)
        assertEquals(purchase.portableId, dao.getExpenseById(linked)!!.refundPurchaseId)
        val other = dao.insertExpense(credit.copy(timestamp = 3000, portableId = "independent"))
        app.repository.deleteExpenses(listOf(other), reviewedRefund = dao.getExpenseById(other))
        assertNull(dao.getExpenseById(other))
        assertEquals(150.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
    }

    @Test fun paddedNonSpendCategoriesCannotAbsorbRefunds() = runBlocking {
        val dao = (RuntimeEnvironment.getApplication() as SpendTrackerApplication).database.expenseDao()
        listOf(" Self ", " credit card bill ", " Refund ", "Books").forEachIndexed { index, category ->
            dao.insertExpense(ExpenseEntity(amount = 100.0, merchantOrRecipient = "Metro", category = category,
                timestamp = 1000L + index))
        }
        assertTrue(dao.getRefundCandidatesByMerchant("Metropolis", 100.0, 0, 2000).isEmpty())
        assertTrue(dao.getRefundCandidatesByMerchant("Me%", 100.0, 0, 2000).isEmpty())
        assertEquals("Books", dao.getRefundCandidatesByMerchant("Metro", 100.0, 0, 2000).single().category)
        assertEquals("Books", dao.getRefundCandidatesByAmount(100.0, 0, 2000).single().category)
    }

    @Test fun replacementCanSettleRefundedBillOnlyOnce() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val bill = ExpenseEntity(amount = 850.0, merchantOrRecipient = "Fiber", isRecurring = true,
            timestamp = 1000, monthKey = "2026-11", currency = app.preferences.currency)
        val billId = dao.insertExpense(bill)
        val payment = bill.copy(merchantOrRecipient = "QuickPay", isRecurring = false, timestamp = 2000,
            monthKey = "2026-12", portableId = "first")
        val first = payment.copy(id = dao.insertExpense(payment))
        val next = payment.copy(timestamp = 3000, portableId = "next")
        val second = next.copy(id = dao.insertExpense(next))
        suspend fun link(row: ExpenseEntity) = app.repository.reconcileRecurringBill(billId, row, false)
        assertTrue(link(first))
        assertTrue(!link(second))
        dao.applyRefund(first.id, 850.0)
        assertTrue(link(second))
        assertEquals(bill.portableId, dao.getExpenseById(second.id)?.reconciledBillId)
    }

    @Test fun legacyRefundCannotConsumeLinkedCredit() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val purchase = ExpenseEntity(amount = 800.0, refundedAmount = 300.0, timestamp = 1000)
        val id = dao.insertExpense(purchase)
        val credit = ExpenseEntity(amount = 150.0, isReversal = true, isExcluded = true, timestamp = 2000)
        val legacy = credit.copy(id = dao.insertExpense(credit))
        val selected = app.repository.getLegacyRefundPurchases(legacy).single()
        dao.updateMerchantName(id, "Changed")
        val stale = runCatching { app.repository.deleteExpenses(listOf(legacy.id), selected, reviewedRefund = legacy) }
        assertTrue(stale.exceptionOrNull() is com.example.data.ExpenseRepository.RefundPurchaseRequired)
        assertNotNull(dao.getExpenseById(legacy.id))
        dao.insertExpense(credit.copy(portableId = "linked", timestamp = 3000, refundPurchaseId = purchase.portableId))
        dao.setRefundedAmount(id, 150.0, null)
        assertTrue(app.repository.getLegacyRefundPurchases(legacy).isEmpty())
        val error = runCatching { app.repository.deleteExpenses(listOf(legacy.id), selected) }.exceptionOrNull()
        assertTrue(error is com.example.data.ExpenseRepository.RefundPurchaseRequired)
        assertEquals(150.0, dao.getExpenseById(id)!!.refundedAmount, 0.0)
        assertNotNull(dao.getExpenseById(legacy.id))
    }

    @Test fun categoryWarningStartsAtExactlyEightyPercent() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val row = ExpenseEntity(amount = 80.15, category = "Books", currency = app.preferences.currency)
        app.preferences.setCategoryLimit("Books", 100.20)
        val prefs = app.getSharedPreferences("savior_spend_alerts", 0)
        val id = dao.insertExpense(row)
        for (amount in listOf(80.15, 80.16, 80.17)) {
            prefs.edit().clear().apply()
            val current = row.copy(id = id, amount = amount)
            dao.replaceExpense(current)
            ExpenseProcessingHelper.checkCategoryLimitAlert(app, current)
            assertEquals(amount >= 80.16, prefs.getBoolean("cat_${row.monthKey}_books_${row.currency}_100.2_80", false))
        }
    }

    @Test fun anEarlierMidnightReplacesThePreviousWakeUp() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        main.idle()
        // Advance only the deadline, without changing the test process wall clock.
        val earlier = System.currentTimeMillis() - 1
        (vm.currentDay as kotlinx.coroutines.flow.MutableStateFlow<Long>).value = earlier
        main.idleFor(10, java.util.concurrent.TimeUnit.MILLISECONDS)
        assertTrue(vm.currentDay.value > earlier)
    }

    @Test fun dayGroupsFollowChangesToTheDeviceTimeZone() {
        val original = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
            val rows = listOf(18L, 20L).map { ExpenseEntity(amount = 1.0, timestamp = it * 3_600_000L) }
            assertEquals(1, groupExpensesByDate(rows) { false }.size)
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
            assertEquals(2, groupExpensesByDate(rows) { false }.size)
        } finally {
            java.util.TimeZone.setDefault(original)
        }
    }

    @Test fun futureOnlyDateHidesItsTotalButFullyRefundedDateKeepsZero() {
        fun header(expense: ExpenseEntity): com.example.ui.components.LedgerFlatEntry.Header {
            val groups = com.example.ui.components.groupExpensesByDate(listOf(expense)) { false }
            return com.example.ui.components.flattenLedgerGroups(groups).first() as com.example.ui.components.LedgerFlatEntry.Header
        }
        val now = System.currentTimeMillis()
        val purchase = ExpenseEntity(amount = 300.0, timestamp = now + 86400000L)
        assertEquals(null, header(purchase).netSpend)
        assertEquals(0.0, header(purchase.copy(timestamp = now, refundedAmount = 300.0)).netSpend)
    }

    @Test
    fun sameTimePurchasesRequireConfirmationAndPreserveBothIdentities() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val time = System.currentTimeMillis()
        suspend fun add(name: String, confirmed: ExpenseEntity? = null) =
            app.repository.addManualExpense(249.95, name, "Travel", com.example.data.ExpenseType.MERCHANT,
                "Card 4823", time, "₹", confirmed)
        val first = add("Metro")
        val conflict = runCatching { add("Cinema") }.exceptionOrNull() as com.example.data.ManualEntryConflict
        assertEquals(first, conflict.existing)
        assertEquals(1, dao.manualEntriesAt(time).size)
        val second = add("Cinema", conflict.existing)
        assertTrue(second.id > 0 && first.id != second.id && second.portableId != first.portableId)
        assertEquals(setOf("Metro", "Cinema"), dao.manualEntriesAt(time).map { it.merchantOrRecipient }.toSet())
        for (name in listOf("Refund", "reimbursement")) {
            app.repository.assignCategory(first.id, name)
            assertEquals("Travel", dao.getExpenseById(first.id)?.category)
        }
    }

    @Test
    fun categoriesShareOneLimitAndKeepLegacyValuesUntilSave() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val prefs = app.preferences
        val limits = mapOf("Groceries" to 1200.0, " groceries " to 1000.0)
        prefs.restoreVaultSettings(null, null, null, null, emptyList(), limits)
        assertEquals(1000.0, prefs.getCategoryLimit("GROCERIES"), 0.0)
        assertEquals(limits, prefs.getAllCategoryLimits())
        assertEquals(mapOf("Groceries" to 1000.0), com.example.ui.activeCurrencyLimits(limits))
        val a = ExpenseEntity(amount = 700.0, category = " groceries ")
        val totals = SpendLedger.categoryBreakdown(listOf(a, a.copy(category = "Groceries", amount = 350.0)), emptySet())
        assertEquals(1, totals.size)
        assertEquals(1050.0, totals.getValue("Groceries").first, 0.0)
        prefs.setCategoryLimit("Groceries", 1100.0)
        assertEquals(mapOf("Groceries" to 1100.0), prefs.getAllCategoryLimits())
        prefs.setCategoryLimit("groceries", 0.0)
        assertEquals(0.0, prefs.getCategoryLimit("Groceries"), 0.0)
    }

    @Test
    fun futurePurchaseDoesNotChangeRefundFilterAndWeeklyReferenceDoesNotInflateTotals() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val purchase = ExpenseEntity(amount = 800.0, category = " Books ", merchantOrRecipient = "Store")
        val refund = purchase.copy(amount = 150.0, category = "Refund")
        val tomorrow = purchase.copy(category = "Travel", timestamp = System.currentTimeMillis() + 86400000L)
        val pending = refund.copy(amount = 0.0, sourceAmount = 2.0, sourceCurrency = "USD", isReversal = true)
        val rows = listOf(purchase, refund, tomorrow, pending)
        fun category(name: String) = vm.filterExpensesSync(rows, ExpenseFilter.ALL, "", name, AmountRange.ALL, false)
        assertEquals(listOf(purchase, refund, pending), category("books"))
        assertEquals(listOf(tomorrow), category("Travel"))
        val weekly = SpendLedger.categoryBreakdown(listOf(refund), emptySet(), listOf(purchase, refund))
        assertEquals(-150.0 to 1, weekly.getValue("Books"))
    }

    @Test
    fun excessCreditsExplainFlooredGroupsAndNonSpendFlagsCanOnlyBeCleared() {
        val spend = ExpenseEntity(amount = 200.0)
        val credit = spend.copy(category = "Refund", amount = 600.0)
        val transfer = spend.copy(type = com.example.data.ExpenseType.P2P, amount = 800.0)
        val summary = SpendLedger.summarizeBreakdown(listOf(spend, credit, transfer))
        assertEquals(400.0, summary.monthlyTotal, 0.0)
        assertEquals(400.0, summary.excessRefunds, 0.0)
        assertEquals(-600.0, groupExpensesByDate(listOf(credit)) { false }.single().netSpend, 0.0)
        for (category in listOf("Self", "Credit Card Bill")) {
            val row = spend.copy(category = category)
            assertTrue(!row.canEditSpendExclusion)
            assertTrue(row.copy(isExcluded = true).canEditSpendExclusion)
        }
        assertTrue(spend.canEditSpendExclusion)
    }

    @Test
    fun integerSearchFindsLargeDisplayAndPendingAmounts() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val row = ExpenseEntity(amount = 10000000.0)
        val rows = listOf(row, row.copy(amount = 0.0, sourceCurrency = "USD", sourceAmount = row.amount))
        for (query in listOf("10000000", "10,000,000.00", "10000000.0")) {
            assertEquals(rows, vm.filterExpensesSync(rows, ExpenseFilter.ALL, query, null, AmountRange.ALL, false))
        }
    }

    @Test
    fun refundAttributionDoesNotChangeWithSearchScopeOrOrdering() {
        val purchase = ExpenseEntity(amount = 800.0, merchantOrRecipient = "Store", category = "Groceries", monthKey = "2026-12")
        val refund = purchase.copy(amount = 150.0, category = "Refund", isReversal = true)
        val prior = purchase.copy(category = "Shopping", monthKey = "2026-11")
        for (rows in listOf(listOf(purchase, refund), listOf(purchase, refund, prior), listOf(prior, refund, purchase))) {
            assertEquals(650.0, SpendLedger.categoryBreakdown(rows, emptySet()).getValue("Groceries").first, 0.001)
        }
        val ambiguous = listOf(purchase, refund, prior.copy(monthKey = purchase.monthKey))
        assertEquals(listOf(refund), SpendLedger.attributedCategories(ambiguous, emptySet())["Refund"])
    }

    @Test
    fun amountSearchIncludesDisplayedPrecisionAndUnconvertedSource() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val metro = ExpenseEntity(amount = 1252.7)
        val pending = ExpenseEntity(amount = 0.0, sourceCurrency = "USD", sourceAmount = 19.99)
        fun search(query: String) = vm.filterExpensesSync(listOf(metro, pending), ExpenseFilter.ALL, query,
            null, AmountRange.ALL, false, displayCurrency = "₹")
        for (query in listOf("1252.7", "1252.70", "1,252.70", "₹1,252.70")) assertEquals(listOf(metro), search(query))
        assertEquals(listOf(pending), search("USD 19.99"))
        assertEquals(listOf(pending), search("19.99"))
    }

    @Test
    fun filteredSpendCountsOnlyMatchingActualContributors() {
        val purchase = ExpenseEntity(id = 1, amount = 100.0)
        val self = purchase.copy(id = 2, category = "Self")
        val refund = purchase.copy(id = 3, category = "Refund")
        val actuals = listOf(purchase, self, refund, purchase.copy(id = 4, currency = "USD"),
            purchase.copy(id = 5, refundPurchaseId = purchase.portableId), purchase.copy(id = 6, category = "Credit Card Bill"))
        assertEquals(0, SpendLedger.matchingSpendCount(listOf(self), actuals, "₹"))
        assertEquals(1, SpendLedger.matchingSpendCount(listOf(purchase), actuals, "₹"))
        assertEquals(2, SpendLedger.matchingSpendCount(actuals + purchase.copy(id = 7), actuals, "₹"))
    }

    @Test
    fun velocityUsesHudThresholdsWhilePreservingTheIdealLine() {
        val now = java.util.GregorianCalendar(2026, 11, 12, 12, 0).timeInMillis
        fun chart(amount: Double) = com.example.engine.LedgerAnalyticsCalculator.computeDailyBurnDown(
            listOf(ExpenseEntity(amount = amount, timestamp = now)), 3100.0, emptySet(), "2026-12", "2026-12", now)
        assertEquals(1200.0, chart(1300.0).points.last().targetPacingSpend, 0.001)
        assertEquals("On track", chart(1300.0).pacingStatus.label)
        assertEquals("Pacing fast", chart(1600.0).pacingStatus.label)
        assertEquals("Over budget", chart(3200.0).pacingStatus.label)
    }


    @Test
    fun walletUsesSavedIdentityEvenWhenDisplayNamesMatch() {
        val blue = InstrumentRuleEntity(id = 5, markers = "BLUECARD")
        val red = InstrumentRuleEntity(id = 6, markers = "REDCARD")
        val rules = listOf(blue, red)
        assertEquals(listOf("BLUECARD", "REDCARD"), rules.map { it.canonicalName })
        assertTrue(!InstrumentResolver.sameInstrumentRuleIdentity(blue, red))
        assertTrue(InstrumentResolver.sameInstrumentRuleIdentity(blue, blue.copy(id = 72)))
        assertEquals(blue, InstrumentResolver.findMatchingRule("BLUECARD", "Paid via REDCARD", rules = rules))
        val purchase = ExpenseEntity(amount = 100.0, accountInfo = "BLUECARD")
        val key = InstrumentResolver.walletKey(purchase, emptyMap(), rules)
        assertEquals(InstrumentResolver.ruleKey(blue), key)
        assertTrue(InstrumentResolver.matchesInstrument(purchase, key, rules = rules))
        assertTrue(!InstrumentResolver.matchesInstrument(purchase.copy(accountInfo = "REDCARD"), key, rules = rules))
        assertEquals("Credit Card Bills", InstrumentResolver.walletKey(
            purchase.copy(category = "Credit Card Bill"), emptyMap(), rules
        ))
    }

    @Test
    fun manualAccountNameResolvesOnlyWhenUnique() {
        val wallet = InstrumentRuleEntity(id = 91, cardOrAccountName = "Travel Wallet", markers = "XTRAVELX")
        val purchase = ExpenseEntity(amount = 100.0, sender = "Manual", accountInfo = "Travel Wallet")
        val key = InstrumentResolver.ruleKey(wallet)
        assertEquals(key, InstrumentResolver.walletKey(purchase, emptyMap(), listOf(wallet)))
        assertTrue(!InstrumentResolver.isUnidentified(purchase, listOf(wallet)))
        assertTrue(InstrumentResolver.matchesInstrument(purchase, key, rules = listOf(wallet)))
        val ambiguous = listOf(wallet, wallet.copy(id = 92, markers = "BUSINESS"))
        assertTrue(InstrumentResolver.isUnidentified(purchase, ambiguous))
        assertTrue(!InstrumentResolver.matchesInstrument(purchase, key, rules = ambiguous))
    }

    @Test
    fun reconciliationRequiresEligibleConvertedPayments() {
        val payment = ExpenseEntity(amount = 850.25, category = "Bills & Utilities")
        assertTrue(payment.canReconcile("₹"))
        assertTrue(!payment.copy(category = "Credit Card Rewards").canReconcile("₹"))
        assertTrue(!payment.copy(merchantOrRecipient = "Credit Card Services").canReconcile("₹"))
        assertTrue(!payment.copy(refundedAmount = 850.25).canReconcile("₹"))
        assertTrue(!payment.copy(refundedAmount = 850.249).canReconcile("₹"))
        assertTrue(payment.copy(refundedAmount = 850.24).canReconcile("₹"))
        assertTrue(!payment.copy(category = "Self").canReconcile("₹"))
        assertTrue(!payment.copy(category = "Credit Card Bill").canReconcile("₹"))
        assertTrue(!payment.copy(isRecurring = true).canReconcile("₹"))
        assertTrue(!payment.copy(amount = 0.0, sourceCurrency = "USD", sourceAmount = 19.99).canReconcile("₹"))
    }

    @Test
    fun limitsUseCurrencyPrecisionAtTheBoundary() {
        val formatter = com.example.util.Formatters
        assertEquals(0.0, formatter.currencyDifference(0.1 + 0.2, 0.3), 0.0)
        assertEquals(0.01, formatter.currencyDifference(800.01, 800.0), 0.0)
        assertEquals(-0.01, formatter.currencyDifference(799.99, 800.0), 0.0)
    }

    @Test
    fun categoryDrillDownAndPendingAmountsFollowLedgerCoverage() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val vm = com.example.ui.ExpenseViewModel(app, app.repository, app.preferences)
        val purchase = ExpenseEntity(id = 1, amount = 800.0, merchantOrRecipient = "Cafe Atlas", category = "Dining")
        val refund = purchase.copy(id = 2, amount = 150.0, category = "Refund", isReversal = true)
        val pending = purchase.copy(id = 3, amount = 0.0, merchantOrRecipient = "Hotel", category = "Travel",
            sourceAmount = 2199.99, sourceCurrency = "USD")
        val rows = listOf(purchase, refund, pending)
        assertEquals(com.example.util.Formatters.formatNumber(2000.0), com.example.util.Formatters.formatNumber(2000.005))
        val converted = listOf(purchase.copy(amount = 499.998), purchase.copy(amount = 2000.005))
        assertEquals(converted, vm.filterExpensesSync(converted, ExpenseFilter.ALL, "", null, AmountRange.MID_500_2000, false))
        val filtered = vm.filterExpensesSync(rows, ExpenseFilter.ALL, "", "Dining", AmountRange.ALL, false)
        assertEquals(listOf(purchase, refund), filtered)
        assertEquals(650.0, groupExpensesByDate(filtered) { false }.single().netSpend, 0.001)
        assertEquals(listOf(refund), vm.filterExpensesSync(rows, ExpenseFilter.ALL, "", null, AmountRange.UNDER_500, false))
        assertEquals(SpendLedger.ConversionCoverage.UNAVAILABLE, groupExpensesByDate(listOf(pending)) { false }.single().coverage)
        assertEquals(SpendLedger.ConversionCoverage.PARTIAL, groupExpensesByDate(rows) { false }.single().coverage)
        assertEquals(0, SpendLedger.visiblePendingCount(rows, "₹", setOf("hotel")))
        assertEquals(1, SpendLedger.visiblePendingCount(rows, "₹", emptySet()))
    }

    @Test
    fun velocityScalePreservesSubUnitSpending() {
        assertEquals(0.5, velocityAxisCeiling(0.49), 0.001)
        assertEquals(1.5, velocityAxisCeiling(1.27), 0.001)
        assertTrue(velocityAxisCeiling(0.0) > 0)
    }


    @Test
    fun productionMigrationsExecuteCleanlyOnRealSqliteAndPreserveRows() {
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
            for (migration in AppDatabase.MIGRATIONS) {
                migration.migrate(db)
            }
            db.execSQL("INSERT INTO vault_aliases (remoteId, localId) VALUES ('remote', 'local')")
            db.execSQL("INSERT INTO pending_restore (id, blacklist, limits) VALUES (1, '[]', '{}')")

            // Verify v1 row survived with backfilled originalMerchant and defaults
            db.query("SELECT merchantOrRecipient, originalMerchant, isRecurring, refundedAmount, isExcluded, isUserEdited, reconciledBillId FROM expenses WHERE smsId = 101").use { c ->
                assertTrue("Expected migrated v1 expense row", c.moveToFirst())
                assertEquals("Swiggy", c.getString(0))
                assertEquals("Swiggy", c.getString(1))
                assertEquals(0, c.getInt(2))
                assertEquals(0.0, c.getDouble(3), 0.001)
                assertEquals(0, c.getInt(4))
                assertEquals(1, c.getInt(5))
                assertTrue(c.isNull(6))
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
            app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("key_openrouter_api_key", "sk-or-test-key").apply()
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
            app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("key_openrouter_api_key", "sk-or-test-key").apply()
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
    fun duplicateDeletionRechecksTheKeptAndRemovedRows() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val row = com.example.data.ExpenseEntity(
            amount = 850.0, currency = app.preferences.currency, merchantOrRecipient = "Metro West"
        )
        val keep = dao.insertExpense(row)
        val remove = dao.insertExpense(row.copy(id = 0, portableId = "second", timestamp = row.timestamp + 1))
        app.preferences.blacklistMerchant("Metro West")
        try {
            val error = runCatching { app.repository.deleteExpenses(listOf(remove), duplicateKeepId = keep) }.exceptionOrNull()
            assertTrue(error is IllegalStateException)
            assertEquals(2, dao.getExpensesByIds(listOf(keep, remove)).size)
        } finally {
            app.preferences.unblacklistMerchant("Metro West")
        }
        dao.updateMerchantName(remove, "Cinema")
        val stale = runCatching { app.repository.deleteExpenses(listOf(remove), duplicateKeepId = keep) }
        assertTrue(stale.exceptionOrNull() is IllegalStateException)
        assertNotNull(dao.getExpenseById(remove))
        dao.updateMerchantName(remove, "Metro West")
        assertEquals(remove, app.repository.deleteExpenses(listOf(remove), duplicateKeepId = keep).single().id)
    }

    @Test
    fun observedMedianUsesNetAmountAfterRefund() = runBlocking {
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
        assertEquals(600.0, SpendLedger.observedMedian(dao.getAllExpensesSync(), "₹", emptySet(), now)!!, 0.0)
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
        val legacy = old.copy(portableId = java.util.UUID.randomUUID().toString(), smsId = 0, amount = 751.0, refundedAmount = 70.0, rawBody = body.replace("750", "751"))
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
        val newer = com.example.data.ExpenseEntity(amount = 70.0, timestamp = end,
            isReversal = true, isExcluded = true, refundPurchaseId = legacy.portableId)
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
        app.getSharedPreferences("spend_tracker_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("key_openrouter_api_key", "sk-or-test-key").apply()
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
        val rebuilt = dao.getExpensesForMonthSync(targetMonth).single { it.smsId == 12L }
        assertEquals(rebuilt.portableId, dao.getExpenseById(newerId)?.refundPurchaseId)
        assertEquals(681.0, rebuilt.netAmount, 0.0)
        emptyInbox = true
        val stale = runCatching { app.repository.rescanAllInbox(targetMonth, true, emptySet()) }
        assertTrue(stale.exceptionOrNull() is com.example.data.ExpenseRepository.MonthChanged)
        assertTrue(app.repository.rescanAllInbox(targetMonth).confirmEmpty)
        assertEquals(6, dao.getAllExpensesSync().size)
        dao.setRefundedAmount(olderId, 10.0, 10.0)
        val legacyCreditId = dao.insertExpense(ExpenseEntity(amount = 10.0, timestamp = start + 1000,
            isExcluded = true, isReversal = true))
        val failed = runCatching { app.repository.rescanAllInbox(targetMonth, allowEmpty = true) }
        assertTrue(failed.toString(), failed.exceptionOrNull() is com.example.data.ExpenseRepository.RefundPurchaseRequired)
        val credit = dao.getExpenseById(legacyCreditId)!!
        val purchase = dao.getExpenseById(olderId)!!
        assertEquals(50.0, purchase.netAmount, 0.0)
        assertTrue(app.repository.resolveLegacyExclusion(credit, purchase))
        assertEquals(5, app.repository.rescanAllInbox(targetMonth, allowEmpty = true).removed)
        assertEquals(60.0, dao.getExpenseById(olderId)!!.netAmount, 0.0)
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
