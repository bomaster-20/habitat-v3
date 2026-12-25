package com.habitat.companion.v3.core.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.habitat.companion.v3.core.domain.friction.FrictionCooldownRecord
import com.habitat.companion.v3.core.domain.friction.FrictionQuoteItem
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.friction.FrictionSeverity
import com.habitat.companion.v3.core.domain.friction.QuotePoolType
import com.habitat.companion.v3.core.domain.friction.RuleBreakRecord

@Entity(
    tableName = "friction_quotes",
    indices = [
        Index(value = ["pool"], name = "idx_friction_quotes_pool")
    ]
)
data class FrictionQuoteEntity(
    @PrimaryKey val id: String,
    val pool: String,
    val text: String,
    val emoji: String,
    val enabled: Boolean,
    val sortOrder: Int,
    val isBuiltIn: Boolean
) {
    fun toDomain(): FrictionQuoteItem = FrictionQuoteItem(
        id = id,
        pool = QuotePoolType.entries.firstOrNull { it.name == pool } ?: QuotePoolType.GATE_REALITY_CHECK,
        text = text,
        emoji = emoji,
        enabled = enabled,
        sortOrder = sortOrder,
        isBuiltIn = isBuiltIn
    )

    companion object {
        fun fromDomain(item: FrictionQuoteItem): FrictionQuoteEntity = FrictionQuoteEntity(
            id = item.id,
            pool = item.pool.name,
            text = item.text,
            emoji = item.emoji,
            enabled = item.enabled,
            sortOrder = item.sortOrder,
            isBuiltIn = item.isBuiltIn
        )
    }
}

@Entity(
    tableName = "rule_break_records",
    indices = [
        Index(value = ["ruleId"], name = "idx_rule_breaks_ruleId"),
        Index(value = ["isSyntheticDev"], name = "idx_rule_breaks_isSyntheticDev")
    ]
)
data class RuleBreakRecordEntity(
    @PrimaryKey val id: String,
    val ruleId: String,
    val severity: String,
    val epochMs: Long,
    val quoteShown: String,
    val typedQuoteUsed: String?,
    val cooldownUntilEpochMs: Long?,
    val debtMinutesApplied: Int,
    val note: String,
    val isSyntheticDev: Boolean
) {
    fun toDomain(): RuleBreakRecord = RuleBreakRecord(
        id = id,
        ruleId = FrictionRuleId.entries.firstOrNull { it.name == ruleId } ?: FrictionRuleId.EMERGENCY_OVERRIDE,
        severity = FrictionSeverity.entries.firstOrNull { it.name == severity } ?: FrictionSeverity.SEVERE,
        epochMs = epochMs,
        quoteShown = quoteShown,
        typedQuoteUsed = typedQuoteUsed,
        cooldownUntilEpochMs = cooldownUntilEpochMs,
        debtMinutesApplied = debtMinutesApplied,
        note = note,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(record: RuleBreakRecord): RuleBreakRecordEntity = RuleBreakRecordEntity(
            id = record.id,
            ruleId = record.ruleId.name,
            severity = record.severity.name,
            epochMs = record.epochMs,
            quoteShown = record.quoteShown,
            typedQuoteUsed = record.typedQuoteUsed,
            cooldownUntilEpochMs = record.cooldownUntilEpochMs,
            debtMinutesApplied = record.debtMinutesApplied,
            note = record.note,
            isSyntheticDev = record.isSyntheticDev
        )
    }
}

@Entity(
    tableName = "friction_cooldowns",
    indices = [
        Index(value = ["isSyntheticDev"], name = "idx_friction_cooldowns_isSyntheticDev")
    ]
)
data class FrictionCooldownEntity(
    @PrimaryKey val ruleId: String,
    val cooldownUntilEpochMs: Long,
    val reason: String,
    val isSyntheticDev: Boolean
) {
    fun toDomain(): FrictionCooldownRecord = FrictionCooldownRecord(
        ruleId = FrictionRuleId.entries.firstOrNull { it.name == ruleId } ?: FrictionRuleId.EMERGENCY_OVERRIDE,
        cooldownUntilEpochMs = cooldownUntilEpochMs,
        reason = reason,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(record: FrictionCooldownRecord): FrictionCooldownEntity = FrictionCooldownEntity(
            ruleId = record.ruleId.name,
            cooldownUntilEpochMs = record.cooldownUntilEpochMs,
            reason = record.reason,
            isSyntheticDev = record.isSyntheticDev
        )
    }
}
