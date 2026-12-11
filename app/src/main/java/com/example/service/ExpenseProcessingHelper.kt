package com.example.service

import android.content.Context
import androidx.room.withTransaction
import android.util.Log
import com.example.SpendTrackerApplication
import com.example.ai.AiCoreCategorizer
import com.example.ai.OpenRouterCategorizer
import com.example.data.ExpenseEntity
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleEntity
import com.example.sms.ParsedSms
import com.example.sms.SmsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Classify against the inbox before replacing any ledger rows. */
internal class SmsRebuildWrites(val monthKey: String) : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<SmsRebuildWrites>

    val writes = mutableListOf<suspend () -> ExpenseEntity?>()
}

object ExpenseProcessingHelper {
    private val cardPaymentReference = Regex("""(?i)\b(?:UTR|RRN)\s*(?:no\.?\s*)?[:#-]?\s*([A-Z0-9]{10,24})\b""")

    private const val TAG = "ExpenseProcessingHelper"
    private const val MAX_PLAUSIBLE_AMOUNT = 10_000_000.0
    private val RAW_NUMBER_REGEX = Regex("""\d[\d,]*(?:\.\d{1,2})?""")

    internal var liveCloudTimeoutMs: Long = 8_500L
    internal var cloudParserOverride: (suspend (String, String, String, String) -> com.example.ai.AiParsedTransaction?)? = null

    /**
     * Cross-checks an AI-extracted amount against finite bounds and numeric tokens actually present in [rawText]
     * to prevent prompt-injected or hallucinated amounts from corrupting the ledger.
     */
    internal fun isValidAiAmount(amount: Double, rawText: String): Boolean {
        if (!amount.isFinite() || amount <= 0.0 || amount > MAX_PLAUSIBLE_AMOUNT) return false
        return RAW_NUMBER_REGEX.findAll(rawText).any { match ->
            val parsed = match.value.replace(",", "").toDoubleOrNull()
            parsed != null && kotlin.math.abs(parsed - amount) < 0.015
        }
    }

    /**
     * Process raw incoming SMS using OpenRouter AI (anthropic/claude-haiku-5.5) if available,
     * or fallback to local SmsParser.
     * Determines whether message is credit, debit, intimation, ad, OTP etc.
     */
    suspend fun processRawSms(
        context: Context,
        rawText: String,
        sender: String,
        timestamp: Long = System.currentTimeMillis(),
        smsId: Long = 0L,
        isBatchSync: Boolean = false,
        preloadedRules: List<MerchantRuleEntity>? = null,
        preloadedInstrumentRules: List<InstrumentRuleEntity>? = null,
        replacingExpenseId: Long? = null
    ): ExpenseEntity? = withContext(Dispatchers.IO + (kotlinx.coroutines.currentCoroutineContext()[com.example.ai.CloudRequestSession] ?: com.example.ai.CloudRequestSession())) {
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val prefs = app.preferences
        val apiKey = prefs.openRouterApiKey.trim()

        // 0. Fast-path smsId deduplication — skip AI and parsing entirely for known SMS IDs.
        if (smsId > 0L && replacingExpenseId == null && kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites] == null) {
            val dao = app.database.expenseDao()
            if (dao.existsBySmsId(smsId)) {
                Log.d(TAG, "Fast-path smsId dedup: smsId=$smsId already stored, skipping.")
                return@withContext null
            }
        }

        // 0.5. Suppress refund intimation, processing, or reference number messages (only actual settled refunds are recorded)
        if (SmsParser.isRefundIntimationOrPending(rawText)) {
            Log.d(TAG, "SMS classified as refund intimation/processing/reference, ignoring (len=${rawText.length})")
            return@withContext null
        }

        // 0.6. Gate live and batch SMS on local financial-candidate filter so OTPs and personal texts never leave the device
        if (!SmsParser.isCandidateFinancialSms(rawText, sender)) {
            Log.d(TAG, "SMS rejected by local financial candidate filter (len=${rawText.length})")
            return@withContext null
        }

        // Local parser candidate for timestamp extraction, refund corroboration, and offline fallback
        val localParsed = SmsParser.parse(rawText, sender)

        val effectiveTimestamp = if (timestamp > 0L) timestamp else (localParsed?.parsedTimestamp ?: SmsParser.extractDateTime(rawText) ?: System.currentTimeMillis())

        // 1. Cloud AI (OpenRouter) when the user has opted in with an API key — validates spend vs spam/promo/credit
        //    and extracts exact merchant/recipient names (with token-grounded amount & local refund corroboration).
        val cloudAttempted = apiKey.isNotEmpty()
        if (cloudAttempted) {
            val invokeCloud: suspend () -> com.example.ai.AiParsedTransaction? = {
                cloudParserOverride?.invoke(rawText, sender, apiKey, prefs.openRouterModel)
                    ?: OpenRouterCategorizer.parseSmsTransaction(
                        rawText = rawText,
                        sender = sender,
                        apiKey = apiKey,
                        model = prefs.openRouterModel
                    )
            }
            // Bound cloud calls for incoming SMS so slow networks fall back locally
            val aiParsed = if (isBatchSync) {
                invokeCloud()
            } else {
                kotlinx.coroutines.withTimeoutOrNull(liveCloudTimeoutMs) { invokeCloud() }
            }
            if (aiParsed != null) {
                if (aiParsed.isRefund && isValidAiAmount(aiParsed.amount, rawText) && localParsed?.isRefund == true) {
                    val refundParsed = buildRefundParsedSms(
                        aiMerchant = aiParsed.merchant,
                        aiAmount = aiParsed.amount,
                        aiCurrency = aiParsed.currency,
                        aiType = aiParsed.type,
                        aiAccountInfo = aiParsed.accountInfo,
                        localParsed = localParsed,
                        rawText = rawText
                    )
                    Log.d(TAG, "SMS classified by Cloud AI as REFUND from '${refundParsed.title}', routing to handleRefund.")
                    return@withContext handleRefund(context, refundParsed, sender, effectiveTimestamp, smsId, isBatchSync, replacingExpenseId)
                }

                if (localParsed?.isRefund == true && localParsed.amount > 0.0) {
                    Log.d(TAG, "Local parser detected confirmed refund where Cloud AI classified as non-expense/credit, routing to handleRefund.")
                    return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync, replacingExpenseId)
                }

                if (!aiParsed.isExpense) {
                    Log.d(TAG, "SMS classified by Cloud AI as non-expense (${aiParsed.classification}), ignoring (len=${rawText.length})")
                    return@withContext null
                }

                if (isValidAiAmount(aiParsed.amount, rawText)) {
                    val parsed = ParsedSms(
                        amount = aiParsed.amount,
                        currency = aiParsed.currency,
                        type = aiParsed.type,
                        title = SmsParser.preferredPayee(aiParsed.merchant, localParsed?.title),
                        accountInfo = aiParsed.accountInfo,
                        category = aiParsed.category,
                        isExpense = true,
                        rawText = rawText
                    )
                    return@withContext processAndInsertExpense(
                        context, parsed, sender, effectiveTimestamp, smsId, isBatchSync,
                        preloadedRules, preloadedInstrumentRules,
                        cloudAlreadyAttempted = true,
                        replacingExpenseId = replacingExpenseId
                    )
                }
            }
        }

        // 2. On-Device AI (Android AICore / Gemini Nano) fallback if OpenRouter is empty or unavailable
        if (AiCoreCategorizer.isAiCoreAvailable(context)) {
            val nanoParsed = AiCoreCategorizer.parseSmsTransaction(
                context = context,
                rawText = rawText,
                sender = sender
            )
            if (nanoParsed != null) {
                if (nanoParsed.isRefund && isValidAiAmount(nanoParsed.amount, rawText) && localParsed?.isRefund == true) {
                    val refundParsed = buildRefundParsedSms(
                        aiMerchant = nanoParsed.merchant,
                        aiAmount = nanoParsed.amount,
                        aiCurrency = nanoParsed.currency,
                        aiType = nanoParsed.type,
                        aiAccountInfo = nanoParsed.accountInfo,
                        localParsed = localParsed,
                        rawText = rawText
                    )
                    return@withContext handleRefund(context, refundParsed, sender, effectiveTimestamp, smsId, isBatchSync, replacingExpenseId)
                }

                if (localParsed?.isRefund == true && localParsed.amount > 0.0) {
                    Log.d(TAG, "Local parser detected confirmed refund where AICore classified as non-expense/credit, routing to handleRefund.")
                    return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync, replacingExpenseId)
                }

                if (!nanoParsed.isExpense) {
                    if (nanoParsed.classification.equals("other", ignoreCase = true) && localParsed?.isExpense == true) {
                        Log.d(TAG, "AICore returned OTHER while local parser matched expense, falling through to local parser.")
                    } else {
                        Log.d(TAG, "SMS classified by AICore as non-expense (${nanoParsed.classification}), ignoring (len=${rawText.length})")
                        return@withContext null
                    }
                } else if (isValidAiAmount(nanoParsed.amount, rawText)) {
                    val parsed = ParsedSms(
                        amount = nanoParsed.amount,
                        currency = nanoParsed.currency,
                        type = nanoParsed.type,
                        title = nanoParsed.merchant,
                        accountInfo = nanoParsed.accountInfo,
                        category = nanoParsed.category,
                        isExpense = true,
                        rawText = rawText
                    )
                    return@withContext processAndInsertExpense(
                        context, parsed, sender, effectiveTimestamp, smsId, isBatchSync,
                        preloadedRules, preloadedInstrumentRules,
                        cloudAlreadyAttempted = cloudAttempted,
                        replacingExpenseId = replacingExpenseId
                    )
                }
            }
        }

        // 3. Deterministic Local Regex Parser (100% offline fallback)
        if (localParsed != null) {
            if (localParsed.isRefund) {
                return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync, replacingExpenseId)
            }
            if (localParsed.isExpense) {
                return@withContext processAndInsertExpense(
                    context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync,
                    preloadedRules, preloadedInstrumentRules,
                    cloudAlreadyAttempted = cloudAttempted,
                    replacingExpenseId = replacingExpenseId
                )
            }
        }
        return@withContext null
    }

    private suspend fun com.example.data.ExpenseDao.insertOrReplaceInboxExpense(
        expense: ExpenseEntity,
        replacingId: Long?
    ): Long {
        val deletionEvents = getRelevantDeletions(expense.portableId, "reset:${expense.monthKey}",
            com.example.data.LedgerDeletion.fingerprint(expense))
        if (com.example.data.LedgerDeletion.blocking(expense, deletionEvents)) return -1L
        if (replacingId == null) return insertExpense(expense)
        if (!isUntouchedInboxExpense(replacingId)) return -1L
        val previous = getExpenseById(replacingId) ?: return -1L
        return if (replaceExpense(expense.copy(id = replacingId, portableId = previous.portableId)) == 1) replacingId else -1L
    }

    private fun buildRefundParsedSms(
        aiMerchant: String,
        aiAmount: Double,
        aiCurrency: String,
        aiType: com.example.data.ExpenseType,
        aiAccountInfo: String,
        localParsed: ParsedSms,
        rawText: String
    ): ParsedSms {
        val specificAi = aiMerchant.takeIf { SmsParser.isSpecificMerchant(it) }
        val specificLocal = localParsed.title.takeIf { SmsParser.isSpecificMerchant(it) }
        val refundMerchant = specificAi ?: specificLocal ?: "Refund / Reversal"
        return ParsedSms(
            amount = aiAmount,
            currency = aiCurrency,
            type = aiType,
            title = refundMerchant,
            accountInfo = aiAccountInfo,
            category = "Refund",
            isExpense = false,
            rawText = rawText,
            isRefund = true
        )
    }

    /**
     * Credit Reversal & Refund Auto-Reconciliation.
     * Identifies matching past debit expenditures in the last 30 days and offsets them.
     */
    suspend fun handleRefund(
        context: Context,
        parsed: ParsedSms,
        sender: String,
        timestamp: Long,
        smsId: Long = 0L,
        isBatchSync: Boolean = false,
        replacingExpenseId: Long? = null,
        rebuildMonth: String? = null
    ): ExpenseEntity? = withContext(Dispatchers.IO) {
        val rebuild = kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites]
        if (rebuild != null) {
            rebuild.writes.add {
                handleRefund(context, parsed, sender, timestamp, smsId, isBatchSync, replacingExpenseId, rebuild.monthKey)
            }
            return@withContext null
        }

        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val dao = app.database.expenseDao()
        val prefs = app.preferences

        val resultExpense = app.database.withTransaction {
            // 1. Fast-path smsId deduplication — skip if this SMS ID was already ingested
            if (smsId > 0L && dao.existsBySmsId(smsId, replacingExpenseId ?: 0, rebuildMonth)) {
                Log.d(TAG, "Fast-path smsId dedup in handleRefund: smsId=$smsId already stored, skipping.")
                return@withTransaction null
            }

            // 3. Robust duplicate refund check within a 24-hour window
            val isDuplicate = dao.existsRefundDuplicate(
                amount = parsed.amount,
                rawBody = parsed.rawText,
                sender = sender,
                merchant = parsed.title,
                minTimestamp = timestamp - 86400000L,
                maxTimestamp = timestamp + 86400000L,
                smsId = smsId
            )
            if (isDuplicate) {
                Log.d(TAG, "Duplicate refund detected within 24h window, skipping: amount=${parsed.amount}, merchant=${parsed.title}")
                return@withTransaction null
            }

            // Look back up to 30 days for a matching debit transaction
            val lookbackMillis = 30L * 24 * 60 * 60 * 1000
            val minTimestamp = timestamp - lookbackMillis
            val maxTimestamp = timestamp + 3600000L

            val hasSpecificMerchant = SmsParser.isSpecificMerchant(parsed.title)

            val sourceCode = com.example.data.ExchangeRates.code(parsed.currency)
            val sourceLabels = listOf(parsed.currency.uppercase(Locale.US), sourceCode, prefs.currency)
                .filter { it.isNotEmpty() && com.example.data.ExchangeRates.code(it) == sourceCode }
                .joinToString("|", "|", "|")
            val refundSuffix = com.example.util.InstrumentResolver.extractSuffix("", parsed.rawText)
                ?: com.example.util.InstrumentResolver.extractSuffix(parsed.accountInfo)
            val candidates = if (hasSpecificMerchant) {
                dao.getRefundCandidatesByMerchant(parsed.title.trim(), parsed.amount, minTimestamp, maxTimestamp, sourceLabels)
            } else {
                dao.getRefundCandidatesByAmount(parsed.amount, minTimestamp, maxTimestamp, sourceLabels)
            }.filter { candidate ->
                val suffix = com.example.util.InstrumentResolver.extractSuffix(candidate.accountInfo, candidate.rawBody)
                candidate.id != replacingExpenseId && (refundSuffix == null || suffix == null || suffix == refundSuffix)
            }
            val sameInstrument = candidates.filter {
                refundSuffix != null && com.example.util.InstrumentResolver.extractSuffix(it.accountInfo, it.rawBody) == refundSuffix
            }
            val eligible = sameInstrument.ifEmpty { candidates }
            val matching = eligible.singleOrNull() ?: eligible.singleOrNull {
                kotlin.math.abs((it.sourceAmount ?: it.amount) - parsed.amount) < 0.01
            }

            val preferredCurrency = prefs.currency.ifEmpty { parsed.currency }
            val effectiveMerchant = when {
                hasSpecificMerchant -> parsed.title.trim()
                matching != null && SmsParser.isSpecificMerchant(matching.merchantOrRecipient) -> matching.merchantOrRecipient.trim()
                else -> {
                    val extracted = SmsParser.extractRefundMerchant(parsed.rawText)
                    if (SmsParser.isSpecificMerchant(extracted)) {
                        extracted
                    } else {
                        "Refund / Reversal"
                    }
                }
            }
            val effectiveType = matching?.type ?: com.example.data.ExpenseType.MERCHANT

            val refundOriginal = when {
                hasSpecificMerchant -> parsed.title.trim()
                effectiveMerchant.isNotBlank() -> effectiveMerchant.trim()
                else -> "Refund / Reversal"
            }

            val effectiveCategory = if (matching != null && matching.category.isNotBlank() && !matching.category.equals("Refund", ignoreCase = true)) {
                matching.category
            } else {
                "Refund"
            }

            Log.d(TAG, "Recording refund transaction of ${parsed.amount} from '$effectiveMerchant'")
            // When a matching debit is found, its refundedAmount is already reduced via applyRefund(),
            // so mark the settled refund trail row excluded to avoid subtracting the refund twice.
            val refundEntity = app.exchangeRates.withCachedRate(ExpenseEntity(
                smsId = smsId,
                amount = parsed.amount,
                currency = parsed.currency,
                type = effectiveType,
                merchantOrRecipient = effectiveMerchant,
                originalMerchant = refundOriginal,
                accountInfo = parsed.accountInfo,
                category = effectiveCategory,
                rawBody = parsed.rawText,
                sender = sender,
                timestamp = timestamp,
                refundedAmount = 0.0,
                isReversal = true,
                isExcluded = (matching != null),
                refundPurchaseId = matching?.portableId
            ), preferredCurrency)
            val id = dao.insertOrReplaceInboxExpense(refundEntity, replacingExpenseId)
            if (id <= 0L) {
                Log.d(TAG, "Duplicate refund ignored by Room unique index, skipping applyRefund.")
                return@withTransaction null
            }

            // If a matching debit was identified, update its refunded amount
            if (matching != null) {
                dao.applyRefund(matching.id, parsed.amount)
            }
            if (replacingExpenseId == null) refundEntity.copy(id = id) else dao.getExpenseById(id)
        } ?: return@withContext null

        if (!isBatchSync && resultExpense.isConversionPending) app.refreshDisplayAmounts()
        if (!isBatchSync && prefs.isPersistentNotificationEnabled) {
            LiveExpenditureNotificationService.updateLiveExpenditure(context)
        }

        resultExpense
    }

    /**
     * Categorizes using deterministic merchant rules & aliases, remembered merchant preferences,
     * OpenRouter anthropic/claude-haiku-5.5, or heuristic classification.
     */
    suspend fun processAndInsertExpense(
        context: Context,
        parsed: ParsedSms,
        sender: String,
        timestamp: Long = System.currentTimeMillis(),
        smsId: Long = 0L,
        isBatchSync: Boolean = false,
        preloadedRules: List<MerchantRuleEntity>? = null,
        preloadedInstrumentRules: List<InstrumentRuleEntity>? = null,
        cloudAlreadyAttempted: Boolean = false,
        replacingExpenseId: Long? = null
    ): ExpenseEntity? = withContext(Dispatchers.IO) {
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val dao = app.database.expenseDao()
        val ruleDao = app.database.merchantRuleDao()
        val prefs = app.preferences

        val rebuild = kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites]
        // 0. Fast-path smsId check (indexed O(1)) — primary deduplication guard
        if (rebuild == null && smsId > 0L && replacingExpenseId == null && dao.existsBySmsId(smsId)) {
            Log.d(TAG, "Fast-path smsId dedup in processAndInsert: smsId=$smsId already stored, skipping.")
            return@withContext null
        }

        if (rebuild == null && replacingExpenseId == null && parsed.rawText.length > 10 && dao.existsByRawBody(
                parsed.rawText, sender, timestamp - 60_000L, timestamp + 60_000L, smsId
            )) return@withContext null

        val apiKey = prefs.openRouterApiKey.trim()
        val preferredCurrency = prefs.currency.ifEmpty { parsed.currency }

        var effectiveMerchant = parsed.title.trim()
        var finalCategory = parsed.category
        var isUnrecognized = false

        // 1. Auto-Rule & Merchant Alias Engine (Deterministic Local Classifier takes top precedence)
        val activeRules = preloadedRules ?: ruleDao.getAllRulesSync()
        val ruleMatch = resolveMerchantRule(activeRules, effectiveMerchant, parsed.rawText)
        val matchedCustomRule = ruleMatch != null
        if (ruleMatch != null) {
            finalCategory = ruleMatch.first
            effectiveMerchant = ruleMatch.second
            isUnrecognized = false
        } else {
            // Check if user previously mapped this merchant to a category
            val rememberedCategory = prefs.getMerchantCategory(effectiveMerchant)?.let {
                OpenRouterCategorizer.normalizeCategory(it, effectiveMerchant, parsed.rawText)
            }
            if (!rememberedCategory.isNullOrBlank() && rememberedCategory != "Uncategorized") {
                finalCategory = rememberedCategory
                isUnrecognized = false
            } else if (!cloudAlreadyAttempted && apiKey.isNotEmpty() && (finalCategory.isBlank() || finalCategory.equals("General", ignoreCase = true) || finalCategory.equals("Uncategorized", ignoreCase = true))) {
                val aiResult = OpenRouterCategorizer.categorizeSms(
                    rawText = parsed.rawText,
                    merchant = effectiveMerchant,
                    amount = parsed.amount,
                    currency = preferredCurrency,
                    apiKey = apiKey,
                    model = prefs.openRouterModel
                )
                if (aiResult.category == "UNKNOWN") {
                    finalCategory = "Uncategorized"
                    isUnrecognized = true
                } else {
                    finalCategory = aiResult.category
                }
            } else if (AiCoreCategorizer.isAiCoreAvailable(context) && (finalCategory.isBlank() || finalCategory.equals("General", ignoreCase = true) || finalCategory.equals("Uncategorized", ignoreCase = true))) {
                val nanoResult = AiCoreCategorizer.categorizeSms(
                    context = context,
                    rawText = parsed.rawText,
                    merchant = effectiveMerchant,
                    amount = parsed.amount,
                    currency = preferredCurrency
                )
                if (nanoResult.category == "UNKNOWN") {
                    finalCategory = "Uncategorized"
                    isUnrecognized = true
                } else {
                    finalCategory = nanoResult.category
                }
            } else {
                // Local fallback logic: if local/cloud category is General Spend, Payment, or Uncategorized, treat as unrecognized
                if (finalCategory.isBlank() ||
                    finalCategory.equals("Uncategorized", ignoreCase = true) ||
                    parsed.category.equals("General Spend", ignoreCase = true) ||
                    parsed.category.equals("Payment", ignoreCase = true)
                ) {
                    finalCategory = "Uncategorized"
                    isUnrecognized = true
                }
            }
        }

        if (!matchedCustomRule) {
            finalCategory = OpenRouterCategorizer.normalizeCategory(finalCategory, effectiveMerchant, parsed.rawText)
        }

        val lowerRaw = parsed.rawText.lowercase(Locale.US)
        val isSelfPayment = !matchedCustomRule && (
                parsed.type == com.example.data.ExpenseType.SELF ||
                finalCategory.equals("Self", ignoreCase = true) ||
                lowerRaw.contains("to own account") || lowerRaw.contains("self transfer") ||
                lowerRaw.contains("transferred to your own") || lowerRaw.contains("linked account") ||
                lowerRaw.contains("between your accounts") ||
                Regex("""\b(?:transfer\s+|paid\s+)?to\s+self(?!\s*(?:care|checkout|-))\b""").containsMatchIn(lowerRaw) ||
                lowerRaw.contains("to own a/c") || lowerRaw.contains("to self a/c") ||
                lowerRaw.contains("to my account")
        )

        val isExplicitCardPurchase = (Regex("""(?i)\bat\s+(?!\d{1,2}[:.]\d{2}\b)""").containsMatchIn(lowerRaw) ||
                lowerRaw.contains(" swiped ") ||
                lowerRaw.contains(" spent on card ") || lowerRaw.contains(" purchase ")) &&
                !lowerRaw.contains("towards") && !lowerRaw.contains("bill") && !lowerRaw.contains("cred") &&
                !lowerRaw.contains("card dues") && !lowerRaw.contains("autopay for card") &&
                !lowerRaw.contains("card repayment") && !lowerRaw.contains("payment received")

        val isCreditCardPayment = !isExplicitCardPurchase && (
                parsed.type == com.example.data.ExpenseType.CREDIT_CARD ||
                finalCategory.equals("Credit Card Bill", ignoreCase = true) ||
                lowerRaw.contains("towards your credit card") ||
                lowerRaw.contains("towards credit card") ||
                lowerRaw.contains("credit card bill") ||
                lowerRaw.contains("card dues") ||
                lowerRaw.contains("paid to cred") ||
                lowerRaw.contains("payment to cred") ||
                lowerRaw.contains("bill payment for card") ||
                lowerRaw.contains("autopay for card") ||
                (lowerRaw.contains("payment received") && lowerRaw.contains("card"))
        )

        val resolvedType = when {
            isSelfPayment || (matchedCustomRule && finalCategory == "Self") -> com.example.data.ExpenseType.SELF
            isCreditCardPayment || (matchedCustomRule && finalCategory == "Credit Card Bill") -> com.example.data.ExpenseType.CREDIT_CARD
            matchedCustomRule && finalCategory == "Transfers" -> com.example.data.ExpenseType.P2P
            else -> parsed.type
        }

        if (isSelfPayment) {
            finalCategory = "Self"
            isUnrecognized = false
            if (effectiveMerchant.isBlank() || effectiveMerchant.equals("Unknown", ignoreCase = true) || effectiveMerchant.equals("Merchant / Payee", ignoreCase = true)) {
                effectiveMerchant = "Self Transfer"
            }
        } else if (isCreditCardPayment) {
            finalCategory = "Credit Card Bill"
            isUnrecognized = false
            if (effectiveMerchant.isBlank() || effectiveMerchant.equals("Unknown", ignoreCase = true) || effectiveMerchant.equals("Merchant / Payee", ignoreCase = true)) {
                effectiveMerchant = "Credit Card Bill"
            }
        }

        if (resolvedType == com.example.data.ExpenseType.P2P) {
            effectiveMerchant = SmsParser.transferPayee(effectiveMerchant, parsed.rawText)
        }

        val firstParsedMerchant = when {
            parsed.title.isNotBlank() && !parsed.title.equals("Merchant / Payee", ignoreCase = true) && parsed.title.any { it.isLetter() } -> parsed.title.trim()
            effectiveMerchant.isNotBlank() -> effectiveMerchant.trim()
            else -> "Unknown"
        }

        val appInstance = context.applicationContext as? SpendTrackerApplication
        val instrumentRules = preloadedInstrumentRules ?: appInstance?.repository?.getAllInstrumentRulesSync() ?: emptyList()
        val matchedInstrumentRule = com.example.util.InstrumentResolver.findMatchingRule(
            accountInfo = parsed.accountInfo,
            rawBody = parsed.rawText,
            sender = sender,
            rules = instrumentRules
        )
        val finalAccountInfo = matchedInstrumentRule?.canonicalName ?: parsed.accountInfo

        val entity = app.exchangeRates.withCachedRate(ExpenseEntity(
            smsId = smsId,
            amount = parsed.amount,
            currency = parsed.currency,
            type = resolvedType,
            merchantOrRecipient = effectiveMerchant,
            originalMerchant = firstParsedMerchant,
            accountInfo = finalAccountInfo,
            category = finalCategory,
            rawBody = parsed.rawText,
            sender = sender,
            timestamp = timestamp
        ), preferredCurrency)

        suspend fun writeExpense(): ExpenseEntity? {
            val insertedId = app.database.withTransaction {
                if (smsId > 0 && dao.existsBySmsId(smsId, replacingExpenseId ?: 0, rebuild?.monthKey)) return@withTransaction -1L
                if (parsed.rawText.length > 10 && dao.existsByRawBody(
                        parsed.rawText, sender, timestamp - 60_000L, timestamp + 60_000L, smsId, replacingExpenseId ?: 0
                    )) return@withTransaction -1L
                val reference = if (isCreditCardPayment) cardPaymentReference.find(parsed.rawText)?.groupValues?.get(1) else null
                if (reference != null) {
                    val day = 86_400_000L
                    val recent = dao.getExpensesInTimeWindowSync(timestamp - day, timestamp + day, replacingExpenseId ?: 0)
                    val sourceCurrency = com.example.data.ExchangeRates.code(parsed.currency)
                    if (recent.any {
                        it.isCreditCardBill && (it.sourceAmount ?: it.amount) == parsed.amount &&
                            com.example.data.ExchangeRates.code(it.sourceCurrency ?: it.currency) == sourceCurrency &&
                            cardPaymentReference.find(it.rawBody)?.groupValues?.get(1).equals(reference, ignoreCase = true)
                    }) return@withTransaction -1L
                }
                dao.insertOrReplaceInboxExpense(entity, replacingExpenseId)
            }
            if (insertedId <= 0L) {
                Log.d(TAG, "Duplicate expense ignored by Room unique index, skipping alerts.")
                return null
            }
            val insertedExpense = if (replacingExpenseId == null) entity.copy(id = insertedId)
            else dao.getExpenseById(insertedId) ?: return null
            if (!isBatchSync && insertedExpense.isConversionPending) app.refreshDisplayAmounts()

            // Real-time alerts and guardrail checks (suppressed during batch sync to prevent notification storms & redundant I/O)
            if (!isBatchSync && !insertedExpense.isConversionPending) {
                dispatchPostInsertAlerts(context, prefs, insertedExpense, isUnrecognized, instrumentRules)
            }

            // 4. Update persistent notification (deferred during batch sync)
            if (!isBatchSync && prefs.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }

            return insertedExpense
        }

        if (rebuild != null) {
            rebuild.writes.add(::writeExpense)
            null
        } else {
            writeExpense()
        }
    }

    private fun resolveMerchantRule(
        activeRules: List<MerchantRuleEntity>,
        currentMerchant: String,
        rawText: String
    ): Pair<String, String>? {
        for (rule in activeRules) {
            val pattern = rule.merchantPattern.trim()
            if (pattern.isBlank()) continue
            val matches = com.example.data.MerchantRenameRule.matches(pattern, currentMerchant, rawText) ?: if (rule.isRegex && com.example.util.InputValidation.isSafeRegexPattern(pattern)) {
                try {
                    val regex = Regex(pattern, RegexOption.IGNORE_CASE)
                    regex.containsMatchIn(currentMerchant) || regex.containsMatchIn(rawText)
                } catch (_: Exception) { false }
            } else {
                val clean = pattern.removePrefix("*").removeSuffix("*").trim()
                if (clean.isEmpty()) {
                    false
                } else {
                    val wordRegex = Regex("(?<![A-Za-z0-9_])${Regex.escape(clean)}(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE)
                    wordRegex.containsMatchIn(currentMerchant) || wordRegex.containsMatchIn(rawText)
                }
            }
            if (matches) {
                val resolvedMerchant = if (rule.normalizedAlias.isNotBlank() && !rule.normalizedAlias.equals(rule.merchantPattern, ignoreCase = true)) {
                    rule.normalizedAlias.trim()
                } else {
                    currentMerchant
                }
                return rule.assignedCategory to resolvedMerchant
            }
        }
        return null
    }

    private suspend fun dispatchPostInsertAlerts(
        context: Context,
        prefs: com.example.data.ExpensePreferences,
        insertedExpense: ExpenseEntity,
        isUnrecognized: Boolean,
        instrumentRules: List<InstrumentRuleEntity>
    ) {
        val insertedId = insertedExpense.id
        val isUnknownTransfer = SmsParser.isUnknownAccountTransfer(insertedExpense)

        if (isUnknownTransfer) {
            SpendAlertManager.notifyUnknownTransfer(
                context = context,
                expenseId = insertedId,
                amount = insertedExpense.amount,
                currency = insertedExpense.currency,
                destinationToken = SmsParser.extractTransferDestinationToken(insertedExpense.rawBody, insertedExpense.merchantOrRecipient)
            )
        } else if (isUnrecognized) {
            SpendAlertManager.notifyUnrecognizedSpend(
                context = context,
                expenseId = insertedId,
                merchant = insertedExpense.merchantOrRecipient,
                amount = insertedExpense.amount,
                currency = insertedExpense.currency
            )
        }

        checkCategoryLimitAlert(context, insertedExpense)
        if (prefs.isVelocityAlertsEnabled) {
            checkVelocityPacingAlert(context, insertedExpense)
        }
        if (prefs.isAnomalyAlertsEnabled) {
            checkAnomalySpikeAlert(context, insertedExpense)
        }
        checkPossibleDuplicateSpend(context, insertedExpense)

        if (com.example.util.InstrumentResolver.isUnidentified(insertedExpense, instrumentRules)) {
            val detectedSuffix = com.example.util.InstrumentResolver.extractSuffix(insertedExpense.accountInfo, insertedExpense.rawBody)
            SpendAlertManager.notifyUnidentifiedInstrument(
                context = context,
                expenseId = insertedId,
                merchant = insertedExpense.merchantOrRecipient,
                amount = insertedExpense.amount,
                currency = insertedExpense.currency,
                detectedSuffix = detectedSuffix
            )
        }
    }

    suspend fun checkCategoryLimitAlert(context: Context, expense: ExpenseEntity) = withContext(Dispatchers.IO) {
        val currentMonthKey = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
        if (expense.monthKey != currentMonthKey || !expense.isCountableSpend) return@withContext
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext
        val dao = app.database.expenseDao()
        val prefs = app.preferences

        val category = expense.category
        val limit = prefs.getCategoryLimit(category)
        if (limit > 0.0) {
            val monthKey = expense.monthKey
            val ledger = com.example.engine.SpendLedger
            val totals = ledger.categoryBreakdown(
                dao.getExpensesForMonthSync(monthKey).filter { it.hasDisplayAmount(prefs.currency) },
                ledger.normalizeBlacklist(prefs.getBlacklistedMerchants())
            )
            val totalSpentInCat = totals[category]?.first ?: 0.0
            val ratio = totalSpentInCat / limit
            val tier = when {
                ratio >= 1.0 -> "100"
                ratio >= 0.8 -> "80"
                else -> return@withContext
            }
            val alertPrefs = context.getSharedPreferences("savior_spend_alerts", Context.MODE_PRIVATE)
            val dedupKey = "cat_${monthKey}_${category.lowercase(Locale.US)}_$tier"
            if (alertPrefs.getBoolean(dedupKey, false)) return@withContext
            SpendAlertManager.recordAlertKey(alertPrefs, dedupKey)
            SpendAlertManager.checkAndNotifyCategoryLimit(
                context = context,
                category = category,
                currentCategoryTotal = totalSpentInCat,
                categoryLimit = limit,
                currency = prefs.currency,
                monthKey = monthKey
            )
        }
    }

    suspend fun checkVelocityPacingAlert(context: Context, expense: ExpenseEntity) = withContext(Dispatchers.IO) {
        val currentMonthKey = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
        if (expense.monthKey != currentMonthKey) return@withContext

        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext
        val dao = app.database.expenseDao()
        val prefs = app.preferences
        val budget = prefs.monthlyBudget
        if (budget <= 0.0) return@withContext

        val monthExpenses = dao.getExpensesForMonthSync(expense.monthKey)
        val blacklisted = com.example.engine.SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants())
        val currentSpent = com.example.engine.SpendLedger.summarizeNetSpend(monthExpenses.filter { it.hasDisplayAmount(prefs.currency) }, blacklisted)

        SpendAlertManager.checkAndNotifySpendVelocity(
            context = context,
            currentSpent = currentSpent,
            monthlyBudget = budget,
            currency = prefs.currency
        )
    }

    suspend fun checkAnomalySpikeAlert(context: Context, expense: ExpenseEntity) = withContext(Dispatchers.IO) {
        if (!expense.isCountableSpend) return@withContext
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext
        val dao = app.database.expenseDao()
        val prefs = app.preferences

        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        val recentAmounts = dao.getRecentDebitAmounts(thirtyDaysAgo, prefs.currency)
        val median = com.example.engine.SpendLedger.trailingMedian(recentAmounts)

        SpendAlertManager.checkAndNotifyHighValueAnomaly(
            context = context,
            expense = expense,
            medianAmount = median,
            currency = prefs.currency
        )
    }

    suspend fun checkPossibleDuplicateSpend(context: Context, expense: ExpenseEntity) = withContext(Dispatchers.IO) {
        if (expense.isRefundOrReversal || expense.amount <= 0.0) return@withContext
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext
        val dao = app.database.expenseDao()
        val prefs = app.preferences

        val windowMillis = 120_000L // 120 seconds
        val minTimestamp = expense.timestamp - windowMillis
        val maxTimestamp = expense.timestamp + windowMillis

        val candidates = dao.getExpensesInTimeWindowSync(minTimestamp, maxTimestamp, expense.id)
        val duplicates = candidates.filter { candidate ->
            if (candidate.isRefundOrReversal || candidate.amount <= 0.0 ||
                !candidate.hasDisplayAmount(prefs.currency)) return@filter false
            val merchant = expense.merchantOrRecipient.trim()
            if (!com.example.sms.SmsParser.isSpecificMerchant(merchant) ||
                !candidate.merchantOrRecipient.trim().equals(merchant, ignoreCase = true)) return@filter false
            val minAmt = expense.amount * 0.80
            val maxAmt = expense.amount * 1.20
            candidate.amount in minAmt..maxAmt || (candidate.amount > 0.0 && expense.amount in (candidate.amount * 0.80)..(candidate.amount * 1.20))
        }

        if (duplicates.isNotEmpty()) {
            SpendAlertManager.checkAndNotifyPossibleDuplicateSpend(
                context = context,
                primaryExpense = expense,
                duplicateExpenses = duplicates,
                currency = prefs.currency
            )
        }
    }
}
