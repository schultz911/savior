package com.example

import com.example.data.AppDatabase
import com.example.receiver.SmsReceiver
import com.example.util.DatabaseBackupHelper
import com.example.util.ExcelExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditHardeningTest {

    // Finding #2: Multi-sender SMS parts must not be mashed into one message
    @Test
    fun `SmsReceiver groups multi-part SMS by sender without mashing different senders`() {
        val parts = listOf(
            SmsReceiver.SmsPart(sender = "HDFCBK", body = "Rs.500 debited ", timestamp = 1000L),
            SmsReceiver.SmsPart(sender = "HDFCBK", body = "at Swiggy", timestamp = 1001L),
            SmsReceiver.SmsPart(sender = "ICICIB", body = "Rs.999 spent at Amazon", timestamp = 1002L)
        )
        val grouped = SmsReceiver.groupSmsParts(parts)
        assertEquals(2, grouped.size)
        val hdfc = grouped.first { it.sender == "HDFCBK" }
        val icici = grouped.first { it.sender == "ICICIB" }
        assertEquals("Rs.500 debited at Swiggy", hdfc.body)
        assertEquals("Rs.999 spent at Amazon", icici.body)
    }

    // Finding #4: Excel formula injection neutralization
    @Test
    fun `ExcelExportHelper neutralizes formula injection prefixes and escapes XML`() {
        assertEquals("&apos;=CMD|&apos; /C calc&apos;!A0", ExcelExportHelper.sanitizeCellText("=CMD|' /C calc'!A0"))
        assertEquals("&apos;+1234", ExcelExportHelper.sanitizeCellText("+1234"))
        assertEquals("&apos;-500", ExcelExportHelper.sanitizeCellText("-500"))
        assertEquals("&apos;@SUM(A1:A2)", ExcelExportHelper.sanitizeCellText("@SUM(A1:A2)"))
        assertEquals("Swiggy &amp; Co", ExcelExportHelper.sanitizeCellText("Swiggy & Co"))
    }

    // Finding #6: SAV2 magic header & higher PBKDF2 iterations
    @Test
    fun `DatabaseBackupHelper uses SAV2 magic header with at least 100k PBKDF2 iterations`() {
        assertEquals("SAV2", String(DatabaseBackupHelper.MAGIC_HEADER_V2, Charsets.US_ASCII))
        assertTrue(DatabaseBackupHelper.ITERATIONS_V2 >= 100_000)
    }

    // Finding #8: Room migrations 1->7 all exist and chain contiguously
    @Test
    fun `AppDatabase defines contiguous migrations from version 1 to 8`() {
        val migrations = listOf(
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8
        )
        assertEquals(7, migrations.size)
        for (i in migrations.indices) {
            assertEquals(i + 1, migrations[i].startVersion)
            assertEquals(i + 2, migrations[i].endVersion)
        }
    }
}
