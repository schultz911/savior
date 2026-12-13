package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.SpendTrackerApplication
import com.example.sms.SmsReader
import java.util.concurrent.TimeUnit

/**
 * Background SMS Reliability Watchdog.
 * Periodically recovers and ingests banking & debit SMS messages that might have been
 * dropped or delayed by aggressive OEM battery optimization / Doze mode.
 */
class SmsCatchUpWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "SmsCatchUpWorker running background sync check...")
        val app = applicationContext as? SpendTrackerApplication ?: return Result.success()
        return runCatchUp(
            runAttemptCount,
            inbox = {
                if (SmsReader.hasReadSmsPermission(applicationContext)) {
                    val insertedCount = app.repository.syncInbox()
                    Log.d(TAG, "SmsCatchUpWorker completed. Ingested $insertedCount missed messages.")
                }
            },
            exchange = { app.exchangeRates.refresh(app.database.expenseDao(), app.preferences) },
            // Bill reminders still run when the Live bar is off or sync failed.
            notifications = { LiveExpenditureNotificationService.refreshNotification(app) }
        )
    }

    companion object {
        private const val TAG = "SmsCatchUpWorker"
        const val WORK_NAME = "savior_sms_catchup_periodic_worker"

        internal suspend fun runCatchUp(
            attempt: Int,
            inbox: suspend () -> Unit,
            exchange: suspend () -> Unit,
            notifications: suspend () -> Unit
        ): Result {
            val sync = runLedgerWork(attempt, "Inbox sync", inbox)
            val rates = runLedgerWork(attempt, "Exchange rate refresh", exchange)
            val alerts = runLedgerWork(attempt, "Notification refresh", notifications)
            return when {
                sync == Result.retry() || rates == Result.retry() || alerts == Result.retry() -> Result.retry()
                sync == Result.failure() || rates == Result.failure() || alerts == Result.failure() -> Result.failure()
                else -> Result.success()
            }
        }

        fun schedule(context: Context) {
            try {
                val workRequest = PeriodicWorkRequestBuilder<SmsCatchUpWorker>(
                    6, TimeUnit.HOURS,
                    30, TimeUnit.MINUTES // 30 minute flex interval
                ).build()

                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    workRequest
                ).logCompletion("Schedule SMS catch-up")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule SmsCatchUpWorker: ${e.message}", e)
            }
        }
    }
}
