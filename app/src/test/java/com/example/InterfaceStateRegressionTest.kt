package com.example

import com.example.data.ExpenseEntity
import com.example.data.MerchantRenameRule
import com.example.engine.RecurringDetectionEngine
import com.example.ui.activeCurrencyLimits
import com.example.ui.components.CurrencyChangeDraft
import com.example.ui.components.categoryActivity
import com.example.util.InstrumentResolver
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.example.engine.SpendLedger
import com.example.sms.SmsParser
import com.example.ui.PacingStatus
import org.junit.Test

class InterfaceStateRegressionTest {
    @Test fun medianExpiresJustAfterThirtyDays() {
        val rows = listOf(ExpenseEntity(timestamp = 100, amount = 1900.0))
        val end = 100 + SpendLedger.MEDIAN_WINDOW_MS
        assertEquals(1900.0, SpendLedger.observedMedian(rows, "₹", emptySet(), end)!!, 0.0)
        assertEquals(null, SpendLedger.observedMedian(rows, "₹", emptySet(), end + 1))
    }

    @Test fun currencyMustMatchSms() {
        val sms = "A/c XX1234 debited USD 19.99 at Metro"
        assertFalse(com.example.service.ExpenseProcessingHelper.isValidAiAmount(19.99, sms, "₹"))
        assertTrue(com.example.service.ExpenseProcessingHelper.isValidAiAmount(19.99, sms, "USD"))
    }

    @Test fun aTimeAfterANamedDateIsNotAYear() {
        val reference = java.util.Calendar.getInstance().apply { set(2026, 11, 13) }
        for (date in listOf("13 Dec 09.30 p.m.", "Dec 13 09.30 p.m.", "13 Dec 2015 hrs", "Dec 13 2030 hrs")) {
            val parsed = SmsParser.extractDateTime("INR 500 debited at Metro on $date", reference.timeInMillis)!!
            val result = java.util.Calendar.getInstance().apply { timeInMillis = parsed }
            assertEquals(date, 2026, result.get(java.util.Calendar.YEAR))
            assertEquals(date, if ("hrs" in date) 20 else 21, result.get(java.util.Calendar.HOUR_OF_DAY))
        }
    }

    @Test fun dateAfterAmountUsesTheNamedMonth() {
        val prefix = "Your card was charged INR 99 dated "
        for (date in listOf("04 Dec 2026", "Dec 04, 2026")) {
            val instant = SmsParser.extractDateTime("$prefix$date at 09:30.", 0L)!!
            val calendar = java.util.Calendar.getInstance().apply { timeInMillis = instant }
            assertEquals(2026, calendar.get(java.util.Calendar.YEAR))
            assertEquals(java.util.Calendar.DECEMBER, calendar.get(java.util.Calendar.MONTH))
            assertEquals(4, calendar.get(java.util.Calendar.DAY_OF_MONTH))
        }
        assertTrue(SmsParser.hasInvalidReviewDate("${prefix}31 Nov 2026 at 09:30."))
    }

    @Test fun fraudReportingInstructionsDoNotNegateACompletedDebit() {
        val debit = "INR 500 debited from A/c XX1234 at Market. "
        for (footer in listOf("If not authorized, call 1800.", "If not authorised by you, contact bank.")) {
            assertEquals(500.0, SmsParser.parse(debit + footer)?.amount)
            assertTrue(SmsParser.isCandidateFinancialSms(debit + footer))
        }
        assertTrue(SmsParser.rejectPayment("INR 500 payment was not authorized."))
    }

    @Test fun validDebitWithServiceHoursOrBalance() {
        for (tail in listOf("24x7 helpline:1800", "Avl Bal INR 1 234.56")) {
            assertEquals(1000.0, SmsParser.parse("A/c XX1234 debited Rs.1,000.00. $tail")?.amount)
        }
    }

    @Test fun partialNumbersAndPartialReferencesAreNotMatches() {
        for (amount in listOf("INR 1 234.56", "INR 12, 34", "1 234.56 INR")) {
            assertEquals(null, SmsParser.parse("$amount spent at METRO on 02/12/2026 at 11:00."))
        }
        assertFalse(com.example.data.matchesLiteralRule("9999", "Transfer", "Sent to XX9999"))
        assertTrue(com.example.data.matchesLiteralRule("9999", "Transfer", "Sent to 9999."))
    }

    @Test fun legacyWalletTotalsMatchCaseInsensitiveFilter() {
        val row = ExpenseEntity(amount = 100.0, sender = "Manual", rawBody = "Manual Entry: Metro", accountInfo = "Travel Wallet")
        val rows = listOf(row, row.copy(amount = 200.0, accountInfo = "TRAVEL WALLET"))
        val group = InstrumentResolver.walletGroups(rows, emptyMap(), emptyList()).entries.single()
        assertEquals("Travel Wallet", group.key)
        assertEquals(300.0, group.value.sumOf { it.amount }, 0.0)
        assertEquals(group.value, rows.filter { InstrumentResolver.matchesInstrument(it, "travel wallet") })
    }

    @Test fun manualCashIgnoresMerchantMarker() {
        val cash = ExpenseEntity(amount = 50.0, sender = "Manual", accountInfo = "Cash / Manual",
            rawBody = "Manual Entry: Bluecard Cafe Dining")
        val rule = com.example.data.InstrumentRuleEntity(id = 1, bankName = "HDFC", last4 = "1234", markers = "BLUECARD")
        assertEquals("Other / Cash", InstrumentResolver.walletKey(cash, emptyMap(), listOf(rule)))
    }

    @Test fun interveningPaymentPreservesExplicitLink() {
        val first = ExpenseEntity(id = 1, amount = 850.0, merchantOrRecipient = "Fiber", accountInfo = "1234", isRecurring = true,
            timestamp = 1790928000000L, monthKey = "2026-10")
        val middle = first.copy(id = 2, portableId = "middle", timestamp = 1793606400000L, monthKey = "2026-11")
        val paid = first.copy(id = 3, portableId = "last", timestamp = 1796198400000L, monthKey = "2026-12",
            reconciledBillId = first.portableId)
        val bill = RecurringDetectionEngine.detectRecurringBills(listOf(first, middle, paid), "2026-12").single()
        assertTrue(bill.isPaidThisMonth)
        assertEquals(listOf(1L, 2L, 3L), bill.historyIds)
        val repaired = RecurringDetectionEngine.detectRecurringBills(listOf(first,
            middle.copy(refundedAmount = middle.amount), paid.copy(accountInfo = "9999", reconciledBillId = middle.portableId)), "2026-12").single()
        val chain = RecurringDetectionEngine.detectRecurringBills(listOf(first,
            middle.copy(accountInfo = "2222", refundedAmount = middle.amount, reconciledBillId = first.portableId),
            paid.copy(accountInfo = "3333", reconciledBillId = middle.portableId)), "2026-12")
        assertTrue(chain.single().isPaidThisMonth)
        assertTrue(repaired.isPaidThisMonth)
        assertEquals(listOf(1L, 3L), repaired.historyIds)
    }

    @Test fun amountChecksUseOnlyTheWholeTransactionAmount() {
        val sms = "Your account was debited INR 10.00 at Metro. Avl Bal INR 9500.00. Ref 4823"
        for (value in listOf(10.01, 9500.0, 4823.0)) {
            assertFalse(com.example.service.ExpenseProcessingHelper.isValidAiAmount(value, sms))
        }
        for (date in listOf("13 Dec 2026", "13.12.2026", "13/12/2026")) {
            assertEquals(123.45, SmsParser.parse("Your account was debited on $date 123.45 INR at Metro.")?.amount)
        }
        for (token in listOf("INR 1'234.56", "1’234.56 INR")) {
            assertTrue(SmsParser.reviewAmountError("Your account was debited $token at Metro.") != null)
        }
    }

    @Test fun adjacentDatesAndDollarPrefixesArePreserved() {
        for (suffix in listOf("13 Dec 2026", "13.12.2026", "1345hrs")) {
            assertEquals(null, SmsParser.reviewAmountError("Your account was debited INR 123.45 $suffix at METRO."))
        }
        assertTrue(SmsParser.reviewAmountError("Debited INR 1\n234.56 at Metro") != null)
        for (symbol in listOf("CA$", "AU$")) {
            assertEquals(symbol, SmsParser.parse("Card spent $symbol 19.99 at Metro on 13/12/2026 at 13:45.")!!.currency)
        }
    }

    @Test fun duplicateEligibilityIsSymmetric() {
        val normal = ExpenseEntity(id = 1, amount = 500.0, merchantOrRecipient = "Metro")
        for (other in listOf(normal.copy(id = 2, isExcluded = true), normal.copy(id = 3, category = " Self "))) {
            assertTrue(!SpendLedger.duplicateMatch(normal, other, "₹", emptySet()))
            assertTrue(!SpendLedger.duplicateMatch(other, normal, "₹", emptySet()))
        }
    }

    @Test fun numericDateBeforeCurrencyIsNotAnAmount() {
        for (date in listOf("12.12.2026", "12/12/2026", "2026.12.12")) {
            val sms = "On $date INR 500.00 debited from your account at Metro."
            assertEquals(null, SmsParser.reviewAmountError(sms))
            assertEquals(500.0, SmsParser.parse(sms, "HDFCBK")!!.amount, 0.0)
        }
    }

    @Test fun spikeHistoryExcludesOnlyIncomingPurchase() {
        val incoming = ExpenseEntity(id = 1, amount = 5000.0)
        val prior = incoming.copy(id = 2, amount = 100.0)
        fun median(vararg rows: ExpenseEntity) = SpendLedger.observedMedian(
            rows.toList(), "₹", emptySet(), incoming.timestamp, excludeId = incoming.id)
        assertEquals(null, median(incoming))
        assertEquals(100.0, median(prior, incoming)!!, 0.0)
        assertEquals(2550.0, SpendLedger.observedMedian(listOf(prior, incoming), "₹", emptySet(), incoming.timestamp)!!, 0.0)
    }

    @Test fun duplicateReviewUsesIncomingChargeEvenWhenAnotherIsKept() {
        val primary = ExpenseEntity(id = 1, amount = 100.0, merchantOrRecipient = "Metro", timestamp = 500000)
        val early = primary.copy(id = 2, timestamp = 380000, amount = 80.0)
        val late = primary.copy(id = 3, timestamp = 620000, amount = 120.0)
        fun valid(vararg rows: ExpenseEntity) = SpendLedger.validDuplicateGroup(rows.toList(), 1, "₹", emptySet())
        assertTrue(valid(late, primary, early))
        assertFalse(valid(late, early))
        assertFalse(valid(primary, early.copy(timestamp = 379999)))
        assertFalse(valid(primary, early.copy(amount = 79.99)))
        assertFalse(valid(primary, late.copy(merchantOrRecipient = "Cinema")))
    }

    @Test fun merchantRuleDescriptionsDistinguishIdenticalLabels() {
        assertEquals("Word or phrase · Metro", MerchantRenameRule.describe("*Metro*"))
        assertEquals("Exact merchant · Metro", MerchantRenameRule.describe("exact-merchant:Metro"))
        assertEquals("Transfer reference · Metro", MerchantRenameRule.describe("transfer-destination:Metro"))
        assertEquals("Regular expression · Metro", MerchantRenameRule.describe("Metro", isRegex = true))
    }

    @Test fun pendingCountsUseVisibleCategoryActivityAndRefundAttribution() {
        val purchase = ExpenseEntity(amount = 900.0, merchantOrRecipient = "Metro", category = "Groceries")
        val pending = purchase.copy(amount = 0.0, sourceAmount = 19.0, sourceCurrency = "USD")
        val rows = listOf(purchase, pending, pending.copy(isReversal = true, category = "Refund"),
            pending.copy(isExcluded = true), pending.copy(category = "Self"),
            pending.copy(merchantOrRecipient = "Blocked"), pending.copy(refundPurchaseId = "linked"))
        val counts = SpendLedger.pendingByCategory(rows, "₹", SpendLedger.normalizeBlacklist(setOf("Blocked")))
        assertEquals(2, counts.getValue("groceries"))
        assertEquals(2, counts.values.sum())
        assertEquals(600.0, SpendLedger.GrossSpend(200.0, 800.0).excessRefunds, 0.0)
        assertEquals(0.0, SpendLedger.GrossSpend(800.0, 800.0).excessRefunds, 0.0)
    }

    @Test fun usageTextPreservesOverrunsBeyondProgressRange() {
        assertEquals("100%", Formatters.usageLabel(10000.0, 10000.0))
        assertEquals(">100%", Formatters.usageLabel(10000.10, 10000.0))
        assertEquals("101%", Formatters.usageLabel(101.0, 100.0))
        assertEquals(java.text.NumberFormat.getIntegerInstance().format(3000000000L) + "%",
            Formatters.usageLabel(30000000.0, 1.0))
    }

    @Test fun categoryLimitLabelsRespectCurrencyPrecision() {
        assertEquals("99%", Formatters.nearLimitLabel(99.0, 100.0))
        assertEquals(">99%", Formatters.nearLimitLabel(9_999_999.99, 10_000_000.0))
        assertEquals(">99%", Formatters.nearLimitLabel(1.00, 1.01))
        assertEquals("100%", Formatters.nearLimitLabel(100.0, 100.0))
    }

    @Test fun genericMerchantsCannotCreateAutoTagRules() {
        listOf("", " Unknown ", "unknown MERCHANT").forEach { assertFalse(ExpenseEntity.canAutoTag(it)) }
        assertTrue(ExpenseEntity.canAutoTag("Unknown Books"))
    }

    @Test fun registrationDistinguishesAccountsFromCards() {
        assertEquals("Register account ••1234", InstrumentResolver.registrationLabel("HDFC Bank A/c XX1234", "1234"))
        assertEquals("Register card ••4823", InstrumentResolver.registrationLabel("Visa Card", "4823"))
        assertEquals("Register instrument", InstrumentResolver.registrationLabel("", null))
    }

    @Test fun smallSharesStayDistinctFromZeroWithoutChangingProgress() {
        assertEquals("0%", Formatters.percentLabel(0f))
        assertEquals("<1%", Formatters.percentLabel(0.99))
        assertEquals("1%", Formatters.percentLabel(1f))
        assertEquals("99%", Formatters.percentLabel(99.0))
        assertEquals(">99%", Formatters.percentLabel(99.999999999))
        assertEquals("100%", Formatters.percentLabel(100.0))
        assertEquals("<1%", Formatters.usageLabel(145.49, 200000.0))
        assertEquals(0, Formatters.percentUsed(145.49, 200000.0))
        assertEquals("150%", Formatters.usageLabel(7500.0, 5000.0))
        assertEquals("0%", Formatters.usageLabel(0.0, 5000.0))
    }

    @Test fun deletionNoticeOnlyNamesMonthsOfSurvivingLinkedPurchases() {
        val purchase = ExpenseEntity(id = 1, amount = 800.0, monthKey = "2026-11", merchantOrRecipient = "Hidden")
        val refund = ExpenseEntity(id = 2, amount = 150.0, isReversal = true, monthKey = "2026-12",
            refundPurchaseId = purchase.portableId)
        val older = purchase.copy(id = 3, portableId = "older", monthKey = "2026-10")
        val rows = listOf(purchase, refund, older, refund.copy(id = 4, refundPurchaseId = older.portableId))
        fun notice(vararg ids: Long) = com.example.ui.components.linkedRefundNotice(rows, ids.toSet())
        val foreign = listOf(purchase.copy(amount = 8000.0, sourceAmount = 100.0, refundedAmount = 1600.0),
            refund.copy(amount = 1500.0, sourceAmount = 20.0))
        assertTrue(com.example.ui.components.linkedRefundNotice(foreign, setOf(2L))!!.contains(Formatters.formatCurrency(1600.0, purchase.currency)))
        assertEquals(null, notice(1, 2))
        assertTrue(notice(1)!!.contains("December 2026"))
        assertFalse(notice(1)!!.contains("Hidden"))
        assertTrue(notice(2)!!.contains("₹150.00"))
        assertTrue(notice(2, 4)!!.contains(Formatters.formatList(listOf("October 2026", "November 2026"))))
        assertFalse(notice(1, 2, 4)!!.contains("November"))
        assertFalse(notice(2, 4)!!.contains("Hidden"))
    }

    @Test fun smsAmountsRequireValidGroupingAndCompleteDecimals() {
        for (token in listOf("12,34", "1,,200", "12.345", "1.250,00")) {
            val body = "INR $token spent at METRO on 02/12/2026 at 11:00."
            assertTrue(SmsParser.reviewAmountError(body) != null)
            assertEquals(null, SmsParser.parse(body))
        }
        for (token in listOf("123456.78", "123,456.78", "1,23,456.78")) {
            val body = "INR $token spent at METRO on 02/12/2026 at 11:00."
            assertEquals(null, SmsParser.reviewAmountError(body))
            assertEquals(123456.78, SmsParser.parse(body)!!.amount, 0.0)
        }
        assertFalse(com.example.service.ExpenseProcessingHelper.isValidAiAmount(1234.0, "INR 12,34"))
    }

    @Test fun specialCategoriesStayOutsideCashSpend() {
        val self = ExpenseEntity(amount = 900.0, category = " Self ", accountInfo = "Cash")
        val card = self.copy(amount = 800.0, category = " credit CARD bill ")
        val rows = listOf(self, card, self.copy(amount = 125.0, category = "Shopping"))
        assertEquals("Credit Card Bills", InstrumentResolver.walletKey(card, emptyMap(), emptyList()))
        assertEquals(125.0, SpendLedger.grossSpend(rows, "₹").outgoing, 0.0)
        assertEquals(setOf("Shopping"), categoryActivity(rows, "₹").keys)
    }

    @Test fun creditsPreserveGrossAmountsAndSignedCategoryBalances() {
        val coffee = ExpenseEntity(amount = 250.0, merchantOrRecipient = "Coffee", category = "Dining")
        val refund = coffee.copy(amount = 500.0, category = "Refund", isReversal = true)
        val hotel = coffee.copy(amount = 500.0, merchantOrRecipient = "Hotel", category = "Travel")
        val rows = listOf(coffee, refund, hotel)
        assertEquals(SpendLedger.GrossSpend(750.0, 500.0), SpendLedger.grossSpend(rows, "₹"))
        assertEquals(-250.0, categoryActivity(rows, "₹").getValue("Dining").amount, 0.0)
        val linked = listOf(hotel.copy(portableId = "hotel", refundedAmount = 150.0),
            refund.copy(amount = 150.0, refundPurchaseId = "hotel"))
        assertEquals(SpendLedger.GrossSpend(500.0, 150.0), SpendLedger.grossSpend(linked, "₹"))
    }

    @Test fun categoryActivityDistinguishesMissingPendingMixedAndZero() {
        val pending = ExpenseEntity(amount = 0.0, category = " Shopping ", sourceAmount = 45.5, sourceCurrency = "USD")
        val known = ExpenseEntity(amount = 50.0, category = "shopping")
        val baseline = categoryActivity(listOf(pending), "₹")
        assertEquals(null, baseline["Travel"])
        assertTrue(baseline.getValue("Shopping").unavailable)
        val mixed = categoryActivity(listOf(known, pending), "₹").getValue("Shopping")
        assertFalse(mixed.unavailable)
        assertEquals(1, mixed.pending)
        assertEquals(50.0, mixed.amount, 0.0)
        val zero = categoryActivity(listOf(known.copy(refundedAmount = 50.0)), "₹")
        assertFalse(zero.getValue("Shopping").unavailable)
    }

    @Test fun impossibleNamedDaysRequireCorrectionInBothOrders() {
        for (date in listOf("40 November 2026", "November 40, 2026", "31 November 2026")) {
            assertEquals("Enter a valid transaction date.",
                SmsParser.reviewTimestampError("INR 850 spent at Metro on $date at 11:30."))
        }
        assertEquals(null, SmsParser.reviewTimestampError("INR 850 spent at Metro at 11:30."))
        assertEquals(null, SmsParser.reviewTimestampError("INR 850 spent at Metro on 30 November 2026."))
    }

    @Test fun velocityReservesOnlyOutstandingBills() {
        val bill = com.example.engine.PredictedRecurringBill(
            merchant = "Power", expectedAmount = 850.0, currency = "₹", category = "Utilities",
            typicalDayOfMonth = 12, isPaidThisMonth = false, lastPaidTimestamp = 0
        )
        val allowance = com.example.engine.LedgerAnalyticsCalculator.safeDailyAllowance(
            5000.0, 3000.0, listOf(bill, bill.copy(isPaidThisMonth = true)), 20
        )
        assertEquals(57.50, allowance.daily, 0.0)
    }

    @Test fun blacklistMatchesFullNamesIgnoringCaseAndOuterSpaces() {
        assertFalse(SpendLedger.isBlacklisted("Metro", setOf("metro west")))
        assertFalse(SpendLedger.isBlacklisted("Metro West", setOf("metro")))
        assertFalse(SpendLedger.isBlacklisted("Metropolis", setOf("metro")))
        assertTrue(SpendLedger.isBlacklisted(" METRO ", SpendLedger.normalizeBlacklist(setOf(" Metro "))))
        val metro = ExpenseEntity(amount = 720.0, merchantOrRecipient = "Metro", isRecurring = true)
        val west = metro.copy(merchantOrRecipient = "Metro West", amount = 220.0)
        assertEquals(720.0, SpendLedger.summarizeNetSpend(listOf(metro, west), setOf("metro west")), 0.0)
    }

    @Test fun duplicateEligibilityRejectsHiddenAndUnconvertedRows() {
        val row = ExpenseEntity(amount = 19.99, merchantOrRecipient = "Metro West")
        assertFalse(SpendLedger.eligibleDuplicate(row.copy(timestamp = Long.MAX_VALUE), "₹", emptySet()))
        assertTrue(SpendLedger.eligibleDuplicate(row, "₹", emptySet()))
        assertTrue(SpendLedger.eligibleDuplicate(row, "₹", setOf("metro")))
        assertFalse(SpendLedger.eligibleDuplicate(row, "₹", setOf("metro west")))
        assertFalse(SpendLedger.eligibleDuplicate(row.copy(currency = "USD"), "₹", emptySet()))
        assertFalse(SpendLedger.eligibleDuplicate(row.copy(amount = 0.0, sourceAmount = 19.99), "₹", emptySet()))
    }

    @Test fun alertMedianOnlyUsesVisiblePositiveNetAmountsWithinWindow() {
        val now = System.currentTimeMillis()
        val row = ExpenseEntity(amount = 1900.0, timestamp = now, merchantOrRecipient = "Metro")
        val ignored = listOf(row.copy(merchantOrRecipient = "Secret Shop"), row.copy(timestamp = now + 1),
            row.copy(timestamp = now - SpendLedger.MEDIAN_WINDOW_MS - 1), row.copy(isExcluded = true),
            row.copy(refundedAmount = 1900.0), row.copy(currency = "USD"), row.copy(category = "Self"))
        fun median(rows: List<ExpenseEntity>) = SpendLedger.observedMedian(rows, "₹", setOf("Secret Shop"), now)
        assertEquals(1900.0, SpendLedger.observedMedian(ignored, "₹", setOf("Secret"), now)!!, 0.0)
        assertEquals(null, median(ignored))
        assertEquals(100.0, median(ignored + row.copy(refundedAmount = 1800.0))!!, 0.0)
    }

    @Test fun currencyEqualTotalsDoNotExceedBudget() {
        assertEquals(PacingStatus.CAUTION, SpendLedger.classifyBudgetPacing(0.1 + 0.2, 0.3, 0.0, 12, 31))
        assertEquals(PacingStatus.OVER_PACED, SpendLedger.classifyBudgetPacing(0.31, 0.3, 0.0, 12, 31))
    }

    @Test fun recurringRequiresEligiblePositivePayment() {
        val charge = ExpenseEntity(amount = 850.0, merchantOrRecipient = "Store", category = "Groceries")
        assertTrue(charge.canStartRecurring("₹"))
        assertFalse(charge.copy(category = "Credit Card Bill").canStartRecurring("₹"))
        assertFalse(charge.copy(refundedAmount = 850.0).canStartRecurring("₹"))
        assertFalse(charge.copy(isExcluded = true).canStartRecurring("₹"))
    }

    @Test fun smsReviewRejectsInvalidTimesButAcceptsMissingTime() {
        val sms = "INR 19.99 spent at MARKET on 02/12/2026"
        for (time in listOf("25:65", "24:00", "12:60", "14:30:61", "13:01 pm", "13.30 p.m.", "00.15 AM", "23.65 PM", "2565 hrs")) {
            assertTrue(time, SmsParser.hasInvalidReviewTime("$sms at $time."))
        }
        for (suffix in listOf("", " at 23:59:59", " at 12:30 PM", " at 00:00", " at 09.30 p.m.", " at 2359 hrs")) {
            assertFalse(suffix, SmsParser.hasInvalidReviewTime(sms + suffix))
        }
    }

    @Test fun refundedRecurringPaymentLeavesPriorBillDue() {
        val prior = ExpenseEntity(id = 1, amount = 850.0, merchantOrRecipient = "Broadband",
            timestamp = 1793606400000L, monthKey = "2026-11", isRecurring = true)
        val payment = prior.copy(id = 2, monthKey = "2026-12", timestamp = 1796198400000L,
            portableId = "later", reconciledBillId = prior.portableId, refundedAmount = 850.0)
        fun bill(item: ExpenseEntity) = RecurringDetectionEngine.detectRecurringBills(
            listOf(prior, item), "2026-12"
        ).single()
        assertFalse(bill(payment).isPaidThisMonth)
        assertEquals(850.0, bill(payment.copy(reconciledBillId = null)).expectedAmount, 0.0)
        assertEquals(0.01, bill(payment.copy(refundedAmount = 849.99)).expectedAmount, 0.00001)
    }

    @Test fun percentagesUseCurrencyPrecisionAndAllowOverspend() {
        val spend = List(10) { 9.99 }.sum() + 0.10
        assertEquals(100, Formatters.percentUsed(spend, 100.0))
        assertEquals(150, Formatters.percentUsed(7500.0, 5000.0))
        assertEquals(99, Formatters.percentUsed(99.99, 100.0))
        assertEquals(0, Formatters.percentUsed(5.0, 0.0))
    }

    @Test fun currencyEditorOnlyRequestsActiveLimitsInSaveOrder() {
        val limits = activeCurrencyLimits(mapOf("Travel" to 52.0, "Food" to 0.0,
            "Self" to 100.0, "Credit Card Bill" to 90.0, "Books" to 31.0))
        assertEquals(listOf(31.0, 52.0), limits.values.toList())
        val change = CurrencyChangeDraft("$", listOf(1.0, 2.0, 3.0), limits.keys.toList())
        assertEquals(listOf("Books", "Travel"), change.labels.drop(3))
        assertEquals(5, change.fields.size)
    }

    @Test fun visibleAmountsFollowLocaleChangesAndKeepTinyChangesDistinct() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.US)
            assertEquals("<0.1", Formatters.changeMagnitude(-0.0098))
            assertEquals("0.1", Formatters.changeMagnitude(0.1))
            assertEquals("1,252.75", Formatters.formatNumber(1252.75))
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            val text = Formatters.formatNumber(1252.75)
            assertEquals("1.252,75", text)
            assertEquals(1252.75, com.example.util.InputValidation.parseEnteredAmount(text))
            assertEquals("<0,1", Formatters.changeMagnitude(0.0098))
            assertEquals("€1,25K", Formatters.formatCompactCurrency(1250.0, "€"))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }
}
