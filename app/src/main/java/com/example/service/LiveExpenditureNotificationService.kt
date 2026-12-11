package com.example.service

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
                try { refreshNotification(applicationContext) }
                finally { stopSelfResult(startId) }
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

                if (!prefs.isPersistentNotificationEnabled) {
                    cancelNotification(context)
                    return
                }

                val currentMonthKey = ExpenseEntity.formatMonthKey(System.currentTimeMillis())
                val monthName = formatMonthName(currentMonthKey)
                val currentMonthExpenses = dao.getExpensesForMonthSync(currentMonthKey)

                val currency = prefs.currency
                val budget = prefs.monthlyBudget
                val normalizedBlacklist = com.example.engine.SpendLedger.normalizeBlacklist(prefs.getBlacklistedMerchants())
                val converted = currentMonthExpenses.filter { it.hasDisplayAmount(currency) }
                val pendingCount = currentMonthExpenses.size - converted.size
                val totalSpend = com.example.engine.SpendLedger.summarizeNetSpend(converted, normalizedBlacklist)

                val totalFormatted = formatCurrency(totalSpend, currency)
                val shortMonth = monthName.take(3)
                val title = if (pendingCount == 0) "$totalFormatted · $shortMonth" else "$totalFormatted · $pendingCount pending"

                val cal = java.util.Calendar.getInstance()
                val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
                val currentDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
                val daysRemaining = (daysInMonth - currentDay + 1).coerceAtLeast(1)

                // The radar tracks only manually marked bills, across all history.
                val manualRecurring = dao.getRecurringExpensesSync()
                val ignoredMerchants = prefs.getIgnoredRecurringMerchants()
                val recurringCommitments = RecurringDetectionEngine.detectRecurringBills(manualRecurring.filter { it.hasDisplayAmount(currency) }, currentMonthKey, ignoredMerchants)
                val upcomingRecurring = recurringCommitments.filter { !it.isPaidThisMonth }.sumOf { it.expectedAmount }
                val remainingDiscretionary = (budget - totalSpend - upcomingRecurring).coerceAtLeast(0.0)
                val safeDaily = if (budget > 0) remainingDiscretionary / daysRemaining else 0.0

                // Proactively alert user if any recurring bill is due in the next 48 hours
                SpendAlertManager.checkAndNotifyUpcomingBills(context, recurringCommitments, currency)

                val progress = if (budget > 0) {
                    ((totalSpend / budget) * 100).toInt().coerceIn(0, 100)
                } else 0

                val pacingStatus = com.example.engine.SpendLedger.classifyBudgetPacing(
                    totalSpend = totalSpend,
                    monthlyBudget = budget,
                    safeDailySpend = safeDaily,
                    currentDay = currentDay,
                    daysInMonth = daysInMonth
                )

                val burnRateStatus = when (pacingStatus) {
                    PacingStatus.ON_TRACK -> "On track"
                    PacingStatus.CAUTION -> "Pacing fast"
                    PacingStatus.OVER_PACED -> "Over budget"
                }

                val safeDailyFormatted = formatCurrency(safeDaily, currency)
                val budgetFormatted = if (budget > 0) formatCurrency(budget, currency) else null
                val contentText = if (budgetFormatted != null) {
                    "$progress% of $budgetFormatted cap · $safeDailyFormatted/day safe"
                } else {
                    "No monthly budget"
                }

                val notification = buildNotification(
                    monthTitle = title,
                    contentText = contentText,
                    budgetLine = if (budgetFormatted != null) "Budget used: $progress% of $budgetFormatted" else "Budget cap: Not set",
                    paceLine = if (budgetFormatted == null) "Burn pace: Unavailable" else "Burn pace: $burnRateStatus",
                    dailyLine = if (budget > 0) "Safe daily pace: $safeDailyFormatted / day" else "Set a monthly cap in Settings",
                    pacingStatus = pacingStatus,
                    progress = progress,
                    hasBudget = budget > 0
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
        monthTitle: String,
        contentText: String,
        budgetLine: String,
        paceLine: String,
        dailyLine: String,
        pacingStatus: PacingStatus,
        progress: Int,
        hasBudget: Boolean
    ): Notification {
        val openAppIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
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
            putExtra(MainActivity.EXTRA_SHOW_MANUAL_ADD, true)
        }
        val pendingAddExpenseIntent = PendingIntent.getActivity(
            context,
            2,
            addExpenseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val accentColor = when (pacingStatus) {
            PacingStatus.ON_TRACK -> SpendAlertManager.COLOR_FOREST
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
            .setSubText("Live HUD")
            .setContentTitle(monthTitle)
            .setContentText(contentText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(monthTitle)
                    .addLine(budgetLine)
                    .addLine(paceLine)
                    .addLine(dailyLine)
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pendingOpenIntent)
            .addAction(0, "Add Spend", pendingAddExpenseIntent)
            .addAction(0, "Open Ledger", pendingOpenIntent)

        if (hasBudget) {
            builder.setProgress(100, progress, false)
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
        const val REFRESH_WORK_NAME = "savio_live_notification_refresh"

        internal suspend fun refreshNotification(context: Context) {
            NotificationRenderer(context.applicationContext).refreshExpenditure()
        }

        private fun cancelNotification(context: Context) = synchronized(notificationLock) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID)
        }

        private val monthKeyParser = java.text.SimpleDateFormat("yyyy-MM", Locale.US)
        private val monthNameFormatter = java.text.SimpleDateFormat("MMMM", Locale.US)

        fun formatMonthName(monthKey: String): String = synchronized(monthKeyParser) {
            try {
                val date = monthKeyParser.parse(monthKey)
                if (date != null) monthNameFormatter.format(date) else monthKey
            } catch (e: Exception) {
                "Month"
            }
        }

        const val CHANNEL_ID = "live_expenditure_channel_v5"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.action.START_TRACKER"
        const val ACTION_SYNC = "com.example.action.SYNC_EXPENDITURE"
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

                val name = "Live Monthly Expenditure"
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
            val request = androidx.work.OneTimeWorkRequestBuilder<NotificationRefreshWorker>().build()
            androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                REFRESH_WORK_NAME, androidx.work.ExistingWorkPolicy.REPLACE, request
            )
        }

        fun stopNotification(context: Context) {
            androidx.work.WorkManager.getInstance(context).cancelUniqueWork(REFRESH_WORK_NAME)
            cancelNotification(context)
            context.stopService(Intent(context, LiveExpenditureNotificationService::class.java))
        }
    }
}
