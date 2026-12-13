package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ExpenseEntity::class, MerchantRuleEntity::class, InstrumentRuleEntity::class, LedgerDeletion::class, VaultAlias::class, PendingRestore::class], version = AppDatabase.VERSION, exportSchema = true)
@TypeConverters(ExpenseTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun expenseDao(): ExpenseDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun instrumentRuleDao(): InstrumentRuleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN isRecurring INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN refundedAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE expenses ADD COLUMN isReversal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS merchant_rules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        merchantPattern TEXT NOT NULL,
                        assignedCategory TEXT NOT NULL,
                        normalizedAlias TEXT NOT NULL,
                        isRegex INTEGER NOT NULL DEFAULT 0,
                        createdAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_merchant_rules_merchantPattern ON merchant_rules(merchantPattern)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN isExcluded INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_smsId ON expenses(smsId)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN originalMerchant TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE expenses SET originalMerchant = merchantOrRecipient WHERE originalMerchant = '' OR originalMerchant IS NULL")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS instrument_rules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        bankName TEXT NOT NULL,
                        cardOrAccountName TEXT NOT NULL,
                        last4 TEXT NOT NULL,
                        markers TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_instrument_rules_last4 ON instrument_rules(last4)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceAmount REAL")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceCurrency TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN sourceRefundedAmount REAL")
                db.execSQL("DROP INDEX IF EXISTS index_expenses_sender_timestamp_amount")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_expenses_sender_timestamp_amount_smsId ON expenses(sender, timestamp, amount, smsId)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Earlier versions did not record which rows the user edited.
                db.execSQL("ALTER TABLE expenses ADD COLUMN isUserEdited INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS ledger_deletions (`key` TEXT NOT NULL PRIMARY KEY, month TEXT NOT NULL, changedAt INTEGER NOT NULL, deleted INTEGER NOT NULL, smsFingerprint TEXT NOT NULL, smsTimestamp INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ledger_deletions_smsFingerprint ON ledger_deletions (smsFingerprint)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN portableId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE expenses ADD COLUMN refundPurchaseId TEXT")
                db.execSQL("UPDATE expenses SET portableId = lower(hex(randomblob(16)))")
                db.execSQL("CREATE UNIQUE INDEX index_expenses_portableId ON expenses(portableId)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN reconciledBillId TEXT")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS vault_aliases (remoteId TEXT NOT NULL PRIMARY KEY, localId TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS pending_restore (id INTEGER NOT NULL PRIMARY KEY, currency TEXT, salary REAL, budget REAL, savings REAL, blacklist TEXT NOT NULL, limits TEXT NOT NULL)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_refundPurchaseId ON expenses(refundPurchaseId)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_expenses_monthKey")
                db.execSQL("CREATE INDEX index_expenses_monthKey_timestamp ON expenses(monthKey, timestamp)")
                db.execSQL("CREATE INDEX index_expenses_isRecurring_timestamp ON expenses(isRecurring, timestamp)")
            }
        }

        internal const val VERSION = 15
        internal val MIGRATIONS = listOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
            MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
            MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15
        )

        fun getDatabase(context: Context): AppDatabase {
            val dbFile = context.getDatabasePath("spend_tracker_database")
            val existing = INSTANCE
            if (existing != null && existing.isOpen && dbFile.exists()) {
                return existing
            }
            return synchronized(this) {
                val current = INSTANCE
                if (current != null && current.isOpen && dbFile.exists()) {
                    current
                } else {
                    try {
                        current?.close()
                    } catch (_: Exception) {}
                    dbFile.parentFile?.mkdirs()
                    val instance = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        "spend_tracker_database"
                    )
                        .addMigrations(*MIGRATIONS.toTypedArray())
                        .build()
                    INSTANCE = instance
                    instance
                }
            }
        }

    }
}
