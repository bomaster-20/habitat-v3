package com.habitat.companion.v3.core.domain.rpg

import kotlin.math.roundToInt

/**
 * Pure-Kotlin Wave 10B Boss lifecycle, damage, Mega-Boss promotion, prestige rollover,
 * and daily missed-habit retaliation engine.
 *
 * ZERO `android.*` imports, ZERO `System.currentTimeMillis()`, ZERO `ZoneId.systemDefault()`.
 */
object BossEngine {

    const val MAX_RECENT_DAMAGE_LOG: Int = 100
    const val MAX_PRESTIGE_SCALING_CYCLES: Int = 10
    const val PRESTIGE_HP_STEP: Double = 0.15

    fun initializeRoster(
        pack: BossStoryPack = DefaultBossCatalog.defaultPack,
        nowEpochMs: Long,
        prestigeCycle: Int = 0,
        config: BossConfig = BossConfig()
    ): ActiveBossState? {
        val first = pack.bosses.minByOrNull { it.weekIndex } ?: return null
        return activateBoss(first, nowEpochMs, prestigeCycle, config)
    }

    fun activateBoss(
        definition: BossDefinition,
        nowEpochMs: Long,
        prestigeCycle: Int = 0,
        config: BossConfig = BossConfig()
    ): ActiveBossState {
        val cfg = config.sanitized()
        val cycleScale = prestigeHpMultiplier(prestigeCycle)
        val scaledHp = (definition.baseMaxHp * cycleScale).roundToInt().coerceAtLeast(1)
        val boundedTb = definition.baseTimeBankRewardMinutes.coerceIn(0, cfg.maxTimeBankBountyMinutes)
        return ActiveBossState(
            bossId = definition.bossId,
            definition = definition,
            effectiveMaxHp = scaledHp,
            currentHp = scaledHp,
            effectiveTier = definition.baseTier,
            status = BossStatus.ACTIVE,
            isPromotedMegaBoss = false,
            promotedExamWindowKey = null,
            effectiveXpReward = definition.baseXpReward.coerceAtLeast(1),
            effectiveGoldReward = definition.baseGoldReward.coerceAtLeast(1),
            effectiveTimeBankRewardMinutes = boundedTb,
            activatedAtEpochMs = nowEpochMs,
            defeatedAtEpochMs = null,
            bountyRpgAwarded = false,
            bountyTimeBankAwarded = false
        )
    }

    fun damageForSource(source: BossDamageSource, config: BossConfig = BossConfig()): Int {
        val cfg = config.sanitized()
        return (cfg.baseDamageFor(source) * cfg.damageMultiplier).roundToInt().coerceAtLeast(1)
    }

    /**
     * Applies idempotent damage to [state], clamping HP at `0` and transitioning
     * `ACTIVE -> DEFEATED` strictly once (`defeatedNow == true`).
     */
    fun applyDamage(
        state: ActiveBossState?,
        seenDamageRefs: Set<String>,
        source: BossDamageSource,
        rawDamage: Int,
        referenceId: String,
        nowEpochMs: Long,
        config: BossConfig = BossConfig()
    ): BossDamageOutcome {
        if (state == null || state.status != BossStatus.ACTIVE) return BossDamageOutcome.NoActiveBoss
        val cleanRef = referenceId.trim()
        if (cleanRef.isNotEmpty() && cleanRef in seenDamageRefs) {
            return BossDamageOutcome.SkippedDuplicate(cleanRef)
        }
        val applied = rawDamage.coerceAtLeast(0)
        if (applied == 0) return BossDamageOutcome.IgnoredInvalid

        val prevHp = state.currentHp.coerceIn(0, state.effectiveMaxHp)
        val newHp = (prevHp - applied).coerceAtLeast(0)
        val defeatedNow = prevHp > 0 && newHp == 0
        val nextState = state.copy(
            currentHp = newHp,
            status = if (defeatedNow) BossStatus.DEFEATED else state.status,
            defeatedAtEpochMs = if (defeatedNow) nowEpochMs else state.defeatedAtEpochMs
        )
        return BossDamageOutcome.Damaged(
            previousHp = prevHp,
            newHp = newHp,
            appliedDamage = prevHp - newHp,
            defeatedNow = defeatedNow,
            state = nextState
        )
    }

    /**
     * Promotes the active boss into an Exam-Week [BossTier.MEGA_BOSS] strictly once per
     * [examWindowKey], preserving proportional HP progress so earned work is never lost.
     */
    fun promoteToMegaBoss(
        state: ActiveBossState?,
        examWindowKey: String,
        prestigeCycle: Int = 0,
        config: BossConfig = BossConfig()
    ): MegaBossPromotionResult? {
        if (state == null || state.status != BossStatus.ACTIVE) return null
        val cleanKey = examWindowKey.trim()
        if (cleanKey.isEmpty()) return MegaBossPromotionResult(state, promotedNow = false)
        if (state.isPromotedMegaBoss && state.promotedExamWindowKey == cleanKey) {
            return MegaBossPromotionResult(state, promotedNow = false)
        }
        if (state.isPromotedMegaBoss) {
            return MegaBossPromotionResult(state, promotedNow = false)
        }

        val cfg = config.sanitized()
        val ratio = if (state.effectiveMaxHp > 0) {
            (state.currentHp.toDouble() / state.effectiveMaxHp.toDouble()).coerceIn(0.0, 1.0)
        } else {
            1.0
        }
        val baseScaledHp = state.definition.baseMaxHp * prestigeHpMultiplier(prestigeCycle)
        val megaMaxHp = (baseScaledHp * cfg.megaBossHpMultiplier).roundToInt().coerceAtLeast(state.effectiveMaxHp)
        val preservedHp = (ratio * megaMaxHp).roundToInt().coerceIn(
            minimumValue = if (state.currentHp > 0) 1 else 0,
            maximumValue = megaMaxHp
        )
        val megaXp = (state.definition.baseXpReward * cfg.megaBossRewardMultiplier).roundToInt().coerceAtLeast(1)
        val megaGold = (state.definition.baseGoldReward * cfg.megaBossRewardMultiplier).roundToInt().coerceAtLeast(1)
        val megaTb = (state.definition.baseTimeBankRewardMinutes * cfg.megaBossRewardMultiplier)
            .roundToInt()
            .coerceIn(0, cfg.maxTimeBankBountyMinutes)

        return MegaBossPromotionResult(
            state = state.copy(
                effectiveMaxHp = megaMaxHp,
                currentHp = preservedHp,
                effectiveTier = BossTier.MEGA_BOSS,
                isPromotedMegaBoss = true,
                promotedExamWindowKey = cleanKey,
                effectiveXpReward = megaXp,
                effectiveGoldReward = megaGold,
                effectiveTimeBankRewardMinutes = megaTb
            ),
            promotedNow = true
        )
    }

    /**
     * Advances sequentially to the next undefeated boss in `weekIndex` order.
     * Returns `null` when all bosses in [pack] are cleared (`allBossesCompleted`).
     */
    fun advanceAfterDefeat(
        pack: BossStoryPack,
        defeatedBossId: String,
        defeatedIds: Set<String>,
        prestigeCycle: Int,
        nowEpochMs: Long,
        config: BossConfig = BossConfig()
    ): ActiveBossState? {
        val allClearedIds = defeatedIds + defeatedBossId
        val nextDef = pack.bosses
            .sortedBy { it.weekIndex }
            .firstOrNull { it.bossId !in allClearedIds }
            ?: return null
        return activateBoss(nextDef, nowEpochMs, prestigeCycle, config)
    }

    fun startNextPrestigeCycle(
        pack: BossStoryPack,
        currentPrestigeCycle: Int,
        nowEpochMs: Long,
        config: BossConfig = BossConfig()
    ): Pair<Int, ActiveBossState?> {
        val nextCycle = currentPrestigeCycle.coerceAtLeast(0) + 1
        return nextCycle to initializeRoster(pack, nowEpochMs, nextCycle, config)
    }

    /**
     * Evaluates once-per-local-day missed-habit retaliation HP damage (`5 HP/miss`, capped `25/day`).
     */
    fun evaluateMissedHabitRetaliation(
        missedHabitCount: Int,
        lastRetaliationDateIso: String?,
        todayDateIso: String,
        config: BossConfig = BossConfig()
    ): BossRetaliationOutcome {
        if (lastRetaliationDateIso == todayDateIso) {
            return BossRetaliationOutcome.SkippedAlreadyRetaliatedToday
        }
        val missed = missedHabitCount.coerceAtLeast(0)
        if (missed == 0) {
            return BossRetaliationOutcome.SkippedZeroMissed
        }
        val cfg = config.sanitized()
        val hpDamage = (missed.toLong() * cfg.habitMissHpPenalty.toLong())
            .coerceAtMost(cfg.dailyRetaliationHpCap.toLong())
            .toInt()
        if (hpDamage <= 0) return BossRetaliationOutcome.SkippedZeroMissed
        return BossRetaliationOutcome.Applied(
            missedCount = missed,
            hpDamage = hpDamage,
            localDateIso = todayDateIso
        )
    }

    fun bountyRpgReferenceId(bossId: String, prestigeCycle: Int = 0): String =
        if (prestigeCycle <= 0) "boss:$bossId" else "boss:$bossId:c$prestigeCycle"

    fun bountyTimeBankReferenceId(bossId: String, prestigeCycle: Int = 0): String =
        if (prestigeCycle <= 0) "boss_timebank:$bossId" else "boss_timebank:$bossId:c$prestigeCycle"

    fun buildSnapshot(
        pack: BossStoryPack,
        activeBoss: ActiveBossState?,
        defeatedBossIds: Set<String>,
        prestigeCycle: Int,
        lastRetaliationDateIso: String?,
        recentDamageLog: List<BossDamageRecord>
    ): BossRosterSnapshot {
        val validIds = pack.bosses.mapTo(HashSet()) { it.bossId }
        val clearedInPack = defeatedBossIds.count { it in validIds }
        val totalCount = pack.bosses.size
        val allCompleted = totalCount > 0 && clearedInPack >= totalCount
        return BossRosterSnapshot(
            activePackId = pack.packId,
            activePackTitle = pack.packTitle,
            currentWeekIndex = activeBoss?.definition?.weekIndex ?: totalCount,
            currentActIndex = activeBoss?.definition?.actIndex ?: (pack.bosses.maxOfOrNull { it.actIndex } ?: 1),
            activeBoss = activeBoss,
            defeatedCount = clearedInPack,
            totalBossCount = totalCount,
            allBossesCompleted = allCompleted,
            prestigeCycle = prestigeCycle,
            lastRetaliationDateIso = lastRetaliationDateIso,
            recentDamageLog = recentDamageLog.takeLast(MAX_RECENT_DAMAGE_LOG)
        )
    }

    private fun prestigeHpMultiplier(prestigeCycle: Int): Double {
        val clamped = prestigeCycle.coerceIn(0, MAX_PRESTIGE_SCALING_CYCLES)
        return 1.0 + clamped * PRESTIGE_HP_STEP
    }
}
