package com.example

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.ExpenseEntity
import com.example.engine.PredictedRecurringBill
import com.example.service.LiveExpenditureNotificationService
import com.example.service.SpendAlertManager
import com.example.service.WeeklySpendDigestWorker
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationRoutingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
    private val notifications = app.getSystemService(NotificationManager::class.java)

    @Test
    fun spikeOpensTheExactTransactionAndReplacesAnOpenCategorySheet() {
        grantNotifications()
        val categoryTarget = ExpenseEntity(id = uniqueId(), amount = 450.0, merchantOrRecipient = "Category target")
        val spike = ExpenseEntity(id = categoryTarget.id + 1, amount = 4000.0, merchantOrRecipient = "Spike target")
        runBlocking { app.repository.insertExpenses(listOf(categoryTarget, spike)) }
        try {
            SpendAlertManager.notifyUnrecognizedSpend(app, categoryTarget.id, categoryTarget.merchantOrRecipient, categoryTarget.amount, "₹")
            SpendAlertManager.checkAndNotifyHighValueAnomaly(app, spike, 500.0, "₹")
            launchLedger()
            notification("Tag").contentIntent.send()
            awaitText("Assign Category")

            sharedTap("Spike", "Inspect").send()
            awaitText("History")
            assertFalse(hasText("Assign Category"))
            assertTrue(hasText("Spike target"))
        } finally {
            notifications.cancelAll()
            runBlocking { app.repository.deleteExpenses(listOf(categoryTarget.id, spike.id)) }
        }
    }

    @Test
    fun alertsOpenTheirSpecificSheetsAndCategoryButtonsAssignDirectly() {
        grantNotifications()
        val id = uniqueId()
        val target = ExpenseEntity(id = id, amount = 500.0, merchantOrRecipient = "Test routing $id")
        val duplicate = target.copy(id = id + 1, amount = 510.0, portableId = "duplicate-$id")
        runBlocking { app.repository.insertExpenses(listOf(target, duplicate)) }
        try {
            launchLedger()
            SpendAlertManager.notifyUnrecognizedSpend(app, id, target.merchantOrRecipient, target.amount, "₹")
            val categoryActions = notification("Tag").actions.associateBy { it.title.toString() }
            assertEquals(setOf("Dining", "Groceries", "Shopping"), categoryActions.keys)
            for ((button, category) in mapOf("Dining" to "Food & Dining", "Groceries" to "Groceries", "Shopping" to "Shopping")) {
                categoryActions.getValue(button).actionIntent.send()
                await("category $category") {
                    runBlocking { app.repository.getExpensesByIds(listOf(id)).single().category == category }
                }
                assertFalse(hasText("Assign Category"))
            }

            SpendAlertManager.notifyUnidentifiedInstrument(app, id, target.merchantOrRecipient, target.amount, "₹")
            sharedTap("Instrument", "Configure").send()
            awaitText("Configure Instrument")

            SpendAlertManager.notifyUnknownTransfer(app, id, target.amount, "₹", "XX3391")
            sharedTap("Transfer", "Identify").send()
            awaitText("Identify Unknown Transfer")
            assertFalse(hasText("Configure Instrument"))

            SpendAlertManager.checkAndNotifyPossibleDuplicateSpend(app, target, listOf(duplicate), "₹")
            sharedTap("Duplicate", "Audit Spends").send()
            awaitText("Possible Duplicate Spends")
            assertFalse(hasText("Identify Unknown Transfer"))

            val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
            SpendAlertManager.checkAndNotifyUpcomingBills(
                app,
                listOf(PredictedRecurringBill(
                    merchant = target.merchantOrRecipient, expectedAmount = target.amount, currency = "₹", category = "Bills",
                    typicalDayOfMonth = day, isPaidThisMonth = false, lastPaidTimestamp = target.timestamp, expenseId = id
                )),
                "₹"
            )
            sharedTap("Bill Due", "View Bills").send()
            awaitText("Subscription & Bill Radar")
            assertFalse(hasText("Possible Duplicate Spends"))
        } finally {
            notifications.cancelAll()
            runBlocking {
                app.repository.deleteExpenses(listOf(id, duplicate.id))
                app.repository.getAllMerchantRulesSync()
                    .filter { it.merchantPattern.contains(id.toString()) }
                    .forEach { app.repository.deleteMerchantRule(it.id) }
            }
        }
    }

    @Test
    fun categoryAlertOpensLedgerInTheAlertedMonthWithOnlyThatCategory() {
        grantNotifications()
        val pastMonth = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val matching = ExpenseEntity(
            id = uniqueId(),
            amount = 100.0,
            category = "Shopping",
            merchantOrRecipient = "Matching routing test",
            timestamp = pastMonth.timeInMillis
        )
        val other = matching.copy(
            id = matching.id + 1,
            amount = 101.0,
            category = "Groceries",
            merchantOrRecipient = "Excluded routing test",
            timestamp = matching.timestamp + 1,
            portableId = "other-${matching.id}"
        )
        runBlocking { app.repository.insertExpenses(listOf(matching, other)) }
        try {
            assertEquals(2, runBlocking { app.repository.getExpensesByIds(listOf(matching.id, other.id)).size })
            launchLedger()
            SpendAlertManager.checkAndNotifyCategoryLimit(app, "Shopping", 85.0, 100.0, "₹", matching.monthKey)
            val review = sharedTap("80% Limit", "Review")
            SpendAlertManager.checkAndNotifyCategoryLimit(app, "Shopping", 100.0, 100.0, "₹", matching.monthKey)
            val inspect = sharedTap("Overshot", "Inspect")
            assertEquals(review, inspect)
            inspect.send()

            awaitText(ExpenseEntity.formatMonthDisplay(matching.monthKey))
            await(matching.merchantOrRecipient) {
                if (hasText(matching.merchantOrRecipient)) {
                    true
                } else {
                    scrollLedger()
                    false
                }
            }
            assertFalse(hasText(other.merchantOrRecipient))
        } finally {
            notifications.cancelAll()
            runBlocking { app.repository.deleteExpenses(listOf(matching.id, other.id)) }
        }
    }

    @Test
    fun digestAndLiveBarOpenAnalyticsLedgerAndAddSpend() {
        grantNotifications()
        val wasDigestEnabled = app.preferences.isWeeklyDigestEnabled
        val wasLiveEnabled = app.preferences.isPersistentNotificationEnabled
        try {
            launchLedger()
            app.preferences.isWeeklyDigestEnabled = true
            val request = OneTimeWorkRequestBuilder<WeeklySpendDigestWorker>().build()
            val work = WorkManager.getInstance(app)
            work.enqueue(request).result.get(10, TimeUnit.SECONDS)
            sharedTap("Digest", "Analytics").send()
            awaitText("12-Month Spend")

            app.preferences.isPersistentNotificationEnabled = true
            runBlocking { LiveExpenditureNotificationService.refreshNotification(app) }
            val liveBar = notification("Live HUD")
            val openLedger = liveBar.actions.single { it.title == "Open Ledger" }.actionIntent
            assertEquals(liveBar.contentIntent, openLedger)
            openLedger.send()
            await("Ledger instead of Analytics") { hasText("Ledger") && !hasText("12-Month Spend") }

            liveBar.actions.single { it.title == "Add Spend" }.actionIntent.send()
            awaitText("Log a manual spend, transfer, or card bill")
        } finally {
            app.preferences.isWeeklyDigestEnabled = wasDigestEnabled
            app.preferences.isPersistentNotificationEnabled = wasLiveEnabled
            notifications.cancelAll()
        }
    }

    @Test
    fun velocityAlertOpensAnalytics() {
        val day = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        assumeTrue("Velocity alerts start on day four", day >= 4)
        grantNotifications()
        val prefs = app.getSharedPreferences("spend_tracker_velocity_alerts", Context.MODE_PRIVATE)
        val key = "last_alert_day_${ExpenseEntity.formatMonthKey(System.currentTimeMillis())}"
        val previous = prefs.getInt(key, 0)
        try {
            prefs.edit().remove(key).apply()
            launchLedger()
            SpendAlertManager.checkAndNotifySpendVelocity(app, 10_000.0, 1000.0, "₹")
            sharedTap("Velocity", "View Velocity").send()
            awaitText("12-Month Spend")
        } finally {
            if (previous > 0) prefs.edit().putInt(key, previous).apply() else prefs.edit().remove(key).apply()
            notifications.cancelAll()
        }
    }

    private fun sharedTap(label: String, action: String): PendingIntent {
        val notification = notification(label)
        val intent = notification.actions.single { it.title == action }.actionIntent
        assertEquals(notification.contentIntent, intent)
        return intent
    }

    private fun launchLedger() {
        instrumentation.startActivitySync(
            Intent.makeMainActivity(ComponentName(app, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        awaitText("Ledger")
    }

    private fun notification(label: String): Notification {
        var match: Notification? = null
        await("notification '$label'") {
            match = notifications.activeNotifications.singleOrNull {
                it.notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() == label
            }?.notification
            match != null
        }
        return checkNotNull(match)
    }

    private fun awaitText(text: String) = await("visible text '$text'") { hasText(text) }

    private fun hasText(text: String): Boolean = walkWindow(automation.rootInActiveWindow) { node ->
        node.isVisibleToUser && (node.text?.contains(text) == true || node.contentDescription?.contains(text) == true)
    }

    private fun scrollLedger() = walkWindow(automation.rootInActiveWindow) { node ->
        val down = AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN
        down in node.actionList && node.performAction(down.id)
    }

    private fun walkWindow(node: AccessibilityNodeInfo?, match: (AccessibilityNodeInfo) -> Boolean): Boolean =
        node != null && (match(node) || (0 until node.childCount).any { walkWindow(node.getChild(it), match) })

    private fun await(description: String, check: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        do {
            if (check()) return
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        error("Timed out waiting for $description")
    }

    private fun grantNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            automation.grantRuntimePermission(
                app.packageName,
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
        notifications.cancelAll()
    }

    private fun uniqueId() = System.currentTimeMillis()
}
