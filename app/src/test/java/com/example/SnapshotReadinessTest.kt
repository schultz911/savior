package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.security.SnapshotSecretStore
import com.example.util.DatabaseBackupHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SnapshotReadinessTest {
    @Test fun localSecretIsRandomWrappedAndStableWithoutPlaintextStorage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val key = SecretKeySpec(ByteArray(32) { 7 }, "AES")
        val name = "snapshot-test-" + java.util.UUID.randomUUID()
        val store = SnapshotSecretStore(context, { key }, name)
        val secret = store.readOrCreate(true)
        assertEquals(secret, SnapshotSecretStore(context, { key }, name).readOrCreate(false))
        val wrapped = context.getSharedPreferences(name, 0).getString("wrapped", null)!!
        assertFalse(wrapped.contains(secret))
        assertNotEquals(secret, SnapshotSecretStore(context, { key }, name + "-other").readOrCreate(true))
        val lostKey = SnapshotSecretStore(context, { error("key missing") }, name)
        assertTrue(runCatching { lostKey.readOrCreate(false) }.isFailure)
        assertEquals(wrapped, context.getSharedPreferences(name, 0).getString("wrapped", null))
        assertTrue(runCatching { SnapshotSecretStore(context, { key }, name + "-missing").readOrCreate(false) }.isFailure)
    }

    @Test fun legacySnapshotRestoresWithoutPreservingInboxIdentityOrChangingFile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dir = DatabaseBackupHelper.getSnapshotsDirectory(context)
        try {
            val dao = db.expenseDao()
            val prefs = ExpensePreferences(context)
            dao.insertExpense(ExpenseEntity(smsId = 33, amount = 733.0, merchantOrRecipient = "Legacy café", timestamp = 1725700000000L))
            val legacy = File(dir, "savior_snapshot_legacy.savior")
            legacy.outputStream().use { DatabaseBackupHelper.createEncryptedBackup(dao, prefs, "legacy", it).getOrThrow() }
            val original = legacy.readBytes()
            dao.clearAll()
            assertTrue(DatabaseBackupHelper.restoreLatestLocalSnapshot(context, dao, prefs, null, "wrong").isFailure)
            assertTrue(dao.getAllExpensesSync().isEmpty())
            val restored = DatabaseBackupHelper.restoreLatestLocalSnapshot(context, dao, prefs, null, "legacy").getOrThrow()
            assertEquals(1, restored.transactionCount)
            assertEquals("Legacy café", dao.getAllExpensesSync().single().merchantOrRecipient)
            assertTrue(dao.getAllExpensesSync().single().smsId < 0)
            assertArrayEquals(original, legacy.readBytes())
        } finally { db.close(); File(dir, "savior_snapshot_legacy.savior").delete() }
    }
}
