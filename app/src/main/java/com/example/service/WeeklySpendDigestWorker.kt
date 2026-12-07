package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.SpendTrackerApplication
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Scheduled Sunday Evening Spend Digest (Zero-Overhead Local Worker).
 * Runs periodically every Sunday at 8:00 PM to deliver a proactive local summary
 * of the user's trailing 7-day spending, top category outflow, and month pacing.
 */
class WeeklySpendDigestWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "WeeklySpendDigestWorker running Sunday spend digest...")
        try {
            val app = applicationContext as? SpendTrackerApplication ?: return Result.success()

            // 1. Check if user enabled weekly digest
            if (!app.preferences.isWeeklyDigestEnabled) {
                Log.d(TAG, "Weekly spend digest disabled in user preferences, skipping.")
                return Result.success()
            }

            // 2. Check if notifications are enabled
            if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
                Log.d(TAG, "Notifications disabled at system level, skipping.")
                return Result.success()
            }

            // 3. Query trailing 7-day transactions
            val now = System.currentTimeMillis()
            val sevenDaysAgo = now - TimeUnit.DAYS.toMillis(7)
            val recentExpenses = app.repository.getExpensesSince(sevenDaysAgo)

            val blacklisted = com.example.engine.SpendLedger.normalizeBlacklist(app.preferences.getBlacklistedMerchants())
            val currency = app.preferences.currency
            val pendingCount = recentExpenses.count { !it.hasDisplayAmount(currency) }
            val validExpenses = recentExpenses.filter {
                it.hasDisplayAmount(currency) && !it.isExcluded &&
                !it.isSelfTransfer &&
                !it.isCreditCardBill &&
                !com.example.engine.SpendLedger.isBlacklisted(it.merchantOrRecipient, blacklisted)
            }
            val totalWeeklySpend = com.example.engine.SpendLedger.summarizeNetSpend(validExpenses)

            // Group by category using SpendLedger so refunds are attributed consistently
            val topCategoryEntry = com.example.engine.SpendLedger
                .categoryBreakdown(validExpenses, emptySet())
                .filterValues { it.first > 0.0 }
                .maxByOrNull { it.value.first }

            val topCategoryName = topCategoryEntry?.key ?: "General"
            val topCategoryAmount = topCategoryEntry?.value?.first ?: 0.0
            val spendTxnCount = validExpenses.count { !it.isRefundOrReversal }

            val cal = Calendar.getInstance()
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val currentDay = cal.get(Calendar.DAY_OF_MONTH)
            val daysRemaining = (daysInMonth - currentDay + 1).coerceAtLeast(1)
            val monthFormat = com.example.util.Formatters.formatDate(cal.timeInMillis, "MMMM")

            // Formulate Ledger Ticker notification text
            val formattedTotal = com.example.util.Formatters.formatCurrency(totalWeeklySpend, currency, decimals = 0)
            val formattedTop = com.example.util.Formatters.formatCurrency(topCategoryAmount, currency, decimals = 0)

            val title = if (pendingCount == 0) "$formattedTotal · 7 Days" else "$formattedTotal · $pendingCount pending"
            val shortText = if (totalWeeklySpend > 0) {
                "$spendTxnCount txns · Top: $topCategoryName ($formattedTop)"
            } else if (pendingCount > 0) {
                "$pendingCount transaction(s) pending conversion"
            } else {
                "No spend logged · ${daysRemaining}d left in $monthFormat"
            }

            val inboxStyle = NotificationCompat.InboxStyle()
                .setBigContentTitle(title)
            if (totalWeeklySpend > 0) {
                inboxStyle
                    .addLine("7-day net spend: $formattedTotal ($spendTxnCount txns)")
                    .addLine("Top category: $topCategoryName · $formattedTop")
                    .addLine("Month remaining: $daysRemaining days in $monthFormat")
            } else {
                inboxStyle
                    .addLine("7-day net spend: ${currency}0")
                    .addLine("Month remaining: $daysRemaining days in $monthFormat")
            }

            // Tap intent deep-links directly into Analytics Tab (tab index 1)
            val tapIntent = Intent(applicationContext, com.example.InternalNotificationRouterActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("extra_open_tab", 1)
            }
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                6001,
                tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = SpendAlertManager.applyPrivateVisibility(
                applicationContext,
                NotificationCompat.Builder(applicationContext, SpendAlertManager.CHANNEL_ALERTS),
                SpendAlertManager.CHANNEL_ALERTS
            )
                .setSmallIcon(R.drawable.ic_stat_rupee)
                .setColor(SpendAlertManager.COLOR_FOREST)
                .setSubText("Digest")
                .setContentTitle(title)
                .setContentText(shortText)
                .setStyle(inboxStyle)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Analytics", pendingIntent)
                .build()

            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIF_ID_WEEKLY_DIGEST, notif)
            Log.d(TAG, "Weekly spend digest notification dispatched successfully.")

            return Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "WeeklySpendDigestWorker failed: ${e.message}", e)
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "WeeklySpendDigestWorker"
        const val WORK_NAME = "savior_weekly_spend_digest_worker"
        const val NOTIF_ID_WEEKLY_DIGEST = 8001

        fun calculateInitialDelayToSundayEvening(): Long {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) {
                    add(Calendar.WEEK_OF_YEAR, 1)
                }
            }
            return (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
        }

        fun schedule(context: Context) {
            try {
                val initialDelay = calculateInitialDelayToSundayEvening()
                val workRequest = PeriodicWorkRequestBuilder<WeeklySpendDigestWorker>(
                    7, TimeUnit.DAYS,
                    2, TimeUnit.HOURS
                )
                .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
                .build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    workRequest
                )
                Log.d(TAG, "WeeklySpendDigestWorker scheduled (initial delay: ${initialDelay / 1000 / 60} mins).")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule WeeklySpendDigestWorker: ${e.message}", e)
            }
        }

        fun cancel(context: Context) {
            try {
                WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
                Log.d(TAG, "WeeklySpendDigestWorker cancelled.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to cancel WeeklySpendDigestWorker: ${e.message}", e)
            }
        }
    }
}
