package com.example.data

import com.example.sms.SmsParser

internal object MerchantRenameRule {
    private const val MERCHANT = "exact-merchant:"
    private const val DESTINATION = "transfer-destination:"

    fun pattern(row: ExpenseEntity): String? {
        if (row.isRefundOrReversal || row.isCreditCardBill || row.isSelfTransfer) return null
        if (row.type == ExpenseType.P2P || row.category.equals("Transfers", true)) {
            SmsParser.extractTransferDestinationToken(row.rawBody)?.let { return DESTINATION + it }
        }
        val original = row.originalMerchant.ifBlank { row.merchantOrRecipient }
        return original.takeIf(SmsParser::isNamedPayee)?.let { MERCHANT + it }
    }

    fun label(pattern: String): String = pattern.removePrefix(MERCHANT).removePrefix(DESTINATION)

    fun describe(pattern: String, isRegex: Boolean = false): String = when {
        pattern.startsWith(MERCHANT) -> "Exact merchant · ${label(pattern)}"
        pattern.startsWith(DESTINATION) -> "Transfer reference · ${label(pattern)}"
        isRegex -> "Regular expression · $pattern"
        else -> "Word or phrase · ${literalPattern(pattern)}"
    }

    fun matches(pattern: String, merchant: String, rawText: String): Boolean? = when {
        pattern.startsWith(MERCHANT) -> label(pattern).equals(merchant.trim(), true) ||
            label(pattern).equals(SmsParser.parse(rawText, "")?.title, true)
        pattern.startsWith(DESTINATION) -> label(pattern).equals(SmsParser.extractTransferDestinationToken(rawText), true)
        else -> null
    }

    fun matches(pattern: String, row: ExpenseEntity): Boolean =
        !row.isRefundOrReversal && !row.isSelfTransfer && !row.isCreditCardBill &&
            matches(pattern, row.originalMerchant.ifBlank { row.merchantOrRecipient }, row.rawBody) == true
}
