package com.example.util

import android.content.Context
import com.example.data.LedgerDeletion
import com.example.data.ExpenseDao
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleDao
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleDao
import com.example.data.MerchantRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object DatabaseBackupHelper {

    class VaultSaveException(cause: Exception) : Exception("Could not save the restored vault.", cause)

    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val SALT_LENGTH_BYTES = 16
    internal const val MAX_VAULT_FILE_BYTES = 25 * 1024 * 1024
    internal const val MAX_DECOMPRESSED_JSON_BYTES = 50 * 1024 * 1024

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int, label: String): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("$label exceeds maximum allowed size ($maxBytes bytes).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
    private const val ITERATIONS = 10000
    const val ITERATIONS_V2 = 120000
    private const val KEY_LENGTH_BITS = 256
    const val BACKUP_VERSION = 2
    val MAGIC_HEADER = byteArrayOf(0x53, 0x41, 0x56, 0x31) // "SAV1" (10k PBKDF2)
    val MAGIC_HEADER_V2 = byteArrayOf(0x53, 0x41, 0x56, 0x32) // "SAV2" (120k PBKDF2)

    fun generateDefaultFileName(): String {
        val dateStr = Formatters.formatDate(System.currentTimeMillis(), "yyyyMMdd_HHmm")
        return "savior_encrypted_backup_$dateStr.savior"
    }

    suspend fun createEncryptedBackup(
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        passphrase: String,
        outputStream: OutputStream,
        ruleDao: MerchantRuleDao? = null,
        instrumentRuleDao: InstrumentRuleDao? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            lateinit var allExpenses: List<ExpenseEntity>
            lateinit var deletions: List<LedgerDeletion>
            dao.restoreVaultRows {
                allExpenses = dao.getAllExpensesSync()
                deletions = dao.getLedgerDeletions()
                emptyList()
            }
            val allRules = ruleDao?.getAllRulesSync() ?: emptyList()
            val allInstrumentRules = instrumentRuleDao?.getAllInstrumentsSync() ?: emptyList()
            val allCategoryLimits = preferences.getAllCategoryLimits()

            // Write JSON directly into GZIP: no full document tree, string or UTF-8 buffer.
            val plainBytes = ByteArrayOutputStream().use { baos ->
                GZIPOutputStream(baos).use { gzip ->
                    android.util.JsonWriter(gzip.writer(Charsets.UTF_8).buffered()).use { json ->
                        json.beginObject()
                        json.name("version").value(BACKUP_VERSION.toLong())
                        json.name("exportTimestamp").value(System.currentTimeMillis())
                        json.name("ledgerDeletions").beginArray()
                        for (event in deletions) {
                            json.beginObject()
                            json.name("key").value(event.key)
                            json.name("month").value(event.month)
                            json.name("changedAt").value(event.changedAt)
                            json.name("deleted").value(event.deleted)
                            json.name("smsFingerprint").value(event.smsFingerprint)
                            json.name("smsTimestamp").value(event.smsTimestamp)
                            json.endObject()
                        }
                        json.endArray()
                        json.name("currency").value(preferences.currency)
                        json.name("monthlySalary").value(preferences.monthlySalary)
                        json.name("monthlyBudget").value(preferences.monthlyBudget)
                        json.name("savingsGoal").value(preferences.savingsGoal)
                        json.name("blacklistedMerchants").beginArray()
                        preferences.getBlacklistedMerchants().forEach { json.value(it) }
                        json.endArray()
                        json.name("categoryLimits").beginObject()
                        allCategoryLimits.forEach { (cat, limit) -> json.name(cat).value(limit) }
                        json.endObject()
                        json.name("merchantRules").beginArray()
                        for (rule in allRules) {
                            json.beginObject()
                            json.name("merchantPattern").value(rule.merchantPattern)
                            json.name("assignedCategory").value(rule.assignedCategory)
                            json.name("normalizedAlias").value(rule.normalizedAlias)
                            json.name("isRegex").value(rule.isRegex)
                            json.endObject()
                        }
                        json.endArray()
                        json.name("instrumentRules").beginArray()
                        for (rule in allInstrumentRules) {
                            json.beginObject()
                            json.name("bankName").value(rule.bankName)
                            json.name("cardOrAccountName").value(rule.cardOrAccountName)
                            json.name("last4").value(rule.last4)
                            json.name("markers").value(rule.markers)
                            json.endObject()
                        }
                        json.endArray()
                        json.name("expenses").beginArray()
                        for (exp in allExpenses) {
                            json.beginObject()
                            json.name("smsId").value(exp.smsId)
                            json.name("portableId").value(exp.portableId)
                            exp.refundPurchaseId?.let { json.name("refundPurchaseId").value(it) }
                            json.name("amount").value(exp.amount)
                            json.name("currency").value(exp.currency)
                            json.name("type").value(exp.type.name)
                            json.name("merchantOrRecipient").value(exp.merchantOrRecipient)
                            json.name("accountInfo").value(exp.accountInfo)
                            json.name("category").value(exp.category)
                            json.name("rawBody").value(exp.rawBody)
                            json.name("sender").value(exp.sender)
                            json.name("timestamp").value(exp.timestamp)
                            json.name("monthKey").value(exp.monthKey)
                            json.name("isRecurring").value(exp.isRecurring)
                            json.name("refundedAmount").value(exp.refundedAmount)
                            json.name("isReversal").value(exp.isReversal)
                            json.name("isExcluded").value(exp.isExcluded)
                            json.name("originalMerchant").value(exp.originalMerchant.ifEmpty { exp.merchantOrRecipient })
                            exp.sourceAmount?.let { json.name("sourceAmount").value(it) }
                            exp.sourceCurrency?.let { json.name("sourceCurrency").value(it) }
                            exp.sourceRefundedAmount?.let { json.name("sourceRefundedAmount").value(it) }
                            json.endObject()
                        }
                        json.endArray()
                        json.endObject()
                    }
                }
                baos.toByteArray()
            }

            GZIPInputStream(ByteArrayInputStream(plainBytes)).use {
                val buffer = ByteArray(8192)
                var size = 0
                while (true) {
                    val count = it.read(buffer)
                    if (count == -1) break
                    size += count
                    require(size <= MAX_DECOMPRESSED_JSON_BYTES) { "Decompressed backup exceeds maximum allowed size." }
                }
            }
            encryptPayload(plainBytes, passphrase, outputStream)

            Result.success(allExpenses.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private class RestoreRemovalPreview(val rows: List<ExpenseEntity>) : IllegalArgumentException()
    class RestoreCancelled : IllegalArgumentException()

    class VaultOverlapException(message: String) : IllegalArgumentException(message)

    suspend fun restoreEncryptedBackup(
        inputStream: InputStream,
        passphrase: String,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao? = null,
        allowLegacyWithoutHeader: Boolean = true,
        instrumentRuleDao: InstrumentRuleDao? = null,
        preserveDeviceSmsIds: Boolean = false,
        confirmRemovals: (suspend (List<ExpenseEntity>) -> Boolean)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            inputStream.use {
                restoreWithPreview(decryptPayload(it, passphrase, allowLegacyWithoutHeader),
                    dao, preferences, ruleDao, instrumentRuleDao, preserveDeviceSmsIds, confirmRemovals)
            }
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Incorrect passphrase or corrupted backup file."))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun restoreWithPreview(
        payload: ByteArray,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        instrumentRuleDao: InstrumentRuleDao?,
        preserveDeviceSmsIds: Boolean,
        confirmRemovals: (suspend (List<ExpenseEntity>) -> Boolean)?
    ): Result<Int> {
        var approved = emptyList<ExpenseEntity>()
        while (true) {
            val result = restorePayload(payload, dao, preferences, ruleDao, instrumentRuleDao,
                preserveDeviceSmsIds, approved)
            val preview = result.exceptionOrNull() as? RestoreRemovalPreview ?: return result
            if (confirmRemovals?.invoke(preview.rows) != true) return Result.failure(RestoreCancelled())
            approved = preview.rows
        }
    }

    private suspend fun restorePayload(
        decryptedBytes: ByteArray,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        instrumentRuleDao: InstrumentRuleDao?,
        preserveDeviceSmsIds: Boolean,
        approvedRemovals: List<ExpenseEntity>
    ): Result<Int> {
        return try {
            // Transparent GZIP decompression with legacy fallback
            val isGzip = decryptedBytes.size >= 2 &&
                    decryptedBytes[0] == 0x1F.toByte() &&
                    decryptedBytes[1] == 0x8B.toByte()

            val jsonString = if (isGzip) {
                ByteArrayInputStream(decryptedBytes).use { bais ->
                    GZIPInputStream(bais).use { gzipIn ->
                        String(
                            readBoundedBytes(gzipIn, MAX_DECOMPRESSED_JSON_BYTES, "Decompressed backup"),
                            Charsets.UTF_8
                        )
                    }
                }
            } else {
                if (decryptedBytes.size > MAX_DECOMPRESSED_JSON_BYTES) {
                    throw IllegalArgumentException("Backup payload exceeds maximum allowed size.")
                }
                String(decryptedBytes, Charsets.UTF_8)
            }
            val rootJson = JSONObject(jsonString)
            val events = rootJson.optJSONArray("ledgerDeletions")
            val incomingDeletions = (0 until (events?.length() ?: 0)).map { index ->
                val event = requireNotNull(events).getJSONObject(index)
                val key = event.getString("key")
                val month = event.getString("month")
                val changedAt = event.getLong("changedAt")
                val fingerprint = event.getString("smsFingerprint")
                require(key.isNotBlank() && key.length <= 150 && month.matches(Regex("[0-9]{4}-[0-9]{2}")))
                require(changedAt > 0 && (fingerprint.isEmpty() || fingerprint.matches(Regex("[a-f0-9]{64}"))))
                LedgerDeletion(key, month, changedAt, event.getBoolean("deleted"), fingerprint, event.getLong("smsTimestamp"))
            }

            fun requireSafeAmount(value: Double, field: String): Double {
                if (!value.isFinite() || value < 0.0 || value > InputValidation.MAX_FINANCIAL_AMOUNT) {
                    throw IllegalArgumentException("Invalid $field value in backup.")
                }
                return value
            }

            // Parse and validate every section into memory before mutating Room or SharedPreferences.
            val parsedCurrency = if (rootJson.has("currency")) rootJson.getString("currency") else null
            val parsedSalary = if (rootJson.has("monthlySalary")) requireSafeAmount(rootJson.getDouble("monthlySalary"), "monthlySalary") else null
            val parsedBudget = if (rootJson.has("monthlyBudget")) requireSafeAmount(rootJson.getDouble("monthlyBudget"), "monthlyBudget") else null
            val parsedSavingsGoal = if (rootJson.has("savingsGoal")) requireSafeAmount(rootJson.getDouble("savingsGoal"), "savingsGoal") else null
            val parsedBlacklisted = mutableListOf<String>()
            if (rootJson.has("blacklistedMerchants")) {
                val blacklistedArr = rootJson.getJSONArray("blacklistedMerchants")
                for (i in 0 until blacklistedArr.length()) {
                    parsedBlacklisted.add(blacklistedArr.getString(i))
                }
            }
            val parsedCategoryLimits = mutableMapOf<String, Double>()
            if (rootJson.has("categoryLimits")) {
                val catLimitsObj = rootJson.getJSONObject("categoryLimits")
                val keys = catLimitsObj.keys()
                while (keys.hasNext()) {
                    val cat = keys.next()
                    parsedCategoryLimits[cat] = requireSafeAmount(catLimitsObj.getDouble(cat), "categoryLimit")
                }
            }
            val rulesToInsert = mutableListOf<MerchantRuleEntity>()
            if (rootJson.has("merchantRules") && ruleDao != null) {
                val rulesArr = rootJson.getJSONArray("merchantRules")
                for (i in 0 until rulesArr.length()) {
                    val rObj = rulesArr.getJSONObject(i)
                    rulesToInsert.add(
                        MerchantRuleEntity(
                            merchantPattern = rObj.getString("merchantPattern"),
                            assignedCategory = rObj.getString("assignedCategory"),
                            normalizedAlias = rObj.optString("normalizedAlias", ""),
                            isRegex = rObj.optBoolean("isRegex", false)
                        )
                    )
                }
            }
            val parsedInstruments = mutableListOf<InstrumentRuleEntity>()
            if (rootJson.has("instrumentRules") && instrumentRuleDao != null) {
                val instArr = rootJson.getJSONArray("instrumentRules")
                for (i in 0 until instArr.length()) {
                    val iObj = instArr.getJSONObject(i)
                    parsedInstruments.add(
                        InstrumentRuleEntity(
                            bankName = iObj.optString("bankName", ""),
                            cardOrAccountName = iObj.optString("cardOrAccountName", ""),
                            last4 = iObj.optString("last4", ""),
                            markers = iObj.optString("markers", "")
                        )
                    )
                }
            }

            val defaultCurrency = parsedCurrency ?: preferences.currency
            val expensesArray = rootJson.getJSONArray("expenses")
            val entitiesToInsert = mutableListOf<ExpenseEntity>()
            for (i in 0 until expensesArray.length()) {
                val obj = expensesArray.getJSONObject(i)
                val type = try {
                    ExpenseType.valueOf(obj.getString("type"))
                } catch (e: Exception) {
                    ExpenseType.MERCHANT
                }
                val ts = obj.getLong("timestamp")
                val portableId = obj.optString("portableId").ifBlank {
                    // Old vaults carry a device SMS ID but no portable row identifier.
                    val legacyIdentity = org.json.JSONArray().put(ts).put(obj.optLong("smsId"))
                        .put(obj.optString("sender")).put(obj.optString("rawBody"))
                        .put(obj.optDouble("sourceAmount", obj.getDouble("amount")))
                        .put(obj.optString("sourceCurrency", obj.optString("currency", defaultCurrency)))
                    java.util.UUID.nameUUIDFromBytes(legacyIdentity.toString().toByteArray(Charsets.UTF_8))
                        .toString()
                }
                val restored = com.example.data.ExchangeRates.withLegacySource(
                    ExpenseEntity(
                        smsId = obj.optLong("smsId", 0L),
                        isUserEdited = true,
                        portableId = portableId,
                        refundPurchaseId = obj.optString("refundPurchaseId").takeIf { it.isNotBlank() },
                        amount = requireSafeAmount(obj.getDouble("amount"), "amount"),
                        currency = obj.optString("currency", defaultCurrency),
                        type = type,
                        merchantOrRecipient = obj.getString("merchantOrRecipient"),
                        accountInfo = obj.optString("accountInfo", ""),
                        category = obj.optString("category", "General Spend"),
                        rawBody = obj.optString("rawBody", ""),
                        sender = obj.optString("sender", "BackupRestore"),
                        timestamp = ts,
                        monthKey = obj.optString("monthKey", ExpenseEntity.formatMonthKey(ts)),
                        isRecurring = obj.optBoolean("isRecurring", false),
                        refundedAmount = requireSafeAmount(obj.optDouble("refundedAmount", 0.0), "refundedAmount"),
                        isReversal = obj.optBoolean("isReversal", false),
                        isExcluded = obj.optBoolean("isExcluded", false),
                        originalMerchant = obj.optString("originalMerchant", obj.optString("merchantOrRecipient", "Unknown")),
                        sourceAmount = if (obj.has("sourceAmount")) requireSafeAmount(obj.getDouble("sourceAmount"), "sourceAmount") else null,
                        sourceCurrency = if (obj.has("sourceCurrency")) obj.getString("sourceCurrency") else null,
                        sourceRefundedAmount = if (obj.has("sourceRefundedAmount")) requireSafeAmount(obj.getDouble("sourceRefundedAmount"), "sourceRefundedAmount") else null
                    )
                )
                val pendingConversion = restored.sourceAmount == null && restored.sourceCurrency != null
                val expense = if (pendingConversion) {
                    com.example.data.ExchangeRates.project(restored, restored.currency, rate = null)
                } else restored
                entitiesToInsert.add(expense)
            }

            val insertedIds = try {
                dao.restoreVaultRows {
                    if (rulesToInsert.isNotEmpty() && ruleDao != null) {
                        ruleDao.insertRules(rulesToInsert)
                    }
                    if (parsedInstruments.isNotEmpty() && instrumentRuleDao != null) {
                        val existingInstruments = instrumentRuleDao.getAllInstrumentsSync()
                        val existingLast4s = existingInstruments.map { it.last4.trim().uppercase(Locale.US) }.filter { it.isNotBlank() }.toMutableSet()
                        val existingCanonicals = existingInstruments.map { it.canonicalName.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.toMutableSet()
                        val instToInsert = mutableListOf<InstrumentRuleEntity>()
                        for (candidate in parsedInstruments) {
                            val cleanLast4 = candidate.last4.trim().uppercase(Locale.US)
                            val cleanCanon = candidate.canonicalName.trim().lowercase(Locale.US)
                            val alreadyExists = (cleanLast4.isNotBlank() && cleanLast4 in existingLast4s) ||
                                (cleanCanon.isNotBlank() && cleanCanon in existingCanonicals)
                            if (!alreadyExists) {
                                instToInsert.add(candidate)
                                if (cleanLast4.isNotBlank()) existingLast4s.add(cleanLast4)
                                if (cleanCanon.isNotBlank()) existingCanonicals.add(cleanCanon)
                            }
                        }
                        if (instToInsert.isNotEmpty()) {
                            instrumentRuleDao.insertInstruments(instToInsert)
                        }
                    }

                    val mergedDeletions = (dao.getLedgerDeletions() + incomingDeletions)
                        .groupBy { it.key }.values.map { versions ->
                            versions.maxWithOrNull(compareBy<LedgerDeletion> { it.changedAt }.thenBy { it.deleted })!!
                        }
                    val eventsByKey = mergedDeletions.associateBy { it.key }
                    val eventsBySms = mergedDeletions.filter { it.smsFingerprint.isNotEmpty() }.groupBy { it.smsFingerprint }
                    fun blocked(row: ExpenseEntity): Boolean = LedgerDeletion.blocking(row,
                        listOfNotNull(eventsByKey[row.portableId], eventsByKey["reset:${row.monthKey}"]) +
                            eventsBySms[LedgerDeletion.fingerprint(row)].orEmpty())
                    val currentRows = dao.getAllExpensesSync()
                    val removals = currentRows.filter(::blocked).sortedBy { it.id }
                    if (removals.isNotEmpty() && removals != approvedRemovals) throw RestoreRemovalPreview(removals)
                    if (incomingDeletions.isNotEmpty()) dao.saveLedgerDeletions(mergedDeletions)
                    val removedIds = removals.mapTo(hashSetOf()) { it.portableId }
                    for (refund in removals) {
                        val purchaseId = refund.refundPurchaseId ?: continue
                        if (purchaseId in removedIds) continue
                        dao.getExpenseByPortableId(purchaseId)?.let { purchase ->
                            dao.applyRefund(purchase.id, -(refund.sourceAmount ?: refund.amount))
                        }
                    }
                    removals.map { it.id }.chunked(500).forEach { dao.deleteExpensesByIds(it) }
                    val blockedIncoming = entitiesToInsert.filter(::blocked)
                    val blockedIds = blockedIncoming.mapTo(hashSetOf()) { it.portableId }
                    val blockedRefundAmounts = blockedIncoming.filter { it.refundPurchaseId != null }
                        .groupBy { it.refundPurchaseId }
                    val importRows = entitiesToInsert.filterNot { it.portableId in blockedIds }.map { row ->
                        if (row.refundPurchaseId in blockedIds || row.refundPurchaseId in removedIds) {
                            row.copy(refundPurchaseId = null, isExcluded = false)
                        } else {
                            val refunds = blockedRefundAmounts[row.portableId].orEmpty()
                            if (refunds.isEmpty()) row else row.copy(
                                refundedAmount = (row.refundedAmount - refunds.sumOf { it.amount }).coerceAtLeast(0.0),
                                sourceRefundedAmount = row.sourceRefundedAmount?.let { total ->
                                    (total - refunds.sumOf { it.sourceAmount ?: it.amount }).coerceAtLeast(0.0)
                                }
                            )
                        }
                    }
                    val existing = dao.getAllExpensesSync()
                    val byPortableId = existing.associateBy { it.portableId }
                    fun smsKey(expense: ExpenseEntity) = listOf(
                        expense.sender, expense.rawBody.trim(),
                        expense.sourceAmount ?: expense.amount,
                        com.example.data.ExchangeRates.code(expense.sourceCurrency ?: expense.currency)
                    )
                    fun isInboxRow(row: ExpenseEntity) = row.rawBody.isNotBlank() &&
                        row.sender != "Manual" && !row.rawBody.startsWith("Manual Entry:")
                    val existingSms = existing.filter(::isInboxRow).groupBy(::smsKey)
                    val importedSms = importRows.filter(::isInboxRow).groupBy(::smsKey)
                    fun overlaps(candidate: ExpenseEntity, row: ExpenseEntity) =
                        kotlin.math.abs(candidate.timestamp.toDouble() - row.timestamp) <= 60_000
                    val matched = mutableMapOf<String, ExpenseEntity>()
                    for (row in importRows) {
                        val exact = byPortableId[row.portableId]
                        if (exact != null) {
                            matched[row.portableId] = exact
                        } else if (isInboxRow(row)) {
                            val key = smsKey(row)
                            val overlap = existingSms[key].orEmpty().filter { overlaps(it, row) }
                            if (overlap.isNotEmpty()) {
                                if (overlap.size != 1 || importedSms[key].orEmpty().count { overlaps(it, overlap.single()) } != 1) {
                                    throw VaultOverlapException("Several transactions match this vault. Restore it to an empty ledger to keep them all.")
                                }
                                matched[row.portableId] = overlap.single()
                            }
                        }
                    }
                    var nextRestoredSmsId = (dao.getLowestRestoredSmsId() ?: 0L) - 1L
                    val newExpenses = importRows.filterNot { it.portableId in matched }.map { row ->
                        row.copy(
                            smsId = if (preserveDeviceSmsIds) row.smsId else nextRestoredSmsId--,
                            refundPurchaseId = row.refundPurchaseId?.let { matched[it]?.portableId ?: it }
                        )
                    }
                    val inserted = dao.insertExpenses(newExpenses)
                    for (refund in importRows) {
                        val sourcePurchaseId = refund.refundPurchaseId ?: continue
                        val purchaseId = matched[sourcePurchaseId]?.portableId ?: sourcePurchaseId
                        val existingRefund = matched[refund.portableId]
                        if (existingRefund?.refundPurchaseId == purchaseId) continue
                        if (existingRefund?.refundPurchaseId != null) {
                            throw VaultOverlapException("A refund is already linked to a different purchase. Review it before restoring.")
                        }
                        val purchase = dao.getExpenseByPortableId(purchaseId)
                            ?: throw VaultOverlapException("A linked refund has no matching purchase in this vault or ledger.")
                        val refundRow = existingRefund ?: dao.getExpenseByPortableId(refund.portableId) ?: continue
                        if (!refundRow.isRefundOrReversal || purchase.isRefundOrReversal) {
                            throw VaultOverlapException("A refund and its purchase could not be matched safely.")
                        }
                        if (existingRefund != null) dao.linkRestoredRefund(refundRow.id, purchaseId)
                        if (purchaseId in byPortableId) {
                            val amount = refund.sourceAmount ?: refund.amount
                            val remaining = (purchase.sourceAmount ?: purchase.amount) -
                                (purchase.sourceRefundedAmount ?: purchase.refundedAmount)
                            if (remaining + 0.000001 < amount) {
                                throw VaultOverlapException("A purchase already has a conflicting refund adjustment. Review it before restoring.")
                            }
                            dao.applyRefund(purchase.id, amount)
                        }
                    }
                    inserted
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                throw VaultSaveException(e)
            }
            val successfulInserts = insertedIds.count { it != -1L }

            // Commit SharedPreferences only after all DB inserts succeed.
            preferences.restoreVaultSettings(
                parsedCurrency, parsedSalary, parsedBudget, parsedSavingsGoal, parsedBlacklisted, parsedCategoryLimits
            )

            Result.success(successfulInserts)
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Incorrect passphrase or corrupted backup file."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun encryptPayload(
        plainBytes: ByteArray,
        passphrase: String,
        outputStream: OutputStream,
        useV2: Boolean = true
    ) {
        // Generate salt & IV
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH_BYTES)
        random.nextBytes(salt)
        val iv = ByteArray(IV_LENGTH_BYTES)
        random.nextBytes(iv)

        require(plainBytes.size <= MAX_VAULT_FILE_BYTES - MAGIC_HEADER_V2.size -
            SALT_LENGTH_BYTES - IV_LENGTH_BYTES - TAG_LENGTH_BITS / 8) { "Backup file exceeds maximum allowed size." }

        val iterations = if (useV2) ITERATIONS_V2 else ITERATIONS
        val header = if (useV2) MAGIC_HEADER_V2 else MAGIC_HEADER

        // Derive key (PBKDF2WithHmacSHA256 on API 26+, RFC 2898 HmacSHA256 fallback on API 24-25)
        val secretKey = deriveAesKey(passphrase, salt, iterations)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        // Output format: [Magic: 4 bytes ("SAV2" or legacy "SAV1")][Salt: 16 bytes][IV: 12 bytes][Ciphertext]
        outputStream.use { out ->
            out.write(header)
            out.write(salt)
            out.write(iv)
            out.write(cipherBytes)
            out.flush()
            if (out is FileOutputStream) out.fd.sync()
        }
    }

    private fun decryptPayload(inputStream: InputStream, passphrase: String, allowLegacyWithoutHeader: Boolean = true): ByteArray {
        val allBytes = inputStream.use { readBoundedBytes(it, MAX_VAULT_FILE_BYTES, "Backup file") }
        val minLegacySize = SALT_LENGTH_BYTES + IV_LENGTH_BYTES + 16
        val minMagicSize = MAGIC_HEADER.size + minLegacySize

        if (allBytes.size < minLegacySize) {
            throw IllegalArgumentException("File is too small or corrupted.")
        }

        val byteBuffer = ByteBuffer.wrap(allBytes)

        val hasMagicV2 = allBytes.size >= minMagicSize &&
                allBytes[0] == MAGIC_HEADER_V2[0] &&
                allBytes[1] == MAGIC_HEADER_V2[1] &&
                allBytes[2] == MAGIC_HEADER_V2[2] &&
                allBytes[3] == MAGIC_HEADER_V2[3]

        val hasMagicV1 = allBytes.size >= minMagicSize &&
                allBytes[0] == MAGIC_HEADER[0] &&
                allBytes[1] == MAGIC_HEADER[1] &&
                allBytes[2] == MAGIC_HEADER[2] &&
                allBytes[3] == MAGIC_HEADER[3]

        val iterations = when {
            hasMagicV2 -> {
                byteBuffer.position(MAGIC_HEADER_V2.size)
                ITERATIONS_V2
            }
            hasMagicV1 -> {
                byteBuffer.position(MAGIC_HEADER.size)
                ITERATIONS
            }
            else -> {
                if (!allowLegacyWithoutHeader || isKnownNonBackupFormat(allBytes)) {
                    throw IllegalArgumentException("Invalid or corrupted Savio₹ backup file.")
                }
                ITERATIONS
            }
        }

        val salt = ByteArray(SALT_LENGTH_BYTES)
        byteBuffer.get(salt)

        val iv = ByteArray(IV_LENGTH_BYTES)
        byteBuffer.get(iv)

        val ciphertextOffset = byteBuffer.position()
        val ciphertextLength = byteBuffer.remaining()

        // Derive key (PBKDF2WithHmacSHA256 on API 26+, RFC 2898 HmacSHA256 fallback on API 24-25)
        val secretKey = deriveAesKey(passphrase, salt, iterations)

        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        return cipher.doFinal(allBytes, ciphertextOffset, ciphertextLength)

    }

    private fun isKnownNonBackupFormat(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return true
        // PDF: "%PDF"
        if (bytes[0] == '%'.code.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'D'.code.toByte() && bytes[3] == 'F'.code.toByte()) return true
        // PNG: 0x89 'P' 'N' 'G'
        if (bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()) return true
        // JPEG: 0xFF 0xD8 0xFF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) return true
        // GIF: "GIF8"
        if (bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte()) return true
        // ZIP / APK / JAR / DOCX / XLSX: "PK\x03\x04"
        if (bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) return true
        // Plain text JSON / XML / HTML: require a text starter AND printable ASCII across the first 16 bytes
        // so random 16-byte salts in legacy un-headered backups (~1.2% chance of starting with '{', '[', '<') are never rejected.
        val firstChar = bytes[0].toInt().toChar()
        if (firstChar == '{' || firstChar == '[' || firstChar == '<') {
            val checkLen = minOf(bytes.size, 16)
            val allPrintableAscii = (0 until checkLen).all { i ->
                val b = bytes[i].toInt() and 0xFF
                b == 0x09 || b == 0x0A || b == 0x0D || (b in 0x20..0x7E)
            }
            if (allPrintableAscii) return true
        }
        return false
    }

    // ==========================================
    // Rolling Local Encrypted Snapshot Engine
    // ==========================================
    private const val DEVICE_SNAPSHOT_PREFIX = "savior_snapshot_device_"
    private val snapshotMutex = kotlinx.coroutines.sync.Mutex()

    fun getSnapshotsDirectory(context: Context): File = File(context.filesDir, "snapshots").apply {
        check(isDirectory || mkdirs()) { "Could not open the local snapshot directory." }
    }

    private fun snapshotDirectories(context: Context): List<File> = listOfNotNull(
        getSnapshotsDirectory(context), context.getExternalFilesDir(null)?.let { File(it, "snapshots") }
    ).distinctBy { it.absolutePath }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
            return try {
                SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
            } finally {
                spec.clearPassword()
            }
        }
        return SecretKeySpec(pbkdf2HmacSha256Fallback(passphrase, salt, iterations, KEY_LENGTH_BITS / 8), "AES")
    }

    /** RFC 2898 PBKDF2-HMAC-SHA256 fallback for Android API 24-25 where SecretKeyFactory lacks PBKDF2WithHmacSHA256. */
    internal fun pbkdf2HmacSha256Fallback(
        passphrase: String,
        salt: ByteArray,
        iterations: Int,
        keyLengthBytes: Int
    ): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        val passwordBytes = passphrase.toByteArray(Charsets.UTF_8)
        try {
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            val hLen = mac.macLength
            val blocks = (keyLengthBytes + hLen - 1) / hLen
            val output = ByteArray(blocks * hLen)
            val blockIndex = ByteArray(4)
            for (i in 1..blocks) {
                blockIndex[0] = (i ushr 24).toByte()
                blockIndex[1] = (i ushr 16).toByte()
                blockIndex[2] = (i ushr 8).toByte()
                blockIndex[3] = i.toByte()
                mac.update(salt)
                var u = mac.doFinal(blockIndex)
                val t = u.copyOf()
                for (c in 1 until iterations) {
                    u = mac.doFinal(u)
                    for (j in t.indices) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                System.arraycopy(t, 0, output, (i - 1) * hLen, hLen)
            }
            return output.copyOf(keyLengthBytes)
        } finally {
            passwordBytes.fill(0)
        }
    }

    private fun isDeviceSnapshot(file: File) = file.name.startsWith(DEVICE_SNAPSHOT_PREFIX)

    suspend fun createLocalRollingSnapshot(
        context: Context,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        passphrase: String = "",
        maxSnapshots: Int = 3,
        instrumentRuleDao: InstrumentRuleDao? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        snapshotMutex.lock()
        try {
            require(maxSnapshots > 0)
            val dir = getSnapshotsDirectory(context)
            val existing = listLocalSnapshots(context)
            val deviceBound = passphrase.isEmpty()
            val secret = if (deviceBound) {
                com.example.security.SnapshotSecretStore(context).readOrCreate(existing.none { isDeviceSnapshot(it) })
            } else passphrase
            val prefix = if (deviceBound) DEVICE_SNAPSHOT_PREFIX else "savior_snapshot_"
            val snapshotFile = File(dir, "${prefix}${System.currentTimeMillis()}_${java.util.UUID.randomUUID()}.savior")
            val pending = File(dir, snapshotFile.name + ".partial")
            try {
                FileOutputStream(pending).use { out ->
                    createEncryptedBackup(dao, preferences, secret, out, ruleDao, instrumentRuleDao).getOrThrow()
                }
                FileInputStream(pending).use { decryptPayload(it, secret, false) }
                check(pending.renameTo(snapshotFile)) { "Could not publish local snapshot." }
            } finally { pending.delete() }
            // Prune only older snapshots of the same kind; never delete the snapshot just published.
            listLocalSnapshots(context)
                .filter { isDeviceSnapshot(it) == deviceBound && it.absolutePath != snapshotFile.absolutePath }
                .drop((maxSnapshots - 1).coerceAtLeast(0))
                .forEach { it.delete() }
            Result.success(snapshotFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally { snapshotMutex.unlock() }
    }

    fun listLocalSnapshots(context: Context): List<File> {
        val internalDir = getSnapshotsDirectory(context)
        val internalSnapshots = internalDir
            .listFiles { file -> file.isFile && file.name.startsWith("savior_snapshot_") && file.name.endsWith(".savior") }
            ?.toList()
            .orEmpty()
        // Once any device-bound snapshot exists in private internal storage, never scan shared external storage
        if (internalSnapshots.any { isDeviceSnapshot(it) }) {
            return internalSnapshots.sortedByDescending { it.lastModified() }
        }
        return snapshotDirectories(context).flatMap { dir ->
            dir.listFiles { file -> file.isFile && file.name.startsWith("savior_snapshot_") && file.name.endsWith(".savior") }
                ?.toList() ?: emptyList()
        }.sortedByDescending { it.lastModified() }
    }

    fun legacySnapshotNeedsPassphrase(context: Context): Boolean =
        runCatching { listLocalSnapshots(context) }.getOrDefault(emptyList())
            .let { it.isNotEmpty() && it.none(::isDeviceSnapshot) }

    data class RestoredSnapshot(val transactionCount: Int, val timestamp: Long)

    suspend fun restoreLatestLocalSnapshot(
        context: Context,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        passphrase: String = "",
        instrumentRuleDao: InstrumentRuleDao? = null,
        confirmRemovals: (suspend (List<ExpenseEntity>) -> Boolean)? = null
    ): Result<RestoredSnapshot> = withContext(Dispatchers.IO) {
        snapshotMutex.lock()
        try {
            val snapshots = listLocalSnapshots(context)
            val candidates = if (passphrase.isEmpty()) snapshots.filter(::isDeviceSnapshot)
                else snapshots.filterNot(::isDeviceSnapshot).take(1)
            check(candidates.isNotEmpty()) { "No local snapshot available to restore." }
            val secret = if (passphrase.isEmpty()) {
                com.example.security.SnapshotSecretStore(context).readOrCreate(allowCreation = false)
            } else passphrase
            for (candidate in candidates) {
                val payload = try {
                    FileInputStream(candidate).use { decryptPayload(it, secret, !isDeviceSnapshot(candidate)) }
                } catch (_: java.io.IOException) {
                    continue
                } catch (_: java.security.GeneralSecurityException) {
                    continue
                } catch (_: IllegalArgumentException) {
                    continue
                }
                return@withContext restoreWithPreview(payload, dao, preferences, ruleDao,
                    instrumentRuleDao, isDeviceSnapshot(candidate), confirmRemovals)
                    .map { RestoredSnapshot(it, candidate.lastModified()) }
            }
            error("Could not unlock any available local snapshot.")
        } catch (e: Exception) {
            Result.failure(e)
        } finally { snapshotMutex.unlock() }
    }
}
