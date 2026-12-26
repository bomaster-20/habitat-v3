package com.habitat.companion.v3.core.ui.rpg

import com.habitat.companion.v3.core.design.theme.HabitatRpgMood
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.rpg.combat.EnemyKind
import com.habitat.companion.v3.core.domain.synergy.SynergyTransientBuffs

enum class RpgScreenDestination {
    JOURNEY,
    SHOP,
    FORGE,
    RELICS,
    SKILL_TREE,
    DUNGEON_MAP,
    BOSS_ARENA,
    COMBAT,
    RUN_RECAP
}

enum class RpgBuffLiveState {
    ACTIVE_LIVE,
    COMPUTED_PENDING_HOOK
}

data class RpgBuffBadgeModel(
    val id: String,
    val label: String,
    val detail: String,
    val liveState: RpgBuffLiveState
)

/**
 * Pure-Kotlin Wave 12C mood assignment, auto-hide routes, and honest unwired-buff label mapper.
 * ZERO `android.*` imports — unit-testable directly on the JVM.
 */
object RpgMoodAndScreenMapper {

    val WAVE_12C_AUTO_HIDE_ROUTES: Set<String> = setOf(
        "SHOP_FORGE_OVERLAY",
        "COMBAT_ARENA_OVERLAY",
        "WRAPPED_OVERLAY",
        "WRAPPED_YEARLY_OVERLAY",
        "GAMBLING_OVERLAY",
        "SYNERGY_DISCOVERY_OVERLAY"
    )

    fun moodForDestination(destination: RpgScreenDestination): HabitatRpgMood = when (destination) {
        RpgScreenDestination.JOURNEY,
        RpgScreenDestination.SHOP,
        RpgScreenDestination.FORGE,
        RpgScreenDestination.RELICS,
        RpgScreenDestination.SKILL_TREE -> HabitatRpgMood.TOWN_SUNLIGHT

        RpgScreenDestination.DUNGEON_MAP,
        RpgScreenDestination.BOSS_ARENA,
        RpgScreenDestination.COMBAT,
        RpgScreenDestination.RUN_RECAP -> HabitatRpgMood.TORCHSTONE_CAVERN
    }

    fun moodLabel(mood: HabitatRpgMood): String = when (mood) {
        HabitatRpgMood.TOWN_SUNLIGHT -> "Town Sunlight"
        HabitatRpgMood.TORCHSTONE_CAVERN -> "Torchstone Cavern"
    }

    fun shouldAutoHideChrome(routeKey: String): Boolean = routeKey in WAVE_12C_AUTO_HIDE_ROUTES

    fun shouldTriggerHitImpact(
        lastHitKey: Int,
        lastHitDamage: Int,
        reducedMotion: Boolean
    ): Boolean = !reducedMotion && lastHitKey > 0 && lastHitDamage > 0

    fun enemyIntentLabel(kind: EnemyKind, escapeTurnsRemaining: Int?): String = when (kind) {
        EnemyKind.CRITTER -> {
            val turns = escapeTurnsRemaining ?: 1
            "Skittish • flees in ${turns.coerceAtLeast(0)} turn${if (turns == 1) "" else "s"}"
        }
        EnemyKind.ELITE_MONSTER -> "Heavy strike • watch shield timing"
        EnemyKind.ACT_BOSS_GUARDIAN -> "Guardian pattern • steady defense helps"
        EnemyKind.STANDARD_MONSTER -> "Telegraphed strike"
    }

    fun combatStoppingCueNeeded(status: CombatStatus?): Boolean = when (status) {
        CombatStatus.VICTORY,
        CombatStatus.DEFEAT,
        CombatStatus.FLED,
        CombatStatus.CRITTER_ESCAPED -> true
        CombatStatus.IN_PROGRESS,
        null -> false
    }

    /**
     * Maps read-only Wave 11 synergy transient buffs honestly.
     * Until the 4 optional upstream coordinator injection lambdas are wired, XP/Gold/Combat
     * deltas are explicitly marked [RpgBuffLiveState.COMPUTED_PENDING_HOOK] so the UI never
     * falsely claims live payouts are already multiplied.
     */
    fun synergyBuffBadges(
        buffs: SynergyTransientBuffs,
        liveHooksWired: Boolean = false
    ): List<RpgBuffBadgeModel> = buildList {
        val state = if (liveHooksWired) RpgBuffLiveState.ACTIVE_LIVE else RpgBuffLiveState.COMPUTED_PENDING_HOOK
        val suffix = if (liveHooksWired) "Active" else "Computed (pending live hook)"

        if (buffs.recallChainXpBonusDelta > 0.0) {
            val pct = kotlin.math.round(buffs.recallChainXpBonusDelta * 100.0).toInt()
            add(
                RpgBuffBadgeModel(
                    id = "recall_xp",
                    label = "+$pct% XP",
                    detail = "$suffix • Recall chain",
                    liveState = state
                )
            )
        }
        if (buffs.financeDividendGoldBonusDelta > 0.0) {
            val pct = kotlin.math.round(buffs.financeDividendGoldBonusDelta * 100.0).toInt()
            add(
                RpgBuffBadgeModel(
                    id = "finance_gold",
                    label = "+$pct% Gold",
                    detail = "$suffix • Finance dividend",
                    liveState = state
                )
            )
        }
        if (buffs.fitnessCombatAttackDelta != 0.0 || buffs.fitnessDefenseDelta != 0.0) {
            val atkPct = kotlin.math.round(buffs.fitnessCombatAttackDelta * 100.0).toInt()
            val defPct = kotlin.math.round(buffs.fitnessDefenseDelta * 100.0).toInt()
            add(
                RpgBuffBadgeModel(
                    id = "fitness_combat",
                    label = "ATK ${if (atkPct >= 0) "+" else ""}$atkPct% / DEF ${if (defPct >= 0) "+" else ""}$defPct%",
                    detail = "$suffix • Fitness & recovery",
                    liveState = state
                )
            )
        }
    }

    /**
     * Integer-only percentage formatting helper (avoids floating-point string drift).
     */
    fun formatPercentFromRatio(ratio: Double): String {
        val basisPoints = kotlin.math.round(ratio.coerceIn(0.0, 5.0) * 10_000.0).toInt()
        val whole = basisPoints / 100
        val tenths = (basisPoints % 100) / 10
        return if (tenths == 0) "$whole%" else "$whole.$tenths%"
    }
}
