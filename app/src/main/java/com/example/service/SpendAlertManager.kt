package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import java.util.Locale

object SpendAlertManager {
    const val CHANNEL_ALERTS = "savior_budget_alerts_v3"
    private const val NOTIF_ID_CATEGORY_LIMIT_BASE = 3000
    internal const val MAX_ALERT_PREF_KEYS = 200

    internal fun recordAlertKey(
        prefs: android.content.SharedPreferences,
        key: String,
        maxKeys: Int = MAX_ALERT_PREF_KEYS
    ) {
        val editor = prefs.edit()
        val existingKeys = prefs.all.keys
        if (existingKeys.size >= maxKeys) {
            val toDrop = existingKeys.size - maxKeys + 1
            existingKeys.sorted().asSequence().filter { it != key }.take(toDrop).forEach { editor.remove(it) }
        }
        editor.putBoolean(key, true).apply()
    }

    // Banknote Forest Split notification accent tokens
    internal const val COLOR_FOREST = 0xFF0D3B2E.toInt()
    internal const val COLOR_AMBER = 0xFFB45309.toInt()
    internal const val COLOR_ROSE = 0xFFB91C1C.toInt()
    internal const val COLOR_COBALT = 0xFF1D4ED8.toInt()

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                manager.deleteNotificationChannel("savio_alerts_channel")
                manager.deleteNotificationChannel("spend_alerts_channel")
            } catch (e: Exception) {
                e.printStackTrace()
            }

            val channel = NotificationChannel(
                CHANNEL_ALERTS,
                "Savio₹ Budget & Category Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for unrecognized transactions, 80% category budget warning, and overshoots"
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    internal fun applyPrivateVisibility(
        context: Context,
        builder: NotificationCompat.Builder,
        channelId: String = CHANNEL_ALERTS
    ): NotificationCompat.Builder {
        val publicRedacted = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_FOREST)
            .setContentTitle("Savio₹")
            .setContentText("Unlock to view ledger activity")
            .build()
        return builder
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicRedacted)
    }

    /**
     * Push notification asking the user to assign a category when a spend cannot be recognized.
     * Features in-line direct category classification actions for 1-tap categorization without opening app.
     */
    fun notifyUnrecognizedSpend(
        context: Context,
        expenseId: Long,
        merchant: String,
        amount: Double,
        currency: String
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = ("unrecognized_$expenseId".hashCode() and 0x7FFFFFFF)

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID, expenseId)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun createCategoryActionPendingIntent(category: String, actionCode: Int): PendingIntent {
            val intent = Intent(context, com.example.receiver.CategoryActionReceiver::class.java).apply {
                action = com.example.receiver.CategoryActionReceiver.ACTION_ASSIGN_CATEGORY
                putExtra(com.example.receiver.CategoryActionReceiver.EXTRA_EXPENSE_ID, expenseId)
                putExtra(com.example.receiver.CategoryActionReceiver.EXTRA_CATEGORY, category)
                putExtra(com.example.receiver.CategoryActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            }
            return PendingIntent.getBroadcast(
                context,
                ("unrecognized_${expenseId}_$actionCode".hashCode() and 0x7FFFFFFF),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val formattedAmount = formatCurrency(amount, currency)
        val title = "$formattedAmount · $merchant"
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_FOREST)
            .setSubText("Tag")
            .setContentTitle(title)
            .setContentText("Tap a category below to tag & save rule")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Merchant: $merchant")
                    .addLine("Amount: $formattedAmount")
                    .addLine("Auto-rule: 1-tap tag saves future SMS rule")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Dining", createCategoryActionPendingIntent("Food & Dining", 1))
            .addAction(0, "Groceries", createCategoryActionPendingIntent("Groceries", 2))
            .addAction(0, "Shopping", createCategoryActionPendingIntent("Shopping", 3))
            .build()

        manager.notify(notifId, notification)
    }

    /**
     * Notify user when they reach 80% of their category limit or overshoot 100%.
     */
    fun checkAndNotifyCategoryLimit(
        context: Context,
        category: String,
        currentCategoryTotal: Double,
        categoryLimit: Double,
        currency: String,
        monthKey: String = com.example.data.ExpenseEntity.formatMonthKey(System.currentTimeMillis())
    ) {
        if (categoryLimit <= 0.0) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ratio = currentCategoryTotal / categoryLimit
        val notifId = NOTIF_ID_CATEGORY_LIMIT_BASE + Math.abs(category.hashCode()) % 1000

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
            putExtra(MainActivity.EXTRA_LEDGER_CATEGORY, category)
            putExtra(MainActivity.EXTRA_LEDGER_MONTH, monthKey)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val currentFmt = formatCurrency(currentCategoryTotal, currency)
        val limitFmt = formatCurrency(categoryLimit, currency)
        val title = "$category · $currentFmt"

        if (ratio >= 1.0) {
            val overBy = formatCurrency(currentCategoryTotal - categoryLimit, currency)
            val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                .setSmallIcon(R.drawable.ic_stat_rupee)
                .setColor(COLOR_ROSE)
                .setSubText("Overshot")
                .setContentTitle(title)
                .setContentText("+$overBy over $limitFmt monthly limit")
                .setStyle(
                    NotificationCompat.InboxStyle()
                        .setBigContentTitle(title)
                        .addLine("Category: $category")
                        .addLine("Spent: $currentFmt of $limitFmt")
                        .addLine("Over limit: +$overBy")
                )
                .setProgress(100, 100, false)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Inspect", pendingIntent)
                .build()

            manager.notify(notifId, notification)
        } else if (ratio >= 0.80) {
            val pct = (ratio * 100).toInt().coerceIn(0, 100)
            val remainingFmt = formatCurrency((categoryLimit - currentCategoryTotal).coerceAtLeast(0.0), currency)
            val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                .setSmallIcon(R.drawable.ic_stat_rupee)
                .setColor(COLOR_AMBER)
                .setSubText("80% Limit")
                .setContentTitle(title)
                .setContentText("$pct% used · $remainingFmt left this month")
                .setStyle(
                    NotificationCompat.InboxStyle()
                        .setBigContentTitle(title)
                        .addLine("Category: $category")
                        .addLine("Spent: $currentFmt of $limitFmt ($pct%)")
                        .addLine("Remaining: $remainingFmt left")
                )
                .setProgress(100, pct, false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "Review", pendingIntent)
                .build()

            manager.notify(notifId, notification)
        }
    }

    private fun formatCurrency(amount: Double, currency: String): String =
        com.example.util.Formatters.formatCurrency(amount, currency)

    fun formatOrdinal(day: Int): String {
        val mod100 = day % 100
        if (mod100 in 11..13) return "${day}th"
        return when (day % 10) {
            1 -> "${day}st"
            2 -> "${day}nd"
            3 -> "${day}rd"
            else -> "${day}th"
        }
    }

    /**
     * Proactive reminder when an unpaid recurring bill or subscription is due within 48 hours.
     */
    fun checkAndNotifyUpcomingBills(
        context: Context,
        bills: List<com.example.engine.PredictedRecurringBill>,
        currency: String
    ) {
        if (bills.isEmpty()) return
        val cal = java.util.Calendar.getInstance()
        val currentDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val currentMonthKey = com.example.data.ExpenseEntity.formatMonthKey(System.currentTimeMillis())

        val alertPrefs = context.getSharedPreferences("spend_tracker_recurring_alerts", Context.MODE_PRIVATE)

        for (bill in bills) {
            if (bill.isPaidThisMonth) continue
            val dueDay = bill.typicalDayOfMonth.coerceAtMost(cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))
            val diffDays = dueDay - currentDay
            if (diffDays in 0..2) {
                val alertKey = "${currentMonthKey}_${bill.historyIds.firstOrNull() ?: bill.expenseId}"
                if (alertPrefs.getBoolean(alertKey, false)) continue

                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val notifId = "recurring_$alertKey".hashCode() and Int.MAX_VALUE

                val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
                    putExtra(MainActivity.EXTRA_SHOW_RECURRING_COMMITMENTS, true)
                    putExtra(MainActivity.EXTRA_LEDGER_MONTH, currentMonthKey)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    notifId,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val dueTitle = when (diffDays) {
                    0 -> "Today"
                    1 -> "Tomorrow"
                    else -> "In 2 Days"
                }
                val formattedAmt = formatCurrency(bill.expectedAmount, currency)
                val ordinalDay = formatOrdinal(dueDay)
                val title = "${bill.merchant} · $formattedAmt"

                val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                    .setSmallIcon(R.drawable.ic_stat_rupee)
                    .setColor(COLOR_AMBER)
                    .setSubText("Bill Due")
                    .setContentTitle(title)
                    .setContentText("$dueTitle (~$ordinalDay) · Reserved in safe daily pace")
                    .setStyle(
                        NotificationCompat.InboxStyle()
                            .setBigContentTitle(title)
                            .addLine("Commitment: ${bill.merchant} · $formattedAmt")
                            .addLine("Expected: $dueTitle (~$ordinalDay)")
                            .addLine("Pacing: Reserved from daily safe spend")
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .addAction(0, "View Bills", pendingIntent)
                    .build()

                manager.notify(notifId, notification)
                recordAlertKey(alertPrefs, alertKey)
            }
        }
    }

    const val NOTIF_ID_VELOCITY = 5001

    /**
     * Alert user when multiple transactions within a 120-second window within ±20% amount are detected,
     * prompting manual audit of the spends.
     */
    fun checkAndNotifyPossibleDuplicateSpend(
        context: Context,
        primaryExpense: com.example.data.ExpenseEntity,
        duplicateExpenses: List<com.example.data.ExpenseEntity>,
        currency: String
    ) {
        if (duplicateExpenses.isEmpty()) return
        val other = duplicateExpenses.first()

        val alertPrefs = context.getSharedPreferences("spend_tracker_duplicate_alerts", Context.MODE_PRIVATE)
        val smallerId = minOf(primaryExpense.id, other.id)
        val largerId = maxOf(primaryExpense.id, other.id)
        val alertKey = "dup_${smallerId}_$largerId"
        if (alertPrefs.getBoolean(alertKey, false)) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = ("duplicate_${primaryExpense.id}".hashCode() and 0x7FFFFFFF)

        val duplicateIds = longArrayOf(primaryExpense.id, *duplicateExpenses.map { it.id }.toLongArray())
        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_DUPLICATE_EXPENSE_IDS, duplicateIds)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amt1Fmt = formatCurrency(primaryExpense.amount, currency)
        val amt2Fmt = formatCurrency(other.amount, currency)
        val merchant = primaryExpense.merchantOrRecipient
        val title = "$amt1Fmt & $amt2Fmt"

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_ROSE)
            .setSubText("Duplicate")
            .setContentTitle(title)
            .setContentText("$merchant · 2 charges within 2 min")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Charges: $amt1Fmt & $amt2Fmt")
                    .addLine("Merchant: $merchant (within 120s)")
                    .addLine("Action: Keep one or keep both")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Audit Spends", pendingIntent)
            .build()

        manager.notify(notifId, notification)
        recordAlertKey(alertPrefs, alertKey)
    }

    /**
     * Unidentified or newly detected payment instrument alert (rate-limited once per unseen suffix).
     */
    fun notifyUnidentifiedInstrument(
        context: Context,
        expenseId: Long,
        merchant: String,
        amount: Double,
        currency: String,
        detectedSuffix: String? = null
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alertPrefs = context.getSharedPreferences("savio_instrument_alerts_state", Context.MODE_PRIVATE)
        val cleanSuffix = detectedSuffix?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        val alertKey = if (cleanSuffix != null) "unregistered_suffix_$cleanSuffix" else "unidentified_$expenseId"
        if (alertPrefs.getBoolean(alertKey, false)) return

        val notifId = (alertKey.hashCode() and 0x7FFFFFFF)
        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_IDENTIFY_INSTRUMENT_EXPENSE_ID, expenseId)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_ANALYTICS)
            putExtra("extra_open_tab", 1)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amtFmt = formatCurrency(amount, currency)
        val title = if (cleanSuffix != null) {
            "Card ••$cleanSuffix"
        } else {
            "New Card · $amtFmt"
        }
        val shortText = if (cleanSuffix != null) {
            "$amtFmt at $merchant · Tap to name"
        } else {
            "$merchant · Tap to configure"
        }

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_FOREST)
            .setSubText("Instrument")
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Detected: ${cleanSuffix?.let { "••$it" } ?: "Unlabeled source"}")
                    .addLine("Transaction: $amtFmt at $merchant")
                    .addLine("Clubbing: Name once to club future SMS")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Configure", pendingIntent)
            .build()

        manager.notify(notifId, notification)
        recordAlertKey(alertPrefs, alertKey)
    }

    /**
     * Alert user when a transfer to an unknown/unlabeled account is detected,
     * allowing them to name the recipient or mark it as Self with a future rule.
     */
    fun notifyUnknownTransfer(
        context: Context,
        expenseId: Long,
        amount: Double,
        currency: String,
        destinationToken: String? = null
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertPrefs = context.getSharedPreferences("savio_transfer_alerts_state", Context.MODE_PRIVATE)
        val alertKey = "unknown_transfer_$expenseId"
        if (alertPrefs.getBoolean(alertKey, false)) return

        val notifId = (alertKey.hashCode() and 0x7FFFFFFF)
        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_IDENTIFY_TRANSFER_EXPENSE_ID, expenseId)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amtFmt = formatCurrency(amount, currency)
        val cleanDest = destinationToken?.trim()?.takeIf { it.isNotBlank() }
        val title = if (cleanDest != null) "$amtFmt to $cleanDest" else "$amtFmt transfer"
        val shortText = "Name recipient or mark Self"

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_COBALT)
            .setSubText("Transfer")
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Destination: ${cleanDest ?: "Unlabeled account"}")
                    .addLine("Amount: $amtFmt")
                    .addLine("Options: Name payee or exclude as Self")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Identify", pendingIntent)
            .build()

        manager.notify(notifId, notification)
        recordAlertKey(alertPrefs, alertKey)
    }

    /**
     * Proactive velocity pacing alert when spend burn rate is >30% ahead of expected day-of-month budget pacing.
     */
    fun checkAndNotifySpendVelocity(
        context: Context,
        currentSpent: Double,
        monthlyBudget: Double,
        currency: String
    ) {
        if (monthlyBudget <= 0.0) return

        val cal = java.util.Calendar.getInstance()
        val currentDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)

        if (currentDay < 4) return

        val expectedSpend = (currentDay.toDouble() / daysInMonth.toDouble()) * monthlyBudget
        if (currentSpent <= 1.30 * expectedSpend) return

        val currentMonthKey = com.example.data.ExpenseEntity.formatMonthKey(System.currentTimeMillis())
        val alertPrefs = context.getSharedPreferences("spend_tracker_velocity_alerts", Context.MODE_PRIVATE)
        val lastAlertDay = alertPrefs.getInt("last_alert_day_${currentMonthKey}", 0)

        if (currentDay - lastAlertDay < 4) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_ANALYTICS)
            putExtra("extra_open_tab", 1)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_VELOCITY,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val overrunPct = (((currentSpent - expectedSpend) / expectedSpend) * 100).toInt()
        val remainingDays = (daysInMonth - currentDay + 1).coerceAtLeast(1)
        val remainingBudget = (monthlyBudget - currentSpent).coerceAtLeast(0.0)
        val recommendedDailyCap = remainingBudget / remainingDays
        val budgetProgress = ((currentSpent / monthlyBudget) * 100).toInt().coerceIn(0, 100)

        val currentSpentFmt = formatCurrency(currentSpent, currency)
        val budgetFmt = formatCurrency(monthlyBudget, currency)
        val capFmt = formatCurrency(recommendedDailyCap, currency)
        val title = "+$overrunPct% · $currentSpentFmt"

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_AMBER)
            .setSubText("Velocity")
            .setContentTitle(title)
            .setContentText("Day $currentDay · Aim for $capFmt/day ($remainingDays d left)")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Month spend: $currentSpentFmt (Day $currentDay of $daysInMonth)")
                    .addLine("Variance: +$overrunPct% ahead of $budgetFmt pace")
                    .addLine("Reset cap: ~$capFmt / day for $remainingDays days")
            )
            .setProgress(100, budgetProgress, false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "View Velocity", pendingIntent)
            .build()

        manager.notify(NOTIF_ID_VELOCITY, notification)
        alertPrefs.edit().putInt("last_alert_day_${currentMonthKey}", currentDay).apply()
    }

    /**
     * Anomaly detection for unusually large single transactions (>4x trailing median and >= ₹1,500).
     */
    fun checkAndNotifyHighValueAnomaly(
        context: Context,
        expense: com.example.data.ExpenseEntity,
        medianAmount: Double,
        currency: String
    ) {
        val effectiveMedian = if (medianAmount > 0.0) medianAmount else 500.0
        val isAnomaly = expense.amount >= 4.0 * effectiveMedian && expense.amount >= 1500.0
        if (!isAnomaly) return

        val alertPrefs = context.getSharedPreferences("spend_tracker_anomaly_alerts", Context.MODE_PRIVATE)
        val alertKey = "anomaly_${expense.id}"
        if (alertPrefs.getBoolean(alertKey, false)) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = ("anomaly_${expense.id}".hashCode() and 0x7FFFFFFF)

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_TRANSACTION_ID, expense.id)
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_DASHBOARD)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amountFmt = formatCurrency(expense.amount, currency)
        val medianFmt = formatCurrency(effectiveMedian, currency)
        val multiplier = String.format(Locale.US, "%.1f", expense.amount / effectiveMedian)
        val title = "$amountFmt (${multiplier}×)"

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_ROSE)
            .setSubText("Spike")
            .setContentTitle(title)
            .setContentText("${expense.merchantOrRecipient} · Median $medianFmt")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Merchant: ${expense.merchantOrRecipient} · $amountFmt")
                    .addLine("Typical median: $medianFmt / debit")
                    .addLine("Ratio: ${multiplier}× baseline")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Inspect", pendingIntent)
            .build()

        manager.notify(notifId, notification)
        recordAlertKey(alertPrefs, alertKey)
    }
}
