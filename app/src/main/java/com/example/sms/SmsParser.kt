package com.example.sms

import com.example.data.ExpenseType
import java.util.Locale
import java.util.regex.Pattern

object SmsParser {

    // Check the complete SMS, including instructions after the transaction details.
    private val OTP_EXCLUSION_REGEX = Regex(
        """\b(?:otp|passcode|one[- ]?time[- ]+(?:password|code|passcode|pin|number)|""" +
        """(?:verification|login|authentication|security|secret)\s+(?:number|code|pin)|(?:auth(?:ori[sz]ation)?|transaction|payment)\s+code|""" +
        """is\s+your\s+(?:code|pin)|(?:pin|your code)\s*(?:is|:|-)?\s*\d{4,8}|""" +
        """(?:share|enter|use)\s+(?:this|the|your)\s+code|(?:use|enter|type)\s*:?\s*\d{4,8})\b"""
    )

    private val PROMO_LOAN_EXCLUSION_REGEX = Regex(
        """\b(loan\s+(?:disbursed|approved|sanctioned|offer|limit)|disbursal\s+of|avail\s+(?:now|loan)|get\s+loan|pre-approved|zero\s+processing\s+fee|apply\s+now|congratulations|claim\s+your|cash\s+prize)\b"""
    )

    private val CONDITIONAL_LOAN_REGEX = Regex(
        """\b(personal\s+loan|instant\s+loan|credit\s+line|click\s+here|discount\s+on)\b"""
    )

    private val LOAN_REPAYMENT_CUE_REGEX = Regex(
        """\b(debited|spent|charged|swiped|emi|repayment|auto[- ]?debit|ecs|nach|paid\s+(?:for|towards|at)|deducted)\b"""
    )

    private fun isPromoOrLoanSpam(lower: String): Boolean {
        if (PROMO_LOAN_EXCLUSION_REGEX.containsMatchIn(lower)) return true
        if (CONDITIONAL_LOAN_REGEX.containsMatchIn(lower) && !LOAN_REPAYMENT_CUE_REGEX.containsMatchIn(lower)) {
            return true
        }
        return false
    }

    private val depositNotice = Regex("""\b(salary credited|deposited)\b""")

    // Keywords identifying refunds, reversals, and chargebacks
    private val REFUND_KEYWORDS = listOf(
        "refund", "refunded", "reversal", "reversed", "credited back", "returned", "reversed to your"
    )

    // Keywords identifying outgoing spend / debit / transfer
    private val DEBIT_KEYWORDS = listOf(
        "debited", "debit alert", "withdrawn", "atm wdl", "cash withdrawal",
        "deducted", "deduction", "charged to your a/c", "direct debit",
        "upi", "via upi", "upi txn", "upi-debit", "upi transfer", "upi payment",
        "upi/p2m", "upi/p2a", "by upi"
    )

    private val TRANSFER_KEYWORDS = listOf(
        "transferred", "transfer of", "transfer to", "sent to", "sent via zelle",
        "zelle to", "venmo to", "wire transfer", "neft", "imps", "upi to",
        "sent via upi", "transferred via upi", "upi transfer to", "sent to vpa",
        "p2p transfer", "sent money", "you paid"
    )

    private val SPEND_KEYWORDS = listOf(
        "spent", "purchase of", "charged", "swiped", "used at", "pos txn", "transaction of",
        "payment of", "paid at", "spent on", "apple pay", "google pay", "card ending",
        "txn of", "paid to", "paid via upi", "paid using upi", "upi/p2m"
    )

    // Regex for matching amounts with currency symbols or codes
    // Matches: $100, $ 100.50, USD 45.00, Rs.50000.00, Rs. 50,000.00, INR 5,00,000.00
    private val AMOUNT_PATTERNS = listOf(
        // $ / € / £ / ₹ / Rs followed by number (word boundary before alpha currency codes to avoid CARS24 / fraud)
        Pattern.compile("""(?i)((?:CA|AU)\$|[$€£¥₹]|\b(?:Rs\.?|INR|USD|EUR|GBP|CAD|AUD))\s*([0-9]+(?:[.,]+[0-9]+)*)"""),
        // Number followed by USD / EUR / etc.
        Pattern.compile("""(?i)([0-9]+(?:[.,]+[0-9]+)*)\s*((?:CA|AU)\$|[$€£¥₹]|(?:USD|EUR|GBP|INR|CAD|AUD)\b)"""),
        // "debited by/for/with 50000.00" or "spent 45.50"
        Pattern.compile("""(?i)(?:debited|spent|paid|charged|amount of|sum of|txn of|withdrawn|refund of|reversed|refund)\s*(?:of|by|for|with)?\s*((?:CA|AU)\$|[$€£¥₹]|Rs\.?|INR|USD|EUR|GBP)?\s*([0-9]+(?:[.,]+[0-9]+)*)""")
    )

    // Regex for card / account / UPI references
    private val ACCOUNT_PATTERNS = listOf(
        Pattern.compile("""(?i)(?:card|a/c|account|acct)(?:\s*(?:no\.?|ending\s+in|ending|xx|\*+|••|-))+\s*([0-9xX*•]{3,4})\b"""),
        Pattern.compile("""(?i)(?:ending\s+in\s+)([0-9A-Za-z]{4})"""),
        Pattern.compile("""(?i)(?:xx|[*]{2,}|••)([0-9A-Za-z]{4})"""),
        Pattern.compile("""(?i)(?:upi\s*(?:ref|reference)?(?:\s*no\.?)?[\s:]+)([0-9]{4,16})""")
    )

    // Regex for merchant / recipient
    private val MERCHANT_PATTERNS = listOf(
        // 1. Info / BIL*REFUND*FLIPKART or INFO: BIL-REV-SWIGGY
        Pattern.compile("""(?i)(?:info[:\s]+(?:bil|ips|inf|info|txn)?[*_\s-]*(?:refund|rev|reversal|ret)[*_\s-]+)([A-Za-z0-9&.\-_/ ]{2,30}?)(?:\s*(?:on\b|ref\b|avl\b|bal\b)|[.!,;]|$)"""),
        // 2. Specific refund/reversal phrases: towards refund from / reversal of txn at / refund for order at
        Pattern.compile("""(?i)(?:towards\s+refund\s+from|refund\s+from|refunded\s+(?:from|by|at|towards)\s+|reversal\s+of\s+(?:(?:upi\s+)?txn\s+(?:at|to)\s+)?|returned\s+from|refund\s+for\s+(?:(?:order|txn)\s+(?:at|on|from)\s+)?|refunded\s+for\s+(?:(?:order|txn)\s+(?:at|on|from)\s+)?|(?:refund|refunded|reversal|credited\s+back)\s+(?:from|for|at|by)\s+|refund\s+(?:of|for)\s+(?:upi\s+)?txn\s+to\s+|(?:refund|refunded|credited|reversal).{0,50}?\bfrom\s+)([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:to\b|on\b|via\b|using\b|upi\s+ref\b|ref\s+no\b|ref\b|avl\b|bal\b|dated\b)|[.!,;]|$)"""),
        // 3. Card reversal at / done on Card at merchant
        Pattern.compile("""(?i)(?:reversal\s+of\s+.{0,40}?\bat\s+|done\s+on\s+(?:card|a/c).{0,30}?\bat\s+)([A-Za-z0-9&.\-_/ ]{2,30}?)(?:\s*(?:on\b|dated\b)|[.!,;]|$)"""),
        // 4. Refund of Rs X from <Merchant> or Rs X refunded to ... from/by/at/for <Merchant>
        Pattern.compile("""(?i)(?:refund\s+(?:of\s+)?(?:rs\.?|inr|[$€£])?\s*[0-9,.]+\s+from\s+|(?:amount\s+of\s+)?(?:rs\.?|inr|[$€£])?\s*[0-9,.]+\s+(?:has\s+been\s+)?refunded\s+(?:to\s+.{0,35}?\s+)?(?:from|by|at|for)\s+)([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s*(?:is\s+credited|credited|on\b|via\b|using\b|ref\b|avl\b)|[.!,;]|$)"""),
        // 5. Transfer to / paid to / towards / in favor of
        Pattern.compile("""(?i)(?:towards\s+transfer\s+to|transfer(?:red)?\s+to|sent\s+to|paid\s+to|via\s+upi\s+to|by\s+upi\s+to|upi\s+to|to\s+vpa|in\s+favor\s+of)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|using|upi\s+ref|ref\s+no|ref|avl|bal|dated)\b|[.!,;]|$)"""),
        // 6. Sent / paid / transferred ... to
        Pattern.compile("""(?i)(?:sent|paid|transferred)\s+.{0,45}?\bto\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|using|upi\s+ref|ref\s+no|ref|avl|bal|dated)\b|[.!,;]|$)"""),
        // 7. Zelle / UPI / Venmo to
        Pattern.compile("""(?i)(?:with|via)\s+(?:zelle|upi|venmo)\s+to\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|using|ref)\b|[.!,;]|$)"""),
        // 8. UPI P2M / P2A
        Pattern.compile("""(?i)(?:upi/(?:p2m|p2a)/[0-9]+/)([A-Za-z0-9&.\-_/ ]{2,30})"""),
        // 9. Spent at / purchase at / charged at / swiped at / approved at / refunded at
        Pattern.compile("""(?i)(?:spent\s+at|purchase\s+at|charged\s+at|swiped\s+at|approved\s+at|refunded\s+at|\bat)\s+([A-Za-z0-9&.\-_/ ]{2,30}?)(?:\s+(?:on|via|for|using|ref|avl|bal|dated)\b|[.!,;]|$)"""),
        // 10. Debited ... to
        Pattern.compile("""(?i)(?:debited\s+.{0,40}\s+to)\s+([A-Za-z0-9&.\-_/@ ]{2,30}?)(?:\s+(?:on|via|using|ref)\b|[.!,;]|$)"""),
        // 11. General info prefix
        Pattern.compile("""(?i)(?:info[:\s]+)([A-Za-z0-9&.\-_/ ]{2,30}?)(?:\s+(?:on|ref|avl)\b|[.!,;]|$)""")
    )

    // Pre-compiled hot-path patterns
    private val RECEIVED_CREDIT_PATTERN = Pattern.compile("(?i)\\b(received (?:rs\\.?|usd|\\$)?\\s*\\d+)\\b")
    private val selfTransfer = Regex(
        """(?i)\b(?:self transfer|between your accounts|to (?:your )?(?:self|own|linked|my) (?:savings |current )?(?:a/c|acc|account)|to self(?=$|[.,;:]|\s+(?:via|on|ref|upi)\b))\b"""
    )
    internal fun isSelfTransfer(text: String) = selfTransfer.containsMatchIn(text)

    private val cardRepayment = Regex(
        """(?i)\b(?:towards? (?:\w+ ){0,4}(?:credit card|card (?:bill|dues))|credit card bill|card (?:dues|repayment|settlement)|bill payment for card|autopay for card|payment received.{0,100}\bcard)\b"""
    )
    private val merchantPurchase = Regex("""(?i)\b(?:at\s+(?!\d{1,2}[:.]\d{2}\b)|spent on|purchase of|swiped|pos txn)""")
    internal fun isCardRepayment(text: String): Boolean {
        if (isCredPayment(text)) return true
        val repayment = cardRepayment.find(text) ?: return false
        // A bill reminder after a purchase does not describe the transaction.
        val purchase = merchantPurchase.find(text) ?: return true
        return repayment.range.first < purchase.range.first
    }

    private val TRANSFER_REGEX_1 = Regex("""(?i)\b(?:sent|transferred|transfer)\b.{1,35}\bto\b""")
    private val TRANSFER_REGEX_2 = Regex("""(?i)\b(?:upi/p2a/|p2p)\b""")

    private val PREFIX_ARTICLE_REGEX = Regex("(?i)^(the|a|an)\\s+")
    private val TRANSFER_PREFIX_REGEX = Regex("(?i)^transfer(?:red)?\\s+to\\s+")
    private val PREFIX_ORDER_REGEX = Regex("""(?i)^(?:your\s+)?(?:order|txn|transaction|purchase)(?:\s+(?:at|on|from|to|for|#\w+))+\s+""")
    private val PREFIX_BIL_REFUND_REGEX = Regex("""(?i)^(?:bil|ips|inf|info|txn)[*_\s-]*(?:refund|rev|reversal|ret)[*_\s-]+""")
    private val SUFFIX_ENTITY_REGEX = Regex("(?i)\\s+(ltd|inc|corp|co|llc|pvt|services|vpa)$")
    private val SPECIAL_CHARS_REGEX = Regex("[*#_/]")

    // Hot-path pre-compiled regex constants for pending refund timing and candidate merchant sanitization
    private val PENDING_TIMING_REGEX = Regex("""(?i)\b(?:in|within|takes?)\s+\d+(?:-\d+|\s+to\s+\d+)?\s*(?:days|hrs|hours)\b""")
    private val REFUND_CONTEXT_PREFIX_REGEX = Regex("""(?i)^(?:cancelled\s+)?(?:order|ride|purchase|txn|transaction|booking)\s+(?:at|on|with|from|to)\s+""")
    private val REFUND_LEADING_PREP_REGEX = Regex("""(?i)^(?:at|on|from|to|with)\s+""")
    private val REFUND_TRAILING_ORDER_REGEX = Regex("""(?i)\s+(?:for|towards)\s+(?:(?:your|the|cancelled)?\s*(?:order|ride|purchase|txn|transaction|booking).*)$""")
    private val REFUND_TRAILING_REF_REGEX = Regex("""[-/]\d{4,}$""")

    // Pre-compiled regex patterns for date and time extraction
    private val monthNames = buildMap {
        java.text.DateFormatSymbols(Locale.US).months.take(12).forEachIndexed { month, name ->
            put(name.lowercase(Locale.US), month)
            put(name.take(3).lowercase(Locale.US), month)
        }
        put("sept", java.util.Calendar.SEPTEMBER)
    }
    private val namedMonth = monthNames.keys.joinToString("|")
    private val DATE_DAY_MONTH_NAME_REGEX = Regex(
        """(?i)\b(?:on|dated|dt\.?|date)?\s*(\d{1,2})[-/\s]($namedMonth)(?:[-/\s](\d{2,4})(?!:|\.\d{2}|\s*hrs?\b))?\b"""
    )
    private val DATE_MONTH_NAME_DAY_REGEX = Regex(
        """(?i)\b(?:on|dated|dt\.?|date)?\s*($namedMonth)[-/\s](\d{1,2})(?:[,\s]+(\d{2,4})(?!:|\.\d{2}|\s*hrs?\b))?\b"""
    )
    private val DATE_NUMERIC_DMY_REGEX = Regex(
        """(?i)\b(?:on|dated|dt\.?|date)?\s*([0-3]?\d)[-/.](0?[1-9]|1[0-2])[-/.](20\d{2}|\d{2})\b"""
    )
    private val DATE_NUMERIC_YMD_REGEX = Regex(
        """(?i)\b(?:on|dated|dt\.?|date)?\s*(20\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])\b"""
    )
    private val REVIEW_NUMERIC_DMY_REGEX = Regex(
        """(?<![\d./-])(\d{1,2})([-/.])(\d{1,2})\2(20\d{2}|\d{2})(?!\d|[-/.]\d)"""
    )
    private val REVIEW_NUMERIC_YMD_REGEX = Regex(
        """(?<![\d./-])(20\d{2})([-/.])(\d{1,2})\2(\d{1,2})(?!\d|[-/.]\d)"""
    )
    private val TIME_COLON_REGEX = Regex(
        """(?i)\b(?:at|time)?\s*([01]?\d|2[0-3]):([0-5]\d)(?::([0-5]\d))?\s*([ap]\. ?m\.?|[ap]m)?(?!\w)"""
    )
    private val TIME_DOT_AMPM_REGEX = Regex(
        """(?i)\b(?:at|time)?\s*([01]?\d|2[0-3])\.([0-5]\d)\s*([ap]\. ?m\.?|[ap]m)(?!\w)"""
    )
    private val TIME_MILITARY_REGEX = Regex(
        """(?i)\b(?:at|time)?\s*([01]\d|2[0-3])([0-5]\d)\s*hrs?\b"""
    )

    // Dedicated refund-merchant extraction patterns (ordered most-specific → least-specific)
    private val REFUND_MERCHANT_PATTERNS = listOf(
        // 1. BIL*REFUND*FLIPKART, BIL*FLIPKART*REFUND, INFO: BIL-REV-SWIGGY, NEFT-REFUND-MAKEMYTRIP
        Pattern.compile("""(?i)(?:bil|ips|inf|info|txn|neft|imps|upi|rtgs)[*_\s-]*(?:refund|rev|reversal|ret)[*_\s-]+([A-Za-z0-9&.\-_/ ]{2,30}?)(?:\s+(?:on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)(?:bil|ips|inf|info|txn|neft|imps|upi|rtgs)[*_\s-]+([A-Za-z0-9&.\-_/ ]{2,30}?)[*_\s-]+(?:refund|rev|reversal|ret)(?:\s+(?:on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),

        // 2. "towards refund / reversal / credit back / purchase / order"
        Pattern.compile("""(?i)towards\s+(?:(?:refund|reversal|credit\s+back)\s+)?(?:of\s+(?:(?:upi\s+)?txn|transaction|order|purchase|ride|booking)\s+)?(?:from|by|at|on|to|with)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)towards\s+(?:(?:refund|reversal|credit\s+back)\s+)?(?:for\s+)?(?:(?:your\s+)?(?:cancelled\s+)?(?:order|ride|purchase|txn|transaction|booking)\s+(?:at|on|from|to|with)\s+)([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)towards\s+(?:your\s+)?(?:order|purchase|txn|transaction|ride|booking)\s+(?:at|on|from|to|with)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),

        // 3. "refund for <order/ride/purchase> at/on/with/from <Merchant>" or "refund of <Amount> for <order> at <Merchant>"
        Pattern.compile("""(?i)\brefund\s+(?:of\s+(?:rs\.?|inr|usd|[$€£])?\s*[0-9,.]+\s+)?(?:for\s+.{1,35}?\b(?:at|on|from|to|with)\s+|(?:from|at|with)\s+)([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:is|has|on|via|dated|ref|credited|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)\brefund\s+for\s+(?:(?:your\s+)?(?:cancelled\s+)?(?:order|ride|purchase|txn|transaction|booking)\s+(?:at|on|from|to|with)\s+)?([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:of\s+(?:rs\.?|inr|usd|[$€£])|is|has|on|via|dated|ref|credited|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)\brefund\s+(?:from|at)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)\s+(?:of\s+(?:rs\.?|inr|usd|[$€£])?\s*[0-9,.]+\s+)?(?:\s+(?:is|has|on|via|dated|ref|credited|avl|bal)\b|[.!,;]|$)"""),

        // 4. "refund initiated by <Merchant>" / "reversed by <Merchant>"
        Pattern.compile("""(?i)(?:refund|reversal)\s+(?:initiated\s+by|done\s+(?:at|by))\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:has|is|on|via|dated|ref)\b|[.!,;]|$)"""),

        // 5. "credited back / refunded / reversed to card/ac from/at <Merchant>"
        Pattern.compile("""(?i)(?:credited\s+(?:back\s+)?|refunded\s+|reversed\s+)(?:to\s+(?:your\s+)?(?:a/c|account|acct|card|wallet|vpa|upi|source)[^.]*?\s+)?(?:from|at|with)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:for|on|via|dated|ref|is\s+credited|avl|bal)\b|[.!,;]|$)"""),
        Pattern.compile("""(?i)(?:rs\.?|inr|usd|[$€£])?\s*[0-9,.]+\s+(?:has\s+been\s+)?(?:refunded|reversed|credited\s+back)\s+(?:to\s+(?:your\s+)?(?:a/c|account|card|wallet|source)[^.]*?\s+)?(?:from|at|with)\s+([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:for|on|via|dated|ref|avl|bal)\b|[.!,;]|$)"""),

        // 6. "reversal of (upi) txn at/to/from/on <Merchant>"
        Pattern.compile("""(?i)(?:reversal\s+(?:of\s+(?:(?:upi\s+)?txn\s+)?(?:at|to|from|on|with)\s+)|reversed\s+(?:by|from|at)\s+)([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|dated|via|ref)\b|[.!,;]|$)"""),

        // 7. "Your <Merchant> refund"
        Pattern.compile("""(?i)\byour\s+([A-Za-z][A-Za-z0-9&.\- ]{1,25}?)\s+(?:refund|cashback|reversal)\b"""),

        // 8. "cashback from/at <Merchant>"
        Pattern.compile("""(?i)\bcashback\s+(?:of\s+(?:rs\.?|inr|usd|[$€£])?\s*[0-9,.]+\s+)?(?:from|at|by\s+(?!(?:rs\.?|inr|usd|[$€£]|\d)))\s*([A-Za-z0-9&.\-_/@ ]{2,35}?)(?:\s+(?:on|via|has|is|credited)\b|[.!,;]|$)""")
    )

    // A bank's conditional refund advice is not a second transaction.
    private val refundAdvice = Regex("""(?i)(?:[.!?;]\s+|\n+)if\b[^.!?;\n]*\b(?:refund\w*|revers\w*|credited back|(?:will|would|shall) be credited)\b[^.!?;\n]*[.!?]?(?:\s+(?:call|contact|dial|sms|visit|for help)\b.*)?\s*$""")

    private val fraudAdvice = Regex("""(?i)(?:[.!?;]\s*|\n+|,\s*)if\s+not\s+authori[sz]ed(?:\s+by you)?[,:\s]+(?:please\s+)?(?:call|contact|dial|sms|report|visit)\b[^.!?;\n]*[.!?]?\s*$""")

    private fun paymentText(body: String): String {
        val footer = refundAdvice.find(body) ?: fraudAdvice.find(body) ?: return body
        val principal = body.take(footer.range.first)
        return if (outgoing.containsMatchIn(principal) && extractEventAmount(principal) != null) principal else body
    }

    fun isRefundIntimationOrPending(body: String): Boolean {
        val text = paymentText(body)
        val lower = text.lowercase(Locale.US)

        // Never treat non-refund debit/bill/NEFT alerts with standard bank timing footers as refund intimations
        if (REFUND_KEYWORDS.none { lower.contains(it) }) {
            return false
        }
        if (unsettledCredit.containsMatchIn(lower)) return true
        if (!settledCredit.containsMatchIn(lower) && incompleteCreditStatus.containsMatchIn(lower)) return true

        // If the SMS explicitly confirms that money was "refunded" (past tense), it is an actual refund, NOT a pending intimation!
        if (lower.contains("refunded") &&
            !lower.contains("will be refunded") &&
            !lower.contains("being refunded") &&
            !lower.contains("will reflect") &&
            !lower.contains("will be credited") &&
            !lower.contains("in process")
        ) {
            return false
        }

        // 1. Explicit future-credit promises or pending timing phrasing
        val hasPendingTiming = lower.contains("will be credited") ||
                lower.contains("will reflect") ||
                lower.contains("will be processed") ||
                lower.contains("will be refunded") ||
                lower.contains("would be credited") ||
                lower.contains("shall be credited") ||
                lower.contains("business days") ||
                lower.contains("working days") ||
                PENDING_TIMING_REGEX.containsMatchIn(text)

        // 2. Processing or initiated phrasing
        val hasProcessingOrInitiated = lower.contains("refund processing") ||
                lower.contains("processing refund") ||
                lower.contains("is being processed") ||
                lower.contains("processing your refund") ||
                lower.contains("refund is in process") ||
                lower.contains("refund initiated") ||
                lower.contains("has initiated") ||
                lower.contains("initiated your refund") ||
                lower.contains("initiated a refund") ||
                lower.contains("we have initiated") ||
                lower.contains("refund request") ||
                lower.contains("request for refund")

        // 3. Status updates or reference-only messages that do not confirm actual bank settlement
        val hasConfirmedCredit = hasConfirmedAccountCredit(lower)

        val hasProcessedWithoutCredit = (lower.contains("has been processed") ||
                lower.contains("processed successfully") ||
                lower.contains("refund successful")) && !hasConfirmedCredit

        val hasRefundRefOnly = (lower.contains("refund reference") ||
                lower.contains("refund ref no") ||
                lower.contains("refund ref number") ||
                lower.contains("refund ref.") ||
                lower.contains("refund arn") ||
                lower.contains("refund tracking") ||
                lower.contains("refund id")) && !hasConfirmedCredit

        return hasPendingTiming || hasProcessingOrInitiated || hasProcessedWithoutCredit || hasRefundRefOnly
    }

    private val incompleteCreditStatus = Regex("""\b(?:declined|cancelled|canceled|failed|pending|initiated|rejected|requested|unsuccessful)\b""")
    private val unsettledCredit = Regex("""\b(?:(?:not (?:yet )?(?:be(?:en)? )?|yet to be |(?:will|would|shall|to) be |being |pending )(?:credited|refunded|reversed)|(?:refund|reversal) (?:is )?(?:pending|failed)|pending (?:refund|reversal))\b""")

    private fun hasConfirmedAccountCredit(lower: String): Boolean {
        if (unsettledCredit.containsMatchIn(lower)) return false
        if (lower.contains("refunded") && !lower.contains("will be refunded") && !lower.contains("being refunded")) {
            return true
        }

        val hasCreditVerb = lower.contains("credited") ||
                lower.contains("refunded") ||
                lower.contains("reversed") ||
                lower.contains("reversal") ||
                lower.contains("credited back")

        val hasAccountContext = lower.contains("a/c") ||
                lower.contains("account") ||
                lower.contains("card") ||
                lower.contains("acct") ||
                lower.contains("ending in") ||
                lower.contains("ending with") ||
                lower.contains("ending") ||
                lower.contains("avl bal") ||
                lower.contains("balance") ||
                lower.contains("vpa") ||
                lower.contains("upi") ||
                lower.contains("wallet") ||
                lower.contains("bank")

        return hasCreditVerb && (hasAccountContext || lower.contains("credited to"))
    }

    // Validate whole SMS tokens before stripping separators. Both 123,456 and 1,23,456 are valid.
    private val moneyToken = Regex("""(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+|[0-9]{1,2}(?:,[0-9]{2})+,[0-9]{3})(?:\.[0-9]{1,2})?""")

    internal fun parseMoneyToken(token: String): Double? =
        token.takeIf { moneyToken.matches(it) }?.replace(",", "")?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private val precedingDigits = Regex("""(?<![\d:/-])\d+[.,]?[\p{Zs}\s]+[.,]?$""")
    private val followingDigits = Regex("""^[.,]?[\p{Zs}\s]+[.,]?\d+(?![\d:/A-Za-z-])""")

    private fun startsWithDateOrTime(text: String): Boolean {
        return DATE_DAY_MONTH_NAME_REGEX.matchesAt(text, 0) ||
            DATE_NUMERIC_DMY_REGEX.matchesAt(text, 0) || DATE_NUMERIC_YMD_REGEX.matchesAt(text, 0) ||
            TIME_MILITARY_REGEX.matchesAt(text, 0) || TIME_DOT_AMPM_REGEX.matchesAt(text, 0)
    }

    private val splitPrefix = Regex("""\d['’ʼ]$""")
    private val splitSuffix = Regex("""^['’ʼ]\d""")

    internal fun reviewAmountError(body: String): String? {
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.matcher(body)
            while (match.find()) {
                if (isBalance(body, match.start())) continue
                val token = match.group(1)?.takeIf { it.firstOrNull()?.isDigit() == true } ?: match.group(2)
                val splitNumber = if (match.group(1) == token) {
                    val before = body.substring(0, match.start())
                    val prefix = before.trimEnd()
                    splitPrefix.containsMatchIn(before) || (precedingDigits.containsMatchIn(before) &&
                        listOf(DATE_DAY_MONTH_NAME_REGEX, DATE_NUMERIC_DMY_REGEX, DATE_NUMERIC_YMD_REGEX,
                            TIME_MILITARY_REGEX, TIME_DOT_AMPM_REGEX).none { pattern ->
                            pattern.findAll(prefix).any { it.range.last == prefix.lastIndex }
                        })
                } else {
                    val after = body.substring(match.end())
                    splitSuffix.containsMatchIn(after) || followingDigits.containsMatchIn(after) && !startsWithDateOrTime(after.trimStart())
                }
                if (splitNumber || parseMoneyToken(token) == null) {
                    // A dotted date before INR can also look like a currency-suffixed number.
                    if (match.group(1) == token &&
                        (DATE_NUMERIC_DMY_REGEX.matches(token) || DATE_NUMERIC_YMD_REGEX.matches(token))) continue
                    return "Check the amount. Use 12.34 for decimals or 1,234 for thousands."
                }
            }
        }
        return null
    }

    fun parse(smsBody: String, sender: String = ""): ParsedSms? {
        val original = smsBody.trim()
        if (original.isEmpty() || rejectPayment(original) || reviewAmountError(original) != null) return null
        val cleanBody = paymentText(original)
        val lower = cleanBody.lowercase(Locale.US)
        if (isPromoOrLoanSpam(lower) || depositNotice.containsMatchIn(lower)) return null

        // 1. Check for Credit Reversal & Refund (only confirmed settled refunds)
        val isRefund = REFUND_KEYWORDS.any { lower.contains(it) } &&
                hasConfirmedAccountCredit(lower)

        if (isRefund) {
            val (amount, currency) = extractAmountAndCurrency(cleanBody) ?: return null
            if (amount <= 0.0) return null
            val accountInfo = extractAccountInfo(cleanBody)
            // Use dedicated refund-merchant extractor first, fall back to general extractor
            val merchant = extractRefundMerchant(cleanBody)
            val parsedTime = extractDateTime(cleanBody)
            return ParsedSms(
                amount = amount,
                currency = currency,
                type = ExpenseType.MERCHANT,
                title = merchant,
                accountInfo = accountInfo,
                category = "Refund",
                isExpense = false,
                rawText = original,
                isRefund = true,
                parsedTimestamp = parsedTime
            )
        }

        // Determine if message is an expenditure
        val isTransfer = TRANSFER_KEYWORDS.any { lower.contains(it) } ||
                TRANSFER_REGEX_1.containsMatchIn(cleanBody) ||
                TRANSFER_REGEX_2.containsMatchIn(cleanBody)
        val isDebit = DEBIT_KEYWORDS.any { lower.contains(it) }
        val isSpend = SPEND_KEYWORDS.any { lower.contains(it) }
        val isCardBillReceipt = lower.contains("payment received") && lower.contains("card")

        // If it's a general credit alert without debit/transfer/spend or refund keywords, ignore
        if (cleanBody.contains("credited", ignoreCase = true) &&
            !cleanBody.contains("debited", ignoreCase = true) &&
            !isTransfer && !isDebit && !isSpend &&
            !lower.contains("credited to beneficiary") &&
            !isRefund
        ) {
            return null
        }
        if (RECEIVED_CREDIT_PATTERN.matcher(cleanBody).find() && !isRefund && !isCardBillReceipt) {
            return null
        }

        if (!isTransfer && !isDebit && !isSpend && !isCardBillReceipt) {
            // Check if sender looks like a bank/fintech AND message mentions amount
            val looksLikeBank = isBankSender(sender)
            val hasAmount = AMOUNT_PATTERNS.any { it.matcher(cleanBody).find() }
            if (!looksLikeBank || !hasAmount) {
                return null
            }
        }

        val isCreditCardBill = isCardRepayment(cleanBody)
        val isSelfTransfer = isSelfTransfer(cleanBody)

        // Extract Amount and Currency
        val (amount, currency) = extractAmountAndCurrency(cleanBody) ?: return null

        if (amount <= 0.0) return null

        // Extract Account Info
        val accountInfo = extractAccountInfo(cleanBody)

        // Extract Merchant / Recipient (Never use bank name or SMS sender)
        val merchant = when {
            isCreditCardBill -> "Credit Card Bill"
            isSelfTransfer -> "Self Transfer"
            else -> extractMerchant(cleanBody, isTransfer)
        }

        val lowerMerchant = merchant.lowercase(Locale.US)
        val isStoreOrMerchant = listOf(
            "store", "shop", "mart", "swiggy", "zomato", "amazon", "flipkart",
            "uber", "ola", "cafe", "coffee", "restaurant", "hotel", "supermarket",
            "general", "bills", "bescom", "electricity", "retail", "foods", "whole foods"
        ).any { lowerMerchant.contains(it) } || cleanBody.contains(" at ", ignoreCase = true)

        val isEffectiveTransfer = isTransfer || merchant.contains("@") ||
                lower.contains("sent to") || lower.contains("sent rs") || lower.contains("sent inr") ||
                lower.contains("sent ₹") || lower.contains("transferred to") || lower.contains("transfer to") ||
                lower.contains("paid to") || lower.contains("upi/p2p")

        // Categorize & Resolve Expense Type
        val detectedCategory = when {
            isCreditCardBill -> "Credit Card Bill"
            isSelfTransfer -> "Self"
            else -> categorize(cleanBody, merchant, if (isEffectiveTransfer) ExpenseType.P2P else ExpenseType.MERCHANT)
        }

        val finalExpenseType = when {
            isCreditCardBill -> ExpenseType.CREDIT_CARD
            isSelfTransfer -> ExpenseType.SELF
            detectedCategory == "Transfers" -> ExpenseType.P2P
            detectedCategory != "General Spend" -> ExpenseType.MERCHANT
            isStoreOrMerchant -> ExpenseType.MERCHANT
            isEffectiveTransfer -> ExpenseType.P2P
            else -> ExpenseType.MERCHANT
        }

        val parsedTime = extractDateTime(cleanBody)
        return ParsedSms(
            amount = amount,
            currency = currency,
            type = finalExpenseType,
            title = if (finalExpenseType == ExpenseType.P2P) transferPayee(merchant, cleanBody) else merchant,
            accountInfo = accountInfo,
            category = detectedCategory,
            isExpense = true,
            rawText = original,
            parsedTimestamp = parsedTime
        )
    }

    private val feeSuffix = Regex("""(?i)^\s*(?:charged\s+)?(?:as\s+)?(?:a\s+)?(?:fee|fees|surcharge|commission|tax|gst)\b""")
    private val feePrefix = Regex("""(?i)\b(?:fees?|charges?|surcharge|commission|tax|gst)\s*(?:of|:|-)?\s*$""")
    private val paymentRequest = Regex("""(?i)\b(?:please\s+(?:pay|send|transfer)|(?:can|could|will|would)\s+you\s+(?:pay|send|transfer)|request(?:s|ed)?\s+(?:you|money|payment)|collect request|payment request|pay me)\b""")
    private val unsuccessful = Regex("""(?i)\b(?:declined|failed|rejected|denied|unsuccessful|""" +
        """(?:unable to|cannot|could not|couldn't|can't|failed to) (?:be )?(?:process(?:ed)?|complete|authori[sz]e|approve|execute|make)(?:d)?|""" +
        """not (?:yet )?(?:be(?:en)? )?(?:debited|charged|deducted|withdrawn|spent|swiped|paid|transferred|sent|successful|processed|completed|authori[sz]ed|approved|executed)|no (?:amount|money|funds?) (?:was |has been )?debited|(?:will|would|shall|to) be (?:debited|charged|deducted|withdrawn|spent|swiped|paid|transferred|sent)|scheduled for debit)\b""")
    private val dueNotice = Regex("""(?i)\b(?:overdue|due|pending|awaiting (?:approval|confirmation)|cancelled|canceled|mandate\b.*\b(?:created|registered|approved|set up))\b""")
    private val outgoing = Regex("""(?i)\b(?:debited|paid|spent|withdrawn|charged|deducted|swiped|used at|transferred to|sent to)\b""")
    private val incoming = Regex("""(?i)\b(?:credited(?! to (?!your\b|a/c\b|account\b|acct\b))|received (?:inr|rs\.?|usd|eur|gbp|[₹$€£]|\d))""")
    private val credPayment = Regex("""(?i)\b(?:paid|payment) to cred\b""")
    internal fun isCredPayment(text: String) = credPayment.containsMatchIn(text)

    internal fun rejectPayment(body: String): Boolean {
        if (isSensitiveSms(body) || isRefundIntimationOrPending(body)) return true
        val text = paymentText(body)
        if (unsettledCredit.containsMatchIn(text.lowercase(Locale.US))) return true
        val confirmedCredit = REFUND_KEYWORDS.any { text.contains(it, ignoreCase = true) } &&
            hasConfirmedAccountCredit(text.lowercase(Locale.US))
        if (confirmedCredit) return false
        if (unsuccessful.containsMatchIn(text)) return true
        val debit = outgoing.find(text)
        if (debit == null && dueNotice.containsMatchIn(text) && !text.contains("payment received", true)) return true
        val request = paymentRequest.find(text)
        if (request != null && (debit == null || request.range.first < debit.range.first)) return true
        return debit == null && incoming.containsMatchIn(text) &&
            !(text.contains("payment received", true) && text.contains("card", true))
    }

    private val completedPayment = Regex("""(?i)\b(?:debited|spent|paid|withdrawn|deducted|charged|swiped|used at|transferred|sent to|received|credited|refunded|reversed|successful|completed|upi-debit|upi/p2[am]|atm wdl)\b""")
    private val bankFormat = Regex("""(?i)\b(?:a/c|acct|vpa|utr|txn|pos|avl bal|(?:account|card)\s*(?:no\.?|ending|[:#*•]|xx|\d))""")

    private val balancePrefix = Regex("""\b(?:avl|bal(?:ance)?|limit)\b""", RegexOption.IGNORE_CASE)
    private fun isBalance(text: String, start: Int) =
        balancePrefix.containsMatchIn(text.substring((start - 12).coerceAtLeast(0), start))

    private val transactionBefore = Regex("""(?i)\b(?:debited|spent|paid|charged|withdrawn|refund(?:ed)?|reversed|credited)\s*(?:of|by|for|with|:)?\s*$""")
    private val transactionAfter = Regex("""(?i)^\s*(?:was\s+|has been\s+)?(?:debited|spent|paid|charged|withdrawn|refunded|reversed|credited)\b""")

    private val eventBoundary = Regex("""(?i)(?:(?<!rs)[.!?;]\s+|\n+)""")
    private val settledCredit = Regex("""(?i)\b(?:credited|refunded|reversed)\b""")

    internal fun extractAmountAndCurrency(body: String): Pair<Double, String>? {
        val text = paymentText(body)
        if (settledCredit.containsMatchIn(text) && outgoing.containsMatchIn(text) &&
            REFUND_KEYWORDS.any { text.contains(it, ignoreCase = true) }) {
            val events = eventBoundary.split(text)
            val credits = events.filter { settledCredit.containsMatchIn(it) }
            val credit = credits.singleOrNull() ?: return null
            if (!outgoing.containsMatchIn(credit)) extractEventAmount(credit)?.let { return it }
            // Full reversals may refer back to a single debit without repeating its amount.
            if (!credit.contains("reversed", ignoreCase = true) || credit.contains("partial", true)) return null
            val ends = mutableSetOf<Int>()
            for (pattern in AMOUNT_PATTERNS) {
                val match = pattern.matcher(text)
                while (match.find()) {
                    if (!isBalance(text, match.start())) ends.add(match.end())
                }
            }
            return if (ends.size == 1) extractEventAmount(text) else null
        }
        return extractEventAmount(text)
    }

    private fun extractEventAmount(text: String): Pair<Double, String>? {
        var fee: Pair<Double, String>? = null
        var fallback: Pair<Double, String>? = null
        for (pattern in AMOUNT_PATTERNS) {
            val matcher = pattern.matcher(text)
            while (matcher.find()) {
                val start = matcher.start()
                val before = text.substring((start - 32).coerceAtLeast(0), start)
                if (isBalance(text, start)) continue
                val first = matcher.group(1).orEmpty()
                val suffix = first.firstOrNull()?.isDigit() == true
                val amount = parseMoneyToken(if (suffix) first else matcher.group(2)) ?: continue
                if (amount <= 0.0) continue
                val value = amount to normalizeCurrency(if (suffix) matcher.group(2) else first)
                val after = text.substring(matcher.end(), minOf(text.length, matcher.end() + 32))
                if (feePrefix.containsMatchIn(before) || feeSuffix.containsMatchIn(after)) {
                    if (fee == null) fee = value
                    continue
                }
                // Check both currency positions before accepting an unrelated amount.
                if (transactionBefore.containsMatchIn(before) ||
                    transactionAfter.containsMatchIn(after)
                ) return value
                if (fallback == null) fallback = value
            }
        }
        return fallback ?: fee
    }

    private fun normalizeCurrency(raw: String): String {
        val upper = raw.trim().uppercase(Locale.US)
        return when {
            upper.contains("₹") || upper.contains("RS") || upper == "INR" -> "₹"
            upper == "CA$" || upper == "AU$" -> upper
            upper.contains("$") || upper == "USD" -> "$"
            upper.contains("€") || upper == "EUR" -> "€"
            upper.contains("£") || upper == "GBP" -> "£"
            upper == "CAD" -> "CA$"
            upper == "AUD" -> "AU$"
            upper.isNotEmpty() -> upper
            else -> "₹"
        }
    }

    private fun extractAccountInfo(text: String): String {
        for (pattern in ACCOUNT_PATTERNS) {
            val matcher = pattern.matcher(text)
            if (matcher.find()) {
                val num = matcher.group(1)
                if (!num.isNullOrBlank()) {
                    val matchedText = matcher.group(0)?.lowercase(Locale.US) ?: ""
                    val isCard = matchedText.contains("card") || (!matchedText.contains("a/c") && !matchedText.contains("account") && text.contains("card", ignoreCase = true))
                    val isAccount = matchedText.contains("a/c") || matchedText.contains("account") || matchedText.contains("acct")
                    val isUpi = pattern.pattern().contains("upi", ignoreCase = true) || (!isAccount && !isCard && text.contains("upi", ignoreCase = true))
                    val prefix = when {
                        isCard -> "Card ••"
                        isAccount -> "A/c ••"
                        isUpi -> "UPI ••"
                        else -> "A/c ••"
                    }
                    val rawSuffix = if (num.length > 4) num.takeLast(4) else num
                    val suffix = rawSuffix.uppercase(Locale.US)
                    return "$prefix$suffix"
                }
            }
        }
        return ""
    }

    private val EXPLICIT_PAYEE = Regex(
            """(?i)(?:\b(?:to|at)\s+|\s@\s*|\bmerchant:\s*)([\p{L}][\p{L}\p{M}\p{N}&’'_-]*(?:[ \t]+[\p{L}\p{M}\p{N}&’'_-]+)*?)(?=[ \t]+(?:on|for|via|using|ref|avl|bal|dated)\b|[ \t]*(?:\(|[.,;!\r\n]|$))"""
        )

    private fun extractMerchant(text: String, isTransfer: Boolean): String {
        for (pattern in MERCHANT_PATTERNS) {
            val matcher = pattern.matcher(text)
            while (matcher.find()) {
                val match = matcher.group(1)?.trim() ?: ""
                val clean = cleanMerchantName(match)
                if (isNamedPayee(clean) || ('@' in clean && clean.none(Char::isWhitespace))) {
                    return clean
                }
            }
        }
        EXPLICIT_PAYEE.findAll(text).forEach { match ->
            val candidate = cleanMerchantName(match.groupValues[1])
            if (isNamedPayee(candidate)) return candidate
        }

        // Never fall back to bank name or SMS sender!
        return if (isTransfer) "Transfer Recipient" else "Merchant / Payee"
    }

    fun preferredPayee(cloudName: String, localName: String?): String = when {
        isNamedPayee(cloudName) && !isReportCue(cloudName) -> cloudName
        localName != null && isNamedPayee(localName) -> localName
        else -> cloudName
    }

    internal fun isNamedPayee(name: String): Boolean =
        isSpecificMerchant(name) && '@' !in name && !ACCOUNT_LIKE_MERCHANT_REGEX.matches(name) &&
            !NORMALIZED_ACCOUNT_NAME.matches(name)

    /**
     * Dedicated refund merchant extractor.
     * Runs exhaustive refund-specific patterns first, then falls back to the
     * generic merchant extractor. Only returns "Refund / Reversal" as a true last resort.
     */
    fun isSpecificMerchant(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val clean = name.trim()
        if (clean.length < 2 || clean.length > 35) return false
        if (!clean.any { it.isLetter() }) return false
        val lower = clean.lowercase(Locale.US)
        val genericWords = setOf(
            "refund", "reversal", "refund / reversal", "merchant / payee", "transfer recipient",
            "unknown", "your", "a c", "account", "card", "rs", "inr", "usd", "cashback",
            "order", "txn", "transaction", "purchase", "booking", "source", "upi", "vpa",
            "cancelled ride", "cancelled", "payment", "spend", "general", "bank"
        )
        if (genericWords.contains(lower)) return false
        if (lower.startsWith("rs ") || lower.startsWith("inr ") || lower.startsWith("usd ") || lower.startsWith("rs.")) return false
        if (lower.startsWith("upi (") && lower.endsWith(")")) return false
        if (isBankName(clean)) return false
        return true
    }

    /**
     * Dedicated refund merchant extractor.
     * Runs exhaustive refund-specific patterns first, then falls back to the
     * generic merchant extractor. Only returns "Refund / Reversal" as a true last resort.
     */
    fun extractRefundMerchant(text: String): String {
        // 1. Try all dedicated refund-specific patterns first
        for (pattern in REFUND_MERCHANT_PATTERNS) {
            val matcher = pattern.matcher(text)
            while (matcher.find()) {
                val match = matcher.group(1)?.trim() ?: ""
                val clean = cleanMerchantName(match)
                if (isSpecificMerchant(clean)) {
                    return clean
                }
            }
        }

        // 2. Fall back to generic merchant extractor (covers POS/spend patterns that may
        //    appear in reversal SMS like "reversal at <merchant>")
        val genericResult = extractMerchant(text, false)
        if (isSpecificMerchant(genericResult)) {
            return genericResult
        }

        // 3. True last resort
        return "Refund / Reversal"
    }

    private fun isBankName(name: String): Boolean {
        val lower = name.lowercase(Locale.US).trim()
        val bankKeywords = listOf(
            "hdfc", "icici", "sbi", "axis", "kotak", "pnb", "bob", "boi",
            "canara", "idfc", "indus", "yes bank", "rbl", "chase", "citi",
            "amex", "wells fargo", "bank of america", "bank", "federal bank",
            "central bank", "union bank", "card ending", "account ending"
        )
        return bankKeywords.any { lower == it || lower == "$it bank" || lower.startsWith("$it ") }
    }

    private fun cleanMerchantName(name: String): String {
        var raw = name.trim().trimEnd('.', ',', ';', ':', '-', ' ')
        // If it's a VPA handle like swiggy@icici or 9876543210@paytm
        if (raw.contains("@")) {
            val prefix = raw.substringBefore("@").trim()
            if (prefix.all { it.isDigit() }) {
                return "UPI (${prefix.takeLast(4)})"
            }
            return raw.trimEnd('.', ',')
        }

        var clean = raw.replace(PREFIX_ARTICLE_REGEX, "")
            .replace(TRANSFER_PREFIX_REGEX, "")
            .replace(PREFIX_BIL_REFUND_REGEX, "")
            .replace(PREFIX_ORDER_REGEX, "")
            .replace(SUFFIX_ENTITY_REGEX, "")
            .replace(SPECIAL_CHARS_REGEX, " ")
            .trim()
            .trimEnd('.', ',', ';', ':', '-', ' ')

        // Strip contextual prefixes like "order on ", "order at ", "cancelled ride with ", "ride with "
        clean = clean.replace(REFUND_CONTEXT_PREFIX_REGEX, "")
            .replace(REFUND_LEADING_PREP_REGEX, "")
            .replace(REFUND_TRAILING_ORDER_REGEX, "")
            .trim()

        // Strip trailing reference numbers like "-01234" or "/9876"
        clean = clean.replace(REFUND_TRAILING_REF_REGEX, "").trim()

        // Capitalize words nicely
        val words = clean.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                val cleanWord = word.trimEnd('.', ',')
                if (cleanWord.length <= 3 && cleanWord.all { it.isLetter() }) cleanWord.uppercase(Locale.US)
                else cleanWord.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            }

        return if (words.any { it.isLetter() }) words else "Merchant / Payee"
    }

    fun isBankSender(sender: String): Boolean {
        val s = sender.lowercase(Locale.US)
        return s.contains("bank") || s.contains("chase") || s.contains("citi") ||
                s.contains("amex") || s.contains("wells") || s.contains("hdfc") ||
                s.contains("icici") || s.contains("sbi") || s.contains("pay") ||
                s.contains("card") || s.contains("alert") || s.contains("money") ||
                s.contains("axis") || s.contains("kotak") || s.contains("pnb") ||
                s.contains("boi") || s.contains("canara") || s.contains("idfc") ||
                s.contains("indus") || s.contains("yes") || s.contains("rbl") ||
                s.contains("upi") || s.contains("gpay") || s.contains("phonepe") ||
                s.contains("paytm") || s.contains("cred")
    }

    /**
     * Categorizes spend into standard SAVIO categories via the canonical taxonomy.
     */
    private fun categorize(text: String, merchant: String, type: ExpenseType): String {
        if (type == ExpenseType.CREDIT_CARD) return "Credit Card Bill"
        if (type == ExpenseType.SELF) return "Self"
        val normalized = com.example.ai.OpenRouterCategorizer.normalizeCategory("UNKNOWN", merchant, text)
        return when {
            normalized != "Uncategorized" -> normalized
            type == ExpenseType.P2P -> "Transfers"
            else -> "General Spend"
        }
    }

    /**
     * Quickly checks if an SMS message is a candidate financial transaction message
     * prior to dispatching to AI or full parsing.
     */
    fun isSensitiveSms(body: String): Boolean = OTP_EXCLUSION_REGEX.containsMatchIn(body.lowercase(Locale.US))

    fun isCandidateFinancialSms(smsBody: String, sender: String = ""): Boolean {
        val clean = smsBody.trim()
        if (clean.length < 10) return false

        // Unconditionally exclude OTPs, passcodes, verification/login codes, and promotional loan disbursal spam
        val lower = clean.lowercase(Locale.US)
        if (isPromoOrLoanSpam(lower)) {
            return false
        }

        val hasDebit = DEBIT_KEYWORDS.any { lower.contains(it) }
        val hasTransfer = TRANSFER_KEYWORDS.any { lower.contains(it) }
        val hasSpend = SPEND_KEYWORDS.any { lower.contains(it) }
        val hasRefund = REFUND_KEYWORDS.any { lower.contains(it) }
        val hasUpi = lower.contains("upi") || lower.contains("vpa")
        val looksBank = isBankSender(sender)
        val hasAmount = AMOUNT_PATTERNS.any { it.matcher(clean).find() }

        if (!hasAmount || rejectPayment(clean)) return false
        val bankAlert = looksBank || bankFormat.containsMatchIn(clean)
        return bankAlert && (completedPayment.containsMatchIn(clean) ||
            (looksBank && (hasDebit || hasTransfer || hasSpend || hasRefund || hasUpi)))
    }

    private data class ParsedTime(val hour: Int, val minute: Int, val second: Int)

    private fun parseYear(yearStr: String?, currentYear: Int): Int {
        if (yearStr.isNullOrBlank()) return currentYear
        val y = yearStr.toIntOrNull() ?: return currentYear
        return when {
            y in 0..99 -> 2000 + y
            y in 2000..2099 -> y
            else -> currentYear
        }
    }

    private fun extractTime(text: String): ParsedTime? {
        for (match in TIME_COLON_REGEX.findAll(text)) {
            val rawH = match.groupValues[1].toIntOrNull() ?: continue
            val min = match.groupValues[2].toIntOrNull() ?: continue
            val sec = match.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
            val amPm = match.groupValues.getOrNull(4)?.lowercase(Locale.US)

            val h = when {
                amPm?.startsWith("p") == true -> if (rawH < 12) rawH + 12 else rawH
                amPm?.startsWith("a") == true -> if (rawH == 12) 0 else rawH
                else -> rawH
            }
            if (h in 0..23 && min in 0..59 && sec in 0..59) {
                return ParsedTime(h, min, sec)
            }
        }

        for (match in TIME_DOT_AMPM_REGEX.findAll(text)) {
            val rawH = match.groupValues[1].toIntOrNull() ?: continue
            val min = match.groupValues[2].toIntOrNull() ?: continue
            val amPm = match.groupValues[3].lowercase(Locale.US)
            val h = if (amPm.startsWith("p")) {
                if (rawH < 12) rawH + 12 else rawH
            } else {
                if (rawH == 12) 0 else rawH
            }
            if (h in 0..23 && min in 0..59) {
                return ParsedTime(h, min, 0)
            }
        }

        for (match in TIME_MILITARY_REGEX.findAll(text)) {
            val h = match.groupValues[1].toIntOrNull() ?: continue
            val min = match.groupValues[2].toIntOrNull() ?: continue
            if (h in 0..23 && min in 0..59) {
                return ParsedTime(h, min, 0)
            }
        }

        return null
    }

    /**
     * Extracts date and time from raw bank SMS body.
     * Combines explicit date/time or defaults gracefully.
     * Returns epoch milliseconds or null if no date/time found.
     */
    fun extractDateTime(smsBody: String, referenceTimestamp: Long = System.currentTimeMillis()): Long? =
        resolveDateTime(smsBody, referenceTimestamp)

    private val reviewTime = Regex(
        """(?i)\b(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\s*([ap]\. ?m\.?|[ap]m))?(?!\w)"""
    )

    private val dottedReviewTime = Regex("""(?i)\b(\d{1,2})\.(\d{2})\s*(?:[ap]\. ?m\.?|[ap]m)(?!\w)""")
    private val militaryReviewTime = Regex("""(?i)\b(\d{2})(\d{2})\s*hrs?\b""")

    internal fun reviewTimestampError(body: String): String? = when {
        hasInvalidReviewDate(body) -> "Enter a valid transaction date."
        hasInvalidReviewTime(body) -> "Enter a valid transaction time, such as 14:30."
        else -> null
    }

    internal fun hasInvalidReviewTime(body: String): Boolean = reviewTime.findAll(body).any { match ->
        val (hour, minute, second, period) = match.destructured
        hour.toInt() !in (if (period.isBlank()) 0..23 else 1..12) ||
            minute.toInt() > 59 || (second.toIntOrNull() ?: 0) > 59
    } || dottedReviewTime.findAll(body).any {
        it.groupValues[1].toInt() !in 1..12 || it.groupValues[2].toInt() > 59
    } || militaryReviewTime.findAll(body).any {
        it.groupValues[1].toInt() > 23 || it.groupValues[2].toInt() > 59
    }

    internal fun hasInvalidReviewDate(smsBody: String): Boolean {
        val explicitNumericDate = REVIEW_NUMERIC_YMD_REGEX.find(smsBody) ?: REVIEW_NUMERIC_DMY_REGEX.find(smsBody)
        if (explicitNumericDate != null) {
            val (first, _, month, last) = explicitNumericDate.destructured
            val day = if (first.length == 4) last else first
            if (month.toInt() !in 1..12 || day.toInt() !in 1..31) return true
        }
        var invalid = false
        resolveDateTime(smsBody, System.currentTimeMillis()) { invalid = true }
        return invalid
    }

    private data class SmsDate(val day: Int, val month: Int, val year: String)

    private fun extractDate(body: String, keepInvalid: Boolean): SmsDate? {
        fun find(pattern: Regex, dayGroup: Int, monthGroup: Int, yearGroup: Int): SmsDate? {
            for (match in pattern.findAll(body)) {
                val groups = match.groupValues
                val day = groups[dayGroup].toIntOrNull() ?: continue
                val month = groups[monthGroup].toIntOrNull()?.minus(1)
                    ?: monthNames[groups[monthGroup].lowercase(Locale.US)] ?: continue
                if (keepInvalid || (day in 1..31 && month in 0..11)) {
                    return SmsDate(day, month, groups[yearGroup])
                }
            }
            return null
        }

        // Format precedence matters when a bank message includes more than one date.
        return find(DATE_DAY_MONTH_NAME_REGEX, 1, 2, 3)
            ?: find(DATE_MONTH_NAME_DAY_REGEX, 2, 1, 3)
            ?: find(DATE_NUMERIC_DMY_REGEX, 1, 2, 3)
            ?: find(DATE_NUMERIC_YMD_REGEX, 3, 2, 1)
    }

    private fun resolveDateTime(
        smsBody: String,
        referenceTimestamp: Long,
        onInvalidDate: (() -> Unit)? = null
    ): Long? {
        val cleanBody = smsBody.trim()
        if (cleanBody.isEmpty() || reviewAmountError(cleanBody) != null) return null

        val refCal = java.util.Calendar.getInstance().apply { timeInMillis = referenceTimestamp }
        val currentYear = refCal.get(java.util.Calendar.YEAR)

        val date = extractDate(cleanBody, keepInvalid = onInvalidDate != null)
        val timeMatch = extractTime(cleanBody)

        if (date == null && timeMatch == null) {
            return null
        }

        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = referenceTimestamp
            set(java.util.Calendar.MILLISECOND, 0)
        }

        if (date != null) {
            val (foundDay, foundMonth, year) = date
            if (onInvalidDate != null && (foundDay !in 1..31 || foundMonth !in 0..11)) {
                onInvalidDate()
                return null
            }
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.set(java.util.Calendar.YEAR, parseYear(year, currentYear))
            cal.set(java.util.Calendar.MONTH, foundMonth)
            val maxDay = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            if (onInvalidDate != null && foundDay > maxDay) {
                onInvalidDate()
                return null
            }
            cal.set(java.util.Calendar.DAY_OF_MONTH, foundDay.coerceAtMost(maxDay))

            // Year inference: if year was not explicitly in the SMS and date is > 1 day in the future, it was last year
            if (year.isBlank() && cal.timeInMillis > referenceTimestamp + 86_400_000L) {
                cal.set(java.util.Calendar.YEAR, currentYear - 1)
            }
        }

        if (timeMatch != null) {
            cal.set(java.util.Calendar.HOUR_OF_DAY, timeMatch.hour)
            cal.set(java.util.Calendar.MINUTE, timeMatch.minute)
            cal.set(java.util.Calendar.SECOND, timeMatch.second)
        } else {
            // If date was found but no explicit time, default to noon (12:00:00) to protect against DST/timezone edge shifts
            cal.set(java.util.Calendar.HOUR_OF_DAY, 12)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
        }

        return cal.timeInMillis
    }

    private val MASKED_TRANSFER_DESTINATION = Regex(
        """(?i)\b(?:to|beneficiary)\s*:?\s*(?:(?:bank\s+)?(?:a\s*/\s*c|acct\.?|account|ac)\s*(?:(?:no\.?|number|ending(?:\s+in)?|[-:])\s*)*([x*•]*\d{4,18})|([x*•]{2,}\d{4}))\b"""
    )

    private fun isReportCue(name: String): Boolean =
        name.trim().equals("Report", true) || name.trim().startsWith("Report fraud", true)

    fun transferPayee(name: String, rawBody: String): String {
        if (!isReportCue(name) && isNamedPayee(name)) return name
        val match = MASKED_TRANSFER_DESTINATION.find(rawBody)
        val account = match?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }
        return account?.let { "a/c **${it.takeLast(4)}" }
            ?: if (isReportCue(name)) "Transfer Recipient" else name
    }

    private val TRANSFER_DEST_ACCOUNT_REGEX = Regex(
        """(?i)(?:credited\s+to|trf\s+to|transferred\s+to|sent\s+to|to)\s+((?:a/c|acct|account|ac)\s*(?:no\.?|ending|-)*\s*[X*•0-9A-Za-z]{4,16})"""
    )
    private val TRANSFER_DEST_VPA_REGEX = Regex(
        """(?i)(?:to|vpa)\s+([a-zA-Z0-9._-]+@[a-zA-Z0-9.-]+)"""
    )
    private val ACCOUNT_LIKE_MERCHANT_REGEX = Regex(
        """(?i)^(?:a/c|acct|account|ac)?\s*[X*•]*\d{3,16}$"""
    )
    private val GENERIC_TRANSFER_RECIPIENTS = setOf(
        "", "unknown", "transfer recipient", "merchant / payee", "upi", "bank transfer", "transfer"
    )
    private val NORMALIZED_ACCOUNT_NAME = Regex("""(?i)^(?:(?:a\s*c|acct|account)\s+)?x+\s*\d{3,16}$""")

    /**
     * Extracts a stable destination account phrase (with directional "to " cue) or UPI VPA token
     * from a transfer SMS so it can be saved as a deterministic future rule without matching debits FROM the same account.
     */
    fun extractTransferDestinationToken(rawBody: String, merchantOrRecipient: String = ""): String? {
        if (rawBody.isNotBlank()) {
            TRANSFER_DEST_VPA_REGEX.find(rawBody)?.groupValues?.getOrNull(1)?.trim()?.let {
                if (it.isNotBlank()) return it.trimEnd('.', ',', ';')
            }
            TRANSFER_DEST_ACCOUNT_REGEX.find(rawBody)?.groupValues?.getOrNull(1)?.trim()?.let {
                if (it.isNotBlank() && it.any { c -> c.isDigit() }) return "to $it"
            }
        }
        val cleanMerchant = merchantOrRecipient.trim()
        if (cleanMerchant.contains("@") || ACCOUNT_LIKE_MERCHANT_REGEX.matches(cleanMerchant)) {
            return cleanMerchant
        }
        return null
    }

    /**
     * Returns true when a transaction is a P2P/bank transfer whose recipient is unknown
     * or only an unlabeled account number/VPA.
     */
    fun isUnknownAccountTransfer(expense: com.example.data.ExpenseEntity): Boolean {
        if (expense.isRefundOrReversal || expense.isSelfTransfer || expense.isCreditCardBill) {
            return false
        }
        val isTransfer = expense.type == com.example.data.ExpenseType.P2P ||
            expense.category.equals("Transfers", ignoreCase = true)
        if (!isTransfer) return false

        val norm = expense.merchantOrRecipient.trim().lowercase(Locale.US)
        if (norm in GENERIC_TRANSFER_RECIPIENTS || isReportCue(norm)) return true
        if ('@' in norm || ACCOUNT_LIKE_MERCHANT_REGEX.matches(norm) || NORMALIZED_ACCOUNT_NAME.matches(norm)) return true
        return false
    }
}
