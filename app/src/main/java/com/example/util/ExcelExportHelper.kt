package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.ExpenseEntity
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow

object ExcelExportHelper {

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())
    private val inProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _isExporting = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isExporting: kotlinx.coroutines.flow.StateFlow<Boolean> = _isExporting.asStateFlow()

    fun exportExpensesToExcel(context: Context, expenses: List<ExpenseEntity>) {
        if (!inProgress.compareAndSet(false, true)) return
        _isExporting.value = true
        val appContext = context.applicationContext
        scope.launch {
            try {
                val file = createExportFile(appContext, expenses)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    shareExport(appContext, file, expenses.size)
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    Toast.makeText(appContext, "Error exporting: " + e.localizedMessage, Toast.LENGTH_LONG).show()
                }
            } finally {
                inProgress.set(false)
                _isExporting.value = false
            }
        }
    }

    internal fun createExportFile(context: Context, expenses: List<ExpenseEntity>): File {
        var partial: File? = null
        try {
            val exportDir = File(context.cacheDir, "exports")
            if (!exportDir.exists()) {
                exportDir.mkdirs()
            } else {
                // Prune stale unencrypted export files older than 5 minutes
                val cutoff = System.currentTimeMillis() - 300_000L
                exportDir.listFiles()?.forEach { old ->
                    if (old.isFile && old.lastModified() < cutoff) old.delete()
                }
            }

            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val fileName = "Savior_Expenses_${dateFormat.format(Date())}_${java.util.UUID.randomUUID().toString().take(8)}.xls"
            val file = File(exportDir, fileName)
            partial = file

            val blacklist = com.example.engine.SpendLedger.normalizeBlacklist(
                com.example.data.ExpensePreferences(context).getBlacklistedMerchants()
            )
            val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val sdfTime = SimpleDateFormat("HH:mm:ss", Locale.US)

            // Stream XML directly to disk — O(1) constant heap usage regardless of transaction count
            FileOutputStream(file).use { fos ->
                OutputStreamWriter(fos, Charsets.UTF_8).buffered().use { w ->
                    w.write("""<?xml version="1.0" encoding="UTF-8"?>"""); w.newLine()
                    w.write("""<?mso-application progid="Excel.Sheet"?>"""); w.newLine()
                    w.write("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet""""); w.newLine()
                    w.write(""" xmlns:o="urn:schemas-microsoft-com:office:office""""); w.newLine()
                    w.write(""" xmlns:x="urn:schemas-microsoft-com:office:excel""""); w.newLine()
                    w.write(""" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet""""); w.newLine()
                    w.write(""" xmlns:html="http://www.w3.org/TR/REC-html40">"""); w.newLine()
                    w.write(""" <Styles>"""); w.newLine()
                    w.write("""  <Style ss:ID="Header">"""); w.newLine()
                    w.write("""   <Font ss:Bold="1" ss:Color="#FFFFFF"/>"""); w.newLine()
                    w.write("""   <Interior ss:Color="#0D3B2E" ss:Pattern="Solid"/>"""); w.newLine()
                    w.write("""   <Alignment ss:Horizontal="Center" ss:Vertical="Center"/>"""); w.newLine()
                    w.write("""  </Style>"""); w.newLine()
                    w.write("""  <Style ss:ID="Amount">"""); w.newLine()
                    w.write("""   <Alignment ss:Horizontal="Right"/>"""); w.newLine()
                    w.write("""   <NumberFormat ss:Format="#,##0.00"/>"""); w.newLine()
                    w.write("""  </Style>"""); w.newLine()
                    w.write("""  <Style ss:ID="Text">"""); w.newLine()
                    w.write("""   <Alignment ss:Horizontal="Left" ss:Vertical="Center"/>"""); w.newLine()
                    w.write("""  </Style>"""); w.newLine()
                    w.write(""" </Styles>"""); w.newLine()
                    w.write(""" <Worksheet ss:Name="Expenses">"""); w.newLine()
                    w.write("""  <Table>"""); w.newLine()

                    // Headers
                    w.write("""   <Row ss:StyleID="Header">"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Date</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Time</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Merchant / Payee</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Type</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Category</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Amount</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Currency</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Account / Source</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Month Key</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Sender</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Raw SMS</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Original Amount</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Original Currency</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Conversion Status</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Refunded Amount</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Reversal</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Excluded from Spend</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Net Spend</Data></Cell>"""); w.newLine()
                    w.write("""   </Row>"""); w.newLine()

                    // Rows — streamed one at a time, never buffered in memory
                    val reusableDate = Date()
                    for (item in expenses) {
                        reusableDate.time = item.timestamp
                        val dateStr = sdfDate.format(reusableDate)
                        val timeStr = sdfTime.format(reusableDate)
                        val cleanMerchant = sanitizeCellText(item.merchantOrRecipient)
                        val cleanCategory = sanitizeCellText(item.category)
                        val cleanAccount = sanitizeCellText(item.accountInfo)
                        val cleanSender = sanitizeCellText(item.sender)
                        val cleanBody = sanitizeCellText(item.rawBody)

                        val cleanType = sanitizeCellText(item.type.displayName)
                        val cleanCurrency = sanitizeCellText(item.currency)
                        val cleanMonthKey = sanitizeCellText(item.monthKey)

                        w.write("""   <Row>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$dateStr</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$timeStr</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanMerchant</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanType</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanCategory</Data></Cell>"""); w.newLine()
                        if (item.isConversionPending) {
                            w.write("<Cell/>")
                        } else {
                            w.write("""    <Cell ss:StyleID="Amount"><Data ss:Type="Number">${String.format(Locale.US, "%.2f", item.amount)}</Data></Cell>""")
                        }
                        w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanCurrency</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanAccount</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanMonthKey</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanSender</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanBody</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Amount"><Data ss:Type="Number">${String.format(Locale.US, "%.2f", item.sourceAmount ?: item.amount)}</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">${sanitizeCellText(item.sourceCurrency ?: item.currency)}</Data></Cell>"""); w.newLine()
                        w.write(if (item.isConversionPending) """<Cell><Data ss:Type="String">Pending</Data></Cell>""" else "<Cell/>")
                        val excluded = item.isExcluded || item.refundPurchaseId != null || item.isSelfTransfer || item.isCreditCardBill ||
                            com.example.engine.SpendLedger.isBlacklisted(item.merchantOrRecipient, blacklist)
                        val netSpend = if (excluded) 0.0 else item.effectiveSpendAmount
                        w.write("""<Cell><Data ss:Type="Number">${item.refundedAmount}</Data></Cell>""")
                        w.write("""<Cell><Data ss:Type="Boolean">${if (item.isRefundOrReversal) 1 else 0}</Data></Cell>""")
                        w.write("""<Cell><Data ss:Type="Boolean">${if (excluded) 1 else 0}</Data></Cell>""")
                        w.write(if (item.isConversionPending) "<Cell/>" else """<Cell><Data ss:Type="Number">$netSpend</Data></Cell>""")
                        w.newLine()
                        w.write("""   </Row>"""); w.newLine()
                    }

                    w.write("""  </Table>"""); w.newLine()
                    w.write(""" </Worksheet>"""); w.newLine()
                    w.write("""</Workbook>"""); w.newLine()
                }
            }

            return file
        } catch (e: Exception) {
            partial?.delete()
            throw e
        }
    }

    private fun shareExport(context: Context, file: File, count: Int) {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.ms-excel"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Savio₹ Expenses Export")
                putExtra(Intent.EXTRA_TEXT, "Exported ${count} transactions from Savio₹.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooser = Intent.createChooser(shareIntent, "Export Expenses to Excel (.XLS)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)

            Toast.makeText(context, "Exported ${count} transactions to ${file.name}", Toast.LENGTH_SHORT).show()
    }

    /** Neutralizes spreadsheet formula injection (=, +, -, @, tab, CR) and escapes XML entities. */
    internal fun sanitizeCellText(input: String): String {
        val startsWithControl = input.isNotEmpty() && (input[0] == '\t' || input[0] == '\r')
        val trimmedLeading = input.trimStart()
        val neutralized = if (startsWithControl || (trimmedLeading.isNotEmpty() && trimmedLeading[0] in charArrayOf('=', '+', '-', '@'))) {
            "'$input"
        } else {
            input
        }
        return escapeXml(neutralized)
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            // Strip illegal XML 1.0 control characters (keep tab, LF, CR, and >= 0x20)
            if (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
