package com.habitat.companion.v3.core.data.backup

import com.habitat.companion.v3.core.domain.finance.FinanceSource
import com.habitat.companion.v3.core.domain.finance.ParsedTransaction
import com.habitat.companion.v3.core.domain.finance.TransactionDirection
import com.habitat.companion.v3.core.domain.friction.FrictionQuoteItem
import com.habitat.companion.v3.core.domain.friction.FrictionRuleId
import com.habitat.companion.v3.core.domain.friction.FrictionSeverity
import com.habitat.companion.v3.core.domain.friction.QuotePoolType
import com.habitat.companion.v3.core.domain.friction.RuleBreakRecord
import com.habitat.companion.v3.core.domain.friction.WarningDisplayConfig
import com.habitat.companion.v3.core.domain.friction.WarningDisplayStyle
import com.habitat.companion.v3.core.domain.friction.WarningPlacement
import com.habitat.companion.v3.core.domain.model.ThemeMode
import com.habitat.companion.v3.core.domain.onboarding.CelebrationStyle
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.onboarding.OnboardingState
import com.habitat.companion.v3.core.domain.rpg.BossState
import com.habitat.companion.v3.core.domain.rpg.DungeonRunState
import com.habitat.companion.v3.core.domain.rpg.HabitatTask
import com.habitat.companion.v3.core.domain.rpg.RelicRarity
import com.habitat.companion.v3.core.domain.rpg.RelicReward
import com.habitat.companion.v3.core.domain.rpg.TaskSubtask
import com.habitat.companion.v3.core.domain.synergy.SynergyId
import com.habitat.companion.v3.core.domain.timebank.FreeWeekdayPassRecord
import com.habitat.companion.v3.core.domain.timebank.TimeBankCategory
import com.habitat.companion.v3.core.domain.timebank.TimeBankConfig
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import java.time.DayOfWeek
import kotlinx.serialization.Serializable

/**
 * Versioned allow-list backup DTO (ADR-0005).
 * Structurally incapable of holding API keys, tokens, passwords, or raw DataStore/SharedPreferences dumps.
 */
@Serializable
data class HabitatBackupDto(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val themeMode: String = ThemeMode.AMOLED_DARK.name,
    val tasks: List<HabitatTaskBackupDto> = emptyList(),
    val bossStates: List<BossStateBackupDto> = emptyList(),
    val relicRewards: List<RelicRewardBackupDto> = emptyList(),
    val parsedTransactions: List<ParsedTransactionBackupDto> = emptyList(),
    val dungeonRuns: List<DungeonRunBackupDto> = emptyList(),
    val skillUnlocks: List<SkillUnlockBackupDto> = emptyList(),
    val storyUnlocks: List<StoryUnlockBackupDto> = emptyList(),
    val ownedBoons: List<OwnedBoonBackupDto> = emptyList(),
    // Wave 1B additive optional fields (schemaVersion remains 1 for full backward compatibility).
    val timeBankEntries: List<TimeBankEntryBackupDto> = emptyList(),
    val freeWeekdayPasses: List<FreeWeekdayPassBackupDto> = emptyList(),
    val frictionQuotes: List<FrictionQuoteBackupDto> = emptyList(),
    val ruleBreaks: List<RuleBreakBackupDto> = emptyList(),
    val timeBankConfig: TimeBankConfigBackupDto? = null,
    val warningDisplayConfig: WarningDisplayConfigBackupDto? = null,
    // Wave 1C additive optional field (schemaVersion remains 1 for full backward compatibility).
    val onboardingState: OnboardingBackupDto? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}

@Serializable
data class TaskSubtaskBackupDto(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val completedAtEpochMs: Long? = null
) {
    fun toDomain() = TaskSubtask(
        id = id,
        title = title,
        isCompleted = isCompleted,
        completedAtEpochMs = completedAtEpochMs
    )

    companion object {
        fun fromDomain(s: TaskSubtask) = TaskSubtaskBackupDto(
            id = s.id,
            title = s.title,
            isCompleted = s.isCompleted,
            completedAtEpochMs = s.completedAtEpochMs
        )
    }
}

@Serializable
data class HabitatTaskBackupDto(
    val id: String,
    val title: String,
    val tag: String = "",
    val isFrog: Boolean,
    val isPr: Boolean,
    val completed: Boolean,
    val completedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
    val subtasks: List<TaskSubtaskBackupDto> = emptyList(),
    val evaluatedDamageOverride: Int? = null,
    val evaluatedXp: Int? = null,
    val evaluationReason: String? = null
) {
    fun toDomain() = HabitatTask(
        id = id,
        title = title,
        tag = tag,
        isFrog = isFrog,
        isPr = isPr,
        completed = completed,
        completedAtEpochMs = completedAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        subtasks = subtasks.map { it.toDomain() },
        evaluatedDamageOverride = evaluatedDamageOverride,
        evaluatedXp = evaluatedXp,
        evaluationReason = evaluationReason
    )

    companion object {
        fun fromDomain(t: HabitatTask) = HabitatTaskBackupDto(
            id = t.id,
            title = t.title,
            tag = t.tag,
            isFrog = t.isFrog,
            isPr = t.isPr,
            completed = t.completed,
            completedAtEpochMs = t.completedAtEpochMs,
            createdAtEpochMs = t.createdAtEpochMs,
            subtasks = t.subtasks.map { TaskSubtaskBackupDto.fromDomain(it) },
            evaluatedDamageOverride = t.evaluatedDamageOverride,
            evaluatedXp = t.evaluatedXp,
            evaluationReason = t.evaluationReason
        )
    }
}

@Serializable
data class BossStateBackupDto(
    val id: String,
    val name: String,
    val weekStartEpochDay: Long,
    val maxHp: Int,
    val currentHp: Int,
    val defeated: Boolean,
    val resetCount: Int,
    val startDateEpochMs: Long = 0L
) {
    fun toDomain() = BossState(id, name, weekStartEpochDay, maxHp, currentHp, defeated, resetCount, startDateEpochMs)

    companion object {
        fun fromDomain(b: BossState) = BossStateBackupDto(
            b.id, b.name, b.weekStartEpochDay, b.maxHp, b.currentHp, b.defeated, b.resetCount, b.startDateEpochMs
        )
    }
}

@Serializable
data class RelicRewardBackupDto(
    val id: String,
    val name: String,
    val rarity: String,
    val seed: Long,
    val unlockedAtEpochMs: Long
) {
    fun toDomain() = RelicReward(
        id = id,
        name = name,
        rarity = RelicRarity.valueOf(rarity),
        seed = seed,
        unlockedAtEpochMs = unlockedAtEpochMs
    )

    companion object {
        fun fromDomain(r: RelicReward) = RelicRewardBackupDto(
            r.id, r.name, r.rarity.name, r.seed, r.unlockedAtEpochMs
        )
    }
}

@Serializable
data class ParsedTransactionBackupDto(
    val amountMinorUnits: Long,
    val currency: String,
    val direction: String,
    val source: String,
    val merchantOrCounterparty: String,
    val timestampEpochMs: Long,
    val dedupHash: String
) {
    fun toDomain() = ParsedTransaction(
        amountMinorUnits = amountMinorUnits,
        currency = currency,
        direction = TransactionDirection.valueOf(direction),
        source = FinanceSource.valueOf(source),
        merchantOrCounterparty = merchantOrCounterparty,
        timestampEpochMs = timestampEpochMs,
        dedupHash = dedupHash
    )

    companion object {
        fun fromDomain(t: ParsedTransaction) = ParsedTransactionBackupDto(
            t.amountMinorUnits,
            t.currency,
            t.direction.name,
            t.source.name,
            t.merchantOrCounterparty,
            t.timestampEpochMs,
            t.dedupHash
        )
    }
}

@Serializable
data class DungeonRunBackupDto(
    val runId: String,
    val seed: Long,
    val weekIndex: Int,
    val bossId: String? = null,
    val currentNodeId: String,
    val visitedNodeIds: List<String> = emptyList(),
    val availableSteps: Int = 0,
    val lootCollectedCount: Int = 0,
    val isBossDefeated: Boolean = false,
    val startedAtEpochMs: Long = 0L,
    val skillPointsEarned: Int = 0,
    val graphJson: String? = null
) {
    fun toDomain() = DungeonRunState(
        runId = runId,
        seed = seed,
        weekIndex = weekIndex,
        bossId = bossId,
        currentNodeId = currentNodeId,
        visitedNodeIds = visitedNodeIds.ifEmpty { listOf(currentNodeId) },
        availableSteps = availableSteps,
        lootCollectedCount = lootCollectedCount,
        isBossDefeated = isBossDefeated,
        startedAtEpochMs = startedAtEpochMs,
        skillPointsEarned = skillPointsEarned,
        graphJson = graphJson
    )

    companion object {
        fun fromDomain(r: DungeonRunState) = DungeonRunBackupDto(
            runId = r.runId,
            seed = r.seed,
            weekIndex = r.weekIndex,
            bossId = r.bossId,
            currentNodeId = r.currentNodeId,
            visitedNodeIds = r.visitedNodeIds,
            availableSteps = r.availableSteps,
            lootCollectedCount = r.lootCollectedCount,
            isBossDefeated = r.isBossDefeated,
            startedAtEpochMs = r.startedAtEpochMs,
            skillPointsEarned = r.skillPointsEarned,
            graphJson = r.graphJson
        )
    }
}

@Serializable
data class SkillUnlockBackupDto(
    val skillId: String,
    val unlockedAtEpochMs: Long
)

@Serializable
data class StoryUnlockBackupDto(
    val storyId: String,
    val runId: String? = null,
    val unlockedAtEpochMs: Long
)

@Serializable
data class OwnedBoonBackupDto(
    val boonId: String,
    val runId: String? = null,
    val draftedAtEpochMs: Long
)

@Serializable
data class TimeBankEntryBackupDto(
    val id: String,
    val epochMs: Long,
    val localDateIso: String,
    val type: String,
    val category: String,
    val deltaMinutes: Int,
    val note: String = "",
    val referenceId: String? = null,
    val isSyntheticDev: Boolean = false
) {
    fun toDomain() = TimeBankEntry(
        id = id,
        epochMs = epochMs,
        localDateIso = localDateIso,
        type = TimeBankEntryType.entries.firstOrNull { it.name == type } ?: TimeBankEntryType.NON_STUDY_EARN,
        category = TimeBankCategory.entries.firstOrNull { it.name == category } ?: TimeBankCategory.SYSTEM,
        deltaMinutes = deltaMinutes,
        note = note,
        referenceId = referenceId,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(entry: TimeBankEntry) = TimeBankEntryBackupDto(
            id = entry.id,
            epochMs = entry.epochMs,
            localDateIso = entry.localDateIso,
            type = entry.type.name,
            category = entry.category.name,
            deltaMinutes = entry.deltaMinutes,
            note = entry.note,
            referenceId = entry.referenceId,
            isSyntheticDev = entry.isSyntheticDev
        )
    }
}

@Serializable
data class FreeWeekdayPassBackupDto(
    val id: String,
    val localDateIso: String,
    val grantedAtEpochMs: Long,
    val source: String,
    val isSyntheticDev: Boolean = false
) {
    fun toDomain() = FreeWeekdayPassRecord(
        id = id,
        localDateIso = localDateIso,
        grantedAtEpochMs = grantedAtEpochMs,
        source = source,
        isSyntheticDev = isSyntheticDev
    )

    companion object {
        fun fromDomain(record: FreeWeekdayPassRecord) = FreeWeekdayPassBackupDto(
            id = record.id,
            localDateIso = record.localDateIso,
            grantedAtEpochMs = record.grantedAtEpochMs,
            source = record.source,
            isSyntheticDev = record.isSyntheticDev
        )
    }
}

@Serializable
data class FrictionQuoteBackupDto(
    val id: String,
    val pool: String,
    val text: String,
    val emoji: String = "",
    val enabled: Boolean = true,
    val sortOrder: Int = 0,
    val isBuiltIn: Boolean = false
) {
    fun toDomain() = FrictionQuoteItem(
        id = id,
        pool = QuotePoolType.entries.firstOrNull { it.name == pool } ?: QuotePoolType.GATE_REALITY_CHECK,
        text = text,
        emoji = emoji,
        enabled = enabled,
        sortOrder = sortOrder,
        isBuiltIn = isBuiltIn
    )

    companion object {
        fun fromDomain(item: FrictionQuoteItem) = FrictionQuoteBackupDto(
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

@Serializable
data class RuleBreakBackupDto(
    val id: String,
    val ruleId: String,
    val severity: String,
    val epochMs: Long,
    val quoteShown: String,
    val typedQuoteUsed: String? = null,
    val cooldownUntilEpochMs: Long? = null,
    val debtMinutesApplied: Int = 0,
    val note: String = "",
    val isSyntheticDev: Boolean = false
) {
    fun toDomain() = RuleBreakRecord(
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
        fun fromDomain(record: RuleBreakRecord) = RuleBreakBackupDto(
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

@Serializable
data class TimeBankConfigBackupDto(
    val focusMinMinutes: Int = 15,
    val focusMaxMinutes: Int = 180,
    val focusMinutesPerBumMinute: Int = 5,
    val aiProofRewardMinutes: Int = 5,
    val ankiStage1RewardMinutes: Int = 15,
    val ankiStage2RewardMinutes: Int = 10,
    val bossDefeatRewardMinutes: Int = 45,
    val goldExchangeCost: Int = 30,
    val goldExchangeRewardMinutes: Int = 10,
    val categoryDailyCaps: Map<String, Int> = emptyMap(),
    val weekendDays: List<String> = emptyList(),
    val maxExtraWeekendDaysPerWeek: Int = 1,
    val maxFreeWeekdaysPerMonth: Int = 2
) {
    fun toDomain(): TimeBankConfig = TimeBankConfig(
        focusMinMinutes = focusMinMinutes,
        focusMaxMinutes = focusMaxMinutes,
        focusMinutesPerBumMinute = focusMinutesPerBumMinute,
        aiProofRewardMinutes = aiProofRewardMinutes,
        ankiStage1RewardMinutes = ankiStage1RewardMinutes,
        ankiStage2RewardMinutes = ankiStage2RewardMinutes,
        bossDefeatRewardMinutes = bossDefeatRewardMinutes,
        goldExchangeCost = goldExchangeCost,
        goldExchangeRewardMinutes = goldExchangeRewardMinutes,
        categoryDailyCaps = categoryDailyCaps.entries.mapNotNull { (k, v) ->
            TimeBankCategory.entries.firstOrNull { it.name == k }?.let { it to v }
        }.toMap().ifEmpty { TimeBankConfig.DEFAULT_CATEGORY_DAILY_CAPS },
        weekendDays = weekendDays.mapNotNull { name ->
            DayOfWeek.entries.firstOrNull { it.name == name }
        }.toSet().ifEmpty { TimeBankConfig.DEFAULT_WEEKEND_DAYS },
        maxExtraWeekendDaysPerWeek = maxExtraWeekendDaysPerWeek,
        maxFreeWeekdaysPerMonth = maxFreeWeekdaysPerMonth
    ).sanitized()

    companion object {
        fun fromDomain(config: TimeBankConfig) = TimeBankConfigBackupDto(
            focusMinMinutes = config.focusMinMinutes,
            focusMaxMinutes = config.focusMaxMinutes,
            focusMinutesPerBumMinute = config.focusMinutesPerBumMinute,
            aiProofRewardMinutes = config.aiProofRewardMinutes,
            ankiStage1RewardMinutes = config.ankiStage1RewardMinutes,
            ankiStage2RewardMinutes = config.ankiStage2RewardMinutes,
            bossDefeatRewardMinutes = config.bossDefeatRewardMinutes,
            goldExchangeCost = config.goldExchangeCost,
            goldExchangeRewardMinutes = config.goldExchangeRewardMinutes,
            categoryDailyCaps = config.categoryDailyCaps.mapKeys { it.key.name },
            weekendDays = config.weekendDays.map { it.name },
            maxExtraWeekendDaysPerWeek = config.maxExtraWeekendDaysPerWeek,
            maxFreeWeekdaysPerMonth = config.maxFreeWeekdaysPerMonth
        )
    }
}

@Serializable
data class WarningDisplayConfigBackupDto(
    val placement: String = WarningPlacement.CENTER.name,
    val style: String = WarningDisplayStyle.FULL_MODAL.name,
    val showBreathingAnimation: Boolean = true,
    val countdownSeconds: Int = WarningDisplayConfig.MIN_COUNTDOWN_SECONDS
) {
    fun toDomain() = WarningDisplayConfig(
        placement = WarningPlacement.entries.firstOrNull { it.name == placement } ?: WarningPlacement.CENTER,
        style = WarningDisplayStyle.entries.firstOrNull { it.name == style } ?: WarningDisplayStyle.FULL_MODAL,
        showBreathingAnimation = showBreathingAnimation,
        countdownSeconds = countdownSeconds
    ).sanitized()

    companion object {
        fun fromDomain(config: WarningDisplayConfig) = WarningDisplayConfigBackupDto(
            placement = config.placement.name,
            style = config.style.name,
            showBreathingAnimation = config.showBreathingAnimation,
            countdownSeconds = config.countdownSeconds
        )
    }
}

@Serializable
data class OnboardingBackupDto(
    val enabledModules: List<String> = HabitatModuleId.DEFAULT_ENABLED_MODULES.map { it.name },
    val introSeenModules: List<String> = emptyList(),
    val celebrationShownIds: List<String> = emptyList(),
    val unlockedSynergyIds: List<String> = emptyList(),
    val celebrationStyle: String = CelebrationStyle.EXPRESSIVE_MASCOT.name,
    val curboxMainThemePromptDismissed: Boolean = false
) {
    fun toDomain() = OnboardingState(
        enabledModules = enabledModules.mapNotNull { name ->
            HabitatModuleId.entries.firstOrNull { it.name == name }
        }.toSet(),
        introSeenModules = introSeenModules.mapNotNull { name ->
            HabitatModuleId.entries.firstOrNull { it.name == name }
        }.toSet(),
        celebrationShownIds = celebrationShownIds.toSet(),
        unlockedSynergyIds = unlockedSynergyIds.mapNotNull { name ->
            SynergyId.entries.firstOrNull { it.name == name }
        }.toSet(),
        celebrationStyle = CelebrationStyle.entries.firstOrNull { it.name == celebrationStyle }
            ?: CelebrationStyle.EXPRESSIVE_MASCOT,
        curboxMainThemePromptDismissed = curboxMainThemePromptDismissed
    )

    companion object {
        fun fromDomain(state: OnboardingState) = OnboardingBackupDto(
            enabledModules = state.enabledModules.map { it.name },
            introSeenModules = state.introSeenModules.map { it.name },
            celebrationShownIds = state.celebrationShownIds.toList(),
            unlockedSynergyIds = state.unlockedSynergyIds.map { it.name },
            celebrationStyle = state.celebrationStyle.name,
            curboxMainThemePromptDismissed = state.curboxMainThemePromptDismissed
        )
    }
}
