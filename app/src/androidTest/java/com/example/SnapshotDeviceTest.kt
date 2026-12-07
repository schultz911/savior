package com.example

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.security.SnapshotSecretStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

/** Must run on Android: verifies the real non-exportable key, not the JVM crypto substitute. */
@RunWith(AndroidJUnit4::class)
class SnapshotDeviceTest {
    @Test fun deviceKeyPersistsAndCannotBeExported() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "snapshot-device-test-" + java.util.UUID.randomUUID()
        try {
            val secret = SnapshotSecretStore(context, preferencesName = name).readOrCreate(true)
            assertEquals(secret, SnapshotSecretStore(context, preferencesName = name).readOrCreate(false))
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            assertNull(store.getKey("savio.local.snapshots.v1", null).encoded)
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun damagedNewestSnapshotFallsBackToOlderCopy() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.AppDatabase::class.java).build()
        val dao = db.expenseDao()
        val prefs = com.example.data.ExpensePreferences(context)
        val backup = com.example.util.DatabaseBackupHelper
        var older: java.io.File? = null
        var damaged: java.io.File? = null
        try {
            dao.insertExpense(com.example.data.ExpenseEntity(amount = 450.0, merchantOrRecipient = "Snapshot test"))
            val valid = backup.createLocalRollingSnapshot(context, dao, prefs, null).getOrThrow()
            older = valid
            damaged = java.io.File(valid.parentFile, "savior_snapshot_device_damaged.savior").apply {
                writeText("damaged")
                setLastModified(valid.lastModified() + 2_000L)
            }
            dao.clearAll()
            val restored = backup.restoreLatestLocalSnapshot(context, dao, prefs, null).getOrThrow()
            assertEquals(valid.lastModified(), restored.timestamp)
            assertEquals("Snapshot test", dao.getAllExpensesSync().single().merchantOrRecipient)
        } finally {
            older?.delete()
            damaged?.delete()
            db.close()
        }
    }

}
