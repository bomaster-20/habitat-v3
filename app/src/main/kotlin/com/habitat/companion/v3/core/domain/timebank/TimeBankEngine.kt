package com.habitat.companion.v3.core.domain.timebank

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor

/**
 * Pure deterministic Time Bank economy engine.
 * Zero Android dependencies; callers always inject `nowEpochMs` and `zoneId`.
 */
object TimeBankEngine {

    private val FOCUS_MINUTES_REGEX = Regex("""focus_min=(\d+)""")

    /**
     * Exact V2 focus reward math:
     * `<15m -> 0`, `25m -> 5m`, `50m -> 10m`, `90m -> 18m`, generic `1m per 5m` rounded down
     * for sessions inside `[focusMinMinutes, focusMaxMinutes]`.
     */
    fun calculateFocusReward(completedFocusMinutes: Int, config: TimeBankConfig = TimeBankConfig()): Int {
        if (completedFocusMinutes < config.focusMinMinutes) return 0
        val clamped = completedFocusMinutes.coerceAtMost(config.focusMaxMinutes)
        return clamped / config.focusMinutesPerBumMinute.coerceAtLeast(1)
    }

    /**
     * Computes live Time Bank state deterministically from the append-only ledger.
     * No drifting cached balance counters.
     */
    fun computeSnapshot(
        config: TimeBankConfig,
        entries: List<TimeBankEntry>,
        activeSession: ActiveBumSession?,
        freeWeekdayPasses: List<FreeWeekdayPassRecord> = emptyList(),
        nowEpochMs: Long,
        zoneId: ZoneId
    ): TimeBankSnapshot {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val todayIso = today.toString()
        val todayEntries = entries.filter { it.localDateIso == todayIso }

        var todayEarned = 0
        var todayRefunds = 0
        var todaySpent = 0
        var todayExpired = 0
        var verifiedCountToday = 0
        val categoryUsedToday = mutableMapOf<TimeBankCategory, Int>()

        for (entry in todayEntries) {
            when {
                entry.type == TimeBankEntryType.EARLY_RELOCK_REFUND -> {
                    todayRefunds += entry.deltaMinutes.coerceAtLeast(0)
                }
                entry.type == TimeBankEntryType.AI_PROOF_EARN -> {
                    verifiedCountToday += 1
                    todayEarned += entry.deltaMinutes.coerceAtLeast(0)
                }
                entry.type == TimeBankEntryType.EXPIRED -> {
                    todayExpired += abs(entry.deltaMinutes)
                }
                entry.type.isEarnCredit -> {
                    todayEarned += entry.deltaMinutes.coerceAtLeast(0)
                }
                entry.type.isSpendDebit -> {
                    todaySpent += abs(entry.deltaMinutes)
                }
                entry.type == TimeBankEntryType.DEBT_PAYDOWN || entry.type == TimeBankEntryType.OVERRIDE_DEBT -> {
                    // Handled in cross-day debt balance fold below; still counts toward daily category cap if earned.
                }
                entry.type == TimeBankEntryType.FREE_WEEKDAY_PASS -> Unit
            }

            if (entry.type.isEarnCredit && entry.type != TimeBankEntryType.PIGGY_BANK_WITHDRAW) {
                if (config.capFor(entry.category) != null || entry.category in listOf(
                        TimeBankCategory.FOCUS,
                        TimeBankCategory.BOSS,
                        TimeBankCategory.GOLD_EXCHANGE
                    )
                ) {
                    val delta = entry.deltaMinutes.coerceAtLeast(0)
                    if (delta > 0) {
                        categoryUsedToday[entry.category] = (categoryUsedToday[entry.category] ?: 0) + delta
                    }
                }
            } else if (entry.type == TimeBankEntryType.DEBT_PAYDOWN && config.capFor(entry.category) != null) {
                // Study earn routed into debt paydown still consumes that day's category cap.
                val delta = entry.deltaMinutes.coerceAtLeast(0)
                if (delta > 0) {
                    categoryUsedToday[entry.category] = (categoryUsedToday[entry.category] ?: 0) + delta
                }
            } else if (entry.type == TimeBankEntryType.PIGGY_BANK_DEPOSIT && config.capFor(entry.category) != null) {
                // Study earn routed directly to piggy bank still consumes that day's category cap.
                val delta = abs(entry.deltaMinutes)
                if (delta > 0 && entry.note.contains("direct_piggy=true")) {
                    categoryUsedToday[entry.category] = (categoryUsedToday[entry.category] ?: 0) + delta
                }
            }
        }

        // Cross-day folds for Piggy Bank and Override Debt.
        var piggyIn = 0
        var piggyOut = 0
        var debtAdded = 0
        var debtPaid = 0
        for (entry in entries) {
            when (entry.type) {
                TimeBankEntryType.PIGGY_BANK_DEPOSIT -> piggyIn += abs(entry.deltaMinutes)
                TimeBankEntryType.PIGGY_BANK_WITHDRAW -> piggyOut += entry.deltaMinutes.coerceAtLeast(0)
                TimeBankEntryType.OVERRIDE_DEBT -> debtAdded += abs(entry.deltaMinutes)
                TimeBankEntryType.DEBT_PAYDOWN -> debtPaid += entry.deltaMinutes.coerceAtLeast(0)
                else -> Unit
            }
        }
        val piggyBankMinutes = (piggyIn - piggyOut).coerceAtLeast(0)
        val debtMinutes = (debtAdded - debtPaid).coerceAtLeast(0)

        val rawNetToday = todayEarned + todayRefunds - todaySpent - todayExpired
        val availableToday = rawNetToday.coerceAtLeast(0)

        val weekStart = weekStartFor(today, config.weekendDays)
        val weekEnd = weekStart.plusDays(6)
        val extraWeekendUsedThisWeek = entries.count { entry ->
            entry.type == TimeBankEntryType.FREE_WEEKEND_BONUS &&
                parseIsoDate(entry.localDateIso)?.let { d -> !d.isBefore(weekStart) && !d.isAfter(weekEnd) } == true
        }

        val currentMonthPrefix = YearMonth.from(today).toString()
        val freeWeekdaysUsedThisMonth = freeWeekdayPasses.count { it.localDateIso.startsWith(currentMonthPrefix) }

        val summary = buildDailyWeeklySummary(entries = entries, config = config, nowEpochMs = nowEpochMs, zoneId = zoneId)

        return TimeBankSnapshot(
            todayAvailableMinutes = availableToday,
            rawNetTodayMinutes = rawNetToday,
            piggyBankMinutes = piggyBankMinutes,
            debtMinutes = debtMinutes,
            todayEarnedMinutes = todayEarned,
            todaySpentMinutes = todaySpent,
            todayExpiredMinutes = todayExpired,
            verifiedCountToday = verifiedCountToday,
            categoryUsedToday = categoryUsedToday.toMap(),
            activeSession = activeSession,
            isWeekendToday = today.dayOfWeek in config.weekendDays,
            freeWeekendExtraUsedThisWeek = extraWeekendUsedThisWeek,
            freeWeekdaysUsedThisMonth = freeWeekdaysUsedThisMonth,
            weeklyFocusMinutes = summary.weeklyFocusMinutes,
            weeklyBumUsedMinutes = summary.weeklyBumUsedMinutes,
            weeklyBumSavedMinutes = summary.weeklyBumSavedMinutes
        )
    }

    /**
     * Applies daily category caps (`00:00` local reset), optional debt-first paydown
     * (with Wave 10E [debtPaydownMultiplier] hook), and optional Piggy Bank routing.
     */
    fun earn(
        config: TimeBankConfig,
        existingEntries: List<TimeBankEntry>,
        type: TimeBankEntryType,
        category: TimeBankCategory,
        requestedMinutes: Int,
        nowEpochMs: Long,
        zoneId: ZoneId,
        note: String = "",
        referenceId: String? = null,
        routeToDebtFirst: Boolean = true,
        debtPaydownMultiplier: Double = 1.0,
        routeToPiggyBank: Boolean = false,
        isSyntheticDev: Boolean = false,
        entryIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): EarnOutcome {
        if (requestedMinutes <= 0) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = 0,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Requested reward minutes must be positive"
            )
        }

        val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val snapshot = computeSnapshot(
            config = config,
            entries = existingEntries,
            activeSession = null,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )

        val cap = config.capFor(category)
        val alreadyUsed = snapshot.categoryUsedToday[category] ?: 0
        val allowed = if (cap != null) {
            (cap - alreadyUsed).coerceAtLeast(0).coerceAtMost(requestedMinutes)
        } else {
            requestedMinutes
        }
        val cappedOut = (requestedMinutes - allowed).coerceAtLeast(0)

        if (allowed <= 0) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = cappedOut,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Daily ${category.name} cap reached (${cap}m)"
            )
        }

        var remaining = allowed
        var debtRepaid = 0
        var debtEntry: TimeBankEntry? = null
        if (routeToDebtFirst && snapshot.debtMinutes > 0) {
            val safeMultiplier = debtPaydownMultiplier.coerceAtLeast(1.0)
            val maxPaydownFromAllowed = floor(remaining * safeMultiplier).toInt()
            debtRepaid = maxPaydownFromAllowed.coerceAtMost(snapshot.debtMinutes)
            if (debtRepaid > 0) {
                val rawConsumed = kotlin.math.ceil(debtRepaid / safeMultiplier).toInt().coerceIn(1, remaining)
                remaining -= rawConsumed
                debtEntry = TimeBankEntry(
                    id = entryIdGenerator(),
                    epochMs = nowEpochMs,
                    localDateIso = todayIso,
                    type = TimeBankEntryType.DEBT_PAYDOWN,
                    category = category,
                    deltaMinutes = debtRepaid,
                    note = note.ifBlank { "Debt paydown from ${type.name}" },
                    referenceId = referenceId,
                    isSyntheticDev = isSyntheticDev
                )
            }
        }

        if (remaining <= 0) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = cappedOut,
                debtRepaidMinutes = debtRepaid,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = if (cappedOut > 0) "Applied to debt (partial cap hit)" else "Applied to active debt",
                debtPaydownEntry = debtEntry
            )
        }

        if (routeToPiggyBank) {
            val piggyNote = if (note.isBlank()) "direct_piggy=true" else "$note | direct_piggy=true"
            val piggyEntry = TimeBankEntry(
                id = entryIdGenerator(),
                epochMs = nowEpochMs,
                localDateIso = todayIso,
                type = TimeBankEntryType.PIGGY_BANK_DEPOSIT,
                category = category,
                deltaMinutes = -remaining,
                note = piggyNote,
                referenceId = referenceId,
                isSyntheticDev = isSyntheticDev
            )
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = cappedOut,
                debtRepaidMinutes = debtRepaid,
                piggyDepositedMinutes = remaining,
                newEntry = null,
                reason = "Routed to Piggy Bank",
                debtPaydownEntry = debtEntry,
                piggyBankEntry = piggyEntry
            )
        }

        val entry = TimeBankEntry(
            id = entryIdGenerator(),
            epochMs = nowEpochMs,
            localDateIso = todayIso,
            type = type,
            category = category,
            deltaMinutes = remaining,
            note = note,
            referenceId = referenceId,
            isSyntheticDev = isSyntheticDev
        )
        return EarnOutcome(
            creditedMinutes = remaining,
            cappedOutMinutes = cappedOut,
            debtRepaidMinutes = debtRepaid,
            piggyDepositedMinutes = 0,
            newEntry = entry,
            reason = if (cappedOut > 0) "Partially capped at ${cap}m daily limit" else null,
            debtPaydownEntry = debtEntry
        )
    }

    /**
     * Convenience helper that logs a completed focus session reward using exact V2 math
     * and encodes `focus_min=<N>` inside the entry note for weekly focus aggregation.
     */
    fun earnFromFocus(
        completedFocusMinutes: Int,
        config: TimeBankConfig,
        existingEntries: List<TimeBankEntry>,
        nowEpochMs: Long,
        zoneId: ZoneId,
        referenceId: String? = null,
        routeToDebtFirst: Boolean = true,
        debtPaydownMultiplier: Double = 1.0,
        routeToPiggyBank: Boolean = false,
        isSyntheticDev: Boolean = false,
        entryIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): EarnOutcome {
        val reward = calculateFocusReward(completedFocusMinutes, config)
        if (reward <= 0) {
            return EarnOutcome(
                creditedMinutes = 0,
                cappedOutMinutes = 0,
                debtRepaidMinutes = 0,
                piggyDepositedMinutes = 0,
                newEntry = null,
                reason = "Focus session under minimum ${config.focusMinMinutes}m"
            )
        }
        return earn(
            config = config,
            existingEntries = existingEntries,
            type = TimeBankEntryType.FOCUS_EARN,
            category = TimeBankCategory.FOCUS,
            requestedMinutes = reward,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId,
            note = "focus_min=${completedFocusMinutes.coerceAtLeast(0)}",
            referenceId = referenceId,
            routeToDebtFirst = routeToDebtFirst,
            debtPaydownMultiplier = debtPaydownMultiplier,
            routeToPiggyBank = routeToPiggyBank,
            isSyntheticDev = isSyntheticDev,
            entryIdGenerator = entryIdGenerator
        )
    }

    /**
     * Starts a Bum Time spend session and immediately debits `-plannedMinutes`.
     */
    fun startBumSession(
        plannedMinutes: Int,
        config: TimeBankConfig,
        entries: List<TimeBankEntry>,
        activeSession: ActiveBumSession?,
        nowEpochMs: Long,
        zoneId: ZoneId,
        authorizedOverride: Boolean = false,
        note: String = "Bum Time session",
        isSyntheticDev: Boolean = false,
        idGenerator: () -> String = { UUID.randomUUID().toString() }
    ): SpendOutcome {
        if (plannedMinutes <= 0) {
            return SpendOutcome.Denied(
                reason = SpendDenialReason.INVALID_DURATION,
                message = "Planned Bum Time duration must be greater than zero minutes."
            )
        }
        if (activeSession != null) {
            return SpendOutcome.Denied(
                reason = SpendDenialReason.SESSION_ALREADY_ACTIVE,
                message = "A Bum Time session is already active."
            )
        }
        val snapshot = computeSnapshot(
            config = config,
            entries = entries,
            activeSession = null,
            nowEpochMs = nowEpochMs,
            zoneId = zoneId
        )
        if (!authorizedOverride && snapshot.todayAvailableMinutes < plannedMinutes) {
            return SpendOutcome.Denied(
                reason = SpendDenialReason.INSUFFICIENT_BALANCE,
                message = "Need ${plannedMinutes}m but only ${snapshot.todayAvailableMinutes}m available."
            )
        }

        val sessionId = idGenerator()
        val entryId = idGenerator()
        val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val spendEntry = TimeBankEntry(
            id = entryId,
            epochMs = nowEpochMs,
            localDateIso = todayIso,
            type = TimeBankEntryType.BUM_TIME_SPEND,
            category = TimeBankCategory.SYSTEM,
            deltaMinutes = -plannedMinutes,
            note = note,
            referenceId = sessionId,
            isSyntheticDev = isSyntheticDev
        )
        val session = ActiveBumSession(
            sessionId = sessionId,
            plannedMinutes = plannedMinutes,
            startedAtEpochMs = nowEpochMs,
            expiresAtEpochMs = nowEpochMs + plannedMinutes * 60_000L,
            spentEntryId = entryId,
            isSyntheticDev = isSyntheticDev
        )
        return SpendOutcome.Success(
            session = session,
            spendEntry = spendEntry,
            newAvailableMinutes = (snapshot.todayAvailableMinutes - plannedMinutes).coerceAtLeast(0)
        )
    }

    /**
     * Re-locks an active Bum Time session early and refunds unused **whole minutes**.
     * Backwards clock skew is clamped to `0`; sessions can never be refunded twice.
     */
    fun earlyRelockSession(
        session: ActiveBumSession?,
        entries: List<TimeBankEntry>,
        nowEpochMs: Long,
        zoneId: ZoneId,
        isSyntheticDev: Boolean = session?.isSyntheticDev ?: false,
        entryIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): RelockOutcome {
        if (session == null) {
            return RelockOutcome.Denied(
                reason = RelockDenialReason.NO_ACTIVE_SESSION,
                message = "No active Bum Time session to re-lock."
            )
        }
        val alreadyRefunded = entries.any {
            it.type == TimeBankEntryType.EARLY_RELOCK_REFUND && it.referenceId == session.sessionId
        }
        if (alreadyRefunded) {
            return RelockOutcome.Denied(
                reason = RelockDenialReason.ALREADY_REFUNDED,
                message = "Session ${session.sessionId} has already been refunded."
            )
        }

        val plannedSeconds = session.plannedMinutes.toLong() * 60L
        val elapsedMs = (nowEpochMs - session.startedAtEpochMs).coerceIn(0L, plannedSeconds * 1000L)
        val elapsedSeconds = elapsedMs / 1000L
        // Charge each started minute cleanly: 0s->0 used (+10m), 60s->1 used (+9m), 61s->2 used (+8m), 600s+->10 used (0m).
        val usedWholeMinutes = ((elapsedSeconds + 59L) / 60L).toInt().coerceIn(0, session.plannedMinutes)
        val refundMinutes = (session.plannedMinutes - usedWholeMinutes).coerceAtLeast(0)

        val refundEntry = if (refundMinutes > 0) {
            val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
            TimeBankEntry(
                id = entryIdGenerator(),
                epochMs = nowEpochMs,
                localDateIso = todayIso,
                type = TimeBankEntryType.EARLY_RELOCK_REFUND,
                category = TimeBankCategory.SYSTEM,
                deltaMinutes = refundMinutes,
                note = "Early re-lock refund (${elapsedSeconds}s elapsed of ${session.plannedMinutes}m)",
                referenceId = session.sessionId,
                isSyntheticDev = isSyntheticDev
            )
        } else {
            null
        }

        return RelockOutcome.Success(
            refundMinutes = refundMinutes,
            elapsedSeconds = elapsedSeconds,
            refundEntry = refundEntry
        )
    }

    /**
     * Hard cap enforcement: 1 auto free weekend day + max 1 earned extra per week.
     */
    fun evaluateExtraWeekendDayEligibility(
        extraWeekendDaysUsedThisWeek: Int,
        config: TimeBankConfig = TimeBankConfig()
    ): ExtraWeekendEligibility {
        return if (extraWeekendDaysUsedThisWeek < config.maxExtraWeekendDaysPerWeek) {
            ExtraWeekendEligibility.Eligible
        } else {
            ExtraWeekendEligibility.Denied(
                "Extra free weekend day cap reached (${config.maxExtraWeekendDaysPerWeek}/week)."
            )
        }
    }

    /**
     * Evaluates strict eligibility for a limited-time Free Weekday Pass (`1–2/month`).
     */
    fun evaluateFreeWeekdayEligibility(
        isExamWeek: Boolean,
        allCurrentWeekRequiredTasksDone: Boolean,
        hasUnresolvedRuleBreakCooldown: Boolean,
        passesUsedThisMonth: Int,
        isAlreadyWeekendOrActive: Boolean,
        debtMinutes: Int,
        config: TimeBankConfig = TimeBankConfig()
    ): FreeWeekdayEligibility = when {
        isExamWeek -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.EXAM_WEEK_BLOCKED,
            message = "Free Weekday Passes are blocked during Exam Week."
        )
        isAlreadyWeekendOrActive -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.ALREADY_ACTIVE_TODAY,
            message = "Today is already a weekend day or has an active pass."
        )
        passesUsedThisMonth >= config.maxFreeWeekdaysPerMonth -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.MONTHLY_CAP_REACHED,
            message = "Monthly Free Weekday Pass cap reached (${config.maxFreeWeekdaysPerMonth}/month)."
        )
        !allCurrentWeekRequiredTasksDone -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.REQUIRED_TASKS_INCOMPLETE,
            message = "Finish all required tasks for the current week first."
        )
        hasUnresolvedRuleBreakCooldown -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.RULE_BREAK_COOLDOWN_ACTIVE,
            message = "An active rule-break cooldown blocks Free Weekday Passes."
        )
        debtMinutes > 0 -> FreeWeekdayEligibility.Denied(
            reason = FreeWeekdayDenialReason.INSUFFICIENT_BALANCE_OR_DEBT,
            message = "Clear your ${debtMinutes}m override debt before claiming a pass."
        )
        else -> FreeWeekdayEligibility.Eligible
    }

    /**
     * Pure Gold-to-Bum-Minutes exchange validator (Gold ledger mutation lives in Wave 10A).
     */
    fun exchangeGoldForBumMinutes(
        goldAvailable: Int,
        config: TimeBankConfig = TimeBankConfig(),
        nowEpochMs: Long,
        zoneId: ZoneId,
        isSyntheticDev: Boolean = false,
        entryIdGenerator: () -> String = { UUID.randomUUID().toString() }
    ): GoldExchangeOutcome {
        if (goldAvailable < config.goldExchangeCost) {
            return GoldExchangeOutcome.Denied(
                "Need ${config.goldExchangeCost} Gold to exchange for ${config.goldExchangeRewardMinutes}m (have $goldAvailable)."
            )
        }
        val todayIso = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate().toString()
        val entry = TimeBankEntry(
            id = entryIdGenerator(),
            epochMs = nowEpochMs,
            localDateIso = todayIso,
            type = TimeBankEntryType.GOLD_EXCHANGE_EARN,
            category = TimeBankCategory.GOLD_EXCHANGE,
            deltaMinutes = config.goldExchangeRewardMinutes,
            note = "Exchanged ${config.goldExchangeCost} Gold for ${config.goldExchangeRewardMinutes}m",
            isSyntheticDev = isSyntheticDev
        )
        return GoldExchangeOutcome.Success(
            goldDebited = config.goldExchangeCost,
            bumMinutesCredited = config.goldExchangeRewardMinutes,
            creditEntry = entry
        )
    }

    /**
     * Rolling 7-day summary for Stats (Wave 12C) and Wrapped (Wave 10H).
     */
    fun buildDailyWeeklySummary(
        entries: List<TimeBankEntry>,
        config: TimeBankConfig = TimeBankConfig(),
        nowEpochMs: Long,
        zoneId: ZoneId
    ): DailyWeeklySummary {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val windowStart = today.minusDays(6)

        var weeklyFocusMinutes = 0
        var weeklyEarned = 0
        var weeklySpent = 0
        var weeklyRefunds = 0

        for (entry in entries) {
            val date = parseIsoDate(entry.localDateIso) ?: continue
            if (date.isBefore(windowStart) || date.isAfter(today)) continue

            when (entry.type) {
                TimeBankEntryType.FOCUS_EARN -> {
                    val parsedFocus = FOCUS_MINUTES_REGEX.find(entry.note)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    weeklyFocusMinutes += parsedFocus ?: (entry.deltaMinutes.coerceAtLeast(0) * config.focusMinutesPerBumMinute)
                    weeklyEarned += entry.deltaMinutes.coerceAtLeast(0)
                }
                TimeBankEntryType.BUM_TIME_SPEND -> {
                    weeklySpent += abs(entry.deltaMinutes)
                }
                TimeBankEntryType.EARLY_RELOCK_REFUND -> {
                    weeklyRefunds += entry.deltaMinutes.coerceAtLeast(0)
                }
                else -> {
                    if (entry.type.isEarnCredit && entry.type != TimeBankEntryType.PIGGY_BANK_WITHDRAW) {
                        weeklyEarned += entry.deltaMinutes.coerceAtLeast(0)
                    }
                }
            }
        }

        val weeklyBumUsed = (weeklySpent - weeklyRefunds).coerceAtLeast(0)
        val unusedEarned = (weeklyEarned - weeklyBumUsed).coerceAtLeast(0)
        val weeklyBumSaved = weeklyRefunds + unusedEarned

        return DailyWeeklySummary(
            weeklyFocusMinutes = weeklyFocusMinutes,
            weeklyBumUsedMinutes = weeklyBumUsed,
            weeklyBumSavedMinutes = weeklyBumSaved
        )
    }

    /**
     * Anchors the 7-day week right after the configured weekend so both weekend days
     * sit together at the end of the week (e.g., Sun–Sat for Fri–Sat Egypt default).
     */
    internal fun weekStartFor(date: LocalDate, weekendDays: Set<DayOfWeek>): LocalDate {
        val startDow = when {
            DayOfWeek.FRIDAY in weekendDays && DayOfWeek.SATURDAY in weekendDays -> DayOfWeek.SUNDAY
            DayOfWeek.SATURDAY in weekendDays && DayOfWeek.SUNDAY in weekendDays -> DayOfWeek.MONDAY
            weekendDays.isNotEmpty() -> weekendDays.maxOrNull()!!.plus(1)
            else -> DayOfWeek.MONDAY
        }
        var cursor = date
        while (cursor.dayOfWeek != startDow) {
            cursor = cursor.minusDays(1)
        }
        return cursor
    }

    private fun parseIsoDate(iso: String): LocalDate? = runCatching { LocalDate.parse(iso) }.getOrNull()
}
