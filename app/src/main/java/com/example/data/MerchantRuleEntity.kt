package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "merchant_rules",
    indices = [
        Index(value = ["merchantPattern"], unique = true)
    ]
)
data class MerchantRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val merchantPattern: String,
    val assignedCategory: String,
    val normalizedAlias: String = "",
    @ColumnInfo(name = "isRegex", defaultValue = "0")
    val isRegex: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

// Only ordinary text patterns ignore outer stars. Special rename rules retain their scope.
internal fun MerchantRuleEntity.matchKey() = ruleKey(merchantPattern, isRegex)

private fun ruleKey(text: String, isRegex: Boolean): String {
    val pattern = text.trim()
    return when {
        isRegex -> "regex:$pattern"
        MerchantRenameRule.label(pattern) != pattern -> "special:${pattern.lowercase(java.util.Locale.ROOT)}"
        else -> "plain:${literalPattern(pattern).lowercase(java.util.Locale.ROOT)}"
    }
}

internal fun literalPattern(pattern: String) = pattern.trim().removePrefix("*").removeSuffix("*").trim()

internal fun List<MerchantRuleEntity>.matchingRule(pattern: String): MerchantRuleEntity? {
    val key = ruleKey(pattern, isRegex = false)
    // The unique storage index also requires review for an exact regex key collision.
    return firstOrNull { it.matchKey() == key }
        ?: firstOrNull { it.isRegex && it.merchantPattern == pattern.trim() }
}

internal fun matchesLiteralRule(pattern: String, merchant: String, sms: String): Boolean {
    val clean = literalPattern(pattern)
    if (clean.isEmpty()) return false
    val word = literalWord(clean)
    return word.containsMatchIn(merchant) || word.containsMatchIn(sms)
}

internal fun literalWord(clean: String) = Regex("(?<![A-Za-z0-9_])${Regex.escape(clean)}(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE)
