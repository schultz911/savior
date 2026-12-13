package com.example

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.example.data.ExpenseEntity
import com.example.data.ExpenseType
import com.example.security.AppSecurityManager
import com.example.service.ExpenseProcessingHelper
import com.example.service.SpendAlertManager
import com.example.sms.SmsParser
import com.example.util.DatabaseBackupHelper
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
class SecurityAuditFixesTest {

    @Test
    fun internalIntentTokenRejectsForgedExternalIntent() {
        val forged = Intent().apply {
            putExtra(MainActivity.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID, 42L)
        }
        assertFalse(
            "External intent without per-process token must be rejected",
            AppSecurityManager.isTrustedInternalIntent(forged)
        )

        val trusted = AppSecurityManager.signInternalIntent(Intent().apply {
            putExtra(MainActivity.EXTRA_ASSIGN_CATEGORY_EXPENSE_ID, 42L)
        })
        assertTrue(
            "Signed internal intent must be accepted",
            AppSecurityManager.isTrustedInternalIntent(trusted)
        )
    }

    @Test
    fun candidateSmsFilterRejectsOtpsAndPersonalMessages() {
        assertFalse(
            SmsParser.isCandidateFinancialSms(
                "Your OTP for Rs 5,000.00 transaction on HDFC Card is 482910. Do not share.",
                "VM-HDFCBK"
            )
        )
        assertFalse(
            SmsParser.isCandidateFinancialSms(
                "482910 is your one-time password for login. Valid for 5 minutes.",
                "AX-GOOGLE"
            )
        )
        assertFalse(
            SmsParser.isCandidateFinancialSms(
                "Hey, can you send me 500 later tonight?",
                "+919876543210"
            )
        )
        assertTrue(
            SmsParser.isCandidateFinancialSms(
                "Debited Rs 1,450.00 on HDFC Card ending 4821 at SWIGGY on 04-Sep.",
                "VM-HDFCBK"
            )
        )
    }

    @Test
    fun aiAmountValidatorRejectsInjectedAndNonFiniteAmounts() {
        val sms = "Debited Rs 450.00 from A/c XX4821 at SWIGGY."
        assertTrue(ExpenseProcessingHelper.isValidAiAmount(450.0, sms))
        assertFalse(ExpenseProcessingHelper.isValidAiAmount(99999.0, sms))
        assertFalse(ExpenseProcessingHelper.isValidAiAmount(Double.NaN, sms))
        assertFalse(ExpenseProcessingHelper.isValidAiAmount(Double.POSITIVE_INFINITY, sms))
        assertFalse(ExpenseProcessingHelper.isValidAiAmount(-10.0, sms))
        assertFalse(ExpenseProcessingHelper.isValidAiAmount(0.0, sms))

        val commaSms = "Spent INR 1,24,500.50 on Axis Card ending 1004 at APPLE."
        assertTrue(ExpenseProcessingHelper.isValidAiAmount(124500.50, commaSms))
    }

    @Test
    fun spendAlertNotificationsEnforcePrivateLockscreenVisibility() {
        val context = RuntimeEnvironment.getApplication()
        SpendAlertManager.createNotificationChannels(context)
        SpendAlertManager.notifyUnrecognizedSpend(
            context = context,
            expenseId = 7L,
            merchant = "SECRET MERCHANT",
            amount = 2500.0,
            currency = "₹"
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)
        val posted = shadowNm.allNotifications.lastOrNull()
        assertNotNull("Expected unrecognized spend notification to be posted", posted)
        assertEquals(Notification.VISIBILITY_PRIVATE, posted!!.visibility)
        assertNotNull("Expected redacted publicVersion on lock screen", posted.publicVersion)
        val publicTitle = posted.publicVersion.extras.getString(Notification.EXTRA_TITLE) ?: ""
        val publicText = posted.publicVersion.extras.getString(Notification.EXTRA_TEXT) ?: ""
        assertFalse("Public lock-screen notification must not leak merchant", publicTitle.contains("SECRET") || publicText.contains("SECRET"))
        assertFalse("Public lock-screen notification must not leak amount", publicTitle.contains("2,500") || publicText.contains("2,500"))
    }

    @Test
    fun vaultRestoreRejectsOversizedDecompressedGzipBomb() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication

        // Build a tiny GZIP payload that expands past the configured max decompressed size
        val bombSize = DatabaseBackupHelper.MAX_DECOMPRESSED_JSON_BYTES + 1024
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { gz ->
            val chunk = ByteArray(64 * 1024) { 'A'.code.toByte() }
            var remaining = bombSize
            while (remaining > 0) {
                val toWrite = minOf(remaining, chunk.size)
                gz.write(chunk, 0, toWrite)
                remaining -= toWrite
            }
        }
        val encrypted = ByteArrayOutputStream()
        DatabaseBackupHelper.encryptPayload(gzOut.toByteArray(), "StrongPass#2026", encrypted)

        val result = DatabaseBackupHelper.restoreEncryptedBackup(
            inputStream = ByteArrayInputStream(encrypted.toByteArray()),
            passphrase = "StrongPass#2026",
            dao = app.database.expenseDao(),
            preferences = app.preferences
        )
        assertTrue("Vault restore must fail cleanly on oversized GZIP payload", result.isFailure)
    }

    @Test
    fun excelNumericCellsUseLedgerPrecision() {
        val expense = ExpenseEntity(amount = 2000.005, sourceAmount = 12.345, sourceCurrency = "USD")
        val file = ExcelExportHelper.createExportFile(RuntimeEnvironment.getApplication(), listOf(expense))
        try {
            val xml = file.readText()
            assertEquals(2, xml.split(">2000.00</Data>").size - 1)
            assertTrue(xml.contains(">12.34</Data>"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun excelExportEscapesCurrencyAndMonthKeyXml() {
        val context = RuntimeEnvironment.getApplication()
        val expense = ExpenseEntity(
            amount = 100.0,
            currency = "<Data>₹</Data>",
            type = ExpenseType.MERCHANT,
            merchantOrRecipient = "Coffee Shop",
            category = "Food & Dining",
            rawBody = "Paid 100",
            sender = "VM-BANK",
            timestamp = 1725408000000L,
            monthKey = "=2024-09<x>"
        )
        val file = ExcelExportHelper.createExportFile(context, listOf(expense))
        val xml = file.readText(Charsets.UTF_8)
        assertFalse("Raw XML tag in currency must be escaped", xml.contains("<Data>₹</Data>"))
        assertTrue("Escaped currency should be present", xml.contains("&lt;Data&gt;₹&lt;/Data&gt;"))
        assertTrue("Formula & XML in monthKey must be neutralized", xml.contains("&apos;=2024-09&lt;x&gt;"))
        file.delete()
    }

    @Test
    fun safeRegexValidatorRejectsCatastrophicBacktrackingAndOversizedPatterns() {
        assertFalse(
            "Nested quantifier ReDoS pattern must be rejected",
            com.example.util.InputValidation.isSafeRegexPattern("(a+)+$")
        )
        assertFalse(
            "Oversized regex pattern must be rejected",
            com.example.util.InputValidation.isSafeRegexPattern("a".repeat(100))
        )
        assertFalse(
            "Backreference pattern must be rejected",
            com.example.util.InputValidation.isSafeRegexPattern("(swiggy)\\1")
        )
        assertTrue(
            "Simple bounded regex should be allowed",
            com.example.util.InputValidation.isSafeRegexPattern("axis.*ace")
        )
    }

    @Test
    fun vaultRestoreRejectsNegativeOrNonFiniteAmounts() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val app = context as SpendTrackerApplication

        val badJson = """
            {
              "version": 2,
              "monthlyBudget": -500.0,
              "expenses": [
                {
                  "amount": -100.0,
                  "type": "MERCHANT",
                  "merchantOrRecipient": "Test",
                  "timestamp": 1725408000000
                }
              ]
            }
        """.trimIndent()
        val encrypted = ByteArrayOutputStream()
        DatabaseBackupHelper.encryptPayload(badJson.toByteArray(Charsets.UTF_8), "StrongPass#2026", encrypted)

        val result = DatabaseBackupHelper.restoreEncryptedBackup(
            inputStream = ByteArrayInputStream(encrypted.toByteArray()),
            passphrase = "StrongPass#2026",
            dao = app.database.expenseDao(),
            preferences = app.preferences
        )
        assertTrue("Vault restore must reject negative financial amounts", result.isFailure)
    }

    @Test
    fun externalLegacySnapshotCannotOverrideInternalDeviceSnapshot() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val internalDir = DatabaseBackupHelper.getSnapshotsDirectory(context)
        val internalDeviceSnap = java.io.File(internalDir, "savior_snapshot_device_legit.savior")
        internalDeviceSnap.writeBytes(byteArrayOf(0x53, 0x41, 0x56, 0x32))

        // Plant a future-dated legacy snapshot in external storage encrypted with the public hardcoded passphrase
        val extDir = java.io.File(context.getExternalFilesDir(null), "snapshots").apply { mkdirs() }
        val planted = java.io.File(extDir, "savior_snapshot_planted_evil.savior")
        val evilJson = """{"version":2,"currency":"EVIL","expenses":[]}"""
        java.io.FileOutputStream(planted).use { out ->
            DatabaseBackupHelper.encryptPayload(
                evilJson.toByteArray(Charsets.UTF_8),
                "legacy-test-passphrase",
                out
            )
        }
        planted.setLastModified(System.currentTimeMillis() + 86_400_000L)

        try {
            val listed = DatabaseBackupHelper.listLocalSnapshots(context)
            assertFalse(
                "Planted external legacy snapshot must not be listed once internal device snapshot exists",
                listed.any { it.absolutePath == planted.absolutePath }
            )
        } finally {
            internalDeviceSnap.delete()
            planted.delete()
        }
    }
}
