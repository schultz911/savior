package com.example.receiver

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.service.ExpenseProcessingHelper
import com.example.service.runLedgerWork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IncomingSmsWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val sender = inputData.getString("sender") ?: return@withContext Result.failure()
        val body = inputData.getString("body") ?: return@withContext Result.failure()
        val timestamp = inputData.getLong("timestamp", 0)
        if (body.isBlank() || timestamp <= 0) return@withContext Result.failure()
        runLedgerWork(runAttemptCount) {
            val receiver = SmsReceiver()
            var match = receiver.resolveInboxMatch(applicationContext, sender, body, timestamp)
            // The default SMS app can commit its row after the broadcast. Bound the wait,
            // then retain the provisional insert for devices without a readable inbox.
            for (delayMs in listOf(250L, 500L, 1000L)) {
                if (match != null || !com.example.sms.SmsReader.hasReadSmsPermission(applicationContext)) break
                kotlinx.coroutines.delay(delayMs)
                match = receiver.resolveInboxMatch(applicationContext, sender, body, timestamp)
            }
            ExpenseProcessingHelper.processRawSms(applicationContext, body, sender, match?.timestamp ?: timestamp, match?.id ?: 0L)
        }
    }
}
