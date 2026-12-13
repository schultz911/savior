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
import com.example.util.InstrumentResolver
import com.example.ui.models.InstrumentType
import java.util.Locale

object SpendAlertManager {
    const val CHANNEL_ALERTS = "savior_budget_alerts_v3"
    private const val NOTIF_ID_CATEGORY_LIMIT_BASE = 3000
    private val reminderLock = Any()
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
                "Transaction and budget alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Spending, transfers, instruments, duplicates, bill reminders and weekly summaries. Category alerts at 80%, at the limit and over it."
                enableVibration(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    internal fun canDeliverAlerts(context: Context): Boolean {
        val manager = androidx.core.app.NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val channel = manager.getNotificationChannel(CHANNEL_ALERTS) ?: return false
        return channel.importance != NotificationManager.IMPORTANCE_NONE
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

    internal fun datePrefix(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val start = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return if (timestamp < start.timeInMillis) com.example.util.Formatters.formatDate(timestamp, "yMMMd") + " · " else ""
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
        currency: String,
        timestamp: Long = System.currentTimeMillis()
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
                putExtra(com.example.receiver.CategoryActionReceiver.EXTRA_MERCHANT, merchant)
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
        val canAutoTag = com.example.data.ExpenseEntity.canAutoTag(merchant)
        val title = "$formattedAmount · $merchant"
        val date = datePrefix(timestamp)
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_FOREST)
            .setSubText("Tag")
            .setContentTitle(title)
            .setContentText(date + (if (canAutoTag) "Choose a category and save a rule" else "Choose a category for this transaction"))
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine(date + "Merchant: $merchant")
                    .addLine("Amount: $formattedAmount")
                    .addLine(if (canAutoTag) "Also applies to future matching SMS" else "This transaction only")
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
        monthKey: String = com.example.data.ExpenseEntity.formatMonthKey(System.currentTimeMillis()),
        pendingCount: Int = 0
    ) {
        if (categoryLimit <= 0.0) return

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val percent = com.example.util.Formatters.percentUsed(currentCategoryTotal, categoryLimit)
        val notifId = NOTIF_ID_CATEGORY_LIMIT_BASE
        val tag = category.trim().lowercase(java.util.Locale.ROOT)

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            data = android.net.Uri.Builder().scheme("savior").authority("limit").appendPath(tag).build()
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
        val note = if (pendingCount > 0) context.resources.getQuantityString(
            com.example.R.plurals.pending_conversion_transactions, pendingCount, pendingCount) else null
        val title = if (note == null) "$category · $currentFmt" else "$category · $currentFmt provisional"

        val difference = com.example.util.Formatters.currencyDifference(currentCategoryTotal, categoryLimit)
        if (difference >= 0.0) {
            val reached = difference == 0.0
            val overBy = formatCurrency(difference, currency)
            val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                .setSmallIcon(R.drawable.ic_stat_rupee)
                .setColor(COLOR_ROSE)
                .setSubText(if (reached) "Limit reached" else "Over limit")
                .setContentTitle(title)
                .setContentText(if (reached) "Monthly limit reached · $limitFmt" else "+$overBy over $limitFmt monthly limit")
                .setStyle(
                    NotificationCompat.InboxStyle()
                        .setBigContentTitle(title)
                        .addLine("Category: $category")
                        .also { style -> note?.let { style.addLine("Converted amounts only · $it") } }
                        .addLine("Spent: $currentFmt of $limitFmt")
                        .addLine(if (reached) "Limit reached" else "Over limit: +$overBy")
                )
                .setProgress(100, 100, false)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "View category", pendingIntent)
                .build()

            manager.notify(tag, notifId, notification)
        } else if (percent >= 80) {
            val pct = com.example.util.Formatters.nearLimitLabel(currentCategoryTotal, categoryLimit)
            val remainingFmt = formatCurrency(-difference, currency)
            val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                .setSmallIcon(R.drawable.ic_stat_rupee)
                .setColor(COLOR_AMBER)
                .setSubText("80% Limit")
                .setContentTitle(title)
                .setContentText("$pct used · $remainingFmt left this month")
                .setStyle(
                    NotificationCompat.InboxStyle()
                        .setBigContentTitle(title)
                        .addLine("Category: $category")
                        .also { style -> note?.let { style.addLine("Converted amounts only · $it") } }
                        .addLine("Spent: $currentFmt of $limitFmt ($pct)")
                        .addLine("Remaining: $remainingFmt left")
                )
                .setProgress(100, percent.coerceIn(0, 100), false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .addAction(0, "View category", pendingIntent)
                .build()

            manager.notify(tag, notifId, notification)
        }
    }

    private fun formatCurrency(amount: Double, currency: String): String =
        com.example.util.Formatters.formatCurrency(amount, currency)

    internal fun reminderDate(today: java.util.Calendar, dueDay: Int, formatter: java.text.DateFormat): String {
        val due = today.clone() as java.util.Calendar
        due.set(java.util.Calendar.DAY_OF_MONTH, dueDay)
        return formatter.format(due.time)
    }

    /**
     * Proactive reminder when an unpaid recurring bill or subscription is due within 48 hours.
     */
    fun checkAndNotifyUpcomingBills(
        context: Context,
        bills: List<com.example.engine.PredictedRecurringBill>,
        currency: String,
        pacingAvailable: Boolean = false
    ) {
        if (bills.isEmpty() || !canDeliverAlerts(context)) return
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
                    0 -> "today"
                    1 -> "tomorrow"
                    else -> "in 2 days"
                }
                val formattedAmt = formatCurrency(bill.expectedAmount, currency)
                val expectedDate = reminderDate(cal, dueDay, com.example.util.Formatters.displayDateFormatter("MMMd"))
                val title = "${bill.displayName} · $formattedAmt"

                val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
                    .setSmallIcon(R.drawable.ic_stat_rupee)
                    .setColor(COLOR_AMBER)
                    .setSubText("Bill Due")
                    .setContentTitle(title)
                    .setContentText("Expected $dueTitle ($expectedDate)" + if (pacingAvailable) " · Reserved from safe daily spend" else "")
                    .setStyle(
                        NotificationCompat.InboxStyle()
                            .setBigContentTitle(title)
                            .addLine("Commitment: ${bill.displayName} · $formattedAmt")
                            .addLine("Expected $dueTitle ($expectedDate)")
                            .also { if (pacingAvailable) it.addLine("Reserved from safe daily spend") }
                    )
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .addAction(0, "View bills", pendingIntent)
                    .build()

                // Catch-up and a Live bar refresh can render the same bill concurrently.
                synchronized(reminderLock) {
                    if (alertPrefs.getBoolean(alertKey, false) || !canDeliverAlerts(context)) return@synchronized
                    manager.notify(notifId, notification)
                    recordAlertKey(alertPrefs, alertKey)
                }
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

        if (!canDeliverAlerts(context)) return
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
        val pair = duplicateIds.size == 2
        val title = if (pair) "$amt1Fmt & $amt2Fmt" else "Review ${duplicateIds.size} charges"

        val date = datePrefix(primaryExpense.timestamp)
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_ROSE)
            .setSubText("Duplicate")
            .setContentTitle(title)
            .setContentText(date + (if (pair) "$merchant · 2 charges within 2 min" else "$merchant · ${duplicateIds.size} similar charges"))
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .also { if (pair) it.addLine("Charges: $amt1Fmt & $amt2Fmt") }
                    .addLine(date + (if (pair) "Merchant: $merchant (within 120s)" else "Merchant: $merchant"))
                    .also { if (!pair) it.addLine("Each match is within 2 min of the incoming charge.") }
                    .addLine(if (pair) "Action: Keep one or keep both" else "Action: Keep one or keep all")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Review charges", pendingIntent)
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
        detectedSuffix: String? = null,
        accountInfo: String = "",
        timestamp: Long = System.currentTimeMillis(),
        sender: String = "",
        rawBody: String = ""
    ) {
        if (!canDeliverAlerts(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alertPrefs = context.getSharedPreferences("savio_instrument_alerts_state", Context.MODE_PRIVATE)
        val cleanSuffix = detectedSuffix?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
        val issuer = InstrumentResolver.detectBankOrIssuer(sender, rawBody)
            ?: InstrumentResolver.detectBankOrIssuer("", accountInfo)
        val type = InstrumentResolver.determineType(accountInfo, rawBody)
        val alertKey = if (cleanSuffix != null && issuer != null && type != InstrumentType.OTHER) {
            "unregistered_${issuer}_${type.name}_$cleanSuffix"
        } else "unidentified_$expenseId"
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
        val title = InstrumentResolver.registrationLabel(accountInfo, cleanSuffix)
        val shortText = if (cleanSuffix != null) {
            "$amtFmt at $merchant · Tap to name"
        } else {
            "$merchant · Tap to configure"
        }

        val date = datePrefix(timestamp)
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_FOREST)
            .setSubText("Instrument")
            .setContentTitle(title)
            .setContentText(date + shortText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine(date + "Detected: ${cleanSuffix?.let { "••$it" } ?: "Unlabeled source"}")
                    .addLine("Transaction: $amtFmt at $merchant")
                    .addLine("Group future payments from this instrument")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Set up instrument", pendingIntent)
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
        destinationToken: String? = null,
        timestamp: Long = System.currentTimeMillis()
    ) {
        if (!canDeliverAlerts(context)) return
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

        val date = datePrefix(timestamp)
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_COBALT)
            .setSubText("Transfer")
            .setContentTitle(title)
            .setContentText(date + shortText)
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine(date + "Destination: ${cleanDest ?: "Unlabeled account"}")
                    .addLine("Amount: $amtFmt")
                    .addLine("Options: Name payee or exclude as Self")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Identify transfer", pendingIntent)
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
        currency: String,
        bills: List<com.example.engine.PredictedRecurringBill> = emptyList(),
        provisional: Boolean = false,
        now: Long = System.currentTimeMillis()
    ) {
        if (monthlyBudget <= 0.0) return

        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val currentDay = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val daysInMonth = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)

        if (currentDay < 4) return

        val expectedSpend = (currentDay.toDouble() / daysInMonth.toDouble()) * monthlyBudget
        if (currentSpent <= 1.30 * expectedSpend) return

        val currentMonthKey = com.example.data.ExpenseEntity.formatMonthKey(now)
        val alertPrefs = context.getSharedPreferences("spend_tracker_velocity_alerts", Context.MODE_PRIVATE)
        val lastAlertDay = alertPrefs.getInt("last_alert_day_${currentMonthKey}", 0)

        if (currentDay - lastAlertDay < 4) return

        if (!canDeliverAlerts(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openIntent = Intent(context, com.example.InternalNotificationRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_NAVIGATE_TAB, MainActivity.TAB_ANALYTICS)
            putExtra(MainActivity.EXTRA_LEDGER_MONTH, currentMonthKey)
            putExtra("extra_open_tab", 1)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIF_ID_VELOCITY,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val expected = expectedSpend.toBigDecimal()
        val overrun = (currentSpent.toBigDecimal() - expected).movePointRight(2).divideToIntegralValue(expected)
        val overrunPct = if (overrun.compareTo(30.toBigDecimal()) == 0) ">30"
            else java.text.NumberFormat.getIntegerInstance().format(overrun)
        val remainingDays = (daysInMonth - currentDay + 1).coerceAtLeast(1)
        val recommendedDailyCap = com.example.engine.LedgerAnalyticsCalculator.safeDailyAllowance(
            monthlyBudget, currentSpent, bills, remainingDays
        ).daily
        val budgetProgress = ((currentSpent / monthlyBudget) * 100).toInt().coerceIn(0, 100)

        val currentSpentFmt = formatCurrency(currentSpent, currency)
        val budgetFmt = formatCurrency(monthlyBudget, currency)
        val capFmt = formatCurrency(recommendedDailyCap, currency)
        val title = if (provisional) "Provisional · $overrunPct% ahead · $currentSpentFmt" else "$overrunPct% ahead · $currentSpentFmt"

        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_AMBER)
            .setSubText("Budget pace alerts")
            .setContentTitle(title)
            .setContentText(context.resources.getQuantityString(R.plurals.pace_days_left, remainingDays, capFmt, remainingDays))
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine("Month spend: $currentSpentFmt (Day $currentDay of $daysInMonth)")
                    .addLine("Spending is $overrunPct% ahead of budget pace ($budgetFmt)")
                    .addLine(context.resources.getQuantityString(R.plurals.pace_days_left, remainingDays, capFmt, remainingDays))
            )
            .setProgress(100, budgetProgress, false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Open Analytics", pendingIntent)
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
        medianAmount: Double?,
        currency: String
    ) {
        val effectiveMedian = medianAmount?.takeIf { it > 0.0 } ?: com.example.engine.SpendLedger.DEFAULT_MEDIAN_FALLBACK
        val isAnomaly = expense.amount >= com.example.engine.SpendLedger.highValueAlertThreshold(effectiveMedian)
        if (!isAnomaly) return

        val alertPrefs = context.getSharedPreferences("spend_tracker_anomaly_alerts", Context.MODE_PRIVATE)
        val alertKey = "anomaly_${expense.id}"
        if (alertPrefs.getBoolean(alertKey, false)) return

        if (!canDeliverAlerts(context)) return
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
        val baseline = if (medianAmount == null || medianAmount <= 0.0) "Default baseline $medianFmt" else "Median $medianFmt"
        val multiplier = String.format(Locale.getDefault(), "%.1f", expense.amount / effectiveMedian)
        val title = "$amountFmt (${multiplier}×)"

        val date = datePrefix(expense.timestamp)
        val notification = applyPrivateVisibility(context, NotificationCompat.Builder(context, CHANNEL_ALERTS))
            .setSmallIcon(R.drawable.ic_stat_rupee)
            .setColor(COLOR_ROSE)
            .setSubText("Spike alerts")
            .setContentTitle(title)
            .setContentText(date + "${expense.merchantOrRecipient} · $baseline")
            .setStyle(
                NotificationCompat.InboxStyle()
                    .setBigContentTitle(title)
                    .addLine(date + "Merchant: ${expense.merchantOrRecipient} · $amountFmt")
                    .addLine("$baseline / debit")
                    .addLine("Ratio: ${multiplier}× baseline")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "View charge", pendingIntent)
            .build()

        manager.notify(notifId, notification)
        recordAlertKey(alertPrefs, alertKey)
    }
}
