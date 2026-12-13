package com.example.service

import com.example.engine.SpendLedger
import com.example.engine.SpendLedger.ConversionCoverage
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.SpendTrackerApplication
import com.example.data.ExpenseEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import java.util.Locale

import com.example.ui.PacingStatus
import com.example.engine.RecurringDetectionEngine

class LiveExpenditureNotificationService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onBind(intent: Intent?): IBinder? = null

    // Compatibility entry point for intents from an older installed release. No idle service remains.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopNotification(this)
            stopSelf(startId)
        } else {
            serviceScope.launch {
                try {
                    com.example.runAppTask("Live bar refresh") { refreshNotification(applicationContext) }
                } finally {
                    stopSelfResult(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    private class NotificationRenderer(private val context: Context) {
    suspend fun refreshExpenditure() {
            try {
                val app = context.applicationContext as? SpendTrackerApplication ?: return
                val dao = app.database.expenseDao()
                val prefs = app.preferences

                val now = System.currentTimeMillis()
                val currentMonthKey = ExpenseEntity.formatMonthKey(now)
                val future = dao.futureLinkedRefunds(now)
                val currentMonthExpenses = com.example.data.withDueRefunds(dao.getExpensesForMonthSync(currentMonthKey), now, future).filter { it.timestamp <= now }

                val currency = prefs.currency
                val budget = prefs.monthlyBudget
                val normalizedBlacklist = com.example.engine.SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants())
                val coverage = SpendLedger.conversionCoverage(currentMonthExpenses, currency) {
                    SpendLedger.isBlacklisted(it, normalizedBlacklist)
                }
                // The radar tracks only manually marked bills, across all history.
                val manualRecurring = com.example.data.withDueRefunds(dao.getRecurringExpensesSync(), now, future)
                val ignoredMerchants = prefs.getIgnoredRecurringMerchants()
                val recurring = RecurringDetectionEngine.currentBills(
                    manualRecurring, currentMonthKey, ignoredMerchants, currency, normalizedBlacklist, now
                )
                val paceUnavailable = recurring.reservePending || coverage == ConversionCoverage.UNAVAILABLE
                // Proactively alert user if any recurring bill is due in the next 48 hours
                SpendAlertManager.checkAndNotifyUpcomingBills(
                    context, recurring.bills, currency,
                    pacingAvailable = budget > 0 && !paceUnavailable
                )

                if (!prefs.isPersistentNotificationEnabled) {
                    cancelNotification(context)
                    return
                }

                val midnight = nextLocalMidnight(now)
                val next = minOf(dao.nextTransactionTime(now) ?: midnight, midnight)
                val request = androidx.work.OneTimeWorkRequestBuilder<DueTransactionWorker>()
                    .setInitialDelay((next - System.currentTimeMillis()).coerceAtLeast(0), java.util.concurrent.TimeUnit.MILLISECONDS)
                    .build()
                androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                    DUE_WORK_NAME, androidx.work.ExistingWorkPolicy.REPLACE, request)
                    .logCompletion("Schedule next Live bar update")
                val provisionalPrefix = if (coverage == ConversionCoverage.PARTIAL) "Provisional · " else ""
                val converted = currentMonthExpenses.filter { it.hasDisplayAmount(currency) }
                val pendingCount = SpendLedger.visiblePendingCount(currentMonthExpenses, currency, normalizedBlacklist)
                val totalSpend = com.example.engine.SpendLedger.summarizeNetSpend(converted, normalizedBlacklist)

                val totalFormatted = when (coverage) {
                    ConversionCoverage.COMPLETE -> formatCurrency(totalSpend, currency)
                    ConversionCoverage.PARTIAL -> "Converted spend ${formatCurrency(totalSpend, currency)}"
                    ConversionCoverage.UNAVAILABLE -> "Spend unavailable"
                }
                val shortMonth = java.text.SimpleDateFormat("MMM", Locale.getDefault()).format(java.util.Date(now))
                val title = if (pendingCount == 0) "$totalFormatted · $shortMonth" else context.resources.getQuantityString(R.plurals.hud_pending, pendingCount, totalFormatted, pendingCount)

                val cal = java.util.Calendar.getInstance()
                val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                val currentDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
                val daysRemaining = (daysInMonth - currentDay + 1).coerceAtLeast(1)

                val safeDaily = com.example.engine.LedgerAnalyticsCalculator.safeDailyAllowance(
                    budget, totalSpend, recurring.bills, daysRemaining
                ).daily

                val progress = com.example.util.Formatters.percentUsed(totalSpend, budget)
                val usage = com.example.util.Formatters.usageLabel(totalSpend, budget)

                val pacingStatus = com.example.engine.SpendLedger.classifyBudgetPacing(
                    totalSpend = totalSpend,
                    monthlyBudget = budget,
                    safeDailySpend = safeDaily,
                    currentDay = currentDay,
                    daysInMonth = daysInMonth
                )

                val burnRateStatus = pacingStatus.label

                val safeDailyFormatted = formatCurrency(safeDaily, currency)
                val budgetFormatted = if (budget > 0) formatCurrency(budget, currency) else null
                val contentText = when {
                    budgetFormatted == null -> "No monthly budget"
                    paceUnavailable -> "Pace unavailable until conversion"
                    else -> "$provisionalPrefix$usage of $budgetFormatted budget · Safe daily spend $safeDailyFormatted"
                }

                val notification = buildNotification(
                    monthKey = currentMonthKey,
                    monthTitle = title,
                    contentText = contentText,
                    budgetLine = when {
                        budgetFormatted == null -> "Monthly budget: Not set"
                        coverage == ConversionCoverage.UNAVAILABLE -> "Monthly budget: $budgetFormatted"
                        else -> "${provisionalPrefix}Budget used: $usage of $budgetFormatted"
                    },
                    paceLine = when {
                        budgetFormatted == null -> "Budget pace: Unavailable"
                        paceUnavailable -> "Pace unavailable until conversion"
                        else -> "${provisionalPrefix}Budget pace: $burnRateStatus"
                    },
                    dailyLine = when {
                        budgetFormatted == null -> "Set a monthly budget in Settings"
                        paceUnavailable -> null
                        else -> "${provisionalPrefix}Safe daily spend: $safeDailyFormatted / day"
                    },
                    pacingStatus = pacingStatus.takeUnless { paceUnavailable },
                    progress = progress.takeIf { budgetFormatted != null && coverage == ConversionCoverage.COMPLETE }
                )

                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                synchronized(notificationLock) {
                    if (prefs.isPersistentNotificationEnabled) notificationManager.notify(NOTIFICATION_ID, notification)
                    else notificationManager.cancel(NOTIFICATION_ID)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            }
    }

    private fun buildNotification(
        monthKey: String,
        monthTitle: String,
        contentText: String,
        budgetLine: String,
        paceLine: String,
        dailyLine: String?,
        pacingStatus: PacingStatus?,
        progress: Int?
    ): Notification {
        val openAppIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_LEDGER_MONTH, monthKey)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
        }
        val pendingOpenIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addExpenseIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            action = ACTION_ADD_SPEND
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_LEDGER_MONTH, monthKey)
            putExtra(MainActivity.EXTRA_SHOW_MANUAL_ADD, true)
        }
        val pendingAddExpenseIntent = PendingIntent.getActivity(
            context,
            2,
            addExpenseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = when (pacingStatus) {
            PacingStatus.ON_TRACK, null -> SpendAlertManager.COLOR_FOREST
            PacingStatus.CAUTION -> SpendAlertManager.COLOR_AMBER
            PacingStatus.OVER_PACED -> SpendAlertManager.COLOR_ROSE
        }

        val builder = SpendAlertManager.applyPrivateVisibility(
            context,
            NotificationCompat.Builder(context, CHANNEL_ID),
            CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(accentColor)
            .setSubText("Live bar")
            .setContentTitle(monthTitle)
            .setContentText(contentText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(monthTitle)
                    .addLine(budgetLine)
                    .addLine(paceLine)
                    .also { inbox -> dailyLine?.let { inbox.addLine(it) } }
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pendingOpenIntent)
            .addAction(0, "Add spend", pendingAddExpenseIntent)
            .addAction(0, "Open Ledger", pendingOpenIntent)

        if (progress != null) {
            builder.setProgress(100, progress.coerceIn(0, 100), false)
        }

        return builder.build()
    }

    private fun formatCurrency(amount: Double, currency: String): String =
        com.example.util.Formatters.formatCurrency(amount, currency)

    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private val notificationLock = Any()
        private const val DUE_WORK_NAME = "savio_live_transaction_due"
        const val REFRESH_WORK_NAME = "savio_live_notification_refresh"

        internal suspend fun refreshNotification(context: Context) {
            NotificationRenderer(context.applicationContext).refreshExpenditure()
        }

        private fun cancelNotification(context: Context) = synchronized(notificationLock) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
        }



        const val CHANNEL_ID = "live_expenditure_channel_v5"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.example.action.STOP_TRACKER"
        const val ACTION_ADD_SPEND = "com.example.savior.ACTION_ADD_SPEND"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val notificationManager =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                // Delete older channels to flush icon and notification cache
                try {
                    notificationManager.deleteNotificationChannel("live_expenditure_channel")
                    notificationManager.deleteNotificationChannel("live_expenditure_channel_v2")
                    notificationManager.deleteNotificationChannel("live_expenditure_channel_v3")
                    notificationManager.deleteNotificationChannel("live_expenditure_channel_v4")
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                val name = "Live bar · Monthly spending"
                val descriptionText = "Persistent status bar tracker for debits, transfers, and spends"
                val importance = NotificationManager.IMPORTANCE_LOW
                val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                    description = descriptionText
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
                notificationManager.createNotificationChannel(channel)
            }
        }

        fun updateLiveExpenditure(context: Context) {
            enqueueRefresh(context).logCompletion("Enqueue Live bar refresh")
        }

        internal fun enqueueRefresh(context: Context): androidx.work.Operation {
            val request = androidx.work.OneTimeWorkRequestBuilder<NotificationRefreshWorker>().build()
            return androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                REFRESH_WORK_NAME, androidx.work.ExistingWorkPolicy.REPLACE, request
            )
        }

        fun stopNotification(context: Context) {
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork(REFRESH_WORK_NAME)
                .logCompletion("Cancel Live bar refresh")
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork(DUE_WORK_NAME)
                .logCompletion("Cancel next Live bar update")
            cancelNotification(context)
            context.stopService(Intent(context, LiveExpenditureNotificationService::class.java))
        }
    }
}

internal fun nextLocalMidnight(now: Long): Long = java.util.Calendar.getInstance().run {
    timeInMillis = now
    add(java.util.Calendar.DAY_OF_MONTH, 1)
    set(java.util.Calendar.HOUR_OF_DAY, 0)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
    timeInMillis
}
