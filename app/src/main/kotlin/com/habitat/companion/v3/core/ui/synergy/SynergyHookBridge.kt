package com.habitat.companion.v3.core.ui.synergy

import com.habitat.companion.v3.core.domain.rpg.BossConfig
import com.habitat.companion.v3.core.domain.rpg.RpgRewardConfig
import com.habitat.companion.v3.core.domain.rpg.combat.CombatConfig
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonConfig

/**
 * Late-bound, cycle-safe bridge connecting `HabitatSynergyCoordinator`'s read-only
 * `effective*Config(base)` helpers to the 4 upstream RPG coordinators without creating
 * circular constructor dependencies.
 *
 * Guarantees:
 * - **Safe Pre-Init Fallback:** Returns `base.sanitized()` untouched (1.0x / neutral)
 *   before [bind] completes — zero `UninitializedPropertyAccessException`.
 * - **Disabled-Module Neutrality:** Returns `base.sanitized()` untouched whenever
 *   [isSynergyEnabledProvider] or [isRpgEnabledProvider] returns `false`.
 * - **Zero Gambling Coupling:** `RpgGamblingCoordinator` is deliberately excluded
 *   and remains strictly `applyMultipliers = false`.
 *
 * Pure Kotlin — ZERO `android.*` imports.
 */
class SynergyHookBridge(
    private val isSynergyEnabledProvider: () -> Boolean = { true },
    private val isRpgEnabledProvider: () -> Boolean = { true }
) {
    @Volatile
    private var rewardResolver: ((RpgRewardConfig) -> RpgRewardConfig)? = null

    @Volatile
    private var bossResolver: ((BossConfig) -> BossConfig)? = null

    @Volatile
    private var dungeonResolver: ((DungeonConfig) -> DungeonConfig)? = null

    @Volatile
    private var combatResolver: ((CombatConfig) -> CombatConfig)? = null

    val isBound: Boolean
        get() = rewardResolver != null &&
            bossResolver != null &&
            dungeonResolver != null &&
            combatResolver != null

    fun bind(
        effectiveReward: (RpgRewardConfig) -> RpgRewardConfig,
        effectiveBoss: (BossConfig) -> BossConfig,
        effectiveDungeon: (DungeonConfig) -> DungeonConfig,
        effectiveCombat: (CombatConfig) -> CombatConfig
    ) {
        rewardResolver = effectiveReward
        bossResolver = effectiveBoss
        dungeonResolver = effectiveDungeon
        combatResolver = effectiveCombat
    }

    fun effectiveRewardConfig(base: RpgRewardConfig): RpgRewardConfig {
        val resolver = rewardResolver ?: return base.sanitized()
        if (!isSynergyEnabledProvider() || !isRpgEnabledProvider()) return base.sanitized()
        return resolver(base).sanitized()
    }

    fun effectiveBossConfig(base: BossConfig): BossConfig {
        val resolver = bossResolver ?: return base.sanitized()
        if (!isSynergyEnabledProvider() || !isRpgEnabledProvider()) return base.sanitized()
        return resolver(base).sanitized()
    }

    fun effectiveDungeonConfig(base: DungeonConfig): DungeonConfig {
        val resolver = dungeonResolver ?: return base.sanitized()
        if (!isSynergyEnabledProvider() || !isRpgEnabledProvider()) return base.sanitized()
        return resolver(base).sanitized()
    }

    fun effectiveCombatConfig(base: CombatConfig): CombatConfig {
        val resolver = combatResolver ?: return base.sanitized()
        if (!isSynergyEnabledProvider() || !isRpgEnabledProvider()) return base.sanitized()
        return resolver(base).sanitized()
    }
}
