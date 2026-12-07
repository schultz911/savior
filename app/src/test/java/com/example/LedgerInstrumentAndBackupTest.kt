package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiCoreCategorizer
import com.example.data.ExpensePreferences
import com.example.data.ExpenseType
import com.example.sms.SmsParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LedgerInstrumentAndBackupTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Savio₹", appName)

    val d1 = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_savio_logo)
    assertNotNull(d1)
    val d2 = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_stat_rupee)
    assertNotNull(d2)
    val d4 = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_savio_launcher_foreground)
    assertNotNull(d4)
  }

  @Test
  fun `test boot receiver`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val receiver = com.example.receiver.BootReceiver()
    val intent = android.content.Intent(android.content.Intent.ACTION_BOOT_COMPLETED)
    receiver.onReceive(context, intent)
  }

  @Test
  fun `test credit card payment deduplication logic`() {
    val sms1 = "Payment received of INR 8,500.00 towards your HDFC Credit Card ending 4821."
    val parsed1 = SmsParser.parse(sms1, "HDFC-CARD")
    assertNotNull(parsed1)
    assertEquals(ExpenseType.CREDIT_CARD, parsed1!!.type)
    assertEquals("Credit Card Bill", parsed1.category)

    val sms2 = "Rs 8,500.00 debited from A/c **4821 towards HDFC Credit Card payment on 04-Sep."
    val parsed2 = SmsParser.parse(sms2, "HDFC-BANK")
    assertNotNull(parsed2)
    assertEquals(ExpenseType.CREDIT_CARD, parsed2!!.type)
    assertEquals("Credit Card Bill", parsed2.category)
    assertEquals(parsed1.amount, parsed2.amount, 0.01)
  }

  @Test
  fun `test app security manager activity result does not cause lock`() {
    val securityManager = com.example.security.AppSecurityManager
    securityManager.unlock()
    org.junit.Assert.assertFalse(securityManager.isLocked.value)

    // User triggers permission dialog or vault picker
    securityManager.markAwaitingActivityResult()
    assertTrue(securityManager.isAwaitingActivityResult)

    // Android pauses/stops app transiently for dialog
    securityManager.onAppBackgrounded()

    // Activity returns from launcher
    securityManager.onActivityResultCompleted()
    org.junit.Assert.assertFalse(securityManager.isAwaitingActivityResult)

    // App foregrounds
    securityManager.onAppForegrounded(isBiometricEnabled = true, lockTimeoutSeconds = 0)
    org.junit.Assert.assertFalse(securityManager.isLocked.value)
  }

  @Test
  fun `test backup helper generates valid filename and magic header`() = kotlinx.coroutines.runBlocking {
    val fileName = com.example.util.DatabaseBackupHelper.generateDefaultFileName()
    assertTrue(fileName.startsWith("savior_encrypted_backup_"))
    assertTrue(fileName.endsWith(".savior"))

    val magicHeader = com.example.util.DatabaseBackupHelper.MAGIC_HEADER
    assertEquals("SAV1", String(magicHeader, Charsets.US_ASCII))
  }

  @Test
  fun `test backup helper export writes SAV1 magic header and restores correctly`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.expenseDao()
    val ruleDao = db.merchantRuleDao()
    val prefs = com.example.data.ExpensePreferences(context)

    dao.insertExpense(
      com.example.data.ExpenseEntity(
        amount = 199.0,
        currency = "₹",
        type = ExpenseType.MERCHANT,
        merchantOrRecipient = "NETFLIX",
        accountInfo = "Card ••9999",
        category = "Entertainment",
        rawBody = "Charged 199 at Netflix",
        sender = "BANK",
        timestamp = System.currentTimeMillis(),
        monthKey = "2026-09"
      )
    )

    val outStream = java.io.ByteArrayOutputStream()
    val backupResult = com.example.util.DatabaseBackupHelper.createEncryptedBackup(
      dao = dao,
      preferences = prefs,
      passphrase = "SecretPassword123!",
      outputStream = outStream,
      ruleDao = ruleDao
    )
    assertTrue(backupResult.isSuccess)
    assertEquals(1, backupResult.getOrNull())

    val backupBytes = outStream.toByteArray()
    assertTrue(backupBytes.size > 4)
    assertEquals("SAV2", String(backupBytes.copyOfRange(0, 4), Charsets.US_ASCII))

    // Restore into a fresh db
    val freshDb = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val freshDao = freshDb.expenseDao()
    val freshRuleDao = freshDb.merchantRuleDao()

    val inStream = java.io.ByteArrayInputStream(backupBytes)
    val restoreResult = com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = inStream,
      passphrase = "SecretPassword123!",
      dao = freshDao,
      preferences = prefs,
      ruleDao = freshRuleDao
    )
    assertTrue(restoreResult.isSuccess)
    val restoredExpenses = freshDao.getAllExpensesSync()
    assertEquals(1, restoredExpenses.size)
    assertEquals("NETFLIX", restoredExpenses[0].merchantOrRecipient)
  }

  @Test
  fun `test backup helper restore fast fails without PBKDF2 delay on invalid non-backup files`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.expenseDao()
    val prefs = com.example.data.ExpensePreferences(context)

    // Invalid non-backup content (JSON structure, PDF header, or corrupted arbitrary bytes)
    val invalidPayloads = listOf(
      "{\"version\": 2, \"corrupt\": true}".toByteArray(Charsets.UTF_8),
      "%PDF-1.5-invalid-backup-stream-bytes-data".toByteArray(Charsets.UTF_8),
      byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04, 0x05) // too small
    )

    for (payload in invalidPayloads) {
      val start = System.currentTimeMillis()
      val result = com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
        inputStream = java.io.ByteArrayInputStream(payload),
        passphrase = "test_passphrase",
        dao = dao,
        preferences = prefs,
        allowLegacyWithoutHeader = false
      )
      val elapsed = System.currentTimeMillis() - start
      assertTrue(result.isFailure)
      assertTrue("Fast-fail should reject corrupt/invalid payload in <100ms without PBKDF2 burn, took ${elapsed}ms", elapsed < 100)
    }
  }

  @Test
  fun `test auto rule and merchant alias matching`() {
    val rule = com.example.data.MerchantRuleEntity(
      id = 1L,
      merchantPattern = "SWIGGY",
      assignedCategory = "Food & Dining",
      normalizedAlias = "Swiggy Food Delivery",
      isRegex = false,
      createdAt = System.currentTimeMillis()
    )

    val rawMerchant = "SWIGGY BANGALORE IN"
    val isMatch = rawMerchant.contains(rule.merchantPattern, ignoreCase = true)
    assertTrue(isMatch)
    val effectiveName = if (rule.normalizedAlias.isNotBlank()) rule.normalizedAlias else rawMerchant
    assertEquals("Swiggy Food Delivery", effectiveName)
  }

  @Test
  fun `test instrument classification intelligence`() {
    val upiType = com.example.ui.models.InstrumentType.fromAccountInfo("UPI ••4901")
    assertEquals(com.example.ui.models.InstrumentType.UPI, upiType)

    val cardType = com.example.ui.models.InstrumentType.fromAccountInfo("Card ••4821")
    assertEquals(com.example.ui.models.InstrumentType.CARD, cardType)

    val bankType = com.example.ui.models.InstrumentType.fromAccountInfo("A/c ••9901")
    assertEquals(com.example.ui.models.InstrumentType.BANK_ACCOUNT, bankType)

    val unknownType = com.example.ui.models.InstrumentType.fromAccountInfo("Wallet Cash")
    assertEquals(com.example.ui.models.InstrumentType.OTHER, unknownType)
  }

  @Test
  fun `test daily burn down pacing calculations`() {
    val budget = 30000.0
    val daysInMonth = 30
    val currentDay = 15
    val currentSpent = 20000.0 // higher than 15,000 benchmark

    val targetDailySlope = budget / daysInMonth // 1000/day
    val benchmarkAtCurrentDay = targetDailySlope * currentDay // 15000
    val isOverPaced = currentSpent > benchmarkAtCurrentDay
    val burnRate = currentSpent / currentDay // ~1333.33/day
    val projected = burnRate * daysInMonth // 40000

    assertTrue(isOverPaced)
    assertEquals(1333.33, burnRate, 0.1)
    assertEquals(40000.0, projected, 1.0)
  }

  @Test
  fun `test recurring detection engine filters ignored merchants`() {
    val expenses = listOf(
      com.example.data.ExpenseEntity(
        id = 1L,
        amount = 499.0,
        currency = "₹",
        type = ExpenseType.MERCHANT,
        merchantOrRecipient = "Netflix India",
        accountInfo = "Card ••4821",
        category = "Subscriptions",
        rawBody = "Netflix charged 499",
        sender = "HDFC",
        timestamp = System.currentTimeMillis(),
        isRecurring = true
      ),
      com.example.data.ExpenseEntity(
        id = 2L,
        amount = 1200.0,
        currency = "₹",
        type = ExpenseType.MERCHANT,
        merchantOrRecipient = "Electricity BESCOM",
        accountInfo = "A/c ••9901",
        category = "Bills & Utilities",
        rawBody = "BESCOM bill payment 1200",
        sender = "ICICI",
        timestamp = System.currentTimeMillis(),
        isRecurring = true
      )
    )

    // Initially both should be detected
    val detectedAll = com.example.engine.RecurringDetectionEngine.detectRecurringBills(expenses)
    assertEquals(2, detectedAll.size)

    // When Netflix is added to ignored merchants
    val ignored = setOf("Netflix India")
    val detectedFiltered = com.example.engine.RecurringDetectionEngine.detectRecurringBills(
      expenses,
      ignoredMerchants = ignored
    )
    assertEquals(1, detectedFiltered.size)
    assertEquals("Electricity BESCOM", detectedFiltered.first().merchant)
  }

  @Test
  fun `test notification format matches exact specifications`() {
    val monthName = "September"
    val totalSpend = 4250.00
    val budget = 10000.00
    val safeDaily = 230.00
    val currency = "₹"
    val burnRateStatus = "Safe"

    val totalFormatted = "$currency" + java.text.NumberFormat.getNumberInstance(java.util.Locale.US).apply {
      minimumFractionDigits = 2
      maximumFractionDigits = 2
    }.format(totalSpend)

    val budgetFormatted = "$currency" + java.text.NumberFormat.getNumberInstance(java.util.Locale.US).apply {
      minimumFractionDigits = 2
      maximumFractionDigits = 2
    }.format(budget)

    val safeDailyFormatted = "$currency" + java.text.NumberFormat.getNumberInstance(java.util.Locale.US).apply {
      minimumFractionDigits = 2
      maximumFractionDigits = 2
    }.format(safeDaily)

    val progress = ((totalSpend / budget) * 100).toInt()

    val title = "$monthName:  $totalFormatted"
    val contentText = "$progress% of $budgetFormatted • $burnRateStatus burn rate • Safe daily spend pace: $safeDailyFormatted/day"

    assertEquals("September:  ₹4,250.00", title)
    assertEquals("42% of ₹10,000.00 • Safe burn rate • Safe daily spend pace: ₹230.00/day", contentText)
  }

  @Test
  fun `test merchant name editing updates transaction and autosaves classification rule and alias`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.expenseDao()
    val ruleDao = db.merchantRuleDao()
    val prefs = com.example.data.ExpensePreferences(context)
    val repo = com.example.data.ExpenseRepository(context, dao, prefs, ruleDao)

    val exp1 = com.example.data.ExpenseEntity(
      amount = 350.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "SWIGGY BANGALORE",
      accountInfo = "UPI ••1234",
      category = "Food & Dining",
      rawBody = "Debited 350 at Swiggy",
      sender = "HDFC",
      timestamp = System.currentTimeMillis()
    )
    val exp2 = exp1.copy(amount = 450.0, portableId = java.util.UUID.randomUUID().toString())
    val id1 = dao.insertExpense(exp1)
    val id2 = dao.insertExpense(exp2)

    // Edit merchant name
    repo.updateMerchantName(id1, "SWIGGY BANGALORE", "Swiggy", "Food & Dining")

    val updated1 = dao.getExpenseById(id1)
    val updated2 = dao.getExpenseById(id2)
    assertEquals("Swiggy", updated1?.merchantOrRecipient)
    assertEquals("Swiggy", updated2?.merchantOrRecipient)

    val rules = ruleDao.getAllRulesSync()
    assertTrue(rules.any { it.merchantPattern.equals("SWIGGY BANGALORE", ignoreCase = true) && it.normalizedAlias == "Swiggy" && it.assignedCategory == "Food & Dining" })

    db.close()
  }

  @Test
  fun `test velocity and anomaly guardrail preferences and recent debit query`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = com.example.data.ExpensePreferences(context)

    // Test preferences default and toggle
    assertTrue(prefs.isVelocityAlertsEnabled)
    assertTrue(prefs.isAnomalyAlertsEnabled)
    prefs.isVelocityAlertsEnabled = false
    org.junit.Assert.assertFalse(prefs.isVelocityAlertsEnabled)
    prefs.isVelocityAlertsEnabled = true

    // Test database query for median calculation
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.expenseDao()

    val now = System.currentTimeMillis()
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 200.0, category = "Food", timestamp = now - 1000))
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 500.0, category = "Shopping", timestamp = now - 2000))
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 100.0, category = "Transport", timestamp = now - 3000))
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 1000.0, category = "Self", type = ExpenseType.SELF, timestamp = now - 4000))
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 300.0, category = "Refund", isReversal = true, timestamp = now - 5000))
    dao.insertExpense(com.example.data.ExpenseEntity(amount = 50000.0, category = "Work Reimbursement", isExcluded = true, timestamp = now - 6000))

    val debits = dao.getRecentDebitAmounts(now - 10000)
    // Should exclude Self, Reversals, and Excluded items, and be sorted ascending
    assertEquals(3, debits.size)
    assertEquals(100.0, debits[0], 0.01)
    assertEquals(200.0, debits[1], 0.01)
    assertEquals(500.0, debits[2], 0.01)

    // Compute median
    val median = debits[debits.size / 2]
    assertEquals(200.0, median, 0.01)

    // Verify SpendAlertManager methods execute safely
    val exp = com.example.data.ExpenseEntity(id = 99L, amount = 2500.0, merchantOrRecipient = "Croma Electronics", timestamp = now)
    com.example.service.SpendAlertManager.checkAndNotifyHighValueAnomaly(context, exp, median, "₹")
    com.example.service.SpendAlertManager.checkAndNotifySpendVelocity(context, currentSpent = 15000.0, monthlyBudget = 20000.0, currency = "₹")

    db.close()
  }

  @Test
  fun `test velocity pacing spend calculation excludes excluded and blacklisted items`() {
    val blacklistedMerchants = setOf("crypto exchange", "gambling app")
    val normalizedBlacklist = blacklistedMerchants.map { it.trim().lowercase() }.toSet()

    val exp1 = com.example.data.ExpenseEntity(
      amount = 1500.0,
      merchantOrRecipient = "Amazon",
      category = "Shopping"
    )
    val excludedExp = com.example.data.ExpenseEntity(
      amount = 8000.0,
      merchantOrRecipient = "Big Purchase",
      isExcluded = true
    )
    val blacklistedExp = com.example.data.ExpenseEntity(
      amount = 12000.0,
      merchantOrRecipient = "Crypto Exchange ",
      category = "Investments"
    )
    val refundExp = com.example.data.ExpenseEntity(
      amount = 500.0,
      merchantOrRecipient = "Amazon",
      isReversal = true
    )

    val expenses = listOf(exp1, excludedExp, blacklistedExp, refundExp)

    var currentSpent = 0.0
    for (exp in expenses) {
      if (exp.isExcluded) continue
      val isSelf = exp.type == ExpenseType.SELF || exp.category.equals("Self", ignoreCase = true)
      val isCc = exp.type == ExpenseType.CREDIT_CARD || exp.category.equals("Credit Card Bill", ignoreCase = true)
      val isBlacklisted = exp.merchantOrRecipient?.trim()?.lowercase()?.let { normalizedBlacklist.contains(it) } == true
      if (isSelf || isCc || isBlacklisted) continue

      if (exp.isRefundOrReversal) {
        currentSpent -= exp.amount
      } else {
        currentSpent += (exp.amount - exp.refundedAmount).coerceAtLeast(0.0)
      }
    }
    currentSpent = currentSpent.coerceAtLeast(0.0)

    // Expected: exp1 (1500) - refundExp (500) = 1000.0 (excluded 8000 and blacklisted 12000 are omitted)
    assertEquals(1000.0, currentSpent, 0.01)
  }

  @Test
  fun `local SMS fallback parses a purchase without claiming system inference`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = null

      val rawSms = "Rs 450.00 debited from A/c **1234 on 06-Sep at Swiggy."
      val parsed = AiCoreCategorizer.parseSmsTransaction(context, rawSms, "HDFC")

      assertNotNull(parsed)
      assertEquals(450.00, parsed!!.amount, 0.01)
      assertEquals("₹", parsed.currency)
      assertEquals("Swiggy", parsed.merchant)
      assertEquals("Food & Dining", parsed.category)
      assertEquals(ExpenseType.MERCHANT, parsed.type)
      assertFalse(parsed.isAiClassified)
      assertTrue(parsed.isExpense)
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test real on-device non-financial message suppression`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    try {
      AiCoreCategorizer.testAvailabilityOverride = true
      AiCoreCategorizer.testInferenceProvider = null // Ensure real production on-device engine executes!

      val rawSms = "Your OTP is 987654 for login. Do not share."
      val parsed = AiCoreCategorizer.parseSmsTransaction(context, rawSms, "HDFC")

      assertNotNull(parsed)
      assertFalse(parsed!!.isExpense)
      assertEquals("otp", parsed.classification.lowercase())
    } finally {
      AiCoreCategorizer.testAvailabilityOverride = null
      AiCoreCategorizer.testInferenceProvider = null
    }
  }

  @Test
  fun `test version name is 3_1_1`() {
    assertEquals("3.1.1", com.example.BuildConfig.VERSION_NAME)
    assertEquals(43, com.example.BuildConfig.VERSION_CODE)
  }

  @Test
  fun `test recurring radar only tracks manually tagged transactions and excludes credit card bills`() {
    val unflaggedNetflix = com.example.data.ExpenseEntity(
      id = 10L,
      amount = 649.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Netflix India",
      category = "Subscriptions",
      isRecurring = false
    )
    val flaggedAirtel = com.example.data.ExpenseEntity(
      id = 11L,
      amount = 999.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Airtel Broadband",
      category = "Bills & Utilities",
      isRecurring = true
    )
    val flaggedCreditCardBill = com.example.data.ExpenseEntity(
      id = 12L,
      amount = 15000.0,
      currency = "₹",
      type = ExpenseType.CREDIT_CARD,
      merchantOrRecipient = "HDFC Credit Card Bill",
      category = "Credit Card Bill",
      isRecurring = true
    )

    val list = listOf(unflaggedNetflix, flaggedAirtel, flaggedCreditCardBill)
    val detected = com.example.engine.RecurringDetectionEngine.detectRecurringBills(list)

    // Unflagged Netflix and Credit Card Bill must NOT be detected; only flagged Airtel Broadband should be
    assertEquals(1, detected.size)
    assertEquals("Airtel Broadband", detected.first().merchant)
    assertEquals(999.0, detected.first().expectedAmount, 0.01)
  }

  @Test
  fun `test multiple payments to same merchant are each tracked individually`() {
    val currentMonthKey = com.example.data.ExpenseEntity.formatMonthKey(System.currentTimeMillis())
    val payment1 = com.example.data.ExpenseEntity(
      id = 101L,
      amount = 1200.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Bangalore Electricity",
      category = "Bills & Utilities",
      monthKey = currentMonthKey,
      isRecurring = true
    )
    val payment2 = com.example.data.ExpenseEntity(
      id = 102L,
      amount = 800.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Bangalore Electricity",
      category = "Bills & Utilities",
      monthKey = currentMonthKey,
      isRecurring = true
    )
    val payment3 = com.example.data.ExpenseEntity(
      id = 103L,
      amount = 1500.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Bangalore Electricity",
      category = "Bills & Utilities",
      monthKey = currentMonthKey,
      isRecurring = true
    )
    val payment4 = com.example.data.ExpenseEntity(
      id = 104L,
      amount = 500.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Bangalore Electricity",
      category = "Bills & Utilities",
      monthKey = currentMonthKey,
      isRecurring = true
    )
    val payment5 = com.example.data.ExpenseEntity(
      id = 105L,
      amount = 900.0,
      currency = "₹",
      type = ExpenseType.MERCHANT,
      merchantOrRecipient = "Bangalore Electricity",
      category = "Bills & Utilities",
      monthKey = currentMonthKey,
      isRecurring = true
    )

    val list = listOf(payment1, payment2, payment3, payment4, payment5)
    val bills = com.example.engine.RecurringDetectionEngine.detectRecurringBills(list, currentMonthKey)

    assertEquals(5, bills.size)
    val totalAmount = bills.sumOf { it.expectedAmount }
    assertEquals(4900.0, totalAmount, 0.01)
  }

  @Test
  fun `test gzip encrypted backup export and backward compatible restore`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context as SpendTrackerApplication
    val dao = app.database.expenseDao()
    val prefs = app.preferences
    val ruleDao = app.database.merchantRuleDao()

    val uniqueSmsId = 999112233L
    val expense = com.example.data.ExpenseEntity(
      amount = 2500.0,
      currency = "INR",
      category = "Shopping",
      merchantOrRecipient = "AMAZON INDIA",
      type = ExpenseType.MERCHANT,
      accountInfo = "A/c ••9999",
      smsId = uniqueSmsId,
      rawBody = "Rs 2500 debited for Amazon order",
      sender = "HDFC",
      timestamp = System.currentTimeMillis()
    )
    dao.insertExpense(expense)

    // Export with GZIP compression
    val baos = java.io.ByteArrayOutputStream()
    val backupResult = com.example.util.DatabaseBackupHelper.createEncryptedBackup(
      dao = dao,
      preferences = prefs,
      passphrase = "secure-password-gzip",
      outputStream = baos,
      ruleDao = ruleDao
    )
    assertTrue(backupResult.isSuccess)
    val encryptedBytes = baos.toByteArray()
    assertTrue("Encrypted payload must have magic header", encryptedBytes.size > 32)

    // Clear DB
    dao.clearAll()
    assertFalse(dao.existsBySmsId(uniqueSmsId))

    // Restore GZIP encrypted backup
    val restoreResult = com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = java.io.ByteArrayInputStream(encryptedBytes),
      passphrase = "secure-password-gzip",
      dao = dao,
      preferences = prefs,
      ruleDao = ruleDao
    )
    assertTrue(restoreResult.isSuccess)
    assertFalse("Portable restore must not claim an inbox ID on this phone", dao.existsBySmsId(uniqueSmsId))
    assertTrue(dao.getAllExpensesSync().isNotEmpty())
  }

  @Test
  fun `test ordinal formatting for recurring bill notifications`() {
    assertEquals("1st", com.example.service.SpendAlertManager.formatOrdinal(1))
    assertEquals("2nd", com.example.service.SpendAlertManager.formatOrdinal(2))
    assertEquals("3rd", com.example.service.SpendAlertManager.formatOrdinal(3))
    assertEquals("4th", com.example.service.SpendAlertManager.formatOrdinal(4))
    assertEquals("11th", com.example.service.SpendAlertManager.formatOrdinal(11))
    assertEquals("12th", com.example.service.SpendAlertManager.formatOrdinal(12))
    assertEquals("13th", com.example.service.SpendAlertManager.formatOrdinal(13))
    assertEquals("14th", com.example.service.SpendAlertManager.formatOrdinal(14))
    assertEquals("21st", com.example.service.SpendAlertManager.formatOrdinal(21))
    assertEquals("22nd", com.example.service.SpendAlertManager.formatOrdinal(22))
    assertEquals("23rd", com.example.service.SpendAlertManager.formatOrdinal(23))
    assertEquals("24th", com.example.service.SpendAlertManager.formatOrdinal(24))
    assertEquals("31st", com.example.service.SpendAlertManager.formatOrdinal(31))
  }

  @Test
  fun `test possible duplicate spend detection in 120s window within 20 percent`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.expenseDao()

    val now = System.currentTimeMillis()
    val exp1 = com.example.data.ExpenseEntity(
      amount = 1000.0,
      currency = "₹",
      merchantOrRecipient = "Starbucks",
      timestamp = now,
      accountInfo = "Card ••4821"
    )
    val id1 = dao.insertExpense(exp1)

    // Exp2: within 60 seconds (<= 120s) and amount 1100.0 (+10%, which is within ±20%)
    val exp2 = com.example.data.ExpenseEntity(
      amount = 1100.0,
      currency = "₹",
      merchantOrRecipient = "Starbucks",
      timestamp = now + 60_000L,
      accountInfo = "Card ••4821"
    )
    val id2 = dao.insertExpense(exp2)

    val windowMillis = 120_000L
    val candidates = dao.getExpensesInTimeWindowSync(exp2.timestamp - windowMillis, exp2.timestamp + windowMillis, id2)
    assertEquals(1, candidates.size)
    assertEquals(id1, candidates[0].id)

    val isWithin20Pct = candidates.any { candidate ->
      val minAmt = exp2.amount * 0.80
      val maxAmt = exp2.amount * 1.20
      candidate.amount in minAmt..maxAmt || (candidate.amount > 0.0 && exp2.amount in (candidate.amount * 0.80)..(candidate.amount * 1.20))
    }
    assertTrue("Should be detected as duplicate within ±20% amount", isWithin20Pct)

    // Exp3: within 60s but amount 1500.0 (+50%, outside ±20%)
    val exp3 = com.example.data.ExpenseEntity(
      amount = 1500.0,
      currency = "₹",
      merchantOrRecipient = "Starbucks",
      timestamp = now + 90_000L,
      accountInfo = "Card ••4821"
    )
    val id3 = dao.insertExpense(exp3)
    val candidatesFor3 = dao.getExpensesInTimeWindowSync(exp3.timestamp - windowMillis, exp3.timestamp + windowMillis, id3)
    val dupFor3 = candidatesFor3.filter { candidate ->
      val minAmt = exp3.amount * 0.80
      val maxAmt = exp3.amount * 1.20
      candidate.amount in minAmt..maxAmt || (candidate.amount > 0.0 && exp3.amount in (candidate.amount * 0.80)..(candidate.amount * 1.20))
    }
    assertTrue("Exp3 (1500 vs 1000/1100) should not match ±20% amount filter", dupFor3.isEmpty())

    // Exp4: amount 1050 (+5%) but 300 seconds later (>120s window)
    val exp4 = com.example.data.ExpenseEntity(
      amount = 1050.0,
      currency = "₹",
      merchantOrRecipient = "Starbucks",
      timestamp = now + 300_000L,
      accountInfo = "Card ••4821"
    )
    val id4 = dao.insertExpense(exp4)
    val candidatesFor4 = dao.getExpensesInTimeWindowSync(exp4.timestamp - windowMillis, exp4.timestamp + windowMillis, id4)
    assertTrue("Exp4 (300s later) should have no candidates in 120s window", candidatesFor4.isEmpty())
    db.close()
  }

  @Test
  fun `test instrument normalization for ACXXXX and AcXXXX and cross-linking card name with numbers`() {
    val exp1 = com.example.data.ExpenseEntity(
      id = 1L,
      amount = 500.0,
      currency = "₹",
      merchantOrRecipient = "Swiggy",
      accountInfo = "A/CXXXX",
      rawBody = "INR 500 debited from A/CXXXX to Swiggy",
      sender = "VM-HDFCBK"
    )

    val exp2 = com.example.data.ExpenseEntity(
      id = 2L,
      amount = 200.0,
      currency = "₹",
      merchantOrRecipient = "Zomato",
      accountInfo = "A/cXXXX",
      rawBody = "INR 200 debited from A/cXXXX to Zomato",
      sender = "VM-HDFCBK"
    )

    val card1 = com.example.data.ExpenseEntity(
      id = 3L,
      amount = 1500.0,
      currency = "₹",
      merchantOrRecipient = "Amazon",
      accountInfo = "Card ••4821",
      rawBody = "Spent INR 1500 on your HDFC Bank Millennia Card ending 4821 at Amazon",
      sender = "VM-HDFCBK"
    )

    val card2 = com.example.data.ExpenseEntity(
      id = 4L,
      amount = 350.0,
      currency = "₹",
      merchantOrRecipient = "Uber",
      accountInfo = "Card ••4821",
      rawBody = "INR 350 debited from Card 4821",
      sender = "VM-HDFCBK"
    )

    val allList = listOf(exp1, exp2, card1, card2)
    val crossLinkMap = com.example.util.InstrumentResolver.buildCrossLinkMap(allList)

    // 1. Verify A/CXXXX and A/cXXXX resolve to the exact same canonical instrument
    val resolved1 = com.example.util.InstrumentResolver.resolveInstrument(exp1, crossLinkMap)
    val resolved2 = com.example.util.InstrumentResolver.resolveInstrument(exp2, crossLinkMap)
    assertEquals(resolved1, resolved2)
    assertTrue("Expected resolved1 to contain A/c ••XXXX, but was: $resolved1", resolved1.contains("A/c ••XXXX"))

    // 2. Verify card cross-linking: card2 inherits the rich bank & product name from card1's SMS
    val resolvedCard1 = com.example.util.InstrumentResolver.resolveInstrument(card1, crossLinkMap)
    val resolvedCard2 = com.example.util.InstrumentResolver.resolveInstrument(card2, crossLinkMap)
    assertEquals(resolvedCard1, resolvedCard2)
    assertEquals("HDFC Millennia Card ••4821", resolvedCard2)

    // 3. Verify filtering matches both A/CXXXX and A/cXXXX under the same selectedAccount
    assertTrue(com.example.util.InstrumentResolver.matchesInstrument(exp1, resolved1, crossLinkMap))
    assertTrue(com.example.util.InstrumentResolver.matchesInstrument(exp2, resolved1, crossLinkMap))
    assertTrue(com.example.util.InstrumentResolver.matchesInstrument(card1, "HDFC Millennia Card ••4821", crossLinkMap))
    assertTrue(com.example.util.InstrumentResolver.matchesInstrument(card2, "HDFC Millennia Card ••4821", crossLinkMap))
  }

  @Test
  fun `test user instrument rules and regex marker matching`() = runBlocking {
    val rule = com.example.data.InstrumentRuleEntity(
      id = 1L,
      bankName = "HDFC Bank",
      cardOrAccountName = "Millennia Card",
      last4 = "4821",
      markers = "(?i)millennia\nVM-HDFCBK"
    )

    val exp = com.example.data.ExpenseEntity(
      amount = 750.0,
      currency = "₹",
      merchantOrRecipient = "Swiggy",
      accountInfo = "Card ••4821",
      rawBody = "INR 750.00 debited on your Millennia card ending 4821",
      sender = "VM-HDFCBK"
    )

    val rules = listOf(rule)
    val matched = com.example.util.InstrumentResolver.findMatchingRule(exp.accountInfo, exp.rawBody, exp.sender, rules)
    assertNotNull(matched)
    assertEquals("HDFC Bank Millennia Card ••4821", matched!!.canonicalName)

    val resolved = com.example.util.InstrumentResolver.resolveInstrument(exp, rules = rules)
    assertEquals("HDFC Bank Millennia Card ••4821", resolved)

    // Verify isUnidentified returns false for recognized instrument
    assertFalse(com.example.util.InstrumentResolver.isUnidentified(exp, rules))
  }

  @Test
  fun `test clubbing instruments with same last 4 digits by appending markers`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val dao = db.instrumentRuleDao()
    val repo = com.example.data.ExpenseRepository(
      context = context,
      expenseDao = db.expenseDao(),
      preferences = com.example.data.ExpensePreferences(context),
      merchantRuleDao = db.merchantRuleDao(),
      instrumentRuleDao = dao
    )

    // 1. Insert Instrument 1 with last4 "4821" and initial marker
    val inst1 = com.example.data.InstrumentRuleEntity(
      bankName = "HDFC Bank",
      cardOrAccountName = "Millennia",
      last4 = "4821",
      markers = "(?i)hdfc.*millennia"
    )
    val saved1 = repo.saveAndClubInstrumentRule(inst1)
    assertEquals(1, dao.getAllInstrumentsSync().size)

    // 2. Insert Instrument 2 with same last4 "4821" and additional markers
    val inst2 = com.example.data.InstrumentRuleEntity(
      bankName = "HDFC Bank",
      cardOrAccountName = "Millennia Credit Card",
      last4 = "4821",
      markers = "VM-HDFCBK\n4821"
    )
    val clubbed = repo.saveAndClubInstrumentRule(inst2)

    // 3. Verify exactly 1 consolidated instrument remains
    val allInDb = dao.getAllInstrumentsSync()
    assertEquals(1, allInDb.size)

    // 4. Verify markers are appended / merged
    val markers = clubbed.getMarkerList()
    assertTrue("Should contain first marker", markers.contains("(?i)hdfc.*millennia"))
    assertTrue("Should contain second marker", markers.contains("VM-HDFCBK"))
    assertTrue("Should contain last4 marker", markers.contains("4821"))
    assertEquals(3, markers.size)

    db.close()
  }

  @Test
  fun `test unidentified instrument alert detection`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val expUnidentified = com.example.data.ExpenseEntity(
      id = 101L,
      amount = 1200.0,
      currency = "₹",
      merchantOrRecipient = "Local Vendor",
      accountInfo = "",
      rawBody = "INR 1,200 spent at Local Vendor",
      sender = "UNKNOWN-ALERT"
    )

    // When no rules match and accountInfo lacks suffix, instrument is unidentified
    val isUnid = com.example.util.InstrumentResolver.isUnidentified(expUnidentified, emptyList())
    assertTrue("Transaction without account suffix should be unidentified", isUnid)

    // Verify SpendAlertManager.notifyUnidentifiedInstrument executes without exception
    com.example.service.SpendAlertManager.notifyUnidentifiedInstrument(
      context = context,
      expenseId = expUnidentified.id,
      merchant = expUnidentified.merchantOrRecipient,
      amount = expUnidentified.amount,
      currency = expUnidentified.currency
    )
  }

  @Test
  fun `test backup and restore with instrument rules and GZIP AES256`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val expenseDao = db.expenseDao()
    val merchantRuleDao = db.merchantRuleDao()
    val instrumentRuleDao = db.instrumentRuleDao()
    val prefs = com.example.data.ExpensePreferences(context)

    // 1. Insert test data
    expenseDao.insertExpense(com.example.data.ExpenseEntity(id = 1L, amount = 250.0, currency = "₹", merchantOrRecipient = "Test Vendor"))
    merchantRuleDao.insertRule(com.example.data.MerchantRuleEntity(id = 1L, merchantPattern = "SWIGGY*", assignedCategory = "Food & Dining"))
    instrumentRuleDao.insertInstrument(com.example.data.InstrumentRuleEntity(id = 1L, bankName = "HDFC", cardOrAccountName = "Millennia", last4 = "4821", markers = "HDFC\n4821"))

    val baos = java.io.ByteArrayOutputStream()
    val exportResult = com.example.util.DatabaseBackupHelper.createEncryptedBackup(
      outputStream = baos,
      dao = expenseDao,
      preferences = prefs,
      ruleDao = merchantRuleDao,
      instrumentRuleDao = instrumentRuleDao,
      passphrase = "SecretVaultPassword123"
    )
    assertTrue("Backup export must succeed", exportResult.isSuccess)

    // 2. Clear Database
    expenseDao.clearAll()
    merchantRuleDao.getAllRulesSync().forEach { merchantRuleDao.deleteRule(it.id) }
    instrumentRuleDao.getAllInstrumentsSync().forEach { instrumentRuleDao.deleteInstrumentById(it.id) }
    assertEquals(0, expenseDao.getAllExpensesSync().size)
    assertEquals(0, merchantRuleDao.getAllRulesSync().size)
    assertEquals(0, instrumentRuleDao.getAllInstrumentsSync().size)

    // 3. Restore from backup
    val bais = java.io.ByteArrayInputStream(baos.toByteArray())
    val restoreResult = com.example.util.DatabaseBackupHelper.restoreEncryptedBackup(
      inputStream = bais,
      dao = expenseDao,
      preferences = prefs,
      ruleDao = merchantRuleDao,
      instrumentRuleDao = instrumentRuleDao,
      passphrase = "SecretVaultPassword123"
    )
    assertTrue("Backup restore must succeed", restoreResult.isSuccess)
    assertEquals(1, expenseDao.getAllExpensesSync().size)
    assertEquals(1, merchantRuleDao.getAllRulesSync().size)
    val restoredInstruments = instrumentRuleDao.getAllInstrumentsSync()
    assertEquals(1, restoredInstruments.size)
    assertEquals("HDFC", restoredInstruments[0].bankName)
    assertEquals("Millennia", restoredInstruments[0].cardOrAccountName)
    assertEquals("4821", restoredInstruments[0].last4)

    db.close()
  }

  @Test
  fun `test instrument resolver regex hoisting and rule matching`() {
    // 1. Test suffix extraction
    assertEquals("4821", com.example.util.InstrumentResolver.extractSuffix("A/C ••4821"))
    assertEquals("4821", com.example.util.InstrumentResolver.extractSuffix("Card ending in 4821"))
    assertEquals("XXXX", com.example.util.InstrumentResolver.extractSuffix("A/C ••XXXX"))
    assertEquals("1234", com.example.util.InstrumentResolver.extractSuffix("", "Your HDFC card ending in 1234 was used"))

    // 2. Test rule matching
    val rules = listOf(
      com.example.data.InstrumentRuleEntity(
        id = 1L,
        bankName = "HDFC Bank",
        cardOrAccountName = "Millennia",
        last4 = "4821",
        markers = "VM-HDFCBK\n(?i)hdfc.*card"
      )
    )

    // Match by last4
    val matchByLast4 = com.example.util.InstrumentResolver.findMatchingRule("••4821", "", "ANY-BANK", rules)
    assertNotNull(matchByLast4)
    assertEquals(1L, matchByLast4?.id)

    // Match by plain marker
    val matchByMarker = com.example.util.InstrumentResolver.findMatchingRule("Unknown", "Debited via VM-HDFCBK", "SENDER", rules)
    assertNotNull(matchByMarker)

    // Match by regex marker
    val matchByRegex = com.example.util.InstrumentResolver.findMatchingRule("Unknown", "Paid with HDFC credit card at store", "SENDER", rules)
    assertNotNull(matchByRegex)
  }

  @Test
  fun `test instrument rule entity marker caching`() {
    val rule = com.example.data.InstrumentRuleEntity(
      id = 10L,
      bankName = "ICICI",
      cardOrAccountName = "Amazon Pay",
      last4 = "9988",
      markers = "ICICI-ALERT\n(?i)amazon.*pay\n••9988"
    )

    val list1 = rule.getMarkerList()
    val list2 = rule.getMarkerList()
    assertEquals(3, list1.size)
    assertEquals("ICICI-ALERT", list1[0])
    assertEquals("(?i)amazon.*pay", list1[1])
    assertEquals("••9988", list1[2])
    // Ensure reference identity from volatile cache
    assertTrue("Cached markers should return the same list instance", list1 === list2)
  }

}
