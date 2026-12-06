package com.example

import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.data.AppDatabase
import com.example.service.ExpenseProcessingHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProductionAuditFixesTest {

    @Test
    fun roomMigrations1Through7ExecuteCleanlyOnRealSqliteAndPreserveRows() {
        val context = RuntimeEnvironment.getApplication()
        val dbName = "migration_verify_test_${System.nanoTime()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expenses (
                            id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            smsId INTEGER NOT NULL,
                            amount REAL NOT NULL,
                            currency TEXT NOT NULL,
                            type TEXT NOT NULL,
                            merchantOrRecipient TEXT NOT NULL,
                            accountInfo TEXT NOT NULL,
                            category TEXT NOT NULL,
                            rawBody TEXT NOT NULL,
                            sender TEXT NOT NULL,
                            timestamp INTEGER NOT NULL,
                            monthKey TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO expenses (
                            smsId, amount, currency, type, merchantOrRecipient,
                            accountInfo, category, rawBody, sender, timestamp, monthKey
                        ) VALUES (
                            101, 450.0, '₹', 'MERCHANT', 'Swiggy',
                            'Card XX4821', 'Food & Dining', 'Paid 450 at Swiggy',
                            'VM-HDFCBK', 1725408000000, '2024-09'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase
            val migrations = listOf(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7
            )
            for (migration in migrations) {
                migration.migrate(db)
            }

            // Verify v1 row survived with backfilled originalMerchant and defaults
            db.query("SELECT merchantOrRecipient, originalMerchant, isRecurring, refundedAmount, isExcluded FROM expenses WHERE smsId = 101").use { c ->
                assertTrue("Expected migrated v1 expense row", c.moveToFirst())
                assertEquals("Swiggy", c.getString(0))
                assertEquals("Swiggy", c.getString(1))
                assertEquals(0, c.getInt(2))
                assertEquals(0.0, c.getDouble(3), 0.001)
                assertEquals(0, c.getInt(4))
            }

            // Verify merchant_rules and instrument_rules tables exist and accept inserts
            db.execSQL("INSERT INTO merchant_rules (merchantPattern, assignedCategory, normalizedAlias, isRegex, createdAt) VALUES ('swiggy', 'Food & Dining', 'Swiggy', 0, 1)")
            db.execSQL("INSERT INTO instrument_rules (bankName, cardOrAccountName, last4, markers, createdAt) VALUES ('HDFC', 'Millennia', '4821', '', 1)")
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun deterministicLocalSmsDoesNotCallCloudAiFirst() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication
        // Configure an invalid API key; if Cloud AI were called first, it would attempt network I/O
        app.preferences.openRouterApiKey = "sk-or-test-local-first-check"
        try {
            val parsed = ExpenseProcessingHelper.processRawSms(
                context = context,
                rawText = "Debited Rs 450.00 on HDFC Card ending 4821 at SWIGGY BANGALORE on 04-Sep.",
                sender = "VM-HDFCBK",
                timestamp = System.currentTimeMillis(),
                smsId = 99887766L,
                isBatchSync = true
            )
            assertNotNull("Local deterministic parser must handle clear merchant SMS offline", parsed)
            assertEquals(450.0, parsed!!.amount, 0.01)
            assertEquals("Food & Dining", parsed.category)
        } finally {
            app.preferences.openRouterApiKey = ""
        }
    }
}
