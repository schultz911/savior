package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun effectiveCategoryLimits(limits: Map<String, Double>): Map<String, Double> {
    val result = sortedMapOf<String, Double>(String.CASE_INSENSITIVE_ORDER)
    for ((raw, value) in limits) {
        if (value <= 0.0 || !value.isFinite()) continue
        val name = raw.trim()
        val display = if (ExpenseEntity.isSpendCategory(name)) ExpenseEntity.categoryDisplayName(name) else name
        result[display] = minOf(result[display] ?: value, value)
    }
    return result
}

class ExpensePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("spend_tracker_prefs", Context.MODE_PRIVATE)

    internal val restorePending get() = prefs.getBoolean("restore_pending", false)

    internal fun markRestorePending() {
        check(prefs.edit().putBoolean("restore_pending", true).commit())
    }

    internal fun restoreVaultSettings(
        currency: String?,
        salary: Double?,
        budget: Double?,
        savingsGoal: Double?,
        blacklistedMerchants: List<String>,
        categoryLimits: Map<String, Double>,
        replaceMatchingLimits: Boolean = false,
        finishRestore: Boolean = false
    ) {
        val editor = prefs.edit()
        currency?.let { editor.putString(KEY_CURRENCY, it) }
        salary?.let { editor.putLong(KEY_MONTHLY_SALARY, it.toBits()) }
        budget?.let { editor.putLong(KEY_MONTHLY_BUDGET, it.toBits()) }
        savingsGoal?.let { editor.putLong(KEY_SAVINGS_GOAL, it.toBits()) }
        if (blacklistedMerchants.isNotEmpty()) {
            editor.putStringSet(KEY_BLACKLISTED_MERCHANTS, getBlacklistedMerchants() +
                blacklistedMerchants.map(String::trim).filter(String::isNotBlank))
        }
        if (replaceMatchingLimits) editor.removeVariants(categoryLimits.keys)
        categoryLimits.forEach { (category, limit) ->
            editor.putLong(KEY_CATEGORY_LIMIT_PREFIX + category, limit.toBits())
        }
        if (finishRestore) {
            if (!editor.remove("restore_pending").commit()) {
                // A failed commit still changes the in-memory preferences.
                prefs.edit().putBoolean("restore_pending", true).apply()
                error("Could not persist restored settings")
            }
        } else editor.apply()
    }

    internal fun updateTargets(salary: Double, savingsGoal: Double, budget: Double) {
        prefs.edit()
            .putLong(KEY_MONTHLY_SALARY, salary.toBits())
            .putLong(KEY_SAVINGS_GOAL, savingsGoal.toBits())
            .putLong(KEY_MONTHLY_BUDGET, budget.toBits())
            .apply()
    }

    var currency: String
        get() = prefs.getString(KEY_CURRENCY, "₹") ?: "₹"
        set(value) = prefs.edit().putString(KEY_CURRENCY, value).apply()

    var monthlySalary: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_MONTHLY_SALARY, java.lang.Double.doubleToLongBits(0.0))
        )
        set(value) = prefs.edit().putLong(
            KEY_MONTHLY_SALARY,
            java.lang.Double.doubleToLongBits(value)
        ).apply()

    var savingsGoal: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_SAVINGS_GOAL, java.lang.Double.doubleToLongBits(0.0))
        )
        set(value) = prefs.edit().putLong(
            KEY_SAVINGS_GOAL,
            java.lang.Double.doubleToLongBits(value)
        ).apply()

    var monthlyBudget: Double
        get() = java.lang.Double.longBitsToDouble(
            prefs.getLong(KEY_MONTHLY_BUDGET, java.lang.Double.doubleToLongBits(0.0))
        )
        set(value) = prefs.edit().putLong(
            KEY_MONTHLY_BUDGET,
            java.lang.Double.doubleToLongBits(value)
        ).apply()

    var isPersistentNotificationEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATION_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATION_ENABLED, value).apply()

    var lastSyncTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    private val _hasCompletedInboxScan = MutableStateFlow(prefs.getBoolean(KEY_COMPLETED_INBOX_SCAN, false))
    val hasCompletedInboxScan = _hasCompletedInboxScan.asStateFlow()

    internal fun markInboxScanCompleted() {
        prefs.edit().putBoolean(KEY_COMPLETED_INBOX_SCAN, true).apply()
        _hasCompletedInboxScan.value = true
    }

    var openRouterApiKey: String
        get() {
            val encrypted = prefs.getString(KEY_OPENROUTER_API_KEY_ENC, null)
            if (!encrypted.isNullOrBlank()) {
                decryptSecret(encrypted)?.let { return it.trim() }
            }
            val legacy = (prefs.getString(KEY_OPENROUTER_API_KEY, "") ?: "").trim()
            if (legacy.isNotEmpty()) {
                // Opportunistically migrate legacy plaintext key into Keystore-encrypted storage
                encryptSecret(legacy)?.let { cipherB64 ->
                    prefs.edit()
                        .putString(KEY_OPENROUTER_API_KEY_ENC, cipherB64)
                        .remove(KEY_OPENROUTER_API_KEY)
                        .apply()
                }
            }
            return legacy
        }
        set(value) {
            val clean = value.trim()
            if (clean.isEmpty()) {
                prefs.edit()
                    .remove(KEY_OPENROUTER_API_KEY_ENC)
                    .remove(KEY_OPENROUTER_API_KEY)
                    .apply()
                return
            }
            val encrypted = encryptSecret(clean)
            if (encrypted != null) {
                prefs.edit()
                    .putString(KEY_OPENROUTER_API_KEY_ENC, encrypted)
                    .remove(KEY_OPENROUTER_API_KEY)
                    .apply()
            } else {
                android.util.Log.e("ExpensePreferences", "Secure API key storage unavailable")
            }
        }

    private fun getOrCreateApiKeyCipherKey(): javax.crypto.SecretKey? {
        return try {
            val keyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(API_KEY_KEYSTORE_ALIAS, null) as? javax.crypto.SecretKey
            if (existing != null) return existing
            val keyGen = javax.crypto.KeyGenerator.getInstance(
                android.security.keystore.KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            val spec = android.security.keystore.KeyGenParameterSpec.Builder(
                API_KEY_KEYSTORE_ALIAS,
                android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or
                    android.security.keystore.KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptSecret(plain: String): String? {
        return try {
            val key = getOrCreateApiKeyCipherKey() ?: return null
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            android.util.Base64.encodeToString(combined, android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptSecret(encoded: String): String? {
        return try {
            val key = getOrCreateApiKeyCipherKey() ?: return null
            val combined = android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
            if (combined.size < 14) return null
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen <= 0 || combined.size <= 1 + ivLen) return null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    var openRouterModel: String
        get() = prefs.getString(KEY_OPENROUTER_MODEL, "anthropic/claude-haiku-5.5")?.takeIf { it.isNotBlank() } ?: "anthropic/claude-haiku-5.5"
        set(value) = prefs.edit().putString(KEY_OPENROUTER_MODEL, value.trim()).apply()

    var useOnDeviceAi: Boolean?
        get() = if (prefs.contains("on_device_ai")) prefs.getBoolean("on_device_ai", true) else null
        set(value) {
            val editor = prefs.edit()
            if (value == null) editor.remove("on_device_ai") else editor.putBoolean("on_device_ai", value)
            editor.apply()
        }

    fun getCategoryLimit(category: String): Double =
        effectiveCategoryLimits(getAllCategoryLimits())[category.trim()] ?: 0.0

    private fun SharedPreferences.Editor.removeVariants(categories: Set<String>) {
        val names = categories.mapTo(sortedSetOf(String.CASE_INSENSITIVE_ORDER)) { it.trim() }
        getAllCategoryLimits().keys.filter { it.trim() in names }
            .forEach { remove(KEY_CATEGORY_LIMIT_PREFIX + it) }
    }

    fun setCategoryLimit(category: String, limit: Double) = setCategoryLimits(mapOf(category to limit))

    internal fun setCategoryLimits(limits: Map<String, Double>) {
        val editor = prefs.edit()
        editor.removeVariants(limits.keys)
        for ((category, limit) in limits) {
            if (limit > 0) editor.putLong(KEY_CATEGORY_LIMIT_PREFIX + category.trim(), limit.toBits())
        }
        editor.apply()
    }

    internal data class VaultSettings(
        val currency: String, val monthlySalary: Double, val monthlyBudget: Double,
        val savingsGoal: Double, val blacklist: List<String>, val limits: Map<String, Double>
    )

    internal fun vaultSettings(): VaultSettings {
        val all = prefs.all
        fun amount(key: String) = Double.fromBits(all[key] as? Long ?: 0L)
        return VaultSettings(all[KEY_CURRENCY] as? String ?: "₹", amount(KEY_MONTHLY_SALARY),
            amount(KEY_MONTHLY_BUDGET), amount(KEY_SAVINGS_GOAL),
            (all[KEY_BLACKLISTED_MERCHANTS] as? Set<*>)?.filterIsInstance<String>().orEmpty(),
            categoryLimits(all))
    }

    fun getAllCategoryLimits(): Map<String, Double> = categoryLimits(prefs.all)

    private fun categoryLimits(all: Map<String, *>): Map<String, Double> {
        val limits = mutableMapOf<String, Double>()
        for ((key, value) in all) {
            if (key.startsWith(KEY_CATEGORY_LIMIT_PREFIX) && value is Long) {
                val cat = key.removePrefix(KEY_CATEGORY_LIMIT_PREFIX)
                limits[cat] = java.lang.Double.longBitsToDouble(value)
            }
        }
        return limits
    }

    // ==========================================
    // Merchant Categorization Memory
    // ==========================================
    fun saveMerchantCategory(merchant: String, category: String) {
        val norm = normalizeMerchantKey(merchant)
        if (norm.isNotBlank()) {
            prefs.edit().putString(KEY_MERCHANT_CAT_PREFIX + norm, category)
                .putBoolean("manual_category_$norm", true).apply()
        }
    }

    internal fun clearLegacyRuleCategory(merchant: String, category: String) {
        val norm = normalizeMerchantKey(merchant)
        if (!prefs.getBoolean("manual_category_$norm", false) && getMerchantCategory(merchant) == category) {
            prefs.edit().remove(KEY_MERCHANT_CAT_PREFIX + norm).apply()
        }
    }

    fun getMerchantCategory(merchant: String): String? {
        val norm = normalizeMerchantKey(merchant)
        if (norm.isBlank()) return null
        return prefs.getString(KEY_MERCHANT_CAT_PREFIX + norm, null)
    }

    // ==========================================
    // Merchant Blacklisting
    // ==========================================
    fun getBlacklistedMerchants(): Set<String> {
        return prefs.getStringSet(KEY_BLACKLISTED_MERCHANTS, emptySet()) ?: emptySet()
    }

    fun blacklistMerchant(merchant: String) {
        val norm = merchant.trim()
        if (norm.isBlank()) return
        val current = getBlacklistedMerchants().toMutableSet()
        current.add(norm)
        prefs.edit().putStringSet(KEY_BLACKLISTED_MERCHANTS, current).apply()
    }

    fun unblacklistMerchant(merchant: String) {
        val norm = merchant.trim()
        val current = getBlacklistedMerchants().toMutableSet()
        val removed = current.removeIf { it.equals(norm, ignoreCase = true) }
        if (removed) {
            prefs.edit().putStringSet(KEY_BLACKLISTED_MERCHANTS, current).apply()
        }
    }

    var isBiometricLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, value).apply()

    var isPrivacyShieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_SHIELD, false)
        set(value) = prefs.edit().putBoolean(KEY_PRIVACY_SHIELD, value).apply()

    var lockTimeoutSeconds: Int
        get() = prefs.getInt(KEY_LOCK_TIMEOUT, 0)
        set(value) = prefs.edit().putInt(KEY_LOCK_TIMEOUT, value).apply()

    var themeMode: String
        get() = prefs.getString("savio_theme_mode", "system") ?: "system"
        set(value) = prefs.edit().putString("savio_theme_mode", value).apply()

    private fun normalizeMerchantKey(merchant: String): String {
        return merchant.trim().lowercase()
    }

    // ==========================================
    // Ignored Recurring Radar Merchants
    // ==========================================
    fun getIgnoredRecurringMerchants(): Set<String> {
        return prefs.getStringSet(KEY_IGNORED_RECURRING_MERCHANTS, emptySet()) ?: emptySet()
    }


    fun removeIgnoredRecurringMerchant(merchant: String) {
        val norm = merchant.trim()
        val current = getIgnoredRecurringMerchants().toMutableSet()
        val removed = current.removeIf { it.equals(norm, ignoreCase = true) }
        if (removed) {
            prefs.edit().putStringSet(KEY_IGNORED_RECURRING_MERCHANTS, current).apply()
        }
    }

    // ==========================================
    // Velocity & Anomaly Guardrails
    // ==========================================
    var isVelocityAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_VELOCITY_ALERTS, true)
        set(value) = prefs.edit().putBoolean(KEY_VELOCITY_ALERTS, value).apply()

    var isAnomalyAlertsEnabled: Boolean
        get() = prefs.getBoolean(KEY_ANOMALY_ALERTS, true)
        set(value) = prefs.edit().putBoolean(KEY_ANOMALY_ALERTS, value).apply()

    var isWeeklyDigestEnabled: Boolean
        get() = prefs.getBoolean(KEY_WEEKLY_DIGEST, true)
        set(value) = prefs.edit().putBoolean(KEY_WEEKLY_DIGEST, value).apply()

    companion object {
        private const val KEY_CURRENCY = "key_currency"
        private const val KEY_MONTHLY_SALARY = "key_monthly_salary"
        private const val KEY_SAVINGS_GOAL = "key_savings_goal"
        private const val KEY_MONTHLY_BUDGET = "key_monthly_budget"
        private const val KEY_NOTIFICATION_ENABLED = "key_notification_enabled"
        private const val KEY_COMPLETED_INBOX_SCAN = "key_completed_inbox_scan"
        private const val KEY_LAST_SYNC = "key_last_sync"
        private const val KEY_OPENROUTER_API_KEY = "key_openrouter_api_key"
        private const val KEY_OPENROUTER_API_KEY_ENC = "key_openrouter_api_key_enc"
        private const val API_KEY_KEYSTORE_ALIAS = "savio_openrouter_api_key_v1"
        private const val KEY_OPENROUTER_MODEL = "key_openrouter_model"
        private const val KEY_CATEGORY_LIMIT_PREFIX = "cat_limit_"
        private const val KEY_MERCHANT_CAT_PREFIX = "merchant_cat_"
        private const val KEY_BLACKLISTED_MERCHANTS = "key_blacklisted_merchants"
        private const val KEY_IGNORED_RECURRING_MERCHANTS = "key_ignored_recurring_merchants"
        private const val KEY_BIOMETRIC_LOCK = "key_biometric_lock"
        private const val KEY_PRIVACY_SHIELD = "key_privacy_shield"
        private const val KEY_LOCK_TIMEOUT = "key_lock_timeout"
        private const val KEY_VELOCITY_ALERTS = "key_velocity_alerts"
        private const val KEY_ANOMALY_ALERTS = "key_anomaly_alerts"
        private const val KEY_WEEKLY_DIGEST = "key_weekly_digest"
    }
}
