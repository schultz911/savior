package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ExpenseEntity
import com.example.util.ExcelExportHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExportReadinessTest {
    @Test fun generatedWorkbookPreservesEscapingRowsAndDistinctFiles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rows = (1..1000).map {
            ExpenseEntity(id = it.toLong(), amount = it + 0.25, merchantOrRecipient = "Café <Store> & \"Co\"",
                rawBody = "A&B <tag>", timestamp = 1725700000000L + it)
        }
        val first = ExcelExportHelper.createExportFile(context, rows)
        val second = ExcelExportHelper.createExportFile(context, rows.take(1))
        try {
            assertNotEquals(first, second)
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(first)
            assertEquals(1001, document.getElementsByTagName("Row").length)
            assertTrue(document.documentElement.textContent.contains("Café <Store> & \"Co\""))
            assertTrue(document.documentElement.textContent.contains("A&B <tag>"))
        } finally { first.delete(); second.delete() }
    }

    @Test fun mixedCurrencyAndFutureRowsDoNotInflateNetSpendAndOldExportsExpire() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val target = com.example.data.ExpensePreferences(context).currency
        val current = ExpenseEntity(amount = 125.0, currency = target)
        val file = ExcelExportHelper.createExportFile(context, listOf(
            current, current.copy(amount = 500.0, currency = "USD", sourceAmount = 500.0, sourceCurrency = "USD"),
            current.copy(timestamp = System.currentTimeMillis() + 86400000L)
        ))
        try {
            val rows = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("Row")
            fun cell(row: Int, index: Int) = (rows.item(row) as org.w3c.dom.Element)
                .getElementsByTagName("Cell").item(index).textContent
            assertEquals("125.00", cell(1, 17))
            assertEquals("Pending", cell(2, 13))
            assertEquals("", cell(2, 17))
            assertEquals("Future dated", cell(3, 18))
            assertEquals("", cell(3, 17))
            ExcelExportHelper.pruneExports(context, file.lastModified() + 299999)
            assertTrue(file.exists())
            ExcelExportHelper.pruneExports(context, file.lastModified() + 300000)
            assertFalse(file.exists())
        } finally { file.delete() }
    }
}
