package com.example.util

/**
 * Pure input validation and sanitization helpers for financial amounts and user text.
 * Preserves UTF-8 scripts, emoji surrogate pairs, and Zero-Width Non-Joiner (U+200C).
 */
object InputValidation {
    const val MAX_FINANCIAL_AMOUNT = 1_000_000_000.0 // ₹100 Cr safety ceiling

    /**
     * Parses a non-negative finite amount from user input, stripping grouping commas,
     * whitespace, and leading/trailing currency symbols. Returns null if invalid,
     * negative, NaN/Infinite, or above [maxAmount].
     */
    fun parseSafeAmount(
        raw: String,
        maxAmount: Double = MAX_FINANCIAL_AMOUNT
    ): Double? {
        val cleaned = raw
            .trim()
            .replace(",", "")
            .replace(" ", "")
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (!value.isFinite() || value < 0.0 || value > maxAmount) return null
        return value
    }

    /**
     * Trims whitespace, collapses newlines/control characters, and caps length to
     * [maxLength] UTF-16 code units without splitting a trailing UTF-16 surrogate pair
     * (so emoji and CJK extension characters never corrupt).
     */
    fun sanitizeUserText(raw: String, maxLength: Int): String {
        if (maxLength <= 0) return ""
        val normalized = buildString(raw.length) {
            for (ch in raw) {
                when {
                    ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                    ch.isISOControl() -> Unit
                    else -> append(ch)
                }
            }
        }.trim()
        if (normalized.length <= maxLength) return normalized
        val cut = if (Character.isHighSurrogate(normalized[maxLength - 1])) {
            maxLength - 1
        } else {
            maxLength
        }
        return normalized.substring(0, cut).trimEnd()
    }

    private const val MAX_REGEX_PATTERN_LENGTH = 64
    private val NESTED_QUANTIFIER_REGEX = Regex("""\([^)]*[+*][^)]*\)\s*[+*{]""")
    private val BACKREFERENCE_REGEX = Regex("""\\[1-9]""")

    /**
     * Rejects oversized, invalid, backreference-bearing, or nested-quantifier regex patterns
     * to prevent ReDoS from user-entered or backup-imported rules.
     */
    fun isSafeRegexPattern(pattern: String): Boolean {
        val trimmed = pattern.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_REGEX_PATTERN_LENGTH) return false
        if (NESTED_QUANTIFIER_REGEX.containsMatchIn(trimmed)) return false
        if (BACKREFERENCE_REGEX.containsMatchIn(trimmed)) return false
        return try {
            Regex(trimmed, RegexOption.IGNORE_CASE)
            true
        } catch (_: Exception) {
            false
        }
    }
}
