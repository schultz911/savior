package com.example.receiver

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.service.ExpenseProcessingHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class IncomingSmsWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val sender = inputData.getString("sender") ?: return@withContext Result.failure()
        val body = inputData.getString("body") ?: return@withContext Result.failure()
        val timestamp = inputData.getLong("timestamp", 0)
        val smsId = SmsReceiver().resolveSmsId(applicationContext, sender, body, timestamp)
        ExpenseProcessingHelper.processRawSms(applicationContext, body, sender, timestamp, smsId)
        Result.success()
    }
}
