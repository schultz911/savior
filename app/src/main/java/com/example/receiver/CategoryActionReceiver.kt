package com.example.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.SpendTrackerApplication
import com.example.service.SpendAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CategoryActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ASSIGN_CATEGORY) return

        val expenseId = intent.getLongExtra(EXTRA_EXPENSE_ID, -1L)
        val category = intent.getStringExtra(EXTRA_CATEGORY) ?: return
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (expenseId <= 0L) return

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    val app = context.applicationContext as? SpendTrackerApplication ?: return@withTimeoutOrNull
                    val merchant = app.repository.assignCategory(expenseId, category) ?: "Transaction"

                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (notifId > 0) {
                        val feedbackNotification = SpendAlertManager.applyPrivateVisibility(
                            context,
                            NotificationCompat.Builder(context, SpendAlertManager.CHANNEL_ALERTS)
                        )
                            .setSmallIcon(R.drawable.ic_stat_rupee)
                            .setColor(SpendAlertManager.COLOR_FOREST)
                            .setSubText("Rule Saved")
                            .setContentTitle("$merchant → $category")
                            .setContentText("Future SMS auto-tagged")
                            .setPriority(NotificationCompat.PRIORITY_LOW)
                            .setAutoCancel(true)
                            .setTimeoutAfter(3000)
                            .build()
                        manager.notify(notifId, feedbackNotification)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ASSIGN_CATEGORY = "com.example.savior.ACTION_ASSIGN_CATEGORY"
        const val EXTRA_EXPENSE_ID = "extra_expense_id"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
