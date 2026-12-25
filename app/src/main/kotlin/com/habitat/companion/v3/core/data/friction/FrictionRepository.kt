package com.habitat.companion.v3.core.data.friction

import com.habitat.companion.v3.core.domain.friction.FrictionBypassOutcome
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.friction.FrictionCooldownRecord
import com.habitat.companion.v3.core.domain.friction.FrictionGateSession
import com.habitat.companion.v3.core.domain.friction.FrictionQuoteItem
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.friction.FrictionSeverity
import com.habitat.companion.v3.core.domain.friction.GateSubmitResult
import com.habitat.companion.v3.core.domain.friction.QuoteMutationResult
import com.habitat.companion.v3.core.domain.friction.QuotePoolType
import com.habitat.companion.v3.core.domain.friction.RuleBreakRecord
import com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId

/**
 * Dedicated repository API for Anti-Bum Friction quotes, configs, gate sessions,
 * permanent rule-break records, and cooldowns.
 */
interface FrictionRepository {
    val warningDisplayConfig: Flow<WarningDisplayConfig>
    val consequencePolicy: Flow<FrictionConsequencePolicy>

    fun observeQuotes(): Flow<List<FrictionQuoteItem>>
    fun observeRuleBreaks(): Flow<List<RuleBreakRecord>>
    fun observeCooldowns(): Flow<List<FrictionCooldownRecord>>

    suspend fun ensureDefaultQuotesSeeded()

    suspend fun updateWarningDisplayConfig(config: WarningDisplayConfig)
    suspend fun updateConsequencePolicy(policy: FrictionConsequencePolicy)

    suspend fun addQuote(pool: QuotePoolType, text: String, emoji: String = ""): FrictionQuoteItem
    suspend fun updateQuote(item: FrictionQuoteItem): QuoteMutationResult
    suspend fun toggleQuoteEnabled(id: String, enabled: Boolean): QuoteMutationResult
    suspend fun reorderQuotes(pool: QuotePoolType, orderedIds: List<String>)
    suspend fun deleteNonBuiltInOrRevert(id: String): QuoteMutationResult

    suspend fun startGateSession(
        ruleId: FrictionRuleId,
        severity: FrictionSeverity,
        nowEpochMs: Long = System.currentTimeMillis(),
        seed: Long = nowEpochMs
    ): FrictionGateSession

    suspend fun checkCanSubmit(
        session: FrictionGateSession,
        typedInput: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): GateSubmitResult

    suspend fun confirmGateBypass(
        session: FrictionGateSession,
        typedInput: String?,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        note: String = "",
        isSyntheticDev: Boolean = false
    ): Result<FrictionBypassOutcome>

    suspend fun emitCurboxTamperAlert(
        groupId: String,
        changeKind: String,
        exactDiffAvailable: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
        seed: Long = nowEpochMs
    ): FrictionQuoteItem

    suspend fun hasActiveCooldown(
        nowEpochMs: Long = System.currentTimeMillis(),
        ruleId: FrictionRuleId? = null
    ): Boolean

    suspend fun clearSyntheticDevRecords(): Int
}
