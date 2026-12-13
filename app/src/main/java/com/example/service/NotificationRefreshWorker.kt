package com.example.service

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.Operation
import androidx.work.WorkerParameters
import androidx.work.await
import kotlinx.coroutines.CancellationException

// WorkManager returns before it commits the request. Only read the completed future.
internal fun Operation.logCompletion(action: String) {
    val completion = result
    completion.addListener({
        try {
            completion.get()
            Log.d("LedgerWorker", "$action completed")
        } catch (e: Exception) {
            Log.e("LedgerWorker", "$action failed", e)
        }
    }, Runnable::run)
}

internal suspend fun runLedgerWork(attempt: Int, operation: String = "Background work", work: suspend () -> Unit): Result = try {
    work()
    Result.success()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.e("LedgerWorker", "$operation failed", e)
    if (attempt < 3 && e !is IllegalArgumentException && e !is SecurityException) Result.retry()
    else Result.failure()
}

/** Refreshes the ongoing status notification without keeping a foreground service alive. */
class NotificationRefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork() = runLedgerWork(runAttemptCount) {
        LiveExpenditureNotificationService.refreshNotification(applicationContext)
    }
}

/** A successful enqueue schedules the refresh that will find the next due entry. */
class DueTransactionWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork() = runLedgerWork(runAttemptCount) {
        LiveExpenditureNotificationService.enqueueRefresh(applicationContext).await()
    }
}
