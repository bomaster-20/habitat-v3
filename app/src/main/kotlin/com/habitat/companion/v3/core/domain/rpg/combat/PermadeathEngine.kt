package com.habitat.companion.v3.core.domain.rpg.combat

import kotlin.math.roundToInt

/**
 * Pure deterministic 2-day (48h) non-destructive permadeath recovery engine (Wave 10D).
 *
 * Guarantees:
 * - Never touches lifetime XP/Level, defeated Bosses, real Time Bank minutes, or spoke history.
 * - Starts an immutable 48h recovery countdown when hero HP hits `0`.
 * - Completes revive cleanly once [CombatConfig.recoveryActionsRequired] unique real-world
 *   actions land before the deadline.
 * - At/after the deadline, applies ONLY a capped Gold fee (`25%`, max `100 Gold`, clamped
 *   `0..goldBalance`) and signals `shouldResetDungeonFloor = true`.
 *
 * ZERO Android SDK imports, ZERO wall-clock calls, ZERO org.json.
 */
object PermadeathEngine {

    fun onHeroDowned(
        currentHp: Int,
        existing: PermadeathSnapshot,
        nowEpochMs: Long,
        config: CombatConfig = CombatConfig()
    ): PermadeathSnapshot {
        if (currentHp > 0) return existing
        if (existing.status == DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW && existing.deadlineEpochMs != null) {
            return existing.copy(
                remainingMs = (existing.deadlineEpochMs - nowEpochMs).coerceAtLeast(0L)
            )
        }
        val cfg = config.sanitized()
        val deadline = nowEpochMs + cfg.downedGraceWindowMs
        return existing.copy(
            status = DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW,
            downedAtEpochMs = nowEpochMs,
            deadlineEpochMs = deadline,
            remainingMs = cfg.downedGraceWindowMs,
            recoveryProgress = 0,
            recoveryRequired = cfg.recoveryActionsRequired
        )
    }

    fun recordRecoveryAction(
        existing: PermadeathSnapshot,
        referenceId: String,
        seenRefs: Set<String>,
        maxHp: Int,
        config: CombatConfig = CombatConfig()
    ): PermadeathCheckResult {
        if (existing.status != DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW) {
            return PermadeathCheckResult.NoActionNeeded(existing)
        }
        val cleanRef = referenceId.trim()
        if (cleanRef.isNotEmpty() && cleanRef in seenRefs) {
            return PermadeathCheckResult.NoActionNeeded(existing)
        }
        val cfg = config.sanitized()
        val required = existing.recoveryRequired.coerceAtLeast(1)
        val nextProgress = existing.recoveryProgress + 1
        return if (nextProgress >= required) {
            val reviveHp = (maxHp.coerceAtLeast(1) * (cfg.reviveHpPercent / 100.0))
                .roundToInt()
                .coerceAtLeast(1)
            PermadeathCheckResult.Revived(
                snapshot = existing.copy(
                    status = DownedRecoveryStatus.HEALTHY,
                    downedAtEpochMs = null,
                    deadlineEpochMs = null,
                    remainingMs = 0L,
                    recoveryProgress = 0,
                    recoveryRequired = cfg.recoveryActionsRequired,
                    totalRevivesCount = existing.totalRevivesCount + 1
                ),
                hpToRestore = reviveHp
            )
        } else {
            PermadeathCheckResult.NoActionNeeded(
                existing.copy(recoveryProgress = nextProgress)
            )
        }
    }

    fun evaluateDeadline(
        existing: PermadeathSnapshot,
        goldBalance: Int,
        maxHp: Int,
        nowEpochMs: Long,
        config: CombatConfig = CombatConfig()
    ): PermadeathCheckResult {
        if (existing.status != DownedRecoveryStatus.DOWNED_RECOVERY_WINDOW) {
            return PermadeathCheckResult.NoActionNeeded(existing)
        }
        val deadline = existing.deadlineEpochMs ?: return PermadeathCheckResult.NoActionNeeded(existing)
        if (nowEpochMs < deadline) {
            return PermadeathCheckResult.NoActionNeeded(
                existing.copy(remainingMs = (deadline - nowEpochMs).coerceAtLeast(0L))
            )
        }
        val cfg = config.sanitized()
        val safeGold = goldBalance.coerceAtLeast(0)
        val goldFee = (safeGold * cfg.permadeathGoldFeeRatio)
            .toInt()
            .coerceAtMost(cfg.permadeathGoldFeeMax)
            .coerceIn(0, safeGold)
        val hpRestore = (maxHp.coerceAtLeast(1) * (cfg.reviveHpPercent / 100.0))
            .roundToInt()
            .coerceAtLeast(1)

        return PermadeathCheckResult.PermadeathTriggered(
            snapshot = existing.copy(
                status = DownedRecoveryStatus.PERMADEATH_APPLIED,
                downedAtEpochMs = null,
                deadlineEpochMs = null,
                remainingMs = 0L,
                recoveryProgress = 0,
                recoveryRequired = cfg.recoveryActionsRequired,
                lastPermadeathAtEpochMs = nowEpochMs,
                lastGoldFeeApplied = goldFee,
                totalPermadeathsCount = existing.totalPermadeathsCount + 1
            ),
            goldFeeApplied = goldFee,
            hpToRestore = hpRestore,
            shouldResetDungeonFloor = true
        )
    }
}
