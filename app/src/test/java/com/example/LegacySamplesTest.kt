package com.example

import com.example.data.ExpenseEntity
import com.example.sms.SampleSmsData
import org.junit.Assert.assertEquals
import org.junit.Test

class LegacySamplesTest {
    @Test fun cleanupOnlyOffersRowsWithKnownDemoSignatures() {
        val demo = ExpenseEntity(
            id = 1, amount = 12000.0, merchantOrRecipient = "House Rent",
            sender = "BANK-ALERT", rawBody = "Auto-tracked SMS record for House Rent (₹12000.0)."
        )
        val realSms = demo.copy(id = 2, smsId = 42)
        val similarManualEntry = demo.copy(id = 3, sender = "Manual")
        assertEquals(listOf(demo), SampleSmsData.findLegacySamples(listOf(demo, realSms, similarManualEntry)))
    }
}
