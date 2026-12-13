package com.example.util

import com.example.data.effectiveCategoryLimits
import com.example.data.matchKey

import android.content.Context
import com.example.data.LedgerDeletion
import com.example.data.VaultAlias
import com.example.data.finishPendingRestore
import com.example.data.PendingRestore
import com.example.data.ExpenseDao
import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.InstrumentRuleDao
import com.example.data.InstrumentRuleEntity
import com.example.data.MerchantRuleDao
import com.example.data.MerchantRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object DatabaseBackupHelper {

    internal class VaultTooLargeException : IllegalArgumentException("Backup file exceeds maximum allowed size.")

    class VaultSaveException(cause: Exception) : Exception("Could not save the restored vault.", cause)

    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BITS = 128
    private const val IV_LENGTH_BYTES = 12
    private const val SALT_LENGTH_BYTES = 16
    internal const val MAX_VAULT_FILE_BYTES = 25 * 1024 * 1024
    internal const val MAX_DECOMPRESSED_JSON_BYTES = 50 * 1024 * 1024

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw RestoreSizeException(maxBytes == MAX_DECOMPRESSED_JSON_BYTES)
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
            lateinit var aliases: List<VaultAlias>
            lateinit var deletions: List<LedgerDeletion>
            lateinit var allRules: List<MerchantRuleEntity>
            lateinit var allInstrumentRules: List<InstrumentRuleEntity>
            lateinit var settings: ExpensePreferences.VaultSettings
            dao.restoreVaultRows {
                check(!preferences.restorePending) { "Finish the previous restore before backing up." }
                settings = preferences.vaultSettings()
                allRules = ruleDao?.getAllRulesSync() ?: emptyList()
                if (allRules.any { ExpenseEntity.isRefundCategory(it.assignedCategory) }) {
                    throw VaultOverlapException("Remove Refund and Reimbursement rules in Merchant Rules before backing up.")
                }
                allInstrumentRules = instrumentRuleDao?.getAllInstrumentsSync() ?: emptyList()
                allExpenses = dao.getAllExpensesSync()
                aliases = dao.getVaultAliases()
                deletions = dao.getLedgerDeletions()
                emptyList()
            }


            // Write JSON directly into GZIP: no full document tree, string or UTF-8 buffer.
            val plainBytes = ByteArrayOutputStream().use { baos ->
                GZIPOutputStream(baos).use { gzip ->
                    val bounded = object : OutputStream() {
                        private var remaining = MAX_DECOMPRESSED_JSON_BYTES
                        override fun write(b: Int) {
                            if (--remaining < 0) throw VaultTooLargeException()
                            gzip.write(b)
                        }
                        override fun write(bytes: ByteArray, off: Int, len: Int) {
                            remaining -= len
                            if (remaining < 0) throw VaultTooLargeException()
                            gzip.write(bytes, off, len)
                        }
                    }
                    android.util.JsonWriter(bounded.writer(Charsets.UTF_8).buffered()).use { json ->
                        json.beginObject()
                        json.name("version").value(BACKUP_VERSION.toLong())
                        json.name("exportTimestamp").value(System.currentTimeMillis())
                        json.name("aliases").beginArray()
                        for (alias in aliases) {
                            json.beginArray().value(alias.remoteId).value(alias.localId).endArray()
                        }
                        json.endArray()
                        json.name("ledgerDeletions").beginArray()
                        for (event in deletions) {
                            json.beginObject()
                            json.name("key").value(event.key)
                            json.name("month").value(event.month)
                            json.name("changedAt").value(event.changedAt)
                            json.name("deleted").value(event.deleted)
                            json.name("smsFingerprint").value(event.smsFingerprint)
                            json.name("smsTimestamp").value(event.recordedTime)
                            json.endObject()
                        }
                        json.endArray()
                        json.name("currency").value(settings.currency)
                        json.name("monthlySalary").value(settings.monthlySalary)
                        json.name("monthlyBudget").value(settings.monthlyBudget)
                        json.name("savingsGoal").value(settings.savingsGoal)
                        json.name("blacklistedMerchants").beginArray()
                        settings.blacklist.forEach { json.value(it) }
                        json.endArray()
                        json.name("categoryLimits").beginObject()
                        settings.limits.forEach { (cat, limit) -> json.name(cat).value(limit) }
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
                            exp.reconciledBillId?.let { json.name("reconciledBillId").value(it) }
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

            encryptPayload(plainBytes, passphrase, outputStream)

            Result.success(allExpenses.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class RefundAdjustment(
        val purchaseId: String, val refundId: String, val timestamp: Long,
        val currency: String, val before: Double, val amount: Double, val scheduledAt: Long? = null
    )
    data class RestoreCounts(val present: Int, val deleted: Int)

    data class RestorePreview(
        val rows: List<ExpenseEntity>,
        val changes: List<String>,
        val linkedPurchases: List<ExpenseEntity>,
        val adjustments: List<RefundAdjustment> = emptyList()
    )
    private class RestoreRemovalPreview(val preview: RestorePreview) : IllegalArgumentException()

    class RestoreSizeException(expanded: Boolean) : IllegalArgumentException(
        if (expanded) "Expanded backup exceeds 50 MiB. Choose a smaller Vault or another recovery point."
        else "Backup exceeds 25 MiB. Choose a smaller Vault or another recovery point."
    )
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
        onCounts: (RestoreCounts) -> Unit = {},
        confirmChanges: (suspend (RestorePreview) -> Boolean)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            inputStream.use {
                restoreWithPreview(decryptPayload(it, passphrase, allowLegacyWithoutHeader),
                    dao, preferences, ruleDao, instrumentRuleDao, preserveDeviceSmsIds, onCounts, confirmChanges)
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
        onCounts: (RestoreCounts) -> Unit = {},
        confirmChanges: (suspend (RestorePreview) -> Boolean)?
    ): Result<Int> {
        var approved: RestorePreview? = null
        while (true) {
            val result = restorePayload(payload, dao, preferences, ruleDao, instrumentRuleDao,
                preserveDeviceSmsIds, approved, confirmChanges != null, onCounts)
            val preview = (result.exceptionOrNull() as? RestoreRemovalPreview)?.preview ?: return result
            val accepted = confirmChanges?.invoke(preview)
            if (accepted != true) return Result.failure(RestoreCancelled())
            approved = preview
        }
    }

    private suspend fun restorePayload(
        decryptedBytes: ByteArray,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        instrumentRuleDao: InstrumentRuleDao?,
        preserveDeviceSmsIds: Boolean,
        approved: RestorePreview?,
        reviewSettings: Boolean,
        onCounts: (RestoreCounts) -> Unit,
        validateOnly: Boolean = false
    ): Result<Int> {
        return try {
            val payload = decodeVault(decryptedBytes, preferences, ruleDao != null, instrumentRuleDao != null, reviewSettings)
            val changes = payload.notices.toMutableList()
            if (validateOnly) return Result.success(payload.entitiesToInsert.size)
            var counts = RestoreCounts(0, 0)
            val insertedIds = try {
                dao.restoreVaultRows {
                    mergeVaultSettings(payload, preferences, ruleDao, instrumentRuleDao, reviewSettings, changes)
                    val identities = VaultIdentities()
                    val localAliases = dao.getVaultAliases()
                    for (alias in localAliases.asSequence() + payload.incomingAliases) identities.linkIds(alias.remoteId, alias.localId)
                    val localDeletions = dao.getLedgerDeletions()
                    val currentRows = dao.getAllExpensesSync()
                    identities.matchDeletedSms(localDeletions, currentRows, payload.incomingDeletions, payload.entitiesToInsert)
                    identities.matchDeletedSms(payload.incomingDeletions, payload.entitiesToInsert, localDeletions, currentRows)
                    val eventsByKey = identities.latestEvents(localDeletions.asSequence() + payload.incomingDeletions)
                    fun eventFor(id: String) = eventsByKey[identities.identity(id)]?.copy(key = id)
                    // A portable record has its own identity, even when two SMS bodies are identical.
                    fun blocked(row: ExpenseEntity): Boolean = LedgerDeletion.blocking(row,
                        listOfNotNull(eventFor(row.portableId), eventsByKey["reset:${row.monthKey}"]))
                    for (rows in listOf(currentRows, payload.entitiesToInsert)) {
                        if (rows.mapTo(hashSetOf()) { identities.identity(it.portableId) }.size != rows.size) {
                            throw VaultOverlapException("Several transactions share an identity. Review the original ledger before restoring.")
                        }
                    }
                    val removals = currentRows.filter(::blocked).sortedBy { it.id }
                    if (payload.incomingDeletions.isNotEmpty()) dao.saveLedgerDeletions(eventsByKey.values.toList())
                    val removedIds = removals.mapTo(hashSetOf()) { it.portableId }
                    for (refund in removals) {
                        val purchaseId = refund.refundPurchaseId ?: continue
                        if (purchaseId in removedIds) continue
                        dao.getExpenseByPortableId(purchaseId)?.let { purchase ->
                            dao.applyRefund(purchase.id, -(refund.sourceAmount ?: refund.amount))
                        }
                    }
                    removedIds.chunked(500).forEach { dao.detachRefunds(it) }
                    removals.map { it.id }.chunked(500).forEach { dao.deleteExpensesByIds(it) }
                    val blockedIncoming = payload.entitiesToInsert.filter(::blocked)
                    val blockedIds = blockedIncoming.mapTo(hashSetOf()) { it.portableId }
                    val blockedRefundAmounts = blockedIncoming.filter { it.refundPurchaseId != null }
                        .groupBy { it.refundPurchaseId }
                    val incomingIds = payload.entitiesToInsert.mapTo(hashSetOf()) { it.portableId }
                    val existingIds = currentRows.mapTo(hashSetOf()) { it.portableId }
                    val importRows = payload.entitiesToInsert.filterNot { it.portableId in blockedIds }.map { row ->
                        if (row.refundPurchaseId in blockedIds || row.refundPurchaseId in removedIds ||
                            (row.refundPurchaseId != null && eventFor(row.refundPurchaseId)?.deleted == true &&
                                row.refundPurchaseId !in incomingIds && row.refundPurchaseId !in existingIds)) {
                            row.copy(refundPurchaseId = null, isExcluded = false)
                        } else {
                            val refunds = blockedRefundAmounts[row.portableId].orEmpty()
                            if (refunds.isEmpty()) return@map row
                            val source = refunds.sumOf { it.sourceAmount ?: it.amount }
                            val display = row.sourceAmount?.takeIf { it > 0 }?.let { source * row.amount / it } ?: source
                            row.copy(
                                refundedAmount = (row.refundedAmount - display).coerceAtLeast(0.0),
                                sourceRefundedAmount = row.sourceRefundedAmount?.let { (it - source).coerceAtLeast(0.0) }
                            )
                        }
                    }
                    val existing = dao.getAllExpensesSync()
                    val byPortableId = existing.associateBy { identities.identity(it.portableId) }
                    val existingSms = VaultSmsIndex(existing)
                    val importedSms = VaultSmsIndex(importRows)
                    val matched = mutableMapOf<String, ExpenseEntity>()
                    for (row in importRows) {
                        val exact = byPortableId[identities.identity(row.portableId)]
                        if (exact != null) {
                            matched[row.portableId] = exact
                        } else {
                            val overlap = existingSms.nearby(row)
                            if (overlap.isNotEmpty()) {
                                if (overlap.size != 1 || importedSms.nearby(overlap.single()).size != 1) {
                                    throw VaultOverlapException("Several transactions match this vault. Restore it to an empty ledger to keep them all.")
                                }
                                if (overlap.single().timestamp != row.timestamp) {
                                    throw VaultOverlapException("Two similar messages have different times. Review the ledger or restore to an empty ledger to keep both.")
                                }
                                matched[row.portableId] = overlap.single()
                            }
                        }
                    }
                    val previousAliases = localAliases.associate { it.remoteId to it.localId }
                    for ((remote, local) in matched) {
                        if (remote != local.portableId) identities.linkIds(remote, local.portableId)
                    }
                    val changedAliases = identities.aliases.mapNotNull { (remote, local) ->
                        if (previousAliases[remote] == local) null else VaultAlias(remote, local)
                    }
                    if (changedAliases.isNotEmpty()) dao.saveVaultAliases(changedAliases)
                    val manualKeys = existing.filter { it.sender == "Manual" }.mapTo(mutableSetOf()) { it.timestamp to it.smsId }
                    var nextRestoredSmsId = minOf(dao.getLowestRestoredSmsId() ?: 0L,
                        importRows.minOfOrNull { it.smsId } ?: 0L) - 1L
                    val newExpenses = importRows.filterNot { it.portableId in matched }.map { row ->
                        row.copy(
                            smsId = if (!preserveDeviceSmsIds || (row.sender == "Manual" && row.smsId <= 0 &&
                                !manualKeys.add(row.timestamp to row.smsId))) nextRestoredSmsId-- else row.smsId,
                            refundPurchaseId = row.refundPurchaseId?.let { matched[it]?.portableId ?: it },
                            reconciledBillId = row.reconciledBillId?.let { matched[it]?.portableId ?: it }
                        )
                    }
                    counts = RestoreCounts(matched.size, blockedIncoming.size)
                    val adjustments = mutableListOf<RefundAdjustment>()
                    val inserted = dao.insertExpenses(newExpenses)
                    if (inserted.any { it == -1L }) {
                        throw VaultOverlapException("A transaction conflicts with this backup. Review the ledger before restoring.")
                    }
                    // An independently imported SMS can already exist without its recurring mark or bill link.
                    for (row in importRows) {
                        val payment = matched[row.portableId] ?: continue
                        if (!row.isRecurring || !row.supportsRecurring) continue
                        val billId = row.reconciledBillId?.let { matched[it]?.portableId ?: it }
                        if (payment.isRecurring && (billId == null || payment.reconciledBillId == billId)) continue
                        if (!payment.supportsRecurring || payment.reconciledBillId != null ||
                            (!reviewSettings && payment.isUserEdited)) {
                            throw VaultOverlapException("A recurring payment conflicts with a local edit. Review the payment before restoring.")
                        }
                        if (reviewSettings) {
                            val amount = Formatters.formatCurrency(payment.sourceAmount ?: payment.amount, payment.sourceCurrency ?: payment.currency)
                            val action = if (billId == null) "Mark recurring" else "Link to recurring bill"
                            changes += "$action · ${payment.monthKey} · $amount · ${payment.merchantOrRecipient} → ${row.merchantOrRecipient}"
                        }
                        if (billId == null) {
                            dao.updateIsRecurring(payment.id, true)
                            dao.updateMerchantName(payment.id, row.merchantOrRecipient)
                        } else {
                            if (payment.isRecurring) dao.stopRecurringBills(listOf(payment.id))
                            check(dao.linkRecurringPayment(payment.id, billId, row.merchantOrRecipient) == 1)
                        }
                    }
                    val now = System.currentTimeMillis()
                    val scheduled = mutableMapOf<String, Double>()
                    val linkedTotals = mutableMapOf<String, Double>()
                    for (credit in existing) {
                        val parent = credit.refundPurchaseId ?: continue
                        val amount = credit.sourceAmount ?: credit.amount
                        linkedTotals[parent] = (linkedTotals[parent] ?: 0.0) + amount
                        if (credit.timestamp > now) scheduled[parent] = (scheduled[parent] ?: 0.0) + amount
                    }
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
                        val amount = refund.sourceAmount ?: refund.amount
                        val currency = com.example.data.ExchangeRates.code(purchase.sourceCurrency ?: purchase.currency)
                        if (!refundRow.isRefundOrReversal || purchase.isRefundOrReversal ||
                            currency.isEmpty() || currency != com.example.data.ExchangeRates.code(refundRow.sourceCurrency ?: refundRow.currency) ||
                            currency != com.example.data.ExchangeRates.code(refund.sourceCurrency ?: refund.currency) ||
                            (refundRow.sourceAmount ?: refundRow.amount) != amount) {
                            throw VaultOverlapException("A refund and its purchase could not be matched safely.")
                        }
                        if (existingRefund != null) dao.linkRestoredRefund(refundRow.id, purchaseId)
                        val linked = (linkedTotals[purchaseId] ?: 0.0) + amount
                        linkedTotals[purchaseId] = linked
                        // Older excluded credits were deducted before explicit links existed.
                        // As in resolveLegacyExclusion, consume that adjustment only once.
                        if (identities.identity(purchaseId) !in byPortableId || existingRefund?.isExcluded == true) {
                            if (linked > (purchase.sourceRefundedAmount ?: purchase.refundedAmount) + 0.000001) {
                                throw VaultOverlapException("Linked refunds exceed the saved purchase adjustment. Review the original ledger before restoring.")
                            }
                        } else {
                            val remaining = (purchase.sourceAmount ?: purchase.amount) -
                                (purchase.sourceRefundedAmount ?: purchase.refundedAmount)
                            if (remaining + 0.000001 < amount) {
                                throw VaultOverlapException("A purchase already has a conflicting refund adjustment. Review it before restoring.")
                            }
                            if (reviewSettings) {
                                // Stored refunds include future credits. Preview only the reduction visible today.
                                val later = scheduled[purchaseId] ?: 0.0
                                val scheduledAt = refundRow.timestamp.takeIf { it > now }
                                adjustments += RefundAdjustment(purchaseId, refund.portableId, purchase.timestamp,
                                    purchase.sourceCurrency ?: purchase.currency, remaining + later, amount, scheduledAt)
                                if (scheduledAt != null) scheduled[purchaseId] = later + amount
                            }
                            dao.applyRefund(purchase.id, amount)
                        }
                    }
                    // Throwing here rolls back the whole Room transaction before asking for approval.
                    if (removals.isNotEmpty() || changes.isNotEmpty() || adjustments.isNotEmpty() || approved != null) {
                        val links = removals.mapNotNull { it.refundPurchaseId }.toSet()
                        val preview = RestorePreview(removals, changes, currentRows.filter { (it.portableId in links || it.refundPurchaseId in removedIds) && it.portableId !in removedIds }, adjustments)
                        if (preview != approved) throw RestoreRemovalPreview(preview)
                    }
                    // The flag may survive a rollback. Only replay the row committed with the ledger.
                    if (!preferences.restorePending) dao.clearPendingRestore()
                    dao.stageRestore(PendingRestore(
                        payload.parsedCurrency, payload.parsedSalary, payload.parsedBudget, payload.parsedSavingsGoal,
                        org.json.JSONArray(payload.parsedBlacklisted).toString(), JSONObject(payload.parsedCategoryLimits).toString()
                    ))
                    preferences.markRestorePending()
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

            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    preferences.finishPendingRestore(dao)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                throw VaultSaveException(e)
            }

            onCounts(counts)
            Result.success(successfulInserts)
        } catch (e: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Incorrect passphrase or corrupted backup file."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Caller owns the Room transaction and rolls these writes back if a preview is required.
    private suspend fun mergeVaultSettings(
        payload: VaultPayload,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        instrumentRuleDao: InstrumentRuleDao?,
        reviewSettings: Boolean,
        changes: MutableList<String>
    ) {
        if (reviewSettings) {
            if (payload.defaultCurrency != preferences.currency) changes += "Currency ${preferences.currency} → ${payload.defaultCurrency}"
            fun compare(label: String, old: Double, new: Double?) {
                if (new != null && old != new) changes +=
                    "$label ${Formatters.formatCurrency(old, preferences.currency)} → ${Formatters.formatCurrency(new, payload.defaultCurrency)}"
            }
            compare("Monthly salary", preferences.monthlySalary, payload.parsedSalary)
            compare("Monthly budget", preferences.monthlyBudget, payload.parsedBudget)
            compare("Savings goal", preferences.savingsGoal, payload.parsedSavingsGoal)
            val limits = preferences.getAllCategoryLimits()
            val merged = limits + payload.parsedCategoryLimits
            val before = effectiveCategoryLimits(limits)
            val after = effectiveCategoryLimits(merged)
            val variants = merged.entries.groupBy({ it.key.trim().lowercase() }, { it.value })
            payload.parsedCategoryLimits.filter { (key, value) -> limits[key] != value }
                .keys.map(String::trim).distinctBy { it.lowercase() }.forEach { name ->
                    val values = variants[name.lowercase()].orEmpty().filter { it > 0 }.distinct().sorted()
                    val old = before[name] ?: 0.0
                    val new = after[name] ?: 0.0
                    if (values.size > 1) {
                        val saved = Formatters.formatList(values.map { Formatters.formatCurrency(it, payload.defaultCurrency) })
                        changes += "$name limits · $saved. The lower limit applies until you edit it."
                    } else compare("$name limit", old, new)
                }
            val additions = payload.parsedBlacklisted.map(String::trim).filter(String::isNotEmpty).toSet() - preferences.getBlacklistedMerchants()
            if (additions.isNotEmpty()) changes += "Blacklist additions · ${additions.size}"
        }
        if (payload.rulesToInsert.isNotEmpty() && ruleDao != null) {
            // Use the same database ordering as live matching, including ties on creation time.
            val before = ruleDao.getAllRulesSync()
            val byPattern = before.associateBy { it.merchantPattern }
            // REPLACE would move unchanged rules ahead of more recent matches.
            val rulesToInsert = payload.rulesToInsert.filterNot { rule ->
                val old = byPattern[rule.merchantPattern]
                old != null && old.copy(id = rule.id, createdAt = rule.createdAt) == rule
            }
            ruleDao.insertRules(rulesToInsert)
            if (reviewSettings) {
                fun describe(r: MerchantRuleEntity) = listOf(com.example.data.MerchantRenameRule.describe(r.merchantPattern, r.isRegex),
                    r.normalizedAlias, r.assignedCategory).filter(String::isNotBlank).joinToString(" · ")
                val previous = before.groupBy { it.matchKey() }
                val affected = rulesToInsert.mapTo(mutableSetOf()) { it.matchKey() }
                for (rule in rulesToInsert) {
                    val old = byPattern[rule.merchantPattern] ?: continue
                    if (old.matchKey() != rule.matchKey()) {
                        affected += old.matchKey()
                        changes += "Remove rule · ${describe(old)}"
                    }
                }
                for ((key, group) in ruleDao.getAllRulesSync().groupBy { it.matchKey() }) {
                    if (key !in affected) continue
                    val old = previous[key].orEmpty()
                    val active = group.first()
                    val prior = old.firstOrNull()
                    if (group.map(::describe) == old.map(::describe)) continue
                    if (group.size > 1 || old.size > 1) {
                        val inactive = group.drop(1).joinToString("\n") { "Inactive · ${describe(it)}" }
                        changes += "Active rule · ${describe(active)}\n$inactive".trimEnd()
                    } else if (prior == null) changes += "Add rule · ${describe(active)}"
                    else changes += "Replace rule · ${describe(prior)} → ${describe(active)}"
                }
            }
        }
        if (payload.parsedInstruments.isNotEmpty() && instrumentRuleDao != null) {
            val instruments = instrumentRuleDao.getAllInstrumentsSync().toMutableList()
            val existingCount = instruments.size
            for (candidate in payload.parsedInstruments) {
                val matches = instruments.indices.filter {
                    InstrumentResolver.sameInstrumentRuleIdentity(instruments[it], candidate)
                }
                if (matches.isEmpty()) {
                    if (reviewSettings) changes += "Add instrument ${candidate.canonicalName}"
                    instruments += candidate
                    continue
                }
                val index = matches.singleOrNull() ?: throw VaultOverlapException(
                    "Multiple instruments match ${candidate.canonicalName}. Review their rules before restoring."
                )
                val current = instruments[index]
                val extra = candidate.getMarkerList().distinct() - current.getMarkerList().toSet()
                if (extra.isEmpty()) continue
                if (reviewSettings) changes += "Add SMS markers to ${current.canonicalName} · ${extra.joinToString()}"
                val merged = current.copy(markers = InstrumentRuleEntity.markersToString(current.getMarkerList() + extra))
                if (index < existingCount) instrumentRuleDao.updateInstrument(merged)
                instruments[index] = merged
            }
            if (instruments.size > existingCount) instrumentRuleDao.insertInstruments(instruments.drop(existingCount))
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

        val maxPayloadBytes = MAX_VAULT_FILE_BYTES - MAGIC_HEADER_V2.size -
            SALT_LENGTH_BYTES - IV_LENGTH_BYTES - TAG_LENGTH_BITS / 8
        if (plainBytes.size > maxPayloadBytes) throw VaultTooLargeException()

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
        val allBytes = inputStream.use { readBoundedBytes(it, MAX_VAULT_FILE_BYTES) }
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
                val payload = FileInputStream(pending).use { decryptPayload(it, secret, false) }
                // Decode every section before publishing or rotating a known-good snapshot.
                restorePayload(payload, dao, preferences, ruleDao, instrumentRuleDao,
                    deviceBound, null, false, {}, validateOnly = true).getOrThrow()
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

    class NoLocalSnapshot : IllegalStateException("No local snapshot available to restore.")

    data class RestoredSnapshot(val transactionCount: Int, val timestamp: Long)

    suspend fun restoreLatestLocalSnapshot(
        context: Context,
        dao: ExpenseDao,
        preferences: ExpensePreferences,
        ruleDao: MerchantRuleDao?,
        passphrase: String = "",
        instrumentRuleDao: InstrumentRuleDao? = null,
        onCounts: (RestoreCounts) -> Unit = {},
        confirmChanges: (suspend (RestorePreview) -> Boolean)? = null
    ): Result<RestoredSnapshot> = withContext(Dispatchers.IO) {
        snapshotMutex.lock()
        try {
            val snapshots = listLocalSnapshots(context)
            val candidates = if (passphrase.isEmpty()) snapshots.filter(::isDeviceSnapshot)
                else snapshots.filterNot(::isDeviceSnapshot).take(1)
            if (candidates.isEmpty()) throw NoLocalSnapshot()
            val secret = if (passphrase.isEmpty()) {
                com.example.security.SnapshotSecretStore(context).readOrCreate(allowCreation = false)
            } else passphrase
            var sizeFailure: RestoreSizeException? = null
            for (candidate in candidates) {
                val payload = try {
                    FileInputStream(candidate).use { decryptPayload(it, secret, !isDeviceSnapshot(candidate)) }
                } catch (_: java.io.IOException) {
                    continue
                } catch (_: java.security.GeneralSecurityException) {
                    continue
                } catch (e: RestoreSizeException) {
                    sizeFailure = e
                    continue
                } catch (_: IllegalArgumentException) {
                    continue
                }
                return@withContext restoreWithPreview(payload, dao, preferences, ruleDao,
                    instrumentRuleDao, isDeviceSnapshot(candidate), onCounts, confirmChanges)
                    .map { RestoredSnapshot(it, candidate.lastModified()) }
            }
            sizeFailure?.let { throw it }
            error("Could not unlock any available local snapshot.")
        } catch (e: Exception) {
            Result.failure(e)
        } finally { snapshotMutex.unlock() }
    }
}
