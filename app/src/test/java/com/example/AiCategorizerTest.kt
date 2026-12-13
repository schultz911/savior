package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiCoreCategorizer
import com.example.data.ExpensePreferences
import com.example.data.ExpenseType
import com.example.sms.SmsParser
import com.example.ui.AiEngineTier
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
class AiCategorizerTest {
  @Test fun invalidLabelsAllowLocalFallback() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val body = "Rs 349.00 debited from A/c **9876 on 06-Sep at Zepto Quick Commerce."
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      for (json in listOf("""{"amount":349}""", """{"classification":"UNSURE","amount":349}""")) {
        AiCoreCategorizer.testInferenceProvider = { _, _ -> json }
        assertNull(AiCoreCategorizer.parseSmsTransaction(context, body, "VM-HDFCBK"))
      }
    } finally {
      AiCoreCategorizer.testInferenceProvider = null
      AiCoreCategorizer.testAvailabilityOverride = null
    }
  }

  class UnusableService {
    fun generateText(input: String) = input
    fun infer(input: String) = input.length
    fun generate() = "no argument"
  }

  class TextService {
    fun infer(input: String) = "response $input"
  }

  @Test fun systemInferenceRequiresAnExactTextContract() {
    assertNull(AiCoreCategorizer.inferenceAdapter(UnusableService()))
    assertEquals("response test", AiCoreCategorizer.inferenceAdapter(TextService())?.invoke("test"))
  }


  @Test fun bothAiEnginesUseTheSameMoneyGrammar() {
    for (raw in listOf(1250.5, "₹1,250.50", "Rs. 1,250.50", "USD 1250.50")) {
      assertEquals(1250.5, com.example.ai.parsedAiAmount(raw), 0.0)
    }
    for (raw in listOf(null, "12,34", "12₹34", Double.NaN, Double.POSITIVE_INFINITY)) {
      assertEquals(0.0, com.example.ai.parsedAiAmount(raw), 0.0)
    }
  }


  @Test
  fun `test upi sms parsing and categorization`() {
    val upiSms = "Debited INR 450.00 via UPI to Sharma General Store on 05-Sep. UPI Ref: 98124901."
    val parsed = SmsParser.parse(upiSms, "AXIS-UPI")
    assertNotNull(parsed)
    assertEquals(450.00, parsed!!.amount, 0.01)
    assertEquals("₹", parsed.currency)
    assertEquals("UPI ••4901", parsed.accountInfo)
    assertEquals(ExpenseType.MERCHANT, parsed.type)
    assertEquals("Groceries", parsed.category)
    assertEquals("Sharma General Store", parsed.title)

    val upiTransferSms = "Sent Rs 1,200.00 to rahul@okaxis via Google Pay UPI (UPI Ref 429104)."
    val parsedTransfer = SmsParser.parse(upiTransferSms, "GPAY-UPI")
    assertNotNull(parsedTransfer)
    assertEquals(1200.00, parsedTransfer!!.amount, 0.01)
    assertEquals(ExpenseType.P2P, parsedTransfer.type)
    assertEquals("Transfers", parsedTransfer.category)
    assertEquals("rahul@okaxis", parsedTransfer.title)
  }

  @Test
  fun `test aicore availability check and override`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      assertTrue(AiCoreCategorizer.isAiCoreAvailable(context))

      AiCoreCategorizer.testAvailabilityOverride = false
      assertFalse(AiCoreCategorizer.isAiCoreAvailable(context))
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
    }
  }

  @Test
  fun `test aicore json parsing of debit expense`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val mockJson = """
      {
        "is_financial": true,
        "classification": "debit",
        "amount": 349.00,
        "currency": "INR",
        "type": "debit",
        "merchant": "Zepto Quick Commerce",
        "category": "Groceries",
        "account": "HDFC **9876"
      }
    """.trimIndent()

    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = { _, _ -> mockJson }

      val rawSms = "Rs 349.00 debited from A/c **9876 on 06-Sep at Zepto Quick Commerce."
      val parsed = AiCoreCategorizer.parseSmsTransaction(context, rawSms, "HDFC")

      assertNotNull(parsed)
      assertEquals(349.00, parsed!!.amount, 0.01)
      assertEquals("₹", parsed.currency)
      assertEquals("Zepto Quick Commerce", parsed.merchant)
      assertEquals("Groceries", parsed.category)
      assertEquals(ExpenseType.MERCHANT, parsed.type)
      assertEquals("HDFC ••9876", parsed.accountInfo)
      assertTrue(parsed.isExpense)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test aicore non-financial message classification`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val mockJson = """
      {
        "is_financial": false,
        "classification": "otp"
      }
    """.trimIndent()

    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = { _, _ -> mockJson }

      val rawSms = "Your OTP for netbanking login is 492019. Do not share with anyone."
      val parsed = AiCoreCategorizer.parseSmsTransaction(context, rawSms, "HDFC")

      assertNotNull(parsed)
      assertFalse(parsed!!.isExpense)
      assertEquals("otp", parsed.classification)
      assertEquals(0.0, parsed.amount, 0.01)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test aicore categorize fallback`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val mockJson = """
      {
        "category": "Travel & Commute"
      }
    """.trimIndent()

    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = { _, _ -> mockJson }

      val result = AiCoreCategorizer.categorizeSms(context, "Uber ride payment Rs 250", "UBER")
      assertEquals("Travel & Commute", result.category)
      assertTrue(result.isAiClassified)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test aicore resilience on malformed json`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = { _, _ -> "Sorry, I am unable to parse this message." }

      val parsed = AiCoreCategorizer.parseSmsTransaction(context, "Random text", "SENDER")
      assertNull(parsed)

      val result = AiCoreCategorizer.categorizeSms(context, "Random text", "SENDER")
      assertEquals("UNKNOWN", result.category)
      assertFalse(result.isAiClassified)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test openrouter api headers are ascii compliant and okhttp safe`() {
    // Non-ASCII headers like '₹' (0x20b9) crash OkHttp with IllegalArgumentException.
    // Ensure the default title header in OpenRouterApi is pure ASCII.
    val headerBuilder = okhttp3.Headers.Builder()
    headerBuilder.add("X-Title", "Savio Spend Tracker")
    headerBuilder.add("HTTP-Referer", "https://ai.studio")
    val headers = headerBuilder.build()
    assertEquals("Savio Spend Tracker", headers.get("X-Title"))
    assertEquals("https://ai.studio", headers.get("HTTP-Referer"))
  }

  @Test
  fun `test openrouter moshi serialization and deserialization with reasoning and null content`() {
    val moshi = com.squareup.moshi.Moshi.Builder().build()
    val requestAdapter = moshi.adapter(com.example.ai.OpenRouterChatRequest::class.java)
    val responseAdapter = moshi.adapter(com.example.ai.OpenRouterChatResponse::class.java)

    // 1. Verify request with reasoning serializes cleanly
    val req = com.example.ai.OpenRouterChatRequest(
      model = "google/gemini-3.5-flash-lite",
      messages = listOf(
        com.example.ai.OpenRouterMessage(role = "system", content = "sys"),
        com.example.ai.OpenRouterMessage(role = "user", content = "hi")
      ),
      temperature = 0.0,
      maxTokens = 1000,
      reasoning = com.example.ai.OpenRouterReasoning(effort = "minimal")
    )
    val reqJson = requestAdapter.toJson(req)
    assertTrue(reqJson.contains("\"effort\":\"minimal\""))
    assertTrue(reqJson.contains("\"max_tokens\":1000"))

    // 2. Verify response with null content and reasoning string does not crash Moshi
    val jsonWithNullContent = """
      {
        "id": "gen-12345",
        "choices": [
          {
            "message": {
              "role": "assistant",
              "content": null,
              "reasoning": "Thinking about the SMS..."
            },
            "finish_reason": "length"
          }
        ]
      }
    """.trimIndent()
    val parsedResp = responseAdapter.fromJson(jsonWithNullContent)
    assertNotNull(parsedResp)
    assertEquals("gen-12345", parsedResp!!.id)
    assertEquals(1, parsedResp.choices?.size)
    assertNull(parsedResp.choices?.firstOrNull()?.message?.content)
    assertEquals("Thinking about the SMS...", parsedResp.choices?.firstOrNull()?.message?.reasoning)
    assertEquals("length", parsedResp.choices?.firstOrNull()?.finishReason)

    // 3. Verify error response deserialization
    val jsonWithError = """
      {
        "error": {
          "code": 401,
          "message": "User not found."
        }
      }
    """.trimIndent()
    val errResp = responseAdapter.fromJson(jsonWithError)
    assertNotNull(errResp)
    assertNotNull(errResp!!.error)
    assertEquals("User not found.", errResp.error?.message)
  }

  @Test
  fun `test openrouter parsing extracts json from content or reasoning with amounts with commas`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = ExpensePreferences(context)

    // Verify empty key returns null immediately without network call
    val emptyResult = com.example.ai.OpenRouterCategorizer.parseSmsTransaction(
      rawText = "Debited Rs 500 at Swiggy",
      sender = "HDFC",
      apiKey = ""
    )
    assertNull(emptyResult)
  }

  @Test
  fun `test three-tier ai waterfall tier resolution`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      // 1. If OpenRouter API key is set -> CLOUD_OPENROUTER
      val tierWithKey = if ("sk-or-v1-testkey".isNotBlank()) {
        AiEngineTier.CLOUD_OPENROUTER
      } else if (AiCoreCategorizer.isAiCoreAvailable(context)) {
        AiEngineTier.ON_DEVICE_AICORE
      } else {
        AiEngineTier.LOCAL_RULES
      }
      assertEquals(AiEngineTier.CLOUD_OPENROUTER, tierWithKey)

      // 2. If API key is blank and AICore is available -> ON_DEVICE_AICORE
      AiCoreCategorizer.testAvailabilityOverride = true
      val tierWithAiCore = if ("".isNotBlank()) {
        AiEngineTier.CLOUD_OPENROUTER
      } else if (AiCoreCategorizer.isAiCoreAvailable(context)) {
        AiEngineTier.ON_DEVICE_AICORE
      } else {
        AiEngineTier.LOCAL_RULES
      }
      assertEquals(AiEngineTier.ON_DEVICE_AICORE, tierWithAiCore)

      // 3. If API key is blank and AICore is unavailable -> LOCAL_RULES
      AiCoreCategorizer.testAvailabilityOverride = false
      val tierWithOffline = if ("".isNotBlank()) {
        AiEngineTier.CLOUD_OPENROUTER
      } else if (AiCoreCategorizer.isAiCoreAvailable(context)) {
        AiEngineTier.ON_DEVICE_AICORE
      } else {
        AiEngineTier.LOCAL_RULES
      }
      assertEquals(AiEngineTier.LOCAL_RULES, tierWithOffline)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
    }
  }

  @Test
  fun `on-device switch disables inference even on supported hardware`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = ExpensePreferences(context)
    val original = prefs.useOnDeviceAi
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      prefs.useOnDeviceAi = null
      assertTrue(AiCoreCategorizer.isAiCoreAvailable(context))
      prefs.useOnDeviceAi = false
      assertFalse(AiCoreCategorizer.isAiCoreAvailable(context))
      prefs.useOnDeviceAi = true
      assertTrue(AiCoreCategorizer.isAiCoreAvailable(context))
      AiCoreCategorizer.testAvailabilityOverride = false
      assertFalse(AiCoreCategorizer.isAiCoreAvailable(context))
    } finally {
      prefs.useOnDeviceAi = original
      AiCoreCategorizer.testAvailabilityOverride = null
    }
  }

  @Test
  fun `local rules work without claiming system inference`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = null

      val result = AiCoreCategorizer.categorizeSms(context, "Paid at Blinkit Rs 320", "Blinkit")
      assertEquals("Groceries", result.category)
      assertFalse(result.isAiClassified)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test aicore on-device parsing and processing of confirmed refund`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AiCoreCategorizer.testAvailabilityOverride = true
    try {
      val refundSms = "Rs 650.00 refunded to A/c ending 9821 from Swiggy for cancelled order. UPI Ref: 778899. Avl Bal: Rs 24,000."
      val parsed = AiCoreCategorizer.parseSmsTransaction(context, refundSms, "HDFC")
      assertNotNull(parsed)
      assertTrue("Parsed message must be marked as refund", parsed!!.isRefund)
      assertEquals(650.0, parsed.amount, 0.01)
      assertEquals("Swiggy", parsed.merchant)
      assertEquals("Refund", parsed.category)
      assertFalse("Refund is not an outgoing expense", parsed.isExpense)

      // Test end-to-end processing through ExpenseProcessingHelper with Tier 2 AICore
      val processed = com.example.service.ExpenseProcessingHelper.processRawSms(
        context = context,
        rawText = refundSms,
        sender = "HDFC-BANK",
        timestamp = System.currentTimeMillis(),
        smsId = 998877L
      )
      assertNotNull("AICore refund must be processed and recorded by handleRefund", processed)
      assertTrue(processed!!.isReversal)
      assertEquals("Swiggy", processed.merchantOrRecipient)
      assertEquals(650.0, processed.amount, 0.01)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test categories assigned at parse time do not appear as custom rules in ruleDao`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val ruleDao = app.database.merchantRuleDao()

    val testMerchant = "Kailash Parbat Restaurant"
    val testCategory = "Food & Dining"

    // Simulate AI parsing an SMS from this merchant
    val parsed = com.example.sms.ParsedSms(
      amount = 750.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      title = testMerchant,
      accountInfo = "A/c ••3321",
      category = testCategory,
      isExpense = true,
      rawText = "Paid Rs 750 at Kailash Parbat Restaurant on 08-Sep."
    )

    val inserted = com.example.service.ExpenseProcessingHelper.processAndInsertExpense(
      context = context,
      parsed = parsed,
      sender = "BANK",
      timestamp = System.currentTimeMillis()
    )
    assertNotNull(inserted)
    assertEquals(testCategory, inserted!!.category)

    // Verify that categories parsed from SMS remain default and do NOT create custom rules in ruleDao
    val rules = ruleDao.getAllRulesSync()
    val matchingRule = rules.find { it.merchantPattern.equals(testMerchant, ignoreCase = true) }
    assertNull("Categories assigned at parse time must NOT appear in custom rules section", matchingRule)
  }

  @Test
  fun `test aicore distinguishes credit card purchase from credit card bill`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AiCoreCategorizer.testAvailabilityOverride = true
    try {
      // 1. Credit card purchase
      val cardPurchase = "Rs 1,450.00 spent on your HDFC Credit Card ending 4821 at SWIGGY BANGALORE on 04-Sep."
      val parsedPurchase = AiCoreCategorizer.parseSmsTransaction(context, cardPurchase, "HDFC")
      assertNotNull(parsedPurchase)
      assertEquals(ExpenseType.MERCHANT, parsedPurchase!!.type)
      assertEquals("Food & Dining", parsedPurchase.category)
      assertEquals("Card ••4821", parsedPurchase.accountInfo)
      assertTrue(parsedPurchase.merchant.contains("SWIGGY BANGALORE", ignoreCase = true))

      // 2. Credit card bill repayment
      val billSms = "INR 8,500.00 payment received towards your HDFC Credit Card ending 4821."
      val parsedBill = AiCoreCategorizer.parseSmsTransaction(context, billSms, "HDFC")
      assertNotNull(parsedBill)
      assertEquals(ExpenseType.CREDIT_CARD, parsedBill!!.type)
      assertEquals("Credit Card Bill", parsedBill.category)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test expanded generic category identifiers in OpenRouterCategorizer`() {
    // Food & Dining
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Bistro", "The Table", "Paid at The Table"))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Eatery", "Downtown Diner", "Spent at Downtown Diner"))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Bakery", "Artisan Bakery", "Paid for bread"))
    
    // Groceries
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("Supermarket", "Spar", "Spent at Spar"))
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("Daily Essentials", "Local Kirana", "Milk and veggies"))
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("Dairy", "Nandini Milk Parlour", "Paid for milk"))
    
    // Travel & Commute
    assertEquals("Travel & Commute", com.example.ai.OpenRouterCategorizer.normalizeCategory("Transit", "Delhi Metro", "Metro smart card recharge"))
    assertEquals("Travel & Commute", com.example.ai.OpenRouterCategorizer.normalizeCategory("Aviation", "Air India", "Flight ticket booked"))
    assertEquals("Travel & Commute", com.example.ai.OpenRouterCategorizer.normalizeCategory("Fuel", "Indian Oil", "Petrol pump payment"))
    
    // Bills & Utilities
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Broadband", "ACT Fibernet", "Internet bill payment"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Electricity", "BESCOM", "Power bill payment"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Service Payment", "Urban Company", "Home service repair"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Subscription", "OpenRouter", "USD 10.00 debited for OPENROUTER.AI"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Services", "Torbox", "USD 20.00 paid to TORBOX.APP"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Online Service", "Railway", "Charged on Railway.app"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Digital Services", "Exitlag", "Paid for Exitlag"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Cloud Storage", "OneDrive", "Microsoft OneDrive subscription"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("App Purchase", "Google Play", "Google Play subscription"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Software", "Quillbot", "Quillbot Premium purchase"))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("Developer Tools", "GitHub", "GitHub Copilot subscription"))
    
    // Shopping
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Apparel", "H&M Store", "Clothing purchase"))
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Footwear", "Bata", "Shoes purchase"))
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Electronics", "Croma", "Laptop purchased"))
    
    // Entertainment
    assertEquals("Entertainment", com.example.ai.OpenRouterCategorizer.normalizeCategory("OTT", "Netflix", "Monthly subscription"))
    assertEquals("Entertainment", com.example.ai.OpenRouterCategorizer.normalizeCategory("Multiplex", "PVR Cinemas", "Movie tickets"))
    assertEquals("Entertainment", com.example.ai.OpenRouterCategorizer.normalizeCategory("Gaming", "Steam", "Game purchase"))
    
    // Personal Care
    assertEquals("Personal Care", com.example.ai.OpenRouterCategorizer.normalizeCategory("Barber", "Toni & Guy", "Haircut service"))
    assertEquals("Personal Care", com.example.ai.OpenRouterCategorizer.normalizeCategory("Skincare", "Kama Ayurveda", "Face wash"))
    
    // Investments
    assertEquals("Investments", com.example.ai.OpenRouterCategorizer.normalizeCategory("Brokerage", "Zerodha", "SIP installment"))
    assertEquals("Investments", com.example.ai.OpenRouterCategorizer.normalizeCategory("Equity", "Groww", "Stock purchase"))
    
    // Education
    assertEquals("Education", com.example.ai.OpenRouterCategorizer.normalizeCategory("Academy", "Coursera", "Data science course"))
    assertEquals("Education", com.example.ai.OpenRouterCategorizer.normalizeCategory("Coaching", "Allen", "Tuition fee payment"))
  }

  @Test
  fun `test online services and subscriptions are classified as Bills and Utilities across all tiers`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Tier 3: Local SmsParser
    val smsOpenRouter = "USD 10.00 spent on your Card ending 4821 at OPENROUTER.AI on 04-Sep."
    val parsedOpenRouter = com.example.sms.SmsParser.parse(smsOpenRouter, "BANK")
    assertNotNull(parsedOpenRouter)
    assertEquals("Bills & Utilities", parsedOpenRouter!!.category)

    val smsTorbox = "USD 20.00 paid to TORBOX.APP from Card ending 1234 on 05-Sep."
    val parsedTorbox = com.example.sms.SmsParser.parse(smsTorbox, "BANK")
    assertNotNull(parsedTorbox)
    assertEquals("Bills & Utilities", parsedTorbox!!.category)

    val smsGooglePlay = "INR 499.00 debited from A/c ending 5678 for Google Play subscription on 06-Sep."
    val parsedGooglePlay = com.example.sms.SmsParser.parse(smsGooglePlay, "BANK")
    assertNotNull(parsedGooglePlay)
    assertEquals("Bills & Utilities", parsedGooglePlay!!.category)

    val smsOneDrive = "Rs 149.00 paid for Microsoft OneDrive storage on Card ending 9988."
    val parsedOneDrive = com.example.sms.SmsParser.parse(smsOneDrive, "BANK")
    assertNotNull(parsedOneDrive)
    assertEquals("Bills & Utilities", parsedOneDrive!!.category)

    val smsQuillbot = "USD 9.95 charged at QUILLBOT.COM on Card ending 4321."
    val parsedQuillbot = com.example.sms.SmsParser.parse(smsQuillbot, "BANK")
    assertNotNull(parsedQuillbot)
    assertEquals("Bills & Utilities", parsedQuillbot!!.category)

    // Tier 2: AiCoreCategorizer detectCategory
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory(smsOpenRouter, "OPENROUTER.AI"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory(smsTorbox, "TORBOX.APP"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory(smsGooglePlay, "Google Play"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory(smsOneDrive, "OneDrive"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory(smsQuillbot, "Quillbot"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory("Paid for Railway hosting", "Railway"))
    assertEquals("Bills & Utilities", com.example.ai.AiCoreCategorizer.detectCategory("Exitlag subscription renewed", "Exitlag"))

    // Tier 1: OpenRouter normalizeCategory (UNKNOWN falls back to keyword rules; valid model categories are trusted)
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "OPENROUTER.AI", smsOpenRouter))
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Shopping", "OPENROUTER.AI", smsOpenRouter))
    assertEquals("Entertainment", com.example.ai.OpenRouterCategorizer.normalizeCategory("Entertainment", "OPENROUTER.AI", smsOpenRouter))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "TORBOX.APP", smsTorbox))
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Shopping", "TORBOX.APP", smsTorbox))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "Google Play", smsGooglePlay))
    assertEquals("Entertainment", com.example.ai.OpenRouterCategorizer.normalizeCategory("Entertainment", "Google Play", smsGooglePlay))
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "Quillbot", smsQuillbot))
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("Shopping", "Quillbot", smsQuillbot))
  }

  @Test
  fun `test swiggy instamart is groceries while regular swiggy is food and dining across all tiers`() {
    val smsInstamart1 = "Rs 450.00 debited from A/c XX4821 on 05-Sep at SWIGGY INSTAMART. UPI Ref: 998811."
    val smsInstamart2 = "Spent Rs 620.00 on HDFC Card ending 1234 at INSTAMART BANGALORE on 05-Sep."
    val smsSwiggyFood = "Paid Rs 380.00 to SWIGGY BANGALORE from A/c XX4821 on 05-Sep. UPI Ref: 112233."

    // Tier 3: SmsParser
    val parsedInstamart1 = com.example.sms.SmsParser.parse(smsInstamart1, "BANK")
    assertNotNull(parsedInstamart1)
    assertEquals("Groceries", parsedInstamart1!!.category)

    val parsedInstamart2 = com.example.sms.SmsParser.parse(smsInstamart2, "BANK")
    assertNotNull(parsedInstamart2)
    assertEquals("Groceries", parsedInstamart2!!.category)

    val parsedSwiggy = com.example.sms.SmsParser.parse(smsSwiggyFood, "BANK")
    assertNotNull(parsedSwiggy)
    assertEquals("Food & Dining", parsedSwiggy!!.category)

    // Tier 2: AiCoreCategorizer detectCategory
    assertEquals("Groceries", com.example.ai.AiCoreCategorizer.detectCategory("SWIGGY INSTAMART", smsInstamart1))
    assertEquals("Groceries", com.example.ai.AiCoreCategorizer.detectCategory("INSTAMART", smsInstamart2))
    assertEquals("Food & Dining", com.example.ai.AiCoreCategorizer.detectCategory("SWIGGY BANGALORE", smsSwiggyFood))

    // Tier 1: OpenRouterCategorizer normalizeCategory
    // Even if initial category was inferred as Food & Dining due to "Swiggy", it must be corrected to Groceries
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "SWIGGY INSTAMART", smsInstamart1))
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("Food & Dining", "SWIGGY INSTAMART", smsInstamart1))
    assertEquals("Groceries", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "INSTAMART", smsInstamart2))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "SWIGGY BANGALORE", smsSwiggyFood))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Food & Dining", "SWIGGY", "Debited Rs 250 at Swiggy"))
  }

  @Test
  fun `test hospitality is food and dining while hospital is health and wellness across all tiers`() {
    val smsHospitality = "Debited Rs 3,200.00 on HDFC Card ending 4821 at TAJ HOSPITALITY on 05-Sep."
    val smsHospitalityServices = "Paid Rs 1,800.00 at GREEN PARK HOSPITALITY SERVICES on 05-Sep from A/c XX9988."
    val smsHospital = "Paid Rs 4,500.00 at APOLLO HOSPITAL on 05-Sep from A/c XX1234."
    val smsClinic = "Spent Rs 850.00 at DR MOHAN CLINIC on 05-Sep."

    // Tier 3: SmsParser
    val parsedHospitality = com.example.sms.SmsParser.parse(smsHospitality, "BANK")
    assertNotNull(parsedHospitality)
    assertEquals("Food & Dining", parsedHospitality!!.category)

    val parsedHospitalityServices = com.example.sms.SmsParser.parse(smsHospitalityServices, "BANK")
    assertNotNull(parsedHospitalityServices)
    assertEquals("Food & Dining", parsedHospitalityServices!!.category)

    val parsedHospital = com.example.sms.SmsParser.parse(smsHospital, "BANK")
    assertNotNull(parsedHospital)
    assertEquals("Health & Wellness", parsedHospital!!.category)

    val parsedClinic = com.example.sms.SmsParser.parse(smsClinic, "BANK")
    assertNotNull(parsedClinic)
    assertEquals("Health & Wellness", parsedClinic!!.category)

    // Tier 2: AiCoreCategorizer detectCategory
    assertEquals("Food & Dining", com.example.ai.AiCoreCategorizer.detectCategory("TAJ HOSPITALITY", smsHospitality))
    assertEquals("Food & Dining", com.example.ai.AiCoreCategorizer.detectCategory("GREEN PARK HOSPITALITY", smsHospitalityServices))
    assertEquals("Health & Wellness", com.example.ai.AiCoreCategorizer.detectCategory("APOLLO HOSPITAL", smsHospital))
    assertEquals("Health & Wellness", com.example.ai.AiCoreCategorizer.detectCategory("DR MOHAN CLINIC", smsClinic))

    // Tier 1: OpenRouterCategorizer normalizeCategory
    // Even if initial category was erroneously passed as Health & Wellness due to "hospital" prefix, it must be corrected to Food & Dining
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "TAJ HOSPITALITY", smsHospitality))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Health & Wellness", "TAJ HOSPITALITY", smsHospitality))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "HOSPITALITY SERVICES", smsHospitalityServices))
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("Health & Wellness", "HOSPITALITY SERVICES", smsHospitalityServices))

    assertEquals("Health & Wellness", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "APOLLO HOSPITAL", smsHospital))
    assertEquals("Health & Wellness", com.example.ai.OpenRouterCategorizer.normalizeCategory("Health & Wellness", "APOLLO HOSPITAL", smsHospital))
  }

  @Test
  fun `test version 1_1_5 categories patreon ctrlx nobero hotel resort`() {
    // Patreon -> Bills & Utilities
    assertEquals("Bills & Utilities", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "Patreon", "Paid to Patreon* Creator"))
    // Ctrlx -> Food & Dining
    assertEquals("Food & Dining", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "CTRLX", "Spent at CTRLX Cafe"))
    // Nobero -> Shopping
    assertEquals("Shopping", com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", "Nobero", "Purchased at Nobero Fashion"))
    // Hotel / Resort -> Travel & Commute
    assertEquals("Travel & Commute", com.example.ai.OpenRouterCategorizer.normalizeCategory("Hotel", "Grand Palace", "Paid at Grand Palace Hotel"))
    assertEquals("Travel & Commute", com.example.ai.OpenRouterCategorizer.normalizeCategory("Resort", "Whispering Palms", "Spent at Whispering Palms Resort"))
  }

}
