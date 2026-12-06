package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val pendingResult = goAsync()
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) {
            pendingResult.finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val parts = messages.map { msg ->
                    SmsPart(
                        sender = msg.displayOriginatingAddress ?: msg.originatingAddress ?: "",
                        body = msg.displayMessageBody ?: msg.messageBody ?: "",
                        timestamp = if (msg.timestampMillis > 0) msg.timestampMillis else System.currentTimeMillis()
                    )
                }
                val grouped = groupSmsParts(parts)
                if (grouped.isEmpty()) return@launch

                // Bound receiver work under Android's 10s goAsync() ANR limit; SmsCatchUpWorker catches up on timeout
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    // Brief delay to allow telephony provider to commit SMS rows before querying smsId
                    delay(1_000L)
                    for (entry in grouped) {
                        val smsId = resolveSmsId(context, entry.sender, entry.body, entry.timestamp)
                        Log.d(TAG, "SmsReceiver: resolved smsId=$smsId for sender=${entry.sender}")
                        com.example.service.ExpenseProcessingHelper.processRawSms(
                            context = context,
                            rawText = entry.body,
                            sender = entry.sender,
                            timestamp = entry.timestamp,
                            smsId = smsId
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "SmsReceiver processing error", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    data class SmsPart(val sender: String, val body: String, val timestamp: Long)

    /**
     * Queries the SMS inbox to find the telephony row ID for the just-received message.
     * Searches within a ±10 second window of [timestamp] from [sender].
     * Returns 0L if not yet committed or permissions are missing.
     */
    private fun resolveSmsId(context: Context, sender: String, body: String, timestamp: Long): Long {
        return try {
            val windowMs = 60_000L
            val cursor = context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms._ID, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.DATE} >= ? AND ${Telephony.Sms.DATE} <= ?",
                arrayOf(sender, (timestamp - windowMs).toString(), (timestamp + windowMs).toString()),
                "${Telephony.Sms.DATE} DESC"
            )
            cursor?.use {
                val idIdx = it.getColumnIndexOrThrow(Telephony.Sms._ID)
                val bodyIdx = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
                var matchedId = 0L
                while (it.moveToNext()) {
                    val rowBody = it.getString(bodyIdx)?.trim().orEmpty()
                    if (rowBody == body) {
                        if (matchedId != 0L) return@use 0L // Ambiguous duplicate in window
                        matchedId = it.getLong(idIdx)
                    }
                }
                matchedId
            } ?: 0L
        } catch (e: Exception) {
            Log.w(TAG, "resolveSmsId failed: ${e.message}")
            0L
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
