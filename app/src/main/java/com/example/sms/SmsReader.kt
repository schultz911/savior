package com.example.sms

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Telephony
import androidx.core.content.ContextCompat

data class RawSmsMessage(
    val smsId: Long,
    val sender: String,
    val body: String,
    val timestamp: Long
)

object SmsReader {

    private val INBOX_URI: Uri = Telephony.Sms.Inbox.CONTENT_URI

    fun hasReadSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReceiveSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Reads filtered candidate financial SMS messages from inbox for AI validation & enhancement.
     */
    fun readCandidateSmsMessages(
        context: Context,
        sinceTimestamp: Long = 0L,
        limit: Int = Int.MAX_VALUE,
        untilTimestamp: Long? = null
    ): List<RawSmsMessage> {
        check(hasReadSmsPermission(context)) { "SMS read permission is required." }

        val messages = mutableListOf<RawSmsMessage>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        val bounds = buildList {
            if (sinceTimestamp > 0) add("${Telephony.Sms.DATE} >= ?" to sinceTimestamp)
            if (untilTimestamp != null) add("${Telephony.Sms.DATE} < ?" to untilTimestamp)
        }
        val selection = bounds.takeIf { it.isNotEmpty() }?.joinToString(" AND ") { it.first }
        val selectionArgs = bounds.takeIf { it.isNotEmpty() }?.map { it.second.toString() }?.toTypedArray()

        val sortOrder = "${Telephony.Sms.DATE} DESC"

        val cursor = checkNotNull(context.contentResolver.query(
            INBOX_URI, projection, selection, selectionArgs, sortOrder
        )) { "Could not read the SMS inbox." }
        cursor.use {
            val idCol = it.getColumnIndexOrThrow(Telephony.Sms._ID)
            val addressCol = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyCol = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateCol = it.getColumnIndexOrThrow(Telephony.Sms.DATE)

            while (it.moveToNext() && messages.size < limit) {
                val smsId = it.getLong(idCol)
                val sender = it.getString(addressCol) ?: ""
                val body = it.getString(bodyCol) ?: ""
                val timestamp = it.getLong(dateCol)

                if (timestamp >= sinceTimestamp && (untilTimestamp == null || timestamp < untilTimestamp) &&
                    SmsParser.isCandidateFinancialSms(body, sender)) {
                    messages.add(RawSmsMessage(smsId, sender, body, timestamp))
                }
            }
        }

        return messages
    }
}
