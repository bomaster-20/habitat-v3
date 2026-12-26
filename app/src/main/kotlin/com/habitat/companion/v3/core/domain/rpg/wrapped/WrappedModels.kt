package com.habitat.companion.v3.core.domain.rpg.wrapped

import com.habitat.companion.v3.core.domain.anki.AnkiDailyHistoryEntry
import com.habitat.companion.v3.core.domain.calendar.ExamModuleDetection
import com.habitat.companion.v3.core.domain.finance.FinanceBudgetConfig
import com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction
import com.habitat.companion.v3.core.domain.fitness.ExerciseBestRecord
import com.habitat.companion.v3.core.domain.fitness.OpenGymWorkoutSession
import com.habitat.companion.v3.core.domain.health.HealthDailyHistoryEntry
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.BossRosterSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgCoreSnapshot
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntry
import com.habitat.companion.v3.core.domain.rpg.combat.CombatHistoryRecord
import com.habitat.companion.v3.core.domain.rpg.combat.PermadeathSnapshot
import com.habitat.companion.v3.core.domain.rpg.dungeon.DungeonStateSnapshot
import com.habitat.companion.v3.core.domain.rpg.gambling.GamblingStatsSnapshot
import com.habitat.companion.v3.core.domain.rpg.shop.ShopAndRelicSnapshot
import com.habitat.companion.v3.core.domain.rpg.skills.SkillTreeSnapshot
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import kotlinx.serialization.Serializable

/**
 * Pure-Kotlin models for Wave 10H Weekly 7-Stat Summary & Yearly 14-Page Wrapped Engine.
 *
 * Guarantees:
 * - Zero `android.*` imports, zero wall-clock calls, zero unseeded Random, zero `org.json`.
 * - Zero floating-point money math (strictly `Long` integer minor units).
 * - Explicit zero-fabrication states (`NO_DATA`, `MODULE_DISABLED`, `OPTED_OUT`).
 */
@Serializable
enum class WrappedDataStatus {
    HAS_DATA,
    NO_DATA,
    MODULE_DISABLED,
    OPTED_OUT
}

@Serializable
enum class WrappedWeeklyStatId {
    FOCUS_MINUTES,
    TASKS_AND_PROOFS,
    ANKI_REVIEWS,
    FITNESS_AND_RECOVERY,
    BUM_TIME_DISCIPLINE,
    FINANCE_ADHERENCE,
    RPG_MOMENTUM
}

@Serializable
data class WrappedWeeklyStat(
    val id: WrappedWeeklyStatId,
    val title: String,
    val status: WrappedDataStatus,
    val primaryValueFormatted: String,
    val secondaryDeltaText: String? = null,
    val rawNumericValue: Long = 0L,
    val unitLabel: String = ""
)

@Serializable
data class WrappedShareCardPayload(
    val cardId: String,
    val headline: String,
    val metricLine: String,
    val subline: String,
    val badgeLabel: String? = null,
    val themeKey: String = "sanctuary_paper",
    val isSafeToShare: Boolean = true
)

@Serializable
data class WeeklyWrappedReport(
    val weekStartIso: String,
    val weekEndIso: String,
    val generatedAtEpochMs: Long,
    val stats: List<WrappedWeeklyStat>,
    val overallActiveDaysCount: Int,
    val highlightStatId: WrappedWeeklyStatId? = null,
    val hasAnyRealData: Boolean,
    val shareCard: WrappedShareCardPayload
)

@Serializable
enum class WrappedYearlyPageId {
    P01_COVER_YEAR_OVERVIEW,
    P02_FOCUS_DEEP_WORK,
    P03_TIME_BANK_ECONOMY,
    P04_TASKS_AND_EXECUTION,
    P05_ANKI_RECALL_STREAK,
    P06_HEALTH_STEPS_SLEEP,
    P07_NUTRITION_AND_CRONOMETER,
    P08_OPENGYM_STRENGTH_AND_PRS,
    P09_FINANCE_DISCIPLINE_SUMMARY,
    P10_CALENDAR_EXAM_WEEKS,
    P11_RPG_HERO_JOURNEY,
    P12_BOSSES_AND_DUNGEON_CLEAR,
    P13_SKILLS_RELICS_AND_FAIR_PLAY,
    P14_YEAR_ARCHETYPE_AND_CLOSING
}

@Serializable
data class YearlyWrappedPage(
    val pageIndex: Int,
    val id: WrappedYearlyPageId,
    val title: String,
    val status: WrappedDataStatus,
    val headlineMetric: String,
    val narrative: String,
    val detailBullets: List<String> = emptyList(),
    val shareCard: WrappedShareCardPayload
)

@Serializable
data class YearlyWrappedReport(
    val year: Int,
    val generatedAtEpochMs: Long,
    val archetypeTitle: String,
    val archetypeKey: String,
    val pages: List<YearlyWrappedPage>,
    val dataCoverageCount: Int,
    val hasAnyRealData: Boolean,
    val disclaimerNote: String
)

/**
 * Pure read-only input bundle assembled by `RpgWrappedCoordinator` from all local stores.
 */
data class WrappedInputBundle(
    val generatedAtEpochMs: Long,
    val localDateIso: String,
    val enabledModules: Set<HabitatModuleId> = emptySet(),
    val timeBankEntries: List<TimeBankEntry> = emptyList(),
    val tasksCompletedCount: Int = 0,
    val studyProofsApprovedCount: Int = 0,
    val ankiHistory: List<AnkiDailyHistoryEntry> = emptyList(),
    val healthHistory: List<HealthDailyHistoryEntry> = emptyList(),
    val workouts: List<OpenGymWorkoutSession> = emptyList(),
    val exerciseBests: Map<String, ExerciseBestRecord> = emptyMap(),
    val financeTransactions: List<ParsedFinanceTransaction> = emptyList(),
    val financeBudgetConfig: FinanceBudgetConfig = FinanceBudgetConfig(),
    val examModules: List<ExamModuleDetection> = emptyList(),
    val rpgCore: RpgCoreSnapshot? = null,
    val rpgLedgerEntries: List<RpgLedgerEntry> = emptyList(),
    val bossRoster: BossRosterSnapshot? = null,
    val dungeon: DungeonStateSnapshot? = null,
    val completedFloorCount: Int = 0,
    val combatHistory: List<CombatHistoryRecord> = emptyList(),
    val permadeathSnapshot: PermadeathSnapshot? = null,
    val skillTree: SkillTreeSnapshot? = null,
    val shopAndRelics: ShopAndRelicSnapshot? = null,
    val gamblingStats: GamblingStatsSnapshot? = null,
    val isSyntheticDev: Boolean = false
)

data class WrappedSnapshot(
    val latestWeekly: WeeklyWrappedReport? = null,
    val latestYearly: YearlyWrappedReport? = null,
    val archivedWeekKeys: Set<String> = emptySet(),
    val lastGeneratedEpochMs: Long? = null,
    val coverageNote: String = DEFAULT_COVERAGE_NOTE
) {
    companion object {
        const val DEFAULT_COVERAGE_NOTE =
            "All metrics are computed strictly on-device from local history. Anki & Health retain rolling 90-day windows; openGym retains 365 workouts; Finance retains 500 sanitized transactions."
    }
}
