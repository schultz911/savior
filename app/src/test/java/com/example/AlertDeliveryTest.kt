package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.example.data.ExpenseEntity
import com.example.engine.PredictedRecurringBill
import com.example.service.ExpenseProcessingHelper
import com.example.service.SpendAlertManager
import com.example.service.WeeklySpendDigestWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlertDeliveryTest {
    @Test fun overlappingRefreshesPostEachBillOnlyOnce() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val reads = AtomicInteger()
        val writes = AtomicInteger()
        val firstReads = CyclicBarrier(2)
        val context = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val prefs = super.getSharedPreferences(name, mode)
                if (name != "spend_tracker_recurring_alerts") return prefs
                return object : SharedPreferences by prefs {
                    override fun getBoolean(key: String?, defValue: Boolean): Boolean {
                        val result = prefs.getBoolean(key, defValue)
                        // Both renderers see an unmarked reminder before either can post.
                        if (reads.incrementAndGet() <= 2) firstReads.await(5, TimeUnit.SECONDS)
                        return result
                    }

                    override fun edit(): SharedPreferences.Editor {
                        writes.incrementAndGet()
                        return prefs.edit()
                    }
                }
            }
        }
        val bill = PredictedRecurringBill(merchant = "Power", expectedAmount = 850.0, currency = "₹",
            category = "Utilities", typicalDayOfMonth = Calendar.getInstance().get(Calendar.DAY_OF_MONTH),
            isPaidThisMonth = false, lastPaidTimestamp = 0, expenseId = 1)
        fun refresh(item: PredictedRecurringBill) =
            SpendAlertManager.checkAndNotifyUpcomingBills(context, listOf(item), "₹")

        shadowOf(manager).setNotificationsEnabled(false)
        refresh(bill)
        assertEquals(0, writes.get())
        shadowOf(manager).setNotificationsEnabled(true)
        val pool = Executors.newFixedThreadPool(2)
        try {
            List(2) { pool.submit { refresh(bill) } }.forEach { it.get(10, TimeUnit.SECONDS) }
            assertEquals(1, writes.get())
            manager.cancelAll()
            refresh(bill)
            assertEquals(0, manager.activeNotifications.size)
            refresh(bill.copy(expenseId = 2))
            assertEquals(1, manager.activeNotifications.size)
        } finally {
            pool.shutdownNow()
        }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    @Test fun firstDigestIsEligibleAtTheCalculatedSundayDelay() {
        val delay = WeeklySpendDigestWorker.calculateInitialDelayToSundayEvening()
        val spec = WeeklySpendDigestWorker.request(delay).workSpec
        spec.lastEnqueueTime = 1000L
        assertEquals(1000L + delay, spec.calculateNextRunTime())
        assertEquals(TimeUnit.DAYS.toMillis(7), spec.intervalDuration)
    }

    @Test fun blockedAndChangedLimitsRemainEligibleButPostedWarningsDoNotRepeat() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dao = app.database.expenseDao()
        val row = ExpenseEntity(category = "Books", amount = 81.0, currency = app.preferences.currency)
        val id = dao.insertExpense(row)
        app.preferences.setCategoryLimit("Books", 100.0)
        suspend fun check(count: Int) {
            manager.cancelAll()
            ExpenseProcessingHelper.checkCategoryLimitAlert(app, row)
            assertEquals(count, manager.activeNotifications.count { it.tag == "books" })
        }
        shadowOf(manager).setNotificationsEnabled(false)
        check(0)
        shadowOf(manager).setNotificationsEnabled(true)
        check(1)
        check(0)
        app.preferences.setCategoryLimit("Books", 200.0)
        dao.replaceExpense(row.copy(id = id, amount = 162.0))
        check(1)
    }

    @Test fun remainingLimitUsesTheDisplayedSpend() {
        val app = RuntimeEnvironment.getApplication()
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(manager).setNotificationsEnabled(true)
        com.example.service.SpendAlertManager.checkAndNotifyCategoryLimit(app, "Books", 2000.005, 2000.01, "₹")
        val alert = manager.activeNotifications.single { it.tag == "books" }.notification
        val remaining = com.example.util.Formatters.formatCurrency(0.01, "₹")
        assertEquals(">99% used · $remaining left this month", alert.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
    }

    @Test fun billDaysStayInRecordedMonthsWhenTimeZoneChanges() {
        val original = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
            for ((instant, month, day) in listOf(
                Triple("2026-04-30T18:45:00Z", "2026-05", 1),
                Triple("2024-03-01T01:00:00Z", "2024-02", 29)
            )) {
                val payment = ExpenseEntity(amount = 500.0, isRecurring = true, monthKey = month,
                    timestamp = java.time.Instant.parse(instant).toEpochMilli())
                for (selected in listOf(month, "2026-06")) {
                    val bill = com.example.engine.RecurringDetectionEngine.detectRecurringBills(listOf(payment), selected).single()
                    assertEquals(day, bill.typicalDayOfMonth)
                }
            }
        } finally { java.util.TimeZone.setDefault(original) }
    }

    @Test fun registrationAlertsDistinguishBanksAndAccountTypes() {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(manager).setNotificationsEnabled(true)
        manager.cancelAll()
        fun post(id: Long, sender: String, account: String) =
            com.example.service.SpendAlertManager.notifyUnidentifiedInstrument(
                app, id, "Metro", 100.0, "₹", "1234", account, sender = sender)
        post(1, "VM-HDFCBK", "Card")
        post(2, "VM-HDFCBK", "Card")
        post(3, "VM-SBICRD", "Card")
        post(4, "VM-SBIINB", "A/c")
        assertEquals(3, manager.activeNotifications.size)
        post(5, "", "Card")
        post(6, "", "Card")
        assertEquals(5, manager.activeNotifications.size)
    }

    @Test fun conversionBatchChecksOnlyTheFinalLimitTier() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SpendTrackerApplication
        val dao = app.database.expenseDao()
        val currency = app.preferences.currency
        val row = ExpenseEntity(amount = 0.0, sourceAmount = 81.0, sourceCurrency = currency,
            currency = currency, category = "Books", sourceRefundedAmount = 0.0)
        app.preferences.setCategoryLimit("Books", 100.0)
        dao.insertExpense(row)
        dao.insertExpense(row.copy(portableId = "other", smsId = 2, category = "books"))
        com.example.data.ExchangeRates(app).refresh(dao, app.preferences)
        val flags = app.getSharedPreferences("savior_spend_alerts", 0)
        val prefix = "cat_${row.monthKey}_books_${currency}_100.0_"
        assertEquals(setOf(prefix + "100"), flags.all.keys.filter { it.startsWith(prefix) }.toSet())
    }
}
