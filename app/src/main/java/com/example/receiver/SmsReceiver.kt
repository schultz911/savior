package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Decode inside the broadcast lifetime. A malformed part invalidates the whole message.
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                if (messages.isNullOrEmpty() || messages.any { it == null }) return@launch
                val parts = messages.map { msg ->
                    SmsPart(
                        sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: "",
                        body = msg.displayMessageBody ?: msg.messageBody ?: "",
                        timestamp = if (msg.timestampMillis > 0) msg.timestampMillis else System.currentTimeMillis()
                    )
                }
                val grouped = groupSmsParts(parts).filter {
                    com.example.sms.SmsParser.isCandidateFinancialSms(it.body, it.sender)
                }
                if (grouped.isEmpty()) return@launch

                val requests = grouped.map { entry ->
                    androidx.work.OneTimeWorkRequestBuilder<IncomingSmsWorker>()
                        .setInputData(androidx.work.workDataOf(
                            "sender" to entry.sender, "body" to entry.body, "timestamp" to entry.timestamp
                        ))
                        .build()
                }
                androidx.work.WorkManager.getInstance(context).enqueue(requests).result.get(
                    5, java.util.concurrent.TimeUnit.SECONDS
                )
            } catch (e: Exception) {
                Log.e(TAG, "SmsReceiver processing error", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    data class SmsPart(val sender: String, val body: String, val timestamp: Long)

    data class InboxMatch(val id: Long, val timestamp: Long)

    // Use the same date as subsequent inbox scans only for a unique match.
    internal fun resolveInboxMatch(context: Context, sender: String, body: String, timestamp: Long): InboxMatch? {
        return try {
            val windowMs = 60_000L
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.DATE_SENT),
                "${Telephony.Sms.ADDRESS} = ? AND (${Telephony.Sms.DATE_SENT} = ? OR ${Telephony.Sms.DATE} BETWEEN ? AND ?)",
                arrayOf(sender, timestamp.toString(), (timestamp - windowMs).toString(), (timestamp + windowMs).toString()),
                "${Telephony.Sms.DATE} DESC"
            )
            cursor?.use {
                val idIdx = it.getColumnIndexOrThrow(Telephony.Sms._ID)
                val bodyIdx = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val sentIdx = it.getColumnIndex(Telephony.Sms.DATE_SENT)
                val dateIdx = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val expected = body.trim()
                var match: InboxMatch? = null
                while (it.moveToNext()) {
                    // DATE_SENT comes from the PDU. A prior identical charge can already be
                    // in the inbox while the current broadcast is still being delivered.
                    val sent = if (sentIdx >= 0) it.getLong(sentIdx) else 0L
                    if (sent > 0L && sent != timestamp) continue
                    if (it.getString(bodyIdx)?.trim() == expected) {
                        if (match != null) return@use null // Ambiguous duplicate in window
                        match = InboxMatch(it.getLong(idIdx), it.getLong(dateIdx))
                    }
                }
                match
            }
        } catch (e: Exception) {
            Log.w(TAG, "resolveInboxMatch failed: ${e.message}")
            null
        }
    }

    companion object {
        private const val TAG = "SmsReceiver"

        /**
         * Groups multi-part SMS PDUs by sender so concurrent messages from different
         * banks arriving in the same broadcast never overwrite or corrupt each other.
         */
        fun groupSmsParts(parts: List<SmsPart>): List<SmsPart> {
            if (parts.isEmpty()) return emptyList()
            val bySender = LinkedHashMap<String, MutableList<SmsPart>>()
            for (part in parts) {
                bySender.getOrPut(part.sender) { mutableListOf() }.add(part)
            }
            return bySender.mapNotNull { (sender, list) ->
                val fullBody = list.joinToString(separator = "") { it.body }.trim()
                if (fullBody.isEmpty()) null
                else SmsPart(sender = sender, body = fullBody, timestamp = list.maxOf { it.timestamp })
            }
        }
    }
}
