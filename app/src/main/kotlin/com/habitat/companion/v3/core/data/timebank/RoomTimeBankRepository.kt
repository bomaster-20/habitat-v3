package com.habitat.companion.v3.core.data.timebank

import androidx.room.withTransaction
import com.habitat.companion.v3.core.data.db.ActiveBumSessionEntity
import com.habitat.companion.v3.core.data.db.FreeWeekdayPassEntity
import com.habitat.companion.v3.core.data.db.HabitatDatabase
import com.habitat.companion.v3.core.data.db.TimeBankEntryEntity
import com.habitat.companion.v3.core.data.preferences.AppPreferencesRepository
import com.habitat.companion.v3.core.domain.bus.EventSource
import com.habitat.companion.v3.core.domain.bus.HabitatEvent
import com.habitat.companion.v3.core.domain.bus.HabitatEventBus
import com.habitat.companion.v3.core.domain.timebank.EarnOutcome
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayEligibility
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.RelockOutcome
import com.habitat.companion.v3.core.domain.timebank.SpendOutcome
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEngine
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import com.habitat.companion.v3.core.domain.timebank.TimeBankSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs

class RoomTimeBankRepository(
    private val database: HabitatDatabase,
    private val preferences: AppPreferencesRepository,
    private val eventBus: HabitatEventBus
) : TimeBankRepository {

    private val entryDao = database.timeBankEntryDao()
    private val sessionDao = database.activeBumSessionDao()
    private val passDao = database.freeWeekdayPassDao()

    override val config: Flow<TimeBankConfig> = preferences.timeBankConfig

    override fun observeSnapshot(
        nowEpochMsProvider: () -> Long,
        zoneId: ZoneId
    ): Flow<TimeBankSnapshot> = combine(
        preferences.timeBankConfig,
        entryDao.observeAll(),
        sessionDao.observeActive(),
        passDao.observeAll()
    ) { cfg, entryEntities, activeEntity, passEntities ->
        TimeBankEngine.computeSnapshot(
            config = cfg,
            entries = entryEntities.map { it.toDomain() },
            activeSession = activeEntity?.toDomain(),
            freeWeekdayPasses = passEntities.map { it.toDomain() },
            nowEpochMs = nowEpochMsProvider(),
            zoneId = zoneId
        )
    }

    override fun observeEntries(): Flow<List<TimeBankEntry>> =
        entryDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeFreeWeekdayPasses(): Flow<List<FreeWeekdayPassRecord>> =
        passDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun updateConfig(config: TimeBankConfig) {
        preferences.setTimeBankConfig(config.sanitized())
    }

    override suspend fun earn(
        type: TimeBankEntryType,
        category: TimeBankCategory,
        requestedMinutes: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        note: String,
        referenceId: String?,
        routeToDebtFirst: Boolean,
        debtPaydownMultiplier: Double,
        routeToPiggyBank: Boolean,
        isSyntheticDev: Boolean
    ): EarnOutcome {
        val cfg = preferences.timeBankConfig.first()
        var outcome: EarnOutcome? = null
        var newBalance = 0L

        database.withTransaction {
            val existing = entryDao.getAllOnce().map { it.toDomain() }
            val result = TimeBankEngine.earn(
                config = cfg,
                existingEntries = existing,
                type = type,
                category = category,
                requestedMinutes = requestedMinutes,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId,
                note = note,
                referenceId = referenceId,
                routeToDebtFirst = routeToDebtFirst,
                debtPaydownMultiplier = debtPaydownMultiplier,
                routeToPiggyBank = routeToPiggyBank,
                isSyntheticDev = isSyntheticDev
            )
            val toInsert = buildList {
                result.debtPaydownEntry?.let { add(TimeBankEntryEntity.fromDomain(it)) }
                result.piggyBankEntry?.let { add(TimeBankEntryEntity.fromDomain(it)) }
                result.newEntry?.let { add(TimeBankEntryEntity.fromDomain(it)) }
            }
            if (toInsert.isNotEmpty()) {
                entryDao.upsertAll(toInsert)
            }
            val updatedEntries = entryDao.getAllOnce().map { it.toDomain() }
            newBalance = TimeBankEngine.computeSnapshot(
                config = cfg,
                entries = updatedEntries,
                activeSession = sessionDao.getActiveOnce()?.toDomain(),
                freeWeekdayPasses = passDao.getAllOnce().map { it.toDomain() },
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            ).todayAvailableMinutes.toLong()
            outcome = result
        }

        val finalOutcome = outcome!!
        val delta = finalOutcome.creditedMinutes.toLong()
        if (delta != 0L || finalOutcome.debtRepaidMinutes > 0 || finalOutcome.piggyDepositedMinutes > 0) {
            eventBus.tryEmit(
                HabitatEvent.BumTimeChanged(
                    deltaMinutes = delta,
                    newBalanceMinutes = newBalance,
                    reason = note.ifBlank { type.name },
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.TIME_BANK
                )
            )
        }
        return finalOutcome
    }

    override suspend fun earnFromFocus(
        completedFocusMinutes: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        referenceId: String?,
        isSyntheticDev: Boolean
    ): EarnOutcome {
        val cfg = preferences.timeBankConfig.first()
        val reward = TimeBankEngine.calculateFocusReward(completedFocusMinutes, cfg)
        if (reward <= 0) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = 0,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Focus session under minimum ${cfg.focusMinMinutes}m"
            )
        }
        return earn(
            type = TimeBankEntryType.FOCUS_EARN,
            category = TimeBankCategory.FOCUS,
            requestedMinutes = reward,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            note = "focus_min=${completedFocusMinutes.coerceAtLeast(0)}",
            referenceId = referenceId,
            isSyntheticDev = isSyntheticDev
        )
    }

    override suspend fun startBumSession(
        plannedMinutes: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        authorizedOverride: Boolean,
        note: String,
        isSyntheticDev: Boolean
    ): SpendOutcome {
        val cfg = preferences.timeBankConfig.first()
        var outcome: SpendOutcome? = null

        database.withTransaction {
            val existing = entryDao.getAllOnce().map { it.toDomain() }
            val active = sessionDao.getActiveOnce()?.toDomain()
            val result = TimeBankEngine.startBumSession(
                plannedMinutes = plannedMinutes,
                config = cfg,
                entries = existing,
                activeSession = active,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId,
                authorizedOverride = authorizedOverride,
                note = note,
                isSyntheticDev = isSyntheticDev
            )
            if (result is SpendOutcome.Success) {
                entryDao.upsert(TimeBankEntryEntity.fromDomain(result.spendEntry))
                sessionDao.upsert(ActiveBumSessionEntity.fromDomain(result.session))
            }
            outcome = result
        }

        val finalOutcome = outcome!!
        if (finalOutcome is SpendOutcome.Success) {
            eventBus.tryEmit(
                HabitatEvent.BumTimeChanged(
                    deltaMinutes = finalOutcome.spendEntry.deltaMinutes.toLong(),
                    newBalanceMinutes = finalOutcome.newAvailableMinutes.toLong(),
                    reason = note.ifBlank { "Bum Time session started" },
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.TIME_BANK
                )
            )
            if (authorizedOverride) {
                eventBus.tryEmit(
                    HabitatEvent.EmergencyOverrideUsed(
                        scope = "BUM_TIME_SESSION",
                        reason = note,
                        timestampEpochMs = nowEpochMs,
                        source = EventSource.TIME_BANK
                    )
                )
            }
        }
        return finalOutcome
    }

    override suspend fun earlyRelock(
        nowEpochMs: Long,
        zoneId: ZoneId
    ): RelockOutcome {
        val cfg = preferences.timeBankConfig.first()
        var outcome: RelockOutcome? = null
        var newBalance = 0L

        database.withTransaction {
            val active = sessionDao.getActiveOnce()?.toDomain()
            val existing = entryDao.getAllOnce().map { it.toDomain() }
            val result = TimeBankEngine.earlyRelockSession(
                session = active,
                entries = existing,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            if (result is RelockOutcome.Success && active != null) {
                result.refundEntry?.let { entryDao.upsert(TimeBankEntryEntity.fromDomain(it)) }
                sessionDao.deleteById(active.sessionId)
                val updatedEntries = entryDao.getAllOnce().map { it.toDomain() }
                newBalance = TimeBankEngine.computeSnapshot(
                    config = cfg,
                    entries = updatedEntries,
                    activeSession = null,
                    freeWeekdayPasses = passDao.getAllOnce().map { it.toDomain() },
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId
                ).todayAvailableMinutes.toLong()
            }
            outcome = result
        }

        val finalOutcome = outcome!!
        if (finalOutcome is RelockOutcome.Success && finalOutcome.refundMinutes > 0) {
            eventBus.tryEmit(
                HabitatEvent.BumTimeChanged(
                    deltaMinutes = finalOutcome.refundMinutes.toLong(),
                    newBalanceMinutes = newBalance,
                    reason = "Early re-lock refund (+${finalOutcome.refundMinutes}m)",
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.TIME_BANK
                )
            )
        }
        return finalOutcome
    }

    override suspend fun grantFreeWeekdayPass(
        isExamWeek: Boolean,
        allCurrentWeekRequiredTasksDone: Boolean,
        hasUnresolvedRuleBreakCooldown: Boolean,
        source: String,
        nowEpochMs: Long,
        zoneId: ZoneId,
        isSyntheticDev: Boolean
    ): FreeWeekdayEligibility {
        val cfg = preferences.timeBankConfig.first()
        var eligibility: FreeWeekdayEligibility? = null
        var updatedBalance = 0L

        database.withTransaction {
            val entries = entryDao.getAllOnce().map { it.toDomain() }
            val passes = passDao.getAllOnce().map { it.toDomain() }
            val snapshot = TimeBankEngine.computeSnapshot(
                config = cfg,
                entries = entries,
                activeSession = sessionDao.getActiveOnce()?.toDomain(),
                freeWeekdayPasses = passes,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            )
            val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
            val alreadyActive = snapshot.isWeekendToday || passes.any { it.localDateIso == todayIso }
            val result = TimeBankEngine.evaluateFreeWeekdayEligibility(
                isExamWeek = isExamWeek,
                allCurrentWeekRequiredTasksDone = allCurrentWeekRequiredTasksDone,
                hasUnresolvedRuleBreakCooldown = hasUnresolvedRuleBreakCooldown,
                passesUsedThisMonth = snapshot.freeWeekdaysUsedThisMonth,
                isAlreadyWeekendOrActive = alreadyActive,
                debtMinutes = snapshot.debtMinutes,
                config = cfg
            )
            if (result is FreeWeekdayEligibility.Eligible) {
                val passId = UUID.randomUUID().toString()
                val record = FreeWeekdayPassRecord(
                    id = passId,
                    localDateIso = todayIso,
                    grantedAtEpochMs = nowEpochMs,
                    source = source,
                    isSyntheticDev = isSyntheticDev
                )
                val marker = TimeBankEntry(
                    id = UUID.randomUUID().toString(),
                    epochMs = nowEpochMs,
                    localDateIso = todayIso,
                    type = TimeBankEntryType.FREE_WEEKDAY_PASS,
                    category = TimeBankCategory.BONUS,
                    deltaMinutes = 0,
                    note = "Free Weekday Pass granted ($source)",
                    referenceId = passId,
                    isSyntheticDev = isSyntheticDev
                )
                passDao.upsert(FreeWeekdayPassEntity.fromDomain(record))
                entryDao.upsert(TimeBankEntryEntity.fromDomain(marker))
                updatedBalance = snapshot.todayAvailableMinutes.toLong()
            }
            eligibility = result
        }

        val finalEligibility = eligibility!!
        if (finalEligibility is FreeWeekdayEligibility.Eligible) {
            eventBus.tryEmit(
                HabitatEvent.BumTimeChanged(
                    deltaMinutes = 0L,
                    newBalanceMinutes = updatedBalance,
                    reason = "Free Weekday Pass granted ($source)",
                    timestampEpochMs = nowEpochMs,
                    source = EventSource.TIME_BANK
                )
            )
        }
        return finalEligibility
    }

    override suspend fun recordRuleBreakPenalty(
        penaltyMinutes: Int,
        reason: String,
        referenceId: String?,
        nowEpochMs: Long,
        zoneId: ZoneId,
        isDebt: Boolean,
        isSyntheticDev: Boolean
    ): TimeBankEntry {
        val cleanMinutes = abs(penaltyMinutes)
        val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val entry = TimeBankEntry(
            id = UUID.randomUUID().toString(),
            epochMs = nowEpochMs,
            localDateIso = todayIso,
            type = if (isDebt) TimeBankEntryType.OVERRIDE_DEBT else TimeBankEntryType.RULE_BREAK_PENALTY,
            category = TimeBankCategory.SYSTEM,
            deltaMinutes = -cleanMinutes,
            note = reason,
            referenceId = referenceId,
            isSyntheticDev = isSyntheticDev
        )
        val cfg = preferences.timeBankConfig.first()
        var newBalance = 0L
        database.withTransaction {
            entryDao.upsert(TimeBankEntryEntity.fromDomain(entry))
            newBalance = TimeBankEngine.computeSnapshot(
                config = cfg,
                entries = entryDao.getAllOnce().map { it.toDomain() },
                activeSession = sessionDao.getActiveOnce()?.toDomain(),
                freeWeekdayPasses = passDao.getAllOnce().map { it.toDomain() },
                nowEpochMs = nowEpochMs,
                zoneId = zoneId
            ).todayAvailableMinutes.toLong()
        }
        eventBus.tryEmit(
            HabitatEvent.BumTimeChanged(
                deltaMinutes = -cleanMinutes.toLong(),
                newBalanceMinutes = newBalance,
                reason = reason,
                timestampEpochMs = nowEpochMs,
                source = EventSource.FRICTION
            )
        )
        return entry
    }

    override suspend fun appendEntry(entry: TimeBankEntry) {
        entryDao.upsert(TimeBankEntryEntity.fromDomain(entry))
    }

    override suspend fun clearSyntheticDevEntries(): Int = database.withTransaction {
        val entriesDeleted = entryDao.deleteSyntheticDevEntries()
        val sessionsDeleted = sessionDao.deleteSyntheticDevSessions()
        val passesDeleted = passDao.deleteSyntheticDevPasses()
        entriesDeleted + sessionsDeleted + passesDeleted
    }
}
