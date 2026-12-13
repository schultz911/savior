package com.example.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.SpendTrackerApplication
import com.example.engine.SpendLedger
import com.example.engine.SpendLedger.ConversionCoverage
import java.util.Calendar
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
            if (!SpendAlertManager.canDeliverAlerts(applicationContext)) {
                Log.d(TAG, "Notifications disabled at system level, skipping.")
                return Result.success()
            }

            // 3. Query trailing 7-day transactions
            val now = System.currentTimeMillis()
            val sevenDaysAgo = now - TimeUnit.DAYS.toMillis(7)
            val recentExpenses = com.example.data.withDueRefunds(app.repository.getExpensesSince(sevenDaysAgo), now).filter { it.timestamp <= now }

            val blacklisted = SpendLedger.normalizeBlacklist(app.preferences.getBlacklistedMerchants())
            val currency = app.preferences.currency
            val eligibleExpenses = recentExpenses.filter {
                !it.isExcluded && it.refundPurchaseId == null &&
                    !it.isSelfTransfer && !it.isCreditCardBill &&
                    !SpendLedger.isBlacklisted(it.merchantOrRecipient, blacklisted)
            }
            val validExpenses = eligibleExpenses.filter { it.hasDisplayAmount(currency) }
            val pendingCount = eligibleExpenses.size - validExpenses.size
            val coverage = SpendLedger.conversionCoverage(eligibleExpenses, currency) { false }
            val totalWeeklySpend = SpendLedger.summarizeNetSpend(validExpenses)

            // Group by category using SpendLedger so refunds are attributed consistently
            // Attribute refunds using purchases across each affected month, then total only this week.
            val referenceRows = validExpenses.filter { it.isRefundOrReversal }.map { it.monthKey }.distinct()
                .flatMap { app.database.expenseDao().getExpensesForMonthSync(it) }
                .filter { it.timestamp <= now && it.hasDisplayAmount(currency) }
            val topCategoryEntry = SpendLedger.categoryBreakdown(validExpenses, blacklisted, referenceRows)
                .filterValues { it.first > 0.0 }
                .maxByOrNull { it.value.first }

            val topCategoryName = topCategoryEntry?.key ?: "General"
            val topCategoryAmount = topCategoryEntry?.value?.first ?: 0.0
            val spendTxnCount = validExpenses.size

            val cal = Calendar.getInstance()
            val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val currentDay = cal.get(Calendar.DAY_OF_MONTH)
            val daysRemaining = (daysInMonth - currentDay + 1).coerceAtLeast(1)
            val monthFormat = com.example.util.Formatters.formatDate(cal.timeInMillis, "MMMM")

            // Formulate Ledger Ticker notification text
            val formattedTotal = com.example.util.Formatters.formatCurrency(totalWeeklySpend, currency)
            val excess = SpendLedger.grossSpend(validExpenses, currency).excessRefunds
            val credit = if (excess > 0) "Refunds exceeded spending by " + com.example.util.Formatters.formatCurrency(excess, currency) else null
            val formattedTop = com.example.util.Formatters.formatCurrency(topCategoryAmount, currency)

            val pendingText = applicationContext.resources.getQuantityString(
                R.plurals.pending_conversion_transactions, pendingCount, pendingCount
            )
            val title = when (coverage) {
                ConversionCoverage.COMPLETE -> "$formattedTotal · 7 Days"
                ConversionCoverage.PARTIAL -> "Provisional $formattedTotal"
                ConversionCoverage.UNAVAILABLE -> "Spend unavailable"
            }
            val resources = applicationContext.resources
            val shortText = when {
                pendingCount > 0 -> pendingText
                totalWeeklySpend > 0 -> resources.getQuantityString(
                    R.plurals.digest_top, spendTxnCount, spendTxnCount, topCategoryName, formattedTop
                )
                validExpenses.isNotEmpty() -> {
                    resources.getQuantityString(R.plurals.digest_net, spendTxnCount, spendTxnCount, formattedTotal)
                }
                else -> resources.getQuantityString(R.plurals.digest_empty, daysRemaining, daysRemaining, monthFormat)
            }

            val inboxStyle = NotificationCompat.InboxStyle().setBigContentTitle(title)
            when (coverage) {
                ConversionCoverage.UNAVAILABLE -> inboxStyle.addLine(pendingText)
                ConversionCoverage.PARTIAL -> {
                    inboxStyle.addLine("Provisional 7-day spend: $formattedTotal")
                        .addLine(pendingText)
                    if (topCategoryEntry != null) {
                        inboxStyle.addLine("Provisional top category: $topCategoryName · $formattedTop")
                    }
                }
                ConversionCoverage.COMPLETE -> {
                    inboxStyle.addLine("7-day net spend: $formattedTotal")
                    if (totalWeeklySpend > 0) {
                        inboxStyle.addLine("Top category: $topCategoryName · $formattedTop")
                    }
                }
            }
            credit?.let { inboxStyle.addLine(it) }
            inboxStyle.addLine(resources.getQuantityString(R.plurals.digest_left, daysRemaining, daysRemaining, monthFormat))

            // Tap intent deep-links directly into Analytics Tab (tab index 1)
            val tapIntent = Intent(applicationContext, com.example.InternalNotificationRouterActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_LEDGER_MONTH, com.example.data.ExpenseEntity.formatMonthKey(now))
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
                .setContentText(if (credit == null) shortText else "$shortText · $credit")
                .setStyle(inboxStyle)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Open Analytics", pendingIntent)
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
        private const val LEGACY_WORK_NAME = "savior_weekly_spend_digest_worker"
        const val WORK_NAME = "savior_weekly_spend_digest_worker_v2"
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

        // A shorter flex window adds interval - flex to the first run's initial delay.
        internal fun request(initialDelay: Long) =
            PeriodicWorkRequestBuilder<WeeklySpendDigestWorker>(7, TimeUnit.DAYS)
                .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
                .build()

        fun schedule(context: Context) {
            try {
                if ((context.applicationContext as? SpendTrackerApplication)?.preferences?.isWeeklyDigestEnabled == false) {
                    cancel(context)
                    return
                }
                val initialDelay = calculateInitialDelayToSundayEvening()
                val manager = WorkManager.getInstance(context)
                manager.cancelUniqueWork(LEGACY_WORK_NAME).logCompletion("Cancel legacy digest")
                manager.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request(initialDelay)
                ).logCompletion("Schedule weekly digest")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule WeeklySpendDigestWorker: ${e.message}", e)
            }
        }

        fun cancel(context: Context) {
            try {
                val manager = WorkManager.getInstance(context)
                manager.cancelUniqueWork(LEGACY_WORK_NAME).logCompletion("Cancel legacy digest")
                manager.cancelUniqueWork(WORK_NAME).logCompletion("Cancel weekly digest")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to cancel WeeklySpendDigestWorker: ${e.message}", e)
            }
        }
    }
}
