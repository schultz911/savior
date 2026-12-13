package com.example.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.room.withTransaction
import com.example.engine.SpendLedger
import com.example.R
import com.example.data.matchingRule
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
        val expectedMerchant = intent.getStringExtra(EXTRA_MERCHANT)
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (expenseId <= 0L) return

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    val app = context.applicationContext as? SpendTrackerApplication ?: return@withTimeoutOrNull
                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    suspend fun eligible() = app.database.expenseDao().getExpenseById(expenseId)?.takeIf {
                        stillNeedsCategory(it, expectedMerchant) &&
                            it.timestamp <= System.currentTimeMillis() && !SpendLedger.isBlacklisted(
                                it.merchantOrRecipient, SpendLedger.normalizeBlacklist(app.preferences.getBlacklistedMerchants()))
                    }
                    val target = eligible()
                    if (target == null) {
                        if (notifId > 0) manager.cancel(notifId)
                        return@withTimeoutOrNull
                    }
                    val pattern = target.merchantOrRecipient.trim()
                    val existing = app.repository.getAllMerchantRulesSync().matchingRule(pattern)
                    fun requestReview() {
                        val intent = Intent(context, com.example.InternalNotificationRouterActivity::class.java)
                            .putExtra(com.example.MainActivity.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID, expenseId)
                            .putExtra(com.example.MainActivity.EXTRA_NAVIGATE_TAB, com.example.MainActivity.TAB_DASHBOARD)
                        val review = android.app.PendingIntent.getActivity(context, notifId, intent,
                            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
                        val notification = SpendAlertManager.applyPrivateVisibility(context,
                            NotificationCompat.Builder(context, SpendAlertManager.CHANNEL_ALERTS))
                            .setSmallIcon(R.drawable.ic_stat_rupee)
                            .setSubText("Review rule")
                            .setContentTitle("Review existing category rule")
                            .setContentText("Tap to choose $category and review the change. Nothing was saved.")
                            .setContentIntent(review).setAutoCancel(true).build()
                        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(notifId, notification)
                    }
                    if (com.example.data.ExpenseEntity.canAutoTag(pattern) && existing?.let {
                            it.assignedCategory != category || it.normalizedAlias.isNotEmpty() || it.isRegex
                        } == true) return@withTimeoutOrNull requestReview()
                    val merchant = try {
                        app.database.withTransaction {
                            if (eligible() != target) throw StaleAlert()
                            app.repository.assignCategory(expenseId, category, reviewed = com.example.data.ReviewedRule(pattern, existing))
                        }
                    } catch (_: StaleAlert) {
                        if (notifId > 0) manager.cancel(notifId)
                        return@withTimeoutOrNull
                    } catch (_: com.example.data.RuleChanged) {
                        return@withTimeoutOrNull requestReview()
                    }

                    if (notifId > 0) {
                        val feedbackNotification = SpendAlertManager.applyPrivateVisibility(
                            context,
                            NotificationCompat.Builder(context, SpendAlertManager.CHANNEL_ALERTS)
                        )
                            .setSmallIcon(R.drawable.ic_stat_rupee)
                            .setColor(SpendAlertManager.COLOR_FOREST)
                            .setSubText(if (merchant == null) "Category assigned" else "Rule saved")
                            .setContentTitle("$pattern → $category")
                            .setContentText(if (merchant == null) "This transaction only" else "Future matching SMS will use this category")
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

    private class StaleAlert : Exception()

    companion object {
        internal fun stillNeedsCategory(row: com.example.data.ExpenseEntity, merchant: String?) =
            row.merchantOrRecipient == merchant && row.category == "Uncategorized" &&
                !row.isSelfTransfer && !row.isCreditCardBill && !row.isExcluded && !row.isRefundOrReversal

        const val ACTION_ASSIGN_CATEGORY = "com.example.savior.ACTION_ASSIGN_CATEGORY"
        const val EXTRA_EXPENSE_ID = "extra_expense_id"
        const val EXTRA_MERCHANT = "extra_merchant"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
