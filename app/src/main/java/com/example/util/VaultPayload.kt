package com.example.util

import com.example.data.ExpenseEntity
import com.example.data.ExpensePreferences
import com.example.data.ExpenseType
import com.example.data.InstrumentRuleEntity
import com.example.data.LedgerDeletion
import com.example.data.MerchantRuleEntity
import com.example.data.VaultAlias
import com.example.util.DatabaseBackupHelper.MAX_DECOMPRESSED_JSON_BYTES
import com.example.util.DatabaseBackupHelper.RestoreSizeException
import com.example.util.DatabaseBackupHelper.VaultOverlapException
import com.squareup.moshi.JsonReader
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import okio.buffer
import okio.source
import org.json.JSONObject

/** Fully validated before starting a restore transaction. Decoding never writes to the ledger. */
internal class VaultPayload(
    val incomingAliases: List<VaultAlias>,
    val incomingDeletions: List<LedgerDeletion>,
    val parsedCurrency: String?,
    val parsedSalary: Double?,
    val parsedBudget: Double?,
    val parsedSavingsGoal: Double?,
    val parsedBlacklisted: List<String>,
    val parsedCategoryLimits: Map<String, Double>,
    val rulesToInsert: List<MerchantRuleEntity>,
    val parsedInstruments: List<InstrumentRuleEntity>,
    val defaultCurrency: String,
    val entitiesToInsert: List<ExpenseEntity>,
    val notices: List<String>
)

internal fun decodeVault(
    decryptedBytes: ByteArray,
    preferences: ExpensePreferences,
    includeRules: Boolean,
    includeInstruments: Boolean,
    reviewSettings: Boolean
): VaultPayload {
    // Transparent GZIP decompression with legacy fallback
    val isGzip = decryptedBytes.size >= 2 &&
            decryptedBytes[0] == 0x1F.toByte() &&
            decryptedBytes[1] == 0x8B.toByte()

    fun reader(): JsonReader {
        val bytes = ByteArrayInputStream(decryptedBytes)
        val input = if (isGzip) GZIPInputStream(bytes) else bytes
        val bounded = object : okio.ForwardingSource(input.source()) {
            var remaining = MAX_DECOMPRESSED_JSON_BYTES.toLong()
            override fun read(sink: okio.Buffer, byteCount: Long): Long {
                val count = super.read(sink, minOf(byteCount, remaining + 1))
                if (count > remaining) throw RestoreSizeException(true)
                if (count > 0) remaining -= count
                return count
            }
        }
        return JsonReader.of(bounded.buffer())
    }

    // Legacy files may put currency after expenses. Read metadata first, then
    // decode one expense at a time without retaining a second copy of the ledger.
    val rootJson = JSONObject()
    val incomingAliases = mutableListOf<VaultAlias>()
    val incomingDeletions = mutableListOf<LedgerDeletion>()
    val monthPattern = Regex("[0-9]{4}-[0-9]{2}")
    val hashPattern = Regex("[a-f0-9]{64}")
    reader().use { json ->
        json.beginObject()
        var foundExpenses = false
        while (json.hasNext()) {
            val name = json.nextName()
            when (name) {
                "expenses" -> {
                    require(!foundExpenses && json.peek() == JsonReader.Token.BEGIN_ARRAY)
                    foundExpenses = true
                    json.skipValue()
                }
                "aliases" -> {
                    json.beginArray()
                    while (json.hasNext()) {
                        json.beginArray()
                        incomingAliases += VaultAlias(json.nextString(), json.nextString())
                        json.endArray()
                    }
                    json.endArray()
                }
                "ledgerDeletions" -> {
                    json.beginArray()
                    while (json.hasNext()) {
                        val event = JSONObject(json.nextSource().use { it.readUtf8() })
                        val key = event.getString("key")
                        val month = event.getString("month")
                        val changedAt = event.getLong("changedAt")
                        val fingerprint = event.getString("smsFingerprint")
                        val timestamp = event.getLong("smsTimestamp")
                        require(key.isNotBlank() && key.length <= 150 && month.matches(monthPattern))
                        require(changedAt > 0 && (fingerprint.isEmpty() || fingerprint.matches(hashPattern)))
                        require(timestamp >= 0)
                        incomingDeletions += LedgerDeletion(key, month, changedAt, event.getBoolean("deleted"), fingerprint, timestamp)
                    }
                    json.endArray()
                }
                "currency", "monthlySalary", "monthlyBudget", "savingsGoal", "blacklistedMerchants",
                "categoryLimits", "merchantRules", "instrumentRules" -> {
                    val raw = json.nextSource().use { it.readUtf8() }
                    rootJson.put(name, org.json.JSONTokener(raw).nextValue())
                }
                else -> json.skipValue()
            }
        }
        json.endObject()
        require(foundExpenses && json.peek() == JsonReader.Token.END_DOCUMENT)
    }

    fun storedAmount(value: Double, field: String): Double {
        require(value.isFinite() && value >= 0.0) { "Invalid $field value in backup." }
        return value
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
    val changes = mutableListOf<String>()
    val rulesToInsert = mutableListOf<MerchantRuleEntity>()
    if (rootJson.has("merchantRules") && includeRules) {
        val rulesArr = rootJson.getJSONArray("merchantRules")
        // Backups store newest first. Insert oldest first so the newest wins timestamp ties.
        for (i in rulesArr.length() - 1 downTo 0) {
            val rObj = rulesArr.getJSONObject(i)
            val category = rObj.getString("assignedCategory")
            if (ExpenseEntity.isRefundCategory(category)) {
                if (!reviewSettings) throw VaultOverlapException(
                    "A merchant rule uses a reserved refund category. Correct the rule before restoring."
                )
                changes += "Skip unsupported $category rule for ${rObj.getString("merchantPattern")}"
                continue
            }
            rulesToInsert.add(
                MerchantRuleEntity(
                    merchantPattern = rObj.getString("merchantPattern"),
                    assignedCategory = category,
                    normalizedAlias = rObj.optString("normalizedAlias", ""),
                    isRegex = rObj.optBoolean("isRegex", false)
                )
            )
        }
    }
    val parsedInstruments = mutableListOf<InstrumentRuleEntity>()
    if (rootJson.has("instrumentRules") && includeInstruments) {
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
    if (com.example.data.ExchangeRates.code(defaultCurrency) != com.example.data.ExchangeRates.code(preferences.currency) &&
        (preferences.getAllCategoryLimits().any { (key, value) -> value > 0 && key !in parsedCategoryLimits } ||
            (parsedSalary == null && preferences.monthlySalary > 0) ||
            (parsedSavingsGoal == null && preferences.savingsGoal > 0) ||
            (parsedBudget == null && preferences.monthlyBudget > 0))) {
        throw VaultOverlapException("Change currency to $defaultCurrency in Income & Savings Targets before restoring to keep your existing amounts in the correct currency.")
    }
    val entitiesToInsert = mutableListOf<ExpenseEntity>()
    fun readExpense(obj: JSONObject) {
        val type = ExpenseType.fromString(obj.optString("type"))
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
                reconciledBillId = obj.optString("reconciledBillId").takeIf { it.isNotBlank() },
                amount = storedAmount(obj.getDouble("amount"), "amount"),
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
                refundedAmount = storedAmount(obj.optDouble("refundedAmount", 0.0), "refundedAmount"),
                isReversal = obj.optBoolean("isReversal", false),
                isExcluded = obj.optBoolean("isExcluded", false),
                originalMerchant = obj.optString("originalMerchant", obj.optString("merchantOrRecipient", "Unknown")),
                sourceAmount = if (obj.has("sourceAmount")) storedAmount(obj.getDouble("sourceAmount"), "sourceAmount") else null,
                sourceCurrency = if (obj.has("sourceCurrency")) obj.getString("sourceCurrency") else null,
                sourceRefundedAmount = if (obj.has("sourceRefundedAmount")) storedAmount(obj.getDouble("sourceRefundedAmount"), "sourceRefundedAmount") else null
            )
        )
        val pendingConversion = restored.sourceAmount == null && restored.sourceCurrency != null
        val expense = if (pendingConversion) {
            com.example.data.ExchangeRates.project(restored, restored.currency, rate = null)
        } else restored
        entitiesToInsert.add(expense)
    }

    reader().use { json ->
        json.beginObject()
        while (json.hasNext()) {
            if (json.nextName() != "expenses") {
                json.skipValue()
                continue
            }
            json.beginArray()
            while (json.hasNext()) {
                readExpense(JSONObject(json.nextSource().use { it.readUtf8() }))
            }
            json.endArray()
            break
        }
    }

    return VaultPayload(
        incomingAliases, incomingDeletions, parsedCurrency, parsedSalary, parsedBudget, parsedSavingsGoal,
        parsedBlacklisted, parsedCategoryLimits, rulesToInsert, parsedInstruments, defaultCurrency, entitiesToInsert, changes
    )
}
