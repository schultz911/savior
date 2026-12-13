package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SchemaMigrationTest {
    @Test fun exportedDatabasesUpgradeThroughRoomWithRowsAndRefundIndex() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (version in 7 until AppDatabase.VERSION) {
            val name = "upgrade-$version.db"
            context.deleteDatabase(name)
            val schema = JSONObject(File("schemas/com.example.data.AppDatabase/$version.json").readText())
                .getJSONObject("database")
            context.openOrCreateDatabase(name, 0, null).use { db ->
                val tables = schema.getJSONArray("entities")
                for (i in 0 until tables.length()) {
                    val table = tables.getJSONObject(i)
                    fun create(definition: JSONObject) = db.execSQL(definition.getString("createSql")
                        .replace("\${TABLE_NAME}", table.getString("tableName")))
                    create(table)
                    val indexes = table.optJSONArray("indices") ?: continue
                    for (j in 0 until indexes.length()) create(indexes.getJSONObject(j))
                }
                db.execSQL("""INSERT INTO expenses
                    (smsId,amount,currency,type,merchantOrRecipient,accountInfo,category,rawBody,sender,timestamp,monthKey)
                    VALUES (42,123.45,'INR','MERCHANT','Cafe','','Food','Test','Bank',100,'1970-01')""")
                db.version = version
            }
            val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*AppDatabase.MIGRATIONS.toTypedArray()).build()
            try {
                val db = room.openHelper.writableDatabase
                assertEquals(AppDatabase.VERSION, db.version)
                db.query("SELECT amount FROM expenses WHERE smsId=42").use {
                    assertTrue(it.moveToFirst())
                    assertEquals(123.45, it.getDouble(0), 0.0)
                }
                fun checkIndex(query: String, index: String) {
                    db.query("EXPLAIN QUERY PLAN SELECT * FROM expenses WHERE $query").use { cursor ->
                        val plan = buildList { while (cursor.moveToNext()) add(cursor.getString(3)) }
                        assertTrue(plan.toString(), plan.any { "SEARCH" in it && index in it })
                        assertTrue(plan.toString(), plan.none { "TEMP B-TREE" in it })
                    }
                }
                checkIndex("refundPurchaseId='p'", "index_expenses_refundPurchaseId")
                checkIndex("monthKey='1970-01' ORDER BY timestamp DESC", "index_expenses_monthKey_timestamp")
                checkIndex("isRecurring=1 ORDER BY timestamp DESC", "index_expenses_isRecurring_timestamp")
            } finally {
                room.close()
            }
            context.deleteDatabase(name)
        }
    }
}
