package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
