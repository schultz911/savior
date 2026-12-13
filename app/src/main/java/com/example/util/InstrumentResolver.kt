package com.example.util

import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleEntity
import com.example.ui.models.InstrumentType
import java.util.Locale

object InstrumentResolver {

    private val PREFIX_STRIP_REGEX = Regex("""(?i)^(?:a/c|acct|account|card|credit\s+card|upi)[\s:/\-•*]*""")
    private val DIGITS_SUFFIX_REGEX = Regex("""\d{3,6}""")
    private val LABELED_SUFFIX_REGEX = Regex(
        """(?i)\b(?:card|visa|mastercard|rupay|a/c|acct|account|upi)\s*(?:no\.?\s*)?[:#-]?\s*(\d{3,6})\b"""
    )
    private val CARD_NETWORK_REGEX = Regex("""(?i)\b(?:visa|mastercard|rupay)\s*[:#-]?\s*(?:xx|\*{2,}|•{2,})?\d{3,6}\b""")
    private val EXPLICIT_MASKED_SUFFIX_REGEX = Regex("""(?i)(?<![a-z0-9])(?:xx|[*]{2,}|•{2,})(\d{3,6})(?![a-z0-9])""")
    private val EXPLICIT_ENDING_SUFFIX_REGEX = Regex("""(?i)\bending\s+(?:in\s+)?(\d{3,6})\b""")
    private val ALPHANUM_SUFFIX_REGEX = Regex("""(?i)(?:[x*•]{2,4}[0-9]{1,4}|x{3,4})$""")
    private val RAW_BODY_ENDING_REGEX = Regex("""(?i)\bending\s+(?:in\s+)?(\d{3,6}|x{4})\b""")
    private val RAW_BODY_MASKED_REGEX = Regex("""(?i)(?:xx|[*]{2,}|••)([0-9A-Za-z]{3,6})""")
    private val RAW_BODY_PATTERNS = listOf(
        RAW_BODY_ENDING_REGEX,
        RAW_BODY_MASKED_REGEX,
        LABELED_SUFFIX_REGEX
    )

    private val ACE_CARD_REGEX = Regex("""\baxis\s+ace\b|\bace\s+(?:credit\s+)?card\b""", RegexOption.IGNORE_CASE)
    private val REGEX_METACHARACTERS = charArrayOf('\\', '[', ']', '(', ')', '{', '}', '.', '*', '+', '?', '^', '$', '|')
    private val MARKER_REGEX_CACHE = java.util.concurrent.ConcurrentHashMap<String, Regex?>()

    /**
     * Finds a matching user-defined instrument rule by evaluating regex markers and last 4 digits.
     */
    fun findMatchingRule(
        accountInfo: String,
        rawBody: String = "",
        sender: String = "",
        rules: List<InstrumentRuleEntity>
    ): InstrumentRuleEntity? {
        if (rules.isEmpty()) return null
        // A manual choice takes precedence over incidental markers in the message.
        if (sender.equals("Manual", ignoreCase = true) || rawBody.startsWith("Manual Entry:")) {
            val named = rules.filter { it.canonicalName.equals(accountInfo.trim(), ignoreCase = true) }
            if (named.isNotEmpty()) return named.singleOrNull()
            // A generated summary is not evidence of the account used.
            if (extractSuffix(accountInfo) == null) return null
            return findMatchingRule(accountInfo, "", "", rules)
        }
        rules.singleOrNull { it.isMarkerOnly && it.canonicalName == accountInfo }?.let { return it }
        val suffix = extractSuffix(accountInfo, rawBody)?.uppercase(Locale.US)

        val issuer = detectBankOrIssuer(sender, rawBody) ?: detectBankOrIssuer("", accountInfo)
        val type = determineType(accountInfo, rawBody)
        val candidates = rules.filter { rule ->
            val bankName = rule.bankName.trim()
            val ruleIssuer = detectBankOrIssuer("", bankName) ?: bankName
            val ending = rule.last4.trim()
            val ruleType = ruleType(rule)
            (type == InstrumentType.OTHER || ruleType == InstrumentType.OTHER || type == ruleType) &&
                (issuer == null || ruleIssuer.isBlank() || issuer.equals(ruleIssuer, ignoreCase = true)) &&
                (suffix == null || ending.isEmpty() || suffix.equals(ending, ignoreCase = true))
        }

        if (suffix != null) {
            val matchingEndings = candidates.filter { suffix.equals(it.last4.trim(), ignoreCase = true) }
            val issuerMatches = matchingEndings.filter { it.bankName.isNotBlank() }
            val exact = if (issuer != null && issuerMatches.isNotEmpty()) issuerMatches else matchingEndings
            exact.singleOrNull()?.let { return it }
        }

        // Explicit markers can distinguish rules when issuer or ending alone cannot.
        val markerMatches = mutableListOf<InstrumentRuleEntity>()
        for (rule in candidates) {
            val markers = rule.getMarkerList()
            for (marker in markers) {
                val hasMetacharacters = marker.any { it in REGEX_METACHARACTERS }
                if (!hasMetacharacters) {
                    if (rawBody.contains(marker, ignoreCase = true) ||
                        accountInfo.contains(marker, ignoreCase = true) ||
                        sender.contains(marker, ignoreCase = true)
                    ) {
                        markerMatches.add(rule)
                        break
                    }
                } else {
                    val cached = MARKER_REGEX_CACHE[marker]
                    val regex = cached ?: if (InputValidation.isSafeRegexPattern(marker)) {
                        try {
                            Regex(marker, RegexOption.IGNORE_CASE).also { if (MARKER_REGEX_CACHE.size < 256) MARKER_REGEX_CACHE[marker] = it }
                        } catch (_: Exception) {
                            null
                        }
                    } else null
                    if (regex != null) {
                        if (regex.containsMatchIn(rawBody) || regex.containsMatchIn(accountInfo) || regex.containsMatchIn(sender)) {
                            markerMatches.add(rule)
                            break
                        }
                    } else {
                        if (rawBody.contains(marker, ignoreCase = true) ||
                            accountInfo.contains(marker, ignoreCase = true) ||
                            sender.contains(marker, ignoreCase = true)
                        ) {
                            markerMatches.add(rule)
                            break
                        }
                    }
                }
            }
        }

        return markerMatches.singleOrNull()
    }

    internal fun ruleType(rule: InstrumentRuleEntity): InstrumentType {
        val name = rule.cardOrAccountName
        return if (detectCardProduct(name) != null) InstrumentType.CARD else determineType(name)
    }

    fun sameInstrumentRuleIdentity(first: InstrumentRuleEntity, second: InstrumentRuleEntity): Boolean {
        if (first.isMarkerOnly || second.isMarkerOnly) {
            return first.isMarkerOnly && second.isMarkerOnly &&
                first.getMarkerList().toSet() == second.getMarkerList().toSet()
        }
        if (first.canonicalName.equals(second.canonicalName, ignoreCase = true)) return true
        val ending = first.last4.trim()
        if (ending.isEmpty() || !ending.equals(second.last4.trim(), ignoreCase = true)) return false
        val firstBank = detectBankOrIssuer("", first.bankName) ?: first.bankName.trim()
        val secondBank = detectBankOrIssuer("", second.bankName) ?: second.bankName.trim()
        val type = ruleType(first)
        return firstBank.isNotEmpty() && firstBank.equals(secondBank, ignoreCase = true) &&
            type != InstrumentType.OTHER && type == ruleType(second)
    }

    /**
     * Determines if a transaction uses an unidentified or unregistered payment instrument
     * (including a newly seen account number or last-4 digits with no matching InstrumentRuleEntity).
     */
    fun isUnidentified(
        expense: ExpenseEntity,
        rules: List<InstrumentRuleEntity>
    ): Boolean {
        if (expense.isRefundOrReversal || expense.isCreditCardBill || expense.isSelfTransfer) {
            return false
        }
        val raw = expense.accountInfo.trim()
        if (raw.equals("Cash", ignoreCase = true) ||
            raw.equals("Cash / Manual", ignoreCase = true) ||
            raw.equals("Other / Cash", ignoreCase = true)
        ) {
            return false
        }
        val matchedRule = findMatchingRule(expense.accountInfo, expense.rawBody, expense.sender, rules)
        return matchedRule == null
    }

    /**
     * Extracts the 3 to 6 character account identifier / last 4 digits (e.g. "4821", "XXXX").
     */
    fun extractSuffix(accountInfo: String, rawBody: String = ""): String? {
        val trimmed = accountInfo.trim()
        if (trimmed.isNotBlank()) {
            val stripped = PREFIX_STRIP_REGEX.replace(trimmed, "").trim()
            val target = if (stripped.isNotBlank()) stripped else trimmed

            // Prefer account markers over unrelated numbers in descriptions.
            EXPLICIT_MASKED_SUFFIX_REGEX.find(target)?.let { return it.groupValues[1] }
            EXPLICIT_ENDING_SUFFIX_REGEX.find(target)?.let { return it.groupValues[1] }

            LABELED_SUFFIX_REGEX.find(trimmed)?.let { return it.groupValues[1] }
            if (DIGITS_SUFFIX_REGEX.matches(target)) return target

            // 2. If target is a masked alphanumeric suffix (e.g. "XXXX", "XX48"), extract it
            val alphaNumMatch = ALPHANUM_SUFFIX_REGEX.find(target)
            if (alphaNumMatch != null) {
                val candidate = alphaNumMatch.value
                if (!candidate.equals("cash", ignoreCase = true) && !candidate.equals("null", ignoreCase = true)) {
                    return candidate.uppercase(Locale.US)
                }
            }
        }

        // Try extracting from raw SMS text if accountInfo lacks suffix
        if (rawBody.isNotBlank()) {
            for (p in RAW_BODY_PATTERNS) {
                val m = p.find(rawBody)
                if (m != null) {
                    val candidate = m.groupValues[1]
                    if (candidate.isNotBlank() && !candidate.equals("cash", ignoreCase = true) && !candidate.equals("ending", ignoreCase = true) && !candidate.equals("null", ignoreCase = true)) {
                        return candidate.uppercase(Locale.US)
                    }
                }
            }
        }
        return null
    }

    fun registrationLabel(accountInfo: String, suffix: String?): String {
        val kind = when (determineType(accountInfo)) {
            InstrumentType.CARD -> "card"
            InstrumentType.BANK_ACCOUNT -> "account"
            InstrumentType.UPI -> "UPI"
            InstrumentType.OTHER -> "instrument"
        }
        return "Register $kind" + (suffix?.takeIf { it.isNotBlank() }?.let { " ••$it" } ?: "")
    }

    fun determineType(accountInfo: String, rawBody: String = "", expenseType: ExpenseType = ExpenseType.MERCHANT): InstrumentType {
        if (expenseType == ExpenseType.CREDIT_CARD) return InstrumentType.CARD
        if (rawBody.isNotBlank() && accountInfo.isNotBlank()) {
            val explicit = determineType(accountInfo)
            if (explicit == InstrumentType.CARD || explicit == InstrumentType.BANK_ACCOUNT) return explicit
        }
        val combined = "$accountInfo $rawBody".lowercase(Locale.US)
        return when {
            combined.contains("card") ||
                CARD_NETWORK_REGEX.containsMatchIn(combined) -> InstrumentType.CARD
            combined.contains("upi") -> InstrumentType.UPI
            combined.contains("a/c") || combined.contains("acct") || combined.contains("account") || combined.contains("bank") -> InstrumentType.BANK_ACCOUNT
            else -> InstrumentType.fromAccountInfo(accountInfo)
        }
    }

    /**
     * Detects bank or financial institution name from SMS sender and body text.
     */
    fun detectBankOrIssuer(sender: String, rawBody: String): String? {
        val s = sender.uppercase(Locale.US)
        val b = rawBody.lowercase(Locale.US)

        // 1. Sender ID matching
        val senderBank = when {
            s.contains("HDFC") -> "HDFC"
            s.contains("ICICI") -> "ICICI"
            s.contains("SBICRD") || s.contains("SBIINB") || s.contains("SBIPSG") || s.endsWith("SBI") || s.contains("-SBI") -> "SBI"
            s.contains("AXIS") -> "Axis"
            s.contains("KOTAK") -> "Kotak"
            s.contains("AMEX") -> "Amex"
            s.contains("CITI") -> "Citi"
            s.contains("IDFC") -> "IDFC FIRST"
            s.contains("RBL") -> "RBL"
            s.contains("INDUS") -> "IndusInd"
            s.contains("PNB") -> "PNB"
            s.contains("BOB") -> "Bank of Baroda"
            s.contains("CANARA") || s.contains("CANBNK") -> "Canara"
            s.contains("YES") -> "Yes Bank"
            s.contains("ONECRD") || s.contains("ONECARD") -> "OneCard"
            s.contains("AUBL") || s.contains("AUBANK") -> "AU Bank"
            s.contains("FED") -> "Federal Bank"
            s.contains("HSBC") -> "HSBC"
            s.contains("SCB") || s.contains("STAN") -> "StanChart"
            else -> null
        }
        if (senderBank != null) return senderBank

        // 2. Body text matching
        return when {
            b.contains("hdfc bank") || b.contains("hdfc") -> "HDFC"
            b.contains("icici bank") || b.contains("icici") -> "ICICI"
            b.contains("state bank of india") || b.contains("sbi card") || b.contains("sbi") -> "SBI"
            b.contains("axis bank") || b.contains("axis") -> "Axis"
            b.contains("kotak bank") || b.contains("kotak mahindra") || b.contains("kotak") -> "Kotak"
            b.contains("american express") || b.contains("amex") -> "Amex"
            b.contains("citibank") || b.contains("citi bank") || b.contains("citi") -> "Citi"
            b.contains("idfc first") || b.contains("idfc bank") || b.contains("idfc") -> "IDFC FIRST"
            b.contains("rbl bank") || b.contains("rbl") -> "RBL"
            b.contains("indusind bank") || b.contains("indusind") -> "IndusInd"
            b.contains("bank of baroda") || b.contains("bob bank") -> "Bank of Baroda"
            b.contains("punjab national bank") || b.contains("pnb") -> "PNB"
            b.contains("canara bank") || b.contains("canara") -> "Canara"
            b.contains("yes bank") -> "Yes Bank"
            b.contains("onecard") -> "OneCard"
            b.contains("federal bank") -> "Federal Bank"
            b.contains("hsbc bank") || b.contains("hsbc") -> "HSBC"
            b.contains("standard chartered") || b.contains("stanchart") -> "StanChart"
            else -> null
        }
    }

    /**
     * Detects specific card product names (e.g. Millennia, Regalia, Amazon Pay, etc.).
     */
    fun detectCardProduct(rawBody: String): String? {
        val b = rawBody.lowercase(Locale.US)
        return when {
            b.contains("millennia") -> "Millennia"
            b.contains("regalia") -> "Regalia"
            b.contains("infinia") -> "Infinia"
            b.contains("tata neu") -> "Tata Neu"
            b.contains("simplyclick") -> "SimplyCLICK"
            b.contains("simplysave") -> "SimplySAVE"
            b.contains("amazon pay") -> "Amazon Pay"
            b.contains("flipkart axis") -> "Flipkart Axis"
            b.contains("coral") -> "Coral"
            b.contains("rubyx") -> "Rubyx"
            b.contains("sapphiro") -> "Sapphiro"
            b.contains("onecard") -> "OneCard"
            ACE_CARD_REGEX.containsMatchIn(b) -> "ACE"
            b.contains("magnus") -> "Magnus"
            b.contains("atlas") -> "Atlas"
            b.contains("swiggy hdfc") -> "Swiggy HDFC"
            else -> null
        }
    }

    /**
     * Constructs a cross-linking map across all transactions.
     * Maps issuer, instrument type and ending to the richest
     * unified canonical display name (e.g. "HDFC Millennia Card ••4821", "A/c ••XXXX").
     */
    fun buildCrossLinkMap(expenses: List<ExpenseEntity>): Map<String, String> {
        data class Meta(
            val type: InstrumentType,
            val suffix: String,
            val bank: String,
            val products: MutableSet<String> = mutableSetOf()
        )

        val metaMap = mutableMapOf<String, Meta>()

        for (exp in expenses) {
            if (exp.rawBody.startsWith("Manual Entry:")) continue
            val suffix = extractSuffix(exp.accountInfo, exp.rawBody) ?: continue
            val type = determineType(exp.accountInfo, exp.rawBody, exp.type)
            val bank = detectBankOrIssuer(exp.sender, exp.rawBody) ?: detectBankOrIssuer("", exp.accountInfo) ?: continue
            if (type == InstrumentType.OTHER) continue
            val key = "${type.name}_${bank}_$suffix"

            val entry = metaMap.getOrPut(key) { Meta(type, suffix, bank) }

            val product = detectCardProduct(exp.rawBody)
            if (product != null) entry.products.add(product)
        }

        val resultMap = mutableMapOf<String, String>()
        for ((key, meta) in metaMap) {
            val bank = meta.bank
            val product = meta.products.firstOrNull()
            val suffix = meta.suffix

            val canonicalName = when (meta.type) {
                InstrumentType.CARD -> when {
                    product == null -> "$bank Card ••$suffix"
                    product.startsWith(bank, ignoreCase = true) -> "$product Card ••$suffix"
                    else -> "$bank $product Card ••$suffix"
                }
                InstrumentType.BANK_ACCOUNT -> "$bank A/c ••$suffix"
                InstrumentType.UPI -> "$bank UPI ••$suffix"
                InstrumentType.OTHER -> continue
            }
            resultMap[key] = canonicalName
        }

        return resultMap
    }

    /**
     * Resolves an individual transaction to its canonical instrument name.
     * Evaluates user-defined instrument rules first before falling back to crossLinkMap or standard extraction.
     */
    fun walletKey(
        expense: ExpenseEntity,
        crossLinkMap: Map<String, String>,
        rules: List<InstrumentRuleEntity>
    ): String {
        if (!expense.isCreditCardBill) {
            val rule = findMatchingRule(expense.accountInfo, expense.rawBody, expense.sender, rules)
            if (rule != null) return ruleKey(rule)
        }
        return resolveInstrument(expense, crossLinkMap)
    }

    internal fun walletGroups(
        rows: List<ExpenseEntity>, crossLinkMap: Map<String, String>, rules: List<InstrumentRuleEntity>
    ): Map<String, List<ExpenseEntity>> = rows.groupByTo(sortedMapOf(String.CASE_INSENSITIVE_ORDER)) {
        walletKey(it, crossLinkMap, rules)
    }

    fun ruleKey(rule: InstrumentRuleEntity) = "rule:" + rule.id

    fun resolveInstrument(
        expense: ExpenseEntity,
        crossLinkMap: Map<String, String> = emptyMap(),
        rules: List<InstrumentRuleEntity> = emptyList()
    ): String {
        if (expense.isCreditCardBill) {
            return "Credit Card Bills"
        }

        // 1. Check user-defined instrument rules first
        val matchedRule = findMatchingRule(expense.accountInfo, expense.rawBody, expense.sender, rules)
        if (matchedRule != null) {
            return matchedRule.canonicalName
        }

        val raw = expense.accountInfo.trim()
        if (raw.isBlank() || raw.equals("null", ignoreCase = true)) return "Unknown instrument"
        if (raw.equals("Other / Cash", ignoreCase = true) || raw.equals("Cash / Manual", ignoreCase = true)) {
            return "Other / Cash"
        }

        if (expense.rawBody.startsWith("Manual Entry:")) return cleanRawAccountInfo(raw)
        val suffix = extractSuffix(raw, expense.rawBody)
        val type = determineType(raw, expense.rawBody, expense.type)
        val bank = detectBankOrIssuer(expense.sender, expense.rawBody) ?: detectBankOrIssuer("", raw)

        if (suffix != null && bank != null) {
            crossLinkMap["${type.name}_${bank}_$suffix"]?.let { return it }
            return when (type) {
                InstrumentType.CARD -> "$bank Card ••$suffix"
                InstrumentType.BANK_ACCOUNT -> "$bank A/c ••$suffix"
                InstrumentType.UPI -> "$bank UPI ••$suffix"
                InstrumentType.OTHER -> raw
            }
        }

        // Clean A/C prefix variations even if no standard suffix could be isolated
        return cleanRawAccountInfo(raw)
    }

    /**
     * Cleans up casing and formatting discrepancies like A/CXXXX vs A/cXXXX.
     */
    fun cleanRawAccountInfo(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("a/c", ignoreCase = true)) {
            val rest = trimmed.substring(3).trimStart(' ', ':', '-', '•', '*')
            return if (rest.isNotBlank()) "A/c ••$rest" else "A/c"
        }
        if (trimmed.startsWith("card", ignoreCase = true)) {
            val rest = trimmed.substring(4).trimStart(' ', ':', '-', '•', '*')
            return if (rest.isNotBlank()) "Card ••$rest" else "Card"
        }
        if (trimmed.startsWith("upi", ignoreCase = true)) {
            val rest = trimmed.substring(3).trimStart(' ', ':', '-', '•', '*')
            return if (rest.isNotBlank()) "UPI ••$rest" else "UPI"
        }
        return trimmed
    }

    /**
     * Checks if a given transaction matches the selected instrument filter.
     */
    fun matchesInstrument(
        expense: ExpenseEntity,
        selectedAccount: String?,
        crossLinkMap: Map<String, String> = emptyMap(),
        rules: List<InstrumentRuleEntity> = emptyList()
    ): Boolean {
        if (selectedAccount == null) return true

        if (selectedAccount.equals("Credit Card Bills", ignoreCase = true)) {
            return expense.isCreditCardBill
        }

        return walletKey(expense, crossLinkMap, rules).equals(selectedAccount, ignoreCase = true)
    }

    /**
     * Drafts a pre-filled InstrumentRuleEntity from an ExpenseEntity, centralizing
     * bank/card/suffix/marker extraction behind one interface.
     */
    fun draftRuleFromExpense(expense: ExpenseEntity): InstrumentRuleEntity {
        val suffix = extractSuffix(expense.accountInfo, expense.rawBody) ?: ""
        val bank = detectBankOrIssuer(expense.sender, expense.rawBody) ?: detectBankOrIssuer("", expense.accountInfo).orEmpty()
        val cardProduct = detectCardProduct(expense.rawBody) ?: ""
        val markers = mutableListOf<String>()
        if (suffix.isNotBlank()) {
            markers.add(suffix)
        } else if (expense.sender.isNotBlank()) {
            // Only use shared bank sender as a marker when no last-4 suffix is available
            markers.add(expense.sender)
        }
        if (cardProduct.isNotBlank()) markers.add(cardProduct)
        return InstrumentRuleEntity(
            bankName = bank,
            cardOrAccountName = cardProduct,
            last4 = suffix,
            markers = InstrumentRuleEntity.markersToString(markers)
        )
    }

    /**
     * Drafts a pre-filled InstrumentRuleEntity from a display accountInfo string.
     */
    fun draftRuleFromAccountInfo(accountInfo: String): InstrumentRuleEntity {
        val suffix = extractSuffix(accountInfo) ?: ""
        val bank = detectBankOrIssuer("", accountInfo) ?: ""
        val cardProduct = detectCardProduct(accountInfo) ?: ""
        val markers = mutableListOf<String>()
        if (suffix.isNotBlank()) markers.add(suffix)
        if (cardProduct.isNotBlank()) markers.add(cardProduct)
        return InstrumentRuleEntity(
            bankName = bank,
            cardOrAccountName = cardProduct,
            last4 = suffix,
            markers = InstrumentRuleEntity.markersToString(markers)
        )
    }
}
