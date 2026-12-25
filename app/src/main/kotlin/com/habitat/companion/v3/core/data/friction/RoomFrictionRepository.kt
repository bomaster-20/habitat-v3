package com.habitat.companion.v3.core.data.friction

import androidx.room.withTransaction
import com.habitat.companion.v3.core.data.db.FrictionCooldownEntity
import com.habitat.companion.v3.core.data.db.FrictionQuoteEntity
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.RuleBreakRecordEntity
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.data.timebank.TimeBankRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.friction.FrictionBypassOutcome
import com.habitat.companion.v3.core.domain.friction.FrictionConsequencePolicy
import com.habitat.companion.v3.core.domain.friction.FrictionCooldownRecord
import com.habitat.companion.v3.core.domain.friction.FrictionDefaultQuotes
import com.habitat.companion.v3.core.domain.friction.FrictionGateEngine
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.util.UUID

class RoomFrictionRepository(
    private val database: HabitatDatabase,
    private val preferences: AppPreferencesRepository,
    private val timeBankRepository: TimeBankRepository,
    private val eventBus: HabitatEventBus
) : FrictionRepository {

    private val quoteDao = database.frictionQuoteDao()
    private val ruleBreakDao = database.ruleBreakRecordDao()
    private val cooldownDao = database.frictionCooldownDao()

    override val warningDisplayConfig: Flow<WarningDisplayConfig> = preferences.warningDisplayConfig
    override val consequencePolicy: Flow<FrictionConsequencePolicy> = preferences.frictionConsequencePolicy

    override fun observeQuotes(): Flow<List<FrictionQuoteItem>> =
        quoteDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeRuleBreaks(): Flow<List<RuleBreakRecord>> =
        ruleBreakDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeCooldowns(): Flow<List<FrictionCooldownRecord>> =
        cooldownDao.observeAll().map { list -> list.map { it.toDomain() } }

    /**
     * Seeds default built-in quotes idempotently using IGNORE conflict strategy so user edits,
     * reorders, and disabled toggles are never overwritten. Never seeds fake rule breaks.
     */
    override suspend fun ensureDefaultQuotesSeeded() {
        val builtIns = FrictionDefaultQuotes.allBuiltIns().map { FrictionQuoteEntity.fromDomain(it) }
        quoteDao.insertIfAbsent(builtIns)
    }

    override suspend fun updateWarningDisplayConfig(config: WarningDisplayConfig) {
        preferences.setWarningDisplayConfig(config.sanitized())
    }

    override suspend fun updateConsequencePolicy(policy: FrictionConsequencePolicy) {
        preferences.setFrictionConsequencePolicy(policy.sanitized())
    }

    override suspend fun addQuote(pool: QuotePoolType, text: String, emoji: String): FrictionQuoteItem {
        ensureDefaultQuotesSeeded()
        val existing = quoteDao.getAllOnce().filter { it.pool == pool.name }
        val nextSort = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val item = FrictionQuoteItem(
            id = "custom_${UUID.randomUUID()}",
            pool = pool,
            text = text.trim(),
            emoji = emoji.trim(),
            enabled = true,
            sortOrder = nextSort,
            isBuiltIn = false
        )
        quoteDao.upsert(FrictionQuoteEntity.fromDomain(item))
        return item
    }

    override suspend fun updateQuote(item: FrictionQuoteItem): QuoteMutationResult {
        ensureDefaultQuotesSeeded()
        val current = quoteDao.getAllOnce().map { it.toDomain() }
        if (current.none { it.id == item.id }) {
            return QuoteMutationResult.Rejected("Quote '${item.id}' not found.")
        }
        val cleanText = item.text.trim()
        if (cleanText.isEmpty()) {
            return QuoteMutationResult.Rejected("Quote text cannot be blank.")
        }
        if (!item.enabled) {
            val validation = FrictionGateEngine.validateQuoteMutation(
                currentPool = current,
                targetQuoteId = item.id,
                delete = false,
                newEnabled = false
            )
            if (validation is QuoteMutationResult.Rejected) return validation
        }
        val sanitized = item.copy(text = cleanText, emoji = item.emoji.trim())
        quoteDao.upsert(FrictionQuoteEntity.fromDomain(sanitized))
        val updated = quoteDao.getAllOnce().map { it.toDomain() }
        return QuoteMutationResult.Allowed(updated)
    }

    override suspend fun toggleQuoteEnabled(id: String, enabled: Boolean): QuoteMutationResult {
        ensureDefaultQuotesSeeded()
        val current = quoteDao.getAllOnce().map { it.toDomain() }
        val validation = FrictionGateEngine.validateQuoteMutation(
            currentPool = current,
            targetQuoteId = id,
            delete = false,
            newEnabled = enabled
        )
        if (validation is QuoteMutationResult.Allowed) {
            validation.updatedPool.firstOrNull { it.id == id }?.let { updatedItem ->
                quoteDao.upsert(FrictionQuoteEntity.fromDomain(updatedItem))
            }
        }
        return validation
    }

    override suspend fun reorderQuotes(pool: QuotePoolType, orderedIds: List<String>) {
        ensureDefaultQuotesSeeded()
        val poolItems = quoteDao.getAllOnce().filter { it.pool == pool.name }
        val byId = poolItems.associateBy { it.id }
        val updated = buildList {
            var order = 0
            for (id in orderedIds) {
                val item = byId[id] ?: continue
                add(item.copy(sortOrder = order++))
            }
            for (remaining in poolItems.filterNot { it.id in orderedIds }) {
                add(remaining.copy(sortOrder = order++))
            }
        }
        if (updated.isNotEmpty()) {
            quoteDao.upsertAll(updated)
        }
    }

    /**
     * Deletes user-created quotes (unless it would empty the pool).
     * For built-in quotes, reverts text/emoji/enabled state to the canonical built-in default.
     */
    override suspend fun deleteNonBuiltInOrRevert(id: String): QuoteMutationResult {
        ensureDefaultQuotesSeeded()
        val current = quoteDao.getAllOnce().map { it.toDomain() }
        val target = current.firstOrNull { it.id == id }
            ?: return QuoteMutationResult.Rejected("Quote '$id' not found.")

        if (target.isBuiltIn) {
            val defaultItem = FrictionDefaultQuotes.allBuiltIns().firstOrNull { it.id == id }
                ?: return QuoteMutationResult.Rejected("Built-in default for '$id' unavailable.")
            quoteDao.upsert(FrictionQuoteEntity.fromDomain(defaultItem))
            return QuoteMutationResult.Allowed(quoteDao.getAllOnce().map { it.toDomain() })
        }

        val validation = FrictionGateEngine.validateQuoteMutation(
            currentPool = current,
            targetQuoteId = id,
            delete = true
        )
        if (validation is QuoteMutationResult.Allowed) {
            quoteDao.deleteById(id)
        }
        return validation
    }

    override suspend fun startGateSession(
        ruleId: FrictionRuleId,
        severity: FrictionSeverity,
        nowEpochMs: Long,
        seed: Long
    ): FrictionGateSession {
        ensureDefaultQuotesSeeded()
        val quotes = quoteDao.getAllOnce().map { it.toDomain() }
        val cfg = preferences.warningDisplayConfig.first()
        val session = FrictionGateEngine.startSession(
            ruleId = ruleId,
            severity = severity,
            quotes = quotes,
            warningConfig = cfg,
            nowEpochMs = nowEpochMs,
            seed = seed
        )
        eventBus.tryEmit(
            HabitatEvent.FrictionGateTriggered(
                requestedMinutes = session.requiredCountdownSeconds.toLong(),
                availableMinutes = 0L,
                quoteId = session.realityCheckQuote.id,
                timestampEpochMs = nowEpochMs,
                source = EventSource.FRICTION
            )
        )
        return session
    }

    override suspend fun checkCanSubmit(
        session: FrictionGateSession,
        typedInput: String,
        nowEpochMs: Long
    ): GateSubmitResult {
        val cooldown = cooldownDao.getByRuleId(session.ruleId.name)?.cooldownUntilEpochMs
        return FrictionGateEngine.canSubmit(
            session = session,
            typedInput = typedInput,
            nowEpochMs = nowEpochMs,
            activeCooldownUntilEpochMs = cooldown
        )
    }

    override suspend fun confirmGateBypass(
        session: FrictionGateSession,
        typedInput: String?,
        nowEpochMs: Long,
        zoneId: ZoneId,
        note: String,
        isSyntheticDev: Boolean
    ): Result<FrictionBypassOutcome> {
        val submitCheck = checkCanSubmit(session, typedInput.orEmpty(), nowEpochMs)
        if (submitCheck !is GateSubmitResult.Ready) {
            val message = when (submitCheck) {
                is GateSubmitResult.CountdownNotFinished ->
                    "Wait ${submitCheck.remainingSeconds}s more before submitting."
                is GateSubmitResult.QuoteMismatch ->
                    "Typed confession must match: \"${submitCheck.expectedText}\""
                is GateSubmitResult.CooldownActive ->
                    "Rule is on cooldown for ${submitCheck.remainingMs / 1000L}s."
                GateSubmitResult.Ready -> ""
            }
            return Result.failure(IllegalStateException(message))
        }

        val policy = preferences.frictionConsequencePolicy.first()
        val outcome = FrictionGateEngine.confirmBypass(
            session = session,
            typedInput = typedInput,
            policy = policy,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            note = note,
            isSyntheticDev = isSyntheticDev
        )

        database.withTransaction {
            ruleBreakDao.upsert(RuleBreakRecordEntity.fromDomain(outcome.record))
            outcome.cooldownUntilEpochMs?.let { until ->
                cooldownDao.upsert(
                    FrictionCooldownEntity(
                        ruleId = session.ruleId.name,
                        cooldownUntilEpochMs = until,
                        reason = note.ifBlank { session.ruleId.name },
                        isSyntheticDev = isSyntheticDev
                    )
                )
            }
            outcome.overrideDebtEntry?.let { debtEntry ->
                timeBankRepository.appendEntry(debtEntry)
            }
        }

        for (event in outcome.events) {
            eventBus.tryEmit(event)
        }
        return Result.success(outcome)
    }

    override suspend fun emitCurboxTamperAlert(
        groupId: String,
        changeKind: String,
        exactDiffAvailable: Boolean,
        nowEpochMs: Long,
        seed: Long
    ): FrictionQuoteItem {
        ensureDefaultQuotesSeeded()
        val quotes = quoteDao.getAllOnce().map { it.toDomain() }
        val callout = FrictionGateEngine.pickCurboxTamperCallout(quotes, seed)
        eventBus.tryEmit(
            HabitatEvent.CurboxTamperDetected(
                groupId = groupId,
                changeKind = "$changeKind | ${callout.text}",
                exactDiffAvailable = exactDiffAvailable,
                timestampEpochMs = nowEpochMs,
                source = EventSource.CURBOX
            )
        )
        return callout
    }

    override suspend fun hasActiveCooldown(nowEpochMs: Long, ruleId: FrictionRuleId?): Boolean {
        return if (ruleId != null) {
            val cd = cooldownDao.getByRuleId(ruleId.name)
            cd != null && cd.cooldownUntilEpochMs > nowEpochMs
        } else {
            cooldownDao.observeAll().first().any { it.cooldownUntilEpochMs > nowEpochMs }
        }
    }

    override suspend fun clearSyntheticDevRecords(): Int = database.withTransaction {
        val breaksDeleted = ruleBreakDao.deleteSyntheticDevRecords()
        val cooldownsDeleted = cooldownDao.deleteSyntheticDevCooldowns()
        breaksDeleted + cooldownsDeleted
    }
}
