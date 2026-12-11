package com.example

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.service.LiveExpenditureNotificationService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationReadinessTest {
    @Test fun rendersAnOngoingNotificationWithActionsWithoutStartingAService() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
        app.preferences.isPersistentNotificationEnabled = true
        app.preferences.monthlyBudget = 0.0
        LiveExpenditureNotificationService.refreshNotification(app)
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = manager.activeNotifications.single { it.id == LiveExpenditureNotificationService.NOTIFICATION_ID }.notification
        assertTrue(notification.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(2, notification.actions.size)
        assertNotNull(notification.contentIntent)
        assertNull(notification.getLargeIcon())
        assertEquals("Live HUD", notification.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString())
        val lines = notification.extras.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES)
            .orEmpty().map { it.toString() }
        assertTrue(lines.size >= 3)
        assertTrue("Burn pace: Unavailable" in lines)
        assertFalse(lines.any { "On track" in it })
        app.preferences.isPersistentNotificationEnabled = false
        LiveExpenditureNotificationService.refreshNotification(app)
        assertFalse(manager.activeNotifications.any { it.id == LiveExpenditureNotificationService.NOTIFICATION_ID })
    }

    @Test fun spendAlertManagerDispatchesIconFreeLedgerTickerAlerts() {
        val app = ApplicationProvider.getApplicationContext<SpendTrackerApplication>()
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancelAll()

        com.example.service.SpendAlertManager.notifyUnrecognizedSpend(app, 42L, "Cafe Noir", 1480.0, "₹")
        com.example.service.SpendAlertManager.checkAndNotifyCategoryLimit(app, "Shopping", 6890.0, 6000.0, "₹")
        com.example.service.SpendAlertManager.notifyUnidentifiedInstrument(app, 43L, "Swiggy", 640.0, "₹", "4821")
        com.example.service.SpendAlertManager.notifyUnknownTransfer(app, 44L, 5000.0, "₹", "XX3391")

        val posted = manager.activeNotifications.map { it.notification }
        assertTrue(posted.size >= 4)
        posted.forEach { n ->
            assertNull("Ledger Ticker must omit right-side large icon", n.getLargeIcon())
            val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
            val subText = n.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            assertTrue("Expected subText tag on '$title'", subText.isNotBlank())
            assertFalse("No emoji allowed in '$title'", listOf("⚠️", "⚡", "💳", "🔀", "🔍").any { title.contains(it) })
            assertTrue("Expected InboxStyle lines on '$title'", (n.extras.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES)?.size ?: 0) >= 3)
        }
    }

    @Test fun compatibilityServiceIsNotStickyAndStopsWhenAsked() {
        val controller = Robolectric.buildService(LiveExpenditureNotificationService::class.java).create()
        val service = controller.get()
        assertEquals(android.app.Service.START_NOT_STICKY,
            service.onStartCommand(Intent(service, LiveExpenditureNotificationService::class.java).setAction(LiveExpenditureNotificationService.ACTION_STOP), 0, 1))
        controller.destroy()
    }
}
