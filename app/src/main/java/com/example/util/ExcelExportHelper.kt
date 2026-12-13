package com.example.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.ExpenseEntity
import com.example.service.logCompletion
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow

class ExportCleanupWorker(context: Context, params: androidx.work.WorkerParameters) :
    androidx.work.Worker(context, params) {
    override fun doWork(): Result =
        if (ExcelExportHelper.pruneExports(applicationContext)) Result.success() else Result.retry()
}

object ExcelExportHelper {
    private const val RETENTION_MS = 300_000L

    internal fun pruneExports(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val directory = File(context.cacheDir, "exports")
        val files = directory.listFiles() ?: return !directory.exists()
        var success = true
        for (file in files) {
            if (file.isFile && file.lastModified() <= now - RETENTION_MS && !file.delete()) success = false
        }
        return success
    }


    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob())
    private val inProgress = java.util.concurrent.atomic.AtomicBoolean(false)
    private val _isExporting = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isExporting: kotlinx.coroutines.flow.StateFlow<Boolean> = _isExporting.asStateFlow()
    private val _failure = kotlinx.coroutines.flow.MutableStateFlow<ExportFailure?>(null)
    val failure = _failure.asStateFlow()

    enum class ExportFailure { WRITE_FILE, OPEN_SHARESHEET }

    fun dismissFailure() {
        _failure.value = null
    }

    fun exportExpensesToExcel(context: Context, expenses: List<ExpenseEntity>) {
        if (!inProgress.compareAndSet(false, true)) return
        _isExporting.value = true
        dismissFailure()
        val appContext = context.applicationContext
        scope.launch {
            try {
                val file = createExportFile(appContext, expenses)
                val cleanup = androidx.work.OneTimeWorkRequestBuilder<ExportCleanupWorker>()
                    .setInitialDelay(RETENTION_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .build()
                androidx.work.WorkManager.getInstance(appContext).enqueue(cleanup)
                    .logCompletion("Schedule export cleanup")
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    try {
                        shareExport(appContext, file, expenses.size)
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        file.delete()
                        _failure.value = ExportFailure.OPEN_SHARESHEET
                    }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                _failure.value = ExportFailure.WRITE_FILE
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
            if (!exportDir.exists()) exportDir.mkdirs() else pruneExports(context)
            val now = System.currentTimeMillis()
            val preferences = com.example.data.ExpensePreferences(context)
            val target = preferences.currency

            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val fileName = "Savior_Transactions_${dateFormat.format(Date())}_${java.util.UUID.randomUUID().toString().take(8)}.xls"
            val file = File(exportDir, fileName)
            partial = file

            val blacklist = com.example.engine.SpendLedger.normalizeBlacklist(
                preferences.getBlacklistedMerchants()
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
                    w.write(""" <Worksheet ss:Name="Transactions">"""); w.newLine()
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
                    w.write("""    <Cell><Data ss:Type="String">SMS or entry summary</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Original Amount</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Original Currency</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Conversion Status</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Refunded Amount</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Refund or reversal</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Excluded from Spend</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Net Spend</Data></Cell>"""); w.newLine()
                    w.write("""    <Cell><Data ss:Type="String">Timing</Data></Cell>"""); w.newLine()
                    w.write("""   </Row>"""); w.newLine()

                    // Rows — streamed one at a time, never buffered in memory
                    val reusableDate = Date()
                    for (item in expenses) {
                        val pending = !item.hasDisplayAmount(target)
                        val future = item.timestamp > now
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
                        if (pending) {
                            w.write("<Cell/>")
                        } else {
                            w.write("""    <Cell ss:StyleID="Amount"><Data ss:Type="Number">${Formatters.currencyValue(item.amount).toPlainString()}</Data></Cell>""")
                        }
                        w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanCurrency</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanAccount</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanMonthKey</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanSender</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">$cleanBody</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Amount"><Data ss:Type="Number">${Formatters.currencyValue(item.sourceAmount ?: item.amount).toPlainString()}</Data></Cell>"""); w.newLine()
                        w.write("""    <Cell ss:StyleID="Text"><Data ss:Type="String">${sanitizeCellText(item.sourceCurrency ?: item.currency)}</Data></Cell>"""); w.newLine()
                        w.write(if (pending) """<Cell><Data ss:Type="String">Pending</Data></Cell>""" else "<Cell/>")
                        val excluded = item.isExcluded || item.refundPurchaseId != null || item.isSelfTransfer || item.isCreditCardBill ||
                            com.example.engine.SpendLedger.isBlacklisted(item.merchantOrRecipient, blacklist)
                        val netSpend = if (excluded) 0.0 else item.effectiveSpendAmount
                        w.write(if (pending) "<Cell/>" else """<Cell ss:StyleID="Amount"><Data ss:Type="Number">${Formatters.currencyValue(item.refundedAmount).toPlainString()}</Data></Cell>""")
                        w.write("""<Cell><Data ss:Type="Boolean">${if (item.isRefundOrReversal) 1 else 0}</Data></Cell>""")
                        w.write("""<Cell><Data ss:Type="Boolean">${if (excluded) 1 else 0}</Data></Cell>""")
                        w.write(if (pending || future) "<Cell/>" else """<Cell ss:StyleID="Amount"><Data ss:Type="Number">${Formatters.currencyValue(netSpend).toPlainString()}</Data></Cell>""")
                        w.write(if (future) """<Cell><Data ss:Type="String">Future dated</Data></Cell>""" else "<Cell/>")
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
                putExtra(Intent.EXTRA_SUBJECT, "Savio₹ transactions export")
                putExtra(Intent.EXTRA_TEXT, context.resources.getQuantityString(com.example.R.plurals.excel_shared, count, count))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooser = Intent.createChooser(shareIntent, "Export transactions to Excel (.XLS)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)

            Toast.makeText(context, context.resources.getQuantityString(com.example.R.plurals.excel_exported, count, count, file.name), Toast.LENGTH_SHORT).show()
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
