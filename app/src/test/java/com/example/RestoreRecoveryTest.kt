package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ExpensePreferences
import com.example.data.PendingRestore
import com.example.data.finishPendingRestore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestoreRecoveryTest {
    @Test fun onlyCommittedLedgerChangesReplaySettings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ExpensePreferences(context)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.expenseDao()
            val settings = PendingRestore("USD", 120.0, 80.0, 40.0, """["Metro"]""", """{"Books":25}""")
            val original = prefs.vaultSettings()
            try {
                dao.restoreVaultRows {
                    dao.stageRestore(settings)
                    prefs.markRestorePending()
                    throw IllegalArgumentException("rollback")
                }
                fail("Expected rollback")
            } catch (_: IllegalArgumentException) {}
            prefs.finishPendingRestore(dao)
            assertEquals(original, prefs.vaultSettings())
            dao.restoreVaultRows {
                dao.stageRestore(settings)
                prefs.markRestorePending()
                emptyList()
            }
            val restarted = ExpensePreferences(context)
            assertTrue(restarted.restorePending)
            restarted.finishPendingRestore(dao)
            assertFalse(restarted.restorePending)
            assertNull(dao.pendingRestore())
            assertEquals(120.0, restarted.monthlySalary, 0.0)
            assertTrue("Metro" in restarted.getBlacklistedMerchants())
            assertEquals(25.0, restarted.getCategoryLimit("books"), 0.0)
            restarted.setCategoryLimits(mapOf(" books " to 50.0, "Travel" to 20.0))
            restarted.finishPendingRestore(dao)
            assertEquals(50.0, restarted.getCategoryLimit("Books"), 0.0)
            assertEquals(20.0, restarted.getCategoryLimit("travel"), 0.0)
        } finally { db.close() }
    }
}
