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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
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
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationRoutingTest {
    @get:org.junit.Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
    private val notifications = app.getSystemService(NotificationManager::class.java)

    @Test
    fun incomingAndDueWorkersFinishWithExpectedResults() {
        val manager = WorkManager.getInstance(app)
        fun verify(request: androidx.work.OneTimeWorkRequest, expected: androidx.work.WorkInfo.State) {
            manager.enqueue(request).result.get(10, TimeUnit.SECONDS)
            await("worker completion") {
                manager.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS)?.state == expected
            }
        }
        verify(OneTimeWorkRequestBuilder<com.example.receiver.IncomingSmsWorker>().build(),
            androidx.work.WorkInfo.State.FAILED)
        verify(OneTimeWorkRequestBuilder<com.example.service.DueTransactionWorker>().build(),
            androidx.work.WorkInfo.State.SUCCEEDED)
    }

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

            sharedTap("Spike alerts", "View charge").send()
            awaitText("History")
            assertFalse(hasText("Assign Category"))
            assertTrue(hasText("Spike target"))
        } finally {
            notifications.cancelAll()
            runBlocking { app.repository.deleteExpenses(listOf(categoryTarget.id, spike.id)) }
        }
    }

    @Test
    fun categoryShortcutDismissesAnAlertForANowHiddenMerchant() {
        grantNotifications()
        val id = uniqueId()
        val target = ExpenseEntity(id = id, amount = 500.0, merchantOrRecipient = "Hidden $id", category = "Uncategorized")
        runBlocking { app.repository.insertExpenses(listOf(target)) }
        try {
            SpendAlertManager.notifyUnrecognizedSpend(app, id, target.merchantOrRecipient, target.amount, "₹")
            val shortcut = notification("Tag").actions.first().actionIntent
            app.preferences.blacklistMerchant(target.merchantOrRecipient)
            shortcut.send()
            await("stale notification dismissed") {
                notifications.activeNotifications.none { it.id == ("unrecognized_$id".hashCode() and Int.MAX_VALUE) }
            }
            runBlocking {
                assertEquals(target.category, app.database.expenseDao().getExpenseById(id)!!.category)
                assertTrue(app.repository.getAllMerchantRulesSync().none { it.merchantPattern == target.merchantOrRecipient })
            }
        } finally {
            app.preferences.unblacklistMerchant(target.merchantOrRecipient)
            runBlocking { app.repository.deleteExpenses(listOf(id)) }
        }
    }

    @Test
    fun alertsOpenTheirSpecificSheetsAndCategoryButtonsAssignDirectly() {
        grantNotifications()
        val id = uniqueId()
        val target = ExpenseEntity(id = id, amount = 500.0, merchantOrRecipient = "Test routing $id", category = "Uncategorized")
        val duplicate = target.copy(id = id + 1, amount = 510.0, portableId = "duplicate-$id")
        runBlocking { app.repository.insertExpenses(listOf(target, duplicate)) }
        try {
            launchLedger()
            fun freshActions(): Map<String, android.app.Notification.Action> {
                runBlocking { app.database.expenseDao().updateCategoryAndType(id, target.category, target.type) }
                SpendAlertManager.notifyUnrecognizedSpend(app, id, target.merchantOrRecipient, target.amount, "₹")
                return notification("Tag").actions.associateBy { it.title.toString() }
            }
            val stale = freshActions().getValue("Dining").actionIntent
            runBlocking { app.database.expenseDao().updateCategoryAndType(id, "Self", com.example.data.ExpenseType.SELF) }
            stale.send()
            await("edited transaction alert dismissed") {
                notifications.activeNotifications.none { it.id == ("unrecognized_$id".hashCode() and Int.MAX_VALUE) }
            }
            runBlocking {
                assertEquals("Self", app.database.expenseDao().getExpenseById(id)!!.category)
                assertTrue(app.repository.getAllMerchantRulesSync().none { it.merchantPattern == target.merchantOrRecipient })
            }
            for ((button, category) in mapOf("Dining" to "Food & Dining", "Groceries" to "Groceries", "Shopping" to "Shopping")) {
                val categoryActions = freshActions()
                assertEquals(setOf("Dining", "Groceries", "Shopping"), categoryActions.keys)
                categoryActions.getValue(button).actionIntent.send()
                await("category $category") {
                    runBlocking { app.repository.getExpensesByIds(listOf(id)).single().category == category }
                }
                assertFalse(hasText("Assign Category"))
                if (button == "Dining") {
                    freshActions().getValue("Groceries").actionIntent.send()
                    val review = notification("Review rule")
                    org.junit.Assert.assertNotNull(review.contentIntent)
                    assertEquals(target.category, runBlocking { app.repository.getExpensesByIds(listOf(id)).single().category })
                }
                // Each shortcut can still assign directly when no rule would be overwritten.
                runBlocking {
                    app.repository.getAllMerchantRulesSync()
                        .filter { it.merchantPattern == target.merchantOrRecipient }
                        .forEach { app.repository.deleteMerchantRule(it.id) }
                }
            }

            SpendAlertManager.notifyUnidentifiedInstrument(app, id, target.merchantOrRecipient, target.amount, "₹")
            sharedTap("Instrument", "Set up instrument").send()
            awaitText("Configure Instrument")

            SpendAlertManager.notifyUnknownTransfer(app, id, target.amount, "₹", "XX3391")
            sharedTap("Transfer", "Identify transfer").send()
            awaitText("Identify Unknown Transfer")
            assertFalse(hasText("Configure Instrument"))

            SpendAlertManager.checkAndNotifyPossibleDuplicateSpend(app, target, listOf(duplicate), "₹")
            sharedTap("Duplicate", "Review charges").send()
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
            sharedTap("Bill Due", "View bills").send()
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
            val review = sharedTap("80% Limit", "View category")
            SpendAlertManager.checkAndNotifyCategoryLimit(app, "Shopping", 100.0, 100.0, "₹", matching.monthKey)
            assertEquals(review, sharedTap("Limit reached", "View category"))
            SpendAlertManager.checkAndNotifyCategoryLimit(app, "Shopping", 100.01, 100.0, "₹", matching.monthKey)
            val inspect = sharedTap("Over limit", "View category")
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
            sharedTap("Digest", "Open Analytics").send()
            await("Analytics chart") { hasText("Monthly net spend") || hasText("Monthly savings and deficits") }

            app.preferences.isPersistentNotificationEnabled = true
            runBlocking { LiveExpenditureNotificationService.refreshNotification(app) }
            val liveBar = notification("Live bar")
            val openLedger = liveBar.actions.single { it.title == "Open Ledger" }.actionIntent
            assertEquals(liveBar.contentIntent, openLedger)
            openLedger.send()
            await("Ledger instead of Analytics") { hasText("Ledger") && !hasText("Monthly net spend") && !hasText("Monthly savings and deficits") }

            liveBar.actions.single { it.title == "Add spend" }.actionIntent.send()
            awaitText("Log a manual spend, transfer, or card bill")
            // Target the actual draft field even when the sheet handle shows a tooltip.
            val amount = compose.onNodeWithTag("manual_amount_input", useUnmergedTree = true)
            amount.performTextReplacement("345.67")
            amount.assertIsDisplayed().assertTextEquals("345.67")
            openLedger.send()
            awaitText("Discard unsaved changes?")
            compose.onNodeWithText("Keep editing").performClick()
            amount.assertIsDisplayed().assertTextEquals("345.67")
            openLedger.send()
            awaitText("Discard unsaved changes?")
            compose.onNodeWithText("Discard and open Ledger").performClick()
            await("return to Ledger after discarding") {
                hasText("Ledger") && !hasText("Discard unsaved changes?") && !hasText("345.67")
            }
            amount.assertDoesNotExist()

            compose.onNodeWithTag("open_manual_add_fab").performClick()
            compose.onNodeWithText("Parse SMS").performClick()
            awaitText("SMS message")
            compose.onNode(androidx.compose.ui.test.hasSetTextAction() and
                androidx.compose.ui.test.hasText("[Amount]", substring = true)).performTextReplacement("INR 123 spent at Metro")
            openLedger.send()
            awaitText("Discard unsaved changes?")
            compose.onNodeWithText("Keep editing").performClick()
            compose.onNodeWithText("INR 123 spent at Metro").assertIsDisplayed()
            openLedger.send()
            awaitText("Discard unsaved changes?")
            compose.onNodeWithText("Discard and open Ledger").performClick()
            await("close SMS before opening Ledger") { hasText("Ledger") && !hasText("Parse SMS") }
            compose.onNodeWithText("INR 123 spent at Metro").assertDoesNotExist()
        } finally {
            app.preferences.isWeeklyDigestEnabled = wasDigestEnabled
            app.preferences.isPersistentNotificationEnabled = wasLiveEnabled
            notifications.cancelAll()
        }
    }

    @Test
    fun velocityAlertOpensAnalytics() {
        val date = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 3) }
        grantNotifications()
        val prefs = app.getSharedPreferences("spend_tracker_velocity_alerts", Context.MODE_PRIVATE)
        val key = "last_alert_day_${ExpenseEntity.formatMonthKey(date.timeInMillis)}"
        val previous = prefs.getInt(key, 0)
        try {
            prefs.edit().remove(key).apply()
            launchLedger()
            SpendAlertManager.checkAndNotifySpendVelocity(app, 10_000.0, 1000.0, "₹", now = date.timeInMillis)
            assertEquals(0, prefs.getInt(key, 0))
            date.add(Calendar.DAY_OF_MONTH, 1)
            SpendAlertManager.checkAndNotifySpendVelocity(app, 10_000.0, 1000.0, "₹", now = date.timeInMillis)
            sharedTap("Budget pace alerts", "Open Analytics").send()
            await("Analytics chart") { hasText("Monthly net spend") || hasText("Monthly savings and deficits") }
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

    private var ledger: android.app.Activity? = null

    @org.junit.After
    fun closeLedger() {
        // Dispose the activity while this test's Compose clock is still installed.
        val activity = ledger ?: return
        instrumentation.runOnMainSync { activity.finish() }
        compose.waitUntil(timeoutMillis = 5_000) { activity.isDestroyed }
    }

    private fun launchLedger() {
        ledger = instrumentation.startActivitySync(
            Intent.makeMainActivity(ComponentName(app, MainActivity::class.java))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        // Advance through the launch overlay’s delayed dismissal on the Compose test clock.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1800)
        await("Savior in foreground") { automation.rootInActiveWindow?.packageName == app.packageName }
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

    private fun hasText(text: String): Boolean {
        // API 24 can lose the accessibility root while a dialog or keyboard closes.
        val root = automation.rootInActiveWindow
        if (root == null) {
            val matches = compose.onAllNodes(
                androidx.compose.ui.test.hasText(text, substring = true) or
                    androidx.compose.ui.test.hasContentDescription(text, substring = true)
            )
            return matches.fetchSemanticsNodes().indices.any { matches[it].isDisplayed() }
        }
        return walkWindow(root) { node ->
            node.isVisibleToUser && (node.text?.contains(text) == true || node.contentDescription?.contains(text) == true)
        }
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
            compose.waitForIdle()
            if (check()) return
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < deadline)
        val root = automation.rootInActiveWindow
        val focus = runCatching {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(
                automation.executeShellCommand("dumpsys window")
            ).bufferedReader().useLines { lines ->
                lines.firstOrNull { "mCurrentFocus=" in it }?.trim()
            }
        }.getOrNull()
        error("Timed out waiting for $description. Foreground package=${root?.packageName}, " +
            "window=${root?.windowId}, focus=${focus ?: "unavailable"}")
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
