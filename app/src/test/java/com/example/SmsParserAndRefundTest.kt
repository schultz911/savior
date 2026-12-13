package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ExpenseType
import com.example.sms.SmsParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmsParserAndRefundTest {
    @Test fun inboxClaimsPaddedBroadcastAndPreservesDistinctIds() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
        val dao = app.database.expenseDao()
        val time = System.currentTimeMillis()
        val sender = "VM-HDFCBK"
        val body = "Debited Rs 750.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 06-Dec."
        val id = dao.insertExpense(com.example.data.ExpenseEntity(amount = 750.0,
            rawBody = "\r\n$body\t ", sender = sender, timestamp = time))
        val processor = com.example.service.ExpenseProcessingHelper
        assertNull(processor.processRawSms(app, body, sender, time + 1000, 84099L, true))
        assertEquals(84099L, dao.getExpenseById(id)!!.smsId)
        assertTrue(dao.hasRecordedSms(84099L, sender, time + 1000, body))
        assertNotNull(processor.processRawSms(app, body, sender, time + 2000, 84100L, true))
        assertEquals(2, dao.getAllExpensesSync().count { it.sender == sender })
    }

    @Test fun distinctMessageWithReusedId() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        app.preferences.openRouterApiKey = ""
        val now = System.currentTimeMillis()
        dao.insertExpense(com.example.data.ExpenseEntity(smsId = 14L, sender = "VM-SBIBNK",
            rawBody = "A/c XX1234 debited by INR 60 at Cafe", amount = 60.0,
            timestamp = now - 45L * 86400000))
        val sender = "VM-HDFCBK"
        val body = "Debited Rs 750.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 06-Dec."
        assertTrue(SmsParser.isCandidateFinancialSms(body, sender))
        assertEquals(750.0, SmsParser.parse(body, sender)!!.amount, 0.0)
        val reused = com.example.service.ExpenseProcessingHelper.processRawSms(app, body, sender, now, 14L, true)
        assertEquals(750.0, reused!!.amount, 0.0)
        assertNull(com.example.service.ExpenseProcessingHelper.processRawSms(app, body, sender, now, 14L, true))
        assertEquals(2, dao.getAllExpensesSync().count { it.smsId == 14L })
    }


  @Test
  fun cardUsedAtAlertIsRecognizedWithoutBankSender() {
    val message = "HSBC Credit Card xx9987 used at BLINKIT for INR 620.00 on 07/12/26. Avl limit INR 575945.46; due INR 10054.54. Call +914065118002 to report fraud."
    assertTrue(SmsParser.isCandidateFinancialSms(message))
    val parsed = SmsParser.parse(message)!!
    assertEquals(620.0, parsed.amount, 0.0)
    assertEquals("BLINKIT", parsed.title.uppercase())
  }

  @Test
  fun distinctSmsIdsWithEqualAmountsRemainSeparate() = runBlocking {
    val app = org.robolectric.RuntimeEnvironment.getApplication() as SpendTrackerApplication
    val timestamp = System.currentTimeMillis()
    val helper = com.example.service.ExpenseProcessingHelper
    val first = com.example.sms.SmsParser.parse("INR 500.00 debited from A/c XX1234 at STORE via UPI. Ref 100001", "BANK")!!
    assertNotNull(helper.processAndInsertExpense(app, first, "BANK", timestamp, 81001, isBatchSync = true))
    val second = first.copy(rawText = first.rawText.replace("100001", "100002"))
    assertNotNull(helper.processAndInsertExpense(app, second, "BANK", timestamp + 1000, 81002, isBatchSync = true))
  }

  @Test
  fun unresolvedBroadcastClaimsOnlyOneInboxIdForPurchasesAndRefunds() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
    val helper = com.example.service.ExpenseProcessingHelper
    val time = System.currentTimeMillis()
    val dao = app.database.expenseDao()
    listOf("INR 120 debited at QXZ", "Refund of INR 50 credited to your A/c XX4821 from ZOMATO.")
      .forEachIndexed { index, body ->
        val first = 84000L + index * 2
        val original = helper.processRawSms(app, body, "HDFCBK", time, 0L, true)!!
        repeat(2) { pass ->
          assertNull(helper.processRawSms(app, body, "HDFCBK", time + 1000, first, true))
          val next = helper.processRawSms(app, body, "HDFCBK", time + 40000, first + 1, true)
          assertEquals(pass == 0, next != null)
        }
        val claimed = dao.getExpenseById(original.id)!!
        assertEquals(first, claimed.smsId)
        assertEquals(time + 1000, claimed.timestamp)
        assertEquals(original.portableId, claimed.portableId)
        assertEquals(2, dao.getAllExpensesSync().count { it.rawBody == body })
      }
  }

  @Test
  fun merchantNamesAndCardPaymentWordingDoNotHidePurchases() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
    val helper = com.example.service.ExpenseProcessingHelper
    val whenPaid = System.currentTimeMillis()
    listOf(
      "INR 120 debited for debit card payment at QXZ",
      "INR 120 debited towards debit card payment at QXZ.",
      "INR 120 debited at QXZ. Your credit card bill is due on Monday.",
      "INR 120 debited for credit card payment at QXZ",
      "INR 120 debited at SELF STORE",
      "INR 120 debited at OWN ACCOUNTING",
      "INR 120 debited and paid to Self Checkout"
    ).forEachIndexed { index, text ->
      val parsed = SmsParser.parse(text, "HDFCBK")!!
      assertTrue(text, parsed.type != ExpenseType.CREDIT_CARD && parsed.type != ExpenseType.SELF)
      assertTrue(text, parsed.category != "Credit Card Bill" && parsed.category != "Self")
      val stored = helper.processAndInsertExpense(app, parsed, "HDFCBK", whenPaid + index, 83000L + index, isBatchSync = true)
      assertTrue(text, stored!!.isCountableSpend)
    }
    listOf("to own account", "to Self A/c XX9901", "to your linked Savings A/c XX9901", "to self").forEach {
      assertEquals(it, ExpenseType.SELF, SmsParser.parse("INR 120 transferred $it", "HDFCBK")!!.type)
    }
  }

  @Test
  fun separateCardPaymentsSurviveWhileMatchingReferencesDeduplicate() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
    val helper = com.example.service.ExpenseProcessingHelper
    val whenPaid = System.currentTimeMillis()
    val text = "Payment received of INR 2,500.00 towards your HDFC Credit Card ending 4821. UTR 123456789012"
    val first = SmsParser.parse(text, "HDFC-CARD")!!
    assertNotNull(helper.processAndInsertExpense(app, first, "HDFC-CARD", whenPaid, 91001, isBatchSync = true))
    val second = first.copy(rawText = text.replace("123456789012", "123456789013"))
    assertNotNull(helper.processAndInsertExpense(app, second, "HDFC-CARD", whenPaid + 1000, 91002, isBatchSync = true))
    assertNull(helper.processAndInsertExpense(app, first, "HDFC-BANK", whenPaid + 2000, 91003, isBatchSync = true))
  }

  @Test
  fun `test sms parser debits and spends`() {
    val chaseSms = "Your Chase card ending 4821 was charged $58.40 at WHOLE FOODS on Sep 04."
    val parsedChase = SmsParser.parse(chaseSms, "CHASE-ALERT")
    assertNotNull(parsedChase)
    assertEquals(58.40, parsedChase!!.amount, 0.01)
    assertEquals(ExpenseType.MERCHANT, parsedChase.type)
    assertTrue(parsedChase.title.contains("Whole Foods", ignoreCase = true))

    val zelleSms = "Bank of America: You sent $150.00 with Zelle to Sarah Miller."
    val parsedZelle = SmsParser.parse(zelleSms, "BOA-BANK")
    assertNotNull(parsedZelle)
    assertEquals(150.00, parsedZelle!!.amount, 0.01)
    assertEquals(ExpenseType.P2P, parsedZelle.type)
    assertEquals("Sarah Miller", parsedZelle.title)
  }

  @Test
  fun `test bank sms parses merchant or payee and never bank sender name`() {
    val hdfcSms = "Rs 1,450.00 debited from A/c **4821 on 04-Sep at SWIGGY BANGALORE. Avl Bal: Rs 48,250.00."
    val parsedHdfc = SmsParser.parse(hdfcSms, "VM-HDFCBK")
    assertNotNull(parsedHdfc)
    assertEquals("Swiggy Bangalore", parsedHdfc!!.title)
    org.junit.Assert.assertNotEquals("VM-HDFCBK", parsedHdfc.title)
    org.junit.Assert.assertNotEquals("HDFC", parsedHdfc.title)

    val sbiTransfer = "Dear SBI User, your A/c XX3391 debited by Rs 5,000.00 on 03-Sep towards Transfer to Ramesh Kumar."
    val parsedSbi = SmsParser.parse(sbiTransfer, "SBI-UPI")
    assertNotNull(parsedSbi)
    assertEquals("Ramesh Kumar", parsedSbi!!.title)
    assertEquals(ExpenseType.P2P, parsedSbi.type)
  }

  @Test
  fun `test credit card and self transfer detection`() {
    val ccBillSms = "Payment received of INR 8,500.00 towards your HDFC Credit Card ending 4821."
    val parsedCc = SmsParser.parse(ccBillSms, "HDFC-CARD")
    assertNotNull(parsedCc)
    assertEquals(ExpenseType.CREDIT_CARD, parsedCc!!.type)
    assertEquals("Credit Card Bill", parsedCc.category)

    val selfSms = "Transfer of INR 15,000.00 to your self savings account A/c 9901 is successful."
    val parsedSelf = SmsParser.parse(selfSms, "ICICI-ALERT")
    assertNotNull(parsedSelf)
    assertEquals(ExpenseType.SELF, parsedSelf!!.type)
    assertEquals("Self", parsedSelf.category)
  }

  @Test
  fun `test candidate financial sms filter`() {
    assertTrue(SmsParser.isCandidateFinancialSms("Debited INR 450.00 via UPI to Sharma", "AXIS-UPI"))
    assertTrue(SmsParser.isCandidateFinancialSms("Rs 1,450.00 debited from A/c **4821", "HDFC-BANK"))
    // OTP should NOT be candidate
    org.junit.Assert.assertFalse(SmsParser.isCandidateFinancialSms("Your OTP is 123456 to login", "HDFC-BANK"))
  }

  @Test
  fun `test refund and reversal sms parsing`() {
    val refundSms = "Refund of INR 850.00 credited to your A/c XX4821 from ZOMATO."
    val parsed = SmsParser.parse(refundSms, "HDFC-ALERT")
    assertNotNull(parsed)
    assertTrue(parsed!!.isRefund)
    assertEquals(850.00, parsed.amount, 0.01)
    assertEquals("Refund", parsed.category)
    assertTrue(parsed.title.contains("Zomato", ignoreCase = true))

    val reversalSms = "Reversal of Rs 350.00 processed for your transaction at Swiggy. Credited to UPI."
    val parsedReversal = SmsParser.parse(reversalSms, "AXIS-UPI")
    assertNotNull(parsedReversal)
    assertTrue(parsedReversal!!.isRefund)
    assertEquals(350.00, parsedReversal.amount, 0.01)
  }

  @Test
  fun `test sms catchup worker scheduling and notification add spend action`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      androidx.work.WorkManager.initialize(
        context,
        androidx.work.Configuration.Builder().setMinimumLoggingLevel(android.util.Log.DEBUG).build()
      )
    } catch (_: Exception) {}

    com.example.service.SmsCatchUpWorker.schedule(context)
    val workManager = androidx.work.WorkManager.getInstance(context)
    assertNotNull(workManager)

    assertEquals("com.example.savior.ACTION_ADD_SPEND", com.example.MainActivity.ACTION_ADD_SPEND)
    assertEquals("com.example.savior.ACTION_ADD_SPEND", com.example.service.LiveExpenditureNotificationService.ACTION_ADD_SPEND)
  }

  @Test
  fun `test spend breakup tally with net monthly expenditure considering refunds and reversals`() {
    val exp1 = com.example.data.ExpenseEntity(
      amount = 500.0,
      category = "Food & Dining",
      merchantOrRecipient = "Swiggy"
    )
    val exp2 = com.example.data.ExpenseEntity(
      amount = 1000.0,
      category = "Shopping",
      merchantOrRecipient = "Amazon",
      refundedAmount = 200.0 // Net 800.0
    )
    val refundExp = com.example.data.ExpenseEntity(
      amount = 300.0,
      category = "Shopping",
      merchantOrRecipient = "Amazon",
      isReversal = true // Net -300.0
    )
    val selfExp = com.example.data.ExpenseEntity(
      amount = 5000.0,
      category = "Self",
      type = ExpenseType.SELF
    )
    val ccExp = com.example.data.ExpenseEntity(
      amount = 10000.0,
      category = "Credit Card Bill",
      type = ExpenseType.CREDIT_CARD
    )
    val excludedExp = com.example.data.ExpenseEntity(
      amount = 400.0,
      category = "Groceries",
      isExcluded = true
    )

    val all = listOf(exp1, exp2, refundExp, selfExp, ccExp, excludedExp)
    val valid = all.filterNot { exp ->
      val isSelf = exp.type == ExpenseType.SELF || exp.category.equals("Self", ignoreCase = true)
      val isCc = exp.type == ExpenseType.CREDIT_CARD || exp.category.equals("Credit Card Bill", ignoreCase = true)
      exp.isExcluded || isSelf || isCc
    }

    // Net spend calculation
    val netMonthlyExpenditure = valid.sumOf { it.effectiveSpendAmount }.coerceAtLeast(0.0)
    assertEquals(1000.0, netMonthlyExpenditure, 0.01)

    // Category grouping
    val grouped = valid.groupBy { it.category }
      .mapValues { (_, list) -> list.sumOf { it.effectiveSpendAmount } }
      .filterValues { it > 0.0 }

    assertEquals(500.0, grouped["Food & Dining"] ?: 0.0, 0.01)
    assertEquals(500.0, grouped["Shopping"] ?: 0.0, 0.01)
    assertEquals(1000.0, grouped.values.sum(), 0.01)
  }

  @Test
  fun `test existsBySmsId and fast-path deduplication`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()

    val testSmsId = 987654321L
    assertFalse(dao.existsBySmsId(testSmsId))
    assertFalse(dao.existsBySmsId(0L))

    val entity = com.example.data.ExpenseEntity(
      smsId = testSmsId,
      amount = 250.0,
      merchantOrRecipient = "Test Cafe",
      category = "Food & Dining",
      sender = "VK-HDFCBK",
      timestamp = 1725700000000L
    )
    dao.insertExpense(entity)

    assertTrue(dao.existsBySmsId(testSmsId))
    assertFalse(dao.existsBySmsId(12345L))

    // Verify processRawSms short-circuits on known smsId
    val duplicateResult = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = "Rs 250.00 debited from A/c **1234 on 07-Sep at Test Cafe.",
      sender = "VK-HDFCBK",
      timestamp = 1725700000000L,
      smsId = testSmsId
    )
    assertNull(duplicateResult)
  }

  @Test
  fun `test placeholder merchant undo suppression logic`() {
    val placeholders = setOf(
      "merchant / payee",
      "transfer recipient",
      "unknown",
      "refund / reversal",
      "upi"
    )

    // A generic UPI message that SmsParser maps to "Merchant / Payee"
    val genericUpiSms = "Dear UPI user A/C *1234 debited by 100.0 on 07-09-26. Ref 12345."
    val parsed = SmsParser.parse(genericUpiSms, "HDFC")
    assertNotNull(parsed)
    val parsedTitle = parsed?.title

    val isPlaceholder = parsedTitle != null && parsedTitle.trim().lowercase() in placeholders
    assertTrue("Should be identified as placeholder merchant", isPlaceholder)

    // A recognized merchant
    val swiggySms = "Rs 450.00 debited from A/c **1234 on 06-Sep at Swiggy."
    val swiggyParsed = SmsParser.parse(swiggySms, "HDFC")
    assertNotNull(swiggyParsed)
    val swiggyTitle = swiggyParsed?.title
    val isSwiggyPlaceholder = swiggyTitle != null && swiggyTitle.trim().lowercase() in placeholders
    assertFalse("Swiggy should NOT be identified as placeholder", isSwiggyPlaceholder)
  }

  @Test
  fun `test numbers and phone numbers are suppressed from SmsParser merchants`() {
    val phoneSms = "Dear SBI User, your A/c ending 1234 has been debited by Rs. 500 on 12-05-24 by transfer to 9876543210 Ref 4123456789."
    val parsed = SmsParser.parse(phoneSms, "SBI")
    assertNotNull(parsed)
    val title = parsed?.title ?: ""
    assertFalse("Phone number must not be extracted as merchant name", title.contains("9876543210"))
    assertFalse("Phone number must not be pure digits", title.replace(" ", "").all { it.isDigit() })
    assertTrue("Should fallback to Transfer Recipient or placeholder", title.equals("Transfer Recipient", ignoreCase = true) || title.equals("Merchant / Payee", ignoreCase = true))
  }

  @Test
  fun `test originalMerchant storage and undo restoration`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()

    val sms = "Rs 850.00 debited from A/c **4321 on 08-Sep at Blue Tokai Coffee."
    val inserted = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = sms,
      sender = "HDFC-BANK",
      timestamp = 1725790000000L
    )
    assertNotNull(inserted)
    assertEquals("Blue Tokai Coffee", inserted?.merchantOrRecipient)
    assertEquals("Blue Tokai Coffee", inserted?.originalMerchant)

    // Simulate user editing merchant name to something custom
    val expenseId = inserted!!.id
    dao.updateMerchantName(expenseId, "Afternoon Meeting Coffee")
    val updated = dao.getExpenseById(expenseId)
    assertNotNull(updated)
    assertEquals("Afternoon Meeting Coffee", updated?.merchantOrRecipient)
    // originalMerchant must remain unchanged
    assertEquals("Blue Tokai Coffee", updated?.originalMerchant)

    // Undo action should restore to originalMerchant
    val targetUndoName = updated!!.originalMerchant
    dao.updateMerchantName(expenseId, targetUndoName)
    val restored = dao.getExpenseById(expenseId)
    assertNotNull(restored)
    assertEquals("Blue Tokai Coffee", restored?.merchantOrRecipient)
    assertEquals("Blue Tokai Coffee", restored?.originalMerchant)
  }

  @Test
  fun `test refund processing and refund reference messages are suppressed`() {
    val initiatedSms = "Dear Customer, your refund of Rs. 450 has been initiated. Refund ref no: 12345. It will be credited to your account in 2-4 business days."
    assertTrue(SmsParser.isRefundIntimationOrPending(initiatedSms))
    assertNull(SmsParser.parse(initiatedSms, "SWIGGY"))

    val processingSms = "Refund processing: Rs 300 will be refunded for order #123. Refund reference number: 8912839."
    assertTrue(SmsParser.isRefundIntimationOrPending(processingSms))
    assertNull(SmsParser.parse(processingSms, "VK-ZOMATO"))

    val refNumberOnlySms = "Refund Reference Number: 987654321 for your order refund of Rs 500."
    assertTrue(SmsParser.isRefundIntimationOrPending(refNumberOnlySms))
    assertNull(SmsParser.parse(refNumberOnlySms, "AMAZON"))

    val daysPendingSms = "Your refund request for Rs. 200 has been received and will reflect in 3-5 working days."
    assertTrue(SmsParser.isRefundIntimationOrPending(daysPendingSms))
    assertNull(SmsParser.parse(daysPendingSms, "FLIPKART"))
  }

  @Test
  fun `test actual refund messages parse correct merchant names`() {
    val sbiZomato = "Dear SBI User, your A/c ending 1234 has been credited by Rs. 500.00 on 08-Sep-26 towards refund from Zomato. UPI Ref 4123456789. Avl Bal: Rs 15,200.00."
    assertFalse(SmsParser.isRefundIntimationOrPending(sbiZomato))
    val parsedZomato = SmsParser.parse(sbiZomato, "SBI")
    assertNotNull(parsedZomato)
    assertTrue(parsedZomato!!.isRefund)
    assertEquals(500.0, parsedZomato.amount, 0.01)
    assertEquals("Zomato", parsedZomato.title)

    val hdfcSwiggy = "Dear Customer, INR 450.00 is credited to your A/c ending with 4821 on 08-Sep-26 towards reversal of txn at SWIGGY. Avl Bal: INR 48,700.00."
    val parsedSwiggy = SmsParser.parse(hdfcSwiggy, "HDFC")
    assertNotNull(parsedSwiggy)
    assertTrue(parsedSwiggy!!.isRefund)
    assertEquals(450.0, parsedSwiggy.amount, 0.01)
    assertEquals("Swiggy", parsedSwiggy.title)

    val kotakBlinkit = "Dear Customer, your Kotak Bank A/c ending 7890 is credited with Rs 300.00 on 08-Sep-26 towards refund for order at Blinkit. Avl Bal Rs 12,000."
    val parsedBlinkit = SmsParser.parse(kotakBlinkit, "KOTAK")
    assertNotNull(parsedBlinkit)
    assertTrue(parsedBlinkit!!.isRefund)
    assertEquals(300.0, parsedBlinkit.amount, 0.01)
    assertEquals("Blinkit", parsedBlinkit.title)

    val iciciFlipkart = "Dear Customer, your Account ending 5678 has been credited with INR 600.00 on 08-Sep-26. Info: BIL*REFUND*FLIPKART. Avl Balance is INR 25,000.00."
    val parsedFlipkart = SmsParser.parse(iciciFlipkart, "ICICI")
    assertNotNull(parsedFlipkart)
    assertTrue(parsedFlipkart!!.isRefund)
    assertEquals(600.0, parsedFlipkart.amount, 0.01)
    assertEquals("Flipkart", parsedFlipkart.title)

    val axisUber = "Your A/c 1234 is credited by Rs 250 on 06-Sep-26 by refund of UPI txn to Uber. UPI Ref 89128391."
    val parsedUber = SmsParser.parse(axisUber, "AXIS")
    assertNotNull(parsedUber)
    assertTrue(parsedUber!!.isRefund)
    assertEquals(250.0, parsedUber.amount, 0.01)
    assertEquals("Uber", parsedUber.title)

    val refundedSwiggy = "Rs 450.00 refunded to your account ending 1234 on 08-Sep from Swiggy. Avl Bal: Rs 15,200.00."
    assertFalse(SmsParser.isRefundIntimationOrPending(refundedSwiggy))
    val parsedRefSwiggy = SmsParser.parse(refundedSwiggy, "HDFC")
    assertNotNull(parsedRefSwiggy)
    assertTrue(parsedRefSwiggy!!.isRefund)
    assertEquals(450.0, parsedRefSwiggy.amount, 0.01)
    assertEquals("Swiggy", parsedRefSwiggy.title)

    val refundedBlinkit = "INR 300.00 has been refunded for order at Blinkit to card ending 5678."
    assertFalse(SmsParser.isRefundIntimationOrPending(refundedBlinkit))
    val parsedRefBlinkit = SmsParser.parse(refundedBlinkit, "SBI")
    assertNotNull(parsedRefBlinkit)
    assertTrue(parsedRefBlinkit!!.isRefund)
    assertEquals(300.0, parsedRefBlinkit.amount, 0.01)
    assertEquals("Blinkit", parsedRefBlinkit.title)

    val amazonRefund = "INR 1,299.00 has been credited to your HDFC Bank A/c xx1234 for refund from AMAZON PAY on 08-SEP-26. Bal: INR 12,345."
    val parsedAmazon = SmsParser.parse(amazonRefund, "HDFC")
    assertNotNull(parsedAmazon)
    assertTrue(parsedAmazon!!.isRefund)
    assertEquals(1299.0, parsedAmazon.amount, 0.01)
    assertEquals("Amazon PAY", parsedAmazon.title)

    val cancelledRideUber = "Dear Customer, refund of Rs 250.00 for your cancelled ride with Uber has been credited to your ICICI Bank account ending 9012."
    val parsedCancelledRide = SmsParser.parse(cancelledRideUber, "ICICI")
    assertNotNull(parsedCancelledRide)
    assertTrue(parsedCancelledRide!!.isRefund)
    assertEquals(250.0, parsedCancelledRide.amount, 0.01)
    assertEquals("Uber", parsedCancelledRide.title)

    val zomatoRefundCredited = "Dear Customer, a refund of INR 450.00 from ZOMATO has been credited to your A/c ending 1234 on 08-Sep-26."
    val parsedZomatoCredited = SmsParser.parse(zomatoRefundCredited, "SBI")
    assertNotNull(parsedZomatoCredited)
    assertTrue(parsedZomatoCredited!!.isRefund)
    assertEquals(450.0, parsedZomatoCredited.amount, 0.01)
    assertEquals("Zomato", parsedZomatoCredited.title)

    val dominosBil = "Credit Alert: INR 150.00 credited to A/c ending 1234 on 08-Sep-26. Info: BIL*REFUND*DOMINOS PIZZA."
    val parsedDominos = SmsParser.parse(dominosBil, "KOTAK")
    assertNotNull(parsedDominos)
    assertTrue(parsedDominos!!.isRefund)
    assertEquals(150.0, parsedDominos.amount, 0.01)
    assertEquals("Dominos Pizza", parsedDominos.title)

    val zaraCreditCard = "Refund of INR 899.00 has been credited to your credit card ending with 4567 towards purchase at ZARA on 05-Sep."
    val parsedZara = SmsParser.parse(zaraCreditCard, "HDFC")
    assertNotNull(parsedZara)
    assertTrue(parsedZara!!.isRefund)
    assertEquals(899.0, parsedZara.amount, 0.01)
    assertEquals("Zara", parsedZara.title)

    val bigBasketOrder = "Dear Customer, Rs 299.00 has been credited to your account towards refund for your order with BigBasket."
    val parsedBigBasket = SmsParser.parse(bigBasketOrder, "AXIS")
    assertNotNull(parsedBigBasket)
    assertTrue(parsedBigBasket!!.isRefund)
    assertEquals(299.0, parsedBigBasket.amount, 0.01)
    assertEquals("Bigbasket", parsedBigBasket.title)
  }

  @Test
  fun `test refund processRawSms preserves merchant name without matching debit`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val sms = "Dear Customer, INR 750.00 is credited to your A/c ending 9012 towards reversal of txn at Swiggy."
    val entity = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = sms,
      sender = "HDFC",
      timestamp = 1725800000000L
    )
    assertNotNull(entity)
    assertTrue(entity!!.isRefundOrReversal)
    assertEquals("Swiggy", entity.merchantOrRecipient)
    assertEquals("Swiggy", entity.originalMerchant)
    assertFalse("Refund must not be generic 'Refund / Reversal'", entity.merchantOrRecipient.equals("Refund / Reversal", ignoreCase = true))
  }

  @Test
  fun `test refund deduplication and debit matching`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()

    // 1. First record an original debit for Zomato
    val debitTimestamp = 1725700000000L
    val debit = com.example.data.ExpenseEntity(
      amount = 500.0,
      merchantOrRecipient = "Zomato",
      originalMerchant = "Zomato",
      accountInfo = "A/c 1234",
      category = "Food & Dining",
      sender = "HDFC-BANK",
      timestamp = debitTimestamp
    )
    val debitId = dao.insertExpense(debit)
    assertTrue(debitId > 0L)

    // Also record another debit with same amount (500.0) for Shell Petrol, to ensure merchant matching doesn't confuse them
    val shellDebit = com.example.data.ExpenseEntity(
      amount = 500.0,
      merchantOrRecipient = "Shell Petrol",
      originalMerchant = "Shell Petrol",
      category = "Fuel",
      sender = "HDFC-BANK",
      timestamp = debitTimestamp + 3600000L // 1 hour later
    )
    dao.insertExpense(shellDebit)
    val wrongAccount = debit.copy(
      portableId = java.util.UUID.randomUUID().toString(),
      accountInfo = "A/c 5678",
      timestamp = debitTimestamp + 10_000L
    )
    val wrongAccountId = dao.insertExpense(wrongAccount)

    // 2. An intimation SMS arrives first -> should be ignored completely
    val intimationSms = "Your refund of Rs. 500 for Zomato order has been initiated. Refund ref no: 8891238. Amount will be credited in 2-4 days."
    val intimationResult = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = intimationSms,
      sender = "ZOMATO",
      timestamp = debitTimestamp + 7200000L
    )
    assertNull("Refund intimation must be ignored", intimationResult)

    // 3. Now the actual bank settlement SMS arrives
    val bankCreditSms = "Dear SBI User, your A/c ending 1234 has been credited by Rs. 500.00 on 08-Sep-26 towards refund from Zomato. UPI Ref 4123456789. Avl Bal: Rs 15,200.00."
    val refundTimestamp = debitTimestamp + 10000000L
    val refundSmsId = 88776655L

    val refundResult = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = bankCreditSms,
      sender = "SBI",
      timestamp = refundTimestamp,
      smsId = refundSmsId
    )
    assertNotNull("Actual refund must be inserted", refundResult)
    assertEquals(500.0, refundResult?.amount)
    assertTrue(refundResult!!.isReversal)
    assertEquals("Zomato", refundResult.merchantOrRecipient)
    assertEquals("Food & Dining", refundResult.category)
    assertEquals(refundSmsId, refundResult.smsId)
    assertEquals(
      "Matched refund leaves the other-account debit and Shell Petrol in net spend",
      1000.0,
      com.example.engine.SpendLedger.summarizeNetSpend(dao.getAllExpensesSync()),
      0.01
    )

    // 4. Ingesting duplicate via SMS sync (same smsId or near-simultaneous SMS with unresolved ID) must be skipped
    val duplicateResult = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = bankCreditSms,
      sender = "SBI",
      timestamp = refundTimestamp + 1000L,
      smsId = refundSmsId
    )
    assertNull("Duplicate refund with same smsId must be skipped", duplicateResult)

    val duplicateByContent = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = bankCreditSms,
      sender = "SBI",
      timestamp = refundTimestamp + 2000L,
      smsId = 0L
    )
    assertNull("An unresolved replay of the same refund within two seconds must be skipped", duplicateByContent)
    assertEquals(debit.portableId, refundResult.refundPurchaseId)
    assertEquals(0.0, dao.getExpenseById(wrongAccountId)?.refundedAmount)
    val deleted = app.repository.deleteExpenses(listOf(refundResult.id))
    assertEquals(0.0, dao.getExpenseById(debitId)?.refundedAmount)
    app.repository.insertExpenses(deleted)
    assertEquals(500.0, dao.getExpenseById(debitId)?.refundedAmount)
  }

  @Test
  fun `only same-device restore preserves smsId for fast-path deduplication`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()
    val prefs = app.preferences
    val ruleDao = app.database.merchantRuleDao()

    val uniqueSmsId = 5544332211L
    val expense = com.example.data.ExpenseEntity(
      smsId = uniqueSmsId,
      amount = 320.0,
      merchantOrRecipient = "Starbucks Coffee",
      category = "Food & Dining",
      sender = "HDFC",
      timestamp = System.currentTimeMillis()
    )
    dao.insertExpense(expense)
    val other = expense.copy(smsId = uniqueSmsId + 1, portableId = java.util.UUID.randomUUID().toString())
    dao.insertExpense(other)
    assertTrue("Original expense must exist by smsId", dao.existsBySmsId(uniqueSmsId))

    val baos = java.io.ByteArrayOutputStream()
    val backupResult = com.example.util.DatabaseBackupHelper.createEncryptedBackup(
      dao = dao,
      preferences = prefs,
      passphrase = "test-passphrase-123",
      outputStream = baos,
      ruleDao = ruleDao
    )
    assertTrue(backupResult.isSuccess)

    // Clear database
    dao.clearAll()
    assertFalse("Cleared DB must not contain smsId", dao.existsBySmsId(uniqueSmsId))

    // Restore from backup
    val bais = java.io.ByteArrayInputStream(baos.toByteArray())
    val restoreResult = com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = bais,
      passphrase = "test-passphrase-123",
      dao = dao,
      preferences = prefs,
      ruleDao = ruleDao
    )
    assertTrue(restoreResult.isSuccess)

    assertFalse(dao.existsBySmsId(uniqueSmsId))
    assertEquals(setOf(expense.portableId, other.portableId), dao.getAllExpensesSync().map { it.portableId }.toSet())

    dao.clearAll()
    assertTrue(com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = java.io.ByteArrayInputStream(baos.toByteArray()),
      passphrase = "test-passphrase-123",
      dao = dao,
      preferences = prefs,
      ruleDao = ruleDao,
      preserveDeviceSmsIds = true
    ).isSuccess)
    assertTrue(dao.existsBySmsId(uniqueSmsId))
    assertEquals(0, com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = java.io.ByteArrayInputStream(baos.toByteArray()),
      passphrase = "test-passphrase-123",
      dao = dao,
      preferences = prefs,
      ruleDao = ruleDao
    ).getOrThrow())
    assertEquals(2, dao.getAllExpensesSync().size)
  }

  @Test
  fun `test account extraction distinguishes bank account from upi handle`() {
    val bankAccountSms = "Rs 1,450.00 debited from A/c **4821 on 04-Sep at SWIGGY BANGALORE. UPI Ref: 489218291. Avl Bal: Rs 48,250.00."
    val parsedBank = SmsParser.parse(bankAccountSms, "HDFC-BANK")
    assertNotNull(parsedBank)
    assertEquals("A/c ••4821", parsedBank!!.accountInfo)
    assertEquals(com.example.ui.models.InstrumentType.BANK_ACCOUNT, com.example.ui.models.InstrumentType.fromAccountInfo(parsedBank.accountInfo))

    val upiOnlySms = "Debited INR 450.00 via UPI to Sharma General Store on 05-Sep. UPI Ref: 98124901."
    val parsedUpi = SmsParser.parse(upiOnlySms, "AXIS-UPI")
    assertNotNull(parsedUpi)
    assertEquals("UPI ••4901", parsedUpi!!.accountInfo)
    assertEquals(com.example.ui.models.InstrumentType.UPI, com.example.ui.models.InstrumentType.fromAccountInfo(parsedUpi.accountInfo))
  }

  @Test
  fun `test credit card purchase is classified as merchant spend and not credit card bill`() {
    // 1. Purchase at merchant with credit card must be MERCHANT and categorized by merchant
    val cardSpendSms = "Thank you for using your HDFC Bank Credit Card ending 4821 for payment of Rs 1,450.00 at SWIGGY BANGALORE on 04-Sep. Avl Limit: Rs 48,250.00."
    val parsedSpend = SmsParser.parse(cardSpendSms, "HDFC")
    assertNotNull(parsedSpend)
    assertEquals(ExpenseType.MERCHANT, parsedSpend!!.type)
    assertEquals("Food & Dining", parsedSpend.category)
    assertEquals("Card ••4821", parsedSpend.accountInfo)
    assertTrue("Merchant name must be preserved from SMS", parsedSpend.title.contains("SWIGGY BANGALORE", ignoreCase = true))

    // 2. Spent on Axis Card at Amazon
    val axisCardAmazon = "Spent INR 6,890.00 on Axis Card ending 1004 at AMAZON INDIA on 01-Sep. Avl Limit: Rs 1,85,000.00."
    val parsedAmazon = SmsParser.parse(axisCardAmazon, "AXIS-BANK")
    assertNotNull(parsedAmazon)
    assertEquals(ExpenseType.MERCHANT, parsedAmazon!!.type)
    assertEquals("Shopping", parsedAmazon.category)
    assertEquals("Card ••1004", parsedAmazon.accountInfo)
    assertTrue(parsedAmazon.title.contains("AMAZON INDIA", ignoreCase = true))

    // 3. Payment received towards Credit Card is CREDIT_CARD bill repayment
    val cardBillSms = "Payment received of INR 8,500.00 towards your HDFC Bank Credit Card ending 4821 on 02-Sep."
    val parsedBill = SmsParser.parse(cardBillSms, "HDFC-CARD")
    assertNotNull(parsedBill)
    assertEquals(ExpenseType.CREDIT_CARD, parsedBill!!.type)
    assertEquals("Credit Card Bill", parsedBill.category)
  }

  @Test
  fun `test exact merchant name is preserved in transaction without unwanted auto-alias`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val exactSms = "Rs 350.00 paid to BLUE TOKAI COFFEE ROASTERS on 04-Sep from A/c ending 1234."
    val processed = com.example.service.ExpenseProcessingHelper.processRawSms(
      context = context,
      rawText = exactSms,
      sender = "HDFC",
      timestamp = System.currentTimeMillis(),
      smsId = 88112233L
    )
    assertNotNull(processed)
    assertEquals("Blue Tokai Coffee Roasters", processed!!.merchantOrRecipient)
    assertEquals("Blue Tokai Coffee Roasters", processed.originalMerchant)
  }

  @Test
  fun `test credit card bill grouping and null account sanitization in instrument intelligence`() {
    val cardType = com.example.ui.models.InstrumentType.fromAccountInfo("Credit Card Bills")
    assertEquals(com.example.ui.models.InstrumentType.CARD, cardType)

    val bankType = com.example.ui.models.InstrumentType.fromAccountInfo("A/c ••1234")
    assertEquals(com.example.ui.models.InstrumentType.BANK_ACCOUNT, bankType)

    val upiType = com.example.ui.models.InstrumentType.fromAccountInfo("UPI ••5678")
    assertEquals(com.example.ui.models.InstrumentType.UPI, upiType)

    val otherType = com.example.ui.models.InstrumentType.fromAccountInfo("Other / Cash")
    assertEquals(com.example.ui.models.InstrumentType.OTHER, otherType)
  }

  @Test
  fun `manual SMS review rejects impossible calendar dates`() {
    val prefix = "Rs.250.00 debited at Audit Market on "
    listOf("31/11/2026", "30 Feb 2026", "2026-04-31", "31/13/2026", "2026-01-32").forEach {
      assertTrue(it, SmsParser.hasInvalidReviewDate("$prefix$it at 21:30."))
    }
    listOf("30/11/2026", "29/02/2024", "2026-12-01", "01 Dec 2026").forEach {
      assertFalse(it, SmsParser.hasInvalidReviewDate("$prefix$it at 21:30."))
    }
    assertFalse(SmsParser.hasInvalidReviewDate("Rs.250.00 debited at Audit Market."))
  }

  @Test
  fun `dotted time periods survive review and timestamp extraction`() {
    for ((time, hour) in listOf("09:30 p.m." to 21, "09.30 p.m." to 21, "12:30 a.m." to 0, "12:30 p.m." to 12)) {
      val sms = "INR 19.99 spent at MARKET on 02/12/2026 at $time"
      assertFalse(time, SmsParser.hasInvalidReviewTime(sms))
      val calendar = java.util.Calendar.getInstance().apply { timeInMillis = SmsParser.extractDateTime(sms)!! }
      assertEquals(time, hour, calendar.get(java.util.Calendar.HOUR_OF_DAY))
      assertEquals(time, 30, calendar.get(java.util.Calendar.MINUTE))
    }
  }

  @Test
  fun `all date formats agree and named dates have priority`() {
    val expected = java.util.Calendar.getInstance().apply {
      clear()
      set(2026, java.util.Calendar.SEPTEMBER, 4, 12, 0, 0)
    }.timeInMillis
    for (date in listOf("04 Sep 2026", "Sep 04, 2026", "04/09/26", "2026-09-04",
        "04/10/2026 for purchase dated 04 Sep 2026")) {
      assertEquals(date, expected, SmsParser.extractDateTime("INR 120 debited on $date", expected))
    }
  }

  @Test
  fun `test sms parser extracts date and time accurately`() {
    val refCal = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.SEPTEMBER, 12, 12, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val refTime = refCal.timeInMillis

    // 1. Day-Month: "04-Sep" without explicit year or time -> Sep 4, 2026 at 12:00:00
    val sms1 = "Rs 1,450.00 debited from A/c **4821 on 04-Sep at SWIGGY BANGALORE. Avl Bal: Rs 48,250.00."
    val ts1 = SmsParser.extractDateTime(sms1, refTime)
    assertNotNull(ts1)
    val cal1 = java.util.Calendar.getInstance().apply { timeInMillis = ts1!! }
    assertEquals(2026, cal1.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.SEPTEMBER, cal1.get(java.util.Calendar.MONTH))
    assertEquals(4, cal1.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(12, cal1.get(java.util.Calendar.HOUR_OF_DAY))
    assertEquals(0, cal1.get(java.util.Calendar.MINUTE))

    // 2. Day-Month-Year with explicit 24h time: "04-Sep-2024 at 14:30:15"
    val sms2 = "Your card was charged $45.00 on 04-Sep-2024 at 14:30:15 at Trader Joe's."
    val ts2 = SmsParser.extractDateTime(sms2, refTime)
    assertNotNull(ts2)
    val cal2 = java.util.Calendar.getInstance().apply { timeInMillis = ts2!! }
    assertEquals(2024, cal2.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.SEPTEMBER, cal2.get(java.util.Calendar.MONTH))
    assertEquals(4, cal2.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(14, cal2.get(java.util.Calendar.HOUR_OF_DAY))
    assertEquals(30, cal2.get(java.util.Calendar.MINUTE))
    assertEquals(15, cal2.get(java.util.Calendar.SECOND))

    // 3. Numeric DMY format with 12h PM time: "03/09/2026 at 02:45 PM"
    val sms3 = "Debited INR 500 on 03/09/2026 at 02:45 PM via UPI to Coffee Day."
    val ts3 = SmsParser.extractDateTime(sms3, refTime)
    assertNotNull(ts3)
    val cal3 = java.util.Calendar.getInstance().apply { timeInMillis = ts3!! }
    assertEquals(2026, cal3.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.SEPTEMBER, cal3.get(java.util.Calendar.MONTH))
    assertEquals(3, cal3.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(14, cal3.get(java.util.Calendar.HOUR_OF_DAY))
    assertEquals(45, cal3.get(java.util.Calendar.MINUTE))

    // 4. ISO format: "2026-09-02 18:20:00"
    val sms4 = "Spent Rs 250 on 2026-09-02 18:20:00 at Chai Point."
    val ts4 = SmsParser.extractDateTime(sms4, refTime)
    assertNotNull(ts4)
    val cal4 = java.util.Calendar.getInstance().apply { timeInMillis = ts4!! }
    assertEquals(2026, cal4.get(java.util.Calendar.YEAR))
    assertEquals(java.util.Calendar.SEPTEMBER, cal4.get(java.util.Calendar.MONTH))
    assertEquals(2, cal4.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(18, cal4.get(java.util.Calendar.HOUR_OF_DAY))
    assertEquals(20, cal4.get(java.util.Calendar.MINUTE))

    // 5. Month-Day format: "Sep 05"
    val sms5 = "Your Chase card was charged $12.00 at STARBUCKS on Sep 05."
    val ts5 = SmsParser.extractDateTime(sms5, refTime)
    assertNotNull(ts5)
    val cal5 = java.util.Calendar.getInstance().apply { timeInMillis = ts5!! }
    assertEquals(5, cal5.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(java.util.Calendar.SEPTEMBER, cal5.get(java.util.Calendar.MONTH))

    // 6. No date or time present -> returns null
    val smsNoDate = "Sent Rs 1,200.00 to rahul@okaxis via Google Pay UPI (UPI Ref 429104)."
    val tsNull = SmsParser.extractDateTime(smsNoDate, refTime)
    assertNull(tsNull)

    // 7. Verify ParsedSms carries parsedTimestamp
    val parsed = SmsParser.parse(sms1, "HDFC-BANK")
    assertNotNull(parsed)
    assertEquals(ts1, parsed!!.parsedTimestamp)
  }

  @Test
  fun `test manual sms parsed date chronological order`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()
    dao.clearAll()

    val prefs = app.preferences
    val repo = app.repository

    // Setup: Create two anchor transactions: Today (Sep 12) and 10 days ago (Sep 02)
    val cal12 = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.SEPTEMBER, 12, 10, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val cal02 = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.SEPTEMBER, 2, 10, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }

    val expToday = com.example.data.ExpenseEntity(
      amount = 100.0,
      timestamp = cal12.timeInMillis,
      merchantOrRecipient = "Today Store"
    )
    val expOlder = com.example.data.ExpenseEntity(
      amount = 200.0,
      timestamp = cal02.timeInMillis,
      merchantOrRecipient = "Old Store"
    )
    dao.insertExpense(expToday)
    dao.insertExpense(expOlder)

    // Manual SMS with date 05-Sep at 15:30:00 (which is chronologically between Sep 12 and Sep 02)
    val manualSms = "Debited INR 450.00 via UPI to Sharma General Store on 05-Sep at 15:30:00. UPI Ref: 98124901."
    val success = repo.parseAndAddMessage(manualSms, "AXIS-UPI")
    assertTrue(success)

    val allExpenses = dao.getAllExpensesSync()
    assertEquals(3, allExpenses.size)

    // Verify ordering is strictly descending by timestamp
    assertEquals("Today Store", allExpenses[0].merchantOrRecipient)
    assertEquals("Sharma General Store", allExpenses[1].merchantOrRecipient)
    assertEquals("Old Store", allExpenses[2].merchantOrRecipient)

    // Verify exact parsed timestamp of the middle transaction
    val middleCal = java.util.Calendar.getInstance().apply { timeInMillis = allExpenses[1].timestamp }
    assertEquals(5, middleCal.get(java.util.Calendar.DAY_OF_MONTH))
    assertEquals(java.util.Calendar.SEPTEMBER, middleCal.get(java.util.Calendar.MONTH))
    assertEquals(15, middleCal.get(java.util.Calendar.HOUR_OF_DAY))
    assertEquals(30, middleCal.get(java.util.Calendar.MINUTE))
  }

  @Test
  fun `test velocity pacing spend accumulation with refunds preceding debits`() {
    // Simulate transactions in descending order by timestamp:
    // Trans 1 (newer): Refund of Rs 500
    // Trans 2 (older): Debit of Rs 1200
    val now = System.currentTimeMillis()
    val refund = com.example.data.ExpenseEntity(
      id = 1L,
      merchantOrRecipient = "Amazon Refund",
      amount = 500.0,
      currency = "INR",
      category = "Refund",
      timestamp = now,
      rawBody = "Refund of Rs 500",
      sender = "AMZN",
      accountInfo = "••4821",
      type = ExpenseType.MERCHANT,
      isReversal = true
    )
    val debit = com.example.data.ExpenseEntity(
      id = 2L,
      merchantOrRecipient = "Amazon Purchase",
      amount = 1200.0,
      currency = "INR",
      category = "Shopping",
      timestamp = now - 3600_000L,
      rawBody = "Spent Rs 1200",
      sender = "AMZN",
      accountInfo = "••4821",
      type = ExpenseType.MERCHANT,
      isReversal = false
    )

    // Process descending as Room returns them
    val transactions = listOf(refund, debit)
    var currentMonthTotal = 0.0
    for (t in transactions) {
      if (!t.isExcluded && t.type != ExpenseType.SELF && t.type != ExpenseType.CREDIT_CARD) {
        if (t.isRefundOrReversal) {
          currentMonthTotal -= t.amount
        } else {
          currentMonthTotal += t.amount
        }
      }
    }
    currentMonthTotal = currentMonthTotal.coerceAtLeast(0.0)

    // Expected: -500 + 1200 = 700 (NOT premature coercion to 0 on refund leading to 1200)
    assertEquals(700.0, currentMonthTotal, 0.001)
  }
}
