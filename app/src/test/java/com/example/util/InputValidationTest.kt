package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class InputValidationTest {

    @Test
    fun parseSafeAmount_acceptsFormattedAndCurrencyAmounts() {
        assertEquals(1250.5, InputValidation.parseSafeAmount("1,250.50")!!, 0.001)
        assertEquals(50000.0, InputValidation.parseSafeAmount(" ₹ 50,000 ")!!, 0.001)
        assertEquals(0.0, InputValidation.parseSafeAmount("0")!!, 0.001)
        assertEquals(1_000_000_000.0, InputValidation.parseSafeAmount("1000000000")!!, 0.001)
    }

    @Test
    fun parseSafeAmount_rejectsNegativeNonFiniteAndOverflow() {
        assertNull(InputValidation.parseSafeAmount(""))
        assertNull(InputValidation.parseSafeAmount("   "))
        assertNull(InputValidation.parseSafeAmount("-100"))
        assertNull(InputValidation.parseSafeAmount("NaN"))
        assertNull(InputValidation.parseSafeAmount("Infinity"))
        assertNull(InputValidation.parseSafeAmount("-Infinity"))
        assertNull(InputValidation.parseSafeAmount("1000000001"))
        assertNull(InputValidation.parseSafeAmount("abc"))
    }

    @Test
    fun parseEnteredAmount_preservesLocalizedDecimalsAndRejectsAmbiguousGrouping() {
        assertEquals(12.34, InputValidation.parseEnteredAmount("12,34", Locale.GERMANY)!!, 0.001)
        assertEquals(1234.50, InputValidation.parseEnteredAmount("1.234,50", Locale.GERMANY)!!, 0.001)
        assertEquals(1234.50, InputValidation.parseEnteredAmount("1,234.50", Locale.US)!!, 0.001)
        assertEquals(12.34, InputValidation.parseEnteredAmount("١٢٫٣٤", Locale.forLanguageTag("ar-EG"))!!, 0.001)
        assertNull(InputValidation.parseEnteredAmount("12,34", Locale.US))
        assertNull(InputValidation.parseEnteredAmount("12.34", Locale.GERMANY))
        assertNull(InputValidation.parseEnteredAmount("−100.25", Locale.US))
        assertNull(InputValidation.parseEnteredAmount(""))
        assertNull(InputValidation.parseEnteredAmount("0.004", Locale.US))
        assertNull(InputValidation.parseEnteredAmount("12,345", Locale.GERMANY))
        assertEquals(12.345, InputValidation.parseEnteredAmount("12.345", Locale.US, exactAmounts = listOf(12.345))!!, 0.0)
        assertEquals("12,34", InputValidation.formatEnteredAmount(12.34, Locale.GERMANY))
        assertEquals("0,00", InputValidation.formatEnteredAmount(0.0, Locale.GERMANY, minimumFractionDigits = 2))
        assertEquals("0.00", InputValidation.formatEnteredAmount(0.0, Locale.US, minimumFractionDigits = 2))
    }

    @Test
    fun sanitizeUserText_preservesUnicodeRtlEmojiAndZwnjWithoutSplittingSurrogates() {
        // ZWNJ (U+200C) in Persian/Indic scripts must not be stripped
        val withZwnj = "می\u200Cخواهم"
        assertEquals(withZwnj, InputValidation.sanitizeUserText(withZwnj, 40))

        // Control chars and newlines collapse cleanly
        assertEquals("Swiggy Order", InputValidation.sanitizeUserText("  Swiggy\nOrder\r\u0000 ", 40))

        // Emoji surrogate pair at truncation boundary must not produce unpaired surrogate
        val emojiStr = "abc\uD83D\uDE00" // length 5: indices 3,4 are high+low surrogate
        val truncated = InputValidation.sanitizeUserText(emojiStr, 4)
        assertEquals("abc", truncated)
    }
}
