package com.example.ai

import com.example.sms.SmsParser

private const val CURRENCY = """(?:Rs\.?|INR|USD|EUR|GBP|CAD|AUD|[₹$€£])"""
private val currencyAtEdge = Regex("(?i)^$CURRENCY|$CURRENCY$")

// Both parsers use zero to reject an invalid amount and allow local fallback.
internal fun parsedAiAmount(raw: Any?): Double = when (raw) {
    is Number -> raw.toDouble().takeIf { it.isFinite() }
    is String -> SmsParser.parseMoneyToken(raw.trim().replace(currencyAtEdge, "").trim())
    else -> null
} ?: 0.0
