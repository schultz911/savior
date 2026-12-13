package com.example.service

import com.example.engine.SpendLedger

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

    internal var liveCloudTimeoutMs: Long = 8_500L
    internal var cloudParserOverride: (suspend (String, String, String, String) -> com.example.ai.AiParsedTransaction?)? = null

    internal fun isValidAiAmount(amount: Double, rawText: String, currency: String? = null): Boolean {
        if (!amount.isFinite() || amount <= 0.0 || amount > MAX_PLAUSIBLE_AMOUNT) return false
        val token = SmsParser.extractAmountAndCurrency(rawText) ?: return false
        return SmsParser.reviewAmountError(rawText) == null && token.first == amount &&
            (currency == null || com.example.data.ExchangeRates.code(token.second) == com.example.data.ExchangeRates.code(currency))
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
    ): ExpenseEntity? = withContext(Dispatchers.IO + (kotlinx.coroutines.currentCoroutineContext()[com.example.ai.CloudRequestSession] ?: com.example.ai.CloudRequestSession())) {
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val prefs = app.preferences
        val apiKey = prefs.openRouterApiKey.trim()

        // Inbox IDs can be reused. Corroborate with message identity before skipping parsing.
        if (smsId > 0L && kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites] == null) {
            val dao = app.database.expenseDao()
            val body = rawText.trim()
            if (dao.hasRecordedSms(smsId, sender, timestamp, body) ||
                (dao.duplicateMonth(body, sender, timestamp, smsId) != null &&
                    dao.claimInboxSms(body, sender, timestamp, smsId) == 1)) {
                Log.d(TAG, "Fast-path smsId dedup: smsId=$smsId already stored, skipping.")
                return@withContext null
            }
        }

        // 0.5. Suppress refund intimation, processing, or reference number messages (only actual settled refunds are recorded)
        if (SmsParser.reviewAmountError(rawText) != null || SmsParser.isRefundIntimationOrPending(rawText)) {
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
        if (apiKey.isNotEmpty()) {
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
            if (aiParsed != null && (!aiParsed.isRefund || localParsed?.isRefund == true)) {
                if (aiParsed.isRefund && isValidAiAmount(aiParsed.amount, rawText, aiParsed.currency) && localParsed?.isRefund == true) {
                    val refundParsed = buildRefundParsedSms(
                        aiMerchant = aiParsed.merchant,
                        aiAmount = aiParsed.amount,
                        aiCurrency = aiParsed.currency,
                        aiType = aiParsed.type,
                        aiAccountInfo = aiParsed.accountInfo,
                        localParsed = localParsed,
                        rawText = rawText
                    )
                    Log.d(TAG, "SMS classified by Cloud AI as REFUND, routing to handleRefund.")
                    return@withContext handleRefund(context, refundParsed, sender, effectiveTimestamp, smsId, isBatchSync, parserName = "OpenRouter")
                }

                if (localParsed?.isRefund == true && localParsed.amount > 0.0) {
                    Log.d(TAG, "Local parser detected confirmed refund where Cloud AI classified as non-expense/credit, routing to handleRefund.")
                    return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync)
                }

                if (!aiParsed.isExpense) {
                    Log.d(TAG, "SMS classified by Cloud AI as non-expense (${aiParsed.classification}), ignoring (len=${rawText.length})")
                    return@withContext null
                }

                if (isValidAiAmount(aiParsed.amount, rawText, aiParsed.currency)) {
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
                        parserName = "OpenRouter",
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
            if (nanoParsed != null && (!nanoParsed.isRefund || localParsed?.isRefund == true)) {
                if (nanoParsed.isRefund && isValidAiAmount(nanoParsed.amount, rawText, nanoParsed.currency) && localParsed?.isRefund == true) {
                    val refundParsed = buildRefundParsedSms(
                        aiMerchant = nanoParsed.merchant,
                        aiAmount = nanoParsed.amount,
                        aiCurrency = nanoParsed.currency,
                        aiType = nanoParsed.type,
                        aiAccountInfo = nanoParsed.accountInfo,
                        localParsed = localParsed,
                        rawText = rawText
                    )
                    return@withContext handleRefund(context, refundParsed, sender, effectiveTimestamp, smsId, isBatchSync, parserName = if (nanoParsed.isAiClassified) "On-device AI" else "Local rules")
                }

                if (localParsed?.isRefund == true && localParsed.amount > 0.0) {
                    Log.d(TAG, "Local parser detected confirmed refund where AICore classified as non-expense/credit, routing to handleRefund.")
                    return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync)
                }

                if (!nanoParsed.isExpense) {
                    if (nanoParsed.classification.equals("other", ignoreCase = true) && localParsed?.isExpense == true) {
                        Log.d(TAG, "AICore returned OTHER while local parser matched expense, falling through to local parser.")
                    } else {
                        Log.d(TAG, "SMS classified by AICore as non-expense (${nanoParsed.classification}), ignoring (len=${rawText.length})")
                        return@withContext null
                    }
                } else if (isValidAiAmount(nanoParsed.amount, rawText, nanoParsed.currency)) {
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
                        parserName = if (nanoParsed.isAiClassified) "On-device AI" else "Local rules",
                    )
                }
            }
        }

        // 3. Deterministic Local Regex Parser (100% offline fallback)
        if (localParsed != null) {
            if (localParsed.isRefund) {
                return@withContext handleRefund(context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync)
            }
            if (localParsed.isExpense) {
                return@withContext processAndInsertExpense(
                    context, localParsed, sender, effectiveTimestamp, smsId, isBatchSync,
                    preloadedRules, preloadedInstrumentRules,
                )
            }
        }
        return@withContext null
    }

    private suspend fun com.example.data.ExpenseDao.insertInboxExpense(
        context: Context, expense: ExpenseEntity,
    ): Long {
        val deletionEvents = getRelevantDeletions(expense.portableId, "reset:${expense.monthKey}",
            com.example.data.LedgerDeletion.fingerprint(expense))
        if (com.example.data.LedgerDeletion.blocking(expense, deletionEvents)) return -1L
        // The broadcast and Android's inbox clock can straddle a month boundary.
        val priorResets = deletionEvents.filter { it.smsTimestamp < 0 && it.month != expense.monthKey }
            .map { it.month }.distinct().flatMap { month ->
                getRelevantDeletions("reset:$month", "reset:$month", "")
            }
        val pending = com.example.data.LedgerDeletion.provisionalMatch(expense, deletionEvents + priorResets)
        if (pending != null) {
            val match = com.example.receiver.SmsReceiver().resolveInboxMatch(
                context, expense.sender, expense.rawBody, pending.recordedTime)
            if (match?.id == expense.smsId && match.timestamp == expense.timestamp) {
                saveLedgerDeletions(listOf(pending.copy(smsTimestamp = expense.timestamp, month = expense.monthKey)))
                return -1L
            }
        }
        return insertExpense(expense)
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
        rebuildMonth: String? = null,
        parserName: String = "Local rules"
    ): ExpenseEntity? = withContext(Dispatchers.IO) {
        val rebuild = kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites]
        if (rebuild != null) {
            rebuild.writes.add {
                handleRefund(context, parsed, sender, timestamp, smsId, isBatchSync, rebuild.monthKey, parserName)
            }
            return@withContext null
        }

        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val dao = app.database.expenseDao()
        val prefs = app.preferences

        val resultExpense = app.database.withTransaction {
            // 1. Fast-path smsId deduplication — skip if this SMS ID was already ingested
            if (smsId > 0L && dao.hasRecordedSms(smsId, sender, timestamp, parsed.rawText.trim())) {
                Log.d(TAG, "Fast-path smsId dedup in handleRefund: smsId=$smsId already stored, skipping.")
                return@withTransaction null
            }

            // Match unresolved IDs within the inbox lookup window.
            val isDuplicate = dao.existsRefundDuplicate(
                amount = parsed.amount,
                rawBody = parsed.rawText,
                sender = sender,
                timestamp = timestamp,
                smsId = smsId
            )
            if (isDuplicate) {
                if (smsId > 0L) dao.claimInboxSms(parsed.rawText, sender, timestamp, smsId)
                Log.d(TAG, "Duplicate refund ignored")
                return@withTransaction null
            }

            // Look back up to 30 days for a matching debit transaction
            val lookbackMillis = 30L * 24 * 60 * 60 * 1000
            val minTimestamp = timestamp - lookbackMillis
            val maxTimestamp = timestamp + 3600000L

            val hasSpecificMerchant = SmsParser.isSpecificMerchant(parsed.title)

            val sourceCode = com.example.data.ExchangeRates.code(parsed.currency)
            val refundSuffix = com.example.util.InstrumentResolver.extractSuffix("", parsed.rawText)
                ?: com.example.util.InstrumentResolver.extractSuffix(parsed.accountInfo)
            val candidates = if (hasSpecificMerchant) {
                dao.getRefundCandidatesByMerchant(parsed.title.trim(), parsed.amount, minTimestamp, maxTimestamp)
            } else {
                dao.getRefundCandidatesByAmount(parsed.amount, minTimestamp, maxTimestamp)
            }.filter { candidate ->
                val suffix = com.example.util.InstrumentResolver.extractSuffix(candidate.accountInfo, candidate.rawBody)
                sourceCode.isNotEmpty() &&
                    com.example.data.ExchangeRates.code(candidate.sourceCurrency ?: candidate.currency) == sourceCode &&
                    candidate.isCountableSpend && (refundSuffix == null || suffix == null || suffix == refundSuffix)
            }
            val sameInstrument = candidates.filter {
                refundSuffix != null && com.example.util.InstrumentResolver.extractSuffix(it.accountInfo, it.rawBody) == refundSuffix
            }
            val eligible = sameInstrument.ifEmpty { candidates }
            val matching = eligible.singleOrNull() ?: eligible.singleOrNull {
                com.example.util.Formatters.currencyDifference(it.sourceAmount ?: it.amount, parsed.amount) == 0.0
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

            Log.d(TAG, "Recording refund transaction")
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
                monthKey = rebuildMonth ?: ExpenseEntity.formatMonthKey(timestamp),
                refundedAmount = 0.0,
                isReversal = true,
                isExcluded = (matching != null),
                refundPurchaseId = matching?.portableId
            ), preferredCurrency)
            val id = dao.insertInboxExpense(context, refundEntity)
            if (id <= 0L) {
                Log.d(TAG, "Duplicate refund ignored by Room unique index, skipping applyRefund.")
                return@withTransaction null
            }

            // If a matching debit was identified, update its refunded amount
            if (matching != null) {
                dao.applyRefund(matching.id, parsed.amount)
            }
            refundEntity.copy(id = id)
        } ?: return@withContext null

        com.example.ai.CloudRetryControl.recordedWith(parserName)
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
        parserName: String = "Local rules"
    ): ExpenseEntity? = withContext(Dispatchers.IO) {
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext null
        val dao = app.database.expenseDao()
        val ruleDao = app.database.merchantRuleDao()
        val prefs = app.preferences

        val rebuild = kotlinx.coroutines.currentCoroutineContext()[SmsRebuildWrites]
        // 0. Fast-path smsId check (indexed O(1)) — primary deduplication guard
        if (rebuild == null && smsId > 0L && dao.hasRecordedSms(smsId, sender, timestamp, parsed.rawText.trim())) {
            Log.d(TAG, "Fast-path smsId dedup in processAndInsert: smsId=$smsId already stored, skipping.")
            return@withContext null
        }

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
                if (needsCategory(finalCategory)) {
                    finalCategory = "Uncategorized"
                    isUnrecognized = true
                }
            }
        }

        if (!matchedCustomRule) {
            finalCategory = OpenRouterCategorizer.normalizeCategory(finalCategory, effectiveMerchant, parsed.rawText)
        }

        val isSelfPayment = !matchedCustomRule && (
                parsed.type == com.example.data.ExpenseType.SELF ||
                finalCategory.trim().equals("Self", ignoreCase = true) ||
                SmsParser.isSelfTransfer(parsed.rawText))
        val isCreditCardPayment = parsed.type == com.example.data.ExpenseType.CREDIT_CARD ||
                finalCategory.trim().equals("Credit Card Bill", ignoreCase = true) ||
                SmsParser.isCardRepayment(parsed.rawText)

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
            timestamp = timestamp,
            monthKey = rebuild?.monthKey ?: ExpenseEntity.formatMonthKey(timestamp)
        ), preferredCurrency)

        suspend fun writeExpense(): ExpenseEntity? {
            val insertedId = app.database.withTransaction {
                if (smsId > 0 && dao.hasRecordedSms(smsId, sender, timestamp, parsed.rawText.trim())) return@withTransaction -1L
                if (parsed.rawText.length > 10 && dao.duplicateMonth(
                        parsed.rawText, sender, timestamp, smsId
                    ) != null) {
                    if (smsId > 0L) dao.claimInboxSms(parsed.rawText, sender, timestamp, smsId)
                    return@withTransaction -1L
                }
                val reference = if (isCreditCardPayment) cardPaymentReference.find(parsed.rawText)?.groupValues?.get(1) else null
                if (reference != null) {
                    val day = 86_400_000L
                    val recent = dao.getExpensesInTimeWindowSync(timestamp - day, timestamp + day, 0)
                    val sourceCurrency = com.example.data.ExchangeRates.code(parsed.currency)
                    if (recent.any {
                        it.isCreditCardBill && (it.sourceAmount ?: it.amount) == parsed.amount &&
                            com.example.data.ExchangeRates.code(it.sourceCurrency ?: it.currency) == sourceCurrency &&
                            cardPaymentReference.find(it.rawBody)?.groupValues?.get(1).equals(reference, ignoreCase = true)
                    }) return@withTransaction -1L
                }
                dao.insertInboxExpense(context, entity)
            }
            if (insertedId <= 0L) {
                Log.d(TAG, "Duplicate expense ignored by Room unique index, skipping alerts.")
                return null
            }
            val insertedExpense = entity.copy(id = insertedId)
            if (!isBatchSync && insertedExpense.isConversionPending) app.refreshDisplayAmounts()

            // Real-time alerts and guardrail checks (suppressed during batch sync to prevent notification storms & redundant I/O)
            if (!isBatchSync && insertedExpense.timestamp <= System.currentTimeMillis() &&
                !insertedExpense.isConversionPending &&
                !SpendLedger.isBlacklisted(insertedExpense.merchantOrRecipient, SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants()))
            ) {
                dispatchPostInsertAlerts(context, prefs, insertedExpense, isUnrecognized, instrumentRules)
            }

            // 4. Update persistent notification (deferred during batch sync)
            if (!isBatchSync && prefs.isPersistentNotificationEnabled) {
                LiveExpenditureNotificationService.updateLiveExpenditure(context)
            }

            com.example.ai.CloudRetryControl.recordedWith(parserName)
            return insertedExpense
        }

        if (rebuild != null) {
            rebuild.writes.add(::writeExpense)
            null
        } else {
            writeExpense()
        }
    }

    private fun needsCategory(category: String) = category.isBlank() ||
        category.equals("Uncategorized", true) || category.equals("General Spend", true) ||
        category.equals("Payment", true)

    internal fun previewCategory(
        parsed: ParsedSms,
        rules: List<MerchantRuleEntity>,
        prefs: com.example.data.ExpensePreferences,
        context: Context
    ): String {
        if (parsed.isRefund) return "Refund"
        val name = parsed.title.trim()
        val rule = resolveMerchantRule(rules, name, parsed.rawText)
        val saved = prefs.getMerchantCategory(name)?.let {
            OpenRouterCategorizer.normalizeCategory(it, name, parsed.rawText)
        }?.takeUnless { it.isBlank() || it == "Uncategorized" }
        val category = rule?.first ?: when (parsed.type) {
            com.example.data.ExpenseType.SELF -> "Self"
            com.example.data.ExpenseType.CREDIT_CARD -> "Credit Card Bill"
            else -> saved ?: if (needsCategory(parsed.category)) "Uncategorized"
                else OpenRouterCategorizer.normalizeCategory(parsed.category, name, parsed.rawText)
        }
        val provisional = prefs.openRouterApiKey.isNotBlank() || AiCoreCategorizer.isAiCoreAvailable(context)
        return if (provisional) "$category · Provisional" else category
    }

    private fun resolveMerchantRule(
        activeRules: List<MerchantRuleEntity>,
        currentMerchant: String,
        rawText: String
    ): Pair<String, String>? {
        for (rule in activeRules) {
            val pattern = rule.merchantPattern.trim()
            if (pattern.isBlank() || ExpenseEntity.isRefundCategory(rule.assignedCategory.trim())) continue
            val matches = com.example.data.MerchantRenameRule.matches(pattern, currentMerchant, rawText) ?: if (rule.isRegex && com.example.util.InputValidation.isSafeRegexPattern(pattern)) {
                try {
                    val regex = Regex(pattern, RegexOption.IGNORE_CASE)
                    regex.containsMatchIn(currentMerchant) || regex.containsMatchIn(rawText)
                } catch (_: Exception) { false }
            } else {
                com.example.data.matchesLiteralRule(pattern, currentMerchant, rawText)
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
                timestamp = insertedExpense.timestamp,
                amount = insertedExpense.amount,
                currency = insertedExpense.currency,
                destinationToken = SmsParser.extractTransferDestinationToken(insertedExpense.rawBody, insertedExpense.merchantOrRecipient)
            )
        } else if (isUnrecognized) {
            SpendAlertManager.notifyUnrecognizedSpend(
                context = context,
                expenseId = insertedId,
                timestamp = insertedExpense.timestamp,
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
            SpendAlertManager.notifyUnidentifiedInstrument(
                context = context,
                expenseId = insertedId,
                timestamp = insertedExpense.timestamp,
                merchant = insertedExpense.merchantOrRecipient,
                amount = insertedExpense.amount,
                currency = insertedExpense.currency,
                detectedSuffix = com.example.util.InstrumentResolver.extractSuffix(
                    insertedExpense.accountInfo, insertedExpense.rawBody
                ),
                accountInfo = insertedExpense.accountInfo,
                sender = insertedExpense.sender,
                rawBody = insertedExpense.rawBody
            )
        }
    }

    private val categoryAlertLock = Any()

    suspend fun checkCategoryLimitAlert(context: Context, expense: ExpenseEntity) =
        checkCategoryLimitAlerts(context, listOf(expense))

    internal suspend fun checkCategoryLimitAlerts(context: Context, expenses: Collection<ExpenseEntity>) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as? SpendTrackerApplication ?: return@withContext
        val prefs = app.preferences
        val now = System.currentTimeMillis()
        val monthKey = ExpenseEntity.formatMonthKey(now)
        val limits = com.example.data.effectiveCategoryLimits(prefs.getAllCategoryLimits())
        val ledger = com.example.engine.SpendLedger
        val blacklist = ledger.normalizeBlacklist(prefs.getBlacklistedMerchants())
        val categories = expenses.asSequence()
            .filter { it.timestamp <= now && it.monthKey == monthKey && it.isCountableSpend &&
                !ledger.isBlacklisted(it.merchantOrRecipient, blacklist) }
            .map { ExpenseEntity.categoryDisplayName(it.category) }
            .filter { it in limits }
            .toCollection(sortedSetOf(String.CASE_INSENSITIVE_ORDER))
        if (categories.isEmpty()) return@withContext
        val dao = app.database.expenseDao()
        val rows = com.example.data.withDueRefunds(dao.getExpensesForMonthSync(monthKey), now, dao.futureLinkedRefunds(now))
            .filter { it.timestamp <= now }
        val currency = prefs.currency
        val totals = ledger.categoryBreakdown(rows.filter { it.hasDisplayAmount(currency) }, blacklist)
        val pending by lazy { ledger.pendingByCategory(rows, currency, blacklist) }
        val alertPrefs = context.getSharedPreferences("savior_spend_alerts", Context.MODE_PRIVATE)
        for (category in categories) {
            val limit = limits.getValue(category)
            val totalSpentInCat = totals[category]?.first ?: 0.0
            val difference = com.example.util.Formatters.currencyDifference(totalSpentInCat, limit)
            val tier = when {
                difference > 0 -> "100"
                difference == 0.0 -> "reached"
                com.example.util.Formatters.percentUsed(totalSpentInCat, limit) >= 80 -> "80"
                else -> continue
            }
            val dedupKey = "cat_${monthKey}_${category.lowercase(Locale.ROOT)}_${currency}_${limit}_$tier"
            synchronized(categoryAlertLock) {
                if (alertPrefs.getBoolean(dedupKey, false) || !SpendAlertManager.canDeliverAlerts(context)) return@synchronized
                SpendAlertManager.checkAndNotifyCategoryLimit(
                    context = context,
                    category = category,
                    currentCategoryTotal = totalSpentInCat,
                    categoryLimit = limit,
                    pendingCount = pending[category] ?: 0,
                    currency = currency,
                    monthKey = monthKey
                )
                SpendAlertManager.recordAlertKey(alertPrefs, dedupKey)
            }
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

        val now = System.currentTimeMillis()
        val future = dao.futureLinkedRefunds(now)
        val monthExpenses = com.example.data.withDueRefunds(dao.getExpensesForMonthSync(expense.monthKey), now, future)
            .filter { it.timestamp <= now }
        val blacklisted = com.example.engine.SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants())
        val currentSpent = com.example.engine.SpendLedger.summarizeNetSpend(monthExpenses.filter { it.hasDisplayAmount(prefs.currency) }, blacklisted)

        val coverage = SpendLedger.conversionCoverage(monthExpenses, prefs.currency) {
            SpendLedger.isBlacklisted(it, blacklisted)
        }
        if (coverage == SpendLedger.ConversionCoverage.UNAVAILABLE) return@withContext
        val recurring = com.example.engine.RecurringDetectionEngine.currentBills(
            com.example.data.withDueRefunds(dao.getRecurringExpensesSync(), now, future),
            currentMonthKey, prefs.getIgnoredRecurringMerchants(), prefs.currency, blacklisted, now
        )
        if (recurring.reservePending) return@withContext
        SpendAlertManager.checkAndNotifySpendVelocity(
            context = context,
            bills = recurring.bills,
            now = now,
            provisional = coverage == SpendLedger.ConversionCoverage.PARTIAL,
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

        val now = System.currentTimeMillis()
        val median = SpendLedger.observedMedian(
            com.example.data.withDueRefunds(dao.getExpensesSinceSync(now - SpendLedger.MEDIAN_WINDOW_MS), now),
            prefs.currency, prefs.getBlacklistedMerchants(), now, excludeId = expense.id
        )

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

        val blacklist = SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants())
        if (!SpendLedger.eligibleDuplicate(expense, prefs.currency, blacklist)) return@withContext
        val windowMillis = SpendLedger.DUPLICATE_WINDOW_MS
        val minTimestamp = expense.timestamp - windowMillis
        val maxTimestamp = expense.timestamp + windowMillis

        val candidates = dao.getExpensesInTimeWindowSync(minTimestamp, maxTimestamp, expense.id)
        val duplicates = candidates.filter { SpendLedger.duplicateMatch(expense, it, prefs.currency, blacklist) }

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
