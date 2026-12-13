package com.example.ai

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.data.ExpenseType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

/** Optional system inference. A model name or an installed package cannot establish capability. */
object AiCoreCategorizer {
    private const val TAG = "AiCoreCategorizer"

    private val _lastUsedSystemInference = kotlinx.coroutines.flow.MutableStateFlow(false)
    val lastUsedSystemInference: kotlinx.coroutines.flow.StateFlow<Boolean> = _lastUsedSystemInference

    @VisibleForTesting
    var testAvailabilityOverride: Boolean? = null

    @VisibleForTesting
    var testInferenceProvider: ((rawText: String, sender: String) -> String?)? = null

    /**
     * Checks if Android AICore / on-device AI system service is available and active on the device.
     */
    fun isAiCoreAvailable(context: Context): Boolean {
        if (com.example.data.ExpensePreferences(context).useOnDeviceAi == false) return false
        return isSupportedDevice(context)
    }

    fun isSupportedDevice(context: Context): Boolean {
        testAvailabilityOverride?.let { return it }

        return systemInference(context) != null
    }

    private fun systemInference(context: Context): ((String) -> String?)? {
        if (Build.VERSION.SDK_INT < 34) return null
        return try {
            inferenceAdapter(context.getSystemService("aicore") ?: return null)
        } catch (_: RuntimeException) {
            null
        }
    }

    // Accept only a public synchronous text API. Never stringify asynchronous handles as results.
    internal fun inferenceAdapter(service: Any): ((String) -> String?)? {
        val method = service.javaClass.methods.filter {
            it.name in listOf("infer", "generate") && it.returnType == String::class.java &&
                it.parameterTypes.contentEquals(arrayOf(String::class.java)) &&
                java.lang.reflect.Modifier.isPublic(it.declaringClass.modifiers) &&
                !java.lang.reflect.Modifier.isStatic(it.modifiers)
        }.minByOrNull { it.name } ?: return null
        return { prompt ->
            try {
                (method.invoke(service, prompt) as? String)?.takeIf { it.isNotBlank() }
            } catch (e: java.lang.reflect.InvocationTargetException) {
                val cause = e.cause
                if (cause is kotlinx.coroutines.CancellationException || cause is Error) throw cause
                null
            } catch (_: IllegalAccessException) {
                null
            }
        }
    }

    suspend fun parseSmsTransaction(
        context: Context,
        rawText: String,
        sender: String = ""
    ): AiParsedTransaction? = withContext(Dispatchers.IO) {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) return@withContext null

        if (!isAiCoreAvailable(context)) {
            return@withContext null
        }

        try {
            val prompt = buildNanoParsingPrompt(cleanText, sender)
            val (rawOutput, usedSystem) = executeInference(context, prompt, cleanText, sender) ?: return@withContext null

            // Boundary extraction: locate first '{' and last '}' to strip any wrapper text
            val startIdx = rawOutput.indexOf('{')
            val endIdx = rawOutput.lastIndexOf('}')
            if (startIdx == -1 || endIdx == -1 || endIdx <= startIdx) {
                Log.w(TAG, "No valid JSON brackets in AICore output (len=${rawOutput.length})")
                return@withContext null
            }

            val jsonStr = rawOutput.substring(startIdx, endIdx + 1)
            val json = JSONObject(jsonStr)

            val classification = json.optString("classification", "").trim().uppercase(Locale.US)
            val isRefund = classification == "REFUND" || classification == "REVERSAL"
            val isExpense = when (classification) {
                "MERCHANT", "SPEND", "DEBIT", "PURCHASE", "P2P", "TRANSFER", "SELF", "CREDIT_CARD" -> true
                else -> false
            }

            if (!isExpense && !isRefund && classification !in nonTransactionLabels) return@withContext null

            val type = when (classification) {
                "MERCHANT", "SPEND", "DEBIT", "PURCHASE" -> ExpenseType.MERCHANT
                "P2P", "TRANSFER" -> ExpenseType.P2P
                "SELF" -> ExpenseType.SELF
                "CREDIT_CARD" -> ExpenseType.CREDIT_CARD
                else -> ExpenseType.MERCHANT
            }

            val amount = parsedAiAmount(json.opt("amount"))
            if ((isExpense || isRefund) && amount <= 0.0) {
                return@withContext null
            }

            _lastUsedSystemInference.value = usedSystem
            if (isRefund && amount > 0.0) {
                val rawCurrency = json.optString("currency", "₹").ifBlank { "₹" }
                val currency = if (rawCurrency.equals("INR", ignoreCase = true)) "₹" else rawCurrency
                var merchant = json.optString("merchant", "").trim()
                if (merchant.isBlank() || merchant.equals("null", ignoreCase = true)) {
                    merchant = "Refund / Reversal"
                }
                val rawAccount = if (json.has("accountInfo")) json.optString("accountInfo", "") else json.optString("account", "")
                val accountInfo = rawAccount.trim().replace("**", "••")

                return@withContext AiParsedTransaction(
                    classification = classification,
                    isExpense = false,
                    isRefund = true,
                    type = type,
                    amount = amount,
                    currency = currency,
                    merchant = merchant,
                    accountInfo = accountInfo,
                    category = "Refund",
                    isAiClassified = usedSystem,
                    rawText = cleanText
                )
            }

            if (!isExpense || amount <= 0.0) {
                Log.d(TAG, "AICore classified message as non-expense ($classification), ignoring (len=${cleanText.length})")
                return@withContext AiParsedTransaction(
                    classification = classification.lowercase(Locale.US),
                    isExpense = false,
                    isRefund = isRefund,
                    type = type,
                    amount = 0.0,
                    currency = "₹",
                    merchant = "",
                    accountInfo = "",
                    category = "Other",
                    isAiClassified = usedSystem,
                    rawText = cleanText
                )
            }

            val rawCurrency = json.optString("currency", "₹").ifBlank { "₹" }
            val currency = if (rawCurrency.equals("INR", ignoreCase = true)) "₹" else rawCurrency

            var merchant = json.optString("merchant", "").trim()
            if (merchant.isBlank() || merchant.equals("null", ignoreCase = true)) {
                merchant = when (type) {
                    ExpenseType.SELF -> "Self Transfer"
                    ExpenseType.CREDIT_CARD -> "Credit Card Bill"
                    ExpenseType.P2P -> "Transfer Recipient"
                    else -> "Merchant / Payee"
                }
            }

            val rawAccount = if (json.has("accountInfo")) json.optString("accountInfo", "") else json.optString("account", "")
            val accountInfo = rawAccount.trim().replace("**", "••")

            var category = json.optString("category", "").trim()
            if (category.isBlank() || category.equals("null", ignoreCase = true) || category.equals("General", ignoreCase = true)) {
                category = when (type) {
                    ExpenseType.P2P -> "Transfers"
                    ExpenseType.SELF -> "Self"
                    ExpenseType.CREDIT_CARD -> "Credit Card Bill"
                    else -> "Uncategorized"
                }
            }

            if (type == ExpenseType.MERCHANT && category.equals("Credit Card Bill", ignoreCase = true)) {
                category = "General Spend"
            }

            AiParsedTransaction(
                classification = classification,
                isExpense = true,
                type = type,
                amount = amount,
                currency = currency,
                merchant = merchant,
                accountInfo = accountInfo,
                category = category,
                isAiClassified = usedSystem,
                rawText = cleanText
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AICore SMS parse failed, falling back to local parser: ${e.javaClass.simpleName}")
            null
        }
    }

    /**
     * Categorizes a recognized transaction using on-device Gemini Nano.
     */
    suspend fun categorizeSms(
        context: Context,
        rawText: String,
        merchant: String,
        amount: Double = 0.0,
        currency: String = "₹"
    ): CategorizationResult = withContext(Dispatchers.IO) {
        if (!isAiCoreAvailable(context)) {
            return@withContext CategorizationResult(
                category = "UNKNOWN",
                isAiClassified = false,
                confidence = 0f,
                errorMessage = "AICore not available"
            )
        }

        try {
            val prompt = """
                Categorize this financial debit:
                Merchant: "$merchant"
                Amount: $currency$amount
                SMS: "$rawText"
                
            Choose exactly one from:
            [Transfers, Credit Card Bill, Self, Groceries, Food & Dining, Shopping, Bills & Utilities, Travel & Commute, Entertainment, Health & Wellness, Investments, Education, Personal Care]
            
            Rule: A purchase made using a credit card at a store/merchant is categorized by what was bought, NEVER as "Credit Card Bill"!
            
            Return JSON only:
                {"category": "Chosen Category", "confidence": 0.95}
            """.trimIndent()

            val (rawOutput, usedSystem) = executeInference(context, prompt, rawText, merchant)
                ?: return@withContext CategorizationResult("UNKNOWN", false, 0f)

            val startIdx = rawOutput.indexOf('{')
            val endIdx = rawOutput.lastIndexOf('}')
            if (startIdx == -1 || endIdx == -1 || endIdx <= startIdx) {
                return@withContext CategorizationResult("UNKNOWN", false, 0f)
            }

            val json = JSONObject(rawOutput.substring(startIdx, endIdx + 1))
            val cat = json.optString("category", "UNKNOWN").trim()
            val conf = json.optDouble("confidence", 0.9).toFloat()

            val resolvedCategory = if (cat.isBlank() || cat.equals("UNKNOWN", ignoreCase = true)) {
                "UNKNOWN"
            } else {
                OpenRouterCategorizer.normalizeCategory(cat, merchant, rawText)
            }
            _lastUsedSystemInference.value = usedSystem && resolvedCategory != "UNKNOWN"
            CategorizationResult(
                category = resolvedCategory,
                isAiClassified = usedSystem,
                confidence = conf
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AICore categorization failed: ${e.javaClass.simpleName}")
            CategorizationResult("UNKNOWN", false, 0f, e.message)
        }
    }

    private fun buildNanoParsingPrompt(rawText: String, sender: String): String {
        return """
            You are an on-device financial SMS analyzer for Savio₹.
            Sender: "$sender"
            SMS: "$rawText"
            
            Extract:
            1. classification:
               - "MERCHANT": Outgoing spend, debit, or purchase at a store, vendor, restaurant, or service.
                 CRITICAL: Purchases made using a credit card (e.g. Swiggy, Amazon, Uber, store) are ALWAYS "MERCHANT", NOT "CREDIT_CARD"!
               - "CREDIT_CARD": ONLY when paying off a credit card bill/statement/dues.
               - "P2P": Money sent to a person via UPI/NEFT/IMPS.
               - "SELF": Transfer between own bank accounts.
               - "REFUND": A confirmed refund or reversal credited back.
               - "CREDIT", "INTIMATION", "AD", "OTP", or "OTHER".
            2. isExpense: true for MERCHANT, P2P, SELF, or CREDIT_CARD. false for REFUND, CREDIT, AD, OTP.
            3. amount: numeric value of debit or refund.
            4. currency: symbol like "₹", "$", "€". Default "₹".
            5. merchant: Extract the EXACT merchant, store, vendor, or recipient name VERBATIM as written in the SMS (e.g. "SWIGGY BANGALORE", "AMAZON INDIA", "BLUE TOKAI COFFEE"). Do not abbreviate or summarize.
            6. accountInfo: e.g. "Card ••1234" or "A/c ••5678" or "UPI ••9012".
            7. category: from [Transfers, Credit Card Bill, Self, Groceries, Food & Dining, Shopping, Bills & Utilities, Travel & Commute, Entertainment, Health & Wellness, Investments, Education, Personal Care].
               - All online purchased services, digital subscriptions, software tools, cloud hosting, and AI APIs (OpenRouter, Railway, Exitlag, Torbox, OneDrive, Google Play, Quillbot, GitHub, AWS, ChatGPT) MUST be categorized as "Bills & Utilities", NEVER "Shopping"!
               - For purchases made with a credit card, categorize by the merchant (e.g. "Food & Dining", "Shopping"), NEVER "Credit Card Bill"!
               - Use "Credit Card Bill" ONLY when paying off the card bill itself.
               - "Hospitality" (hotels, dining, hospitality management) MUST be categorized as "Food & Dining", NEVER "Health & Wellness"! Differentiate medical "hospital" from "hospitality".
               - "Swiggy Instamart" or "Instamart" MUST be categorized as "Groceries", NEVER "Food & Dining"! (Regular Swiggy food orders are "Food & Dining").
            
            Return JSON only:
            {"classification":"MERCHANT","isExpense":true,"amount":100.0,"currency":"₹","merchant":"Store","accountInfo":"Card ••1234","category":"Groceries"}
        """.trimIndent()
    }

    private suspend fun executeInference(
        context: Context,
        prompt: String,
        rawText: String,
        senderOrMerchant: String
    ): Pair<String, Boolean>? {
        _lastUsedSystemInference.value = false
        testInferenceProvider?.let { provider ->
            return provider.invoke(rawText, senderOrMerchant)?.let { it to true }
        }

        val systemResult = systemInference(context)?.invoke(prompt)
        if (systemResult != null) {
            return systemResult to true
        }

        // This deterministic fallback is local parsing, never confirmed system inference.
        return runOnDeviceSemanticInference(prompt, rawText, senderOrMerchant)?.let { it to false }
    }

    private fun runOnDeviceSemanticInference(
        prompt: String,
        rawText: String,
        senderOrMerchant: String
    ): String? {
        // Branch 1: Transaction Categorization Prompt
        if (prompt.contains("Categorize this financial debit", ignoreCase = true)) {
            val detectedCat = detectCategory(senderOrMerchant, rawText)
            return JSONObject().apply {
                put("category", detectedCat)
                put("confidence", 0.95)
            }.toString()
        }

        // Branch 2: Delegate offline SMS parsing to SmsParser so flagship devices
        // support every currency (INR/USD/EUR/GBP) and bank format without duplicating regexes.
        val parsed = com.example.sms.SmsParser.parse(rawText, senderOrMerchant)
        if (parsed == null) {
            val lower = rawText.lowercase(Locale.US)
            val isOtp = (lower.contains("otp") || lower.contains("verification code") ||
                lower.contains("one time password") || lower.contains("do not share")) &&
                !lower.contains("debited") && !lower.contains("spent") && !lower.contains("withdrawn")
            return if (isOtp) {
                JSONObject().apply {
                    put("classification", "OTP")
                    put("isExpense", false)
                    put("amount", 0.0)
                }.toString()
            } else {
                null
            }
        }
        if (parsed.isRefund && parsed.amount > 0.0) {
            return JSONObject().apply {
                put("classification", "REFUND")
                put("isExpense", false)
                put("amount", parsed.amount)
                put("currency", parsed.currency)
                put("merchant", parsed.title)
                put("accountInfo", parsed.accountInfo)
                put("category", "Refund")
            }.toString()
        }
        if (!parsed.isExpense || parsed.amount <= 0.0) return null

        val classification = when (parsed.type) {
            ExpenseType.SELF -> "SELF"
            ExpenseType.CREDIT_CARD -> "CREDIT_CARD"
            ExpenseType.P2P -> "P2P"
            ExpenseType.MERCHANT -> "MERCHANT"
        }
        val category = when (parsed.type) {
            ExpenseType.SELF -> "Self"
            ExpenseType.CREDIT_CARD -> "Credit Card Bill"
            ExpenseType.P2P -> "Transfers"
            ExpenseType.MERCHANT -> detectCategory(parsed.title, rawText)
        }
        return JSONObject().apply {
            put("classification", classification)
            put("isExpense", true)
            put("amount", parsed.amount)
            put("currency", parsed.currency)
            put("merchant", parsed.title)
            put("accountInfo", parsed.accountInfo)
            put("category", category)
        }.toString()
    }

    fun detectCategory(merchant: String, rawText: String): String =
        OpenRouterCategorizer.normalizeCategory("UNKNOWN", merchant, rawText)
}
