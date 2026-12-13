package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ReviewedRule(val pattern: String, val existing: MerchantRuleEntity?)
class RuleChanged : IllegalStateException()

@Dao
interface MerchantRuleDao {

    @Query("SELECT * FROM merchant_rules ORDER BY createdAt DESC, id DESC")
    fun getAllRules(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY createdAt DESC, id DESC")
    suspend fun getAllRulesSync(): List<MerchantRuleEntity>

    @androidx.room.Transaction
    suspend fun saveReviewedRule(rule: MerchantRuleEntity, reviewed: ReviewedRule? = null): Long {
        if (rule.isRegex) return insertRule(rule)
        val current = getAllRulesSync().matchingRule(rule.merchantPattern)
        if (reviewed != null && (reviewed.existing != current ||
                !reviewed.pattern.trim().equals(rule.merchantPattern.trim(), true))) throw RuleChanged()
        // Reuse the stored pattern so Room replaces only this rule, preserving legacy variants.
        return insertRule(if (current == null) rule else rule.copy(merchantPattern = current.merchantPattern))
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: MerchantRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<MerchantRuleEntity>): List<Long>

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteRule(id: Long)
}
