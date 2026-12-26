package com.habitat.companion.v3.core.domain.rpg

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Pure deterministic append-only RPG ledger fold & economy engine (Wave 10A).
 *
 * Mirroring Wave 1B's `TimeBankEngine`:
 * - ZERO `android.*` imports, ZERO `System.currentTimeMillis()`, ZERO `ZoneId.systemDefault()`.
 * - Never drifts: [computeSnapshot] folds strictly from `entries` + optional [RpgSnapshotAnchor].
 * - Level-up pool rule: each gained level expands `maxHp` (+10) and `maxMana` (+5) and heals the
 *   player by that exact gained pool delta BEFORE applying any HP/Mana delta on the same entry.
 * - Gold clamp rule: when `!config.allowNegativeGold`, Gold clamps at `0` on penalties and
 *   `lifetimeGoldSpent` tracks only the *applied* Gold reduction so
 *   `lifetimeGoldEarned - lifetimeGoldSpent == goldBalance` holds as an exact invariant.
 */
object RpgCoreEngine {

    const val DEFAULT_MAX_LEDGER_ENTRIES: Int = 1_000
    const val GOLD_EXCHANGE_REF_PREFIX: String = "rpg:gold_exchange:"

    data class LevelProgress(
        val level: Int,
        val xpIntoCurrentLevel: Int,
        val xpRequiredForNextLevel: Int,
        val levelProgressRatio: Double
    )

    /**
     * Derives exact level & progress strictly from non-negative [totalXp] using the
     * monotonic quadratic curve in [RpgRewardConfig.xpForNextLevel].
     */
    fun computeLevelProgress(totalXp: Int, config: RpgRewardConfig = RpgRewardConfig()): LevelProgress {
        var remaining = totalXp.coerceAtLeast(0).toLong()
        var level = 1
        while (true) {
            val required = config.xpForNextLevel(level).toLong()
            if (remaining < required) {
                val ratio = if (required > 0L) (remaining.toDouble() / required.toDouble()).coerceIn(0.0, 1.0) else 0.0
                return LevelProgress(
                    level = level,
                    xpIntoCurrentLevel = remaining.toInt(),
                    xpRequiredForNextLevel = required.toInt(),
                    levelProgressRatio = ratio
                )
            }
            remaining -= required
            level += 1
            if (level >= MAX_LEVEL_GUARD) {
                val requiredCap = config.xpForNextLevel(level)
                return LevelProgress(
                    level = level,
                    xpIntoCurrentLevel = requiredCap,
                    xpRequiredForNextLevel = requiredCap,
                    levelProgressRatio = 1.0
                )
            }
        }
    }

    /**
     * Folds [entries] deterministically into a live [RpgCoreSnapshot] for [localDateIso].
     * Entries are stably ordered by `epochMs` so out-of-order restores fold identically.
     */
    private data class FoldState(
        val snapshot: RpgCoreSnapshot,
        val runningStreakAtLastActiveDate: Int
    )

    fun computeSnapshot(
        entries: List<RpgLedgerEntry>,
        config: RpgRewardConfig = RpgRewardConfig(),
        localDateIso: String
    ): RpgCoreSnapshot = computeFoldState(entries, config, localDateIso).snapshot

    private fun computeFoldState(
        entries: List<RpgLedgerEntry>,
        config: RpgRewardConfig = RpgRewardConfig(),
        localDateIso: String
    ): FoldState {
        val cfg = config.sanitized()
        if (entries.isEmpty()) return FoldState(RpgCoreSnapshot.initial(cfg), 0)

        val todayDate = parseIsoDate(localDateIso)
        val ordered = entries.sortedBy { it.epochMs }

        var totalXp = 0L
        var goldBalance = 0L
        var currentLevel = 1
        var currentHp = cfg.maxHpForLevel(1)
        var currentMana = cfg.maxManaForLevel(1)
        var lifetimeGoldEarned = 0L
        var lifetimeGoldSpent = 0L
        var lifetimePenaltiesCount = 0
        var todayXpEarned = 0L
        var todayGoldEarned = 0L
        var runningStreak = 0
        var longestStreak = 0
        var lastActiveDate: LocalDate? = null

        for (entry in ordered) {
            val anchor = entry.snapshotAnchor
            if (entry.type == RpgLedgerEntryType.RPG_RESET_SNAPSHOT && anchor != null) {
                totalXp = anchor.totalXp.coerceAtLeast(0).toLong()
                goldBalance = if (cfg.allowNegativeGold) anchor.goldBalance.toLong() else anchor.goldBalance.coerceAtLeast(0).toLong()
                val progress = computeLevelProgress(totalXp.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), cfg)
                currentLevel = progress.level
                currentHp = anchor.currentHp.coerceIn(0, cfg.maxHpForLevel(currentLevel))
                currentMana = anchor.currentMana.coerceIn(0, cfg.maxManaForLevel(currentLevel))
                lifetimeGoldEarned = anchor.lifetimeGoldEarned.coerceAtLeast(0).toLong()
                lifetimeGoldSpent = anchor.lifetimeGoldSpent.coerceAtLeast(0).toLong()
                lifetimePenaltiesCount = anchor.lifetimePenaltiesCount.coerceAtLeast(0)
                runningStreak = anchor.activeStreakDays.coerceAtLeast(0)
                longestStreak = anchor.longestStreakDays.coerceAtLeast(runningStreak)
                lastActiveDate = anchor.lastActiveDateIso?.let(::parseIsoDate)
                if (anchor.anchorDateIso == localDateIso) {
                    todayXpEarned = anchor.anchorTodayXpEarned.coerceAtLeast(0).toLong()
                    todayGoldEarned = anchor.anchorTodayGoldEarned.coerceAtLeast(0).toLong()
                } else {
                    todayXpEarned = 0L
                    todayGoldEarned = 0L
                }
                continue
            }

            // 1. Apply XP and level-up pool delta expansion.
            val prevLevel = currentLevel
            val prevMaxHp = cfg.maxHpForLevel(prevLevel)
            val prevMaxMana = cfg.maxManaForLevel(prevLevel)
            totalXp = (totalXp + entry.xpDelta.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong())
            val newProgress = computeLevelProgress(totalXp.toInt(), cfg)
            currentLevel = newProgress.level
            val newMaxHp = cfg.maxHpForLevel(currentLevel)
            val newMaxMana = cfg.maxManaForLevel(currentLevel)
            if (currentLevel > prevLevel) {
                currentHp = (currentHp + (newMaxHp - prevMaxHp)).coerceIn(0, newMaxHp)
                currentMana = (currentMana + (newMaxMana - prevMaxMana)).coerceIn(0, newMaxMana)
            } else {
                currentHp = currentHp.coerceIn(0, newMaxHp)
                currentMana = currentMana.coerceIn(0, newMaxMana)
            }

            // 2. Apply Gold with optional non-negative clamp.
            if (entry.goldDelta > 0) {
                goldBalance += entry.goldDelta.toLong()
                lifetimeGoldEarned += entry.goldDelta.toLong()
            } else if (entry.goldDelta < 0) {
                val prevGold = goldBalance
                val candidate = goldBalance + entry.goldDelta.toLong()
                goldBalance = if (cfg.allowNegativeGold) candidate else candidate.coerceAtLeast(0L)
                lifetimeGoldSpent += (prevGold - goldBalance).coerceAtLeast(0L)
            }

            // 3. Apply HP / Mana deltas clamped to current level's max pools.
            if (entry.hpDelta != 0) {
                currentHp = (currentHp + entry.hpDelta).coerceIn(0, newMaxHp)
            }
            if (entry.manaDelta != 0) {
                currentMana = (currentMana + entry.manaDelta).coerceIn(0, newMaxMana)
            }

            // 4. Lifetime penalties count.
            if (entry.type.isPenalty) {
                lifetimePenaltiesCount += 1
            }

            // 5. Today's earned counters.
            if (entry.localDateIso == localDateIso) {
                if (entry.xpDelta > 0) todayXpEarned += entry.xpDelta.toLong()
                if (entry.goldDelta > 0) todayGoldEarned += entry.goldDelta.toLong()
            }

            // 6. Active streak progression across consecutive local dates with xpDelta > 0.
            if (entry.xpDelta > 0) {
                val entryDate = parseIsoDate(entry.localDateIso)
                if (entryDate != null) {
                    val prev = lastActiveDate
                    when {
                        prev == null -> {
                            runningStreak = 1
                            lastActiveDate = entryDate
                        }
                        entryDate == prev -> Unit
                        entryDate == prev.plusDays(1) -> {
                            runningStreak += 1
                            lastActiveDate = entryDate
                        }
                        entryDate.isAfter(prev) -> {
                            runningStreak = 1
                            lastActiveDate = entryDate
                        }
                        // Out-of-order historical entry older than lastActiveDate does not reset current streak.
                        else -> Unit
                    }
                    if (runningStreak > longestStreak) {
                        longestStreak = runningStreak
                    }
                }
            }
        }

        val finalProgress = computeLevelProgress(totalXp.toInt(), cfg)
        val maxHp = cfg.maxHpForLevel(finalProgress.level)
        val maxMana = cfg.maxManaForLevel(finalProgress.level)
        val finalActiveStreak = when {
            lastActiveDate == null -> 0
            todayDate == null -> runningStreak
            lastActiveDate == todayDate || lastActiveDate == todayDate.minusDays(1) -> runningStreak
            else -> 0
        }

        return FoldState(
            snapshot = RpgCoreSnapshot(
                level = finalProgress.level,
                totalXp = totalXp.toInt(),
                xpIntoCurrentLevel = finalProgress.xpIntoCurrentLevel,
                xpRequiredForNextLevel = finalProgress.xpRequiredForNextLevel,
                levelProgressRatio = finalProgress.levelProgressRatio,
                goldBalance = goldBalance.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(),
                currentHp = currentHp.coerceIn(0, maxHp),
                maxHp = maxHp,
                currentMana = currentMana.coerceIn(0, maxMana),
                maxMana = maxMana,
                lifetimeGoldEarned = lifetimeGoldEarned.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                lifetimeGoldSpent = lifetimeGoldSpent.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                lifetimePenaltiesCount = lifetimePenaltiesCount,
                todayXpEarned = todayXpEarned.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                todayGoldEarned = todayGoldEarned.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                activeStreakDays = finalActiveStreak,
                longestStreakDays = longestStreak,
                lastActiveDateIso = lastActiveDate?.toString(),
                isDowned = currentHp <= 0
            ),
            runningStreakAtLastActiveDate = runningStreak
        )
    }

    /**
     * Validates idempotency against [existingEntries] and [seenReferenceIds], applies reward
     * multipliers (`xpMultiplier` / `goldMultiplier`), and builds an [RpgAwardResult].
     */
    fun buildAwardEntry(
        existingEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String> = emptySet(),
        config: RpgRewardConfig = RpgRewardConfig(),
        entryId: String,
        epochMs: Long,
        localDateIso: String,
        type: RpgLedgerEntryType,
        baseXp: Int,
        baseGold: Int,
        hpDelta: Int = 0,
        manaDelta: Int = 0,
        referenceId: String,
        note: String = "",
        isSyntheticDev: Boolean = false,
        applyMultipliers: Boolean = true
    ): RpgAwardResult {
        val cleanRef = referenceId.trim()
        if (cleanRef.isNotEmpty() && (cleanRef in seenReferenceIds || existingEntries.any { it.referenceId == cleanRef })) {
            return RpgAwardResult.SkippedDuplicate(cleanRef)
        }
        val cfg = config.sanitized()
        val xpDelta = if (applyMultipliers && baseXp > 0) {
            (baseXp * cfg.xpMultiplier).roundToInt().coerceAtLeast(0)
        } else {
            baseXp
        }
        val goldDelta = if (applyMultipliers && baseGold > 0) {
            (baseGold * cfg.goldMultiplier).roundToInt().coerceAtLeast(0)
        } else {
            baseGold
        }
        val entry = RpgLedgerEntry(
            id = entryId,
            epochMs = epochMs,
            localDateIso = localDateIso,
            type = type,
            xpDelta = xpDelta,
            goldDelta = goldDelta,
            hpDelta = hpDelta,
            manaDelta = manaDelta,
            referenceId = cleanRef,
            note = note,
            isSyntheticDev = isSyntheticDev
        )
        val previous = computeSnapshot(existingEntries, cfg, localDateIso)
        val next = computeSnapshot(existingEntries + entry, cfg, localDateIso)
        return RpgAwardResult.Applied(
            entry = entry,
            previousSnapshot = previous,
            newSnapshot = next,
            levelsGained = (next.level - previous.level).coerceAtLeast(0)
        )
    }

    /**
     * Builds a deterministic friction rule-break or emergency-override penalty entry,
     * applying `penaltyMultiplier` to both Gold and HP penalties.
     */
    fun buildFrictionPenaltyEntry(
        existingEntries: List<RpgLedgerEntry>,
        seenReferenceIds: Set<String> = emptySet(),
        config: RpgRewardConfig = RpgRewardConfig(),
        entryId: String,
        epochMs: Long,
        localDateIso: String,
        ruleId: String,
        isEmergencyOverride: Boolean,
        suggestedGoldPenalty: Int,
        hpPenalty: Int = if (isEmergencyOverride) config.emergencyOverrideHpPenalty else config.frictionPenaltyHp,
        referenceId: String,
        note: String = "",
        isSyntheticDev: Boolean = false
    ): RpgAwardResult {
        val cleanRef = referenceId.trim()
        if (cleanRef.isNotEmpty() && (cleanRef in seenReferenceIds || existingEntries.any { it.referenceId == cleanRef })) {
            return RpgAwardResult.SkippedDuplicate(cleanRef)
        }
        val cfg = config.sanitized()
        val scaledGold = (suggestedGoldPenalty.coerceAtLeast(0) * cfg.penaltyMultiplier).roundToInt().coerceAtLeast(0)
        val scaledHp = (hpPenalty.coerceAtLeast(0) * cfg.penaltyMultiplier).roundToInt().coerceAtLeast(0)
        val type = if (isEmergencyOverride) {
            RpgLedgerEntryType.EMERGENCY_OVERRIDE_PENALTY
        } else {
            RpgLedgerEntryType.FRICTION_RULE_BREAK_PENALTY
        }
        val entry = RpgLedgerEntry(
            id = entryId,
            epochMs = epochMs,
            localDateIso = localDateIso,
            type = type,
            xpDelta = 0,
            goldDelta = -scaledGold,
            hpDelta = -scaledHp,
            manaDelta = 0,
            referenceId = cleanRef,
            note = note.ifBlank { "rule=$ruleId" },
            isSyntheticDev = isSyntheticDev
        )
        val previous = computeSnapshot(existingEntries, cfg, localDateIso)
        val next = computeSnapshot(existingEntries + entry, cfg, localDateIso)
        return RpgAwardResult.Applied(
            entry = entry,
            previousSnapshot = previous,
            newSnapshot = next,
            levelsGained = 0
        )
    }

    /**
     * Validates Gold balance and builds a balanced `-goldExchangeCost Gold` debit entry paired
     * with the deterministic Time Bank idempotency key `rpg:gold_exchange:<requestId>`.
     */
    fun buildGoldToBumExchange(
        snapshot: RpgCoreSnapshot,
        config: RpgRewardConfig = RpgRewardConfig(),
        entryId: String,
        nowEpochMs: Long,
        localDateIso: String,
        requestId: String,
        isSyntheticDev: Boolean = false
    ): RpgGoldExchangeBuildResult {
        val cfg = config.sanitized()
        if (snapshot.goldBalance < cfg.goldExchangeCost) {
            return RpgGoldExchangeBuildResult.InsufficientGold(
                available = snapshot.goldBalance,
                required = cfg.goldExchangeCost
            )
        }
        val tbRefId = goldExchangeReferenceId(requestId)
        val debit = RpgLedgerEntry(
            id = entryId,
            epochMs = nowEpochMs,
            localDateIso = localDateIso,
            type = RpgLedgerEntryType.GOLD_TO_BUM_EXCHANGE,
            xpDelta = 0,
            goldDelta = -cfg.goldExchangeCost,
            hpDelta = 0,
            manaDelta = 0,
            referenceId = tbRefId,
            note = "Exchanged ${cfg.goldExchangeCost} Gold for +${cfg.goldExchangeRewardMinutes}m Bum Time",
            isSyntheticDev = isSyntheticDev
        )
        return RpgGoldExchangeBuildResult.Ready(
            RpgGoldExchangePlan(
                debitEntry = debit,
                goldSpent = cfg.goldExchangeCost,
                bumMinutesCredited = cfg.goldExchangeRewardMinutes,
                timeBankReferenceId = tbRefId
            )
        )
    }

    /**
     * Compacts oldest ledger entries into a single [RpgLedgerEntryType.RPG_RESET_SNAPSHOT]
     * baseline anchor when `entries.size > maxEntries`, keeping DataStore bounded while
     * preserving exact totals, lifetime counters, today counters, and active streaks.
     */
    fun compactEntriesIfNeeded(
        entries: List<RpgLedgerEntry>,
        config: RpgRewardConfig = RpgRewardConfig(),
        localDateIso: String,
        maxEntries: Int = DEFAULT_MAX_LEDGER_ENTRIES
    ): List<RpgLedgerEntry> {
        val cap = maxEntries.coerceAtLeast(2)
        if (entries.size <= cap) return entries

        val ordered = entries.sortedBy { it.epochMs }
        val dropCount = ordered.size - (cap - 1)
        val oldestPrefix = ordered.take(dropCount)
        val retainedTail = ordered.drop(dropCount)
        val prefixFold = computeFoldState(oldestPrefix, config, localDateIso)
        val prefixSnapshot = prefixFold.snapshot
        val anchorEpochMs = oldestPrefix.last().epochMs
        val anchor = RpgSnapshotAnchor(
            totalXp = prefixSnapshot.totalXp,
            goldBalance = prefixSnapshot.goldBalance,
            currentHp = prefixSnapshot.currentHp,
            currentMana = prefixSnapshot.currentMana,
            lifetimeGoldEarned = prefixSnapshot.lifetimeGoldEarned,
            lifetimeGoldSpent = prefixSnapshot.lifetimeGoldSpent,
            lifetimePenaltiesCount = prefixSnapshot.lifetimePenaltiesCount,
            activeStreakDays = prefixFold.runningStreakAtLastActiveDate,
            longestStreakDays = prefixSnapshot.longestStreakDays,
            lastActiveDateIso = prefixSnapshot.lastActiveDateIso,
            anchorDateIso = localDateIso,
            anchorTodayXpEarned = prefixSnapshot.todayXpEarned,
            anchorTodayGoldEarned = prefixSnapshot.todayGoldEarned
        )
        val anchorEntry = RpgLedgerEntry(
            id = "rpg_anchor_$anchorEpochMs",
            epochMs = anchorEpochMs,
            localDateIso = localDateIso,
            type = RpgLedgerEntryType.RPG_RESET_SNAPSHOT,
            referenceId = "rpg:anchor:$anchorEpochMs:$dropCount",
            note = "Compacted $dropCount ledger entries",
            snapshotAnchor = anchor
        )
        return listOf(anchorEntry) + retainedTail
    }

    fun goldExchangeReferenceId(requestId: String): String =
        "$GOLD_EXCHANGE_REF_PREFIX${requestId.trim()}"

    private fun parseIsoDate(iso: String): LocalDate? =
        runCatching { LocalDate.parse(iso) }.getOrNull()

    private const val MAX_LEVEL_GUARD = 10_000
}
