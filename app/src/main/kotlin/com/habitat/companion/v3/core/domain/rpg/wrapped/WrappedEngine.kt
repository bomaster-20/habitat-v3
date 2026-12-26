package com.habitat.companion.v3.core.domain.rpg.wrapped

import com.habitat.companion.v3.core.domain.finance.FinanceCategory
import com.habitat.companion.v3.core.domain.finance.FinanceDirection
import com.habitat.companion.v3.core.domain.onboarding.HabitatModuleId
import com.habitat.companion.v3.core.domain.rpg.RpgLedgerEntryType
import com.habitat.companion.v3.core.domain.rpg.combat.CombatStatus
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntry
import com.habitat.companion.v3.core.domain.timebank.TimeBankEntryType
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Pure deterministic Wave 10H Weekly 7-Stat & Yearly 14-Page Wrapped aggregator.
 *
 * Strict invariants:
 * - Zero `android.*` imports, zero wall-clock calls, zero unseeded Random, zero `org.json`.
 * - Strictly excludes `STAKE_LOCK`, `STAKE_WIN`, `STAKE_LOSS` from all focus/Time Bank stats.
 * - Zero fabricated metrics (`NO_DATA` / `MODULE_DISABLED` / `OPTED_OUT`).
 * - Finance aggregates strictly `Long` minor units + generic `FinanceCategory` enum name ONLY.
 */
object WrappedEngine {

    private val FOCUS_MINUTES_REGEX = Regex("""focus_min=(\d+)""")
    private val EXCLUDED_STAKE_TYPES: Set<TimeBankEntryType> = setOf(
        TimeBankEntryType.STAKE_LOCK,
        TimeBankEntryType.STAKE_WIN,
        TimeBankEntryType.STAKE_LOSS
    )

    fun buildWeeklyReport(
        bundle: WrappedInputBundle,
        weekEndDate: LocalDate
    ): WeeklyWrappedReport {
        val weekStart = weekEndDate.minusDays(6)
        val priorStart = weekStart.minusDays(7)
        val priorEnd = weekStart.minusDays(1)
        val weekDates = generateDateSet(weekStart, weekEndDate)
        val priorDates = generateDateSet(priorStart, priorEnd)

        val nonStakeEntries = bundle.timeBankEntries.filterNot { it.type in EXCLUDED_STAKE_TYPES }
        val weekTb = nonStakeEntries.filter { it.localDateIso in weekDates }
        val priorTb = nonStakeEntries.filter { it.localDateIso in priorDates }

        val focusMinWeek = sumFocusMinutes(weekTb)
        val focusMinPrior = sumFocusMinutes(priorTb)
        val focusStat = WrappedWeeklyStat(
            id = WrappedWeeklyStatId.FOCUS_MINUTES,
            title = "Focus Minutes",
            status = if (focusMinWeek > 0L) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
            primaryValueFormatted = if (focusMinWeek > 0L) "$focusMinWeek min" else "No data yet",
            secondaryDeltaText = deltaPercentText(focusMinWeek, focusMinPrior),
            rawNumericValue = focusMinWeek,
            unitLabel = "min"
        )

        val weekRpgEntries = bundle.rpgLedgerEntries.filter { it.localDateIso in weekDates }
        val taskCompletionsWeek = weekRpgEntries.count { it.type == RpgLedgerEntryType.TASK_COMPLETE_REWARD }
            .ifZero { if (bundle.tasksCompletedCount > 0 && weekEndDate.toString() == bundle.localDateIso) bundle.tasksCompletedCount else 0 }
        val proofsWeek = weekRpgEntries.count { it.type == RpgLedgerEntryType.STUDY_PROOF_PASS_REWARD }
            .ifZero { weekTb.count { it.type == TimeBankEntryType.AI_PROOF_EARN } }
        val combinedTasksProofs = (taskCompletionsWeek + proofsWeek).toLong()
        val tasksStat = WrappedWeeklyStat(
            id = WrappedWeeklyStatId.TASKS_AND_PROOFS,
            title = "Tasks & Study Proofs",
            status = if (combinedTasksProofs > 0L) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
            primaryValueFormatted = if (combinedTasksProofs > 0L) {
                "$taskCompletionsWeek tasks · $proofsWeek proofs"
            } else "No data yet",
            secondaryDeltaText = null,
            rawNumericValue = combinedTasksProofs,
            unitLabel = "items"
        )

        val ankiEnabled = HabitatModuleId.ANKI_DROID in bundle.enabledModules
        val ankiWeek = bundle.ankiHistory.filter { it.localDateIso in weekDates }
        val ankiPrior = bundle.ankiHistory.filter { it.localDateIso in priorDates }
        val ankiReviewsWeek = ankiWeek.sumOf { it.reviewedCount.toLong() }
        val ankiReviewsPrior = ankiPrior.sumOf { it.reviewedCount.toLong() }
        val ankiStat = when {
            !ankiEnabled && ankiWeek.isEmpty() -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.ANKI_REVIEWS,
                title = "Anki Reviews",
                status = WrappedDataStatus.MODULE_DISABLED,
                primaryValueFormatted = "Module turned off",
                rawNumericValue = 0L,
                unitLabel = "reviews"
            )
            ankiReviewsWeek > 0L -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.ANKI_REVIEWS,
                title = "Anki Reviews",
                status = WrappedDataStatus.HAS_DATA,
                primaryValueFormatted = "$ankiReviewsWeek reviews",
                secondaryDeltaText = deltaPercentText(ankiReviewsWeek, ankiReviewsPrior),
                rawNumericValue = ankiReviewsWeek,
                unitLabel = "reviews"
            )
            else -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.ANKI_REVIEWS,
                title = "Anki Reviews",
                status = WrappedDataStatus.NO_DATA,
                primaryValueFormatted = "No data yet",
                rawNumericValue = 0L,
                unitLabel = "reviews"
            )
        }

        val gymEnabled = HabitatModuleId.OPEN_GYM in bundle.enabledModules
        val healthEnabled = HabitatModuleId.HEALTH_CONNECT in bundle.enabledModules
        val weekWorkouts = bundle.workouts.filter { it.localDateIso in weekDates }
        val weekHealth = bundle.healthHistory.filter { it.localDateIso in weekDates }
        val avgRecovery = if (weekHealth.isNotEmpty()) weekHealth.sumOf { it.recoveryScore } / weekHealth.size else 0
        val fitnessStat = when {
            !gymEnabled && !healthEnabled && weekWorkouts.isEmpty() && weekHealth.isEmpty() -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.FITNESS_AND_RECOVERY,
                title = "Fitness & Recovery",
                status = WrappedDataStatus.MODULE_DISABLED,
                primaryValueFormatted = "Module turned off",
                rawNumericValue = 0L,
                unitLabel = "workouts"
            )
            weekWorkouts.isNotEmpty() || weekHealth.isNotEmpty() -> {
                val label = buildString {
                    append("${weekWorkouts.size} workouts")
                    if (weekHealth.isNotEmpty()) append(" · $avgRecovery% rec")
                }
                WrappedWeeklyStat(
                    id = WrappedWeeklyStatId.FITNESS_AND_RECOVERY,
                    title = "Fitness & Recovery",
                    status = WrappedDataStatus.HAS_DATA,
                    primaryValueFormatted = label,
                    rawNumericValue = weekWorkouts.size.toLong(),
                    unitLabel = "workouts"
                )
            }
            else -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.FITNESS_AND_RECOVERY,
                title = "Fitness & Recovery",
                status = WrappedDataStatus.NO_DATA,
                primaryValueFormatted = "No data yet",
                rawNumericValue = 0L,
                unitLabel = "workouts"
            )
        }

        val (earnedTb, spentTb, savedTb) = computeTimeBankDiscipline(weekTb)
        val tbStat = WrappedWeeklyStat(
            id = WrappedWeeklyStatId.BUM_TIME_DISCIPLINE,
            title = "Bum Time Discipline",
            status = if (earnedTb > 0L || spentTb > 0L) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
            primaryValueFormatted = if (earnedTb > 0L || spentTb > 0L) {
                "+${earnedTb}m earned · ${savedTb}m saved"
            } else "No data yet",
            secondaryDeltaText = if (spentTb > 0L) "${spentTb}m used" else null,
            rawNumericValue = savedTb,
            unitLabel = "min"
        )

        val financeEnabled = HabitatModuleId.FINANCE_ALERTS in bundle.enabledModules
        val primaryCode = bundle.financeBudgetConfig.primaryCurrencyCode.trim().uppercase().ifEmpty { "EGP" }
        val weekFin = bundle.financeTransactions.filter {
            it.localDateIso in weekDates && it.currencyCode.equals(primaryCode, ignoreCase = true)
        }
        val weekNetSpendMinor = computeNetSpendMinor(weekFin)
        val financeStat = when {
            !financeEnabled && weekFin.isEmpty() -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.FINANCE_ADHERENCE,
                title = "Finance Adherence",
                status = WrappedDataStatus.MODULE_DISABLED,
                primaryValueFormatted = "Module turned off",
                rawNumericValue = 0L,
                unitLabel = primaryCode
            )
            weekFin.isNotEmpty() -> {
                val cap = bundle.financeBudgetConfig.dailyCapMinor * 7L
                val statusNote = if (cap > 0L) {
                    if (weekNetSpendMinor <= cap) "Within 7-day cap" else "Over 7-day cap"
                } else "${weekFin.size} tx aggregated"
                WrappedWeeklyStat(
                    id = WrappedWeeklyStatId.FINANCE_ADHERENCE,
                    title = "Finance Adherence",
                    status = WrappedDataStatus.HAS_DATA,
                    primaryValueFormatted = WrappedPrivacySanitizer.formatMinorUnitsCompact(weekNetSpendMinor, primaryCode),
                    secondaryDeltaText = statusNote,
                    rawNumericValue = weekNetSpendMinor,
                    unitLabel = primaryCode
                )
            }
            else -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.FINANCE_ADHERENCE,
                title = "Finance Adherence",
                status = WrappedDataStatus.NO_DATA,
                primaryValueFormatted = "No data yet",
                rawNumericValue = 0L,
                unitLabel = primaryCode
            )
        }

        val rpgEnabled = HabitatModuleId.RPG_ENGINE in bundle.enabledModules
        val rpgXpWeek = weekRpgEntries.sumOf { it.xpDelta.coerceAtLeast(0).toLong() }
        val rpgStat = when {
            !rpgEnabled -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.RPG_MOMENTUM,
                title = "RPG Momentum",
                status = WrappedDataStatus.MODULE_DISABLED,
                primaryValueFormatted = "Module turned off",
                rawNumericValue = 0L,
                unitLabel = "XP"
            )
            rpgXpWeek > 0L || (bundle.rpgCore?.totalXp ?: 0) > 0 -> {
                val lvl = bundle.rpgCore?.level ?: 1
                WrappedWeeklyStat(
                    id = WrappedWeeklyStatId.RPG_MOMENTUM,
                    title = "RPG Momentum",
                    status = WrappedDataStatus.HAS_DATA,
                    primaryValueFormatted = if (rpgXpWeek > 0L) "+$rpgXpWeek XP · Lv.$lvl" else "Lv.$lvl active",
                    rawNumericValue = rpgXpWeek,
                    unitLabel = "XP"
                )
            }
            else -> WrappedWeeklyStat(
                id = WrappedWeeklyStatId.RPG_MOMENTUM,
                title = "RPG Momentum",
                status = WrappedDataStatus.NO_DATA,
                primaryValueFormatted = "No data yet",
                rawNumericValue = 0L,
                unitLabel = "XP"
            )
        }

        val stats = listOf(focusStat, tasksStat, ankiStat, fitnessStat, tbStat, financeStat, rpgStat)
        val activeDays = mutableSetOf<String>()
        weekTb.filter { it.deltaMinutes != 0 }.forEach { activeDays += it.localDateIso }
        ankiWeek.filter { it.reviewedCount > 0 }.forEach { activeDays += it.localDateIso }
        weekWorkouts.forEach { activeDays += it.localDateIso }
        weekRpgEntries.forEach { activeDays += it.localDateIso }

        val highlight = stats.firstOrNull { it.status == WrappedDataStatus.HAS_DATA && it.rawNumericValue > 0L }
            ?.id ?: stats.firstOrNull { it.status == WrappedDataStatus.HAS_DATA }?.id
        val hasAnyRealData = stats.any { it.status == WrappedDataStatus.HAS_DATA }

        val shareCard = WrappedPrivacySanitizer.sanitizeCard(
            WrappedShareCardPayload(
                cardId = "weekly_${weekStart}_${weekEndDate}",
                headline = "Weekly Recap · $weekStart to $weekEndDate",
                metricLine = if (hasAnyRealData) {
                    "${activeDays.size}/7 active days · $focusMinWeek min focus"
                } else {
                    "No data yet this week"
                },
                subline = stats.firstOrNull { it.id == highlight }?.let { "${it.title}: ${it.primaryValueFormatted}" }
                    ?: "Quiet week — ready for a fresh start",
                badgeLabel = if (hasAnyRealData) "Local Weekly" else "Fresh Week",
                themeKey = "sanctuary_paper"
            )
        )

        return WeeklyWrappedReport(
            weekStartIso = weekStart.toString(),
            weekEndIso = weekEndDate.toString(),
            generatedAtEpochMs = bundle.generatedAtEpochMs,
            stats = stats,
            overallActiveDaysCount = activeDays.size,
            highlightStatId = highlight,
            hasAnyRealData = hasAnyRealData,
            shareCard = shareCard
        )
    }

    fun buildYearlyReport(
        bundle: WrappedInputBundle,
        year: Int,
        zoneId: ZoneId = ZoneId.of("UTC")
    ): YearlyWrappedReport {
        val prefix = "$year-"
        val nonStakeYearTb = bundle.timeBankEntries
            .filter { it.localDateIso.startsWith(prefix) && it.type !in EXCLUDED_STAKE_TYPES }
        val yearRpg = bundle.rpgLedgerEntries.filter { it.localDateIso.startsWith(prefix) }
        val yearAnki = bundle.ankiHistory.filter { it.localDateIso.startsWith(prefix) }
        val yearHealth = bundle.healthHistory.filter { it.localDateIso.startsWith(prefix) }
        val yearWorkouts = bundle.workouts.filter { it.localDateIso.startsWith(prefix) }
        val yearExams = bundle.examModules.filter { it.examDateIso.startsWith(prefix) }
        val yearCombats = bundle.combatHistory.filter {
            Instant.ofEpochMilli(it.finishedAtEpochMs).atZone(zoneId).year == year
        }

        val primaryCode = bundle.financeBudgetConfig.primaryCurrencyCode.trim().uppercase().ifEmpty { "EGP" }
        val yearFin = bundle.financeTransactions.filter {
            it.localDateIso.startsWith(prefix) && it.currencyCode.equals(primaryCode, ignoreCase = true)
        }

        val focusMinutesYear = sumFocusMinutes(nonStakeYearTb)
        val (tbEarnedYear, tbSpentYear, tbSavedYear) = computeTimeBankDiscipline(nonStakeYearTb)
        val tasksYear = yearRpg.count { it.type == RpgLedgerEntryType.TASK_COMPLETE_REWARD }
            .ifZero { bundle.tasksCompletedCount }
        val proofsYear = yearRpg.count { it.type == RpgLedgerEntryType.STUDY_PROOF_PASS_REWARD }
            .ifZero { nonStakeYearTb.count { it.type == TimeBankEntryType.AI_PROOF_EARN } }
        val ankiTotalReviews = yearAnki.sumOf { it.reviewedCount.toLong() }
        val ankiActiveDays = yearAnki.count { it.reviewedCount > 0 }
        val totalSteps = yearHealth.sumOf { it.stepsCount }
        val avgSleepMin = if (yearHealth.isNotEmpty()) yearHealth.sumOf { it.sleepMinutes } / yearHealth.size else 0
        val cronoHits = yearHealth.count { it.cronometerTargetReached }
        val avgCalories = if (yearHealth.isNotEmpty()) yearHealth.sumOf { it.caloriesKcal.toLong() } / yearHealth.size else 0L
        val avgProtein = if (yearHealth.isNotEmpty()) yearHealth.sumOf { it.proteinGrams.toLong() } / yearHealth.size else 0L
        val totalVolumeKg = yearWorkouts.sumOf { it.totalVolumeKg.toLong() }
        val yearBestsCount = bundle.exerciseBests.values.count { it.achievedDateIso.startsWith(prefix) }
        val netSpendMinor = computeNetSpendMinor(yearFin)
        val incomeMinor = yearFin.filter { it.direction == FinanceDirection.INCOME }.sumOf { it.amountMinor }
        val topCategory = yearFin
            .filter { it.direction == FinanceDirection.EXPENSE }
            .groupBy { it.category }
            .maxByOrNull { (_, list) -> list.sumOf { it.amountMinor } }
            ?.key

        val rpgEnabled = HabitatModuleId.RPG_ENGINE in bundle.enabledModules
        val ankiEnabled = HabitatModuleId.ANKI_DROID in bundle.enabledModules
        val healthEnabled = HabitatModuleId.HEALTH_CONNECT in bundle.enabledModules
        val gymEnabled = HabitatModuleId.OPEN_GYM in bundle.enabledModules
        val financeEnabled = HabitatModuleId.FINANCE_ALERTS in bundle.enabledModules
        val calendarEnabled = HabitatModuleId.CALENDAR in bundle.enabledModules

        val activeYearDays = mutableSetOf<String>()
        nonStakeYearTb.filter { it.deltaMinutes != 0 }.forEach { activeYearDays += it.localDateIso }
        yearAnki.filter { it.reviewedCount > 0 }.forEach { activeYearDays += it.localDateIso }
        yearHealth.filter { it.stepsCount > 0L || it.sleepMinutes > 0 }.forEach { activeYearDays += it.localDateIso }
        yearWorkouts.forEach { activeYearDays += it.localDateIso }
        yearRpg.forEach { activeYearDays += it.localDateIso }

        val (archetypeTitle, archetypeKey) = resolveArchetype(
            activeYearDays = activeYearDays.size,
            focusMinutes = focusMinutesYear,
            ankiReviews = ankiTotalReviews,
            workoutsCount = yearWorkouts.size,
            tbSaved = tbSavedYear,
            rpgLevel = if (rpgEnabled) bundle.rpgCore?.level ?: 0 else 0
        )

        val pages = listOf(
            page(
                1, WrappedYearlyPageId.P01_COVER_YEAR_OVERVIEW, "Your $year Overview",
                if (activeYearDays.isNotEmpty()) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
                if (activeYearDays.isNotEmpty()) "${activeYearDays.size} active days" else "No data yet",
                if (activeYearDays.isNotEmpty()) "A calm local-first look back at $year." else "No local records logged for $year yet.",
                listOf("On-device only", "${bundle.enabledModules.size} modules enabled")
            ),
            page(
                2, WrappedYearlyPageId.P02_FOCUS_DEEP_WORK, "Focus & Deep Work",
                if (focusMinutesYear > 0L) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
                if (focusMinutesYear > 0L) "$focusMinutesYear min" else "No data yet",
                "Verified focus minutes excluding virtual stake entries.",
                if (focusMinutesYear > 0L) listOf("${nonStakeYearTb.count { it.type == TimeBankEntryType.FOCUS_EARN }} focus sessions") else emptyList()
            ),
            page(
                3, WrappedYearlyPageId.P03_TIME_BANK_ECONOMY, "Time Bank Economy",
                if (tbEarnedYear > 0L || tbSpentYear > 0L) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
                if (tbEarnedYear > 0L || tbSpentYear > 0L) "+${tbEarnedYear}m earned" else "No data yet",
                "Earned, used, and saved Bum Time with STAKE_* entries excluded.",
                if (tbEarnedYear > 0L || tbSpentYear > 0L) listOf("${tbSpentYear}m used", "${tbSavedYear}m saved") else emptyList()
            ),
            page(
                4, WrappedYearlyPageId.P04_TASKS_AND_EXECUTION, "Tasks & Study Proofs",
                if (tasksYear + proofsYear > 0) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
                if (tasksYear + proofsYear > 0) "${tasksYear + proofsYear} completed" else "No data yet",
                "Completed tasks and approved Study Proofs across $year.",
                if (tasksYear + proofsYear > 0) listOf("$tasksYear tasks", "$proofsYear proofs approved") else emptyList()
            ),
            page(
                5, WrappedYearlyPageId.P05_ANKI_RECALL_STREAK, "Anki Recall",
                when {
                    !ankiEnabled && yearAnki.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    ankiTotalReviews > 0L -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !ankiEnabled && yearAnki.isEmpty() -> "Module turned off"
                    ankiTotalReviews > 0L -> "$ankiTotalReviews reviews"
                    else -> "No data yet"
                },
                "Spaced repetition volume across your rolling 90-day local history.",
                if (ankiActiveDays > 0) listOf("$ankiActiveDays active review days", "${yearAnki.count { it.stage1Cleared }} Stage 1 clears") else emptyList()
            ),
            page(
                6, WrappedYearlyPageId.P06_HEALTH_STEPS_SLEEP, "Steps & Sleep",
                when {
                    !healthEnabled && yearHealth.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    yearHealth.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !healthEnabled && yearHealth.isEmpty() -> "Module turned off"
                    yearHealth.isNotEmpty() -> "$totalSteps steps"
                    else -> "No data yet"
                },
                "Daily movement and rest from foreground Health Connect reads.",
                if (yearHealth.isNotEmpty()) listOf("Avg sleep: ${avgSleepMin}m/night", "${yearHealth.size} logged days") else emptyList()
            ),
            page(
                7, WrappedYearlyPageId.P07_NUTRITION_AND_CRONOMETER, "Nutrition & Targets",
                when {
                    !healthEnabled && yearHealth.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    yearHealth.isNotEmpty() && (avgCalories > 0L || avgProtein > 0L || cronoHits > 0) -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !healthEnabled && yearHealth.isEmpty() -> "Module turned off"
                    cronoHits > 0 -> "$cronoHits target days"
                    avgCalories > 0L -> "$avgCalories kcal avg"
                    else -> "No data yet"
                },
                "Aggregate nutrition habits without storing personal meal notes.",
                if (yearHealth.isNotEmpty()) listOf("Avg protein: ${avgProtein}g", "Target hits: $cronoHits") else emptyList()
            ),
            page(
                8, WrappedYearlyPageId.P08_OPENGYM_STRENGTH_AND_PRS, "Strength & PRs",
                when {
                    !gymEnabled && yearWorkouts.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    yearWorkouts.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !gymEnabled && yearWorkouts.isEmpty() -> "Module turned off"
                    yearWorkouts.isNotEmpty() -> "${yearWorkouts.size} workouts"
                    else -> "No data yet"
                },
                "Local SAF workout history and personal bests.",
                if (yearWorkouts.isNotEmpty()) listOf("${totalVolumeKg} kg total volume", "$yearBestsCount PRs in $year") else emptyList()
            ),
            page(
                9, WrappedYearlyPageId.P09_FINANCE_DISCIPLINE_SUMMARY, "Finance Summary",
                when {
                    !financeEnabled && yearFin.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    yearFin.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !financeEnabled && yearFin.isEmpty() -> "Module turned off"
                    yearFin.isNotEmpty() -> WrappedPrivacySanitizer.formatMinorUnitsCompact(netSpendMinor, primaryCode)
                    else -> "No data yet"
                },
                "Aggregated integer minor-unit totals only — zero merchant names.",
                if (yearFin.isNotEmpty()) listOfNotNull(
                    "Income: ${WrappedPrivacySanitizer.formatMinorUnitsCompact(incomeMinor, primaryCode)}",
                    topCategory?.let { "Top category: ${formatCategoryLabel(it)}" },
                    "${yearFin.size} sanitized entries"
                ) else emptyList()
            ),
            page(
                10, WrappedYearlyPageId.P10_CALENDAR_EXAM_WEEKS, "Calendar & Exam Weeks",
                when {
                    !calendarEnabled && yearExams.isEmpty() -> WrappedDataStatus.MODULE_DISABLED
                    yearExams.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !calendarEnabled && yearExams.isEmpty() -> "Module turned off"
                    yearExams.isNotEmpty() -> "${yearExams.size} exam windows"
                    else -> "No data yet"
                },
                "Tracked exam windows detected locally from Calendar.",
                if (yearExams.isNotEmpty()) listOf("${yearExams.count { it.moduleCode != null }} tagged module codes") else emptyList()
            ),
            page(
                11, WrappedYearlyPageId.P11_RPG_HERO_JOURNEY, "Hero Journey",
                when {
                    !rpgEnabled -> WrappedDataStatus.MODULE_DISABLED
                    (bundle.rpgCore?.totalXp ?: 0) > 0 || yearRpg.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !rpgEnabled -> "Module turned off"
                    bundle.rpgCore != null && bundle.rpgCore.totalXp > 0 -> "Lv.${bundle.rpgCore.level} · ${bundle.rpgCore.totalXp} XP"
                    else -> "No data yet"
                },
                "Optional opt-in RPG progression earned from real-world habits.",
                if (rpgEnabled && bundle.rpgCore != null) listOf(
                    "Streak: ${bundle.rpgCore.longestStreakDays}d best",
                    "Gold earned: ${bundle.rpgCore.lifetimeGoldEarned}"
                ) else emptyList()
            ),
            page(
                12, WrappedYearlyPageId.P12_BOSSES_AND_DUNGEON_CLEAR, "Bosses & Dungeon",
                when {
                    !rpgEnabled -> WrappedDataStatus.MODULE_DISABLED
                    (bundle.bossRoster?.defeatedCount ?: 0) > 0 || bundle.completedFloorCount > 0 || yearCombats.isNotEmpty() -> WrappedDataStatus.HAS_DATA
                    else -> WrappedDataStatus.NO_DATA
                },
                when {
                    !rpgEnabled -> "Module turned off"
                    bundle.bossRoster != null && bundle.bossRoster.defeatedCount > 0 -> "${bundle.bossRoster.defeatedCount} bosses cleared"
                    yearCombats.isNotEmpty() -> "${yearCombats.count { it.status == CombatStatus.VICTORY }} combat wins"
                    else -> "No data yet"
                },
                "Boss roster progress, dungeon floors, and turn-based encounters.",
                if (rpgEnabled) listOf(
                    "Floors cleared: ${bundle.completedFloorCount}",
                    "Combat victories: ${yearCombats.count { it.status == CombatStatus.VICTORY }}"
                ) else emptyList()
            ),
            buildPage13(bundle, rpgEnabled),
            page(
                14, WrappedYearlyPageId.P14_YEAR_ARCHETYPE_AND_CLOSING, archetypeTitle,
                if (activeYearDays.isNotEmpty()) WrappedDataStatus.HAS_DATA else WrappedDataStatus.NO_DATA,
                archetypeTitle,
                if (activeYearDays.isNotEmpty()) "Your dominant rhythm across $year, calculated purely on-device."
                else "Begin logging habits whenever you're ready for a fresh chapter.",
                listOf("Zero cloud uploads", "All cards sanitized locally")
            )
        )

        val coverage = pages.count { it.status == WrappedDataStatus.HAS_DATA }
        return YearlyWrappedReport(
            year = year,
            generatedAtEpochMs = bundle.generatedAtEpochMs,
            archetypeTitle = archetypeTitle,
            archetypeKey = archetypeKey,
            pages = pages,
            dataCoverageCount = coverage,
            hasAnyRealData = coverage > 0,
            disclaimerNote = WrappedSnapshot.DEFAULT_COVERAGE_NOTE
        )
    }

    fun computeContentDiffKey(
        weekly: WeeklyWrappedReport?,
        yearly: YearlyWrappedReport?
    ): String {
        val raw = buildString {
            append("w=")
            append(weekly?.weekStartIso).append(":").append(weekly?.weekEndIso)
            weekly?.stats?.forEach { append("|").append(it.id.name).append("=").append(it.status.name).append(":").append(it.primaryValueFormatted) }
            append(";y=").append(yearly?.year).append(":").append(yearly?.archetypeKey).append(":").append(yearly?.dataCoverageCount)
            yearly?.pages?.forEach { append("|").append(it.pageIndex).append("=").append(it.status.name).append(":").append(it.headlineMetric) }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun buildPage13(
        bundle: WrappedInputBundle,
        rpgEnabled: Boolean
    ): YearlyWrappedPage {
        val gambling = bundle.gamblingStats
        val gamblingActive = gambling != null && (gambling.gamblingEnabled || gambling.lifetimeRounds > 0)
        if (!rpgEnabled && !gamblingActive) {
            return page(
                13, WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY, "Skills, Relics & Fair Play",
                WrappedDataStatus.OPTED_OUT,
                "Opted out",
                "Optional RPG and virtual mini-modes remain turned off.",
                emptyList()
            )
        }
        val skillsCount = if (rpgEnabled) bundle.skillTree?.unlockedNodeIds?.size ?: 0 else 0
        val relicsCount = if (rpgEnabled) bundle.shopAndRelics?.ownedRelics?.size ?: 0 else 0
        val hasProgress = skillsCount > 0 || relicsCount > 0 || gamblingActive
        val bullets = buildList {
            if (rpgEnabled) add("Skills unlocked: $skillsCount")
            if (rpgEnabled) add("Relics forged: $relicsCount")
            if (gamblingActive && gambling != null) {
                add("Virtual rounds played: ${gambling.lifetimeRounds}")
            }
        }
        return page(
            13, WrappedYearlyPageId.P13_SKILLS_RELICS_AND_FAIR_PLAY, "Skills, Relics & Fair Play",
            if (hasProgress) WrappedDataStatus.HAS_DATA else WrappedDataStatus.OPTED_OUT,
            if (hasProgress) "$skillsCount skills · $relicsCount relics" else "Opted out",
            if (gamblingActive) "Build progress and neutral virtual mini-mode count."
            else "Optional skill tree and relic progress. Virtual mini-modes opted out.",
            bullets
        )
    }

    private fun page(
        index: Int,
        id: WrappedYearlyPageId,
        title: String,
        status: WrappedDataStatus,
        headlineMetric: String,
        narrative: String,
        bullets: List<String>
    ): YearlyWrappedPage {
        val safeBullets = bullets.take(3).map { WrappedPrivacySanitizer.sanitizeShareText(it, 96) }
        val card = WrappedPrivacySanitizer.sanitizeCard(
            WrappedShareCardPayload(
                cardId = "yearly_p${index.toString().padStart(2, '0')}_${id.name.lowercase()}",
                headline = title,
                metricLine = headlineMetric,
                subline = narrative,
                badgeLabel = "Page $index/14",
                themeKey = "sanctuary_paper"
            )
        )
        return YearlyWrappedPage(
            pageIndex = index,
            id = id,
            title = WrappedPrivacySanitizer.sanitizeShareText(title, 64),
            status = status,
            headlineMetric = WrappedPrivacySanitizer.sanitizeShareText(headlineMetric, 64),
            narrative = WrappedPrivacySanitizer.sanitizeShareText(narrative, 140),
            detailBullets = safeBullets,
            shareCard = card
        )
    }

    private fun resolveArchetype(
        activeYearDays: Int,
        focusMinutes: Long,
        ankiReviews: Long,
        workoutsCount: Int,
        tbSaved: Long,
        rpgLevel: Int
    ): Pair<String, String> {
        if (activeYearDays == 0 && focusMinutes == 0L && ankiReviews == 0L && workoutsCount == 0 && rpgLevel <= 1) {
            return "Fresh Chapter" to "fresh_chapter"
        }
        val studyScore = focusMinutes / 30L + ankiReviews / 10L
        val ironScore = workoutsCount * 2L
        val disciplineScore = tbSaved / 20L
        val strategistScore = rpgLevel * 2L
        return when {
            studyScore >= ironScore && studyScore >= disciplineScore && studyScore >= strategistScore && studyScore > 0L ->
                "Quiet Scholar" to "quiet_scholar"
            ironScore >= studyScore && ironScore >= disciplineScore && ironScore >= strategistScore && ironScore > 0L ->
                "Iron Builder" to "iron_builder"
            disciplineScore >= studyScore && disciplineScore >= ironScore && disciplineScore >= strategistScore && disciplineScore > 0L ->
                "Steady Strategist" to "steady_strategist"
            else -> "Balanced Chronicler" to "balanced_chronicler"
        }
    }

    private fun sumFocusMinutes(entries: List<TimeBankEntry>): Long =
        entries.filter { it.type == TimeBankEntryType.FOCUS_EARN }.sumOf { entry ->
            val parsed = FOCUS_MINUTES_REGEX.find(entry.note)?.groupValues?.getOrNull(1)?.toLongOrNull()
            parsed ?: (entry.deltaMinutes.coerceAtLeast(0).toLong() * 5L)
        }

    private fun computeTimeBankDiscipline(entries: List<TimeBankEntry>): Triple<Long, Long, Long> {
        var earned = 0L
        var spent = 0L
        for (entry in entries) {
            if (entry.type in EXCLUDED_STAKE_TYPES) continue
            when {
                entry.type == TimeBankEntryType.EARLY_RELOCK_REFUND -> earned += entry.deltaMinutes.coerceAtLeast(0)
                entry.type.isEarnCredit && entry.type != TimeBankEntryType.PIGGY_BANK_WITHDRAW ->
                    earned += entry.deltaMinutes.coerceAtLeast(0)
                entry.type.isSpendDebit && entry.type != TimeBankEntryType.PIGGY_BANK_DEPOSIT ->
                    spent += abs(entry.deltaMinutes)
            }
        }
        val saved = (earned - spent).coerceAtLeast(0L)
        return Triple(earned, spent, saved)
    }

    private fun computeNetSpendMinor(transactions: List<com.habitat.companion.v3.core.domain.finance.ParsedFinanceTransaction>): Long {
        var gross = 0L
        var refunds = 0L
        for (tx in transactions) {
            when (tx.direction) {
                FinanceDirection.EXPENSE -> gross += tx.amountMinor
                FinanceDirection.REFUND_REVERSAL -> refunds += tx.amountMinor
                FinanceDirection.INCOME, FinanceDirection.TRANSFER_INTERNAL -> Unit
            }
        }
        return (gross - refunds).coerceAtLeast(0L)
    }

    private fun deltaPercentText(current: Long, prior: Long): String? {
        if (prior <= 0L) return null
        val pct = ((current - prior) * 100L) / prior
        val prefix = if (pct >= 0L) "+" else ""
        return "$prefix$pct% vs prior week"
    }

    private fun formatCategoryLabel(category: FinanceCategory): String =
        category.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

    private fun generateDateSet(start: LocalDate, end: LocalDate): Set<String> {
        val result = mutableSetOf<String>()
        var cursor = start
        while (!cursor.isAfter(end)) {
            result += cursor.toString()
            cursor = cursor.plusDays(1)
        }
        return result
    }

    private fun Int.ifZero(fallback: () -> Int): Int = if (this > 0) this else fallback()
}
